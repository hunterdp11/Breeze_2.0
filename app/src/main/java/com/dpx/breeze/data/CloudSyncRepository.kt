package com.dpx.breeze.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Bidirectional Firestore Cloud Sync (`users/{uid}`) for seamless cloud backup and restore.
 */
@Singleton
class CloudSyncRepository @Inject constructor(
    private val store: UserLibraryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    private val _lastSyncedAt = MutableStateFlow(store.getLastSyncedAt())
    val lastSyncedAt = _lastSyncedAt.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError = _lastSyncError.asStateFlow()

    private val _cloudAppliedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val cloudAppliedEvents = _cloudAppliedEvents.asSharedFlow()

    private var debounceJob: Job? = null
    private var statsDebounceJob: Job? = null
    @Volatile
    private var hasPendingPush = false

    internal suspend fun <T> withLibraryLock(action: suspend () -> T): T =
        syncMutex.withLock { action() }

    fun refreshCachedTimestamp() {
        _lastSyncedAt.value = store.getLastSyncedAt()
    }

    fun schedulePush() {
        val user = auth.currentUser ?: return
        if (user.uid.isBlank()) return
        hasPendingPush = true
        statsDebounceJob?.cancel()
        statsDebounceJob = null
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(600L)
            val currentUser = auth.currentUser ?: return@launch
            pushToCloud(currentUser)
        }
    }

    fun scheduleStatsPush() {
        val user = auth.currentUser ?: return
        if (user.uid.isBlank()) return
        hasPendingPush = true
        if (debounceJob?.isActive == true || statsDebounceJob?.isActive == true) return
        statsDebounceJob = scope.launch {
            delay(45_000L)
            val currentUser = auth.currentUser ?: return@launch
            pushToCloud(currentUser)
        }
    }

    suspend fun flushPendingPush() {
        val user = auth.currentUser ?: return
        val hasScheduled = hasPendingPush ||
            debounceJob?.isActive == true ||
            statsDebounceJob?.isActive == true
        debounceJob?.cancel()
        debounceJob = null
        statsDebounceJob?.cancel()
        statsDebounceJob = null
        if (hasScheduled) {
            pushToCloud(user)
        }
    }

    fun flushPendingPushAsync() {
        scope.launch { flushPendingPush() }
    }

    suspend fun syncAfterSignIn(notifyApplied: Boolean = true): Boolean {
        val user = auth.currentUser ?: return false
        return mergeAndSync(user, notifyApplied)
    }

    suspend fun syncNow(): Boolean {
        val user = auth.currentUser ?: return false
        return mergeAndSync(user)
    }

    suspend fun deleteCloudData(uid: String) {
        if (uid.isBlank()) return
        debounceJob?.cancel()
        debounceJob = null
        statsDebounceJob?.cancel()
        statsDebounceJob = null
        hasPendingPush = false
        firestore.collection("users").document(uid).delete().await()
    }

    private suspend fun pushToCloud(user: FirebaseUser) {
        if (_isSyncing.value) return
        syncMutex.withLock {
            try {
                _lastSyncError.value = null
                hasPendingPush = false
                val payload = collectLocalPayload()
                writeCloud(user, payload)
                val now = System.currentTimeMillis()
                store.setLastSyncedAt(now)
                _lastSyncedAt.value = now
            } catch (e: Exception) {
                hasPendingPush = true
                _lastSyncError.value = e.localizedMessage
                Log.w(TAG, "Cloud push error: ${e.message}")
            }
        }
    }

    private suspend fun mergeAndSync(user: FirebaseUser, notifyApplied: Boolean = true): Boolean {
        return syncMutex.withLock {
            _isSyncing.value = true
            _lastSyncError.value = null
            try {
                val docRef = firestore.collection("users").document(user.uid)
                val snapshot = docRef.get().await()
                val localPayload = collectLocalPayload()

                if (!snapshot.exists() || snapshot.data == null) {
                    writeCloud(user, localPayload)
                    val now = System.currentTimeMillis()
                    store.setLastSyncedAt(now)
                    _lastSyncedAt.value = now
                    hasPendingPush = false
                    return@withLock true
                }

                val remoteData = snapshot.data!!
                val merged = mergePayloads(
                    local = localPayload,
                    remote = remoteData
                )

                val localModifiedAt = store.getLastModifiedAt()
                val remoteUpdatedMs = max(
                    CloudSyncCodec.extractTimestampMillis(remoteData["clientUpdatedAt"]),
                    CloudSyncCodec.extractTimestampMillis(remoteData["updatedAt"])
                )
                val localIsNewer = localModifiedAt > 0L &&
                    (remoteUpdatedMs == 0L || localModifiedAt >= remoteUpdatedMs)

                store.importPlaylistsFromCloud(merged.playlists)
                store.importFavoritesFromCloud(merged.favorites, localPayload.favorites)
                store.importHistoryFromCloud(merged.history)
                store.importPinnedFromCloud(merged.pinned)
                store.importPlayCountsFromCloud(merged.playCounts)
                store.importSmartBlacklistFromCloud(merged.smartBlacklist)
                if (merged.smartPlaylists.isNotEmpty()) {
                    store.importSmartPlaylistsFromCloud(merged.smartPlaylists)
                    store.restoreSmartPlaylistsOnRepeat(merged.smartPlaylists)
                }
                store.importSettingsFromCloud(
                    merged.settings,
                    applyPreferences = !localIsNewer
                )

                val effectiveTs = max(localModifiedAt, remoteUpdatedMs)
                if (effectiveTs > 0L) {
                    store.setLastModifiedAt(effectiveTs)
                }

                writeCloud(user, collectLocalPayload())
                val now = System.currentTimeMillis()
                store.setLastSyncedAt(now)
                _lastSyncedAt.value = now
                hasPendingPush = false
                if (notifyApplied) _cloudAppliedEvents.tryEmit(Unit)
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _lastSyncError.value = e.localizedMessage ?: "Sync failed"
                Log.e(TAG, "Cloud merge/sync error", e)
                false
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private data class CloudPayload(
        val playlists: MutableMap<String, MutableMap<String, Any?>>,
        val favorites: MutableMap<String, MutableMap<String, Any?>>,
        val history: MutableList<MutableMap<String, Any?>>,
        val pinned: MutableMap<String, MutableMap<String, Any?>>,
        val settings: MutableMap<String, Any?>,
        val playCounts: MutableMap<String, MutableMap<String, Any?>>,
        val smartBlacklist: MutableList<String>,
        val smartPlaylists: MutableMap<String, Any?>
    )

    private fun collectLocalPayload(): CloudPayload = CloudPayload(
        playlists = store.exportPlaylistsForCloud(),
        favorites = store.exportFavoritesForCloud(),
        history = store.exportHistoryForCloud(),
        pinned = store.exportPinnedForCloud(),
        settings = store.exportSettingsForCloud(),
        playCounts = store.exportPlayCountsForCloud(),
        smartBlacklist = store.exportSmartBlacklistForCloud(),
        smartPlaylists = store.exportSmartPlaylistsForCloud()
    )

    private fun mergePayloads(
        local: CloudPayload,
        remote: Map<String, Any?>
    ): CloudPayload {
        val localModifiedAt = store.getLastModifiedAt()
        val remoteUpdatedMs = max(
            CloudSyncCodec.extractTimestampMillis(remote["clientUpdatedAt"]),
            CloudSyncCodec.extractTimestampMillis(remote["updatedAt"])
        )
        val localIsNewer = localModifiedAt > 0L &&
            (remoteUpdatedMs == 0L || localModifiedAt >= remoteUpdatedMs)

        // 1. Playlists: merge songs cleanly by playlist ID, preferring newer metadata
        val remotePlaylists = CloudSyncCodec.asNestedMap(remote["playlists"])
        val mergedPlaylists = linkedMapOf<String, MutableMap<String, Any?>>()
        val allPlaylistKeys = (local.playlists.keys + remotePlaylists.keys).toSet()
        for (key in allPlaylistKeys) {
            val lPl = local.playlists[key]
            val rPl = remotePlaylists[key]
            when {
                lPl != null && rPl == null -> mergedPlaylists[key] = lPl
                lPl == null && rPl != null -> mergedPlaylists[key] = rPl
                lPl != null && rPl != null -> {
                    val primary = if (localIsNewer) lPl else rPl
                    val secondary = if (localIsNewer) rPl else lPl
                    val mergedPl = linkedMapOf<String, Any?>().apply {
                        putAll(secondary)
                        putAll(primary)
                        put(
                            "songs",
                            CloudSyncCodec.mergeSongLists(
                                CloudSyncCodec.asMapList(primary["songs"]),
                                CloudSyncCodec.asMapList(secondary["songs"])
                            )
                        )
                    }
                    mergedPlaylists[key] = mergedPl
                }
            }
        }

        // 2. Favorites & Pinned
        val mergedFavorites = mergeSongMapCollections(
            local = local.favorites,
            remote = CloudSyncCodec.asNestedMap(remote["favorites"]),
            localIsNewer = localIsNewer
        )
        val mergedPinned = mergeSongMapCollections(
            local = local.pinned,
            remote = CloudSyncCodec.asNestedMap(remote["pinned"]),
            localIsNewer = localIsNewer
        )

        // 3. History (merged, sorted descending by timestamp, capped at 50)
        val remoteHistory = CloudSyncCodec.asMapList(remote["history"])
        val historyById = linkedMapOf<String, MutableMap<String, Any?>>()
        fun addHistoryEntry(raw: Map<String, Any?>) {
            val id = raw["id"]?.toString()?.trim().orEmpty()
            if (id.isEmpty()) return
            val existing = historyById[id]
            if (existing == null) {
                historyById[id] = linkedMapOf<String, Any?>().apply { putAll(raw) }
            } else {
                val existingTs = CloudSyncCodec.extractTimestampMillis(existing["timestamp"])
                val incomingTs = CloudSyncCodec.extractTimestampMillis(raw["timestamp"])
                val newer = if (incomingTs >= existingTs) raw else existing
                val older = if (incomingTs >= existingTs) existing else raw
                historyById[id] = CloudSyncCodec.mergeSongMaps(newer, older).apply {
                    put("timestamp", max(existingTs, incomingTs))
                }
            }
        }
        remoteHistory.forEach(::addHistoryEntry)
        local.history.forEach(::addHistoryEntry)
        val mergedHistory = historyById.values
            .sortedByDescending { CloudSyncCodec.extractTimestampMillis(it["timestamp"]) }
            .take(50)
            .toMutableList()

        // 4. Settings (totals always take max, recap always merges buckets)
        val remoteSettings = CloudSyncCodec.asStringMap(remote["settings"])
        val mergedSettings = linkedMapOf<String, Any?>()
        if (localIsNewer) {
            mergedSettings.putAll(remoteSettings)
            mergedSettings.putAll(local.settings)
        } else {
            mergedSettings.putAll(local.settings)
            mergedSettings.putAll(remoteSettings)
        }
        val localSongs = (local.settings["total_songs_listened"] as? Number)?.toLong() ?: 0L
        val remoteSongs = (remoteSettings["total_songs_listened"] as? Number)?.toLong() ?: 0L
        mergedSettings["total_songs_listened"] = max(localSongs, remoteSongs)

        val localTime = (local.settings["total_listening_time"] as? Number)?.toLong() ?: 0L
        val remoteTime = (remoteSettings["total_listening_time"] as? Number)?.toLong() ?: 0L
        mergedSettings["total_listening_time"] = max(localTime, remoteTime)

        mergedSettings["recap_buckets"] = CloudSyncCodec.mergeRecapMaps(
            local.settings["recap_buckets"] as? Map<*, *>,
            remoteSettings["recap_buckets"] as? Map<*, *>
        )

        // 5. PlayCounts (take max count & latest timestamp)
        val remotePlayCounts = CloudSyncCodec.asNestedMap(remote["playCounts"])
        val mergedPlayCounts = linkedMapOf<String, MutableMap<String, Any?>>()
        val allPlayKeys = (local.playCounts.keys + remotePlayCounts.keys).toSet()
        for (key in allPlayKeys) {
            val lMap = local.playCounts[key]
            val rMap = remotePlayCounts[key]
            when {
                lMap != null && rMap == null -> mergedPlayCounts[key] = lMap
                lMap == null && rMap != null -> mergedPlayCounts[key] = rMap
                lMap != null && rMap != null -> {
                    val lCount = (lMap["count"] as? Number)?.toInt() ?: 0
                    val rCount = (rMap["count"] as? Number)?.toInt() ?: 0
                    val lTime = CloudSyncCodec.extractTimestampMillis(lMap["lastPlayedAt"])
                    val rTime = CloudSyncCodec.extractTimestampMillis(rMap["lastPlayedAt"])
                    val primary = if (rCount > lCount) rMap else lMap
                    val secondary = if (rCount > lCount) lMap else rMap
                    mergedPlayCounts[key] = CloudSyncCodec.mergeSongMaps(primary, secondary).apply {
                        put("id", key)
                        put("count", max(lCount, rCount))
                        put("lastPlayedAt", max(lTime, rTime))
                    }
                }
            }
        }

        // 6. Smart Blacklist & Smart Playlists
        val remoteBlacklist = CloudSyncCodec.asStringList(remote["smartBlacklist"])
        val mergedBlacklist = (local.smartBlacklist + store.filterRestoredMixTracks(remoteBlacklist)).distinct().toMutableList()

        val remoteSmartPlaylists = CloudSyncCodec.asStringMap(remote["smartPlaylists"])
        val mergedSmartPlaylists = linkedMapOf<String, Any?>().apply {
            if (localIsNewer) {
                putAll(remoteSmartPlaylists)
                putAll(local.smartPlaylists)
            } else {
                putAll(local.smartPlaylists)
                putAll(remoteSmartPlaylists)
            }
        }

        return CloudPayload(
            playlists = mergedPlaylists,
            favorites = mergedFavorites,
            history = mergedHistory,
            pinned = mergedPinned,
            settings = mergedSettings,
            playCounts = mergedPlayCounts,
            smartBlacklist = mergedBlacklist,
            smartPlaylists = mergedSmartPlaylists
        )
    }

    private fun mergeSongMapCollections(
        local: Map<String, MutableMap<String, Any?>>,
        remote: Map<String, MutableMap<String, Any?>>,
        localIsNewer: Boolean
    ): MutableMap<String, MutableMap<String, Any?>> {
        val merged = linkedMapOf<String, MutableMap<String, Any?>>()
        val allKeys = (local.keys + remote.keys).toSet()
        for (key in allKeys) {
            val lMap = local[key]
            val rMap = remote[key]
            when {
                lMap != null && rMap == null -> merged[key] = lMap
                lMap == null && rMap != null -> merged[key] = rMap
                lMap != null && rMap != null -> {
                    val primary = if (localIsNewer) lMap else rMap
                    val secondary = if (localIsNewer) rMap else lMap
                    merged[key] = CloudSyncCodec.mergeSongMaps(primary, secondary)
                }
            }
        }
        return merged
    }

    private suspend fun writeCloud(user: FirebaseUser, payload: CloudPayload) {
        val now = System.currentTimeMillis()
        val data = linkedMapOf<String, Any?>(
            "updatedAt" to FieldValue.serverTimestamp(),
            "clientUpdatedAt" to now,
            "email" to user.email,
            "displayName" to user.displayName,
            "playlists" to payload.playlists,
            "favorites" to payload.favorites,
            "history" to payload.history,
            "pinned" to payload.pinned,
            "settings" to payload.settings,
            "playCounts" to payload.playCounts,
            "smartBlacklist" to payload.smartBlacklist
        )
        if (payload.smartPlaylists.isNotEmpty()) {
            data["smartPlaylists"] = payload.smartPlaylists
        }
        firestore.collection("users").document(user.uid).set(data).await()
    }

    companion object {
        private const val TAG = "BreezeCloudSync"
    }
}

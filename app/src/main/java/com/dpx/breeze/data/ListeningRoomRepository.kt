package com.dpx.breeze.data

import android.net.Uri
import com.dpx.breeze.audio.PlaybackVibe
import android.util.Log
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.Filter
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import java.util.UUID
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Immutable
data class SyncRoomState(
    val songId: String?,
    val songTitle: String?,
    val songArtist: String?,
    val songArtUrl: String?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val updatedAtMs: Long,
    val vibe: PlaybackVibe = PlaybackVibe.ORIGINAL
) {
    internal fun positionAt(nowMs: Long): Long {
        val elapsed = if (isPlaying) (nowMs - updatedAtMs).coerceIn(0L, 120_000L) else 0L
        val delta = (elapsed * vibe.rate).toLong()
        return positionMs.coerceIn(0L, Long.MAX_VALUE - delta) + delta
    }

    fun toMediaItemOrNull(): MediaItem? {
        val sid = songId?.takeIf { it.isNotBlank() } ?: return null
        return MediaItem(
            id = sid,
            title = songTitle?.takeIf { it.isNotBlank() } ?: "Unknown Track",
            artist = songArtist?.takeIf { it.isNotBlank() } ?: "Live Room",
            artUri = songArtUrl
        )
    }
}

@Immutable
data class SyncRoom(
    val id: String,
    val hostId: String,
    val hostName: String,
    val isPublic: Boolean,
    val accessKey: String?,
    val listeners: List<String>,
    val state: SyncRoomState?,
    val createdAtMs: Long
)

/**
 * Bidirectional real-time Live Listening Rooms backed by Firestore `sync_rooms`
 * for synchronized multi-device listening sessions.
 */
@Singleton
class ListeningRoomRepository @Inject constructor(
    private val store: UserLibraryStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private val _rooms = MutableStateFlow<List<SyncRoom>>(emptyList())
    val rooms = _rooms.asStateFlow()

    private val _isLobbyLoading = MutableStateFlow(false)
    val isLobbyLoading = _isLobbyLoading.asStateFlow()

    private val _currentRoom = MutableStateFlow<SyncRoom?>(null)
    val currentRoom = _currentRoom.asStateFlow()

    private val _currentRoomId = MutableStateFlow<String?>(null)
    val currentRoomId = _currentRoomId.asStateFlow()

    private val _isHost = MutableStateFlow(false)
    val isHost = _isHost.asStateFlow()

    private val _roomClosedNotice = MutableStateFlow(false)
    val roomClosedNotice = _roomClosedNotice.asStateFlow()

    private var lobbyReg: ListenerRegistration? = null
    private var roomReg: ListenerRegistration? = null
    private var isSyncingTrack = false
    private var lastSyncedSongId: String? = null

    private var broadcastRevision = 0L
    var onVibeRejected: (() -> Unit)? = null
    private var lastBroadcastSongId: String? = null
    private var lastBroadcastTitle: String? = null
    private var lastBroadcastIsPlaying: Boolean? = null
    private var lastBroadcastTimeMs: Long = 0L

    var onSyncTrackRequested: ((song: MediaItem, startPositionMs: Long, shouldPlay: Boolean) -> Unit)? = null
    var onSyncPlaybackStateRequested: ((shouldPlay: Boolean, targetPosMs: Long, forceSeek: Boolean) -> Unit)? = null

    val currentUserId: String?
        get() = auth.currentUser?.takeUnless { it.isAnonymous }?.uid

    val currentDisplayName: String
        get() = store.getCachedUserProfile()?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "Listener"

    private var lobbyAuth: FirebaseAuth.AuthStateListener? = null
    private var lobbyGeneration = 0

    private fun lobby(uid: String) = firestore.collection(COLLECTION_ROOMS).where(
        Filter.or(Filter.equalTo("isPublic", true), Filter.equalTo("hostId", uid))
    )

    private fun publishLobby(uid: String, docs: List<DocumentSnapshot>) {
        if (currentUserId != uid) return
        _rooms.value = docs.mapNotNull { parseRoomSnapshot(it) }
            .filter { it.isPublic || it.hostId == uid }
            .sortedByDescending { it.createdAtMs }
    }

    fun startLobbyListener() {
        if (lobbyAuth != null) return
        val listener = FirebaseAuth.AuthStateListener {
            if (lobbyAuth == null) return@AuthStateListener
            lobbyReg?.remove()
            lobbyReg = null
            val generation = ++lobbyGeneration
            _rooms.value = emptyList()
            val uid = currentUserId
            _isLobbyLoading.value = uid != null
            if (uid == null) return@AuthStateListener
            lobbyReg = lobby(uid).addSnapshotListener { snap, err ->
                if (generation != lobbyGeneration || uid != currentUserId) return@addSnapshotListener
                _isLobbyLoading.value = false
                if (err != null) {
                    _rooms.value = emptyList()
                    Log.w(TAG, "Lobby stream error: ${err.code}")
                    return@addSnapshotListener
                }
                publishLobby(uid, snap?.documents.orEmpty())
            }
        }
        lobbyAuth = listener
        auth.addAuthStateListener(listener)
    }

    fun stopLobbyListener() {
        lobbyGeneration++
        lobbyAuth?.let { auth.removeAuthStateListener(it) }
        lobbyAuth = null
        lobbyReg?.remove()
        lobbyReg = null
        _rooms.value = emptyList()
        _isLobbyLoading.value = false
    }

    fun refreshLobbyOnce() {
        stopLobbyListener()
        startLobbyListener()
    }

    suspend fun createRoom(
        name: String,
        isPublic: Boolean,
        accessKey: String?,
        initialSong: MediaItem?,
        isPlaying: Boolean,
        positionMs: Long
    ): Result<String> {
        val uid = currentUserId
            ?: return Result.failure(IllegalStateException("Sign in with Google to host a live room."))
        val cleanName = name.trim().ifEmpty { "${currentDisplayName}'s Room" }
        val cleanKey = if (isPublic) null else (accessKey?.trim()?.takeIf { it.isNotEmpty() }
            ?: UUID.randomUUID().toString())

        return try {
            val docRef = firestore.collection(COLLECTION_ROOMS).document()
            val stateMap = hashMapOf<String, Any?>(
                "songId" to initialSong?.id,
                "songTitle" to initialSong?.title,
                "songArtist" to initialSong?.artist,
                "songArtUrl" to initialSong?.artUri,
                "isPlaying" to isPlaying,
                "positionMs" to positionMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val payload = hashMapOf<String, Any?>(
                "hostId" to uid,
                "hostName" to cleanName,
                "isPublic" to isPublic,
                "accessKey" to cleanKey,
                "listeners" to emptyList<String>(),
                "roomMembers" to emptyMap<String, Any>(),
                "createdAt" to Timestamp.now(),
                "state" to stateMap
            )
            withTimeoutOrNull(6_000L) {
                docRef.set(payload).await()
                true
            } ?: return Result.failure(IllegalStateException("Room creation timed out. Check connection."))

            detachForSwitch()
            lastBroadcastSongId = initialSong?.id
            lastBroadcastTitle = initialSong?.title
            lastBroadcastIsPlaying = isPlaying
            lastBroadcastTimeMs = System.currentTimeMillis()
            _roomClosedNotice.value = false
            _currentRoomId.value = docRef.id
            _isHost.value = true
            listenToRoom(docRef.id)
            Result.success(docRef.id)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to create live room."))
        }
    }

    suspend fun joinRoom(
        rawInputOrId: String,
        explicitKey: String? = null
    ): Result<SyncRoom> {
        val uid = currentUserId
            ?: return Result.failure(IllegalStateException("Sign in with Google to join a live room."))
        val (roomId, embeddedKey) = parseRoomLinkOrId(rawInputOrId)
            ?: return Result.failure(IllegalArgumentException("Enter a valid Breeze Room link or ID."))
        val candidateKey = explicitKey?.trim()?.takeIf { it.isNotEmpty() } ?: embeddedKey

        return try {
            val docRef = firestore.collection(COLLECTION_ROOMS).document(roomId)
            val member = FieldPath.of("roomMembers", uid)
            val name = currentDisplayName.take(100)
            var joined = false
            val snap = withTimeoutOrNull(10_000L) {
                try {
                    docRef.get(Source.SERVER).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || candidateKey == null) throw e
                    // A private room grants the first read only after the server checks the invite.
                    docRef.update(member, mapOf("name" to name, "key" to candidateKey)).await()
                    joined = true
                    docRef.get(Source.SERVER).await()
                }
            } ?: return Result.failure(IllegalStateException("Connection timed out joining room."))

            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Live room not found or has ended."))
            }
            val parsed = parseRoomSnapshot(snap)
                ?: return Result.failure(IllegalStateException("Unable to read room details."))

            // The in-memory room ID is lost on restart. Restore the host from the saved owner UID.
            if (parsed.hostId == uid) {
                if (_currentRoomId.value != roomId) detachForSwitch()
                _roomClosedNotice.value = false
                _currentRoomId.value = roomId
                _isHost.value = true
                _currentRoom.value = parsed
                listenToRoom(roomId)
                return Result.success(parsed)
            }

            val key = if (parsed.isPublic) null else parsed.accessKey
            if (!parsed.isPublic && (key.isNullOrBlank() || key != candidateKey)) {
                return Result.failure(IllegalAccessException("Ask the host for a current private room invite."))
            }
            if (!joined) docRef.update(member, mapOf("name" to name, "key" to key)).await()
            if (_currentRoomId.value != roomId) detachForSwitch()

            _roomClosedNotice.value = false
            isSyncingTrack = false
            lastSyncedSongId = null
            _currentRoomId.value = roomId
            _isHost.value = false
            _currentRoom.value = parsed
            listenToRoom(roomId)
            Result.success(parsed)
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.failure(IllegalAccessException("Room unavailable. Check the invite or ask the host for a new link."))
            } else Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun broadcastHostState(
        song: MediaItem?,
        isPlaying: Boolean,
        positionMs: Long,
        vibe: PlaybackVibe,
        force: Boolean = false
    ) {
        val roomId = _currentRoomId.value
        if (!_isHost.value || roomId.isNullOrBlank()) return

        val songId = song?.id
        val title = song?.title
        val criticalChanged = songId != lastBroadcastSongId ||
            title != lastBroadcastTitle ||
            isPlaying != lastBroadcastIsPlaying
        val now = System.currentTimeMillis()
        if (!force && !criticalChanged && (now - lastBroadcastTimeMs) < 4_500L) {
            return
        }

        lastBroadcastSongId = songId
        lastBroadcastTitle = title
        lastBroadcastIsPlaying = isPlaying
        lastBroadcastTimeMs = now

        val stateMap = hashMapOf<String, Any?>(
            "songId" to songId,
            "songTitle" to title,
            "songArtist" to song?.artist,
            "songArtUrl" to song?.artUri,
            "isPlaying" to isPlaying,
            "positionMs" to positionMs.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        // Original and room creation keep the legacy schema during rollout.
        if (vibe != PlaybackVibe.ORIGINAL) stateMap["vibe"] = vibe.name
        val revision = ++broadcastRevision
        firestore.collection(COLLECTION_ROOMS).document(roomId)
            .update("state", stateMap)
            .addOnFailureListener { err ->
                if (revision != broadcastRevision || roomId != _currentRoomId.value || !_isHost.value)
                    return@addOnFailureListener
                if (vibe != PlaybackVibe.ORIGINAL && err is FirebaseFirestoreException &&
                    err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    onVibeRejected?.invoke()
                } else Log.w(TAG, "Room playback update failed", err)
            }
    }

    fun markTrackSyncSettled(songId: String?) {
        if (lastSyncedSongId == songId || songId == null) {
            isSyncingTrack = false
        }
    }

    fun computeDriftAdjustedPositionMs(state: SyncRoomState): Long =
        state.positionAt(System.currentTimeMillis())

    // Switching rooms must never delete an existing hosted document.
    private fun detachForSwitch() {
        if (_currentRoomId.value != null) leaveRoom(endHosted = false)
    }

    fun leaveRoom(endHosted: Boolean = true) {
        val roomId = _currentRoomId.value
        val wasHost = _isHost.value
        val listenerId = currentUserId

        roomReg?.remove()
        roomReg = null
        _currentRoomId.value = null
        _isHost.value = false
        _currentRoom.value = null
        isSyncingTrack = false
        lastSyncedSongId = null
        lastBroadcastSongId = null
        lastBroadcastTitle = null
        lastBroadcastIsPlaying = null
        _roomClosedNotice.value = false

        if (!roomId.isNullOrBlank()) {
            val docRef = firestore.collection(COLLECTION_ROOMS).document(roomId)
            if (wasHost && endHosted) {
                docRef.delete().addOnFailureListener {
                    Log.w(TAG, "Delete hosted room failed: ${it.message}")
                }
            } else if (!wasHost && listenerId != null) {
                docRef.update(FieldPath.of("roomMembers", listenerId), FieldValue.delete()).addOnFailureListener {
                    Log.w(TAG, "Leave room cleanup failed: ${it.message}")
                }
            }
        }
    }

    suspend fun deleteHostedRoom(roomId: String) {
        val uid = currentUserId ?: return
        try {
            val docRef = firestore.collection(COLLECTION_ROOMS).document(roomId)
            val snap = docRef.get().await()
            if (snap.exists() && snap.getString("hostId") == uid) {
                docRef.delete().await()
                if (_currentRoomId.value == roomId) {
                    roomReg?.remove()
                    roomReg = null
                    _currentRoomId.value = null
                    _isHost.value = false
                    _currentRoom.value = null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "deleteHostedRoom failed: ${e.message}")
        }
    }

    fun clearRoomClosedNotice() {
        _roomClosedNotice.value = false
    }

    fun buildShareInviteText(room: SyncRoom): String {
        val keyPart = room.accessKey?.takeIf { !room.isPublic && it.isNotBlank() }?.let {
            "?k=${Uri.encode(it)}"
        }.orEmpty()
        val url = "breeze://r/${Uri.encode(room.id)}$keyPart"
        return if (!room.isPublic && !room.accessKey.isNullOrBlank()) {
            "Join my live Breeze stage \"${room.hostName}\"!\nDirect Link: $url\nAccess Key: ${room.accessKey}"
        } else {
            "Join my live Breeze stage \"${room.hostName}\"!\nDirect Link: $url"
        }
    }

    fun buildShareUrl(room: SyncRoom): String {
        val keyPart = room.accessKey?.takeIf { !room.isPublic && it.isNotBlank() }?.let {
            "?k=${Uri.encode(it)}"
        }.orEmpty()
        return "breeze://r/${Uri.encode(room.id)}$keyPart"
    }

    fun parseRoomLinkOrId(rawInput: String): Pair<String, String?>? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
        if (uri != null && (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "breeze")) {
            val segs = uri.pathSegments
            val roomIdx = segs.indexOfFirst { it.equals("r", ignoreCase = true) || it.equals("room", ignoreCase = true) }
            val id = when {
                roomIdx != -1 && roomIdx + 1 < segs.size -> segs[roomIdx + 1]
                uri.scheme == "breeze" && (uri.host == "r" || uri.host == "room") && segs.isNotEmpty() -> segs.first()
                else -> null
            }
            if (!id.isNullOrBlank() && !id.contains('/')) {
                val k = uri.getQueryParameter("k") ?: uri.getQueryParameter("key")
                return id.trim() to k?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        val cleanId = trimmed.substringAfterLast('/').substringBefore('?').trim()
        return if (cleanId.isNotEmpty() && !cleanId.contains(' ')) cleanId to null else null
    }

    private fun listenToRoom(roomId: String) {
        roomReg?.remove()
        roomReg = firestore.collection(COLLECTION_ROOMS).document(roomId)
            .addSnapshotListener { snap, err ->
                if (_currentRoomId.value != roomId) return@addSnapshotListener
                if (err != null && err.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    Log.w(TAG, "Room stream error: ${err.code}")
                    return@addSnapshotListener
                }
                if (err != null || snap == null || !snap.exists()) {
                    val wasListening = _currentRoomId.value == roomId && !_isHost.value
                    roomReg?.remove()
                    roomReg = null
                    _currentRoomId.value = null
                    _isHost.value = false
                    _currentRoom.value = null
                    isSyncingTrack = false
                    lastSyncedSongId = null
                    if (wasListening) {
                        _roomClosedNotice.value = true
                    }
                    return@addSnapshotListener
                }

                val room = parseRoomSnapshot(snap) ?: return@addSnapshotListener
                _currentRoom.value = room
                if (!_isHost.value && room.state != null) {
                    syncListenerPlayback(room.state)
                }
            }
    }

    private fun syncListenerPlayback(state: SyncRoomState) {
        val songId = state.songId?.takeIf { it.isNotBlank() } ?: return
        if (isSyncingTrack && songId == lastSyncedSongId) return
        val targetPosMs = computeDriftAdjustedPositionMs(state)

        if (songId != lastSyncedSongId) {
            isSyncingTrack = true
            lastSyncedSongId = songId
            val song = TrackMetadata.sanitizeItem(
                MediaItem(
                    id = songId,
                    title = state.songTitle?.takeIf { it.isNotBlank() } ?: "Live Track",
                    artist = state.songArtist?.takeIf { it.isNotBlank() } ?: "Breeze Live",
                    artUri = state.songArtUrl?.takeIf { it.isNotBlank() }
                        ?: "https://i.ytimg.com/vi/$songId/hqdefault.jpg"
                )
            )
            onSyncTrackRequested?.invoke(song, targetPosMs, state.isPlaying)
        } else {
            onSyncPlaybackStateRequested?.invoke(state.isPlaying, targetPosMs, false)
        }
    }

    suspend fun resetInvite(id: String) {
        val room = requireNotNull(_currentRoom.value)
        require(_isHost.value && room.id == id && room.hostId == currentUserId && !room.isPublic)
        firestore.collection(COLLECTION_ROOMS).document(id).update(mapOf(
            "accessKey" to UUID.randomUUID().toString(),
            "roomMembers" to emptyMap<String, Any>(),
            "listeners" to emptyList<String>()
        )).await()
    }

    private fun parseRoomSnapshot(doc: DocumentSnapshot): SyncRoom? {
        val data = doc.data ?: return null
        // A legacy display name is never proof of membership.
        val members = data["roomMembers"] as? Map<*, *>
        val rawListeners = members?.values?.mapNotNull { (it as? Map<*, *>)?.get("name") as? String }
            ?: (data["listeners"] as? List<*>)?.filterIsInstance<String>().orEmpty()
        val rawState = data["state"] as? Map<*, *>
        val state = rawState?.let { map ->
            val ts = map["updatedAt"] as? Timestamp
            val updatedMs = ts?.toDate()?.time
                ?: (map["updatedAt"] as? Number)?.toLong()
                ?: System.currentTimeMillis()
            SyncRoomState(
                songId = map["songId"]?.toString(),
                songTitle = map["songTitle"]?.toString(),
                songArtist = map["songArtist"]?.toString(),
                songArtUrl = map["songArtUrl"]?.toString(),
                isPlaying = map["isPlaying"] == true,
                positionMs = (map["positionMs"] as? Number)?.toLong() ?: 0L,
                updatedAtMs = updatedMs,
                vibe = PlaybackVibe.entries.firstOrNull { it.name == map["vibe"] } ?: PlaybackVibe.ORIGINAL
            )
        }
        val createdTs = data["createdAt"] as? Timestamp
        return SyncRoom(
            id = doc.id,
            hostId = data["hostId"]?.toString().orEmpty(),
            hostName = data["hostName"]?.toString()?.takeIf { it.isNotBlank() } ?: "Live Room",
            isPublic = data["isPublic"] == true,
            accessKey = data["accessKey"]?.toString()?.takeIf { it.isNotBlank() },
            listeners = rawListeners,
            state = state,
            createdAtMs = createdTs?.toDate()?.time ?: 0L
        )
    }

    companion object {
        private const val TAG = "ListeningRoomRepo"
        private const val COLLECTION_ROOMS = "sync_rooms"
    }
}

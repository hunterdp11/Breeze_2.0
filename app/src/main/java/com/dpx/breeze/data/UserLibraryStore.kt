package com.dpx.breeze.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

@Immutable
data class UserPlaylist(
    val id: String,
    val name: String,
    val createdAt: Long,
    val songs: List<MediaItem>,
    val collaboration: Collaboration? = null
)

data class PlayCountEntry(
    val item: MediaItem,
    val count: Int,
    val lastPlayedAt: Long
)

@Singleton
class UserLibraryStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("breeze_library_v1", Context.MODE_PRIVATE)

    // Keep frequent playback checkpoints separate from the much larger library file.
    private val resumePrefs = context.getSharedPreferences("breeze_resume_v1", Context.MODE_PRIVATE)

    fun savePlayback(item: MediaItem, positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        val position = if (item.duration?.let { it > 0 && safe >= it } == true) 0L else safe
        val data = encodeMediaItem(item).put("position", position).toString()
        if (resumePrefs.getString("current", null) != data) {
            resumePrefs.edit().putString("current", data).apply()
        }
    }

    fun lastPlayback(): Pair<MediaItem, Long>? = runCatching {
        val data = JSONObject(resumePrefs.getString("current", null) ?: return null)
        val track = parseMediaItem(data) ?: return null
        track to data.optLong("position", 0L).coerceAtLeast(0L)
    }.getOrNull()

    private val queueWriter = QueueCheckpointWriter(Dispatchers.IO.asExecutor(), encode = { snapshot ->
        val entries = JSONArray()
        for (item in snapshot.items) entries.put(encodeMediaItem(item))
        JSONObject().put("tracks", entries).put("index", snapshot.index)
            .put("radio", snapshot.radio).put("flowLanguage", snapshot.flowLanguage).toString()
    }, write = { data ->
        if (resumePrefs.getString("queue", null) != data) {
            resumePrefs.edit().putString("queue", data).apply()
        }
    })

    fun savePlaybackQueue(items: List<MediaItem>, index: Int, radio: Boolean, flowLanguage: String? = null) =
        queueWriter.save(items, index, radio, flowLanguage)

    data class ResumeQueue(val items: List<MediaItem>, val index: Int, val radio: Boolean, val flowLanguage: String? = null)

    fun lastPlaybackQueue(id: String): ResumeQueue? = runCatching {
        queueWriter.pending?.let { return it.takeIf { queue -> queue.items[queue.index].id == id } }
        val data = JSONObject(resumePrefs.getString("queue", null) ?: return null)
        val entries = data.getJSONArray("tracks")
        val items = List(entries.length()) { parseMediaItem(entries.getJSONObject(it)) ?: return null }
        val index = data.getInt("index")
        if (items.getOrNull(index)?.id != id) return null
        ResumeQueue(items, index, data.getBoolean("radio"), data.optString("flowLanguage").takeIf { data.has("flowLanguage") })
    }.getOrNull()

    fun clearPlayback() = queueWriter.clear { resumePrefs.edit().clear().apply() }

    fun followedArtists(): List<YtmArtistItem> = runCatching {
        val entries = JSONArray(prefs.getString("followed_artists_v1", "[]"))
        (0 until entries.length()).mapNotNull { index ->
            val entry = entries.optJSONObject(index) ?: return@mapNotNull null
            val id = entry.optString("id")
            val name = entry.optString("name")
            if (!id.startsWith("UC") || name.isBlank()) return@mapNotNull null
            YtmArtistItem(id, name, thumbnailUrl = entry.optString("photo").takeIf { it.startsWith("https://") })
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    fun saveFollowedArtists(artists: List<YtmArtistItem>) {
        val entries = JSONArray()
        artists.forEach { artist ->
            entries.put(JSONObject().put("id", artist.id).put("name", artist.name).put("photo", artist.thumbnailUrl))
        }
        prefs.edit().putString("followed_artists_v1", entries.toString()).apply()
    }

    fun getPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString("playlists", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val songsArr = obj.optJSONArray("songs") ?: JSONArray()
                    val songs = buildList {
                        for (j in 0 until songsArr.length()) {
                            parseMediaItem(songsArr.getJSONObject(j))?.let { add(it) }
                        }
                    }
                    add(
                        UserPlaylist(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            songs = songs
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePlaylists(list: List<UserPlaylist>, recordModification: Boolean = true) {
        val arr = JSONArray()
        for (pl in list) {
            val songsArr = JSONArray()
            for (s in pl.songs) songsArr.put(encodeMediaItem(s))
            arr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("createdAt", pl.createdAt)
                    put("songs", songsArr)
                }
            )
        }
        prefs.edit().putString("playlists", arr.toString()).apply()
        if (recordModification) recordLocalModification()
    }

    fun createPlaylist(name: String, initialSongs: List<MediaItem> = emptyList()): List<UserPlaylist> {
        val current = getPlaylists().toMutableList()
        current.add(
            0,
            UserPlaylist(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                createdAt = System.currentTimeMillis(),
                songs = initialSongs
            )
        )
        savePlaylists(current)
        return current
    }

    fun createImportedPlaylist(
        name: String,
        songs: List<MediaItem>,
        sourceUrl: String
    ): List<UserPlaylist> {
        val id = UUID.randomUUID().toString()
        val current = getPlaylists().toMutableList()
        current.add(
            0,
            UserPlaylist(
                id = id,
                name = name.trim().ifBlank { "Imported Playlist" },
                createdAt = System.currentTimeMillis(),
                songs = songs
            )
        )
        if (sourceUrl.isNotBlank()) {
            val map = readStringMap(KEY_PLAYLIST_IMPORTED_FROM)
            map[id] = sourceUrl
            writeStringMap(KEY_PLAYLIST_IMPORTED_FROM, map)
        }
        savePlaylists(current)
        return current
    }

    fun isPlaylistImported(sourceUrl: String, listId: String? = null): Boolean {
        val normalizedList = listId?.removePrefix("VL")?.takeIf { it.isNotBlank() }
        val existingIds = getPlaylists().map { it.id }.toSet()
        val map = readStringMap(KEY_PLAYLIST_IMPORTED_FROM)
        for ((playlistId, savedSource) in map) {
            if (playlistId !in existingIds) continue
            if (savedSource.equals(sourceUrl, ignoreCase = true)) return true
            if (normalizedList != null) {
                val parsed = runCatching { Uri.parse(savedSource) }.getOrNull()
                val savedListId = (parsed?.getQueryParameter("list") ?: savedSource).removePrefix("VL")
                if (savedListId.equals(normalizedList, ignoreCase = true)) return true
            }
        }
        return false
    }

    fun getImportedFromMap(): Map<String, String> = readStringMap(KEY_PLAYLIST_IMPORTED_FROM)

    fun renamePlaylist(id: String, newName: String): List<UserPlaylist> {
        val updated = getPlaylists().map {
            if (it.id == id) it.copy(name = newName.trim()) else it
        }
        savePlaylists(updated)
        return updated
    }

    fun deletePlaylist(id: String): List<UserPlaylist> {
        val updated = getPlaylists().filterNot { it.id == id }
        val map = readStringMap(KEY_PLAYLIST_IMPORTED_FROM)
        if (map.remove(id) != null) {
            writeStringMap(KEY_PLAYLIST_IMPORTED_FROM, map)
        }
        savePlaylists(updated)
        return updated
    }

    fun addSongToPlaylist(playlistId: String, song: MediaItem): List<UserPlaylist> {
        val updated = getPlaylists().map { pl ->
            if (pl.id == playlistId && pl.songs.none { it.id == song.id }) {
                pl.copy(songs = listOf(song) + pl.songs)
            } else {
                pl
            }
        }
        savePlaylists(updated)
        return updated
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String): List<UserPlaylist> {
        val updated = getPlaylists().map { pl ->
            if (pl.id == playlistId) {
                pl.copy(songs = pl.songs.filterNot { it.id == songId })
            } else {
                pl
            }
        }
        savePlaylists(updated)
        return updated
    }

    fun moveSongInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int): List<UserPlaylist> {
        val updated = getPlaylists().map { pl ->
            if (pl.id == playlistId &&
                fromIndex in pl.songs.indices &&
                toIndex in pl.songs.indices &&
                fromIndex != toIndex
            ) {
                val mutable = pl.songs.toMutableList()
                val moved = mutable.removeAt(fromIndex)
                mutable.add(toIndex, moved)
                pl.copy(songs = mutable)
            } else {
                pl
            }
        }
        savePlaylists(updated)
        return updated
    }

    private fun orderedLikes(dates: Map<String, Long>) =
        readMediaList("liked_songs").newestFirst(dates)

    @Synchronized
    fun getLikedSongs(): List<MediaItem> = orderedLikes(readTimestampMap(KEY_FAVORITE_DATES))

    private val likes = MutableStateFlow<List<MediaItem>>(emptyList())
    val likedSongs = likes.asStateFlow()

    @Synchronized
    fun refreshLikes() {
        likes.value = getLikedSongs()
    }

    private fun saveLikes(songs: List<MediaItem>, dates: Map<String, Long>) {
        val entries = JSONArray()
        for (song in songs) entries.put(encodeMediaItem(song))
        // A backup must never see a new list paired with the previous dates.
        prefs.edit().putString("liked_songs", entries.toString())
            .putString(KEY_FAVORITE_DATES, CloudSyncCodec.mapToJsonString(dates)).apply()
        likes.value = songs
    }

    @Synchronized
    fun toggleLikedSong(song: MediaItem, desired: Boolean? = null): List<MediaItem> {
        val dates = readTimestampMap(KEY_FAVORITE_DATES)
        val list = orderedLikes(dates).toMutableList()
        val exists = list.any { it.id == song.id }
        if (desired == exists) return list
        if (exists) {
            list.removeAll { it.id == song.id }
            dates.remove(song.id)
        } else {
            // Preserve the insertion order even if another device's clock was ahead.
            val latest = list.firstOrNull()?.let { dates[it.id] } ?: 0L
            dates[song.id] = nextLikeMillis(System.currentTimeMillis(), latest)
            list.add(0, song)
        }
        saveLikes(list, dates)
        recordLocalModification()
        return list
    }

    fun getHistory(): List<MediaItem> = readMediaList("history")

    // Local feedback is scoped to the listener. It is not part of the cloud library.
    internal fun flowHistory(listener: String) = FlowEvent.read(prefs.getString("flow_v1_$listener", null))

    @Synchronized
    internal fun recordFlowEvent(listener: String, event: FlowEvent) {
        val key = "flow_v1_$listener"
        prefs.edit().putString(key, FlowEvent.append(prefs.getString(key, null), event)).apply()
    }

    fun recordPlay(song: MediaItem): List<MediaItem> {
        val clean = TrackMetadata.sanitizeItem(song)
        val now = System.currentTimeMillis()
        val list = getHistory().toMutableList()
        list.removeAll { it.id == clean.id }
        list.add(0, clean)
        if (list.size > 50) {
            list.subList(50, list.size).clear()
        }
        val historyTimestamps = readTimestampMap(KEY_HISTORY_TIMESTAMPS)
        historyTimestamps[clean.id] = now
        val keptIds = list.map { it.id }.toSet()
        historyTimestamps.keys.retainAll(keptIds)
        writeTimestampMap(KEY_HISTORY_TIMESTAMPS, historyTimestamps)
        writeMediaList("history", list)

        val totalPlayed = prefs.getInt("total_songs_listened", 0) + 1
        prefs.edit().putInt("total_songs_listened", totalPlayed).apply()
        incrementPlayCount(clean, now)

        val updatedRecap = CloudSyncCodec.recordPlayIntoRecap(readRawRecapMap(), clean, now)
        prefs.edit().putString(KEY_RECAP_BUCKETS, CloudSyncCodec.mapToJsonString(updatedRecap)).apply()
        recordLocalModification(now)
        return list
    }

    private fun incrementPlayCount(song: MediaItem, nowMs: Long = System.currentTimeMillis()) {
        val map = loadPlayCountsMap()
        val prev = map[song.id]
        val nextCount = (prev?.count ?: 0) + 1
        map[song.id] = PlayCountEntry(
            item = song,
            count = nextCount,
            lastPlayedAt = nowMs
        )
        savePlayCountsMap(map)
    }

    private fun savePlayCountsMap(map: Map<String, PlayCountEntry>) {
        val sorted = map.values.sortedByDescending { it.count }.take(300)
        val arr = JSONArray()
        for (entry in sorted) {
            arr.put(
                encodeMediaItem(entry.item).apply {
                    put("count", entry.count)
                    put("lastPlayedAt", entry.lastPlayedAt)
                }
            )
        }
        prefs.edit().putString("play_counts_v1", arr.toString()).apply()
    }

    private fun loadPlayCountsMap(): MutableMap<String, PlayCountEntry> {
        val raw = prefs.getString("play_counts_v1", null) ?: return mutableMapOf()
        return try {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, PlayCountEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val item = parseMediaItem(obj) ?: continue
                map[item.id] = PlayCountEntry(
                    item = item,
                    count = obj.optInt("count", 1),
                    lastPlayedAt = obj.optLong("lastPlayedAt", 0L)
                )
            }
            map
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    fun getTopPlayedSongs(limit: Int = 25): List<PlayCountEntry> =
        loadPlayCountsMap().values.sortedByDescending { it.count }.take(limit)

    fun getAllPlayCounts(): List<PlayCountEntry> =
        loadPlayCountsMap().values.sortedByDescending { it.lastPlayedAt }

    fun getRecentQuickPickIds(): List<String> {
        val raw = prefs.getString("recent_quick_pick_ids", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecentQuickPickIds(ids: List<String>) {
        if (ids.isEmpty()) {
            prefs.edit().putString("recent_quick_pick_ids", "[]").apply()
            return
        }
        val merged = (ids + getRecentQuickPickIds()).distinct().take(120)
        val arr = JSONArray()
        merged.forEach { arr.put(it) }
        prefs.edit().putString("recent_quick_pick_ids", arr.toString()).apply()
    }

    fun recentHomeRecordings(): List<String> = runCatching {
        val rows = JSONArray(prefs.getString("home_recordings", "[]"))
        List(rows.length()) { rows.getString(it) }
    }.getOrDefault(emptyList())

    fun rememberHomeRecordings(keys: List<String>) {
        val history = (keys + recentHomeRecordings()).distinct().take(150)
        prefs.edit().putString("home_recordings", JSONArray(history).toString()).apply()
    }

    fun getTotalSongsListened(): Int = prefs.getInt("total_songs_listened", -1)
        .takeIf { it >= 0 } ?: getHistory().size

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString("recent_searches_v1", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentSearch(query: String): List<String> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return getRecentSearches()
        val updated = (listOf(trimmed) + getRecentSearches().filterNot {
            it.equals(trimmed, ignoreCase = true)
        }).take(10)
        saveStringList("recent_searches_v1", updated)
        return updated
    }

    fun removeRecentSearch(query: String): List<String> {
        val updated = getRecentSearches().filterNot { it.equals(query, ignoreCase = true) }
        saveStringList("recent_searches_v1", updated)
        return updated
    }

    fun clearRecentSearches(): List<String> {
        saveStringList("recent_searches_v1", emptyList())
        return emptyList()
    }

    private fun saveStringList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun getTotalListeningMs(): Long = prefs.getLong("total_listening_ms", 0L)

    fun addListeningMs(deltaMs: Long): Long {
        if (deltaMs <= 0L) return getTotalListeningMs()
        val updated = getTotalListeningMs() + deltaMs
        val updatedRecap = CloudSyncCodec.recordMsIntoRecap(readRawRecapMap(), deltaMs)
        prefs.edit()
            .putLong("total_listening_ms", updated)
            .putString(KEY_RECAP_BUCKETS, CloudSyncCodec.mapToJsonString(updatedRecap))
            .apply()
        recordLocalModification()
        return updated
    }

    fun getPlaylistGridView(): Boolean = prefs.getBoolean("playlist_grid_view", true)

    fun setPlaylistGridView(grid: Boolean) {
        prefs.edit().putBoolean("playlist_grid_view", grid).apply()
    }

    fun getThemeMode(): String = prefs.getString("theme_mode", null)
        ?: if (hasCompletedOnboarding()) "dark" else "amoled"
    fun setThemeMode(mode: String, recordModification: Boolean = true) {
        prefs.edit().putString("theme_mode", mode).apply()
        if (recordModification) recordLocalModification()
    }

    fun getAccentId(): String = prefs.getString("accent_id", null)
        ?: if (hasCompletedOnboarding()) "cosmic_prism" else "ruby_crimson"
    fun setAccentId(id: String, recordModification: Boolean = true) {
        prefs.edit().putString("accent_id", id).apply()
        if (recordModification) recordLocalModification()
    }

    fun getAudioQuality(): String = prefs.getString("audio_quality", "High") ?: "High"
    fun setAudioQuality(q: String, recordModification: Boolean = true) {
        prefs.edit().putString("audio_quality", q).apply()
        if (recordModification) recordLocalModification()
    }

    fun isGlassEnabled(): Boolean = prefs.getBoolean("glass_effects", true)
    fun setGlassEnabled(enabled: Boolean, recordModification: Boolean = true) {
        prefs.edit().putBoolean("glass_effects", enabled).apply()
        if (recordModification) recordLocalModification()
    }

    fun isBatterySaver(): Boolean = prefs.getBoolean("battery_saver", false)
    fun setBatterySaver(enabled: Boolean, recordModification: Boolean = true) {
        prefs.edit().putBoolean("battery_saver", enabled).apply()
        if (recordModification) recordLocalModification()
    }

    fun isLyricsEnabled(): Boolean = prefs.getBoolean("lyrics_enabled", true)
    fun setLyricsEnabled(enabled: Boolean, recordModification: Boolean = true) {
        prefs.edit().putBoolean("lyrics_enabled", enabled).apply()
        if (recordModification) recordLocalModification()
    }

    // --- Cloud Profile Cache & Sync Timestamps ---

    fun cacheUserProfile(profile: CloudUserProfile) {
        val obj = JSONObject().apply {
            put("uid", profile.uid)
            put("displayName", profile.displayName)
            put("email", profile.email)
            if (!profile.photoUrl.isNullOrBlank()) put("photoURL", profile.photoUrl)
        }
        prefs.edit().putString(KEY_CACHED_PROFILE, obj.toString()).apply()
    }

    fun getCachedUserProfile(): CloudUserProfile? {
        val raw = prefs.getString(KEY_CACHED_PROFILE, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val uid = obj.optString("uid")
            if (uid.isBlank()) return null
            CloudUserProfile(
                uid = uid,
                displayName = obj.optString("displayName", "Breeze Listener"),
                email = obj.optString("email", ""),
                photoUrl = obj.optString("photoURL").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearCachedUserProfile() {
        prefs.edit().remove(KEY_CACHED_PROFILE).apply()
    }

    fun getLastModifiedAt(): Long = prefs.getLong(KEY_LAST_MODIFIED_AT, 0L)

    fun setLastModifiedAt(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_MODIFIED_AT, timestampMs).apply()
    }

    fun recordLocalModification(timestampMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_MODIFIED_AT, timestampMs).apply()
    }

    fun getLastSyncedAt(): Long = prefs.getLong(KEY_LAST_SYNCED_AT, 0L)

    fun setLastSyncedAt(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNCED_AT, timestampMs).apply()
    }

    // --- Cloud Export / Import (Breeze Firestore schema) ---

    fun exportPlaylistsForCloud(): MutableMap<String, MutableMap<String, Any?>> {
        val importedFromMap = readStringMap(KEY_PLAYLIST_IMPORTED_FROM)
        val out = linkedMapOf<String, MutableMap<String, Any?>>()
        for (pl in getPlaylists()) {
            val entry = linkedMapOf<String, Any?>(
                "id" to pl.id,
                "name" to pl.name,
                "createdAt" to pl.createdAt,
                "songs" to pl.songs.map { CloudSyncCodec.encodeSongMap(it) }
            )
            importedFromMap[pl.id]?.let { entry["importedFrom"] = it }
            out[pl.id] = entry
        }
        return out
    }

    fun importPlaylistsFromCloud(items: Map<String, Map<String, Any?>>) {
        val list = mutableListOf<UserPlaylist>()
        val importedFromMap = linkedMapOf<String, String>()
        for ((key, raw) in items) {
            val id = raw["id"]?.toString()?.takeIf { it.isNotBlank() } ?: key
            val name = raw["name"]?.toString()?.takeIf { it.isNotBlank() } ?: "Playlist"
            val createdAt = CloudSyncCodec.extractTimestampMillis(raw["createdAt"]).let {
                if (it > 0L) it else System.currentTimeMillis()
            }
            val songsRaw = CloudSyncCodec.asMapList(raw["songs"])
            val songs = songsRaw.mapNotNull { CloudSyncCodec.decodeSongMap(it) }
            val importedFrom = raw["importedFrom"]?.toString()?.takeIf { it.isNotBlank() }
            if (importedFrom != null) {
                importedFromMap[id] = importedFrom
            }
            list.add(UserPlaylist(id = id, name = name, createdAt = createdAt, songs = songs))
        }
        list.sortByDescending { it.createdAt }
        writeStringMap(KEY_PLAYLIST_IMPORTED_FROM, importedFromMap)
        savePlaylists(list, recordModification = false)
    }

    @Synchronized
    fun exportFavoritesForCloud(): MutableMap<String, MutableMap<String, Any?>> {
        val dates = readTimestampMap(KEY_FAVORITE_DATES)
        val out = linkedMapOf<String, MutableMap<String, Any?>>()
        for ((index, song) in orderedLikes(dates).withIndex()) {
            // Firestore maps have no insertion order. Never turn an unknown date
            // into the time of this sync, which could put old likes ahead of new ones.
            out[song.id] = CloudSyncCodec.encodeSongMap(song, dateAdded = dates[song.id]).apply {
                put("likeOrder", index)
            }
        }
        return out
    }

    @Synchronized
    fun importFavoritesFromCloud(
        merged: Map<String, Map<String, Any?>>,
        snapshot: Map<String, Map<String, Any?>>
    ) {
        val items = reconcileLikes(merged, snapshot, exportFavoritesForCloud())
        val dates = linkedMapOf<String, Long>()
        val order = mutableMapOf<String, Long>()
        val songs = items.mapNotNull { (key, raw) ->
            val song = CloudSyncCodec.decodeSongMap(raw, fallbackId = key) ?: return@mapNotNull null
            val added = likeMillis(raw["dateAdded"])
            if (added > 0L) dates[song.id] = added
            order[song.id] = raw["likeOrder"]?.toString()?.toLongOrNull()?.takeIf { it >= 0L }
                ?: Long.MAX_VALUE
            song
        }
        saveLikes(songs.newestFirst(dates, order), dates)
    }

    fun exportHistoryForCloud(): MutableList<MutableMap<String, Any?>> {
        val timestamps = readTimestampMap(KEY_HISTORY_TIMESTAMPS)
        val history = getHistory().take(50)
        return history.map { item ->
            CloudSyncCodec.encodeSongMap(item, timestamp = timestamps[item.id])
        }.toMutableList()
    }

    fun importHistoryFromCloud(items: List<Map<String, Any?>>) {
        val sorted = items.sortedByDescending { CloudSyncCodec.extractTimestampMillis(it["timestamp"]) }
            .take(50)
        val timestamps = linkedMapOf<String, Long>()
        val decoded = mutableListOf<MediaItem>()
        val seen = HashSet<String>()
        for (raw in sorted) {
            val song = CloudSyncCodec.decodeSongMap(raw) ?: continue
            if (!seen.add(song.id)) continue
            val ts = CloudSyncCodec.extractTimestampMillis(raw["timestamp"])
            if (ts > 0L) timestamps[song.id] = ts
            decoded.add(song)
        }
        writeTimestampMap(KEY_HISTORY_TIMESTAMPS, timestamps)
        writeMediaList("history", decoded)
    }

    fun exportPlayCountsForCloud(): MutableMap<String, MutableMap<String, Any?>> {
        val map = loadPlayCountsMap()
        val out = linkedMapOf<String, MutableMap<String, Any?>>()
        for ((id, entry) in map) {
            out[id] = CloudSyncCodec.encodeSongMap(entry.item).apply {
                put("count", entry.count)
                put("lastPlayedAt", entry.lastPlayedAt)
            }
        }
        return out
    }

    fun importPlayCountsFromCloud(items: Map<String, Map<String, Any?>>) {
        val current = loadPlayCountsMap()
        for ((key, raw) in items) {
            val song = CloudSyncCodec.decodeSongMap(raw, fallbackId = key) ?: continue
            val remoteCount = (raw["count"] as? Number)?.toInt() ?: 0
            val remoteTime = CloudSyncCodec.extractTimestampMillis(raw["lastPlayedAt"])
            val existing = current[song.id]
            if (existing != null) {
                val mergedCount = max(existing.count, remoteCount)
                val mergedTime = max(existing.lastPlayedAt, remoteTime)
                val mergedItem = MediaItem(
                    id = song.id,
                    title = if (remoteCount > existing.count) song.title else existing.item.title,
                    artist = if (remoteCount > existing.count) song.artist else existing.item.artist,
                    artUri = existing.item.artUri ?: song.artUri,
                    duration = existing.item.duration ?: song.duration
                )
                current[song.id] = PlayCountEntry(mergedItem, mergedCount, mergedTime)
            } else if (remoteCount > 0 || remoteTime > 0L) {
                current[song.id] = PlayCountEntry(song, max(1, remoteCount), remoteTime)
            }
        }
        savePlayCountsMap(current)
    }

    fun exportPinnedForCloud(): MutableMap<String, MutableMap<String, Any?>> {
        val map = CloudSyncCodec.jsonStringToMap(prefs.getString(KEY_CLOUD_PINNED, null))
        return CloudSyncCodec.asNestedMap(map)
    }

    fun importPinnedFromCloud(items: Map<String, Map<String, Any?>>) {
        prefs.edit().putString(KEY_CLOUD_PINNED, CloudSyncCodec.mapToJsonString(items)).apply()
    }

    fun getSmartPlaylistBlacklistSet(): Set<String> =
        exportSmartBlacklistForCloud().toSet()

    @Synchronized
    fun hideFromSmartPlaylists(videoId: String) {
        if (videoId.isBlank()) return
        val restored = idSet(KEY_RESTORED_MIX_IDS)
        if (videoId in restored) prefs.edit().putStringSet(KEY_RESTORED_MIX_IDS, restored - videoId).apply()
        val current = exportSmartBlacklistForCloud()
        if (!current.contains(videoId)) {
            current.add(videoId)
            prefs.edit().putString(KEY_CLOUD_SMART_BLACKLIST, CloudSyncCodec.listToJsonString(current)).apply()
            recordLocalModification()
        }
    }

    fun restoreSmartPlaylistBlacklist() {
        prefs.edit().remove(KEY_CLOUD_SMART_BLACKLIST).remove(KEY_KEEP_HIDDEN).apply()
        recordLocalModification()
    }

    fun getHistoryTimestampsSnapshot(): Map<String, Long> =
        readTimestampMap(KEY_HISTORY_TIMESTAMPS)

    fun getAllKnownDurationsMs(): Map<String, Long> {
        val out = HashMap<String, Long>()
        fun collect(list: List<MediaItem>) {
            for (item in list) {
                val dur = item.duration
                if (dur != null && dur > 0L) out.putIfAbsent(item.id, dur)
            }
        }
        collect(getHistory())
        collect(getLikedSongs())
        for (pl in getPlaylists()) collect(pl.songs)
        return out
    }

    fun exportSmartBlacklistForCloud(): MutableList<String> {
        val raw = prefs.getString(KEY_CLOUD_SMART_BLACKLIST, null) ?: return mutableListOf()
        return CloudSyncCodec.jsonStringToList(raw).mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }.toMutableList()
    }

    @Synchronized
    fun importSmartBlacklistFromCloud(items: List<String>) {
        val merged = (exportSmartBlacklistForCloud() + filterRestoredMixTracks(items)).distinct()
        prefs.edit().putString(KEY_CLOUD_SMART_BLACKLIST, CloudSyncCodec.listToJsonString(merged)).apply()
    }

    fun exportSmartPlaylistsForCloud(): MutableMap<String, Any?> {
        val preserved = CloudSyncCodec.jsonStringToMap(prefs.getString(KEY_CLOUD_SMART_PLAYLISTS, null))
        val computed = SmartPlaylistEngine.exportForCloud(this)
        val merged = linkedMapOf<String, Any?>()
        merged.putAll(preserved)
        for ((k, v) in computed) {
            val map = v as? Map<*, *>
            val songs = map?.get("songs") as? List<*>
            if (!songs.isNullOrEmpty() || !merged.containsKey(k)) {
                merged[k] = v
            }
        }
        return merged
    }

    fun importSmartPlaylistsFromCloud(rawSmart: Map<String, Any?>) {
        prefs.edit().putString(KEY_CLOUD_SMART_PLAYLISTS, CloudSyncCodec.mapToJsonString(rawSmart)).apply()
    }

    /**
     * Restores On Repeat play counts from smart playlists snapshot fallback.
     */
    fun restoreSmartPlaylistsOnRepeat(rawSmart: Map<String, Any?>) {
        val onRepeat = rawSmart["onRepeat"] as? Map<*, *> ?: return
        val songs = CloudSyncCodec.asMapList(onRepeat["songs"])
        if (songs.isEmpty()) return
        val current = loadPlayCountsMap()
        val now = System.currentTimeMillis()
        var modified = false
        for (i in songs.indices) {
            val raw = songs[i]
            val song = CloudSyncCodec.decodeSongMap(raw) ?: continue
            val existing = current[song.id]
            val existingCount = existing?.count ?: 0
            val targetCount = if (existingCount >= 2) existingCount else (songs.size - i + 2)
            val existingTime = existing?.lastPlayedAt ?: 0L
            val lastPlayed = if (existingTime > 0L) existingTime else (now - i * 60_000L)
            current[song.id] = PlayCountEntry(
                item = existing?.item ?: song,
                count = targetCount,
                lastPlayedAt = lastPlayed
            )
            modified = true
        }
        if (modified) savePlayCountsMap(current)
    }

    fun exportSettingsForCloud(): MutableMap<String, Any?> {
        val extra = CloudSyncCodec.jsonStringToMap(prefs.getString(KEY_CLOUD_EXTRA_SETTINGS, null))
        val out = linkedMapOf<String, Any?>()
        out.putAll(extra)
        out["theme_mode"] = getThemeMode()
        out["accent_palette_id"] = getAccentId()
        out["audio_quality"] = getAudioQuality()
        out["glass_effects"] = isGlassEnabled()
        out["battery_saver"] = isBatterySaver()
        out["lyrics_enabled"] = isLyricsEnabled()
        out["total_songs_listened"] = getTotalSongsListened()
        out["total_listening_time"] = getTotalListeningMs()
        out["recap_buckets"] = readRawRecapMap()
        return out
    }

    fun importSettingsFromCloud(
        settings: Map<String, Any?>,
        applyPreferences: Boolean = true
    ) {
        if (applyPreferences) {
            (settings["theme_mode"] as? String)?.let {
                setThemeMode(it, recordModification = false)
            }
            (settings["accent_palette_id"] as? String)?.let {
                setAccentId(it, recordModification = false)
            }
            (settings["audio_quality"] as? String)?.let {
                setAudioQuality(it, recordModification = false)
            }
            (settings["glass_effects"] as? Boolean)?.let {
                setGlassEnabled(it, recordModification = false)
            }
            (settings["battery_saver"] as? Boolean)?.let {
                setBatterySaver(it, recordModification = false)
            }
            (settings["lyrics_enabled"] as? Boolean)?.let {
                setLyricsEnabled(it, recordModification = false)
            }
        }

        val incomingSongsCount = (settings["total_songs_listened"] as? Number)?.toInt()
        if (incomingSongsCount != null && incomingSongsCount > getTotalSongsListened()) {
            prefs.edit().putInt("total_songs_listened", incomingSongsCount).apply()
        }

        val incomingListeningTime = (settings["total_listening_time"] as? Number)?.toLong()
        if (incomingListeningTime != null && incomingListeningTime > getTotalListeningMs()) {
            prefs.edit().putLong("total_listening_ms", incomingListeningTime).apply()
        }

        val incomingRecap = settings["recap_buckets"] as? Map<*, *>
        if (incomingRecap != null) {
            val mergedRecap = CloudSyncCodec.mergeRecapMaps(readRawRecapMap(), incomingRecap)
            prefs.edit().putString(KEY_RECAP_BUCKETS, CloudSyncCodec.mapToJsonString(mergedRecap)).apply()
        }

        val handledKeys = setOf(
            "theme_mode",
            "accent_palette_id",
            "audio_quality",
            "glass_effects",
            "battery_saver",
            "total_songs_listened",
            "total_listening_time",
            "recap_buckets"
        )
        val extra = CloudSyncCodec.jsonStringToMap(prefs.getString(KEY_CLOUD_EXTRA_SETTINGS, null))
        for ((k, v) in settings) {
            if (k !in handledKeys) extra[k] = v
        }
        prefs.edit().putString(KEY_CLOUD_EXTRA_SETTINGS, CloudSyncCodec.mapToJsonString(extra)).apply()
    }

    fun clearAllData() {
        clearPlayback()
        prefs.edit().clear().apply()
        likes.value = emptyList()
    }

    fun removeFromHistory(videoId: String): List<MediaItem> {
        val list = getHistory().filterNot { it.id == videoId }
        val timestamps = readTimestampMap(KEY_HISTORY_TIMESTAMPS)
        timestamps.remove(videoId)
        writeTimestampMap(KEY_HISTORY_TIMESTAMPS, timestamps)
        writeMediaList("history", list)
        recordLocalModification()
        return list
    }

    fun getPinnedTrackIds(): Set<String> = exportPinnedForCloud().keys

    fun getPinnedSongs(): List<MediaItem> {
        val raw = exportPinnedForCloud()
        if (raw.isEmpty()) return emptyList()
        return raw.entries
            .mapNotNull { (key, value) ->
                val item = CloudSyncCodec.decodeSongMap(value, fallbackId = key) ?: return@mapNotNull null
                val pinnedAt = CloudSyncCodec.extractTimestampMillis(value["pinnedAt"])
                    .takeIf { it > 0L }
                    ?: CloudSyncCodec.extractTimestampMillis(value["dateAdded"])
                item to pinnedAt
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun togglePinTrack(song: MediaItem): Pair<Boolean, Set<String>> {
        val current = exportPinnedForCloud()
        val nowPinned = if (current.containsKey(song.id)) {
            current.remove(song.id)
            false
        } else {
            current[song.id] = CloudSyncCodec.encodeSongMap(song).apply {
                put("pinnedAt", System.currentTimeMillis())
            }
            true
        }
        importPinnedFromCloud(current)
        recordLocalModification()
        return nowPinned to current.keys
    }

    fun getNotInterestedIds(): Set<String> {
        val raw = prefs.getString(KEY_NOT_INTERESTED, null) ?: return emptySet()
        return CloudSyncCodec.jsonStringToList(raw)
            .mapNotNull { it?.toString()?.takeIf { id -> id.isNotBlank() } }
            .toSet()
    }

    private fun idSet(key: String) = prefs.getStringSet(key, emptySet()).orEmpty()

    fun markNotInterested(song: MediaItem): Set<String> {
        val current = getNotInterestedIds()
        if (song.id.isBlank()) return current
        val updated = current + song.id
        val edit = prefs.edit()
            .putString(KEY_NOT_INTERESTED, CloudSyncCodec.listToJsonString(updated.toList()))
            .putString(KEY_HIDDEN_TRACK + song.id, encodeMediaItem(song).toString())
        if (song.id !in current && song.id in getSmartPlaylistBlacklistSet()) {
            edit.putStringSet(KEY_KEEP_HIDDEN, idSet(KEY_KEEP_HIDDEN) + song.id)
        }
        edit.apply()
        hideFromSmartPlaylists(song.id)
        return updated
    }

    // Older installs and local backups only kept IDs. Resolve those offline where possible.
    fun hiddenTrackDetails(ids: Set<String>): Map<String, MediaItem> {
        val found = mutableMapOf<String, MediaItem>()
        for (id in ids) {
            val raw = prefs.getString(KEY_HIDDEN_TRACK + id, null) ?: continue
            runCatching { parseMediaItem(JSONObject(raw)) }.getOrNull()?.let { found[id] = it }
        }
        if (found.size < ids.size) {
            val known = sequence {
                yieldAll(getHistory())
                yieldAll(getPinnedSongs())
                yieldAll(getLikedSongs())
                yieldAll(getAllPlayCounts().map { it.item })
                for (playlist in getPlaylists()) yieldAll(playlist.songs)
                yieldAll(readMoments().map { it.track })
            }
            for (song in known) {
                if (song.id in ids) found.putIfAbsent(song.id, song)
                if (found.size == ids.size) break
            }
        }
        return found
    }

    @Synchronized
    fun restoreNotInterested(ids: Set<String>): Set<String> {
        val current = getNotInterestedIds()
        val restored = current.intersect(ids)
        if (restored.isEmpty()) return current
        val remaining = current - restored
        val keepHidden = idSet(KEY_KEEP_HIDDEN)
        val restoreInMixes = restored - keepHidden
        val blacklist = exportSmartBlacklistForCloud().filterNot { it in restoreInMixes }
        val edit = prefs.edit()
            .putString(KEY_NOT_INTERESTED, CloudSyncCodec.listToJsonString(remaining.toList()))
            .putString(KEY_CLOUD_SMART_BLACKLIST, CloudSyncCodec.listToJsonString(blacklist))
            .putStringSet(KEY_KEEP_HIDDEN, keepHidden - restored)
            .putStringSet(KEY_RESTORED_MIX_IDS, idSet(KEY_RESTORED_MIX_IDS) + restoreInMixes)
        restored.forEach { edit.remove(KEY_HIDDEN_TRACK + it) }
        edit.apply()
        recordLocalModification()
        return remaining
    }

    // Ignore stale cloud entries until the user explicitly hides a track again.
    fun filterRestoredMixTracks(ids: List<String>): List<String> {
        val restored = idSet(KEY_RESTORED_MIX_IDS)
        return ids.filterNot { it in restored }
    }

    fun clearHiddenTrackCache() {
        val edit = prefs.edit().remove(KEY_KEEP_HIDDEN).remove(KEY_RESTORED_MIX_IDS)
        prefs.all.keys.filter { it.startsWith(KEY_HIDDEN_TRACK) }.forEach { edit.remove(it) }
        edit.apply()
    }

    fun musicTaste(): MusicTaste = MusicTaste(
        prefs.getStringSet("taste_genres", emptySet()).orEmpty().sorted(),
        prefs.getStringSet("taste_artists", emptySet()).orEmpty().sorted()
    )

    fun saveMusicTaste(taste: MusicTaste) {
        prefs.edit().putStringSet("taste_genres", taste.genres.toSet())
            .putStringSet("taste_artists", taste.artists.toSet())
            .remove("taste_related_artists").remove("home_shelves_v1").remove(KEY_HOME_FEED_REFRESH_AT).apply()
    }

    fun relatedTasteArtists(): Set<String> =
        prefs.getStringSet("taste_related_artists", emptySet()).orEmpty()

    fun saveRelatedTasteArtists(artists: Set<String>) {
        prefs.edit().putStringSet("taste_related_artists", artists).apply()
    }

    fun musicLanguage() = MusicLanguage.from(prefs.getString("music_language", null))
    fun setMusicLanguage(language: MusicLanguage) {
        prefs.edit().putString("music_language", language.code).apply()
    }

    private fun shelfKey(language: MusicLanguage) = if (language == MusicLanguage.PERSONAL) "home_shelves_v1" else "home_shelves_v4_" + language.code

    fun readHomeShelves(language: MusicLanguage = MusicLanguage.PERSONAL): Map<String, List<MediaItem>> = runCatching {
        val root = JSONObject(prefs.getString(shelfKey(language), null) ?: return emptyMap())
        val blocked = getNotInterestedIds()
        root.keys().asSequence().associateWith { key ->
            val rows = root.getJSONArray(key)
            List(rows.length()) { parseMediaItem(rows.getJSONObject(it)) }
                .filterNotNull().filterNot { it.id in blocked }
        }.filterValues { it.isNotEmpty() }
    }.getOrDefault(emptyMap())

    fun saveHomeShelves(shelves: Map<String, List<MediaItem>>, language: MusicLanguage = MusicLanguage.PERSONAL) {
        val root = JSONObject()
        for ((key, tracks) in shelves) {
            val rows = JSONArray()
            tracks.take(30).forEach { rows.put(encodeMediaItem(it)) }
            root.put(key, rows)
        }
        prefs.edit().putString(shelfKey(language), root.toString()).apply()
    }

    private fun refreshKey(language: MusicLanguage) =
        if (language == MusicLanguage.PERSONAL) KEY_HOME_FEED_REFRESH_AT
        else KEY_HOME_FEED_REFRESH_AT + language.code + "_audio_v6"

    fun getLastHomeFeedRefreshAtMs(language: MusicLanguage = MusicLanguage.PERSONAL): Long =
        prefs.getLong(refreshKey(language), 0L)

    fun markHomeFeedRefreshed(timestampMs: Long = System.currentTimeMillis(), language: MusicLanguage = MusicLanguage.PERSONAL) {
        prefs.edit().putLong(refreshKey(language), timestampMs).apply()
    }

    fun hasCompletedOnboarding(): Boolean =
        prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun completeOnboarding() {
        // Persist first-run defaults together, preserving restored and manually chosen settings.
        prefs.edit().apply {
            if (!prefs.contains("theme_mode")) putString("theme_mode", getThemeMode())
            if (!prefs.contains("accent_id")) putString("accent_id", getAccentId())
            putBoolean(KEY_ONBOARDING_COMPLETED, true)
        }.apply()
    }

    internal fun readRawRecapMap(): MutableMap<String, Any?> {
        val raw = prefs.getString(KEY_RECAP_BUCKETS, null)
        return CloudSyncCodec.mergeRecapMaps(CloudSyncCodec.jsonStringToMap(raw), null)
    }

    private fun readTimestampMap(key: String): MutableMap<String, Long> {
        val raw = prefs.getString(key, null) ?: return linkedMapOf()
        val parsed = CloudSyncCodec.jsonStringToMap(raw)
        val out = linkedMapOf<String, Long>()
        for ((k, v) in parsed) {
            val num = if (key == KEY_FAVORITE_DATES) likeMillis(v) else (v as? Number)?.toLong() ?: continue
            out[k] = num
        }
        return out
    }

    private fun writeTimestampMap(key: String, map: Map<String, Long>) {
        prefs.edit().putString(key, CloudSyncCodec.mapToJsonString(map)).apply()
    }

    private fun readStringMap(key: String): MutableMap<String, String> {
        val raw = prefs.getString(key, null) ?: return linkedMapOf()
        val parsed = CloudSyncCodec.jsonStringToMap(raw)
        val out = linkedMapOf<String, String>()
        for ((k, v) in parsed) {
            val str = v?.toString()?.takeIf { it.isNotBlank() } ?: continue
            out[k] = str
        }
        return out
    }

    private fun writeStringMap(key: String, map: Map<String, String>) {
        prefs.edit().putString(key, CloudSyncCodec.mapToJsonString(map)).apply()
    }

    companion object {
        private const val KEY_CACHED_PROFILE = "cloud_cached_profile_v1"
        private const val KEY_LAST_MODIFIED_AT = "last_local_modified_at"
        private const val KEY_LAST_SYNCED_AT = "last_cloud_synced_at"
        private const val KEY_FAVORITE_DATES = "cloud_favorite_dates_v1"
        private const val KEY_HISTORY_TIMESTAMPS = "cloud_history_timestamps_v1"
        private const val KEY_PLAYLIST_IMPORTED_FROM = "cloud_playlist_imported_from_v1"
        private const val KEY_CLOUD_PINNED = "cloud_pinned_v1"
        private const val KEY_CLOUD_SMART_BLACKLIST = "cloud_smart_blacklist_v1"
        private const val KEY_CLOUD_SMART_PLAYLISTS = "cloud_smart_playlists_v1"
        private const val KEY_RECAP_BUCKETS = "recap_buckets_v1"
        private const val KEY_CLOUD_EXTRA_SETTINGS = "cloud_extra_settings_v1"
        private const val KEY_HIDDEN_TRACK = "hidden_track_v1_"
        private const val KEY_KEEP_HIDDEN = "keep_hidden_mix_ids_v1"
        private const val KEY_RESTORED_MIX_IDS = "restored_mix_ids_v1"
        private const val KEY_NOT_INTERESTED = "not_interested_ids_v1"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed_v1"
        private const val KEY_HOME_FEED_REFRESH_AT = "home_feed_refresh_v2_ms"
    }

    private fun readMediaList(key: String): List<MediaItem> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    parseMediaItem(arr.getJSONObject(i))?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeMediaList(key: String, list: List<MediaItem>) {
        val arr = JSONArray()
        for (item in list) arr.put(encodeMediaItem(item))
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun readMoments(): List<AudioMoment> {
        val raw = prefs.getString("audio_moments_v1", null) ?: return emptyList()
        val entries = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (index in 0 until entries.length()) {
                val entry = entries.optJSONObject(index) ?: continue
                val track = parseMediaItem(entry) ?: continue
                runCatching {
                    val memberships = entry.optJSONObject("momentPlaylists")
                    val positions = buildMap<String, Int> {
                        if (memberships != null) for (name in memberships.keys()) {
                            val order = memberships.optInt(name, -1)
                            if (name.isNotBlank() && name.length <= 64 && order >= 0) put(name, order)
                        }
                    }
                    AudioMoment(entry.getString("momentId"), track, entry.optString("name"),
                        entry.getLong("startMs"), entry.optLong("endMs", -1L).takeIf { it >= 0 }, positions)
                }.getOrNull()?.let { add(it) }
            }
        }
    }

    fun writeMoments(moments: List<AudioMoment>) {
        val entries = JSONArray()
        for (moment in moments) {
            entries.put(encodeMediaItem(moment.track).apply {
                put("momentId", moment.id)
                if (moment.playlistPositions.isNotEmpty()) put("momentPlaylists", JSONObject(moment.playlistPositions))
                put("name", moment.name)
                put("startMs", moment.startMs)
                moment.endMs?.let { put("endMs", it) }
            })
        }
        prefs.edit().putString("audio_moments_v1", entries.toString()).apply()
    }

    internal fun encodeMediaItem(item: MediaItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("artist", item.artist)
        put("artUri", item.artUri ?: "")
        if (item.duration != null) put("duration", item.duration)
    }

    private fun parseMediaItem(obj: JSONObject): MediaItem? {
        val id = obj.optString("id")
        if (id.isBlank()) return null
        return MediaItem(
            id = id,
            title = obj.optString("title", "Unknown"),
            artist = obj.optString("artist", "YouTube"),
            artUri = obj.optString("artUri").takeIf { it.isNotBlank() },
            duration = if (obj.has("duration")) obj.optLong("duration") else null
        )
    }
}

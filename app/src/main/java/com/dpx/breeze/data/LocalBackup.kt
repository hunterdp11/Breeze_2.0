package com.dpx.breeze.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStreamReader

data class BackupPreview(
    val createdAt: Long, val playlists: Int, val likes: Int, val history: Int,
    val moments: Int, val downloads: Int
)

data class BackupState(
    val busy: String? = null, val preview: BackupPreview? = null,
    val message: String? = null, val error: Boolean = false
)

internal class BackupProblem(message: String) : IOException(message)

internal class LocalBackup(private val context: Context, private val store: UserLibraryStore) {
    // Explicit portable keys only. Account state, sync clocks, caches and file paths stay local.
    private enum class Kind { LIST, MAP, SET, TEXT, FLAG, INT, LONG, FLOAT, OPTIONAL_MAP }
    private class Section(val prefs: SharedPreferences, val keys: Map<String, Kind>)
    private fun section(name: String, vararg groups: Pair<Kind, String>) = Section(
        context.getSharedPreferences(name, Context.MODE_PRIVATE),
        groups.flatMap { (kind, names) -> names.split(' ').map { it to kind } }.toMap()
    )

    private val sections = mapOf(
        "library" to section("breeze_library_v1",
            Kind.LIST to "playlists followed_artists_v1 liked_songs history audio_moments_v1 play_counts_v1",
            Kind.LIST to "recent_searches_v1 recent_quick_pick_ids home_recordings cloud_smart_blacklist_v1 not_interested_ids_v1",
            Kind.MAP to "cloud_favorite_dates_v1 cloud_history_timestamps_v1 cloud_playlist_imported_from_v1 cloud_pinned_v1 cloud_smart_playlists_v1 recap_buckets_v1",
            Kind.SET to "taste_genres taste_artists taste_related_artists",
            Kind.TEXT to "theme_mode accent_id audio_quality",
            Kind.FLAG to "playlist_grid_view battery_saver lyrics_enabled",
            Kind.INT to "total_songs_listened", Kind.LONG to "total_listening_ms"
        ),
        "equalizer" to section("breeze_equalizer_v1",
            Kind.LIST to "custom_gains_json",
            Kind.TEXT to "selected_preset headset_profile breeze_bass_mode breeze_clarity_mode",
            Kind.FLAG to "eq_enabled prefer_device anti_clipping", Kind.INT to "curve_version",
            Kind.FLOAT to "preamp_db breeze_bass breeze_bass_freq breeze_clarity loudness_db"
        ),
        "playback" to section("breeze_resume_v1", Kind.OPTIONAL_MAP to "current queue")
    )

    class Snapshot(
        val preview: BackupPreview,
        val values: Map<String, Map<String, Any?>>,
        val downloads: List<MediaItem>
    )

    private fun capture() = sections.mapValues { (_, section) ->
        section.prefs.all.filterKeys { it in section.keys }
    }

    fun export(uri: Uri, downloads: List<MediaItem>): BackupPreview {
        val root = JSONObject().put("format", "Breeze").put("version", 1)
            .put("createdAt", System.currentTimeMillis())
        val values = capture()
        sections.forEach { (name, section) ->
            val data = JSONObject()
            val raw = values.getValue(name)
            section.keys.forEach { (key, kind) ->
                val value = raw[key]
                data.put(key, when (kind) {
                    Kind.LIST -> JSONArray(value as? String ?: "[]")
                    Kind.MAP -> JSONObject(value as? String ?: "{}")
                    Kind.SET -> JSONArray(value as? Set<*> ?: emptySet<String>())
                    Kind.OPTIONAL_MAP -> if (value == null) JSONObject.NULL else JSONObject(value as String)
                    else -> value ?: when (key) {
                        "theme_mode" -> store.getThemeMode()
                        "accent_id" -> store.getAccentId()
                        "audio_quality" -> store.getAudioQuality()
                        "playlist_grid_view" -> store.getPlaylistGridView()
                        "battery_saver" -> store.isBatterySaver()
                        "lyrics_enabled" -> store.isLyricsEnabled()
                        "total_songs_listened" -> store.getTotalSongsListened()
                        "total_listening_ms" -> store.getTotalListeningMs()
                        else -> error("Missing setting $key")
                    }
                })
            }
            root.put(name, data)
        }
        root.put("downloads", JSONArray().apply { downloads.forEach { put(store.encodeMediaItem(it)) } })
        val preview = validate(root).preview
        val bytes = root.toString().toByteArray()
        if (bytes.size > MAX_BYTES) throw BackupProblem("Backup exceeds the 16 MB limit.")
        require(uri.scheme == "content")
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
        output.use { it.write(bytes) }
        return preview
    }

    fun read(uri: Uri): Snapshot {
        require(uri.scheme == "content")
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
        return input.use {
            val bounded = object : java.io.FilterInputStream(it) {
                private var remaining = MAX_BYTES
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    val n = super.read(b, off, minOf(len, remaining + 1))
                    if (n > 0) remaining -= n
                    if (remaining < 0) throw BackupProblem("Choose a Breeze backup under 16 MB.")
                    return n
                }
            }
            JsonReader(InputStreamReader(bounded, Charsets.UTF_8.newDecoder())).use { reader ->
                val root = reader.value(0) as JSONObject
                require(reader.peek() == JsonToken.END_DOCUMENT)
                validate(root)
            }
        }
    }

    private fun JsonReader.value(depth: Int): Any {
        require(depth <= 32)
        return when (peek()) {
            JsonToken.BEGIN_OBJECT -> JSONObject().also { obj ->
                beginObject()
                while (hasNext()) {
                    val key = nextName()
                    require(!obj.has(key))
                    obj.put(key, value(depth + 1))
                }
                endObject()
            }
            JsonToken.BEGIN_ARRAY -> JSONArray().also { array ->
                beginArray()
                while (hasNext()) array.put(value(depth + 1))
                endArray()
            }
            JsonToken.NUMBER -> nextString().let { it.toLongOrNull() ?: it.toDouble().also { n -> require(n.isFinite()) } }
            JsonToken.STRING -> nextString()
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.NULL -> { nextNull(); JSONObject.NULL }
            else -> error("Unexpected token")
        }
    }

    private fun JSONObject.number(key: String) = get(key).let {
        require(it is Int || it is Long)
        (it as Number).toLong().also { n -> require(n >= 0) }
    }

    private fun JSONArray.eachObject(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) block(getJSONObject(i))
    }

    private fun song(obj: JSONObject): MediaItem {
        val id = obj.get("id") as String
        require(id.matches(SAFE_ID))
        val art = obj.get("artUri") as String
        require(art.isBlank() || art.startsWith("https://") || art.startsWith("http://"))
        return MediaItem(id = id, title = obj.get("title") as String, artist = obj.get("artist") as String,
            artUri = art.ifBlank { null }, duration = if (obj.has("duration")) obj.number("duration") else null)
    }

    private fun validate(root: JSONObject): Snapshot {
        require(root.get("format") == "Breeze")
        if (root.number("version") != 1L) throw BackupProblem("This backup version is unsupported. Check for a Breeze update.")
        val values = sections.mapValues { (name, section) ->
            val data = root.getJSONObject(name)
            // Version 1 backups created before following artists have no such list.
            if (name == "library" && !data.has("followed_artists_v1")) {
                data.put("followed_artists_v1", JSONArray())
            }
            if (name == "equalizer") {
                upgradeEqualizerSettings(data.keys().asSequence().toSet(), data.opt("selected_preset") as? String) { old, key, preset ->
                    data.put(key, preset ?: data.get(old))
                }
            }
            section.keys.mapValues { (key, kind) ->
                val value = data.get(key)
                when (kind) {
                    Kind.LIST -> (value as JSONArray).toString()
                    Kind.MAP -> (value as JSONObject).toString()
                    Kind.OPTIONAL_MAP -> if (value === JSONObject.NULL) null else (value as JSONObject).toString()
                    Kind.SET -> (value as JSONArray).let { a -> List(a.length()) { a.get(it) as String }.toSet() }
                    Kind.TEXT -> (value as String).also { require(it.length in 1..128) }
                    Kind.FLAG -> value as Boolean
                    Kind.INT -> Math.toIntExact(data.number(key))
                    Kind.LONG -> data.number(key)
                    Kind.FLOAT -> (value as Number).toFloat().also { require(it.isFinite() && it in -1000f..1000f) }
                }
            }
        }
        val library = root.getJSONObject("library")
        require(library.getString("theme_mode") in listOf("system", "light", "dark", "amoled"))
        require(library.getString("audio_quality") in listOf("High", "Medium", "Low"))
        val ids = hashSetOf<String>()
        library.getJSONArray("followed_artists_v1").eachObject { artist ->
            val id = artist.getString("id")
            require(id.startsWith("UC") && id.matches(SAFE_ID) && artist.getString("name").isNotBlank())
            val photo = artist.optString("photo")
            require(photo.isEmpty() || photo.startsWith("https://"))
        }
        library.getJSONArray("playlists").eachObject { playlist ->
            val id = playlist.get("id") as String
            require(id.matches(SAFE_ID) && ids.add(id) && playlist.get("name") is String)
            playlist.number("createdAt")
            playlist.getJSONArray("songs").eachObject { song(it) }
        }
        for (key in listOf("liked_songs", "history", "play_counts_v1", "audio_moments_v1")) {
            library.getJSONArray(key).eachObject { song(it) }
        }
        library.getJSONArray("play_counts_v1").eachObject {
            Math.toIntExact(it.number("count"))
            it.number("lastPlayedAt")
        }
        val moments = hashSetOf<String>()
        library.getJSONArray("audio_moments_v1").eachObject {
            val id = it.get("momentId") as String
            require(id.matches(SAFE_ID) && moments.add(id) && it.get("name") is String)
            val start = it.number("startMs")
            if (it.has("endMs")) require(it.number("endMs") - start >= 1000)
        }
        for (key in listOf("recent_searches_v1", "recent_quick_pick_ids", "home_recordings",
            "cloud_smart_blacklist_v1", "not_interested_ids_v1")) {
            val a = library.getJSONArray(key)
            repeat(a.length()) { require(a.get(it) is String) }
        }
        for (key in listOf("cloud_favorite_dates_v1", "cloud_history_timestamps_v1")) {
            val dates = library.getJSONObject(key)
            dates.keys().forEach { dates.number(it) }
        }
        val sources = library.getJSONObject("cloud_playlist_imported_from_v1")
        sources.keys().forEach { require(sources.get(it) is String) }
        val pins = library.getJSONObject("cloud_pinned_v1")
        pins.keys().forEach { key ->
            require(key.matches(SAFE_ID))
            val pin = pins.getJSONObject(key)
            require(pin.optString("id", key) == key)
            val art = pin.optString("artUri", "")
            require(art.isBlank() || art.startsWith("https://") || art.startsWith("http://"))
        }
        val eq = root.getJSONObject("equalizer").getJSONArray("custom_gains_json")
        require(eq.length() == 10)
        repeat(eq.length()) { require((eq.get(it) as Number).toDouble() in -60.0..60.0) }
        val resume = root.getJSONObject("playback")
        resume.optJSONObject("current")?.let { song(it); it.number("position") }
        resume.optJSONObject("queue")?.let { queue ->
            val tracks = queue.getJSONArray("tracks")
            require(queue.number("index") < tracks.length() && queue.get("radio") is Boolean)
            tracks.eachObject { song(it) }
        }
        val downloads = root.getJSONArray("downloads").let { a ->
            List(a.length()) { song(a.getJSONObject(it)) }
        }
        return Snapshot(BackupPreview(root.number("createdAt"), ids.size, library.getJSONArray("liked_songs").length(),
            library.getJSONArray("history").length(), moments.size, downloads.size), values, downloads)
    }

    fun replace(snapshot: Snapshot) {
        val previous = capture()
        try {
            sections.forEach { (name, section) -> check(section.write(snapshot.values.getValue(name))) }
        } catch (failure: Exception) {
            val reverted = sections.map { (name, section) ->
                runCatching { section.write(previous.getValue(name)) }.getOrDefault(false)
            }
            if (false in reverted) throw BackupProblem("Storage error. Check free space and restore again.")
            throw BackupProblem("Restore failed. Your previous data was kept.")
        }
        store.clearHiddenTrackCache()
        store.recordLocalModification()
        sections.getValue("library").prefs.edit().remove("home_shelves_v1").remove("home_feed_refresh_v2_ms").apply()
    }

    private fun Section.write(values: Map<String, Any?>): Boolean {
        val edit = prefs.edit()
        for (key in keys.keys) when (val v = values[key]) {
            null -> edit.remove(key)
            is String -> edit.putString(key, v)
            is Boolean -> edit.putBoolean(key, v)
            is Int -> edit.putInt(key, v)
            is Long -> edit.putLong(key, v)
            is Float -> edit.putFloat(key, v)
            is Set<*> -> edit.putStringSet(key, v.filterIsInstance<String>().toSet())
            else -> error("Unsupported value")
        }
        return edit.commit()
    }

    private companion object {
        const val MAX_BYTES = 16 * 1024 * 1024
        val SAFE_ID = Regex("[A-Za-z0-9_-]{1,160}")
    }
}

package com.dpx.breeze.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.random.Random

enum class SmartPlaylistType(
    val cloudKey: String,
    val title: String,
    val badgeLabel: String,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val algorithmDescription: String
) {
    ON_REPEAT(
        cloudKey = "onRepeat",
        title = "On Repeat",
        badgeLabel = "HEAVY ROTATION",
        accentPrimary = Color(0xFFFF3366),
        accentSecondary = Color(0xFFFF6B00),
        algorithmDescription = "Live-ranked from your most played tracks with 2 or more plays. Sorted by total play count with recency as a tie-breaker."
    ),
    FORGOTTEN_FAVORITES(
        cloudKey = "forgottenFavorites",
        title = "Forgotten Favorites",
        badgeLabel = "TIME CAPSULE",
        accentPrimary = Color(0xFFFFB300),
        accentSecondary = Color(0xFFFF6F00),
        algorithmDescription = "Surfaces liked songs and past favorites you have not replayed recently (over 14 days), while filtering out your current top 8 heavy-rotation tracks."
    ),
    REDISCOVERY_MIX(
        cloudKey = "rediscoveryMix",
        title = "Rediscovery Mix",
        badgeLabel = "DISCOVERY MIX",
        accentPrimary = Color(0xFF9D4EDD),
        accentSecondary = Color(0xFF00C4FF),
        algorithmDescription = "A daily-seeded reshuffle of your listening history and deeper library cuts—designed to bring back great tracks you might otherwise overlook."
    )
}

@Immutable
data class SmartTrackItem(
    val item: MediaItem,
    val playCount: Int,
    val lastPlayedAt: Long,
    val isLiked: Boolean,
    val metricBadge: String?
)

@Immutable
data class SmartPlaylist(
    val type: SmartPlaylistType,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val tracks: List<SmartTrackItem>,
    val totalDurationMs: Long,
    val highlightLabel: String,
    val highlightValue: String,
    val isCustomShuffled: Boolean = false
) {
    val songs: List<MediaItem>
        get() = tracks.map { it.item }

    val isEmpty: Boolean
        get() = tracks.isEmpty()
}

/**
 * Computes Breeze's 3 signature Smart Playlists (`On Repeat`, `Forgotten Favorites`,
 * `Rediscovery Mix`) using play counts, time-decay weighting, and daily shuffling.
 *
 * @author DpX9
 */
object SmartPlaylistEngine {
    private const val BREEZE_AUTHORSHIP = "Breeze Smart Playlists / DpX9"


    private const val MAX_TRACKS_PER_MIX = 50
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
    private const val SEVEN_DAYS_MS = 7L * ONE_DAY_MS
    private const val FOURTEEN_DAYS_MS = 14L * ONE_DAY_MS

    fun buildAll(
        store: UserLibraryStore,
        rediscoverySalt: Int = 0
    ): List<SmartPlaylist> {
        val nowMs = System.currentTimeMillis()
        val blacklist = store.getSmartPlaylistBlacklistSet()
        val playCountsList = store.getAllPlayCounts()
        val playCountsById = playCountsList.associateBy { it.item.id }
        val likedSongs = store.getLikedSongs()
        val likedIds = likedSongs.map { it.id }.toSet()
        val history = store.getHistory()
        val historyTimestamps = store.getHistoryTimestampsSnapshot()
        val playlistDurations = store.getAllKnownDurationsMs()

        fun resolveItem(base: MediaItem): MediaItem {
            val dur = base.duration?.takeIf { it > 0L }
                ?: playCountsById[base.id]?.item?.duration?.takeIf { it > 0L }
                ?: playlistDurations[base.id]
            return if (dur != null && dur > 0L && base.duration != dur) {
                base.copy(duration = dur)
            } else {
                base
            }
        }

        val onRepeat = buildOnRepeat(
            playCountsList = playCountsList,
            blacklist = blacklist,
            likedIds = likedIds,
            resolveItem = ::resolveItem
        )

        val top8Ids = onRepeat.tracks.take(8).map { it.item.id }.toSet()

        val forgotten = buildForgottenFavorites(
            nowMs = nowMs,
            likedSongs = likedSongs,
            history = history,
            historyTimestamps = historyTimestamps,
            playCountsById = playCountsById,
            top8Ids = top8Ids,
            blacklist = blacklist,
            resolveItem = ::resolveItem
        )

        val rediscovery = buildRediscoveryMix(
            history = history,
            historyTimestamps = historyTimestamps,
            playCountsList = playCountsList,
            playCountsById = playCountsById,
            likedIds = likedIds,
            blacklist = blacklist,
            shuffleSalt = rediscoverySalt,
            resolveItem = ::resolveItem
        )

        return listOf(onRepeat, forgotten, rediscovery).filter { !it.isEmpty }
    }

    private fun buildOnRepeat(
        playCountsList: List<PlayCountEntry>,
        blacklist: Set<String>,
        likedIds: Set<String>,
        resolveItem: (MediaItem) -> MediaItem
    ): SmartPlaylist {
        val ranked = playCountsList
            .filter { it.item.id.isNotBlank() && it.count >= 2 && it.item.id !in blacklist }
            .sortedWith(
                compareByDescending<PlayCountEntry> { it.count }
                    .thenByDescending { it.lastPlayedAt }
            )
            .take(MAX_TRACKS_PER_MIX)

        val tracks = ranked.map { entry ->
            val resolved = resolveItem(entry.item)
            SmartTrackItem(
                item = resolved,
                playCount = entry.count,
                lastPlayedAt = entry.lastPlayedAt,
                isLiked = resolved.id in likedIds,
                metricBadge = "${entry.count} plays"
            )
        }

        val totalPlays = ranked.sumOf { it.count }
        val totalDur = computeTotalDurationMs(tracks.map { it.item })

        return SmartPlaylist(
            type = SmartPlaylistType.ON_REPEAT,
            title = SmartPlaylistType.ON_REPEAT.title,
            subtitle = if (tracks.isEmpty()) {
                "Replay songs 2+ times to build heavy rotation"
            } else {
                "${tracks.size} tracks in heavy rotation"
            },
            badgeLabel = SmartPlaylistType.ON_REPEAT.badgeLabel,
            tracks = tracks,
            totalDurationMs = totalDur,
            highlightLabel = "Rotation Plays",
            highlightValue = if (totalPlays > 0) "$totalPlays plays" else "—"
        )
    }

    private fun buildForgottenFavorites(
        nowMs: Long,
        likedSongs: List<MediaItem>,
        history: List<MediaItem>,
        historyTimestamps: Map<String, Long>,
        playCountsById: Map<String, PlayCountEntry>,
        top8Ids: Set<String>,
        blacklist: Set<String>,
        resolveItem: (MediaItem) -> MediaItem
    ): SmartPlaylist {
        val seen = HashSet<String>()
        val favorites = mutableListOf<MediaItem>()
        for (fav in likedSongs) {
            if (fav.id.isNotBlank() && fav.id !in blacklist && seen.add(fav.id)) {
                favorites.add(fav)
            }
        }
        val historyCandidates = mutableListOf<MediaItem>()
        for (h in history) {
            if (h.id.isNotBlank() && h.id !in blacklist && seen.add(h.id)) {
                historyCandidates.add(h)
            }
        }

        fun getLastPlayed(song: MediaItem): Long {
            val pc = playCountsById[song.id]?.lastPlayedAt ?: 0L
            if (pc > 0L) return pc
            return historyTimestamps[song.id] ?: 0L
        }

        val strictFavs = mutableListOf<MediaItem>()
        val relaxedFavs = mutableListOf<MediaItem>()
        for (fav in favorites) {
            if (fav.id in top8Ids) continue
            val lp = getLastPlayed(fav)
            val age = nowMs - lp
            when {
                lp == 0L || age > FOURTEEN_DAYS_MS -> strictFavs.add(fav)
                age > ONE_DAY_MS -> relaxedFavs.add(fav)
            }
        }

        val forgottenHist = mutableListOf<MediaItem>()
        for (h in historyCandidates) {
            if (h.id in top8Ids) continue
            val lp = getLastPlayed(h)
            if (lp == 0L || (nowMs - lp) > SEVEN_DAYS_MS) {
                forgottenHist.add(h)
            }
        }

        val oldestFirst = compareBy<MediaItem> { getLastPlayed(it) }
        strictFavs.sortWith(oldestFirst)
        relaxedFavs.sortWith(oldestFirst)
        forgottenHist.sortWith(oldestFirst)

        val chosen: List<MediaItem> = when {
            strictFavs.isNotEmpty() || relaxedFavs.isNotEmpty() || forgottenHist.isNotEmpty() ->
                (strictFavs + relaxedFavs + forgottenHist).take(MAX_TRACKS_PER_MIX)
            favorites.isNotEmpty() ->
                favorites.sortedWith(oldestFirst).take(MAX_TRACKS_PER_MIX)
            historyCandidates.isNotEmpty() ->
                historyCandidates.sortedWith(oldestFirst).take(MAX_TRACKS_PER_MIX)
            else -> emptyList()
        }

        val likedSet = likedSongs.map { it.id }.toSet()
        val tracks = chosen.map { raw ->
            val resolved = resolveItem(raw)
            val lp = getLastPlayed(raw)
            val pc = playCountsById[raw.id]?.count ?: 0
            val badge = formatForgottenAgeBadge(nowMs, lp, isLiked = resolved.id in likedSet)
            SmartTrackItem(
                item = resolved,
                playCount = pc,
                lastPlayedAt = lp,
                isLiked = resolved.id in likedSet,
                metricBadge = badge
            )
        }

        val likedGemsCount = tracks.count { it.isLiked }
        val totalDur = computeTotalDurationMs(tracks.map { it.item })

        return SmartPlaylist(
            type = SmartPlaylistType.FORGOTTEN_FAVORITES,
            title = SmartPlaylistType.FORGOTTEN_FAVORITES.title,
            subtitle = if (tracks.isEmpty()) {
                "Like songs or build history to unlock gems"
            } else {
                "${tracks.size} gems waiting to be replayed"
            },
            badgeLabel = SmartPlaylistType.FORGOTTEN_FAVORITES.badgeLabel,
            tracks = tracks,
            totalDurationMs = totalDur,
            highlightLabel = "Vault Gems",
            highlightValue = if (likedGemsCount > 0) "$likedGemsCount liked" else "${tracks.size} cuts"
        )
    }

    private fun buildRediscoveryMix(
        history: List<MediaItem>,
        historyTimestamps: Map<String, Long>,
        playCountsList: List<PlayCountEntry>,
        playCountsById: Map<String, PlayCountEntry>,
        likedIds: Set<String>,
        blacklist: Set<String>,
        shuffleSalt: Int,
        resolveItem: (MediaItem) -> MediaItem
    ): SmartPlaylist {
        val seen = HashSet<String>()
        val pool = mutableListOf<MediaItem>()

        for (h in history) {
            if (h.id.isNotBlank() && h.id !in blacklist && seen.add(h.id)) {
                pool.add(h)
            }
        }
        // Enrich pool with deeper play-count tracks if history has room
        if (pool.size < MAX_TRACKS_PER_MIX) {
            for (pc in playCountsList) {
                if (pc.item.id.isNotBlank() && pc.item.id !in blacklist && seen.add(pc.item.id)) {
                    pool.add(pc.item)
                    if (pool.size >= MAX_TRACKS_PER_MIX * 2) break
                }
            }
        }

        val cal = Calendar.getInstance()
        val seed = cal.get(Calendar.YEAR) * 1000L +
            cal.get(Calendar.DAY_OF_YEAR).toLong() +
            (shuffleSalt * 7919L)

        val shuffled = pool.shuffled(Random(seed)).take(MAX_TRACKS_PER_MIX)

        val tracks = shuffled.map { raw ->
            val resolved = resolveItem(raw)
            val entry = playCountsById[raw.id]
            val lp = entry?.lastPlayedAt ?: historyTimestamps[raw.id] ?: 0L
            val count = entry?.count ?: 0
            val badge = when {
                count >= 2 -> "${count}x played"
                resolved.duration != null && resolved.duration > 0L -> formatShortTrackDuration(resolved.duration)
                else -> "Deep cut"
            }
            SmartTrackItem(
                item = resolved,
                playCount = count,
                lastPlayedAt = lp,
                isLiked = resolved.id in likedIds,
                metricBadge = badge
            )
        }

        val totalDur = computeTotalDurationMs(tracks.map { it.item })

        return SmartPlaylist(
            type = SmartPlaylistType.REDISCOVERY_MIX,
            title = SmartPlaylistType.REDISCOVERY_MIX.title,
            subtitle = if (tracks.isEmpty()) {
                "Listen to more music to craft your daily mix"
            } else {
                "${tracks.size} resurfaced deep cuts"
            },
            badgeLabel = SmartPlaylistType.REDISCOVERY_MIX.badgeLabel,
            tracks = tracks,
            totalDurationMs = totalDur,
            highlightLabel = "Refresh Cadence",
            highlightValue = if (shuffleSalt == 0) "Daily Mix" else "Remixed",
            isCustomShuffled = shuffleSalt > 0
        )
    }

    /**
     * Serializes computed smart playlists into Breeze's cloud schema
     * (`smartPlaylists: { onRepeat, forgottenFavorites, rediscoveryMix }`).
     */
    fun exportForCloud(store: UserLibraryStore): MutableMap<String, Any?> {
        val built = buildAll(store).associateBy { it.type }
        val now = System.currentTimeMillis()
        val out = linkedMapOf<String, Any?>()
        for (type in SmartPlaylistType.entries) {
            val playlist = built[type]
            out[type.cloudKey] = linkedMapOf<String, Any?>(
                "title" to type.title,
                "type" to type.cloudKey,
                "updatedAt" to now,
                "songs" to (playlist?.songs?.map { CloudSyncCodec.encodeSongMap(it) } ?: emptyList<Map<String, Any?>>())
            )
        }
        return out
    }

    private fun computeTotalDurationMs(songs: List<MediaItem>): Long {
        if (songs.isEmpty()) return 0L
        var totalMs = 0L
        var knownCount = 0
        for (song in songs) {
            val dur = song.duration
            if (dur != null && dur >= 30_000L) {
                totalMs += dur
                knownCount++
            }
        }
        if (knownCount == songs.size) return totalMs
        val avgMs = if (knownCount > 0) (totalMs.toDouble() / knownCount).roundToInt().toLong() else 210_000L
        val missingCount = songs.size - knownCount
        return totalMs + (missingCount * avgMs)
    }

    private fun formatForgottenAgeBadge(nowMs: Long, lastPlayedAt: Long, isLiked: Boolean): String {
        if (lastPlayedAt <= 0L) return if (isLiked) "Saved gem" else "Rediscover"
        val days = TimeUnit.MILLISECONDS.toDays((nowMs - lastPlayedAt).coerceAtLeast(0L))
        return when {
            days >= 30 -> "${days / 30}mo ago"
            days >= 7 -> "${days / 7}w ago"
            days >= 1 -> "${days}d ago"
            isLiked -> "Liked gem"
            else -> "Archive"
        }
    }

    private fun formatShortTrackDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "%d:%02d".format(m, s)
    }
}

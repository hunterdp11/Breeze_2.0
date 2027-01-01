package com.dpx.breeze.data

import androidx.compose.runtime.Immutable
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class WrappedScope {
    WEEKLY,
    YEARLY,
    ALL_TIME
}

@Immutable
data class ListeningRankTier(
    val level: Int,
    val title: String,
    val tagline: String,
    val minMinutes: Int,
    val accentHex: Long,
    val insight: String
)

@Immutable
data class ListeningRankProgress(
    val current: ListeningRankTier,
    val next: ListeningRankTier?,
    val minutes: Int,
    val progress: Float,
    val minutesToNext: Int
) {
    val isMaxLevel: Boolean get() = next == null
}

@Immutable
data class ListeningArchetype(
    val code: String,
    val title: String,
    val summary: String,
    val tags: List<String>,
    val accentHex: Long,
    val secondaryHex: Long
)

@Immutable
data class WrappedTrackStat(
    val item: MediaItem,
    val cleanTitle: String,
    val cleanArtist: String,
    val playCount: Int,
    val shareRatio: Float
)

@Immutable
data class WrappedArtistStat(
    val name: String,
    val playCount: Int,
    val sharePercent: Int,
    val shareRatio: Float,
    val sampleArtUri: String?
)

@Immutable
data class WrappedPeriodStats(
    val scope: WrappedScope,
    val periodLabel: String,
    val periodSubtitle: String,
    val badgeLabel: String,
    val defaultPlaylistName: String,
    val year: Int,
    val minutesListened: Int,
    val totalStreams: Int,
    val careerMinutes: Int,
    val topTracks: List<WrappedTrackStat>,
    val playlistTracks: List<MediaItem>,
    val topArtists: List<WrappedArtistStat>,
    val weeklyDayMs: List<Long>,
    val activeDaysCount: Int,
    val highlightDayIndex: Int,
    val rankProgress: ListeningRankProgress,
    val archetype: ListeningArchetype
) {
    val isEmpty: Boolean
        get() = totalStreams == 0 && minutesListened == 0 && playlistTracks.isEmpty()

    val avgMinutesPerPlayLabel: String
        get() = if (totalStreams > 0) {
            String.format(Locale.US, "%.1fm", minutesListened.toFloat() / totalStreams.toFloat())
        } else {
            "0.0m"
        }

    val hoursLabel: String
        get() = String.format(Locale.US, "%.1f", minutesListened / 60f)

    val fullDaysLabel: String
        get() = String.format(Locale.US, "%.1f", minutesListened / 1440f)
}

object ListeningRanks {
    val tiers: List<ListeningRankTier> = listOf(
        ListeningRankTier(
            level = 1,
            title = "First Whisper",
            tagline = "Just tuning into the frequency",
            minMinutes = 0,
            accentHex = 0xFF94A3B8,
            insight = "Every minute tuned in was a fresh discovery. Your sonic horizon is wide open."
        ),
        ListeningRankTier(
            level = 2,
            title = "Drift Listener",
            tagline = "Catching the first groove",
            minMinutes = 60,
            accentHex = 0xFF38BDF8,
            insight = "Your first hour unlocked a steady flow—late-night tracks and easy rhythms are sticking."
        ),
        ListeningRankTier(
            level = 3,
            title = "Beat Seeker",
            tagline = "Building daily momentum",
            minMinutes = 240,
            accentHex = 0xFF2DD4BF,
            insight = "Four hours deep and counting. Your queue is shifting from casual skips to intentional mixes."
        ),
        ListeningRankTier(
            level = 4,
            title = "Tailwind Rider",
            tagline = "Coasts through playlists effortlessly",
            minMinutes = 600,
            accentHex = 0xFF34D399,
            insight = "Ten hours of music in motion—catching seamless transitions between artists and hidden gems."
        ),
        ListeningRankTier(
            level = 5,
            title = "Groove Alchemist",
            tagline = "Crafting signature sonic moods",
            minMinutes = 1200,
            accentHex = 0xFF60A5FA,
            insight = "From daily commutes to focus sessions, your selections carry an unmistakable taste."
        ),
        ListeningRankTier(
            level = 6,
            title = "Storm Chaser",
            tagline = "Unstoppable everyday velocity",
            minMinutes = 2200,
            accentHex = 0xFF818CF8,
            insight = "Heavy rotation hits hard. Music powers your mornings, drives, and everything between."
        ),
        ListeningRankTier(
            level = 7,
            title = "Frequency Nomad",
            tagline = "Always plugged into the wave",
            minMinutes = 3600,
            accentHex = 0xFFA78BFA,
            insight = "Sixty hours of pure sound—your headphones know more about your week than anyone."
        ),
        ListeningRankTier(
            level = 8,
            title = "Bass Sovereign",
            tagline = "Commanding serious airwaves",
            minMinutes = 5200,
            accentHex = 0xFFC084FC,
            insight = "You curated a universe of sound, turning ordinary moments into cinematic scenes."
        ),
        ListeningRankTier(
            level = 9,
            title = "Vibe Architect",
            tagline = "Master builder of atmosphere",
            minMinutes = 7000,
            accentHex = 0xFFF472B6,
            insight = "Seven thousand minutes strong. You do not just play songs—you sculpt atmospheres."
        ),
        ListeningRankTier(
            level = 10,
            title = "Harmony Titan",
            tagline = "Heavyweight marathon listener",
            minMinutes = 8500,
            accentHex = 0xFFFB7185,
            insight = "Crossing 8,500 minutes puts you in rare company—unflinching dedication to immersion."
        ),
        ListeningRankTier(
            level = 11,
            title = "Breeze Legend",
            tagline = "Elite household name in Breeze",
            minMinutes = 12000,
            accentHex = 0xFFFBBF24,
            insight = "Two hundred hours of nonstop rhythm. Your library reads like a hall-of-fame catalogue."
        ),
        ListeningRankTier(
            level = 12,
            title = "Audio Cosmologist",
            tagline = "Living in a universe of sound",
            minMinutes = 18000,
            accentHex = 0xFFF59E0B,
            insight = "Three hundred hours and zero slowdown. Every mood and mix orbits around your queue."
        ),
        ListeningRankTier(
            level = 13,
            title = "Astral Conductor",
            tagline = "Steering galaxies of melody",
            minMinutes = 26000,
            accentHex = 0xFFFB923C,
            insight = "Over 430 hours tuned in—music is not background here, it is your soundtrack."
        ),
        ListeningRankTier(
            level = 14,
            title = "Sonic Deity",
            tagline = "Transcendent endgame prestige",
            minMinutes = 40000,
            accentHex = 0xFF38BDF8,
            insight = "Music is the operating system of your day. Maximum prestige unlocked."
        )
    )

    fun forMinutes(minutes: Int): ListeningRankProgress {
        val safeMins = max(0, minutes)
        var idx = 0
        for (i in tiers.indices.reversed()) {
            if (safeMins >= tiers[i].minMinutes) {
                idx = i
                break
            }
        }
        val current = tiers[idx]
        val next = tiers.getOrNull(idx + 1)
        if (next == null) {
            return ListeningRankProgress(
                current = current,
                next = null,
                minutes = safeMins,
                progress = 1f,
                minutesToNext = 0
            )
        }
        val span = max(1, next.minMinutes - current.minMinutes)
        val rawProgress = (safeMins - current.minMinutes).toFloat() / span.toFloat()
        return ListeningRankProgress(
            current = current,
            next = next,
            minutes = safeMins,
            progress = rawProgress.coerceIn(0f, 1f),
            minutesToNext = max(0, next.minMinutes - safeMins)
        )
    }

    fun formatMinutes(minutes: Int): String =
        NumberFormat.getIntegerInstance(Locale.US).format(max(0, minutes))
}

object WrappedEngine {
    private const val BREEZE_AUTHORSHIP = "Breeze Wrapped / DpX9"

    fun buildPeriodStats(
        scope: WrappedScope,
        playCounts: List<PlayCountEntry>,
        history: List<MediaItem>,
        totalSongsListened: Int,
        totalListeningMs: Long,
        recap: Map<String, Any?>,
        nowMs: Long = System.currentTimeMillis()
    ): WrappedPeriodStats {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        val weekFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

        val weekStartMs = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val yearStartMs = LocalDate.of(today.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Merge playCounts with any history tracks missing from playCounts
        val baseEntries: List<PlayCountEntry> = if (playCounts.isNotEmpty()) {
            playCounts
        } else {
            history.mapIndexed { index, mediaItem ->
                PlayCountEntry(
                    item = mediaItem,
                    count = 1,
                    lastPlayedAt = nowMs - (index * 60_000L)
                )
            }
        }

        val filteredEntries = when (scope) {
            WrappedScope.WEEKLY -> baseEntries.filter { it.lastPlayedAt >= weekStartMs }
            WrappedScope.YEARLY -> baseEntries.filter { it.lastPlayedAt >= yearStartMs }
            WrappedScope.ALL_TIME -> baseEntries
        }.sortedWith(
            compareByDescending<PlayCountEntry> { it.count }
                .thenByDescending { it.lastPlayedAt }
        )

        // Track starts and catalog durations cannot tell us how long audio played.
        // Missing historical buckets must not borrow time from the lifetime clock.
        val week = (recap["weeks"] as? Map<*, *>)?.get(CloudSyncCodec.weekKeyForDate(today)) as? Map<*, *>
        val year = (recap["years"] as? Map<*, *>)?.get(CloudSyncCodec.yearKeyForDate(today)) as? Map<*, *>
        val bucket = when (scope) {
            WrappedScope.WEEKLY -> week
            WrappedScope.YEARLY -> year
            WrappedScope.ALL_TIME -> null
        }
        val careerMs = totalListeningMs.coerceAtLeast(0L)
        val scopedMs = if (scope == WrappedScope.ALL_TIME) careerMs else
            ((bucket?.get("ms") as? Number)?.toLong() ?: 0L).coerceIn(0L, careerMs)
        val careerMinutes = (careerMs / 60_000L).toInt()
        val scopedMinutes = (scopedMs / 60_000L).toInt()
        val scopedStreams = if (scope == WrappedScope.ALL_TIME) {
            max(totalSongsListened, filteredEntries.sumOf { it.count })
        } else {
            (bucket?.get("plays") as? Number)?.toInt() ?: filteredEntries.sumOf { it.count }
        }

        val maxTrackCount = (filteredEntries.firstOrNull()?.count ?: 1).coerceAtLeast(1)
        val topTracks = filteredEntries.take(5).map { entry ->
            val cleanTitle = TrackMetadata.cleanTitle(entry.item.title).ifBlank { entry.item.title }
            val cleanArtist = TrackMetadata.cleanArtist(entry.item.artist).ifBlank { entry.item.artist }
            WrappedTrackStat(
                item = entry.item,
                cleanTitle = cleanTitle,
                cleanArtist = cleanArtist,
                playCount = entry.count,
                shareRatio = (entry.count.toFloat() / maxTrackCount.toFloat()).coerceIn(0.10f, 1f)
            )
        }

        // Aggregate top artists cleanly
        val artistCounts = LinkedHashMap<String, Int>()
        val artistArtwork = HashMap<String, String?>()
        for (entry in filteredEntries) {
            val artistName = TrackMetadata.cleanArtist(entry.item.artist).ifBlank { "Unknown Artist" }
            artistCounts[artistName] = (artistCounts[artistName] ?: 0) + entry.count
            if (artistArtwork[artistName].isNullOrBlank() && !entry.item.artUri.isNullOrBlank()) {
                artistArtwork[artistName] = entry.item.artUri
            }
        }
        val sortedArtists = artistCounts.entries.sortedByDescending { it.value }
        val totalArtistPlays = sortedArtists.sumOf { it.value }.coerceAtLeast(1)
        val maxArtistPlays = (sortedArtists.firstOrNull()?.value ?: 1).coerceAtLeast(1)
        val topArtists = sortedArtists.take(5).map { (name, count) ->
            WrappedArtistStat(
                name = name,
                playCount = count,
                sharePercent = ((count.toFloat() / totalArtistPlays.toFloat()) * 100f).roundToInt().coerceIn(1, 100),
                shareRatio = (count.toFloat() / maxArtistPlays.toFloat()).coerceIn(0.12f, 1f),
                sampleArtUri = artistArtwork[name]
            )
        }

        val daily = week?.get("dailyMs") as? List<*>
        val weeklyBins = List(7) { day ->
            ((daily?.getOrNull(day) as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
        }
        val activeDays = weeklyBins.count { it > 0L }
        val highlightDay = if (activeDays == 0) today.dayOfWeek.value - 1
            else weeklyBins.indices.maxBy { weeklyBins[it] }

        val weekCompact = "${monday.format(weekFormatter)}–${sunday.format(weekFormatter)}"
        val (periodLabel, periodSubtitle, badgeLabel, playlistName) = when (scope) {
            WrappedScope.WEEKLY -> Quad(
                "This Week",
                "$weekCompact, ${today.year}",
                "THIS WEEK · ${weekCompact.uppercase(Locale.US)}",
                "Weekly Recap · $weekCompact"
            )
            WrappedScope.YEARLY -> Quad(
                "${today.year}",
                "Current Year Replay",
                "BREEZE REPLAY · ${today.year}",
                "Breeze Replay ${today.year}"
            )
            WrappedScope.ALL_TIME -> Quad(
                "All Time",
                "Lifetime Archive",
                "BREEZE REPLAY · ALL TIME",
                "Breeze All-Time Top"
            )
        }

        val archetype = buildArchetype(
            scope = scope,
            minutes = scopedMinutes,
            streams = scopedStreams,
            topArtist = topArtists.firstOrNull()?.name ?: "your favorites"
        )

        return WrappedPeriodStats(
            scope = scope,
            periodLabel = periodLabel,
            periodSubtitle = periodSubtitle,
            badgeLabel = badgeLabel,
            defaultPlaylistName = playlistName,
            year = today.year,
            minutesListened = scopedMinutes,
            totalStreams = scopedStreams,
            careerMinutes = careerMinutes,
            topTracks = topTracks,
            playlistTracks = filteredEntries.take(40).map { it.item },
            topArtists = topArtists,
            weeklyDayMs = weeklyBins,
            activeDaysCount = activeDays,
            highlightDayIndex = highlightDay,
            rankProgress = ListeningRanks.forMinutes(careerMinutes),
            archetype = archetype
        )
    }

    private fun buildArchetype(
        scope: WrappedScope,
        minutes: Int,
        streams: Int,
        topArtist: String
    ): ListeningArchetype {
        val isWeekly = scope == WrappedScope.WEEKLY
        val heavyMins = if (isWeekly) 420 else 3000
        val heavyStreams = if (isWeekly) 110 else 800
        val ritualMins = if (isWeekly) 180 else 1200
        val ritualStreams = if (isWeekly) 45 else 300
        val diggerMins = if (isWeekly) 60 else 400
        val diggerStreams = if (isWeekly) 15 else 100
        val focusMins = if (isWeekly) 15 else 100
        val focusStreams = if (isWeekly) 4 else 25

        return when {
            minutes >= heavyMins || streams >= heavyStreams -> ListeningArchetype(
                code = "ARCHETYPE // 01",
                title = "Heavy Rotation",
                summary = "Music runs underneath nearly everything you do — anchored by deep sessions with $topArtist and an instinct for full-length listening.",
                tags = listOf("Long Sessions", "High Replay Rate", "Always Queueing"),
                accentHex = 0xFFB8FF57,
                secondaryHex = 0xFF34D399
            )
            minutes >= ritualMins || streams >= ritualStreams -> ListeningArchetype(
                code = "ARCHETYPE // 02",
                title = "Daily Ritual",
                summary = "Consistent, deliberate, and dialed in. You return to familiar staples led by $topArtist while weaving new picks seamlessly into your queue.",
                tags = listOf("Routine Listener", "Sharp Taste", "Balanced Mix"),
                accentHex = 0xFF60A5FA,
                secondaryHex = 0xFF818CF8
            )
            minutes >= diggerMins || streams >= diggerStreams -> ListeningArchetype(
                code = "ARCHETYPE // 03",
                title = "Crate Digger",
                summary = "Curiosity drives your queue. Even with $topArtist on top, your plays spread comfortably across moods, tempos, and fresh discoveries.",
                tags = listOf("Wide Range", "Discovery Driven", "Mood Shifter"),
                accentHex = 0xFFFF8A4C,
                secondaryHex = 0xFFFBBF24
            )
            minutes >= focusMins || streams >= focusStreams -> ListeningArchetype(
                code = "ARCHETYPE // 04",
                title = "Night Shift",
                summary = "Focused bursts over clutter. You save your listening time for standout tracks and clean sessions with $topArtist.",
                tags = listOf("Intentional Plays", "Zero Filler", "Clean Rotation"),
                accentHex = 0xFFF472B6,
                secondaryHex = 0xFFC084FC
            )
            else -> ListeningArchetype(
                code = "ARCHETYPE // 00",
                title = "First Spin",
                summary = "Your archive is taking shape track by track. Keep spinning favorites to unlock deeper listening insights and top rankings.",
                tags = listOf("Fresh Library", "Just Starting", "Rising Signal"),
                accentHex = 0xFF38BDF8,
                secondaryHex = 0xFFA78BFA
            )
        }
    }

    private data class Quad(
        val first: String,
        val second: String,
        val third: String,
        val fourth: String
    )
}

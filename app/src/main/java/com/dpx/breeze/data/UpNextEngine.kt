package com.dpx.breeze.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private enum class CandidateOrigin {
    PRIMARY_SEED,
    RELATED_TAB,
    COMPANION_SEED,
    SEARCH_FALLBACK
}

private data class ScoredCandidate(
    val item: MediaItem,
    val canonicalKey: String,
    val artistTokens: List<String>,
    val primaryArtist: String,
    val isFamiliar: Boolean,
    val baseScore: Double,
    val origin: CandidateOrigin
)

private data class UserTasteProfile(
    val profileStrength: Double,
    val artistWeights: Map<String, Double>,
    val favoriteArtists: Set<String>,
    val relatedArtists: Set<String>,
    val likedIds: Set<String>,
    val likedKeys: Set<String>,
    val recentPlayedKeys: Set<String>,
    val knownHistoryKeys: Set<String>,
    val blockedIds: Set<String>,
    val companionSeeds: List<MediaItem>
)

@Singleton
class UpNextEngine @Inject constructor(
    private val repository: YouTubeRepository,
    private val store: UserLibraryStore
) {
    private val sessionArtistSkips = ConcurrentHashMap<String, Int>()
    private val sessionArtistEngaged = ConcurrentHashMap<String, Int>()
    private val sessionSkippedIds = LinkedHashSet<String>()
    private val recentEngagedSeeds = mutableListOf<MediaItem>()

    fun recordQuickSkip(item: MediaItem) {
        if (item.id.isNotBlank()) {
            synchronized(sessionSkippedIds) {
                sessionSkippedIds.add(item.id)
                if (sessionSkippedIds.size > 80) {
                    val first = sessionSkippedIds.firstOrNull()
                    if (first != null) sessionSkippedIds.remove(first)
                }
            }
        }
        for (artist in extractArtistTokens(item.artist)) {
            val prev = sessionArtistSkips[artist] ?: 0
            sessionArtistSkips[artist] = (prev + 1).coerceIn(0, 4)
        }
    }

    fun recordEngagedPlay(item: MediaItem) {
        for (artist in extractArtistTokens(item.artist)) {
            val prev = sessionArtistEngaged[artist] ?: 0
            sessionArtistEngaged[artist] = (prev + 1).coerceIn(0, 4)
        }
        if (item.id.isNotBlank()) {
            synchronized(recentEngagedSeeds) {
                recentEngagedSeeds.removeAll { it.id == item.id }
                recentEngagedSeeds.add(0, item)
                if (recentEngagedSeeds.size > 8) {
                    recentEngagedSeeds.removeAt(recentEngagedSeeds.lastIndex)
                }
            }
        }
    }

    fun onManualSeedStart() {
        synchronized(recentEngagedSeeds) {
            recentEngagedSeeds.clear()
        }
        val toRemove = sessionArtistSkips.entries.filter { it.value <= 1 }.map { it.key }
        toRemove.forEach { sessionArtistSkips.remove(it) }
        for (key in sessionArtistSkips.keys) {
            val cur = sessionArtistSkips[key] ?: 0
            sessionArtistSkips[key] = (cur - 1).coerceIn(0, 4)
        }
    }

    suspend fun buildUpcomingTracks(
        seedItem: MediaItem,
        isShuffle: Boolean = false,
        excludedIds: Set<String> = emptySet(),
        excludedKeys: Set<String> = emptySet(),
        maxTracks: Int = 32
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val profile = buildProfile()

        val (primaryRaw, relatedRaw) = coroutineScope {
            val radioDeferred = async {
                withTimeoutOrNull(5500L) {
                    repository.getUpNextRadio(
                        videoId = seedItem.id,
                        title = seedItem.title,
                        artist = seedItem.artist
                    )
                }.orEmpty()
            }
            val relatedDeferred = async {
                withTimeoutOrNull(4500L) {
                    repository.getRelatedTracks(seedItem.id)
                }.orEmpty()
            }
            radioDeferred.await() to relatedDeferred.await()
        }

        val combinedSeedCircle = (primaryRaw + relatedRaw)
        val companionBatches = if (combinedSeedCircle.size in 1..23 && profile.profileStrength >= 0.20 && profile.companionSeeds.isNotEmpty()) {
            val companionSeed = pickCompatibleCompanionSeed(
                seedItem = seedItem,
                primaryPool = combinedSeedCircle,
                profile = profile,
                excludedIds = excludedIds
            )
            if (companionSeed != null) {
                val res = withTimeoutOrNull(1200L) {
                    repository.getUpNextRadio(
                        videoId = companionSeed.id,
                        title = companionSeed.title,
                        artist = companionSeed.artist
                    )
                }.orEmpty()
                if (res.isNotEmpty()) listOf(res) else emptyList()
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }

        val effectiveExcludedIds = excludedIds + profile.blockedIds
        val allClean = collectCleanCandidates(
            seedItem = seedItem,
            primaryRaw = primaryRaw,
            relatedRaw = relatedRaw,
            companionBatches = companionBatches,
            searchFallbacks = emptyList(),
            profile = profile,
            excludedIds = effectiveExcludedIds,
            excludedKeys = excludedKeys
        ).toMutableList()

        if (allClean.size < 8) {
            val query = "${TrackMetadata.cleanTitle(seedItem.title)} ${TrackMetadata.cleanArtist(seedItem.artist)}".trim()
            val extraBatches = mutableListOf<List<MediaItem>>()
            if (query.isNotBlank()) {
                extraBatches.add(withTimeoutOrNull(if (allClean.isEmpty()) 1800L else 750L) { repository.search(query, maxDurationSec = 600L) }.orEmpty())
            }
            val totalExtra = extraBatches.sumOf { it.size }
            if (allClean.size + totalExtra < 8) {
                val artistOnly = TrackMetadata.cleanArtist(seedItem.artist).trim()
                if (artistOnly.isNotBlank() && !artistOnly.equals("unknown artist", ignoreCase = true)) {
                    extraBatches.add(withTimeoutOrNull(1000L) { repository.search("$artistOnly similar songs", maxDurationSec = 600L) }.orEmpty())
                }
            }
            if (extraBatches.isNotEmpty()) {
                val nextExcludedIds = effectiveExcludedIds + allClean.map { it.item.id }
                val nextExcludedKeys = excludedKeys + allClean.map { it.canonicalKey }
                allClean.addAll(
                    collectCleanCandidates(
                        seedItem = seedItem,
                        primaryRaw = emptyList(),
                        relatedRaw = emptyList(),
                        companionBatches = emptyList(),
                        searchFallbacks = extraBatches,
                        profile = profile,
                        excludedIds = nextExcludedIds,
                        excludedKeys = nextExcludedKeys
                    )
                )
            }
        }

        if (allClean.isEmpty()) return@withContext emptyList()

        sequenceCandidates(
            candidates = allClean,
            seedItem = seedItem,
            isShuffle = isShuffle,
            maxTracks = maxTracks
        )
    }

    /**
     * Builds a diverse, personalized track mix across multiple distinct taste seeds & artists
     * (never flooding a shelf with 15 songs from one artist).
     */
    suspend fun buildMultiSeedDiscoveryMix(
        seedTracks: List<MediaItem>,
        extraCandidates: List<MediaItem> = emptyList(),
        excludedIds: Set<String> = emptySet(),
        maxTracks: Int = 28,
        maxPerArtist: Int = 2,
        includeRelatedTabs: Boolean = true,
        recentIds: Set<String> = emptySet(),
        recentKeys: Set<String> = emptySet()
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val profile = buildProfile()
        val diverseSeeds = selectDiverseSeedTracks(seedTracks, limit = 4)

        suspend fun fetch(timeout: Long, request: suspend () -> List<MediaItem>) = try {
            withTimeoutOrNull(timeout) { request() }.orEmpty()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyList<MediaItem>() }

        val fetchedPools = if (diverseSeeds.isNotEmpty()) {
            coroutineScope {
                val radioJobs = diverseSeeds.map { seed ->
                    async {
                        fetch(5200L) { repository.getUpNextRadio(seed.id, seed.title, seed.artist) }
                    }
                }
                val relatedJobs = if (includeRelatedTabs) {
                    diverseSeeds.take(2).map { seed ->
                        async {
                            fetch(4500L) { repository.getRelatedTracks(seed.id) }
                        }
                    }
                } else {
                    emptyList()
                }
                (radioJobs.awaitAll() + relatedJobs.awaitAll()).filter { it.isNotEmpty() }
            }
        } else {
            emptyList()
        }

        val combinedExcludedIds = excludedIds + profile.blockedIds + synchronized(sessionSkippedIds) { sessionSkippedIds.toSet() }
        val seenIds = HashSet<String>().apply { addAll(combinedExcludedIds) }
        val seenKeys = HashSet<String>()
        val candidates = mutableListOf<ScoredCandidate>()
        val seedArtists = diverseSeeds.flatMap { extractArtistTokens(it.artist) }.toSet()
        val support = fetchedPools.flatMap { pool -> pool.map { it.id }.distinct() }.groupingBy { it }.eachCount()

        fun ingestBatch(batch: List<MediaItem>, origin: CandidateOrigin) {
            for (idx in batch.indices) {
                val item = TrackMetadata.sanitizeItem(batch[idx])
                if (!TrackMetadata.isValidVideoId(item.id)) continue
                if (!seenIds.add(item.id)) continue
                if (!TrackMetadata.isFeedSong(batch[idx])) continue
                val key = canonicalTrackKey(item.title, item.artist)
                if (key.isEmpty() || !seenKeys.add(key)) continue
                val tokens = extractArtistTokens(item.artist)
                val primaryArtist = tokens.firstOrNull() ?: primaryArtistKey(item.artist)
                val isFamiliar = item.id in profile.likedIds ||
                    key in profile.likedKeys ||
                    key in profile.knownHistoryKeys
                val score = scoreCandidate(
                    item = item,
                    canonicalKey = key,
                    artistTokens = tokens,
                    origin = origin,
                    rankIndex = idx,
                    profile = profile,
                    seedArtists = seedArtists,
                    sessionEngagedArtists = emptySet(),
                    radioRelatedArtists = emptySet(),
                    isFamiliar = isFamiliar
                )
                candidates.add(
                    ScoredCandidate(
                        item = item,
                        canonicalKey = key,
                        artistTokens = tokens,
                        primaryArtist = primaryArtist,
                        isFamiliar = isFamiliar,
                        baseScore = score +
                            9.0 * ((support[item.id] ?: 1) - 1).coerceAtMost(3) +
                            (if (tokens.any { it in profile.favoriteArtists }) 16.0 else 0.0) -
                            (if (item.id in recentIds || key in recentKeys) 125.0 else 0.0),
                        origin = origin
                    )
                )
            }
        }

        // Interleave round-robin across pools before scoring so no single seed dominates
        val maxLen = fetchedPools.maxOfOrNull { it.size } ?: 0
        val interleaved = ArrayList<MediaItem>(maxLen * fetchedPools.size)
        for (i in 0 until maxLen) {
            for (pool in fetchedPools) {
                pool.getOrNull(i)?.let { interleaved.add(it) }
            }
        }
        ingestBatch(interleaved, CandidateOrigin.PRIMARY_SEED)
        if (extraCandidates.isNotEmpty()) {
            ingestBatch(extraCandidates, CandidateOrigin.RELATED_TAB)
        }

        if (candidates.isEmpty()) return@withContext emptyList()
        enforceArtistDiversity(
            candidates = candidates.sortedByDescending { it.baseScore },
            maxTracks = maxTracks,
            maxPerArtist = maxPerArtist
        )
    }

    fun selectDiverseSeedTracks(rawTracks: List<MediaItem>, limit: Int = 5): List<MediaItem> {
        val picked = mutableListOf<MediaItem>()
        val seenIds = HashSet<String>()
        val seenArtists = HashSet<String>()
        for (item in rawTracks) {
            if (!TrackMetadata.isValidVideoId(item.id)) continue
            if (item.id in seenIds) continue
            val primary = primaryArtistKey(item.artist)
            if (primary.isNotEmpty() && !seenArtists.add(primary)) continue
            seenIds.add(item.id)
            picked.add(item)
            if (picked.size >= limit) return picked
        }
        for (item in rawTracks) {
            if (!TrackMetadata.isValidVideoId(item.id)) continue
            if (seenIds.add(item.id)) {
                picked.add(item)
                if (picked.size >= limit) break
            }
        }
        return picked
    }

    private fun enforceArtistDiversity(
        candidates: List<ScoredCandidate>,
        maxTracks: Int,
        maxPerArtist: Int
    ): List<MediaItem> {
        val remaining = candidates.toMutableList()
        val result = mutableListOf<MediaItem>()
        val artistCounts = HashMap<String, Int>()
        var lastArtist = ""
        var secondLastArtist = ""

        while (remaining.isNotEmpty() && result.size < maxTracks) {
            var bestIdx = -1
            var bestScore = Double.NEGATIVE_INFINITY
            for (i in 0 until min(remaining.size, 36)) {
                val cand = remaining[i]
                val aKey = cand.primaryArtist
                val count = if (aKey.isNotEmpty()) artistCounts[aKey] ?: 0 else 0
                if (aKey.isNotEmpty() && count >= maxPerArtist) continue
                var adjusted = cand.baseScore
                if (aKey.isNotEmpty()) {
                    if (aKey == lastArtist) adjusted -= 85.0
                    else if (aKey == secondLastArtist) adjusted -= 35.0
                    adjusted -= count * 18.0
                }
                if (adjusted > bestScore) {
                    bestScore = adjusted
                    bestIdx = i
                }
            }
            if (bestIdx == -1) {
                // The first window can be exhausted by a few prolific artists.
                bestIdx = remaining.indexOfFirst { (artistCounts[it.primaryArtist] ?: 0) < maxPerArtist }
                if (bestIdx == -1) break
            }
            val chosen = remaining.removeAt(bestIdx)
            result.add(chosen.item)
            if (chosen.primaryArtist.isNotEmpty()) {
                artistCounts[chosen.primaryArtist] = (artistCounts[chosen.primaryArtist] ?: 0) + 1
                secondLastArtist = lastArtist
                lastArtist = chosen.primaryArtist
            }
        }
        return result
    }

    private fun buildProfile(): UserTasteProfile {
        val favorites = store.getLikedSongs()
        val playCounts = store.getAllPlayCounts()
        val history = store.getHistory()

        val totalSignals = (favorites.size * 2) + history.size + playCounts.size
        val strength = (totalSignals / 30.0).coerceIn(0.0, 1.0)

        val rawArtistScores = HashMap<String, Double>()
        val likedIds = HashSet<String>()
        val likedKeys = HashSet<String>()
        val recentPlayedKeys = HashSet<String>()
        val knownHistoryKeys = HashSet<String>()
        val companionSeeds = mutableListOf<MediaItem>()
        val seenCompanionIds = HashSet<String>()

        fun addArtistWeight(rawArtist: String, delta: Double) {
            if (delta <= 0.0) return
            for (token in extractArtistTokens(rawArtist)) {
                rawArtistScores[token] = (rawArtistScores[token] ?: 0.0) + delta
            }
        }

        val artistFavCap = HashMap<String, Int>()
        for (i in 0 until min(favorites.size, 80)) {
            val fav = favorites[i]
            likedIds.add(fav.id)
            val key = canonicalTrackKey(fav.title, fav.artist)
            if (key.isNotEmpty()) {
                likedKeys.add(key)
                knownHistoryKeys.add(key)
            }
            val primaryArtist = primaryArtistKey(fav.artist)
            val countForArtist = artistFavCap[primaryArtist] ?: 0
            if (primaryArtist.isNotEmpty() && countForArtist < 5) {
                artistFavCap[primaryArtist] = countForArtist + 1
                val recencyFactor = 1.0 / (1.0 + i * 0.08)
                addArtistWeight(fav.artist, 3.2 * recencyFactor)
            }
            if (i < 12 && seenCompanionIds.add(fav.id)) {
                companionSeeds.add(fav)
            }
        }

        val nowMs = System.currentTimeMillis()
        for (i in 0 until min(playCounts.size, 120)) {
            val entry = playCounts[i]
            val key = canonicalTrackKey(entry.item.title, entry.item.artist)
            if (key.isNotEmpty()) {
                knownHistoryKeys.add(key)
                if (entry.lastPlayedAt > 0L && (nowMs - entry.lastPlayedAt) < 12 * 3600_000L) {
                    recentPlayedKeys.add(key)
                }
            }
            val daysOld = if (entry.lastPlayedAt > 0L) {
                ((nowMs - entry.lastPlayedAt) / 86_400_000.0).coerceIn(0.0, 365.0)
            } else {
                14.0
            }
            val recencyDecay = 1.0 / (1.0 + (daysOld / 21.0))
            val playScore = (ln((entry.count + 1).toDouble()) / ln(2.0)) * recencyDecay
            addArtistWeight(entry.item.artist, playScore.coerceIn(0.2, 4.5))

            if (i < 8 && entry.count >= 2 && seenCompanionIds.add(entry.item.id)) {
                companionSeeds.add(entry.item)
            }
        }

        for (i in 0 until min(history.size, 50)) {
            val item = history[i]
            val key = canonicalTrackKey(item.title, item.artist)
            if (key.isNotEmpty()) {
                knownHistoryKeys.add(key)
                if (i < 16) recentPlayedKeys.add(key)
            }
            if (i < 25) {
                val recencyWeight = 2.4 * (1.0 - (i / 25.0))
                addArtistWeight(item.artist, recencyWeight)
            }
        }

        val maxArtistScore = rawArtistScores.values.maxOrNull() ?: 0.0
        val normalizedArtists = if (maxArtistScore > 0.0) {
            rawArtistScores.mapValues { (_, v) -> (v / maxArtistScore).coerceIn(0.0, 1.0) }
        } else {
            emptyMap()
        }

        return UserTasteProfile(
            profileStrength = strength,
            artistWeights = normalizedArtists,
            favoriteArtists = store.musicTaste().artists.flatMap { extractArtistTokens(it) }.toSet(),
            relatedArtists = store.relatedTasteArtists(),
            likedIds = likedIds,
            likedKeys = likedKeys,
            recentPlayedKeys = recentPlayedKeys,
            knownHistoryKeys = knownHistoryKeys,
            blockedIds = store.getNotInterestedIds(),
            companionSeeds = companionSeeds
        )
    }

    private fun pickCompatibleCompanionSeed(
        seedItem: MediaItem,
        primaryPool: List<MediaItem>,
        profile: UserTasteProfile,
        excludedIds: Set<String>
    ): MediaItem? {
        val seedArtists = extractArtistTokens(seedItem.artist).toSet()
        val radioArtists = primaryPool.flatMap { extractArtistTokens(it.artist) }.toSet()

        for (candidate in profile.companionSeeds) {
            if (candidate.id == seedItem.id || excludedIds.contains(candidate.id)) continue
            val candArtists = extractArtistTokens(candidate.artist)
            if (candArtists.any { it in radioArtists }) return candidate
        }

        val engagedSnapshot = synchronized(recentEngagedSeeds) { recentEngagedSeeds.toList() }
        for (engaged in engagedSnapshot) {
            if (engaged.id == seedItem.id || excludedIds.contains(engaged.id)) continue
            val engagedArtists = extractArtistTokens(engaged.artist)
            if (engagedArtists.any { it in radioArtists || it in seedArtists }) return engaged
        }

        return null
    }

    private fun collectCleanCandidates(
        seedItem: MediaItem,
        primaryRaw: List<MediaItem>,
        relatedRaw: List<MediaItem>,
        companionBatches: List<List<MediaItem>>,
        searchFallbacks: List<List<MediaItem>>,
        profile: UserTasteProfile,
        excludedIds: Set<String>,
        excludedKeys: Set<String>
    ): List<ScoredCandidate> {
        val seedKey = canonicalTrackKey(seedItem.title, seedItem.artist)
        val seedTitleLower = seedItem.title.lowercase()
        val seedArtists = extractArtistTokens(seedItem.artist).toSet()
        val radioArtists = primaryRaw.flatMap { extractArtistTokens(it.artist) }.toSet()
        val relatedArtists = relatedRaw.flatMap { extractArtistTokens(it.artist) }.toSet()
        val radioRelatedOverlap = radioArtists.intersect(relatedArtists)
        val sessionEngagedArtists = synchronized(recentEngagedSeeds) {
            recentEngagedSeeds.flatMap { extractArtistTokens(it.artist) }.toSet()
        }

        val seenIds = HashSet<String>().apply {
            add(seedItem.id)
            addAll(excludedIds)
            addAll(profile.blockedIds)
            synchronized(sessionSkippedIds) { addAll(sessionSkippedIds) }
        }
        val seenKeys = HashSet<String>().apply {
            if (seedKey.isNotEmpty()) add(seedKey)
            addAll(excludedKeys)
        }

        val overlapIds = primaryRaw.mapTo(hashSetOf()) { it.id }.intersect(relatedRaw.map { it.id }.toSet())
        val seedDurSec = (seedItem.duration ?: 0L) / 1000L
        val maxSec = if (seedDurSec >= 480L) 900L else 660L

        val scored = mutableListOf<ScoredCandidate>()

        fun addBatch(batch: List<MediaItem>, origin: CandidateOrigin) {
            for (idx in batch.indices) {
                val item = batch[idx]
                if (!TrackMetadata.isValidVideoId(item.id)) continue
                if (!seenIds.add(item.id)) continue
                if (!TrackMetadata.isSingleMusicTrack(
                        item = item,
                        maxDurationSec = maxSec,
                        seedTitleLower = seedTitleLower
                    )
                ) {
                    continue
                }

                val key = canonicalTrackKey(item.title, item.artist)
                if (key.isEmpty() || !seenKeys.add(key)) continue

                val tokens = extractArtistTokens(item.artist)
                val primaryArtist = tokens.firstOrNull() ?: primaryArtistKey(item.artist)
                val isFamiliar = item.id in profile.likedIds ||
                    key in profile.likedKeys ||
                    key in profile.knownHistoryKeys

                val score = scoreCandidate(
                    item = item,
                    canonicalKey = key,
                    artistTokens = tokens,
                    origin = origin,
                    rankIndex = idx,
                    profile = profile,
                    seedArtists = seedArtists,
                    sessionEngagedArtists = sessionEngagedArtists,
                    radioRelatedArtists = radioRelatedOverlap,
                    isFamiliar = isFamiliar
                )

                scored.add(
                    ScoredCandidate(
                        item = item,
                        canonicalKey = key,
                        artistTokens = tokens,
                        primaryArtist = primaryArtist,
                        isFamiliar = isFamiliar,
                        baseScore = score + if (item.id in overlapIds) 12.0 else 0.0,
                        origin = origin
                    )
                )
            }
        }

        addBatch(primaryRaw, CandidateOrigin.PRIMARY_SEED)
        addBatch(relatedRaw, CandidateOrigin.RELATED_TAB)
        companionBatches.forEach { addBatch(it, CandidateOrigin.COMPANION_SEED) }
        searchFallbacks.forEach { addBatch(it, CandidateOrigin.SEARCH_FALLBACK) }

        return scored
    }

    private fun scoreCandidate(
        item: MediaItem,
        canonicalKey: String,
        artistTokens: List<String>,
        origin: CandidateOrigin,
        rankIndex: Int,
        profile: UserTasteProfile,
        seedArtists: Set<String>,
        sessionEngagedArtists: Set<String>,
        radioRelatedArtists: Set<String>,
        isFamiliar: Boolean
    ): Double {
        var score = when (origin) {
            CandidateOrigin.PRIMARY_SEED -> max(46.0, 102.0 - rankIndex * 1.9)
            CandidateOrigin.RELATED_TAB -> max(40.0, 86.0 - rankIndex * 1.6)
            CandidateOrigin.COMPANION_SEED -> max(30.0, 68.0 - rankIndex * 1.8)
            CandidateOrigin.SEARCH_FALLBACK -> max(22.0, 50.0 - rankIndex * 2.0)
        }

        var bestArtistAffinity = 0.0
        var skipHits = 0
        var engageHits = 0
        for (artist in artistTokens) {
            val w = profile.artistWeights[artist] ?: 0.0
            if (w > bestArtistAffinity) bestArtistAffinity = w
            skipHits += sessionArtistSkips[artist] ?: 0
            engageHits += sessionArtistEngaged[artist] ?: 0
        }

        // Explicit choices work even before the first play. For radio they only
        // rerank candidates retrieved for the current song and its neighbors.
        score += when {
            artistTokens.any { it in profile.favoriteArtists } -> 18.0
            artistTokens.any { it in profile.relatedArtists } -> 8.0
            else -> 0.0
        }
        score += bestArtistAffinity * 22.0 * profile.profileStrength

        val isLiked = item.id in profile.likedIds || canonicalKey in profile.likedKeys
        val isRecentlyPlayed = canonicalKey in profile.recentPlayedKeys

        if (isRecentlyPlayed) {
            score -= 26.0
        } else if (isLiked) {
            score += 8.0 * profile.profileStrength
        } else if (!isFamiliar) {
            score += 6.0
        }

        // Cross-signal coherence: artist appears in both YouTube Radio & Related You Might Like
        if (artistTokens.any { it in radioRelatedArtists }) score += 9.5
        if (artistTokens.any { it in seedArtists }) score += 2.5
        if (artistTokens.any { it in sessionEngagedArtists }) score += 7.0

        if (engageHits > 0) score += min(12.0, engageHits * 4.5)
        if (skipHits > 0) score -= min(38.0, skipHits * 15.0)

        val jitterSpan = if (origin == CandidateOrigin.PRIMARY_SEED && rankIndex < 3) 1.2 else 4.0
        score += (Random.nextDouble() - 0.5) * jitterSpan

        return score
    }

    private fun sequenceCandidates(
        candidates: List<ScoredCandidate>,
        seedItem: MediaItem,
        isShuffle: Boolean,
        maxTracks: Int
    ): List<MediaItem> {
        val pool = candidates.sortedByDescending { it.baseScore }.toMutableList()
        if (isShuffle && pool.size > 3) {
            val split = (pool.size * 0.55).toInt().coerceIn(2, pool.size)
            val topHalf = pool.subList(0, split).shuffled()
            val rest = pool.subList(split, pool.size).shuffled()
            val merged = topHalf + rest
            pool.clear()
            pool.addAll(merged)
        }

        val result = mutableListOf<MediaItem>()
        val seedPrimary = primaryArtistKey(seedItem.artist)
        val recentArtists = mutableListOf<String>().apply {
            if (seedPrimary.isNotEmpty()) add(seedPrimary)
        }
        val artistCounts = HashMap<String, Int>()
        var consecutiveFamiliar = 0

        while (pool.isNotEmpty() && result.size < maxTracks) {
            var bestIdx = 0
            var bestEffective = Double.NEGATIVE_INFINITY
            val scanLimit = if (isShuffle) min(pool.size, 8) else pool.size

            for (i in 0 until scanLimit) {
                val cand = pool[i]
                var effective = if (isShuffle) {
                    cand.baseScore * 0.4 + (scanLimit - i) * 8.0
                } else {
                    cand.baseScore
                }

                val aKey = cand.primaryArtist
                if (aKey.isNotEmpty()) {
                    val lastIdx = recentArtists.lastIndexOf(aKey)
                    if (lastIdx != -1) {
                        when (recentArtists.size - lastIdx) {
                            1 -> effective -= 88.0
                            2 -> effective -= 44.0
                            3 -> effective -= 20.0
                        }
                    }

                    val usedCount = artistCounts[aKey] ?: 0
                    if (usedCount >= 2) {
                        effective -= 42.0 + (usedCount - 2) * 28.0
                    } else if (usedCount == 1) {
                        effective -= 14.0
                    }

                    if (result.isEmpty() && !isShuffle && cand.origin != CandidateOrigin.PRIMARY_SEED) {
                        effective -= 25.0
                    }
                }

                if (cand.isFamiliar && consecutiveFamiliar >= 2) {
                    effective -= 14.0
                }

                if (effective > bestEffective) {
                    bestEffective = effective
                    bestIdx = i
                }
            }

            val chosen = pool.removeAt(bestIdx)
            result.add(chosen.item)

            if (chosen.primaryArtist.isNotEmpty()) {
                recentArtists.add(chosen.primaryArtist)
                if (recentArtists.size > 6) recentArtists.removeAt(0)
                artistCounts[chosen.primaryArtist] = (artistCounts[chosen.primaryArtist] ?: 0) + 1
            }

            consecutiveFamiliar = if (chosen.isFamiliar) consecutiveFamiliar + 1 else 0
        }

        return result
    }

    companion object {
        private val artistSplitRegex = Regex("""\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bx\b)\s*""")
        private val whitespaceRegex = Regex("""\s+""")

        fun extractArtistTokens(rawArtist: String?): List<String> {
            val cleaned = TrackMetadata.cleanArtist(rawArtist.orEmpty()).lowercase()
            if (cleaned.isEmpty() ||
                cleaned == "unknown" ||
                cleaned == "unknown artist" ||
                cleaned == "various artists"
            ) {
                return emptyList()
            }
            return cleaned.split(artistSplitRegex)
                .map { it.trim() }
                .filter { it.length >= 2 }
        }

        fun primaryArtistKey(rawArtist: String?): String {
            val tokens = extractArtistTokens(rawArtist)
            if (tokens.isNotEmpty()) return tokens.first()
            val fallback = TrackMetadata.cleanArtist(rawArtist.orEmpty()).lowercase().trim()
            return if (fallback == "unknown" || fallback == "unknown artist") "" else fallback
        }

        fun canonicalTrackKey(title: String, artist: String?): String {
            val cleanTitle = TrackMetadata.cleanTitle(title)
                .lowercase()
                .replace(whitespaceRegex, " ")
                .trim()
            val primaryArtist = primaryArtistKey(artist)
            if (cleanTitle.isEmpty()) return ""
            return "$cleanTitle|$primaryArtist"
        }
    }
}

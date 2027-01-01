package com.dpx.breeze.data

import androidx.compose.runtime.Immutable

@Immutable
data class MediaItem(
    val id: String,
    val title: String,
    val artist: String,
    val artUri: String?,
    val duration: Long? = null
)

@Immutable
data class AudioMoment(
    val id: String,
    val track: MediaItem,
    val name: String,
    val startMs: Long,
    val endMs: Long? = null,
    val playlistPositions: Map<String, Int> = emptyMap()
) {
    init {
        require(id.isNotBlank() && startMs >= 0 && (endMs == null || endMs - startMs >= 1000L))
    }
}

@Immutable
data class YtmArtistItem(
    val id: String,
    val name: String,
    val subtitle: String = "Artist",
    val thumbnailUrl: String? = null
)

@Immutable
data class YtmPlaylistItem(
    val id: String,
    val title: String,
    val author: String = "Breeze Mix",
    val trackCountText: String? = null,
    val thumbnailUrl: String? = null
)

@Immutable
data class SearchCatalogResult(
    val tracks: List<MediaItem> = emptyList(),
    val artists: List<YtmArtistItem> = emptyList(),
    val playlists: List<YtmPlaylistItem> = emptyList()
)

@Immutable
data class ArtistProfileResult(
    val artist: YtmArtistItem,
    val topTracks: List<MediaItem> = emptyList(),
    val playlists: List<YtmPlaylistItem> = emptyList(),
    val albums: ReleasePage = ReleasePage(),
    val singles: ReleasePage = ReleasePage(),
    val songsId: String? = null
)

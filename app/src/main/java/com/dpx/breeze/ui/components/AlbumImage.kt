package com.dpx.breeze.ui.components

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.dpx.breeze.R
import com.dpx.breeze.data.MediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
internal fun AlbumImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onFailure: (() -> Unit)? = null
) {
    val defaultCover = painterResource(R.drawable.breeze_album_placeholder)
    AsyncImage(
        model = model, contentDescription = contentDescription, modifier = modifier,
        contentScale = contentScale, placeholder = defaultCover, error = defaultCover,
        fallback = defaultCover, onError = onFailure?.let { retry -> { _ -> retry() } }
    )
}

private val sizedCover = Regex("""https://[a-z0-9-]+[.](?:googleusercontent[.]com|ggpht[.]com)/[^?#]+[=]w544-h544-c-l90-rj""")
private val videoCover = Regex("""https://i[.]ytimg[.]com/vi/[a-zA-Z0-9_-]{11}/(?:hq720|hqdefault|maxresdefault)[.]jpg""")

internal fun queueArtworkUrl(url: String): String = when {
    sizedCover.matches(url) -> url.substringBeforeLast("=w544") + "=w160-h160-c-l90-rj"
    videoCover.matches(url) -> url.substringBeforeLast('/') + "/mqdefault.jpg"
    else -> url
}

private fun Context.queueRequest(url: String?) = ImageRequest.Builder(this)
    .data(url).size(160, 160).scale(coil.size.Scale.FILL)
    .precision(coil.size.Precision.INEXACT).crossfade(false).build()

@Composable
internal fun QueueThumbnail(url: String?, modifier: Modifier) {
    val context = LocalContext.current
    val small = remember(url) { url?.let(::queueArtworkUrl) }
    var original by remember(url) { mutableStateOf(false) }
    val source = if (original) url else small
    val request = remember(context, source) { context.queueRequest(source) }
    AlbumImage(request, null, modifier, onFailure = if (source == url) null else { { original = true } })
}

@Composable
internal fun PrefetchQueueArtwork(queue: List<MediaItem>, list: LazyListState, visible: State<Boolean>) {
    val context = LocalContext.current
    LaunchedEffect(context, list, queue, visible) {
        snapshotFlow {
            if (visible.value) list.layoutInfo.visibleItemsInfo.lastOrNull()?.index else null
        }.collectLatest { last ->
            if (last == null || last >= queue.lastIndex) return@collectLatest
            delay(100)
            val upcoming = queue.subList(last + 1, minOf(last + 5, queue.size))
                .mapNotNull { it.artUri?.takeIf(String::isNotBlank) }.distinct()
            // Limit speculative network work and cancel it on a fling or dismissal.
            upcoming.chunked(2).forEach { pair ->
                kotlinx.coroutines.coroutineScope {
                    pair.forEach { url ->
                        launch { context.imageLoader.execute(context.queueRequest(queueArtworkUrl(url))) }
                    }
                }
            }
        }
    }
}

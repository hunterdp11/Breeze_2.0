package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.PlaylistShareUiState
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay

@Composable
fun PlaylistArtworkMosaic(
    playlist: UserPlaylist,
    iconSize: Dp = 28.dp
) {
    val thumbs = remember(playlist.songs) {
        playlist.songs.asSequence().mapNotNull { it.artUri }.distinct().take(4).toList()
    }
    when {
        thumbs.isEmpty() -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BreezeTheme.palette.gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(iconSize)
            )
        }
        thumbs.size < 4 -> AlbumImage(
            model = rememberBreezeImageRequest(thumbs.first(), sizePx = 360),
            contentDescription = playlist.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        else -> Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(1f)) {
                AlbumImage(
                    model = rememberBreezeImageRequest(thumbs[0], sizePx = 192),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AlbumImage(
                    model = rememberBreezeImageRequest(thumbs[1], sizePx = 192),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(modifier = Modifier.weight(1f)) {
                AlbumImage(
                    model = rememberBreezeImageRequest(thumbs[2], sizePx = 192),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AlbumImage(
                    model = rememberBreezeImageRequest(thumbs[3], sizePx = 192),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

/**
 * Swipe-down playlist options sheet (tap 3-dot or hold playlist card/tile).
 */
@Composable
fun PlaylistOptionsOverlay(
    playlist: UserPlaylist?,
    downloadedCount: Int = 0,
    onDismiss: () -> Unit,
    onPlayAll: (UserPlaylist) -> Unit,
    onShare: (UserPlaylist) -> Unit,
    onEnqueue: (UserPlaylist) -> Unit,
    onDownloadAll: (UserPlaylist) -> Unit,
    onRename: (UserPlaylist) -> Unit,
    onDelete: (UserPlaylist) -> Unit
) {
    var cached by remember { mutableStateOf(playlist) }
    if (playlist != null) cached = playlist

    BreezeSwipeDownSheetHost(
        visible = playlist != null,
        onDismiss = onDismiss
    ) { sheetGestureModifier, _ ->
        cached?.let { activePl ->
            val palette = BreezeTheme.palette
            val colors = BreezeTheme.colors
            val iconColor = colors.textSecondary
            val emerald = if (colors.isDark) Color(0xFF86C6AE) else Color(0xFF22634D)
            val dangerRed = if (colors.isDark) Color(0xFFFF8984) else Color(0xFFB6312D)
            val songCount = activePl.songs.size
            val allOffline = songCount > 0 && downloadedCount >= songCount

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(sheetGestureModifier)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(24.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textTertiary.copy(alpha = 0.45f))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(60.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.elevatedSurfaceBg,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            PlaylistArtworkMosaic(playlist = activePl, iconSize = 26.dp)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePl.name,
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = buildString {
                                    append(if (songCount == 1) uiText(R.string.ui_1_track) else uiText(R.string.ui_x1_tracks, songCount))
                                    if (downloadedCount > 0) append(" • " + uiText(R.string.ui_x1_offline, downloadedCount))
                                },
                                color = if (allOffline) emerald else colors.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable(onClick = onDismiss),
                            shape = RoundedCornerShape(11.dp),
                            color = colors.elevatedSurfaceBg,
                            border = BorderStroke(0.8.dp, colors.borderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = uiText(R.string.ui_close),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    if (songCount > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            onClick = { onDismiss(); onPlayAll(activePl) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.textPrimary,
                            contentColor = colors.dialogBg
                        ) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(21.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(uiText(R.string.ui_play_all), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Box(Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PlaylistOptionSheetTile(
                                icon = Icons.Rounded.Share,
                                iconTint = iconColor,
                                title = uiText(R.string.ui_share_playlist),
                                subtitle = uiText(R.string.ui_generate_6_character_breeze_code_or_link),
                                onClick = {
                                    onDismiss()
                                    onShare(activePl)
                                }
                            )
                            HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.divider, thickness = 0.5.dp)
                            if (songCount > 0) {
                                PlaylistOptionSheetTile(
                                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    iconTint = iconColor,
                                    title = uiText(R.string.ui_add_to_queue),
                                    subtitle = uiText(R.string.ui_add_tracks_to_up_next_x1, songCount),
                                    onClick = {
                                        onDismiss()
                                        onEnqueue(activePl)
                                    }
                                )
                                HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.divider, thickness = 0.5.dp)
                                PlaylistOptionSheetTile(
                                    icon = if (allOffline) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                    iconTint = if (allOffline) emerald else iconColor,
                                    title = if (allOffline) uiText(R.string.ui_saved_offline) else uiText(R.string.ui_download_playlist),
                                    subtitle = if (allOffline) {
                                        uiText(R.string.ui_all_tracks_cached_for_offline_listening)
                                    } else {
                                        uiText(R.string.ui_cache_playlist_tracks_offline)
                                    },
                                    onClick = {
                                        onDismiss()
                                        onDownloadAll(activePl)
                                    }
                                )
                                HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.divider, thickness = 0.5.dp)
                            }
                            PlaylistOptionSheetTile(
                                icon = Icons.Rounded.Edit,
                                iconTint = iconColor,
                                title = uiText(R.string.ui_rename_playlist),
                                subtitle = uiText(R.string.ui_update_playlist_title),
                                onClick = {
                                    onDismiss()
                                    onRename(activePl)
                                }
                            )
                            HorizontalDivider(Modifier.padding(start = 52.dp), color = colors.divider, thickness = 0.5.dp)
                            PlaylistOptionSheetTile(
                                icon = Icons.Rounded.DeleteOutline,
                                iconTint = dangerRed,
                                title = uiText(R.string.ui_delete_playlist),
                                subtitle = uiText(R.string.ui_remove_collection_permanently),
                                titleTint = dangerRed,
                                onClick = {
                                    onDismiss()
                                    onDelete(activePl)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistOptionSheetTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    titleTint: Color? = null,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = iconTint)
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleTint ?: colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Breeze-to-Breeze Cloud Share & Direct Link sheet.
 */
@Composable
fun SharePlaylistOverlay(
    state: PlaylistShareUiState,
    onRetry: (UserPlaylist) -> Unit,
    onDismiss: () -> Unit
) {
    var cachedState by remember { mutableStateOf(state) }
    if (state.playlist != null) cachedState = state

    val visible = state.playlist != null

    BreezeSwipeDownSheetHost(
        visible = visible,
        onDismiss = onDismiss
    ) { sheetGestureModifier, _ ->
        val activePl = cachedState.playlist ?: return@BreezeSwipeDownSheetHost
        val palette = BreezeTheme.palette
        val colors = BreezeTheme.colors
        val accentText = BreezeTheme.accentText
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current

        var codeCopied by remember(cachedState.result?.code) { mutableStateOf(false) }
        var linkCopied by remember(cachedState.result?.shareUrl) { mutableStateOf(false) }

        LaunchedEffect(codeCopied) {
            if (codeCopied) {
                delay(2000L)
                codeCopied = false
            }
        }
        LaunchedEffect(linkCopied) {
            if (linkCopied) {
                delay(2000L)
                linkCopied = false
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(sheetGestureModifier)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(30.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.textTertiary.copy(alpha = 0.45f))
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = palette.primary.copy(alpha = if (colors.isDark) 0.16f else 0.11f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.34f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = accentText,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiText(R.string.ui_share_playlist),
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = uiText(R.string.ui_breeze_to_breeze_cloud_share),
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(10.dp),
                        color = colors.elevatedSurfaceBg
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = uiText(R.string.ui_close),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.elevatedSurfaceBg,
                    border = BorderStroke(0.9.dp, colors.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.cardBg
                        ) {
                            PlaylistArtworkMosaic(playlist = activePl, iconSize = 22.dp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePl.name,
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activePl.songs.size} ${if (activePl.songs.size == 1) "track" else "tracks"} • Snapshot",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                when {
                    cachedState.isPublishing -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = palette.primary,
                                strokeWidth = 2.8.dp,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = uiText(R.string.ui_generating_6_character_breeze_code),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    cachedState.errorMessage != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = cachedState.errorMessage.orEmpty(),
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onRetry(activePl) },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.primary.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = accentText, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(uiText(R.string.ui_try_again), color = accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    cachedState.result != null -> {
                        val shared = cachedState.result!!
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = palette.primary.copy(alpha = if (colors.isDark) 0.12f else 0.08f),
                            border = BorderStroke(1.2.dp, palette.primary.copy(alpha = 0.36f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (shared.isCloudBacked) uiText(R.string.ui_breeze_cloud_code) else uiText(R.string.ui_breeze_share_link_code),
                                        color = accentText,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.2.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = shared.formattedCode,
                                    color = colors.textPrimary,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 3.sp
                                    )
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ShareCopyChip(
                                        icon = if (codeCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        label = if (codeCopied) uiText(R.string.ui_copied) else uiText(R.string.ui_copy_code),
                                        copied = codeCopied,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            copyToClipboard(context, "Breeze Code", shared.formattedCode)
                                            codeCopied = true
                                        }
                                    )
                                    ShareCopyChip(
                                        icon = if (linkCopied) Icons.Rounded.Check else Icons.Rounded.Link,
                                        label = if (linkCopied) uiText(R.string.ui_copied_link) else uiText(R.string.ui_copy_link),
                                        copied = linkCopied,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            copyToClipboard(context, "Breeze Link", shared.shareUrl)
                                            linkCopied = true
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.gradient)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val shareBody = buildString {
                                        append("Listen to my playlist \"${shared.name}\" (${shared.songCount} tracks) on Breeze!\n\n")
                                        append("Share Code: ${shared.formattedCode}\n")
                                        append("Direct Link: ${shared.shareUrl}\n\n")
                                        append("Open Breeze -> Playlists -> Import -> Paste Code or Link.")
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Listen to ${shared.name} on Breeze")
                                        putExtra(Intent.EXTRA_TEXT, shareBody)
                                    }
                                    context.startActivity(Intent.createChooser(intent, uiText(R.string.ui_share_playlist)))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = uiText(R.string.ui_share_via_apps),
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareCopyChip(
    icon: ImageVector,
    label: String,
    copied: Boolean,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val emerald = Color(0xFF10B981)
    val bg by animateColorAsState(
        targetValue = if (copied) emerald.copy(alpha = 0.18f) else colors.cardBg,
        animationSpec = tween(160),
        label = "copyChipBg"
    )
    val border by animateColorAsState(
        targetValue = if (copied) emerald.copy(alpha = 0.65f) else colors.borderSubtle,
        animationSpec = tween(160),
        label = "copyChipBorder"
    )
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(0.9.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (copied) emerald else colors.textSecondary,
                modifier = Modifier.size(13.5.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (copied) emerald else colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Redesigned swipe-down "Add to Playlist" sheet for Full Player and Track Menu.
 */
@Composable
fun AddToPlaylistOverlay(
    song: MediaItem?,
    playlists: List<UserPlaylist>,
    onDismiss: () -> Unit,
    onPickPlaylist: (UserPlaylist) -> Unit,
    onCreateNew: (MediaItem) -> Unit
) {
    var cachedSong by remember { mutableStateOf(song) }
    if (song != null) cachedSong = song

    BreezeSwipeDownSheetHost(
        visible = song != null,
        onDismiss = onDismiss
    ) { sheetGestureModifier, _ ->
        cachedSong?.let { activeSong ->
            val palette = BreezeTheme.palette
            val colors = BreezeTheme.colors
            val accentText = BreezeTheme.accentText
            val emerald = Color(0xFF10B981)
            val haptic = LocalHapticFeedback.current

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(sheetGestureModifier)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(30.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderStrong)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textTertiary.copy(alpha = 0.45f))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(50.dp),
                            shape = RoundedCornerShape(13.dp),
                            color = colors.elevatedSurfaceBg,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            AlbumImage(
                                model = activeSong.artUri,
                                contentDescription = activeSong.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiText(R.string.ui_add_to_playlist),
                                color = accentText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = activeSong.title,
                                color = colors.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeSong.artist,
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onDismiss),
                            shape = RoundedCornerShape(10.dp),
                            color = colors.elevatedSurfaceBg
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = uiText(R.string.ui_close),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCreateNew(activeSong)
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = palette.primary.copy(alpha = if (colors.isDark) 0.15f else 0.09f),
                        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.34f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = RoundedCornerShape(11.dp),
                                color = palette.primary.copy(alpha = if (colors.isDark) 0.24f else 0.16f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = accentText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiText(R.string.ui_create_new_playlist),
                                    color = colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uiText(R.string.ui_start_a_fresh_collection_with_this_track),
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (playlists.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiText(R.string.ui_no_custom_playlists_yet_create_one_above),
                                color = colors.textTertiary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        BreezeLazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(playlists, key = { it.id }) { pl ->
                                val alreadyIn = pl.songs.any { it.id == activeSong.id }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPickPlaylist(pl)
                                        },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (alreadyIn) {
                                        emerald.copy(alpha = if (colors.isDark) 0.12f else 0.08f)
                                    } else {
                                        colors.elevatedSurfaceBg.copy(alpha = if (colors.isDark) 0.65f else 0.90f)
                                    },
                                    border = BorderStroke(
                                        0.9.dp,
                                        if (alreadyIn) emerald.copy(alpha = 0.42f) else colors.borderSubtle
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(44.dp),
                                            shape = RoundedCornerShape(11.dp),
                                            color = colors.cardBg
                                        ) {
                                            PlaylistArtworkMosaic(playlist = pl, iconSize = 20.dp)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.name,
                                                color = colors.textPrimary,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = (if (pl.collaboration != null) "Collaborative  \u00b7  " else "") +
                                                    "${pl.songs.size} ${if (pl.songs.size == 1) "track" else "tracks"}",
                                                color = colors.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (alreadyIn) {
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
                                                color = emerald.copy(alpha = 0.18f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = uiText(R.string.ui_added),
                                                        tint = emerald,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = uiText(R.string.ui_added),
                                                        color = emerald,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

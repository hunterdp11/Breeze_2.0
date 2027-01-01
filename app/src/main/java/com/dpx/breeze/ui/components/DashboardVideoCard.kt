package com.dpx.breeze.ui.components

import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
fun rememberBreezeImageRequest(data: Any?, sizePx: Int = 180): ImageRequest? {
    val ctx = LocalContext.current
    return remember(ctx, data, sizePx) {
        if (data == null || (data is String && data.isBlank())) null
        else ImageRequest.Builder(ctx)
            .data(data)
            .size(sizePx, sizePx)
            .crossfade(false)
            .build()
    }
}

fun formatCompactDuration(durationMs: Long?): String {
    if (durationMs == null || durationMs <= 0L) return ""
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${if (secs < 10) "0$secs" else secs}"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.breezeTrackGesture(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?
): Modifier {
    if (onLongClick == null) return this.clickable(onClick = onClick)
    val haptic = LocalHapticFeedback.current
    return this.combinedClickable(
        onClick = onClick,
        onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
        }
    )
}

@Composable
fun MinimalAudioBars(
    color: Color,
    isAnimating: Boolean = true,
    barWidth: Dp = 2.5.dp,
    maxHeight: Dp = 14.dp
) {
    val gapDp = 2.5.dp
    val totalWidth = barWidth * 3 + gapDp * 2

    if (isAnimating && !BreezeTheme.batterySaver) {
        val transition = rememberInfiniteTransition(label = "breeze_eq_bars")
        val a1 = transition.animateFloat(
            initialValue = 0.32f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b1"
        )
        val a2 = transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(520, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b2"
        )
        val a3 = transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b3"
        )

        Canvas(modifier = Modifier.size(width = totalWidth, height = maxHeight)) {
            val bw = barWidth.toPx()
            val gap = gapDp.toPx()
            val cr = CornerRadius(bw * 0.5f, bw * 0.5f)
            val h1 = size.height * a1.value
            val h2 = size.height * a2.value
            val h3 = size.height * a3.value
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, size.height - h1),
                size = Size(bw, h1),
                cornerRadius = cr
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(bw + gap, size.height - h2),
                size = Size(bw, h2),
                cornerRadius = cr
            )
            drawRoundRect(
                color = color,
                topLeft = Offset((bw + gap) * 2f, size.height - h3),
                size = Size(bw, h3),
                cornerRadius = cr
            )
        }
    } else {
        Canvas(modifier = Modifier.size(width = totalWidth, height = maxHeight)) {
            val bw = barWidth.toPx()
            val gap = gapDp.toPx()
            val cr = CornerRadius(bw * 0.5f, bw * 0.5f)
            val h1 = size.height * 0.45f
            val h2 = size.height * 0.80f
            val h3 = size.height * 0.55f
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, size.height - h1),
                size = Size(bw, h1),
                cornerRadius = cr
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(bw + gap, size.height - h2),
                size = Size(bw, h2),
                cornerRadius = cr
            )
            drawRoundRect(
                color = color,
                topLeft = Offset((bw + gap) * 2f, size.height - h3),
                size = Size(bw, h3),
                cornerRadius = cr
            )
        }
    }
}

@Composable
fun HomeShelfHeader(
    title: String,
    subtitle: String? = null,
    startPadding: Dp = 20.dp,
    endPadding: Dp = 20.dp,
    topPadding: Dp = 22.dp,
    bottomPadding: Dp = 10.dp,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = BreezeTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = endPadding, top = topPadding, bottom = bottomPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                maxLines = if (trailing == null) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                color = colors.textPrimary,
                fontSize = if (trailing == null) 20.sp else 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.65).sp
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun HomeShelfActionPill(
    label: String,
    icon: ImageVector,
    onTap: () -> Unit
) {
    GlassActionPill(label, icon, compact = true, onClick = onTap)
}

private val LargeCardScrimBrush = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0.08f),
    0.42f to Color.Black.copy(alpha = 0.02f),
    0.72f to Color(0xCC0A0B12),
    1.0f to Color(0xF008090F)
)

@Composable
fun LargeFeatureCard(
    cardWidth: Dp,
    video: MediaItem,
    isPlaying: Boolean,
    isAudioPlaying: Boolean = isPlaying,
    tag: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val durText = remember(video.duration) { formatCompactDuration(video.duration) }

    Surface(
        modifier = Modifier
            .width(cardWidth)
            .height(cardWidth * 0.81f)
            .breezeTrackGesture(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBg,
        border = if (isPlaying) BorderStroke(2.dp, palette.primary) else null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val largeReq = rememberBreezeImageRequest(video.artUri, 512)
            AlbumImage(
                model = largeReq,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Smooth editorial dark scrim over bottom 55% for guaranteed typography legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LargeCardScrimBrush)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!tag.isNullOrEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Text(
                            text = if (isPlaying) (if (isAudioPlaying) uiText(R.string.ui_playing) else uiText(R.string.ui_paused)) else tag,
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (durText.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.42f)
                    ) {
                        Text(
                            text = durText,
                            color = Color.White.copy(alpha = 0.90f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color.White,
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                    Spacer(modifier = Modifier.height(2.5.dp))
                    Text(
                        text = video.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                val onPlayingDot = if (palette.primary.luminance() > 0.56f) Color(0xFF0A0B10) else Color.White
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = if (isPlaying) palette.primary else Color.White.copy(alpha = 0.94f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isPlaying) {
                            MinimalAudioBars(
                                color = onPlayingDot,
                                isAnimating = isAudioPlaying,
                                maxHeight = 13.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = uiText(R.string.ui_play),
                                tint = Color(0xFF0B0C14),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardVideoCard(
    video: MediaItem,
    isPlaying: Boolean = false,
    isAudioPlaying: Boolean = isPlaying,
    cardSize: Dp = 148.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    val durText = remember(video.duration) { formatCompactDuration(video.duration) }

    Column(
        modifier = Modifier
            .width(cardSize)
            .breezeTrackGesture(onClick = onClick, onLongClick = onLongClick)
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier.size(cardSize)
                .then(if (isPlaying) Modifier.border(2.dp, palette.primary, shape) else Modifier)
                .clip(shape).background(colors.cardBg)
        ) {
            val cardReq = rememberBreezeImageRequest(video.artUri, 360)
            AlbumImage(
                model = cardReq,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isPlaying) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    shape = CircleShape,
                    color = palette.primary
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MinimalAudioBars(
                            color = Color.White,
                            isAnimating = isAudioPlaying,
                            barWidth = 2.dp,
                            maxHeight = 11.dp
                        )
                    }
                }
            } else if (durText.isNotEmpty()) {
                Text(
                    text = durText,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.56f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = video.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isPlaying) accentText else colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            letterSpacing = (-0.25).sp,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = video.artist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = colors.textSecondary,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun HomeTrackRow(
    video: MediaItem,
    isPlaying: Boolean,
    isAudioPlaying: Boolean,
    modifier: Modifier = Modifier,
    history: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val duration = remember(video.duration) { formatCompactDuration(video.duration) }
    val radius = if (history) 20.dp else 18.dp
    val highlight = if (isPlaying) Modifier.background(
        BreezeTheme.palette.primary.copy(alpha = if (c.isDark) 0.16f else 0.10f)
    ) else Modifier
    Row(
        modifier = modifier.fillMaxWidth()
            .heightIn(min = if (history) 76.dp else 68.dp)
            .clip(RoundedCornerShape(radius))
            .then(rememberTrackGlass())
            .then(highlight)
            .breezeTrackGesture(onClick, onLongClick)
            .padding(horizontal = if (history) 10.dp else 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(if (history) 56.dp else 52.dp)
            .clip(RoundedCornerShape(13.dp)).background(c.chipIdleBg)) {
            AlbumImage(
                model = rememberBreezeImageRequest(video.artUri, 160),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying && !history) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.46f)),
                    contentAlignment = Alignment.Center) {
                    MinimalAudioBars(color = Color.White, isAnimating = isAudioPlaying)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(video.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (isPlaying) accent else c.textPrimary, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, lineHeight = 19.sp, letterSpacing = (-0.25).sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(video.artist, Modifier.weight(1f, fill = false), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
                if (history && duration.isNotEmpty()) {
                    Text("  |  $duration", color = c.textSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (history) {
            Box(Modifier.size(32.dp).then(rememberControlGlass(c.elevatedSurfaceBg)),
                contentAlignment = Alignment.Center) {
                if (isPlaying) MinimalAudioBars(color = accent, isAnimating = isAudioPlaying)
                else Icon(Icons.Rounded.PlayArrow, null, tint = c.textPrimary, modifier = Modifier.size(18.dp))
            }
        } else if (duration.isNotEmpty()) {
            Text(duration, Modifier.padding(end = 5.dp), color = c.textSecondary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

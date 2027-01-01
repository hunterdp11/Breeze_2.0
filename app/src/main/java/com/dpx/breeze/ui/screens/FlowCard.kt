package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.glassAccentsEnabled
import com.dpx.breeze.ui.components.glassEdge
import com.dpx.breeze.ui.components.elasticFeedback
import androidx.compose.foundation.interaction.MutableInteractionSource

import com.dpx.breeze.ui.components.motionEnabled
import com.dpx.breeze.ui.components.selectionProgress
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.MusicLanguage
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiText
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun FlowCard(viewModel: MainViewModel, language: MusicLanguage) {
    val active by viewModel.flowActive.collectAsState()
    val starting by viewModel.flowStarting.collectAsState()
    val playing = active && viewModel.isPlaying.collectAsState().value
    val track = if (active) viewModel.currentMediaItem.collectAsState().value else null
    val sweep = remember { Animatable(1f) }
    val enabled = motionEnabled()
    var wasPlaying by remember { mutableStateOf(playing) }
    LaunchedEffect(playing, enabled) {
        val started = playing && !wasPlaying
        wasPlaying = playing
        if (enabled && started) {
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(420))
        } else sweep.snapTo(1f)
    }
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val glass = glassAccentsEnabled()
    val shape = RoundedCornerShape(26.dp)
    val label = language.nativeName.ifEmpty { uiText(R.string.ui_for_you) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp)
            .clip(shape).background(colors.cardBg).border(1.dp, accent.copy(alpha = .23f), shape)
            .drawWithCache {
                val wash = Brush.horizontalGradient(listOf(accent.copy(alpha = .08f), accent.copy(alpha = .24f)))
                val wave = Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = .40f)),
                    startX = size.width * .36f, endX = size.width)
                // Static paths are rebuilt on size or theme changes only.
                val paths = List(7) { line ->
                    Path().apply {
                        for (i in 0..56) {
                            val x = i / 56f
                            val y = .5f + .29f * sin(x * 2.6 * PI + line * .27).toFloat() + .035f * (line - 3)
                            if (i == 0) moveTo(size.width * .36f, size.height * y)
                            else lineTo(size.width * (.36f + x * .64f), size.height * y)
                        }
                    }
                }
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                // Magnify the same wave paths under the transport, without capturing the feed.
                val radius = 24.dp.toPx()
                val endInset = 12.dp.toPx() + radius
                val pivot = Offset(if (layoutDirection == LayoutDirection.Ltr) size.width - endInset else endInset,
                    size.height / 2)
                val lens = if (glass) Path().apply { addOval(Rect(pivot, radius)) } else null
                val band = size.width * .38f
                val shine = Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = .18f),
                    Color.Transparent), startX = 0f, endX = band)
                onDrawBehind {
                    drawRect(wash)
                    val p = sweep.value
                    val lift = 1f - .16f * 4f * p * (1f - p)
                    if (p == 1f) paths.forEach { drawPath(it, wave, style = stroke) }
                    else scale(1f, lift) { paths.forEach { drawPath(it, wave, style = stroke) } }
                    if (lens != null) clipPath(lens) {
                        drawRect(colors.cardBg)
                        drawRect(wash)
                        scale(1.24f, 1.24f * lift, pivot) {
                            paths.forEach { drawPath(it, wave, style = stroke) }
                        }
                    }
                    if (p < 1f) translate((size.width + band) * p - band) {
                        drawRect(shine, size = androidx.compose.ui.geometry.Size(band, size.height))
                    }
                }
            }
            .clickable(enabled = !starting, role = Role.Button,
                onClickLabel = uiText(if (active) R.string.ui_up_next else R.string.ui_play)) {
                if (active) {
                    viewModel.openPlayer()
                    viewModel.openQueue()
                } else viewModel.startFlow()
            }.padding(start = 19.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Text("Breeze Flow", color = colors.textPrimary, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp)
            Text(if (track == null) label + "  ·  " + uiText(R.string.flow_caption) else track.title,
                color = colors.textPrimary.copy(alpha = .8f), fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (active && !starting) {
            IconButton(onClick = viewModel::startFlow) {
                Icon(Icons.Rounded.Refresh, uiText(R.string.ui_create_my_mix), tint = colors.textPrimary)
            }
        }
        val press = remember { MutableInteractionSource() }
        val button = if (glass) Modifier.size(48.dp).elasticFeedback(press)
            .background(colors.textPrimary.copy(alpha = .71f), CircleShape)
            .then(glassEdge(24.dp, accent, .24f))
        else Modifier.size(48.dp).background(colors.textPrimary, CircleShape)
        IconButton(onClick = if (active) viewModel::togglePlayPause else viewModel::startFlow,
            interactionSource = press, enabled = !starting, modifier = button) {
            if (starting) CircularProgressIndicator(Modifier.size(21.dp), color = colors.scaffoldBg, strokeWidth = 2.dp)
            else FlowTransport(playing, colors.scaffoldBg)
        }
    }
}

@Composable
private fun FlowTransport(playing: Boolean, ink: Color) {
    val progress = selectionProgress(playing, 165)
    val label = uiText(if (playing) R.string.ui_pause else R.string.ui_play)
    val icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    Icon(icon, label, tint = ink, modifier = Modifier.size(28.dp).drawWithCache {
        val path = Path()
        val unit = size.minDimension / 24f
        onDrawWithContent {
            val p = progress.value
            if (p == (if (playing) 1f else 0f)) {
                drawContent()
                return@onDrawWithContent
            }
            val gap = 2f * p
            val half = 3.5f * (1f + p)
            val left = 8f - 2f * p
            val right = 19f - p
            val middle = 13.5f - 1.5f * p
            path.reset()
            path.moveTo(left * unit, 5f * unit)
            path.lineTo((middle - gap) * unit, (12f - half) * unit)
            path.lineTo((middle - gap) * unit, (12f + half) * unit)
            path.lineTo(left * unit, 19f * unit)
            path.close()
            path.moveTo((middle + gap) * unit, (12f - half) * unit)
            path.lineTo(right * unit, (12f - 7f * p) * unit)
            path.lineTo(right * unit, (12f + 7f * p) * unit)
            path.lineTo((middle + gap) * unit, (12f + half) * unit)
            path.close()
            drawPath(path, ink)
        }
    })
}

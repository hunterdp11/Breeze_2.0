package com.dpx.breeze.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dpx.breeze.R
import com.dpx.breeze.ui.components.elasticClick
import com.dpx.breeze.ui.components.controlGlass
import com.dpx.breeze.ui.components.glassAccentsEnabled
import com.dpx.breeze.ui.components.motionEnabled
import com.dpx.breeze.ui.components.rememberControlGlass
import com.dpx.breeze.ui.components.touchAction
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.sin

// A clear tap can remove its own button on the very next frame. Keep press
// feedback in Compose so no platform ripple animator outlives the search layer.
@Composable
internal fun SearchAction(onClick: () -> Unit, microphone: Boolean = false, content: @Composable () -> Unit) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    Box(Modifier.size(48.dp).semantics { role = Role.Button }.elasticClick(onClick = onClick),
        contentAlignment = Alignment.Center) {
        val tint = if (microphone) Modifier.background(accent.copy(alpha = .10f)) else Modifier
        Box(Modifier.size(36.dp).clip(CircleShape).then(tint)
            .then(rememberControlGlass(if (microphone) accent.copy(alpha = .05f) else c.elevatedSurfaceBg)),
            contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
internal fun VoiceSearchButton(onClick: () -> Unit) {
    val accent = BreezeTheme.accentText
    SearchAction(onClick, microphone = true) {
        Icon(Icons.Rounded.Mic, uiText(R.string.voice_search), Modifier.size(21.dp), tint = accent)
    }
}

private enum class Phase { Permission, Starting, Listening, Processing, Denied, Unavailable, Retry, Network }

internal fun spokenQuery(matches: List<String>?): String? =
    matches?.firstOrNull { it.isNotBlank() }?.trim()

@Composable
internal fun VoiceSearchOverlay(onDismiss: () -> Unit, onQuery: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val action by rememberUpdatedState(onQuery)
    val dismiss by rememberUpdatedState(onDismiss)
    var attempt by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(Phase.Permission) }
    var transcript by remember { mutableStateOf("") }
    val volume = remember { mutableFloatStateOf(0f) }
    val motion by rememberUpdatedState(motionEnabled())
    val visibility = remember { Animatable(if (motion) 0f else 1f) }
    var leaving by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val close = { leaving = true }
    LaunchedEffect(leaving, motion) {
        if (leaving) {
            if (motion) visibility.animateTo(0f, tween(155, easing = FastOutLinearInEasing))
            result?.let { action(it) } ?: dismiss()
        } else if (motion) visibility.animateTo(1f, tween(420, easing = LinearOutSlowInEasing))
        else visibility.snapTo(1f)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        phase = if (it) Phase.Starting else Phase.Denied
    }
    LaunchedEffect(attempt) {
        transcript = ""
        volume.floatValue = 0f
        when {
            !SpeechRecognizer.isRecognitionAvailable(context) -> phase = Phase.Unavailable
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                phase = Phase.Starting
            else -> {
                phase = Phase.Permission
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val active = phase == Phase.Starting || phase == Phase.Listening || phase == Phase.Processing
    if (active && !leaving) {
        // Keep one listener across partial results. Retire it before accepting a retry.
        DisposableEffect(lifecycle, attempt) {
            var live = true
            var recognizer: SpeechRecognizer? = null
            fun fail(reason: Phase) {
                if (!live) return
                live = false
                phase = reason
            }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && live) {
                    live = false
                    recognizer?.cancel()
                    dismiss()
                }
            }
            lifecycle.addObserver(observer)
            try {
                val engine = SpeechRecognizer.createSpeechRecognizer(context)
                recognizer = engine
                engine.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (live) phase = Phase.Listening
                    }
                    override fun onBeginningOfSpeech() {
                        if (live) phase = Phase.Listening
                    }
                    override fun onRmsChanged(rmsdB: Float) {
                        if (live && motion && rmsdB.isFinite()) {
                            val target = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                            volume.floatValue += (target - volume.floatValue) * .45f
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {
                        if (live) spokenQuery(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                            ?.let { transcript = it }
                    }
                    override fun onEndOfSpeech() {
                        if (live) phase = Phase.Processing
                    }
                    override fun onResults(results: Bundle?) {
                        if (!live) return
                        val query = spokenQuery(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                            ?: return fail(Phase.Retry)
                        live = false
                        result = query
                        leaving = true
                    }
                    override fun onError(error: Int) = fail(when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Phase.Denied
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> Phase.Network
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> Phase.Unavailable
                        else -> Phase.Retry
                    })
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                })
            } catch (_: SecurityException) {
                fail(Phase.Denied)
            } catch (_: RuntimeException) {
                fail(Phase.Unavailable)
            }
            onDispose {
                live = false
                lifecycle.removeObserver(observer)
                recognizer?.destroy()
            }
        }
        LaunchedEffect(phase, attempt) {
            delay(if (phase == Phase.Listening) 20000L else 9000L)
            phase = Phase.Retry
        }
    }

    val retry = when (phase) {
        Phase.Denied -> R.string.ui_settings
        Phase.Retry, Phase.Network -> R.string.ui_try_again
        else -> null
    }
    BackHandler(onBack = close)
    VoicePanel(phase, transcript, volume, retry, visibility.asState(), close) {
        if (leaving) return@VoicePanel
        if (phase == Phase.Denied) {
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)))
                onDismiss()
            } catch (_: ActivityNotFoundException) {
                phase = Phase.Unavailable
            }
        } else attempt++
    }
}

@Composable
private fun VoicePanel(
    phase: Phase,
    transcript: String,
    volume: FloatState,
    retry: Int?,
    visibility: State<Float>,
    onDismiss: () -> Unit,
    onRetry: () -> Unit
) {
    val motion = motionEnabled()
    val listening = phase == Phase.Listening
    val processing = phase == Phase.Starting || phase == Phase.Processing
    val active = listening || processing
    val level = remember { Animatable(0f) }
    LaunchedEffect(listening, motion) {
        if (motion && listening) {
            snapshotFlow { volume.floatValue }.collectLatest { sample ->
                level.animateTo(sample, tween(if (sample > level.value) 72 else 165, easing = LinearEasing))
            }
        } else if (motion) level.animateTo(0f, tween(165))
        else level.snapTo(0f)
    }
    val close = uiText(R.string.ui_close)
    // The aurora backdrop stays dark even when the app uses the light theme.
    val glass = glassAccentsEnabled()
    val control = remember(glass) {
        if (glass) Modifier.background(Color(0x44232842), CircleShape).controlGlass(dark = true)
        else Modifier.background(Color(0xFF282A3C), CircleShape)
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val flareHeight = minOf(maxHeight * .49f, 390.dp)
        val compact = maxHeight < 480.dp
        Spacer(Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = close, onClick = onDismiss
        ).drawWithCache {
            val shade = Brush.verticalGradient(
                0f to Color(0x70060916), .34f to Color(0xAE080B19),
                .67f to Color(0xF6080A18), 1f to Color(0xFF030415)
            )
            onDrawBehind { drawRect(shade, alpha = visibility.value) }
        })
        // Only the controls take system insets. The light extends behind gesture navigation.
        VoiceAurora(Modifier.fillMaxWidth().height(flareHeight), active, motion, level.asState(), visibility)
        Column(Modifier.safeDrawingPadding().widthIn(max = 560.dp).fillMaxWidth()
            .padding(horizontal = 24.dp).graphicsLayer {
                val p = visibility.value
                alpha = p
                translationY = (1f - p) * 38.dp.toPx()
            }.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            val failed = !active && phase != Phase.Permission
            val status = when (phase) {
                Phase.Listening -> R.string.voice_listening
                Phase.Processing -> R.string.voice_processing
                else -> R.string.voice_search
            }
            Row(Modifier.clip(CircleShape).then(control)
                .padding(horizontal = 15.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (failed) Icons.Rounded.MicOff else Icons.Rounded.Mic, null,
                    Modifier.size(18.dp), tint = Color.White)
                Spacer(Modifier.width(7.dp))
                Text(uiText(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            }
            val message = when (phase) {
                Phase.Denied -> R.string.voice_permission
                Phase.Unavailable -> R.string.voice_unavailable
                Phase.Network -> R.string.voice_network
                Phase.Retry -> R.string.voice_retry
                else -> R.string.ui_search_songs_artists_playlists
            }
            val hasWords = !failed && transcript.isNotBlank()
            val reveal = animateFloatAsState(if (hasWords) 1f else 0f,
                if (motion) tween(180) else snap(), label = "Voice phrase")
            Box(Modifier.fillMaxWidth().heightIn(min = if (compact) 66.dp else 104.dp)
                .padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text(if (hasWords) transcript else uiText(message), Modifier.graphicsLayer {
                    if (hasWords) {
                        translationY = (1f - reveal.value) * 7.dp.toPx()
                        alpha = .55f + .45f * reveal.value
                    }
                }.semantics { if (failed) liveRegion = LiveRegionMode.Polite },
                    color = Color.White.copy(if (hasWords) 1f else .92f),
                    fontSize = if (failed) 18.sp else if (compact) 22.sp else 26.sp,
                    lineHeight = if (failed) 25.sp else if (compact) 28.sp else 34.sp,
                    letterSpacing = (-.45).sp, fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center, maxLines = if (failed) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis)
            }
            if (retry != null) {
                Button(onClick = touchAction(onRetry), modifier = Modifier.heightIn(min = 48.dp).then(control),
                    shape = CircleShape, elevation = null,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White)) {
                    Icon(if (phase == Phase.Denied) Icons.Rounded.Settings else Icons.Rounded.Refresh,
                        null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(uiText(retry), fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(flareHeight * if (compact) .29f else .43f))
        }
    }
}

@Composable
private fun VoiceAurora(
    modifier: Modifier, active: Boolean, motion: Boolean, level: State<Float>, visibility: State<Float>
) {
    val resources = LocalContext.current.resources
    val textures by produceState<Pair<android.graphics.Bitmap, android.graphics.Bitmap>?>(null, resources) {
        value = withContext(Dispatchers.Default) {
            fun load(id: Int) = android.graphics.BitmapFactory.decodeResource(resources, id).also { it.prepareToDraw() }
            load(R.drawable.voice_horizon) to load(R.drawable.voice_veil)
        }
    }
    val (horizon, veil) = textures ?: return
    val clock = if (active && motion) rememberInfiniteTransition(label = "Voice aurora").animateFloat(
        0f, 6.2831855f, infiniteRepeatable(tween(8600, easing = LinearEasing)), label = "Drift"
    ) else null
    val strength = animateFloatAsState(if (active) 1f else .36f,
        if (motion) tween(270) else snap(), label = "Aurora strength")
    Spacer(modifier.graphicsLayer().drawWithCache {
        val lower = AuroraMesh(horizon, size, false)
        val upper = AuroraMesh(veil, size, true)
        onDrawBehind {
            val phase = clock?.value ?: 0f
            val opening = visibility.value
            val volume = level.value
            val intensity = strength.value
            val canvas = drawContext.canvas.nativeCanvas
            lower.draw(canvas, phase, opening, volume, intensity)
            upper.draw(canvas, phase, opening, volume, intensity)
        }
    })
}

// Deform two precomputed light fields. The bottom and side edges stay pinned to the window.
private class AuroraMesh(
    val texture: android.graphics.Bitmap, val size: Size, val mist: Boolean
) {
    private val columns = 32
    private val rows = 10
    private val vertices = FloatArray((columns + 1) * (rows + 1) * 2)
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        if (mist) xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
    }
    private val edge = FloatArray(columns + 1) { sin(3.1415927f * it / columns) }
    private val curl = FloatArray(rows + 1) { sin(3.1415927f * it / rows) }

    fun draw(canvas: android.graphics.Canvas, time: Float, opening: Float, level: Float, strength: Float) {
        if (opening <= 0f) return
        val t = if (mist) -time else time
        val lift = opening * ((if (mist) .78f else .65f) + .21f * level)
        paint.alpha = (255f * opening * strength).toInt().coerceIn(0, 255)
        for (i in 0..columns) {
            val x = i.toFloat() / columns
            val wave = sin(7f * x + t * 2f)
            val drift = sin(12f * x - t)
            val height = .92f + .08f * wave
            val crest = (.068f + .038f * level) * drift + .047f * wave
            val sway = edge[i] * (.056f * wave + .018f * drift)
            for (j in 0..rows) {
                val y = j.toFloat() / rows
                val index = (j * (columns + 1) + i) * 2
                vertices[index] = size.width * (x + sway * curl[j])
                vertices[index + 1] = size.height * (1f - lift * ((1f - y) * height + crest * curl[j]))
            }
        }
        canvas.drawBitmapMesh(texture, columns, rows, vertices, 0, null, 0, paint)
    }
}

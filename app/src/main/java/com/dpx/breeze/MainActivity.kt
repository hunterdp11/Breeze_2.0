package com.dpx.breeze

import kotlinx.coroutines.flow.first
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import android.graphics.Color as AndroidColor
import android.os.Bundle
import com.dpx.breeze.ui.components.controlTick
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import com.dpx.breeze.ui.screens.LocalPlaybackHeight
import com.dpx.breeze.ui.screens.LocalCollectionBusy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.Image
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.ui.components.AddToPlaylistOverlay
import com.dpx.breeze.data.MusicLanguage
import com.dpx.breeze.ui.components.BreezeColdStartSplash
import com.dpx.breeze.ui.components.StartupFrames
import com.dpx.breeze.ui.components.HomePass
import com.dpx.breeze.ui.components.TabPass
import com.dpx.breeze.ui.components.awaitCoveredDraw
import com.dpx.breeze.ui.components.BreezeGlassBackdropState
import com.dpx.breeze.ui.components.BreezeGlassSampleTransform
import com.dpx.breeze.ui.components.BreezePushOverlay
import com.dpx.breeze.ui.components.breezeGlassBackdropSource
import com.dpx.breeze.ui.components.breezeLiquidGlassDockSurface
import com.dpx.breeze.ui.components.breezeClearGlass
import com.dpx.breeze.ui.components.featherCover
import com.dpx.breeze.ui.components.landscapeTabletCover
import com.dpx.breeze.ui.components.PlayerSidePane
import com.dpx.breeze.ui.components.MiniProgressLight
import com.dpx.breeze.ui.components.rememberBreezeGlassBackdrop
import com.dpx.breeze.ui.components.HomeAccountOverlay
import com.dpx.breeze.ui.components.MiniEqualizerGlyph
import com.dpx.breeze.ui.components.MiniPlayer
import com.dpx.breeze.ui.components.MiniPlayerArtistStyle
import com.dpx.breeze.ui.components.MiniPlayerTitleStyle
import com.dpx.breeze.ui.components.MiniPlayerMorphChrome
import com.dpx.breeze.ui.components.BreezeModeTransitionKind
import com.dpx.breeze.ui.components.BreezeModeTransitionOverlay
import com.dpx.breeze.ui.components.BreezeModeTransitionRequest
import com.dpx.breeze.ui.components.BreezePlayerIcons
import com.dpx.breeze.ui.components.BreezePlaybackGlyph
import com.dpx.breeze.ui.components.PlaylistOptionsOverlay
import com.dpx.breeze.ui.components.SharePlaylistOverlay
import com.dpx.breeze.ui.components.SignOutConfirmDialog
import com.dpx.breeze.ui.components.TrackMenuContext
import com.dpx.breeze.ui.components.TrackMenuTarget
import com.dpx.breeze.ui.components.TrackOptionsOverlay
import com.dpx.breeze.ui.components.findComponentActivity
import com.dpx.breeze.ui.components.rememberMiniPlayerStyle
import com.dpx.breeze.ui.screens.DeletePlaylistDialog
import com.dpx.breeze.ui.screens.EditorialTrackCollectionScreen
import com.dpx.breeze.ui.screens.EqualizerScreen
import com.dpx.breeze.ui.screens.ForceUpdateScreen
import com.dpx.breeze.ui.screens.HomeScreen
import com.dpx.breeze.ui.screens.VoiceSearchOverlay
import com.dpx.breeze.ui.screens.ImportPlaylistScreen
import com.dpx.breeze.ui.screens.LibraryScreen
import com.dpx.breeze.ui.screens.LiveRoomStageScreen
import com.dpx.breeze.ui.components.PlayerSheetMotion
import com.dpx.breeze.ui.components.sheetEase
import com.dpx.breeze.ui.components.sheetWidth
import com.dpx.breeze.ui.screens.LyricsOverlayView
import com.dpx.breeze.ui.screens.OnboardingFlowScreen
import com.dpx.breeze.ui.screens.SignInSplash
import com.dpx.breeze.ui.screens.FullPlayerArtistStyle
import com.dpx.breeze.ui.screens.FullPlayerTitleStyle
import com.dpx.breeze.ui.screens.PlayerScreen
import com.dpx.breeze.ui.screens.PlaylistNameDialog
import com.dpx.breeze.ui.screens.PlaylistsScreen
import com.dpx.breeze.ui.screens.PrewarmArtworkPalette
import com.dpx.breeze.ui.screens.QueueOverlayView
import com.dpx.breeze.ui.screens.SettingsScreen
import com.dpx.breeze.ui.screens.SmartPlaylistDetailScreen
import com.dpx.breeze.ui.screens.UpdateSheet
import com.dpx.breeze.ui.screens.WrappedScreen
import com.dpx.breeze.ui.screens.MomentMenu
import com.dpx.breeze.ui.theme.BreezeAccentPalettes
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.theme.BreezeAppTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {
        private var hasPlayedColdStartSplash = false
    }

    private val viewModel: MainViewModel by viewModels()

    // Rebuild localized content under the overlay, keeping the same window.
    private var contentLocale by mutableStateOf("")

    private fun refreshLocale() {
        AppLanguage.bind(this)
        contentLocale = AppLanguage.selected(this) + ":" +
            AppLanguage.strings.configuration.locales.toLanguageTags()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshLocale()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (!(application as BreezeApp).trustedInstall) {
            android.widget.Toast.makeText(this, R.string.unverified_install, android.widget.Toast.LENGTH_LONG).show()
            finishAndRemoveTask()
            return
        }
        refreshLocale()

        val shouldRunColdSplash = savedInstanceState == null && !hasPlayedColdStartSplash
        if (shouldRunColdSplash) {
            hasPlayedColdStartSplash = true
        }
        var systemSplashHandedOff by mutableStateOf(!shouldRunColdSplash)

        splashScreen.setOnExitAnimationListener { splashViewProvider ->
            if (shouldRunColdSplash) {
                systemSplashHandedOff = true
                splashViewProvider.view.animate()
                    .alpha(0f)
                    .setDuration(85L)
                    .withEndAction { splashViewProvider.remove() }
                    .start()
            } else {
                splashViewProvider.remove()
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val accentId by viewModel.accentId.collectAsState()
            val batterySaver by viewModel.batterySaver.collectAsState()
            val modeSwitchSignal by viewModel.modeSwitchSignal.collectAsState()
            val glassEnabled by viewModel.glassEnabled.collectAsState()
            val languageSwitch by viewModel.languageSwitch.collectAsState()
            val showOnboarding by viewModel.showOnboarding.collectAsState()
            val userProfile by viewModel.userProfile.collectAsState()
            val isAuthBusy by viewModel.isAuthBusy.collectAsState()
            val signInStage by viewModel.signInStage.collectAsState()
            val isFeedLoading by viewModel.isFeedLoading.collectAsState()

            val palette = remember(accentId) { BreezeAccentPalettes.byId(accentId) }
            val systemDark = isSystemInDarkTheme()

            var appliedThemeMode by remember { mutableStateOf(themeMode) }
            var appliedBatterySaver by remember { mutableStateOf(batterySaver) }
            var appliedGlass by remember { mutableStateOf(glassEnabled) }
            // Keep setup free of backdrop work until the listener chooses a style.
            var setupTheme by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(if (themeMode == "system") (if (systemDark) "dark" else "light") else themeMode)
            }
            var setupGlass by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Boolean?>(null) }
            var activeModeTransition by remember { mutableStateOf<BreezeModeTransitionRequest?>(null) }
            var lastHandledSignalId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0L) }

            LaunchedEffect(themeMode, batterySaver, glassEnabled, modeSwitchSignal) {
                val sig = modeSwitchSignal
                if (sig != null && sig.id > lastHandledSignalId) {
                    lastHandledSignalId = sig.id
                    val targetDark = when {
                        sig.batterySaver -> true
                        sig.themeMode == "light" -> false
                        sig.themeMode == "system" -> systemDark
                        else -> true
                    }
                    val targetAmoled = sig.batterySaver || sig.themeMode == "amoled"
                    val kind = when {
                        sig.glassTarget == true -> BreezeModeTransitionKind.GLASS_ON
                        sig.glassTarget == false -> BreezeModeTransitionKind.GLASS_OFF
                        sig.isBatterySaverToggle && sig.batterySaver -> BreezeModeTransitionKind.BATTERY_SAVER_ON
                        sig.isBatterySaverToggle -> BreezeModeTransitionKind.BATTERY_SAVER_OFF
                        sig.themeMode == "light" -> BreezeModeTransitionKind.LIGHT
                        sig.themeMode == "dark" -> BreezeModeTransitionKind.DARK
                        sig.themeMode == "amoled" -> BreezeModeTransitionKind.OLED
                        else -> BreezeModeTransitionKind.SYSTEM
                    }
                    activeModeTransition = BreezeModeTransitionRequest(
                        id = sig.id,
                        kind = kind,
                        targetIsDark = targetDark,
                        targetIsAmoled = targetAmoled
                    )
                } else if (activeModeTransition == null) {
                    appliedThemeMode = themeMode
                    appliedBatterySaver = batterySaver
                    appliedGlass = glassEnabled
                }
            }

            val userIsDark = when {
                appliedBatterySaver -> true
                appliedThemeMode == "light" -> false
                appliedThemeMode == "system" -> systemDark
                else -> true
            }
            val userIsAmoled = appliedBatterySaver || appliedThemeMode == "amoled"
            val isDark = if (showOnboarding) setupTheme != "light" else userIsDark
            val isAmoled = if (showOnboarding) setupTheme == "amoled" else userIsAmoled

            var showSplashOverlay by remember { mutableStateOf(shouldRunColdSplash) }
            var mountAppShell by remember { mutableStateOf(!shouldRunColdSplash) }
            var splashExitProgress by remember { mutableFloatStateOf(if (shouldRunColdSplash) 0f else 1f) }
            val splashOpaque by remember { derivedStateOf { showSplashOverlay && splashExitProgress == 0f } }
            val startupFrames = remember(contentLocale) { StartupFrames() }
            val hostView = androidx.compose.ui.platform.LocalView.current

            BreezeAppTheme(
                palette = palette,
                isDark = isDark,
                isAmoled = isAmoled,
                batterySaver = appliedBatterySaver,
                animateSurfaces = !showOnboarding,
                glassEnabled = if (showOnboarding) setupGlass == true else appliedGlass
            ) {
                var setupLensReady by remember { mutableStateOf(false) }
                val prepareGlass = !appliedBatterySaver && if (showOnboarding) {
                    setupLensReady && setupGlass != false
                } else BreezeTheme.glassEnabled
                LaunchedEffect(prepareGlass) {
                    if (prepareGlass && android.os.Build.VERSION.SDK_INT >= 33) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            com.dpx.breeze.ui.components.PreparedLenses.prepare()
                        }
                    }
                }
                // CPU lens preparation can run early. GPU passes share RenderThread
                // with Next, so submit them only under the graphics loader.
                var preparingHome by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxSize()) {
                    if (mountAppShell && prepareGlass && (!showOnboarding || preparingHome)) {
                        com.dpx.breeze.ui.components.GpuShaderWarmup()
                    }
                    if (mountAppShell) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (showSplashOverlay) {
                                        val s = lerp(0.972f, 1f, splashExitProgress)
                                        scaleX = s
                                        scaleY = s
                                    }
                                }
                        ) {
                            // Measure Home beneath the opaque setup loader, keeping its
                            // composition alive when the cover fades away.
                            if (preparingHome || !showOnboarding) {
                                androidx.compose.runtime.key(contentLocale) {
                                    BreezeRootShell(viewModel, startupFrames, behindSplash = splashOpaque || showOnboarding, firstSetup = showOnboarding)
                                }
                            }
                            AnimatedVisibility(
                                visible = showOnboarding,
                                enter = androidx.compose.animation.EnterTransition.None,
                                exit = fadeOut(tween(320, easing = FastOutSlowInEasing)),
                                modifier = Modifier.fillMaxSize().pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() }
                            ) {
                                OnboardingFlowScreen(
                                    onPrepareHome = {
                                        // A fast tap may skip the stationary Appearance warm-up.
                                        setupLensReady = setupGlass == true
                                        viewModel.prepareSetupPlayback()
                                        withFrameNanos { }
                                        preparingHome = true
                                    },
                                    preparationProgress = { startupFrames.progress },
                                    awaitHome = { limit -> startupFrames.awaitSettled(limit, hostView.display?.refreshRate ?: 60f) },
                                    contentLocale = contentLocale,
                                    languageApplied = languageSwitch?.applied == true,
                                    onChooseLanguage = { viewModel.requestLanguageSwitch(it, music = false) },
                                    setupTheme = setupTheme,
                                    onChooseTheme = { setupTheme = it },
                                    setupGlass = setupGlass,
                                    onChooseGlass = { setupGlass = it },
                                    onPrepareGlass = { setupLensReady = true },
                                    userProfile = userProfile,
                                    isAuthBusy = isAuthBusy,
                                    isFeedLoading = isFeedLoading,
                                    signInStage = signInStage,
                                    onSignInWithGoogle = { viewModel.signInWithGoogle(this@MainActivity) },
                                    initialTaste = remember(viewModel, signInStage) { viewModel.musicTaste() },
                                    loadPortraits = viewModel::loadPreferencePortraits,
                                    searchArtists = viewModel::searchFavoriteArtists,
                                    onSaveTaste = viewModel::saveMusicTaste,
                                    onCompleteOnboarding = {
                                        val choice = setupGlass ?: glassEnabled
                                        appliedGlass = choice
                                        appliedThemeMode = setupTheme
                                        if (setupTheme != "amoled") appliedBatterySaver = false
                                        viewModel.completeOnboarding(choice, setupTheme)
                                    }
                                )
                            }
                        }
                    }

                    signInStage?.let { SignInSplash(it) }
                    ForceUpdateScreen(viewModel)

                    if (activeModeTransition?.kind == BreezeModeTransitionKind.GLASS_ON ||
                        activeModeTransition?.kind == BreezeModeTransitionKind.GLASS_OFF) {
                        BackHandler { }
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() })
                    }
                    BreezeModeTransitionOverlay(
                        request = activeModeTransition,
                        palette = palette,
                        onCovered = {
                            appliedThemeMode = themeMode
                            appliedBatterySaver = batterySaver
                            appliedGlass = viewModel.glassEnabled.value
                        },
                        onFinished = { reqId ->
                            if (activeModeTransition?.id == reqId) {
                                activeModeTransition = null
                            }
                            appliedThemeMode = themeMode
                            appliedBatterySaver = batterySaver
                            appliedGlass = viewModel.glassEnabled.value
                        }
                    )

                    languageSwitch?.let { change ->
                        BackHandler { }
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() }) {
                            BreezeModeTransitionOverlay(
                                request = BreezeModeTransitionRequest(
                                    id = change.id,
                                    kind = if (change.music) BreezeModeTransitionKind.MUSIC_LANGUAGE
                                        else BreezeModeTransitionKind.APP_LANGUAGE,
                                    targetIsDark = isDark,
                                    targetIsAmoled = isAmoled,
                                    languageName = if (change.music) {
                                        MusicLanguage.from(change.code).nativeName.ifBlank { uiText(R.string.personalized) }
                                    } else change.displayName,
                                    languageBadge = change.badge,
                                    resumeCovered = change.applied
                                ),
                                palette = palette,
                                onCovered = { id ->
                                    viewModel.applyLanguageSwitch(id) {
                                        AppLanguage.select(this@MainActivity, it)
                                        // Older Android versions have no system locale callback.
                                        if (android.os.Build.VERSION.SDK_INT < 33) refreshLocale()
                                    }
                                },
                                onFinished = viewModel::finishLanguageSwitch
                            )
                        }
                    }
                    if (showSplashOverlay) {
                        BreezeColdStartSplash(
                            systemSplashHandedOff = systemSplashHandedOff,
                            batterySaver = appliedBatterySaver,
                            onMountShell = { mountAppShell = true },
                            awaitHome = {
                                if (!showOnboarding && !appliedBatterySaver) {
                                    startupFrames.awaitSettled(1_200L, hostView.display?.refreshRate ?: 60f)
                                }
                            },
                            onExitProgress = { splashExitProgress = it },
                            onFinished = { showSplashOverlay = false }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumedForUpdate()
    }

    override fun onStop() {
        super.onStop()
        viewModel.checkpointPlayback()
        viewModel.flushCloudSync()
    }
}

@Composable
private fun BreezeRootShell(viewModel: MainViewModel, startupFrames: StartupFrames, behindSplash: Boolean, firstSetup: Boolean) {
    val pendingRemoval by viewModel.pendingRemoval.collectAsState()
    pendingRemoval?.let { request ->
        val theme = BreezeTheme.colors
        val keep = { viewModel.resolveRemoval(request, false) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = keep,
            containerColor = theme.dialogBg,
            title = { Text(request.title, color = theme.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(request.message, color = theme.textSecondary) },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = keep) { Text(uiText(R.string.ui_keep), color = theme.textPrimary) }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { viewModel.resolveRemoval(request, true) }) {
                    Text(uiText(R.string.ui_remove), color = if (theme.isDark) Color(0xFFFF918A) else Color(0xFFB52624))
                }
            }
        )
    }

    val mediaItemState = viewModel.currentMediaItem.collectAsState()
    val isPlayerOpenState = viewModel.isPlayerOpen.collectAsState()
    val isLyricsOpenState = viewModel.isLyricsOpen.collectAsState()
    val isQueueOpenState = viewModel.isQueueOpen.collectAsState()
    val mediaItem = mediaItemState.value
    val isPlayerOpen = isPlayerOpenState.value
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isManuallyPaused by viewModel.isManuallyPaused.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val progressState = viewModel.progress.collectAsState()
    val positionMsState = viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val activeTab by viewModel.activeTab.collectAsState()
    val likedSongs by viewModel.likedSongs.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val currentTrackLiked = remember(likedSongs, mediaItem?.id) {
        mediaItem != null && likedSongs.any { it.id == mediaItem.id }
    }
    val nextUpItem by viewModel.nextUpItem.collectAsState()
    val isQueueOpen by isQueueOpenState
    val isShuffleEnabled by viewModel.isShuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val lyricsData by viewModel.lyricsData.collectAsState()
    val lyricLines by viewModel.lyricLines.collectAsState()
    val batterySaver by viewModel.batterySaver.collectAsState()
    val lyricsEnabled by viewModel.lyricsEnabled.collectAsState()
    val areLyricsEnabled = lyricsEnabled && !batterySaver
    val isLyricsLoading by viewModel.isLyricsLoading.collectAsState()
    val isLyricsOpen by isLyricsOpenState
    val isWrappedOpen by viewModel.isWrappedOpen.collectAsState()
    val wrappedScope by viewModel.wrappedScope.collectAsState()
    val wrappedStats by viewModel.wrappedStats.collectAsState()
    val wrappedHasCareerData by viewModel.wrappedHasCareerData.collectAsState()
    val hiddenSmartTracksCount by viewModel.hiddenSmartTracksCount.collectAsState()
    val pinnedIds by viewModel.pinnedIds.collectAsState()
    val activeSmartPlaylist by viewModel.activeSmartPlaylist.collectAsState()
    val isListenAgainOpen by viewModel.isListenAgainOpen.collectAsState()
    val listenAgainTracks by viewModel.listenAgainDetail.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()
    val lastSyncedAt by viewModel.lastSyncedAt.collectAsState()
    val totalSongsListened by viewModel.totalSongsListened.collectAsState()
    val isRoomStageOpen by viewModel.isRoomStageOpen.collectAsState()
    val currentRoom by viewModel.currentRoom.collectAsState()
    val isRoomHost by viewModel.isRoomHost.collectAsState()
    val roomClosedNotice by viewModel.roomClosedNotice.collectAsState()
    val likedIdsSet = remember(likedSongs) { likedSongs.map { it.id }.toSet() }
    val showLyricsTranslation by viewModel.showLyricsTranslation.collectAsState()
    val isTranslatingLyrics by viewModel.isTranslatingLyrics.collectAsState()
    val equalizerState = viewModel.equalizerState.collectAsState()
    val labState = viewModel.equalizerEngine.lab.collectAsState()
    val labEnabled by remember(labState) { derivedStateOf { labState.value.enabled } }
    val eqEnabled = labEnabled || equalizerState.value.enabled
    val eqPreset by remember(equalizerState) { androidx.compose.runtime.derivedStateOf { equalizerState.value.selectedPreset } }
    val isEqualizerOpen by viewModel.isEqualizerOpen.collectAsState()
    val downloadedIds by viewModel.downloadedIds.collectAsState()
    val activeDownloadTasks by viewModel.activeDownloadTasks.collectAsState()
    val isImportPlaylistOpen by viewModel.isImportPlaylistOpen.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val sharePlaylistState by viewModel.sharePlaylistState.collectAsState()
    val activeArtistName by viewModel.activeArtistName.collectAsState()
    val directoryOpen by viewModel.artistDirectoryOpen.collectAsState()
    val artistProfile by viewModel.artistProfile.collectAsState()
    val isArtistLoading by viewModel.isArtistLoading.collectAsState()
    val activeRemotePlaylist by viewModel.activeRemotePlaylist.collectAsState()
    val remotePlaylistTracks by viewModel.remotePlaylistTracks.collectAsState()
    val isRemotePlaylistLoading by viewModel.isRemotePlaylistLoading.collectAsState()

    var addToPlaylistTarget by remember { mutableStateOf<MediaItem?>(null) }
    var showCreatePlaylistForSong by remember { mutableStateOf<MediaItem?>(null) }
    var trackMenuTarget by remember { mutableStateOf<TrackMenuTarget?>(null) }
    var playlistOptionsTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var playlistRenameTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var playlistDeleteTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    var voiceResult by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showMusicTaste by remember { mutableStateOf(false) }
    var showHomeSignOutDialog by remember { mutableStateOf(false) }

    val shellView = androidx.compose.ui.platform.LocalView.current
    val preparation = remember(shellView) { PreparationWindow(shellView) }
    LaunchedEffect(mediaItem?.id, isBuffering) {
        if (mediaItem != null) preparation.playbackChanged()
    }
    // Spread the first playback composition across the mini-player entrance.
    // Immediate taps and drags still mount the full player synchronously.
    var playerPrepared by remember(mediaItem != null) { mutableStateOf(false) }
    LaunchedEffect(mediaItem != null, isPlayerOpen, behindSplash) {
        if (behindSplash && !isPlayerOpen) return@LaunchedEffect
        if (mediaItem != null && !playerPrepared) {
            if (!isPlayerOpen) preparation.awaitQuiet(360L)
            playerPrepared = true
        }
    }
    if (!batterySaver && mediaItem != null) {
        PrewarmArtworkPalette(
            artUri = mediaItem?.artUri,
            isDark = BreezeTheme.colors.isDark,
            fallbackPrimary = BreezeTheme.palette.primary,
            fallbackSecondary = BreezeTheme.palette.tertiary
        )
        if (playerPrepared && !isBuffering) PrewarmArtworkPalette(
            artUri = nextUpItem?.artUri,
            isDark = BreezeTheme.colors.isDark,
            fallbackPrimary = BreezeTheme.palette.primary,
            fallbackSecondary = BreezeTheme.palette.tertiary
        )
    }

    val playerProgress = remember { Animatable(if (isPlayerOpen && mediaItem != null) 1f else 0f) }
    var pendingDismissVelocity by remember { mutableFloatStateOf(0f) }
    var pendingOpenVelocity by remember { mutableFloatStateOf(0f) }
    var suppressNextLaunchedClose by remember { mutableStateOf(false) }
    var hasRenderedSheet by remember(mediaItem != null) { mutableStateOf(false) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var miniDismissMotion by remember { mutableStateOf<State<Float>?>(null) }
    var miniContainerRect by remember { mutableStateOf<Rect?>(null) }
    var miniArtRect by remember { mutableStateOf<Rect?>(null) }
    var miniTitleRect by remember { mutableStateOf<Rect?>(null) }
    var miniArtistRect by remember { mutableStateOf<Rect?>(null) }
    var miniBarsRect by remember { mutableStateOf<Rect?>(null) }
    var miniHeartRect by remember { mutableStateOf<Rect?>(null) }
    var playerHeartRestRect by remember { mutableStateOf<Rect?>(null) }
    val playerHeartTint = remember { mutableStateOf(Color.Unspecified) }
    var miniPrevRect by remember { mutableStateOf<Rect?>(null) }
    var miniPlayRect by remember { mutableStateOf<Rect?>(null) }
    var miniNextRect by remember { mutableStateOf<Rect?>(null) }
    var playerArtRestRect by remember { mutableStateOf<Rect?>(null) }
    var playerTitleRestRect by remember { mutableStateOf<Rect?>(null) }
    var playerArtistRestRect by remember { mutableStateOf<Rect?>(null) }
    var playerPrevRestRect by remember { mutableStateOf<Rect?>(null) }
    var playerPlayRestRect by remember { mutableStateOf<Rect?>(null) }
    var playerNextRestRect by remember { mutableStateOf<Rect?>(null) }
    var isDraggingPlayer by remember { mutableStateOf(false) }
    val lyricsProgress = remember { PlayerSheetMotion(isLyricsOpen && isPlayerOpen && mediaItem != null) }
    var lyricsBtnRect by remember { mutableStateOf<Rect?>(null) }
    val queueProgress = remember { PlayerSheetMotion(isQueueOpen && isPlayerOpen && mediaItem != null) }
    var queueBtnRect by remember { mutableStateOf<Rect?>(null) }
    val sheetScope = rememberCoroutineScope()
    // The queue follows index changes while hidden. Lyrics belong to one track.
    val isQueuePrewarmed = remember(mediaItem != null, batterySaver) { mutableStateOf(false) }
    val lyricsPrepared = remember(mediaItem?.id, batterySaver, areLyricsEnabled) { mutableStateOf(false) }

    // Submit real artwork and list commands once while the covering surface is static.
    // Measuring nodes at alpha zero alone leaves HWUI shader compilation until the tap.
    val idleForDraw = remember {
        derivedStateOf {
            !isDraggingPlayer && !isQueueOpenState.value && !isLyricsOpenState.value &&
                queueProgress.value <= 0.001f && lyricsProgress.value <= 0.001f &&
                (if (isPlayerOpenState.value) playerProgress.value >= 0.999f else playerProgress.value <= 0.0005f)
        }
    }
    val prepareDraw = playerPrepared && mediaItem != null && !batterySaver && !isBuffering &&
        (isPlayerOpen || (activeTab == 0 && activeSmartPlaylist == null && !isListenAgainOpen &&
            !directoryOpen && activeArtistName == null && activeRemotePlaylist == null))
    val queueItems = viewModel.queueItems.collectAsState()
    val playerDraw = remember { mutableFloatStateOf(0f) }
    val queueDraw = remember { mutableFloatStateOf(0f) }
    val lyricsDraw = remember { mutableFloatStateOf(0f) }
    val warmPlayer by remember { derivedStateOf { playerDraw.floatValue > 0f } }
    val warmQueue by remember { derivedStateOf { queueDraw.floatValue > 0f } }
    val warmLyrics by remember { derivedStateOf { lyricsDraw.floatValue > 0f } }
    PreparePlayerSurfaces(
        preparation, prepareDraw, idleForDraw, isPlayerOpen, isQueueOpenState, isLyricsOpen,
        areLyricsEnabled && !isLyricsLoading && lyricLines.isNotEmpty(),
        isQueuePrewarmed, lyricsPrepared, playerDraw, queueDraw, lyricsDraw
    )
    val splitPlayer = landscapeTabletCover()
    val playerGlass = if (splitPlayer && !batterySaver && BreezeTheme.glassEnabled &&
        android.os.Build.VERSION.SDK_INT >= 33) {
        // The artwork fades over the mini-player lens. An opaque recording base would hide it.
        rememberBreezeGlassBackdrop(fallbackBg = Color.Transparent)
    } else null
    val drawPlayer by remember { derivedStateOf { playerProgress.value > 0.0005f } }
    val drawQueue = remember { derivedStateOf { queueProgress.value > 0.001f } }
    val drawLyrics by remember { derivedStateOf { lyricsProgress.value > 0.001f } }

    // Only crossing a visibility threshold should invalidate the shell during a morph.
    val playerBackdropVisible by remember(areLyricsEnabled) {
        derivedStateOf {
            isPlayerOpenState.value || isDraggingPlayer || playerProgress.value > 0.04f
        }
    }

    val showPlayerSheet by remember {
        derivedStateOf {
            mediaItemState.value != null && (isPlayerOpenState.value || playerProgress.value > 0.0005f)
        }
    }

    val showLyricsSheet by remember(areLyricsEnabled) {
        derivedStateOf {
            areLyricsEnabled &&
                mediaItemState.value != null && isPlayerOpenState.value &&
                (isLyricsOpenState.value || lyricsProgress.value > 0.001f)
        }
    }

    val showQueueSheet = remember {
        derivedStateOf {
            mediaItemState.value != null && isPlayerOpenState.value &&
                (isQueueOpenState.value || queueProgress.value > 0.001f)
        }
    }

    val showHeroArtwork by remember {
        derivedStateOf {
            miniArtRect != null &&
                playerArtRestRect != null &&
                playerProgress.value > 0.0005f &&
                playerProgress.value < 0.9995f
        }
    }

    val showHeroMetadata by remember {
        derivedStateOf {
            miniTitleRect != null &&
                miniArtistRect != null &&
                playerTitleRestRect != null &&
                playerArtistRestRect != null &&
                playerProgress.value > 0.0005f &&
                playerProgress.value < 0.9995f
        }
    }

    val showHeroHeart by remember {
        derivedStateOf {
            miniHeartRect != null && playerHeartRestRect != null &&
                playerProgress.value > 0.0005f && playerProgress.value < 0.9995f
        }
    }

    val showHeroTransport by remember {
        derivedStateOf {
            miniPrevRect != null &&
                miniPlayRect != null &&
                miniNextRect != null &&
                playerPrevRestRect != null &&
                playerPlayRestRect != null &&
                playerNextRestRect != null &&
                playerProgress.value > 0.0005f &&
                playerProgress.value < 0.9995f
        }
    }

    fun snapPlayerOpen(initialVelocity: Float = 0f) {
        sheetScope.launch {
            playerProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = 440f,
                    visibilityThreshold = 0.0002f
                ),
                initialVelocity = initialVelocity
            )
        }
    }

    fun snapPlayerClosed(initialVelocity: Float = 0f) {
        sheetScope.launch {
            playerProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 1.0f,
                    stiffness = 500f,
                    visibilityThreshold = 0.0005f
                ),
                initialVelocity = initialVelocity
            )
        }
    }

    LaunchedEffect(isPlayerOpen, mediaItem != null) {
        if (mediaItem == null) {
            pendingDismissVelocity = 0f
            pendingOpenVelocity = 0f
            isDraggingPlayer = false
            miniContainerRect = null
            miniArtRect = null
            miniTitleRect = null
            miniArtistRect = null
            miniBarsRect = null
            miniHeartRect = null
            playerHeartRestRect = null
            miniPrevRect = null
            miniPlayRect = null
            miniNextRect = null
            playerArtRestRect = null
            playerTitleRestRect = null
            playerArtistRestRect = null
            playerPrevRestRect = null
            playerPlayRestRect = null
            playerNextRestRect = null
            playerProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val target = if (isPlayerOpen) 1f else 0f
        if (batterySaver || abs(playerProgress.value - target) < 0.0002f) {
            playerProgress.snapTo(target)
            hasRenderedSheet = playerPrepared || isPlayerOpen
            pendingOpenVelocity = 0f
            pendingDismissVelocity = 0f
            return@LaunchedEffect
        }
        if (isPlayerOpen) {
            suppressNextLaunchedClose = false
            pendingDismissVelocity = 0f
            val openVel = pendingOpenVelocity
            pendingOpenVelocity = 0f
            if (!hasRenderedSheet && !playerPrepared) {
                // Yield one frame only on initial composition so layout settles before starting the spring clock
                withFrameNanos { }
                hasRenderedSheet = true
            }
            playerProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = 420f,
                    visibilityThreshold = 0.0002f
                ),
                initialVelocity = openVel
            )
        } else {
            if (suppressNextLaunchedClose) {
                suppressNextLaunchedClose = false
                return@LaunchedEffect
            }
            val releaseVel = pendingDismissVelocity
            pendingDismissVelocity = 0f
            playerProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 1.0f,
                    stiffness = 500f,
                    visibilityThreshold = 0.002f
                ),
                initialVelocity = releaseVel.coerceAtMost(0f)
            )
        }
    }

    BackHandler(enabled = showHomeSignOutDialog || showAccountSheet || showMusicTaste || trackMenuTarget != null || isImportPlaylistOpen || (isRoomStageOpen && !batterySaver) || isWrappedOpen || activeSmartPlaylist != null || isListenAgainOpen || isPlayerOpen || activeTab != 0) {
        when {
            showHomeSignOutDialog -> showHomeSignOutDialog = false
            showAccountSheet -> showAccountSheet = false
            showMusicTaste -> showMusicTaste = false
            trackMenuTarget != null -> trackMenuTarget = null
            isImportPlaylistOpen -> viewModel.closeImportPlaylist()
            isRoomStageOpen && !batterySaver -> viewModel.minimizeRoomStage()
            isWrappedOpen -> viewModel.closeWrapped()
            showQueueSheet.value -> if (isQueueOpen) viewModel.closeQueue()
            showLyricsSheet -> if (isLyricsOpen) viewModel.closeLyrics()
            showPlayerSheet -> if (isPlayerOpen) viewModel.closePlayer()
            activeSmartPlaylist != null -> viewModel.closeSmartPlaylist()
            isListenAgainOpen -> viewModel.closeListenAgainDetail()
            activeTab != 0 -> viewModel.setTab(0)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(preparation)
            .pointerInput(preparation) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        preparation.touch(event.changes.any { it.pressed })
                    }
                }
            }
            .onGloballyPositioned { rootCoords = it }
            .background(BreezeTheme.scaffoldBg)
    ) {
        // Shield the temporary drawing pass from touches and keep it behind the app.
        if (warmPlayer || warmQueue || warmLyrics) {
            Box(Modifier.fillMaxSize().zIndex(-0.5f).background(BreezeTheme.scaffoldBg)
                .pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() })
        }
        // Keep main tabs + bottom dock live until Full Player finishes covering the screen so glass transitions seamlessly
        // The parent layer already culls the entire backdrop at full coverage.
        // Keep its recording intact for the reverse transition instead of invalidating
        // every glass source and lens in the final frames of the spring.
        val glassBackdrop = rememberBreezeGlassBackdrop(
            enabled = BreezeTheme.glassEnabled,
            fallbackBg = BreezeTheme.scaffoldBg
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (voiceResult != null) Modifier.clearAndSetSemantics { } else Modifier)
                .graphicsLayer {
                    if (playerProgress.value >= 0.999f) {
                        alpha = 0f
                        translationX = -10_000f
                    } else {
                        alpha = 1f
                        translationX = 0f
                    }
                }
        ) {
            val playbackHeight = remember { mutableIntStateOf(0) }
            val coveredSwitch = remember { mutableStateOf<CoveredSwitch?>(null) }
            val busy = remember(preparation) { preparation::busy }
            CompositionLocalProvider(LocalPlaybackHeight provides playbackHeight, LocalCollectionBusy provides busy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .breezeGlassBackdropSource(glassBackdrop)
            ) {
            // Record navigation after a successful composition, without invalidating
            // the root again or skipping the incoming animation on a first visit.
            val visitedTabs = remember { BooleanArray(4) }
            // First setup has a separate, opaque loader. Submit the dock and glass
            // before composing the first Home list and starting thumbnail requests.
            val homePass = remember {
                mutableStateOf(if (firstSetup) HomePass.DOCK else HomePass.COMPLETE)
            }
            val homeMounted by remember { derivedStateOf { homePass.value != HomePass.DOCK } }
            val homeReady by remember { derivedStateOf { homePass.value == HomePass.COMPLETE } }
            LaunchedEffect(firstSetup) {
                if (!firstSetup) {
                    homePass.value = HomePass.COMPLETE
                    return@LaunchedEffect
                }
                startupFrames.awaitCover()
                for (pass in HomePass.entries.drop(1)) {
                    shellView.awaitCoveredDraw()
                    startupFrames.submitted(homePass.value)
                    homePass.value = pass
                    withFrameNanos { }
                }
            }
            // Use the same slots for preparation and navigation. Only one new
            // list is measured per pass, and only while the foreground is quiet.
            var preparedThrough by remember { mutableIntStateOf(0) }
            var recordingTab by remember { mutableIntStateOf(-1) }
            val tabPass = remember { mutableStateOf(TabPass.COMPLETE) }
            val previewShelf = remember { mutableStateOf(false) }
            LaunchedEffect(homeReady, behindSplash, activeTab, isPlayerOpen, batterySaver, isBuffering) {
                if (!homeReady || batterySaver || isPlayerOpen || isBuffering) return@LaunchedEffect
                if (behindSplash) {
                    startupFrames.awaitCover()
                    // Give Home its own submission before measuring the next viewport.
                    shellView.awaitCoveredDraw()
                    if (firstSetup) startupFrames.submitted(HomePass.COMPLETE)
                }
                try {
                    while (preparedThrough < 3) {
                        val next = preparedThrough + 1
                        if (!visitedTabs[next] && next != activeTab) {
                            if (behindSplash) {
                                withFrameNanos { }
                            } else {
                                preparation.awaitQuiet(520L)
                            }
                            if (firstSetup && behindSplash) tabPass.value = TabPass.HEADER
                            recordingTab = next
                        }
                        preparedThrough = next
                        if (recordingTab == next) {
                            withFrameNanos { }
                            if (behindSplash) {
                                shellView.awaitCoveredDraw()
                                // A stationary page doesn't exercise HWUI's translucent
                                // layers, the scaled lens or the selected icon variants.
                                for (sample in CoveredSwitch.samples(activeTab, next)) {
                                    coveredSwitch.value = sample
                                    withFrameNanos { }
                                    shellView.awaitCoveredDraw()
                                }
                                // The first real viewport used to compile every card, mask
                                // and border in one GPU submission. Grow it only while
                                // the destination is stationary under the opaque loader.
                                if (firstSetup) {
                                    startupFrames.submitted(next, TabPass.HEADER)
                                    for (pass in TabPass.entries.drop(1)) {
                                        tabPass.value = pass
                                        withFrameNanos { }
                                        shellView.awaitCoveredDraw()
                                        startupFrames.submitted(next, pass)
                                    }
                                }
                                if (firstSetup && next == 1 && activeTab == 0) {
                                    // Prime the reverse crossfade with the full grid in place.
                                    coveredSwitch.value = CoveredSwitch(next, activeTab, .55f, .12f)
                                    withFrameNanos { }
                                    shellView.awaitCoveredDraw()
                                }
                                coveredSwitch.value = null
                                withFrameNanos { }
                                shellView.awaitCoveredDraw()
                                if (firstSetup && next == 3 && activeTab == 0) {
                                    previewShelf.value = true
                                    withFrameNanos { }
                                    shellView.awaitCoveredDraw()
                                    previewShelf.value = false
                                    withFrameNanos { }
                                    shellView.awaitCoveredDraw()
                                }
                            } else {
                                withFrameNanos { }
                            }
                            recordingTab = -1
                        }
                    }
                } finally {
                    previewShelf.value = false
                    coveredSwitch.value = null
                    recordingTab = -1
                }
            }
            val previousTab = remember { intArrayOf(activeTab) }
            val tabForward = remember(activeTab) { activeTab > previousTab[0] }
            SideEffect {
                visitedTabs[activeTab] = true
                previousTab[0] = activeTab
            }

            val tabsMeasured = preparedThrough == 3 && recordingTab == -1
            val historySlide = remember { Animatable(if (isListenAgainOpen) 1f else 0f) }
            val historyCoversTabs by remember { derivedStateOf { historySlide.value >= 1f } }
            val tabsReady = batterySaver || isPlayerOpen || isBuffering || tabsMeasured
            val startupProbe = if (behindSplash && homeReady) Modifier.drawWithContent {
                drawContent()
                startupFrames.drawn(tabsReady)
            } else Modifier
            Box(modifier = Modifier.fillMaxSize().then(startupProbe)) {
                for (tab in 0..3) {
                    if (firstSetup && !homeMounted) continue
                    if (tab == activeTab || visitedTabs[tab] || tab <= preparedThrough) key(tab) {
                        val isSelected = activeTab == tab
                        val underHome = tab == recordingTab && !isSelected && !batterySaver
                        val preview = if (firstSetup && behindSplash && underHome) tabPass else null
                        val tabProgress = remember(tab) {
                            Animatable(if (isSelected && previousTab[0] == tab) 1f else 0f)
                        }
                        // The backdrop is replayed by both lenses. Omit hidden
                        // page references without disposing their layout or state.
                        val tabVisible by remember(tabProgress) {
                            derivedStateOf { tabProgress.value > 0.001f }
                        }
                        LaunchedEffect(isSelected, batterySaver) {
                            val target = if (isSelected) 1f else 0f
                            if (batterySaver) tabProgress.snapTo(target)
                            else if (tabProgress.value != target) {
                                tabProgress.animateTo(target, tween(250, easing = FastOutSlowInEasing))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (underHome) Modifier.zIndex(-1f).clearAndSetSemantics { } else Modifier)
                                .drawWithContent {
                                    if (underHome || (tabVisible && !historyCoversTabs)) drawContent()
                                }
                                .graphicsLayer {
                                    val sample = if (behindSplash) coveredSwitch.value else null
                                    val p = when {
                                        historyCoversTabs -> 0f
                                        sample == null -> tabProgress.value
                                        tab == sample.target -> sample.progress
                                        tab == sample.from -> 1f - sample.progress
                                        else -> tabProgress.value
                                    }
                                    // Keep the visible page on the same compositing path at
                                    // alpha 1 as during the fade. Otherwise HWUI replays the
                                    // entire page directly into the glass on the last frame.
                                    compositingStrategy = if (!batterySaver && (p > 0.001f || underHome)) {
                                        CompositingStrategy.Offscreen
                                    } else CompositingStrategy.Auto
                                    if (p <= 0.001f) {
                                        // Populate the display list behind the current opaque page.
                                        if (underHome && !behindSplash && !historyCoversTabs) {
                                            alpha = 1f
                                            translationX = 0f
                                            return@graphicsLayer
                                        }
                                        alpha = 0f
                                        translationX = -10_000f
                                        return@graphicsLayer
                                    }
                                    alpha = p
                                    val scale = lerp(0.985f, 1f, p)
                                    scaleX = scale
                                    scaleY = scale
                                    val dir = if (sample?.forward ?: tabForward) 1f else -1f
                                    translationX = if (sample?.let { tab == it.target } ?: isSelected) {
                                        (1f - p) * size.width * 0.12f * dir
                                    } else {
                                        -(1f - p) * size.width * 0.07f * dir
                                    }
                                }
                        ) {
                            when (tab) {
                                0 -> HomeScreen(
                                    covered = behindSplash,
                                    startupPass = if (firstSetup) homePass else null,
                                    previewShelf = if (firstSetup && behindSplash) previewShelf else null,
                                    viewModel = viewModel,
                                    onVoiceSearch = { voiceResult = it },
                                    onAddToPlaylist = { addToPlaylistTarget = it },
                                    onTrackLongClick = { song, ctx -> trackMenuTarget = TrackMenuTarget(song, ctx) },
                                    onOpenAccountSheet = { showAccountSheet = true }
                                )
                                1 -> PlaylistsScreen(
                                    startupPass = preview,
                                    likedIds = likedIdsSet,
                                    tabReady = {
                                        (firstSetup && tabsMeasured) ||
                                            (tabsMeasured && activeTab == 0 && !isListenAgainOpen &&
                                                !isPlayerOpenState.value && !isBuffering && activeSmartPlaylist == null) ||
                                            (isSelected && tabProgress.value >= 0.999f && !isPlayerOpenState.value &&
                                                viewModel.activeSmartPlaylist.value == null)
                                    },
                                    awaitIdle = { preparation.awaitQuiet(if (behindSplash) 0L else 450L) },
                                    viewModel = viewModel,
                                    onTrackLongClick = { song, ctx -> trackMenuTarget = TrackMenuTarget(song, ctx) },
                                    onOpenPlaylistOptions = { playlistOptionsTarget = it },
                                    onSharePlaylist = { viewModel.openSharePlaylist(it) }
                                )
                                2 -> LibraryScreen(
                                    startupPass = preview,
                                    viewModel = viewModel,
                                    prepareCollections = tabsMeasured && !behindSplash && !isPlayerOpen &&
                                        !isBuffering && !isListenAgainOpen && activeSmartPlaylist == null &&
                                        !directoryOpen && (activeTab == 0 || isSelected),
                                    awaitIdle = { preparation.awaitQuiet(if (isSelected) 380L else 950L) },
                                    onTrackLongClick = { song, ctx -> trackMenuTarget = TrackMenuTarget(song, ctx) }
                                )
                                else -> SettingsScreen(startupPass = preview, viewModel = viewModel, onEditTaste = { showMusicTaste = true })
                            }
                        }
                    }
                }
            }

            var cachedSmartPlaylist by remember { mutableStateOf(activeSmartPlaylist) }
            if (activeSmartPlaylist != null) cachedSmartPlaylist = activeSmartPlaylist
            // Start as soon as Playlists is placed. Waiting for splash dismissal
            // leaves a cold renderer if the listener opens On Repeat immediately.
            var firstMix by remember(userProfile?.uid, batterySaver) {
                mutableStateOf<com.dpx.breeze.data.SmartPlaylist?>(null)
            }
            val prepareMix = tabsMeasured &&
                !batterySaver && !isBuffering && !isPlayerOpen &&
                activeSmartPlaylist == null && cachedSmartPlaylist == null && activeTab in 0..2
            LaunchedEffect(prepareMix, behindSplash, userProfile?.uid, activeSmartPlaylist != null) {
                if (activeSmartPlaylist != null) {
                    firstMix = null
                    return@LaunchedEffect
                }
                if (prepareMix && firstMix == null) {
                    // Wait reactively for ON_REPEAT after clean install / sign-in instead of a one-shot snapshot.
                    var readyMix: com.dpx.breeze.data.SmartPlaylist? = null
                    viewModel.smartPlaylists.first { list ->
                        readyMix = list.firstOrNull {
                            it.type == com.dpx.breeze.data.SmartPlaylistType.ON_REPEAT && it.tracks.isNotEmpty()
                        }
                        readyMix != null
                    }
                    if (behindSplash) startupFrames.awaitCover() else preparation.awaitQuiet(420L)
                    firstMix = readyMix
                }
            }

            // Premeasure only the first viewport during idle Home time. The
            // actual tap still snapshots the latest history in the view model.
            var preparedHistory by remember(userProfile?.uid, batterySaver) {
                mutableStateOf<List<MediaItem>?>(null)
            }
            val canPrepareHistory = tabsMeasured && activeTab == 0 && !isPlayerOpen &&
                !isBuffering && !batterySaver && !behindSplash && activeSmartPlaylist == null
            LaunchedEffect(canPrepareHistory, isListenAgainOpen) {
                if (isListenAgainOpen) {
                    preparedHistory = null
                } else if (canPrepareHistory && preparedHistory == null) {
                    val history = viewModel.listenAgain.first { it.isNotEmpty() }
                    preparation.awaitQuiet(650L)
                    preparedHistory = history
                }
            }
            BreezePushOverlay(
                visible = isListenAgainOpen,
                slide = historySlide,
                prepare = preparedHistory != null && !isListenAgainOpen,
                onSwipeBack = { viewModel.closeListenAgainDetail() },
                modifier = Modifier.fillMaxSize()
            ) {
                EditorialTrackCollectionScreen(
                    title = uiText(R.string.ui_listen_again),
                    subtitle = uiText(R.string.ui_tracks_from_your_recent_rotation),
                    badgeLabel = uiText(R.string.ui_recent_rotation),
                    badgeIcon = Icons.Rounded.History,
                    accentPrimary = BreezeTheme.palette.primary,
                    accentSecondary = BreezeTheme.palette.secondary,
                    tracks = if (isListenAgainOpen) listenAgainTracks else preparedHistory ?: listenAgainTracks,
                    warmVisible = if (isListenAgainOpen) viewModel::warmVisibleTracks else null,
                    preparing = preparedHistory != null && !isListenAgainOpen,
                    likedIds = likedIdsSet,
                    downloadedIds = downloadedIds,
                    activeDownloadTasks = activeDownloadTasks,
                    currentPlayingId = mediaItem?.id,
                    isAudioPlaying = isListenAgainOpen && isPlaying,
                    hasMiniPlayer = mediaItem != null,
                    emptyTitle = uiText(R.string.ui_no_recent_tracks_yet),
                    emptyMessage = uiText(R.string.ui_start_playing_music_to_build_your_listen_again_history),
                    defaultSavePlaylistPrefix = "Listen Again",
                    onBack = { viewModel.closeListenAgainDetail() },
                    onPlayTracks = { ordered, shuffle ->
                        viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                    },
                    onToggleLike = { viewModel.toggleLike(it) },
                    onDownloadTracks = { songs -> viewModel.downloadCollection("Listen Again", songs) },
                    onOpenTrackOptions = { song ->
                        trackMenuTarget = TrackMenuTarget(song, TrackMenuContext.HISTORY)
                    },
                    onSaveAsPlaylist = { name, songs ->
                        viewModel.saveSmartPlaylistToLibrary(name, songs)
                    }
                )
            }

            val mixCover = if (behindSplash && prepareMix && firstMix != null) startupFrames else null
            BreezePushOverlay(
                coveredStartup = mixCover,
                isolateViewport = true,
                visible = activeSmartPlaylist != null,
                onSwipeBack = { viewModel.closeSmartPlaylist() },
                prepare = firstMix != null && cachedSmartPlaylist == null,
                modifier = Modifier.fillMaxSize()
            ) {
                DisposableEffect(Unit) { onDispose { cachedSmartPlaylist = null } }
                (cachedSmartPlaylist ?: firstMix)?.let { smartPl ->
                    SmartPlaylistDetailScreen(
                        playlist = smartPl,
                        onViewportReady = mixCover?.let { frames -> { frames.mixReady() } },
                        warmVisible = if (activeSmartPlaylist != null) viewModel::warmVisibleTracks else null,
                        preparing = cachedSmartPlaylist == null,
                        likedIds = likedIdsSet,
                        downloadedIds = downloadedIds,
                        activeDownloadTasks = activeDownloadTasks,
                        hiddenTracksCount = hiddenSmartTracksCount,
                        currentPlayingId = if (cachedSmartPlaylist == null) null else mediaItem?.id,
                        isAudioPlaying = cachedSmartPlaylist != null && isPlaying,
                        hasMiniPlayer = mediaItem != null,
                        onClose = { viewModel.closeSmartPlaylist() },
                        onPlayAll = { tracks, idx, shuffle ->
                            viewModel.playSmartPlaylist(tracks, idx, shuffle)
                        },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onOpenTrackOptions = { song ->
                            trackMenuTarget = TrackMenuTarget(song, TrackMenuContext.SMART_PLAYLIST)
                        },
                        onRestoreHiddenTracks = { viewModel.restoreHiddenSmartTracks() },
                        onSaveMixSnapshot = { name, tracks ->
                            viewModel.saveSmartPlaylistToLibrary(name, tracks)
                        },
                        onDownloadMix = { songs -> viewModel.downloadCollection(smartPl.title, songs) },
                        onRemixRediscovery = { viewModel.reshuffleRediscoveryMix() }
                    )
                }
            }

            val artistMotion = com.dpx.breeze.ui.components.rememberArtworkMotion()
            // Artist and release pages share the tab backdrop beneath the dock.
            BreezePushOverlay(visible = directoryOpen, onSwipeBack = { viewModel.showArtists(false) },
                modifier = Modifier.fillMaxSize()) {
                com.dpx.breeze.ui.screens.ArtistsScreen(viewModel, artistMotion)
            }

            BreezePushOverlay(
                artwork = artistMotion,
                visible = activeArtistName != null,
                onSwipeBack = { viewModel.closeArtist() },
                modifier = Modifier.fillMaxSize()
            ) {
                artistProfile?.let { profile ->
                    val artistTitle = profile.artist.name
                    EditorialTrackCollectionScreen(
                        title = artistTitle,
                        subtitle = profile.artist.subtitle.takeUnless { it == "Artist" }.orEmpty(),
                        badgeLabel = uiText(R.string.ui_artist),
                        badgeIcon = Icons.Rounded.Person,
                        accentPrimary = BreezeTheme.palette.primary,
                        accentSecondary = BreezeTheme.palette.secondary,
                        tracks = profile.topTracks,
                        likedIds = likedIdsSet,
                        downloadedIds = downloadedIds,
                        activeDownloadTasks = activeDownloadTasks,
                        isLoading = isArtistLoading,
                        currentPlayingId = mediaItem?.id,
                        isAudioPlaying = isPlaying,
                        hasMiniPlayer = mediaItem != null,
                        emptyTitle = "No tracks found for $artistTitle",
                        emptyMessage = uiText(R.string.ui_try_another_artist_or_check_your_internet_connection),
                        heroArtworkUrl = profile.artist.thumbnailUrl,
                        artistFollow = { com.dpx.breeze.ui.screens.ArtistFollowButton(viewModel, profile.artist) },
                        artistShelves = { com.dpx.breeze.ui.screens.ArtistShelves(viewModel, profile) },
                        defaultSavePlaylistPrefix = artistTitle,
                        onBack = { viewModel.closeArtist() },
                        onPlayTracks = { ordered, shuffle ->
                            viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                        },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onDownloadTracks = { songs -> viewModel.downloadCollection(artistTitle, songs) },
                        onOpenTrackOptions = { song ->
                            trackMenuTarget = TrackMenuTarget(song, TrackMenuContext.SEARCH)
                        },
                        onSaveAsPlaylist = { name, songs ->
                            viewModel.saveSmartPlaylistToLibrary(name, songs)
                        }
                    )
                }
            }

            var cachedRemotePlaylist by remember { mutableStateOf(activeRemotePlaylist) }
            if (activeRemotePlaylist != null) cachedRemotePlaylist = activeRemotePlaylist

            BreezePushOverlay(
                visible = activeRemotePlaylist != null,
                onSwipeBack = { viewModel.closeRemotePlaylist() },
                modifier = Modifier.fillMaxSize()
            ) {
                cachedRemotePlaylist?.let { remotePl ->
                    EditorialTrackCollectionScreen(
                        title = remotePl.title,
                        subtitle = remotePl.trackCountText ?: remotePl.author,
                        badgeLabel = if (remotePl.id.startsWith("MPRE")) uiText(R.string.artist_release) else uiText(R.string.ui_playlist),
                        badgeIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                        accentPrimary = BreezeTheme.palette.primary,
                        accentSecondary = BreezeTheme.palette.secondary,
                        tracks = remotePlaylistTracks,
                        likedIds = likedIdsSet,
                        downloadedIds = downloadedIds,
                        activeDownloadTasks = activeDownloadTasks,
                        isLoading = isRemotePlaylistLoading,
                        currentPlayingId = mediaItem?.id,
                        isAudioPlaying = isPlaying,
                        hasMiniPlayer = mediaItem != null,
                        emptyTitle = "Couldn't load ${remotePl.title}",
                        emptyMessage = uiText(R.string.ui_check_your_internet_connection_and_try_again),
                        heroArtworkUrl = remotePl.thumbnailUrl,
                        defaultSavePlaylistPrefix = remotePl.title,
                        onBack = { viewModel.closeRemotePlaylist() },
                        onPlayTracks = { ordered, shuffle ->
                            viewModel.playSmartPlaylist(ordered, startIndex = 0, shuffle = shuffle)
                        },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onDownloadTracks = { songs -> viewModel.downloadCollection(remotePl.title, songs) },
                        onOpenTrackOptions = { song ->
                            trackMenuTarget = TrackMenuTarget(song, TrackMenuContext.SEARCH)
                        },
                        onSaveAsPlaylist = { name, songs ->
                            viewModel.saveSmartPlaylistToLibrary(name, songs)
                        }
                    )
                }
            }

            }

            }

            // Docked Navigation Bar + Floating Minimal MiniPlayer (kept mounted so close has zero layout spike)
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { playbackHeight.intValue = it.height },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = mediaItem != null,
                    enter = if (batterySaver) fadeIn(tween(0)) else slideInVertically { it } + fadeIn(tween(220)),
                    exit = if (batterySaver) fadeOut(tween(0)) else slideOutVertically { it } + fadeOut(tween(180))
                ) {
                    mediaItem?.let { item ->
                        val fallbackTravelPx = remember(rootCoords) {
                            (rootCoords?.size?.height?.toFloat() ?: 1800f).coerceAtLeast(1f)
                        }
                        MiniPlayer(
                            mediaItem = item,
                            isPlaying = isPlaying,
                            isBarsAnimating = !batterySaver && isPlaying && !showPlayerSheet,
                            isBuffering = isBuffering,
                            isLiked = currentTrackLiked,
                            backdropState = glassBackdrop,
                            expandProgressProvider = { playerProgress.value },
                            hideArtworkProvider = { showHeroArtwork },
                            hideTransportProvider = { showHeroTransport },
                            hideMetadataProvider = { showHeroMetadata },
                            onContainerPositioned = { boxCoords, motion ->
                                miniDismissMotion = motion
                                if (motion.value != 0f) return@MiniPlayer
                                val root = rootCoords
                                if (root != null && root.isAttached && boxCoords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(boxCoords, clipBounds = false)
                                    val cur = miniContainerRect
                                    if (!rect.isEmpty && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                                    ) {
                                        miniContainerRect = rect
                                    }
                                }
                            },
                            onArtworkPositioned = { artCoords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && artCoords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(artCoords, clipBounds = false)
                                    val cur = miniArtRect
                                    if (!rect.isEmpty && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f)
                                    ) {
                                        miniArtRect = rect
                                    }
                                }
                            },
                            onTitlePositioned = { titleCoords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && titleCoords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(titleCoords, clipBounds = false)
                                    val cur = miniTitleRect
                                    if (!rect.isEmpty && rect.left > -500f && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                                    ) miniTitleRect = rect
                                }
                            },
                            onArtistPositioned = { artistCoords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && artistCoords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(artistCoords, clipBounds = false)
                                    val cur = miniArtistRect
                                    if (!rect.isEmpty && rect.left > -500f && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                                    ) miniArtistRect = rect
                                }
                            },
                            onBarsPositioned = { barsCoords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && barsCoords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(barsCoords, clipBounds = false)
                                    val cur = miniBarsRect
                                    if (!rect.isEmpty && rect.left > -500f && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f)
                                    ) miniBarsRect = rect
                                }
                            },
                            onHeartPositioned = { coords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && coords.isAttached && playerProgress.value <= 0.0005f) {
                                    val rect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    if (!rect.isEmpty && rect.top < root.size.height) {
                                        // The like press scales its parent. Keep that transient scale
                                        // out of the resting bounds used when the player closes.
                                        val x = rect.center.x - coords.size.width / 2f
                                        val y = rect.center.y - coords.size.height / 2f
                                        miniHeartRect = Rect(x, y, x + coords.size.width, y + coords.size.height)
                                    }
                                }
                            },
                            onPrevPositioned = { coords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && coords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    val cur = miniPrevRect
                                    if (!rect.isEmpty && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                                    ) miniPrevRect = rect
                                }
                            },
                            onPlayPositioned = { coords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && coords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    val cur = miniPlayRect
                                    if (!rect.isEmpty && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                                    ) miniPlayRect = rect
                                }
                            },
                            onNextPositioned = { coords ->
                                val root = rootCoords
                                if (root != null && root.isAttached && coords.isAttached && playerProgress.value <= 0.001f) {
                                    val rect = root.localBoundingBoxOf(coords, clipBounds = false)
                                    val cur = miniNextRect
                                    if (!rect.isEmpty && rect.top < root.size.height &&
                                        (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                                    ) miniNextRect = rect
                                }
                            },
                            onExpandDragStart = {
                                isDraggingPlayer = true
                            },
                            onExpandDragDelta = { dy ->
                                val travelPx = (miniContainerRect?.top ?: fallbackTravelPx).coerceAtLeast(1f)
                                val next = (playerProgress.value - dy / travelPx).coerceIn(0f, 1f)
                                sheetScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    playerProgress.snapTo(next)
                                }
                            },
                            onExpandDragEnd = { velocityY ->
                                isDraggingPlayer = false
                                val travelPx = (miniContainerRect?.top ?: fallbackTravelPx).coerceAtLeast(1f)
                                val clampedVel = velocityY.coerceIn(-6000f, 6000f)
                                val shouldOpen = when {
                                    clampedVel < -650f -> true
                                    clampedVel > 650f -> false
                                    else -> playerProgress.value > 0.28f
                                }
                                if (shouldOpen) {
                                    pendingOpenVelocity = (-(clampedVel / travelPx)).coerceAtLeast(0f)
                                    viewModel.openPlayer()
                                } else {
                                    snapPlayerClosed(initialVelocity = -(clampedVel / travelPx))
                                }
                            },
                            onExpandDragCancel = {
                                isDraggingPlayer = false
                                snapPlayerClosed()
                            },
                            onPlayPause = { viewModel.togglePlayPause() },
                            onPrevious = { viewModel.skipToPrevious() },
                            onNext = { viewModel.skipToNext() },
                            onToggleLike = { viewModel.toggleLike(item) },
                            onClose = { viewModel.stopPlayback() },
                            onClick = { viewModel.openPlayer() }
                        )
                    }
                }

                BreezeBottomNavDock(
                    behindSplash = behindSplash,
                    coveredSwitch = coveredSwitch,
                    activeIndex = activeTab,
                    backdropState = glassBackdrop,
                    onSelectTab = { tab ->
                        if (tab != activeTab || directoryOpen || activeArtistName != null || activeRemotePlaylist != null) {
                            shellView.controlTick()
                            viewModel.setTab(tab)
                        }
                    }
                )
            }
        }

        // Register above the underlying tab/detail handlers, below player menus.
        // Consume repeated Back during sheet exit so it cannot pop the next layer.
        if (showPlayerSheet && !isRoomStageOpen && !isWrappedOpen && !isImportPlaylistOpen &&
            !showAccountSheet && trackMenuTarget == null && !isEqualizerOpen) {
            BackHandler {
                when {
                    showQueueSheet.value -> if (isQueueOpen) viewModel.closeQueue()
                    showLyricsSheet -> if (isLyricsOpen) viewModel.closeLyrics()
                    isPlayerOpen -> viewModel.closePlayer()
                }
            }
        }

        if (playerPrepared || showPlayerSheet || isDraggingPlayer) mediaItem?.let { item ->
            val density = LocalDensity.current
            // Both the morph and the resting player draw the same painter. Start the
            // request before measuring either surface, even on the first quick tap.
            val context = androidx.compose.ui.platform.LocalContext.current
            val widthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val artSize = with(density) { widthDp.dp.roundToPx() }.coerceAtLeast(1)
            val request = remember(context, item.artUri, artSize) {
                ImageRequest.Builder(context).data(item.artUri).size(artSize, artSize)
                    .scale(coil.size.Scale.FILL).precision(coil.size.Precision.INEXACT).build()
            }
            val defaultCover = androidx.compose.ui.res.painterResource(R.drawable.breeze_album_placeholder)
            val cover = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop,
                placeholder = defaultCover, error = defaultCover, fallback = defaultCover,
                filterQuality = FilterQuality.Medium)
            val isLiked = currentTrackLiked
            val miniStyle = rememberMiniPlayerStyle()

            val darkGlass = BreezeTheme.colors.isDark
            // Scrim behind the expanding/collapsing Player morph pill
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = playerProgress.value
                if (p <= 0.0005f || p >= 0.9995f) return@Canvas
                drawRect(Color.Black.copy(alpha = (p * 0.40f).coerceIn(0f, 0.40f)))
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .preparingUnderlay(warmPlayer)
                    .drawWithContent { if (warmPlayer || drawPlayer) drawContent() }
                    .graphicsLayer {
                        val p = playerDraw.value.takeIf { it > 0f } ?: playerProgress.value
                        // Continue the docked mini-player shadow on the moving outline.
                        val shadowFade = (1f - p / 0.28f).coerceIn(0f, 1f)
                        shadowElevation = if (batterySaver) 0f else (if (darkGlass) 12.dp else 8.dp).toPx() * shadowFade
                        ambientShadowColor = Color.Black.copy(alpha = if (darkGlass) 0.40f else 0.12f)
                        spotShadowColor = Color.Black.copy(alpha = if (darkGlass) 0.50f else 0.16f)
                        val coveredByQueue = queueProgress.value >= 0.999f
                        val coveredByLyrics = areLyricsEnabled && lyricsProgress.value >= 0.999f
                        if (p <= 0.0005f || (!splitPlayer && (coveredByQueue || coveredByLyrics))) {
                            alpha = 0f
                            translationX = -10_000f
                            return@graphicsLayer
                        }
                        translationX = 0f
                        alpha = 1f
                        val miniBox = miniContainerRect
                        if (miniBox != null && p < 0.9995f) {
                            val l = lerp(miniBox.left, 0f, p).coerceIn(0f, size.width)
                            val t = lerp(miniBox.top, 0f, p).coerceIn(0f, size.height)
                            val r = lerp(miniBox.right, size.width, p).coerceIn(l, size.width)
                            val b = lerp(miniBox.bottom, size.height, p).coerceIn(t, size.height)
                            val w = (r - l).coerceAtLeast(1f)
                            val h = (b - t).coerceAtLeast(1f)
                            val rad = playerMorphRadius(miniBox.height, w, h, p)
                            shape = MorphingRoundRectShape(l, t, r, b, rad)
                            clip = true
                            translationY = 0f
                        } else {
                            shape = RectangleShape
                            clip = false
                            translationY = if (p >= 0.9995f) 0f else (1f - p) * size.height
                        }
                    }.graphicsLayer {
                        compositingStrategy = morphStrategy(playerDraw.value.takeIf { it > 0f } ?: playerProgress.value)
                    }
            ) {
                // Live Liquid Glass underlay during early morph (zero composition reads of playerProgress for blink-free handoff)
                val colors = BreezeTheme.colors
                if (BreezeTheme.glassEnabled) {
                    val rootW = (rootCoords?.size?.width?.toFloat() ?: 1080f).coerceAtLeast(1f)
                    val rootH = (rootCoords?.size?.height?.toFloat() ?: 2400f).coerceAtLeast(1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = playerProgress.value
                                // The solid player fill reaches full opacity at 40%.
                                // Keep the lens opaque beneath it to avoid showing unblurred rows.
                                alpha = if (p > 0.0005f && p < 0.40f) 1f else 0f
                            }
                            .drawWithContent {
                                val p = playerProgress.value
                                if (p > 0.0005f && p < 0.40f) drawContent()
                            }
                            .breezeClearGlass(
                                state = glassBackdrop,
                                enabled = true,
                                tintColor = Color.Transparent,
                                isDark = colors.isDark,
                                playerGlass = true,
                                sampleTransformProvider = { BreezeGlassSampleTransform(0f, 0f, 1f, 1f) },
                                capsuleBoundsProvider = {
                                    val miniBox = miniContainerRect
                                    val p = playerProgress.value
                                    if (miniBox != null && p < 0.45f) {
                                        val l = lerp(miniBox.left, 0f, p).coerceIn(0f, rootW)
                                        val t = lerp(miniBox.top, 0f, p).coerceIn(0f, rootH)
                                        val r = lerp(miniBox.right, rootW, p).coerceIn(l, rootW)
                                        val b = lerp(miniBox.bottom, rootH, p).coerceIn(t, rootH)
                                        val rad = playerMorphRadius(miniBox.height, r - l, b - t, p)
                                        com.dpx.breeze.ui.components.BreezeGlassCapsuleBounds(l, t, r, b, rad)
                                    } else {
                                        null
                                    }
                                }
                            )
                    )
                }

                val playingDownload by remember(item.id) {
                    derivedStateOf { activeDownloadTasks[item.id] }
                }
                PlayerScreen(
                    mediaItem = item,
                    cover = cover,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    isLiked = isLiked,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    isManuallyPaused = isManuallyPaused,
                    hasWordSync = lyricsData?.hasWordSync == true,
                    isDownloaded = item.id in downloadedIds,
                    downloadProgress = playingDownload?.progress,
                    downloadTask = playingDownload,
                    isEqualizerEnabled = eqEnabled,
                    equalizerPreset = if (labEnabled) "Sound Lab" else eqPreset,
                    lyricsEnabled = areLyricsEnabled,
                    progressProvider = { progressState.value },
                    positionMsProvider = { positionMsState.value },
                    durationMs = durationMs,
                    splitPlayer = splitPlayer,
                    panelProgress = { maxOf(queueProgress.value, lyricsProgress.value) },
                    sharedBackdrop = playerGlass,
                    backdropUncovered = { splitPlayer || (queueProgress.value <= 0.001f && lyricsProgress.value <= 0.001f) },
                    isBackdropActive = !batterySaver && playerBackdropVisible &&
                        !isWrappedOpen && !isRoomStageOpen && !isEqualizerOpen,
                    isSheetVisible = showPlayerSheet,
                    sheetProgressProvider = { playerDraw.value.takeIf { it > 0f } ?: playerProgress.value },
                    hideArtworkProvider = { showHeroArtwork },
                    hideTransportProvider = { showHeroTransport },
                    hideMetadataProvider = { showHeroMetadata },
                    onArtworkRestRectChanged = { rect ->
                        if (playerArtRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerArtRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                            ) {
                                playerArtRestRect = rect
                            }
                        }
                    },
                    onTitleRestRectChanged = { rect ->
                        if (playerTitleRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerTitleRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                            ) {
                                playerTitleRestRect = rect
                            }
                        }
                    },
                    onArtistRestRectChanged = { rect ->
                        if (playerArtistRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerArtistRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f || abs(cur.width - rect.width) > 0.5f || abs(cur.height - rect.height) > 0.5f)
                            ) {
                                playerArtistRestRect = rect
                            }
                        }
                    },
                    hideHeartProvider = { showHeroHeart },
                    onHeartRestRectChanged = { rect -> playerHeartRestRect = rect },
                    onHeartTintChanged = { tint -> playerHeartTint.value = tint },
                    onPrevRestRectChanged = { rect ->
                        if (playerPrevRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerPrevRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                            ) {
                                playerPrevRestRect = rect
                            }
                        }
                    },
                    onPlayRestRectChanged = { rect ->
                        if (playerPlayRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerPlayRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                            ) {
                                playerPlayRestRect = rect
                            }
                        }
                    },
                    onNextRestRectChanged = { rect ->
                        if (playerNextRestRect == null || playerProgress.value <= 0.001f || playerProgress.value >= 0.995f) {
                            val cur = playerNextRestRect
                            if (!rect.isEmpty && rect.left > -500f && rect.width > 1f &&
                                (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f)
                            ) {
                                playerNextRestRect = rect
                            }
                        }
                    },
                    onLyricsButtonRectChanged = { rect ->
                        val cur = lyricsBtnRect
                        if (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f) {
                            lyricsBtnRect = rect
                        }
                    },
                    onQueueButtonRectChanged = { rect ->
                        val cur = queueBtnRect
                        if (cur == null || abs(cur.left - rect.left) > 0.5f || abs(cur.top - rect.top) > 0.5f) {
                            queueBtnRect = rect
                        }
                    },
                    nextUpItem = nextUpItem,
                    onPlayPause = { viewModel.togglePlayPause() },
                    onSeek = { viewModel.seekToFraction(it) },
                    onNext = { viewModel.skipToNext() },
                    onPrevious = { viewModel.skipToPrevious() },
                    onToggleLike = { viewModel.toggleLike(item) },
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onCycleRepeat = { viewModel.cycleRepeatMode() },
                    onOpenLyrics = { viewModel.openLyrics() },
                    onOpenQueue = { viewModel.openQueue() },
                    onOpenEqualizer = { viewModel.openEqualizer() },
                    vibe = viewModel.playbackVibe,
                    inLiveRoom = currentRoom != null && !isRoomHost,
                    onSelectVibe = viewModel::selectVibe,
                    sleepDeadline = viewModel.sleepDeadline,
                    momentMenu = { accent -> MomentMenu(viewModel, item, durationMs, accent) },
                    setSleepTimer = viewModel::setSleepTimer,
                    onToggleDownload = { viewModel.toggleDownloadTrack(item) },
                    onOpenArtist = { viewModel.openArtist(item.artist) },
                    onNotInterested = { viewModel.markNotInterested(item) },
                    onAddToPlaylist = { addToPlaylistTarget = item },
                    onSheetDragStart = {
                        isDraggingPlayer = true
                    },
                    onSheetDragDelta = { dy, heightPx ->
                        val travelPx = (miniContainerRect?.top ?: heightPx).coerceAtLeast(1f)
                        val next = (playerProgress.value - dy / travelPx).coerceIn(0f, 1f)
                        sheetScope.launch(start = CoroutineStart.UNDISPATCHED) {
                            playerProgress.snapTo(next)
                        }
                    },
                    onSheetDragEnd = { velocityY, heightPx ->
                        isDraggingPlayer = false
                        val travelPx = (miniContainerRect?.top ?: heightPx).coerceAtLeast(1f)
                        val clampedVel = velocityY.coerceIn(-6000f, 6000f)
                        val shouldDismiss = when {
                            clampedVel > 750f -> true
                            clampedVel < -750f -> false
                            else -> playerProgress.value < 0.68f
                        }
                        if (shouldDismiss) {
                            val releaseVel = -(clampedVel / travelPx).coerceAtMost(0f)
                            suppressNextLaunchedClose = true
                            snapPlayerClosed(initialVelocity = releaseVel)
                            viewModel.closePlayer()
                        } else {
                            snapPlayerOpen(initialVelocity = -(clampedVel / travelPx))
                        }
                    },
                    onSheetDragCancel = { _ ->
                        isDraggingPlayer = false
                        snapPlayerOpen()
                    },
                    onClose = { viewModel.closePlayer() }
                )

                // Fading MiniPlayer interior inside the same clipped expanding capsule (0..22% progress)
                val miniBox = miniContainerRect
                if (miniBox != null) {
                    MiniPlayerMorphChrome(
                        mediaItem = item,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        isLiked = isLiked,
                        hideArtworkProvider = { showHeroArtwork },
                        hideHeartProvider = { showHeroHeart },
                        hideTransportProvider = { showHeroTransport },
                        hideMetadataProvider = { showHeroMetadata },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .graphicsLayer {
                                val p = playerProgress.value
                                if (p <= 0.0005f || p >= 0.22f) {
                                    alpha = 0f
                                    translationX = -10_000f
                                    return@graphicsLayer
                                }
                                translationX = 0f
                                translationY = miniBox.top - miniBox.height * p
                                alpha = (1f - (p / 0.19f)).coerceIn(0f, 1f)
                            }
                    )
                }
            }

            // Continue the docked border across the first frames of the drag.
            if (!batterySaver || BreezeTheme.glassEnabled) {
                val glassRim = BreezeTheme.glassEnabled
                val morphGlassRimBrush = remember(darkGlass, glassRim, miniStyle.borderColor) {
                    if (!glassRim) {
                        androidx.compose.ui.graphics.SolidColor(miniStyle.borderColor)
                    } else if (darkGlass) {
                        Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.26f),
                            0.5f to Color.White.copy(alpha = 0.06f),
                            1.0f to Color.White.copy(alpha = 0.18f)
                        )
                    } else {
                        Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.96f),
                            0.5f to Color(0xFF09090B).copy(alpha = 0.14f),
                            1.0f to Color.White.copy(alpha = 0.80f)
                        )
                    }
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = playerProgress.value
                    val miniBox = miniContainerRect
                    if (miniBox == null || p <= 0.0005f || p >= 0.30f) return@Canvas
                    val rimAlpha = (1f - (p / 0.28f)).coerceIn(0f, 1f)
                    val l = lerp(miniBox.left, 0f, p).coerceIn(0f, size.width)
                    val t = lerp(miniBox.top, 0f, p).coerceIn(0f, size.height)
                    val r = lerp(miniBox.right, size.width, p).coerceIn(l, size.width)
                    val b = lerp(miniBox.bottom, size.height, p).coerceIn(t, size.height)
                    val w = (r - l).coerceAtLeast(1f)
                    val h = (b - t).coerceAtLeast(1f)
                    val rad = playerMorphRadius(miniBox.height, w, h, p)
                    val strokePx = kotlin.math.ceil(0.75.dp.toPx())
                    val half = strokePx * 0.5f
                    // Match Modifier.border's local brush coordinates and pixel rounding.
                    inset(l, t, size.width - r, size.height - b) {
                        drawRoundRect(
                            brush = morphGlassRimBrush,
                            topLeft = Offset(half, half),
                            size = Size((w - strokePx).coerceAtLeast(0f), (h - strokePx).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius((rad - half).coerceAtLeast(0f)),
                            alpha = rimAlpha,
                            style = Stroke(width = strokePx)
                        )
                    }
                }
            }

            // Pre-mounted GPU-only Hero Album Art overlay (zero layout passes, zero Coil decode flash)
            val restRect = playerArtRestRect
            val miniRect = miniArtRect
            if (restRect != null && miniRect != null) {
                val fullCornerPx = remember(density) { with(density) { 24.dp.toPx() } }
                val baseW = restRect.width.roundToInt().coerceAtLeast(1)
                val baseH = restRect.height.roundToInt().coerceAtLeast(1)
                val colors = BreezeTheme.colors
                val fullArtShape = remember(density) { RoundedCornerShape(24.dp) }

                val soften = !batterySaver && !item.artUri.isNullOrBlank()
                // The moving frame can change aspect ratio on tablets. Inside it,
                // scale a square uniformly and let the frame crop the excess.
                val crop = if (baseW <= baseH) Modifier else Modifier
                    .wrapContentSize(unbounded = true)
                    .requiredSize(with(density) { baseW.toDp() })
                    .graphicsLayer {
                        val growth = playerArtworkScaleProgress(playerProgress.value.coerceIn(0f, 1f))
                        val w = lerp(miniRect.width, restRect.width, growth)
                        val h = lerp(miniRect.height, restRect.height, growth)
                        scaleY = (w / baseW) / (h / baseH).coerceAtLeast(0.0001f)
                    }
                Box(
                    modifier = Modifier
                        .layout { measurable, _ ->
                            val placeable = measurable.measure(Constraints.fixed(baseW, baseH))
                            layout(baseW, baseH) {
                                placeable.place(0, 0)
                            }
                        }
                        .graphicsLayer {
                            if (!showHeroArtwork) {
                                shadowElevation = 0f
                                alpha = 0f
                                translationX = -10_000f
                                return@graphicsLayer
                            }
                            val t = playerProgress.value.coerceIn(0f, 1f)
                            val growth = playerArtworkScaleProgress(t)
                            val cx = lerp(miniRect.center.x, restRect.center.x, growth)
                            val cy = lerp(miniRect.center.y, restRect.center.y, t)
                            val curW = lerp(miniRect.width, restRect.width, growth)
                            val curH = lerp(miniRect.height, restRect.height, growth)
                            val sx = (curW / baseW.toFloat()).coerceAtLeast(0.0001f)
                            val sy = (curH / baseH.toFloat()).coerceAtLeast(0.0001f)
                            scaleX = sx
                            scaleY = sy
                            translationX = cx - baseW * 0.5f
                            translationY = cy - baseH * 0.5f
                            val visualCorner = lerp(minOf(curW, curH) * 0.5f, fullCornerPx, t * (2f - t))
                            val targetCorner = (visualCorner / minOf(sx, sy)).coerceIn(fullCornerPx, baseW * 0.5f)
                            shape = if (t >= 0.995f) fullArtShape else RoundedCornerShape(targetCorner)
                            clip = true
                            alpha = 1f
                        }
                        .background(if (item.artUri.isNullOrBlank()) colors.elevatedSurfaceBg else Color.Transparent)
                ) {
                    Image(
                        painter = cover, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().featherCover(soften, sides = landscapeTabletCover()).then(crop)
                    )
                    if (soften) {
                        Image(
                            painter = cover, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val fade = ((playerProgress.value - 0.24f) / 0.54f).coerceIn(0f, 1f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                alpha = 1f - fade * fade * (3f - 2f * fade)
                            }.then(crop)
                        )
                    }
                }

                // Lightweight screen-space circular rim overlay matching MiniPlayer artwork at p -> 0 without invalidating HeroArtwork
                val artRimColor = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E8F0)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (!showHeroArtwork) return@Canvas
                    val t = playerProgress.value.coerceIn(0f, 1f)
                    val rimAlpha = (1f - (t / 0.24f)).coerceIn(0f, 1f)
                    if (rimAlpha <= 0.01f) return@Canvas
                    val growth = playerArtworkScaleProgress(t)
                    val cx = lerp(miniRect.center.x, restRect.center.x, growth)
                    val cy = lerp(miniRect.center.y, restRect.center.y, t)
                    val curW = lerp(miniRect.width, restRect.width, growth)
                    val curH = lerp(miniRect.height, restRect.height, growth)
                    val visualCorner = lerp(minOf(curW, curH) * 0.5f, fullCornerPx, t * (2f - t))
                    val strokePx = 1.1.dp.toPx()
                    val half = strokePx * 0.5f
                    drawRoundRect(
                        color = artRimColor.copy(alpha = artRimColor.alpha * rimAlpha),
                        topLeft = Offset(cx - curW * 0.5f + half, cy - curH * 0.5f + half),
                        size = Size((curW - strokePx).coerceAtLeast(0f), (curH - strokePx).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius((visualCorner - half).coerceAtLeast(0f)),
                        style = Stroke(width = strokePx)
                    )
                }
            }

            val mTitle = miniTitleRect
            val pTitle = playerTitleRestRect
            if (mTitle != null && pTitle != null) {
                val titleColor = BreezeTheme.colors.textPrimary
                PlayerMetadataMorph(
                    text = item.title,
                    miniRect = mTitle,
                    fullRect = pTitle,
                    miniStyle = MiniPlayerTitleStyle.copy(color = titleColor),
                    fullStyle = FullPlayerTitleStyle.copy(color = titleColor),
                    fullOverflow = TextOverflow.Clip,
                    progressProvider = { playerProgress.value },
                    visibleProvider = { showHeroMetadata }
                )
            }

            val mArtist = miniArtistRect
            val pArtist = playerArtistRestRect
            val mBars = miniBarsRect
            if (mArtist != null && pArtist != null) {
                val secondaryColor = BreezeTheme.colors.textSecondary
                val miniReadableAccent = miniStyle.readableAccent
                val miniScaleArtist = MiniPlayerArtistStyle.fontSize.value / FullPlayerArtistStyle.fontSize.value

                if (mBars != null && isPlaying) {
                    val bW = mBars.width.roundToInt().coerceAtLeast(1)
                    val bH = mBars.height.roundToInt().coerceAtLeast(1)
                    Box(
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val placeable = measurable.measure(Constraints.fixed(bW, bH))
                                layout(bW, bH) {
                                    placeable.place(0, 0)
                                }
                            }
                            .graphicsLayer {
                                if (!showHeroMetadata) {
                                    alpha = 0f
                                    translationX = -10_000f
                                    return@graphicsLayer
                                }
                                val t = playerProgress.value.coerceIn(0f, 1f)
                                val fadeOut = (1f - t / 0.16f).coerceIn(0f, 1f)
                                if (fadeOut <= 0.001f) {
                                    alpha = 0f
                                    translationX = -10_000f
                                    return@graphicsLayer
                                }
                                val artistDx = lerp(mArtist.left, pArtist.left, t) - mArtist.left
                                val sArtist = lerp(miniScaleArtist, 1f, t)
                                val artistTopNow = lerp(mArtist.center.y, pArtist.center.y, t) - (pArtist.height * sArtist) * 0.5f
                                val barsOffsetInArtist = mBars.center.y - mArtist.top
                                scaleX = 1f
                                scaleY = 1f
                                translationX = mBars.left + artistDx
                                translationY = artistTopNow + barsOffsetInArtist * (sArtist / miniScaleArtist) - bH * 0.5f
                                alpha = fadeOut
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        MiniEqualizerGlyph(
                            color = miniReadableAccent,
                            barWidth = 1.8.dp,
                            maxHeight = 9.dp
                        )
                    }
                }

                PlayerMetadataMorph(
                    text = item.artist,
                    miniRect = mArtist,
                    fullRect = pArtist,
                    miniStyle = MiniPlayerArtistStyle.copy(color = if (isPlaying) miniReadableAccent else secondaryColor.copy(alpha = 0.88f)),
                    fullStyle = FullPlayerArtistStyle.copy(color = secondaryColor),
                    fullOverflow = TextOverflow.Ellipsis,
                    progressProvider = { playerProgress.value },
                    visibleProvider = { showHeroMetadata }
                )
            }

            // Pre-mounted GPU-only Hero 3 Transport Buttons (Prev, Play/Pause, Next)
            val miniHeart = miniHeartRect
            val fullHeart = playerHeartRestRect
            if (miniHeart != null && fullHeart != null) {
                val heart = if (isLiked) BreezePlayerIcons.HeartFilled else BreezePlayerIcons.HeartOutline
                val miniTint = if (isLiked) Color(0xFFFF3B6B) else BreezeTheme.colors.textSecondary.copy(alpha = 0.88f)
                val painter = rememberVectorPainter(heart)
                // One glyph throughout the gesture avoids the opacity dip of a cross-fade.
                Canvas(heroButtonMotion(
                    miniHeart, fullHeart, { playerProgress.value }, { showHeroHeart },
                    liftPx = with(density) { 16.dp.toPx() }, baseRect = miniHeart
                )) {
                    val target = playerHeartTint.value.takeUnless { it == Color.Unspecified } ?: miniTint
                    val tint = lerp(miniTint, target, playerProgress.value.coerceIn(0f, 1f))
                    with(painter) { draw(size, colorFilter = ColorFilter.tint(tint)) }
                }
            }

            val mPrev = miniPrevRect
            val mPlay = miniPlayRect
            val mNext = miniNextRect
            val pPrev = playerPrevRestRect
            val pPlay = playerPlayRestRect
            val pNext = playerNextRestRect
            if (mPrev != null && mPlay != null && mNext != null && pPrev != null && pPlay != null && pNext != null) {
                val palette = BreezeTheme.palette
                val colors = BreezeTheme.colors
                val onMiniAccent = remember(palette.primary) {
                    if (palette.primary.luminance() > 0.56f) Color(0xFF0A0B10) else Color.White
                }
                val miniSkipTint = colors.textPrimary.copy(alpha = 0.90f)
                val fullBtnTint = colors.textPrimary

                HeroMorphTransportButton(
                    miniRect = mPrev,
                    fullRect = pPrev,
                    progressProvider = { playerProgress.value },
                    isActiveProvider = { showHeroTransport },
                    miniIcon = Icons.Rounded.SkipPrevious,
                    fullIcon = BreezePlayerIcons.Previous,
                    miniTint = miniSkipTint,
                    fullTint = fullBtnTint
                )
                HeroMorphTransportButton(
                    miniRect = mPlay,
                    fullRect = pPlay,
                    progressProvider = { playerProgress.value },
                    isActiveProvider = { showHeroTransport },
                    miniIcon = Icons.Rounded.Pause,
                    fullIcon = BreezePlayerIcons.Pause,
                    playing = isPlaying,
                    miniTint = onMiniAccent,
                    fullTint = fullBtnTint,
                    pillColor = palette.primary,
                    miniIconFraction = 24f / 42f,
                    isBuffering = isBuffering
                )
                HeroMorphTransportButton(
                    miniRect = mNext,
                    fullRect = pNext,
                    progressProvider = { playerProgress.value },
                    isActiveProvider = { showHeroTransport },
                    miniIcon = Icons.Rounded.SkipNext,
                    fullIcon = BreezePlayerIcons.Next,
                    miniTint = miniSkipTint,
                    fullTint = fullBtnTint
                )
            }
        }

        // A single bar spans the whole gesture. Keep it above both outlines
        // so neither clipping nor a change of glass layers can hide the tip.
        if (mediaItem != null) {
            MiniProgressLight(
                accent = BreezeTheme.palette.primary,
                dark = BreezeTheme.colors.isDark,
                glow = !batterySaver,
                progress = { progressState.value },
                modifier = Modifier.padding(horizontal = 16.dp).graphicsLayer {
                    val box = miniContainerRect
                    val p = playerProgress.value
                    if (box == null || p >= 0.345f) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val dy = miniDismissMotion?.value ?: 0f
                    val fade = ((p - 0.075f) / 0.27f).coerceIn(0f, 1f)
                    alpha = (1f - fade * fade * (3f - 2f * fade)) * (1f - dy / 110f).coerceIn(0.25f, 1f)
                    translationY = lerp(box.bottom, rootCoords?.size?.height?.toFloat() ?: box.bottom, p) -
                        size.height * 0.5f + dy
                }
            )
        }

        QueueSheetHost(
            isQueueOpenState, isPlayerOpen, mediaItem != null, batterySaver, queueProgress,
            isQueuePrewarmed, showQueueSheet
        ) {
            mediaItem?.let { item ->
                PlayerSheetSurface(
                    queueProgress, queueDraw, { queueBtnRect }, showQueueSheet.value, warmQueue, drawQueue.value,
                    splitPlayer, viewModel::closeQueue
                ) {
                    QueueOverlayView(
                        splitPlayer = splitPlayer,
                        mediaItem = item,
                        queue = queueItems.value,
                        currentIndex = viewModel.currentQueueIndex.collectAsState().value,
                        isPlaying = isPlaying,
                        isShuffleEnabled = isShuffleEnabled,
                        repeatMode = repeatMode,
                        progressProvider = { progressState.value },
                        positionMsProvider = { positionMsState.value },
                        durationMs = durationMs,
                        onSelectTrack = { viewModel.playQueueItemAt(it) },
                        onMoveTrack = { from, to -> viewModel.moveQueueItem(from, to) },
                        onRemoveTrack = { viewModel.removeQueueItemAt(it) },
                        onClearUpcoming = { viewModel.clearUpcomingQueue() },
                        onMoreSongs = if (viewModel.canExtendQueue()) viewModel::requestMoreSongs else null,
                        loadingMore = viewModel.loadingRadio.collectAsState().value,
                        onToggleShuffle = { viewModel.toggleShuffle() },
                        onCycleRepeat = { viewModel.cycleRepeatMode() },
                        onPlayPause = { viewModel.togglePlayPause() },
                        onNext = { viewModel.skipToNext() },
                        visible = showQueueSheet,
                        backdropActive = !batterySaver,
                        sheetProgressProvider = { queueDraw.value.takeIf { it > 0f } ?: queueProgress.value },
                        onSheetDragDelta = { dy ->
                            if (isQueueOpenState.value) queueProgress.drag(dy, queueBtnRect?.top)
                        },
                        onSheetRelease = { speed ->
                            if (queueProgress.release(speed, queueBtnRect?.top)) viewModel.closeQueue()
                        },
                        onClose = { viewModel.closeQueue() }
                    )
                }

            }
        }

        LyricsSheetHost(
            isLyricsOpenState, isPlayerOpen, mediaItem != null, batterySaver,
            lyricsProgress, lyricsPrepared
        ) {
            // Hidden lyrics are off screen and have no running playback clock.
            mediaItem?.let { item ->
                if (areLyricsEnabled && (showLyricsSheet || (lyricsPrepared.value && !isLyricsLoading))) {
                    PlayerSheetSurface(
                        lyricsProgress, lyricsDraw, { lyricsBtnRect }, showLyricsSheet, warmLyrics, drawLyrics,
                        splitPlayer, viewModel::closeLyrics
                    ) {
                        LyricsOverlayView(
                            splitPlayer = splitPlayer,
                            sharedBackdrop = playerGlass,
                            mediaItem = item,
                            lyricsData = lyricsData,
                            lines = lyricLines,
                            isLoading = isLyricsLoading,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            positionMsProvider = { positionMsState.value },
                            livePositionProvider = viewModel::lyricPositionMs,
                            durationMs = durationMs,
                            showTranslation = showLyricsTranslation,
                            isTranslating = isTranslatingLyrics,
                            onSeekFraction = { viewModel.seekToFraction(it) },
                            onSeekMs = { viewModel.seekToMs(it) },
                            onPlayPause = { viewModel.togglePlayPause() },
                            onNext = { viewModel.skipToNext() },
                            onPrevious = { viewModel.skipToPrevious() },
                            onToggleTranslation = { viewModel.toggleLyricsTranslation() },
                            onRefresh = { viewModel.refreshLyrics() },
                            isVisible = showLyricsSheet,
                            sheetProgressProvider = { lyricsDraw.value.takeIf { it > 0f } ?: lyricsProgress.value },
                            onSheetDragDelta = { dy ->
                                if (isLyricsOpenState.value) lyricsProgress.drag(dy, lyricsBtnRect?.top)
                            },
                            onSheetRelease = { speed ->
                                if (lyricsProgress.release(speed, lyricsBtnRect?.top)) viewModel.closeLyrics()
                            },
                            onClose = { viewModel.closeLyrics() }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isRoomStageOpen && !batterySaver,
            enter = if (batterySaver) {
                fadeIn(tween(0))
            } else {
                slideInVertically(
                    initialOffsetY = { (it * 0.14f).roundToInt() },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(220))
            },
            exit = if (batterySaver) {
                fadeOut(tween(0))
            } else {
                slideOutVertically(
                    targetOffsetY = { (it * 0.14f).roundToInt() },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(180))
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LiveRoomStageScreen(
                room = currentRoom,
                isHost = isRoomHost,
                vibe = viewModel.playbackVibe,
                onSelectVibe = viewModel::selectVibe,
                roomClosedNotice = roomClosedNotice,
                currentSong = mediaItem,
                isPlaying = isPlaying,
                positionProvider = { positionMsState.value },
                durationMs = durationMs,
                progressProvider = { progressState.value },
                listeningRoomRepo = viewModel.listeningRoomRepo,
                onMinimize = { viewModel.minimizeRoomStage() },
                onLeaveRoom = { viewModel.leaveLiveRoom() },
                onPlayPause = { viewModel.togglePlayPause() },
                onSeek = { viewModel.seekToFraction(it) },
                onNext = { viewModel.skipToNext() },
                onPrevious = { viewModel.skipToPrevious() },
                onOpenQueue = {
                    viewModel.minimizeRoomStage()
                    viewModel.openPlayer()
                    viewModel.openQueue()
                },
                onResync = { viewModel.forceResyncRoom() },
                onDismissClosedNotice = { viewModel.clearRoomClosedNotice() }
            )
        }

        AnimatedVisibility(
            visible = isWrappedOpen && wrappedStats != null,
            enter = if (batterySaver) fadeIn(tween(0)) else fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(300)),
            exit = if (batterySaver) fadeOut(tween(0)) else fadeOut(tween(200)) + scaleOut(targetScale = 0.97f, animationSpec = tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            wrappedStats?.let { stats ->
                WrappedScreen(
                    stats = stats,
                    selectedScope = wrappedScope,
                    hasCareerData = wrappedHasCareerData,
                    onSelectScope = { viewModel.setWrappedScope(it) },
                    onPlayTrack = { track -> viewModel.playMedia(track, stats.playlistTracks) },
                    onTrackLongClick = { track ->
                        trackMenuTarget = TrackMenuTarget(track, TrackMenuContext.WRAPPED)
                    },
                    onSaveReplayPlaylist = { name, tracks ->
                        viewModel.saveWrappedPlaylist(name, tracks)
                    },
                    onClose = { viewModel.closeWrapped() }
                )
            }
        }

        var showLab by androidx.compose.runtime.saveable.rememberSaveable(isEqualizerOpen) { mutableStateOf(false) }
        BreezePushOverlay(
            visible = isEqualizerOpen,
            onSwipeBack = { viewModel.closeEqualizer() },
            modifier = Modifier.fillMaxSize()
        ) {
            EqualizerScreen(
                labEnabled = labEnabled,
                openLab = { showLab = true },
                deviceBands = viewModel.equalizerEngine.deviceBands.collectAsState().value,
                onSelectHeadset = viewModel.equalizerEngine::setHeadset,
                onPreferDevice = viewModel.equalizerEngine::setPreferDevice,
                state = equalizerState.value,
                onHeadroomChange = { viewModel.equalizerEngine.setAntiClippingEnabled(it) },
                onToggleEnabled = { viewModel.equalizerEngine.setEnabled(it) },
                onSelectPreset = { viewModel.equalizerEngine.applyPreset(it) },
                onBandGainChange = { bandIdx, db -> viewModel.equalizerEngine.setBandGain(bandIdx, db) },
                onResetBands = { viewModel.equalizerEngine.resetBandsOnly() },
                onResetAll = { viewModel.equalizerEngine.resetAllToFlat() },
                onPreampChange = { viewModel.equalizerEngine.setPreampDb(it) },
                onBreezeBassChange = { viewModel.equalizerEngine.setBreezeBass(it) },
                onBreezeBassModeSelect = { viewModel.equalizerEngine.setBreezeBassMode(it) },
                onBreezeBassFreqSelect = { viewModel.equalizerEngine.setBreezeBassFreq(it) },
                onBreezeClarityChange = { viewModel.equalizerEngine.setBreezeClarity(it) },
                onBreezeClarityModeSelect = { viewModel.equalizerEngine.setBreezeClarityMode(it) },
                onLoudnessChange = { viewModel.equalizerEngine.setLoudnessGainDb(it) },
                onClose = { viewModel.closeEqualizer() }
            )
        }

        BreezePushOverlay(isEqualizerOpen && showLab, { showLab = false }, Modifier.fillMaxSize()) {
            com.dpx.breeze.ui.screens.SoundLabPage(viewModel.equalizerEngine) { showLab = false }
        }

        val menuDownload by remember {
            derivedStateOf { trackMenuTarget?.song?.id?.let { activeDownloadTasks[it] } }
        }
        TrackOptionsOverlay(
            target = trackMenuTarget,
            isLiked = trackMenuTarget?.song?.id in likedIdsSet,
            isPinned = trackMenuTarget?.song?.id in pinnedIds,
            isCurrentlyPlaying = trackMenuTarget?.song?.id == mediaItem?.id,
            isDownloaded = trackMenuTarget?.song?.id in downloadedIds,
            downloadProgress = menuDownload?.progress,
            downloadTask = menuDownload,
            onDismiss = { trackMenuTarget = null },
            onPlayNext = { viewModel.playNext(it) },
            onAddToQueue = { viewModel.addToQueueEnd(it) },
            onAddToPlaylist = { addToPlaylistTarget = it },
            onToggleLike = { viewModel.toggleLike(it) },
            onStartRadio = { viewModel.startTrackRadio(it) },
            onTogglePin = { viewModel.togglePinTrack(it) },
            onToggleDownload = { viewModel.toggleDownloadTrack(it) },
            onOpenArtist = { viewModel.openArtist(it) },
            onRemoveFromHistory = { viewModel.removeFromHistory(it) },
            onRemoveFromPlaylist = { playlistId, songId ->
                viewModel.removeSongFromPlaylist(playlistId, songId)
            },
            onHideFromSmartPlaylist = { viewModel.hideTrackFromSmartPlaylists(it) },
            onNotInterested = { viewModel.markNotInterested(it) }
        )

        val shellContext = androidx.compose.ui.platform.LocalContext.current
        HomeAccountOverlay(
            visible = showAccountSheet,
            userProfile = userProfile,
            isAuthBusy = isAuthBusy,
            isSyncing = isSyncing,
            lastSyncedAt = lastSyncedAt,
            playlistCount = playlists.size,
            likedCount = likedSongs.size,
            playsCount = totalSongsListened,
            onDismiss = { showAccountSheet = false },
            onSignInClick = {
                shellContext.findComponentActivity()?.let { activity ->
                    viewModel.signInWithGoogle(activity)
                }
            },
            onSyncNowClick = { viewModel.syncCloudNow() },
            onSignOutClick = {
                showAccountSheet = false
                showHomeSignOutDialog = true
            }
        )

        if (showHomeSignOutDialog) {
            SignOutConfirmDialog(
                isBusy = isAuthBusy,
                onDismiss = { showHomeSignOutDialog = false },
                onConfirm = {
                    showHomeSignOutDialog = false
                    viewModel.signOut()
                }
            )
        }

        AddToPlaylistOverlay(
            song = addToPlaylistTarget,
            playlists = playlists,
            onDismiss = { addToPlaylistTarget = null },
            onPickPlaylist = { playlist ->
                val target = addToPlaylistTarget ?: return@AddToPlaylistOverlay
                val alreadyIn = playlist.songs.any { it.id == target.id }
                if (alreadyIn) {
                    viewModel.removeSongFromPlaylist(playlist.id, target.id)
                } else {
                    viewModel.addSongToPlaylist(playlist.id, target)
                    addToPlaylistTarget = null
                }
            },
            onCreateNew = { target ->
                addToPlaylistTarget = null
                showCreatePlaylistForSong = target
            }
        )

        PlaylistOptionsOverlay(
            playlist = playlistOptionsTarget,
            downloadedCount = playlistOptionsTarget?.songs?.count { it.id in downloadedIds } ?: 0,
            onDismiss = { playlistOptionsTarget = null },
            onPlayAll = { pl ->
                if (pl.songs.isNotEmpty()) {
                    viewModel.playSmartPlaylist(pl.songs, startIndex = 0, shuffle = false)
                }
            },
            onShare = { pl -> viewModel.openSharePlaylist(pl) },
            onEnqueue = { pl -> viewModel.enqueuePlaylist(pl) },
            onDownloadAll = { pl -> viewModel.downloadCollection(pl.name, pl.songs) },
            onRename = { pl -> playlistRenameTarget = pl },
            onDelete = { pl -> playlistDeleteTarget = pl }
        )

        SharePlaylistOverlay(
            state = sharePlaylistState,
            onRetry = { pl -> viewModel.openSharePlaylist(pl) },
            onDismiss = { viewModel.closeSharePlaylist() }
        )

        playlistRenameTarget?.let { pl ->
            PlaylistNameDialog(
                title = uiText(R.string.ui_rename_playlist),
                initialName = pl.name,
                confirmLabel = uiText(R.string.ui_save),
                onDismiss = { playlistRenameTarget = null },
                onConfirm = { updatedName ->
                    viewModel.renamePlaylist(pl.id, updatedName)
                    playlistRenameTarget = null
                }
            )
        }

        playlistDeleteTarget?.let { pl ->
            DeletePlaylistDialog(
                playlistName = pl.name,
                onDismiss = { playlistDeleteTarget = null },
                onConfirm = {
                    viewModel.deletePlaylist(pl.id)
                    playlistDeleteTarget = null
                }
            )
        }

        showCreatePlaylistForSong?.let { target ->
            PlaylistNameDialog(
                title = uiText(R.string.ui_new_playlist),
                initialName = "",
                confirmLabel = uiText(R.string.ui_create_add),
                onDismiss = { showCreatePlaylistForSong = null },
                onConfirm = { name ->
                    viewModel.createPlaylist(name, listOf(target))
                    showCreatePlaylistForSong = null
                }
            )
        }

        BreezePushOverlay(
            visible = isImportPlaylistOpen,
            onSwipeBack = { viewModel.closeImportPlaylist() },
            modifier = Modifier.fillMaxSize()
        ) {
            ImportPlaylistScreen(
                state = importState,
                hasMiniPlayer = mediaItem != null,
                onInputChange = { viewModel.updateImportInput(it) },
                onFetch = { viewModel.fetchImportPlaylist(it) },
                onReset = { viewModel.resetImportPlaylist() },
                onConfirmImport = { name, selected ->
                    viewModel.confirmImportPlaylist(name, selected)
                },
                onClose = { viewModel.closeImportPlaylist() }
            )
        }

        BreezePushOverlay(
            visible = showMusicTaste,
            onSwipeBack = { showMusicTaste = false },
            modifier = Modifier.fillMaxSize()
        ) {
            com.dpx.breeze.ui.screens.MusicTasteScreen(
                initial = remember(viewModel, showMusicTaste) { viewModel.musicTaste() },
                loadPortraits = viewModel::loadPreferencePortraits,
                search = viewModel::searchFavoriteArtists,
                onBack = { showMusicTaste = false },
                onSave = {
                    viewModel.saveMusicTaste(it)
                    showMusicTaste = false
                }
            )
        }

        UpdateSheet(viewModel)

        voiceResult?.let { submit ->
            VoiceSearchOverlay(
                onDismiss = { voiceResult = null },
                onQuery = { spoken ->
                    voiceResult = null
                    submit(spoken)
                }
            )
        }
    }
}

private data class NavTabItem(
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)

private val navItems = listOf(
    NavTabItem("Home", Icons.Rounded.SpaceDashboard, Icons.Outlined.SpaceDashboard),
    NavTabItem("Playlists", Icons.AutoMirrored.Rounded.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic),
    NavTabItem("Library", Icons.Rounded.Headphones, Icons.Outlined.Headphones),
    NavTabItem("Settings", Icons.Rounded.Tune, Icons.Rounded.Tune)
)

// Clip the composited texture instead of compiling a new clipped variant of every
// image, glyph, gradient and shadow. Release the intermediate surface at rest.
internal fun morphStrategy(progress: Float) =
    if (progress > 0.0005f && progress < 0.999f) CompositingStrategy.Offscreen
    else CompositingStrategy.Auto

private fun Modifier.preparingUnderlay(preparing: Boolean): Modifier =
    if (preparing) zIndex(-1f).clearAndSetSemantics { } else this

// Main-thread only. Touch samples do not invalidate Compose state or consume gestures.
private class PreparationWindow(private val host: android.view.View) : NestedScrollConnection {
    private var pressed = false
    private var quietAfter = 0L
    private var nextPreparation = 0L
    private var submitting = false

    suspend fun submitPreview() {
        submitting = true
        try {
            withFrameNanos { }
            host.awaitCoveredDraw()
        } finally {
            submitting = false
            nextPreparation = android.os.SystemClock.uptimeMillis() + 100L
        }
    }

    // Fling deltas keep arriving after the pointer is up. Observe them without
    // intercepting any distance from the list or its parent sheet.
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed != Offset.Zero || available != Offset.Zero) {
            quietAfter = android.os.SystemClock.uptimeMillis() + 320L
        }
        return Offset.Zero
    }

    fun touch(down: Boolean) {
        pressed = down
        quietAfter = android.os.SystemClock.uptimeMillis() + 320L
    }

    private var playbackQuietAfter = 0L

    fun playbackChanged() {
        playbackQuietAfter = android.os.SystemClock.uptimeMillis() + 850L
    }

    fun busy() = submitting || pressed ||
        android.os.SystemClock.uptimeMillis() < maxOf(quietAfter, playbackQuietAfter)

    suspend fun awaitQuiet(delayMs: Long) {
        kotlinx.coroutines.delay(delayMs)
        while (true) {
            while (busy() || android.os.SystemClock.uptimeMillis() < nextPreparation) kotlinx.coroutines.delay(80L)
            val hz = host.display?.refreshRate?.takeIf { it > 0f } ?: 60f
            val budget = (1_500_000_000.0 / hz).toLong()
            val start = withFrameNanos { it }
            val middle = withFrameNanos { it }
            val end = withFrameNanos { it }
            val now = android.os.SystemClock.uptimeMillis()
            if (busy() || now < nextPreparation) continue
            // A stable 60 Hz cadence is common on adaptive 120 Hz panels.
            // A missed frame must not trigger more work just because we retried.
            val slow = maxOf(middle - start, end - middle)
            val steady = kotlin.math.abs((middle - start) - (end - middle)) < 1_000_000L
            if (slow <= budget || (steady && slow <= 35_000_000L)) {
                // Stagger simultaneous requests from player, tabs and lists.
                nextPreparation = now + 100L
                return
            }
            kotlinx.coroutines.delay(80L)
        }
    }
}

// Keep queue taps and changes to the idle window out of the root composition.
@Composable
private fun PreparePlayerSurfaces(
    preparation: PreparationWindow,
    eligible: Boolean,
    idle: State<Boolean>,
    isPlayerOpen: Boolean,
    queueOpen: State<Boolean>,
    isLyricsOpen: Boolean,
    hasLyrics: Boolean,
    isQueuePrewarmed: MutableState<Boolean>,
    lyricsPrepared: MutableState<Boolean>,
    playerDraw: MutableFloatState,
    queueDraw: MutableFloatState,
    lyricsDraw: MutableFloatState
) {
    val isQueueOpen = queueOpen.value
    val ready = eligible && idle.value
    PrepareFirstDraw(preparation, ready && !isPlayerOpen, isPlayerOpen, 350L, playerDraw)
    // Measure the queue while Home is idle too. Never compete with the player draw
    // or a gesture, and keep lyrics deferred until the player is actually open.
    val canPrepareLists = ready && !isLyricsOpen && playerDraw.floatValue == 0f
    LaunchedEffect(isQueuePrewarmed, canPrepareLists, isPlayerOpen, isQueueOpen) {
        if (isQueueOpen) isQueuePrewarmed.value = true
        if (!canPrepareLists || isQueuePrewarmed.value) return@LaunchedEffect
        preparation.awaitQuiet(180L)
        isQueuePrewarmed.value = true
    }
    PrepareFirstDraw(preparation, canPrepareLists && isQueuePrewarmed.value, isQueueOpen, 380L, queueDraw)
    val canPrepareLyrics = isPlayerOpen && canPrepareLists && !isQueueOpen && queueDraw.floatValue == 0f && isQueuePrewarmed.value && hasLyrics
    LaunchedEffect(lyricsPrepared, canPrepareLyrics, isPlayerOpen) {
        if (!canPrepareLyrics || lyricsPrepared.value) return@LaunchedEffect
        preparation.awaitQuiet(230L)
        lyricsPrepared.value = true
    }
    PrepareFirstDraw(preparation, canPrepareLyrics && lyricsPrepared.value, isLyricsOpen, 460L, lyricsDraw)
}

@Composable
private fun PrepareFirstDraw(
    preparation: PreparationWindow, ready: Boolean, opened: Boolean, delayMs: Long, progress: MutableFloatState
) {
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(ready, opened) {
        // A fast tap already submitted the real surface. Never replay it after dismissal.
        if (opened) done = true
        if (!ready || done) return@LaunchedEffect
        preparation.awaitQuiet(delayMs)
        try {
            // Prepare the resting surface once. A synthetic half-open sheet would
            // allocate another screen-sized layer while playback is already running.
            progress.floatValue = 1f
            preparation.submitPreview()
            done = true
        } finally {
            progress.floatValue = 0f
        }
    }
    if (!ready) SideEffect { progress.floatValue = 0f }
}

@Composable
private fun PlayerSheetSurface(
    motion: PlayerSheetMotion,
    warmProgress: State<Float>,
    origin: () -> Rect?,
    visible: Boolean,
    warming: Boolean,
    drawing: Boolean,
    splitPlayer: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    PlayerSidePane(splitPlayer, visible, warming, onDismiss) { offset ->
        PlayerPaneSurface(motion, warmProgress, { origin()?.translate(-offset) },
            visible, warming, drawing, splitPlayer, content)
    }
}

@Composable
private fun PlayerPaneSurface(
    motion: PlayerSheetMotion,
    warmProgress: State<Float>,
    origin: () -> Rect?,
    visible: Boolean,
    warming: Boolean,
    drawing: Boolean,
    splitPlayer: Boolean,
    content: @Composable () -> Unit
) {
    val edge = if (BreezeTheme.colors.isDark) Color.White else Color.Black
    Canvas(Modifier.fillMaxSize()) {
        val p = motion.value
        if (!splitPlayer && p > 0.001f && p < 0.999f) {
            drawRect(Color.Black.copy(alpha = 0.36f * sheetEase(p)))
        }
    }
    Box(
        Modifier.fillMaxSize()
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics { })
            .preparingUnderlay(warming)
            .drawWithContent { if (warming || drawing) drawContent() }
            .graphicsLayer {
                motion.heightPx = size.height
                val p = warmProgress.value.takeIf { it > 0f } ?: motion.value
                if (p <= 0.001f) {
                    alpha = 0f
                    translationX = -10_000f
                    return@graphicsLayer
                }
                translationX = 0f
                val button = origin()
                if (button != null && p < 0.999f) {
                    sheetBounds(button, size, p) { l, t, r, b, radius ->
                        shape = MorphingRoundRectShape(l, t, r, b, radius)
                    }
                    clip = true
                    translationY = 0f
                    alpha = sheetEase(p / 0.19f)
                } else {
                    clip = false
                    shape = RectangleShape
                    translationY = if (p >= 0.999f) 0f else (1f - p) * size.height
                    alpha = 1f
                }
            }.graphicsLayer {
                compositingStrategy = morphStrategy(warmProgress.value.takeIf { it > 0f } ?: motion.value)
            }
    ) { content() }

    // The highlight and clip use identical geometry, including during a reversed swipe.
    Canvas(Modifier.fillMaxSize()) {
        val p = motion.value
        if (p <= 0.001f || p >= 0.68f) return@Canvas
        val button = origin() ?: return@Canvas
        val opacity = sheetEase(p / 0.15f) * (1f - sheetEase((p - 0.15f) / 0.53f))
        val stroke = 0.85.dp.toPx()
        sheetBounds(button, size, p) { l, t, r, b, radius ->
            drawRoundRect(
                color = edge.copy(alpha = opacity * 0.14f),
                topLeft = Offset(l + stroke / 2, t + stroke / 2),
                size = Size((r - l - stroke).coerceAtLeast(0f), (b - t - stroke).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((radius - stroke / 2).coerceAtLeast(0f)),
                style = Stroke(stroke)
            )
        }
    }
}

private inline fun sheetBounds(
    button: Rect, size: Size, p: Float,
    apply: (Float, Float, Float, Float, Float) -> Unit
) {
    val width = sheetWidth(p)
    val l = (button.left * (1f - width)).coerceIn(0f, size.width)
    val r = lerp(button.right, size.width, width).coerceIn(l, size.width)
    val t = (button.top * (1f - p)).coerceIn(0f, size.height)
    val b = lerp(button.bottom, size.height, width).coerceIn(t, size.height)
    val radius = minOf(button.width, button.height) * 0.5f * (1f - sheetEase(p))
    apply(l, t, r, b, radius.coerceIn(0f, minOf(r - l, b - t) * 0.5f))
}

// Isolate open/close state from the root. Both sheets keep their prepared list through the morph.
@Composable
private fun LyricsSheetHost(
    open: State<Boolean>,
    isPlayerOpen: Boolean,
    hasMedia: Boolean,
    batterySaver: Boolean,
    lyricsProgress: PlayerSheetMotion,
    lyricsPrepared: MutableState<Boolean>,
    content: @Composable () -> Unit
) {
    val isLyricsOpen by open
    LaunchedEffect(isLyricsOpen, isPlayerOpen, hasMedia, batterySaver, lyricsProgress.gesture) {
        val active = isPlayerOpen && hasMedia && !batterySaver
        lyricsProgress.settle(active && isLyricsOpen, !active, lyricsPrepared.value)
        if (active && isLyricsOpen) lyricsPrepared.value = true
    }

    content()
}

@Composable
private fun QueueSheetHost(
    open: State<Boolean>,
    isPlayerOpen: Boolean,
    hasMedia: Boolean,
    batterySaver: Boolean,
    queueProgress: PlayerSheetMotion,
    prepared: State<Boolean>,
    visible: State<Boolean>,
    content: @Composable () -> Unit
) {
    val isQueueOpen by open
    LaunchedEffect(isQueueOpen, isPlayerOpen, hasMedia, batterySaver, queueProgress.gesture) {
        val active = isPlayerOpen && hasMedia
        queueProgress.settle(active && isQueueOpen, !active || batterySaver, prepared.value)
    }

    if (prepared.value || visible.value) content()
}

private data class CoveredSwitch(val from: Int, val target: Int, val progress: Float, val pressure: Float) {
    val forward = target > from
    val position = from + (target - from) * progress

    companion object {
        fun samples(from: Int, target: Int) = buildList {
            // All destinations share the same moving lens. Only the selected
            // artwork needs a separate submission for each destination.
            if (target == 1) {
                add(CoveredSwitch(from, target, 0f, 0.10f))
                add(CoveredSwitch(from, target, 0.62f, 0.88f))
            }
            add(CoveredSwitch(from, target, 1f, 1f))
        }
    }
}

@Composable
private fun BreezeBottomNavDock(
    behindSplash: Boolean,
    coveredSwitch: State<CoveredSwitch?>,
    activeIndex: Int,
    backdropState: BreezeGlassBackdropState,
    onSelectTab: (Int) -> Unit
) {
    val colors = BreezeTheme.colors
    val accentText = BreezeTheme.accentText
    val batterySaver = BreezeTheme.batterySaver
    val scope = rememberCoroutineScope()

    val flatDock = !BreezeTheme.glassEnabled
    val dockGlassTint = when {
        flatDock && colors.isAmoled -> Color(0xFF0A0A10)
        flatDock && colors.isDark -> Color(0xFF131420)
        flatDock -> Color.White
        else -> Color.Transparent
    }
    val dockRimBrush = remember(colors.isDark, flatDock, colors.borderSubtle) {
        if (flatDock) {
            Brush.linearGradient(listOf(colors.borderSubtle, colors.borderSubtle))
        } else if (colors.isDark) {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.26f),
                0.5f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.18f)
            )
        } else {
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.96f),
                0.5f to Color(0xFF09090B).copy(alpha = 0.14f),
                1.0f to Color.White.copy(alpha = 0.80f)
            )
        }
    }

    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    val pillPos = remember { Animatable(activeIndex.toFloat()) }
    val pressProgress = remember { Animatable(0f) }
    // Render only. Never change navigation, dispatch a touch or run the real spring.
    val sample = if (behindSplash) coveredSwitch.value else null
    fun position() = sample?.position ?: pillPos.value
    fun pressure() = sample?.pressure ?: pressProgress.value
    // snapTo clears Animatable.velocity. Track a short trailing position only
    // under the finger, and relax it even when the finger stops moving.
    val dragLag = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isDragging, batterySaver) {
        if (batterySaver) {
            dragLag.floatValue = 0f
            return@LaunchedEffect
        }
        var tail = pillPos.value
        var last = withFrameNanos { it }
        while (isDragging || kotlin.math.abs(dragLag.floatValue) > 0.001f) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1_000_000f).coerceIn(1f, 50f)
                last = now
                val delta = pillPos.value - tail
                // Exponential smoothing is independent of the panel refresh rate.
                tail += delta * (1f - kotlin.math.exp(-dt / 55f))
                val target = if (isDragging) (delta * 2.45f).coerceIn(-1f, 1f) else 0f
                val response = 1f - kotlin.math.exp(-dt / if (isDragging) 26f else 52f)
                dragLag.floatValue += (target - dragLag.floatValue) * response
            }
        }
        dragLag.floatValue = 0f
    }

    // The display layer and its source must stretch by the same amount.
    // Limit the footprint at the ends so the lens never samples outside the dock.
    fun lensStretch(pos: Float): Float {
        val motion = if (sample != null) 0.12f else maxOf(kotlin.math.abs(dragLag.floatValue) * 0.205f,
            (kotlin.math.abs(pillPos.velocity) * 0.014f).coerceAtMost(0.17f))
        val room = minOf(pos, navItems.lastIndex - pos).coerceIn(0f, 0.5f)
        return motion * (0.22f + room * 1.56f)
    }

    // One spring owns travel through touch-down, release and rapid retargets.
    var pressedTab by remember { mutableIntStateOf(-1) }
    val destination = if (pressedTab >= 0) pressedTab else activeIndex
    LaunchedEffect(destination, isDragging, batterySaver) {
        if (isDragging) return@LaunchedEffect
        val target = destination.toFloat()
        if (batterySaver) {
            pillPos.snapTo(target)
        } else {
            pillPos.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = 420f,
                    visibilityThreshold = 0.001f
                )
            )
        }
    }

    // Keep the lens engaged across overshoot instead of toggling at each
    // crossing of a distance threshold.
    val isDropletActive by remember(activeIndex, flatDock) {
        derivedStateOf {
            !flatDock && (isPressed || isDragging || pillPos.isRunning || abs(pillPos.value - activeIndex) > 0.01f)
        }
    }

    LaunchedEffect(isDropletActive, flatDock) {
        val target = if (isDropletActive) 1f else 0f
        if (flatDock) {
            pressProgress.snapTo(target)
        } else {
            pressProgress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.95f,
                    stiffness = 560f,
                    visibilityThreshold = 0.001f
                )
            )
        }
    }

    // Crossfade at the resting footprint. Once only the lens is visible,
    // lift and magnify it. Reverse that order on release to avoid a double rim.
    fun lensAlpha() = (pressure() / 0.22f).coerceIn(0f, 1f)
    fun lensLift() = ((pressure() - 0.22f) / 0.78f).coerceIn(0f, 1f)
    val lensVisible by remember { derivedStateOf { pressProgress.value > 0f } }

    val density = LocalDensity.current
    val tabsBackdrop = rememberBreezeGlassBackdrop(
        enabled = !flatDock && (lensVisible || sample != null),
        fallbackBg = Color.Transparent
    )

    // Floating Clear Liquid Glass capsule dock + press/swipe optical magnifying glass droplet
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 3.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            val innerPadH = 5.dp
            val innerPadV = 5.dp
            val innerWidthDp = maxWidth - innerPadH * 2
            val slotWidthDp = innerWidthDp / navItems.size
            val slotWidthPx = with(density) { slotWidthDp.toPx().coerceAtLeast(1f) }
            val totalInnerWidthPx = with(density) { innerWidthDp.toPx().coerceAtLeast(1f) }
            val innerPadHPx = with(density) { innerPadH.toPx() }
            val innerPadVPx = with(density) { innerPadV.toPx() }
            val currentActiveIndex by rememberUpdatedState(activeIndex)
            val selectTab by rememberUpdatedState(onSelectTab)

            // Resting clear glass pill styling (fades smoothly into the magnifying droplet on press/swipe)
            val pillFillBrush = remember(colors.isDark) {
                if (colors.isDark) {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.23f),
                        0.58f to Color(0x20E9F5FF),
                        1f to Color.White.copy(alpha = 0.18f)
                    )
                } else {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.72f),
                        0.64f to Color(0x1BBDD3EA),
                        1f to Color.White.copy(alpha = 0.48f)
                    )
                }
            }
            // Share one spectral rim across the resting and pressed layers.
            // Only the pressed layer needs the magnifying lens.
            val prismBorder = remember {
                Brush.sweepGradient(
                    0f to Color(0xB6FFCC99),
                    0.10f to Color(0xD5FFF6DB),
                    0.24f to Color(0x46FFFFFF),
                    0.39f to Color(0xB8BBA9FF),
                    0.50f to Color(0xD486E6FF),
                    0.62f to Color(0xE3E5FFFF),
                    0.78f to Color(0x68FFFFFF),
                    0.92f to Color(0xAEFFB5CF),
                    1f to Color(0xB6FFCC99)
                )
            }
            // Layer 1 (Source for Magnifying Droplet): Outer Clear Glass Dock + Resting Pill + Tabs
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = if (batterySaver) 0.dp else if (colors.isDark) 14.dp else 10.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.18f)
                    )
                    .clip(CircleShape)
                    .breezeGlassBackdropSource(tabsBackdrop)
                    .breezeClearGlass(
                        state = backdropState,
                        enabled = !flatDock,
                        tintColor = dockGlassTint,
                        isDark = colors.isDark
                    )
                    .border(0.8.dp, dockRimBrush, CircleShape)
                    .padding(horizontal = innerPadH, vertical = innerPadV)
            ) {
                // Keep the resting selection behind the original icon and label.
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val pos = position().coerceIn(0f, (navItems.size - 1).toFloat())
                            translationX = pos * slotWidthPx
                            alpha = if (flatDock) 1f else 1f - lensAlpha()
                        }
                        .shadow(
                            elevation = if (batterySaver) 0.dp else 4.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.12f),
                            spotColor = Color.Black.copy(alpha = 0.19f)
                        )
                        .clip(CircleShape)
                        .then(
                            if (flatDock) {
                                Modifier
                                    .background(colors.elevatedSurfaceBg)
                                    .border(1.dp, accentText.copy(alpha = 0.80f), CircleShape)
                            } else {
                                Modifier.background(pillFillBrush).border(1.dp, prismBorder, CircleShape)
                            }
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(slotWidthPx, batterySaver) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downX = down.position.x
                                val downY = down.position.y
                                val tappedTab = ((downX / totalInnerWidthPx) * navItems.size)
                                    .toInt()
                                    .coerceIn(0, navItems.size - 1)
                                pressedTab = tappedTab
                                isPressed = true
                                isDragging = false

                                var dragged = false
                                var lastX = downX
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val totalDx = change.position.x - downX
                                    val totalDy = change.position.y - downY
                                    if (!dragged && (kotlin.math.abs(totalDx) > touchSlop || kotlin.math.abs(totalDy) > touchSlop)) {
                                        if (kotlin.math.abs(totalDx) >= kotlin.math.abs(totalDy)) {
                                            dragged = true
                                            isDragging = true
                                        }
                                    }
                                    if (dragged) {
                                        change.consume()
                                        val dx = change.position.x - lastX
                                        val raw = pillPos.value + dx / slotWidthPx
                                        // Slight elastic resistance if dragged past ends
                                        val clamped = when {
                                            raw < 0f -> raw * 0.25f
                                            raw > (navItems.size - 1).toFloat() ->
                                                (navItems.size - 1).toFloat() + (raw - (navItems.size - 1)) * 0.25f
                                            else -> raw
                                        }.coerceIn(-0.14f, (navItems.size - 1) + 0.14f)
                                        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                            pillPos.snapTo(clamped)
                                        }
                                    }
                                    lastX = change.position.x
                                }

                                val target = if (dragged) {
                                    pillPos.value.roundToInt().coerceIn(0, navItems.size - 1)
                                } else {
                                    tappedTab
                                }
                                isDragging = false
                                isPressed = false
                                pressedTab = -1
                                if (!dragged || target != currentActiveIndex) {
                                    selectTab(target)
                                }
                                // The selection effect owns the release spring.
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    navItems.forEachIndexed { index, item ->
                        val dragHighlight by remember(index) {
                            derivedStateOf { isDragging && pillPos.value.roundToInt() == index }
                        }
                        val isHighlighted = if (isDragging) dragHighlight else (sample?.target ?: destination) == index
                        val activeColor = if (colors.isDark) Color.White else lerp(accentText, Color.Black, 0.28f)
                        val inactiveColor = if (colors.isDark) Color.White.copy(alpha = 0.86f)
                            else Color(0xFF09090B).copy(alpha = 0.84f)
                        val tintColor = if (isHighlighted) activeColor else inactiveColor

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val proximity = (1f - kotlin.math.abs(position() - index)).coerceIn(0f, 1f)
                                    val activeScale = lerp(1f, 1.04f, pressure().coerceIn(0f, 1f))
                                    val itemScale = lerp(0.96f, activeScale, proximity)
                                    scaleX = itemScale
                                    scaleY = itemScale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isHighlighted) item.activeIcon else item.inactiveIcon,
                                contentDescription = uiLabel(item.label),
                                tint = tintColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = uiLabel(item.label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = tintColor,
                                fontSize = 10.sp,
                                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = (-0.15).sp
                            )
                        }
                    }
                }
            }

            // Scale the lens around a smaller source region as pressure rises.
            // Keeping optical uniforms fixed lets the RenderNode reuse its effect.
            if (!flatDock) {
                val dropletTint = Color.White.copy(alpha = if (colors.isDark) 0.085f else 0.14f)
                Box(
                    modifier = Modifier
                        .padding(vertical = innerPadV)
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        // An alpha-zero lens still references the dock and its
                        // entire backdrop. Keep the compiled lens for the next press.
                        .drawWithContent { if (sample != null || lensVisible) drawContent() }
                        .graphicsLayer {
                            val pos = position().coerceIn(-0.14f, (navItems.size - 1) + 0.14f)
                            val pressure = lensLift()
                            val stretch = lensStretch(pos) * pressure
                            alpha = lensAlpha()
                            val lift = lerp(1f, 1.16f, pressure)
                            translationX = innerPadHPx + pos * slotWidthPx
                            scaleX = (1f + stretch) * lift
                            scaleY = (1f - stretch * 0.48f) * lift
                            shape = CircleShape
                            shadowElevation = lerp(2f, 11f, pressure).dp.toPx()
                            ambientShadowColor = Color.Black.copy(alpha = 0.22f)
                            spotShadowColor = Color.Black.copy(alpha = 0.30f)
                            clip = true
                        }
                        .breezeLiquidGlassDockSurface(
                            state = tabsBackdrop,
                            enabled = true,
                            tintColor = dropletTint,
                            isDark = colors.isDark,
                            blurRadius = 0.dp,
                            refractionHeight = 10.dp,
                            refractionAmount = (-8.5).dp,
                            zoomAmount = 0.062f,
                            chromaticAberration = 0.29f,
                            saturation = 1.08f,
                            rimIntensity = if (colors.isDark) 0.48f else 0.76f,
                            useTranslucentFallback = true,
                            sampleTransformProvider = {
                                val pos = position().coerceIn(-0.14f, (navItems.size - 1) + 0.14f)
                                val pNow = lensLift()
                                // Counter the elastic stretch in source space so the
                                // moving lens expands without smearing tab glyphs.
                                val stretch = lensStretch(pos) * pNow
                                val sampleScale = lerp(1f, 0.975f, pNow)
                                BreezeGlassSampleTransform(
                                    leftInSourcePx = innerPadHPx + pos * slotWidthPx,
                                    topInSourcePx = innerPadVPx,
                                    scaleX = sampleScale * (1f + stretch),
                                    // Leave clearance above icons and below labels.
                                    scaleY = lerp(1f, 1.045f, pNow) * (1f - stretch * 0.48f)
                                )
                            }
                        )
                        // A single continuous rim. The prism shader already supplies
                        // the moving reflection inside it.
                        .border(1.dp, prismBorder, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun PlayerMetadataMorph(
    text: String,
    miniRect: Rect,
    fullRect: Rect,
    miniStyle: TextStyle,
    fullStyle: TextStyle,
    fullOverflow: TextOverflow,
    progressProvider: () -> Float,
    visibleProvider: () -> Boolean
) {
    // Measure each endpoint at its real font size and width so the ellipsis
    // and glyph positions match the resting text at the handoff.
    for (isMiniLayout in listOf(true, false)) {
        val rect = if (isMiniLayout) miniRect else fullRect
        val style = if (isMiniLayout) miniStyle else fullStyle
        val width = rect.width.roundToInt().coerceAtLeast(1)
        val height = rect.height.roundToInt().coerceAtLeast(1)

        Text(
            text = text,
            style = LocalTextStyle.current.merge(style),
            maxLines = 1,
            softWrap = isMiniLayout || fullOverflow == TextOverflow.Ellipsis,
            overflow = if (isMiniLayout) TextOverflow.Ellipsis else fullOverflow,
            modifier = Modifier
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(width, height) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    val progress = progressProvider().coerceIn(0f, 1f)
                    val fullAlpha = ((progress - 0.34f) / 0.25f).coerceIn(0f, 1f)
                    alpha = if (!visibleProvider()) 0f else if (isMiniLayout) 1f - fullAlpha else fullAlpha

                    val fontSize = lerp(miniStyle.fontSize.value, fullStyle.fontSize.value, progress)
                    val scale = fontSize / style.fontSize.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = lerp(miniRect.left, fullRect.left, progress)
                    translationY = lerp(miniRect.center.y, fullRect.center.y, progress) - height * scale * 0.5f
                }
        )
    }
}

// Keep the glass lens, clipping outline and rim on the same curve, even on a reversed drag.
private fun playerMorphRadius(miniHeight: Float, width: Float, height: Float, progress: Float): Float {
    val half = minOf(width, height).coerceAtLeast(0f) * 0.5f
    val capsule = minOf(half, miniHeight * 1.15f)
    val release = ((progress - 0.08f) / 0.43f).coerceIn(0f, 1f)
    val roundness = release * release * (3f - 2f * release)
    return lerp(capsule, miniHeight * 0.5f * (1f - progress * progress), roundness)
        .coerceIn(0f, half)
}

// Lift the small disc clear of the title before widening it. Use the same motion for its rim.
private fun playerArtworkScaleProgress(progress: Float): Float {
    val t = ((progress - 0.10f) / 0.90f).coerceIn(0f, 1f)
    return t * t * (2f - t)
}

internal class MorphingRoundRectShape(
    private val left: Float,
    private val top: Float,
    private val right: Float,
    private val bottom: Float,
    private val radius: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline = Outline.Rounded(
        RoundRect(
            left = left.coerceIn(0f, size.width),
            top = top.coerceIn(0f, size.height),
            right = right.coerceIn(0f, size.width),
            bottom = bottom.coerceIn(0f, size.height),
            cornerRadius = CornerRadius(radius, radius)
        )
    )
}

private fun heroButtonMotion(
    miniRect: Rect,
    fullRect: Rect,
    progressProvider: () -> Float,
    isActiveProvider: () -> Boolean,
    liftPx: Float = 0f,
    baseRect: Rect = fullRect
): Modifier {
    // Rasterize the heart at its resting mini size so its final layer is 1:1.
    val baseW = baseRect.width.roundToInt().coerceAtLeast(1)
    val baseH = baseRect.height.roundToInt().coerceAtLeast(1)

    return Modifier
        .layout { measurable, _ ->
            val placeable = measurable.measure(Constraints.fixed(baseW, baseH))
            layout(baseW, baseH) {
                placeable.place(0, 0)
            }
        }
        .graphicsLayer {
            if (!isActiveProvider()) {
                alpha = 0f
                translationX = -10_000f
                return@graphicsLayer
            }
            val progress = progressProvider().coerceIn(0f, 1f)
            val t = if (liftPx > 0f && progress < 0.0015f) 0f else progress
            val cx = lerp(miniRect.center.x, fullRect.center.x, t)
            // Give the heart clearance as it passes the previous-track button.
            val lift = liftPx * 4f * t * (1f - t)
            val cy = lerp(miniRect.center.y, fullRect.center.y, t) - lift
            val curW = lerp(miniRect.width, fullRect.width, t)
            val curH = lerp(miniRect.height, fullRect.height, t)
            scaleX = (curW / baseW.toFloat()).coerceAtLeast(0.05f)
            scaleY = (curH / baseH.toFloat()).coerceAtLeast(0.05f)
            translationX = cx - baseW * 0.5f
            translationY = cy - baseH * 0.5f
            alpha = 1f
        }
}

@Composable
private fun HeroMorphTransportButton(
    miniRect: Rect,
    fullRect: Rect,
    progressProvider: () -> Float,
    isActiveProvider: () -> Boolean,
    miniIcon: ImageVector,
    fullIcon: ImageVector,
    miniTint: Color,
    fullTint: Color,
    pillColor: Color? = null,
    playing: Boolean? = null,
    miniIconFraction: Float = 1f,
    isBuffering: Boolean = false
) {
    Box(
        modifier = heroButtonMotion(miniRect, fullRect, progressProvider, isActiveProvider),
        contentAlignment = Alignment.Center
    ) {
        if (pillColor != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progressProvider().coerceIn(0f, 1f)
                        alpha = ((1f - t) * (1f - t)).coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(pillColor)
            )
        }
        if (isBuffering) {
            CircularProgressIndicator(
                color = fullTint,
                strokeWidth = 2.6.dp,
                modifier = Modifier.fillMaxSize(0.58f)
            )
        } else if (playing != null) {
            BreezePlaybackGlyph(
                playing, miniIcon, miniTint, Modifier.fillMaxSize(),
                logoFraction = 22f / 42f, progress = progressProvider,
                fullPause = fullIcon, fullTint = fullTint, pauseFraction = miniIconFraction
            )
        } else {
            Icon(
                imageVector = miniIcon,
                contentDescription = null,
                tint = miniTint,
                modifier = Modifier
                    .fillMaxSize(miniIconFraction)
                    .graphicsLayer {
                        val t = progressProvider().coerceIn(0f, 1f)
                        alpha = (1f - t).coerceIn(0f, 1f)
                    }
            )
            Icon(
                imageVector = fullIcon,
                contentDescription = null,
                tint = fullTint,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progressProvider().coerceIn(0f, 1f)
                        alpha = t.coerceIn(0f, 1f)
                    }
            )
        }
    }
}

package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.uiText
import com.dpx.breeze.AppLanguage
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.StringRes

import com.dpx.breeze.ui.components.rememberGlassFinish
import com.dpx.breeze.ui.components.rememberPanelGlass
import com.dpx.breeze.ui.components.rememberControlGlass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import com.dpx.breeze.ui.components.motionEnabled
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import com.dpx.breeze.ui.components.awaitCoveredDraw
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.TransformOrigin
import com.dpx.breeze.data.MusicTaste
import com.dpx.breeze.data.YtmArtistItem
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.R
import com.dpx.breeze.MainViewModel.SignInStage
import com.dpx.breeze.data.CloudUserProfile
import com.dpx.breeze.ui.components.ProfileAvatar
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class OnboardingStage {
    LANGUAGE,
    APPEARANCE,
    THEME,
    WELCOME,
    LOGIN,
    TASTE,
    STUDIO_LOADER
}

private enum class SlideVisualType {
    SOUNDSTAGE,
    EQUALIZER,
    LYRICS,
    LIVE_ROOMS,
    DISCOVERY
}

private data class WelcomeSlideSpec(
    val indexLabel: String,
    @StringRes val eyebrow: Int,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val visualType: SlideVisualType
)

private val welcomeSlides = listOf(
    WelcomeSlideSpec("01", R.string.intro_sound, R.string.intro_sound_title, R.string.intro_sound_body, SlideVisualType.SOUNDSTAGE),
    WelcomeSlideSpec("02", R.string.intro_eq, R.string.intro_eq_title, R.string.intro_eq_body, SlideVisualType.EQUALIZER),
    WelcomeSlideSpec("03", R.string.intro_lyrics, R.string.intro_lyrics_title, R.string.intro_lyrics_body, SlideVisualType.LYRICS),
    WelcomeSlideSpec("04", R.string.intro_rooms, R.string.intro_rooms_title, R.string.intro_rooms_body, SlideVisualType.LIVE_ROOMS),
    WelcomeSlideSpec("05", R.string.intro_picks, R.string.intro_picks_title, R.string.intro_picks_body, SlideVisualType.DISCOVERY)
)

// Move only the incoming page. The previous page can release its images
// immediately and the opaque backing keeps prepared content out of sight.
@Composable
internal fun setupStepMotion(step: Int, enabled: Boolean = true): Modifier {
    if (!enabled || !motionEnabled()) return Modifier
    val previous = remember { intArrayOf(step) }
    val offset = remember(step) { Animatable(step.compareTo(previous[0]).toFloat()) }
    androidx.compose.runtime.SideEffect { previous[0] = step }
    LaunchedEffect(offset) {
        if (offset.value != 0f) {
            androidx.compose.runtime.withFrameNanos { }
            offset.animateTo(0f, tween(230, easing = FastOutSlowInEasing))
        }
    }
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    return Modifier.graphicsLayer {
        val sign = if (direction == androidx.compose.ui.unit.LayoutDirection.Ltr) 1f else -1f
        translationX = (sign * 24.dp.toPx() * offset.value).toInt().toFloat()
    }
}

@Composable
fun OnboardingFlowScreen(
    onPrepareHome: suspend () -> Unit,
    preparationProgress: () -> Float,
    awaitHome: suspend (Long) -> Unit,
    contentLocale: String,
    languageApplied: Boolean,
    onChooseLanguage: (String) -> Unit,
    setupTheme: String,
    onChooseTheme: (String) -> Unit,
    setupGlass: Boolean?,
    onChooseGlass: (Boolean) -> Unit,
    onPrepareGlass: () -> Unit,
    userProfile: CloudUserProfile?,
    isAuthBusy: Boolean,
    isFeedLoading: Boolean,
    signInStage: SignInStage?,
    onSignInWithGoogle: () -> Unit,
    initialTaste: MusicTaste,
    loadPortraits: suspend () -> Map<String, String>,
    searchArtists: suspend (String) -> List<YtmArtistItem>,
    onSaveTaste: (MusicTaste) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    var stage by rememberSaveable { mutableStateOf(OnboardingStage.LANGUAGE) }
    var signedInAfterLogin by rememberSaveable { mutableStateOf(false) }

    // Android can recreate this activity during a locale change. Only advance
    // after the app language has been committed under the transition overlay.
    LaunchedEffect(languageApplied) {
        if (stage == OnboardingStage.LANGUAGE && languageApplied) stage = OnboardingStage.APPEARANCE
    }

    // Advance under the splash only once the restored preferences are available.
    LaunchedEffect(signInStage) {
        if (stage == OnboardingStage.LOGIN &&
            (signInStage == SignInStage.READY || signInStage == SignInStage.PENDING)) {
            signedInAfterLogin = true
            stage = OnboardingStage.TASTE
        }
    }

    androidx.compose.runtime.key(contentLocale) {
        val saver = BreezeTheme.batterySaver
        var loginParts by remember { mutableIntStateOf(0) }
        var prepared by remember(stage) { mutableStateOf<OnboardingStage?>(null) }
        LaunchedEffect(stage, saver) {
            if (saver) return@LaunchedEffect
            val next = when (stage) {
                OnboardingStage.LANGUAGE -> OnboardingStage.APPEARANCE
                OnboardingStage.APPEARANCE -> OnboardingStage.THEME
                OnboardingStage.THEME -> OnboardingStage.WELCOME
                else -> return@LaunchedEffect
            }
            delay(if (stage == OnboardingStage.LANGUAGE) 650L else 420L)
            prepared = next
        }
        // Keep each prepared page in its own layer and composition slot through the handoff.
        Box(Modifier.fillMaxSize().background(BreezeTheme.colors.scaffoldBg)
            .then(setupStepMotion(stage.ordinal))) {
            SetupPage(stage == OnboardingStage.APPEARANCE, prepared == OnboardingStage.APPEARANCE) { hidden ->
                FirstLaunchAppearanceScreen(
                    previous = setupGlass, preparing = hidden,
                    onPrepareGlass = { if (it) onPrepareGlass() },
                    onBack = { stage = OnboardingStage.LANGUAGE },
                    onContinue = {
                        onChooseGlass(it)
                        stage = OnboardingStage.THEME
                    }
                )
            }
            SetupPage(stage == OnboardingStage.THEME, prepared == OnboardingStage.THEME) { hidden ->
                FirstLaunchThemeScreen(
                    preparing = hidden, selected = setupTheme, onSelect = onChooseTheme,
                    onBack = { stage = OnboardingStage.APPEARANCE },
                    onContinue = { stage = OnboardingStage.WELCOME }
                )
            }
            SetupPage(stage == OnboardingStage.WELCOME, prepared == OnboardingStage.WELCOME) { hidden ->
                WelcomeStageScreen(
                    preparing = hidden, onPrepareLogin = { if (it > loginParts) loginParts = it },
                    onChooseTheme = { stage = OnboardingStage.THEME },
                    onFinishWelcome = { stage = OnboardingStage.LOGIN }
                )
            }
            SetupPage(stage == OnboardingStage.LOGIN, !saver && stage == OnboardingStage.WELCOME && loginParts > 0) { hidden ->
                LoginStageScreen(
                    preparing = hidden, parts = if (hidden) loginParts else 3,
                    userProfile = userProfile, isAuthBusy = isAuthBusy,
                    onBack = { stage = OnboardingStage.WELCOME },
                    onSignInClick = onSignInWithGoogle,
                    onContinueExisting = {
                        signedInAfterLogin = true
                        stage = OnboardingStage.TASTE
                    },
                    onContinueAsGuest = {
                        signedInAfterLogin = false
                        stage = OnboardingStage.TASTE
                    }
                )
            }
            when (stage) {
                OnboardingStage.LANGUAGE -> {
                    val context = LocalContext.current
                    val current = remember(context) { AppLanguage.selected(context) }
                    FirstLaunchLanguageScreen(current) { tag ->
                        if (tag == current) stage = OnboardingStage.APPEARANCE else onChooseLanguage(tag)
                    }
                }

                OnboardingStage.APPEARANCE, OnboardingStage.THEME,
                OnboardingStage.WELCOME, OnboardingStage.LOGIN -> Unit

                OnboardingStage.TASTE -> MusicTasteScreen(
                    initial = initialTaste,
                    loadPortraits = loadPortraits,
                    search = searchArtists,
                    onboarding = true,
                    onBack = { stage = OnboardingStage.LOGIN },
                    onSave = {
                        onSaveTaste(it)
                        stage = OnboardingStage.STUDIO_LOADER
                    }
                )

                OnboardingStage.STUDIO_LOADER -> {
                    OnboardingSplashLoaderStage(
                        userProfile = if (signedInAfterLogin) userProfile else null,
                        isFeedLoading = isFeedLoading,
                        onPrepareHome = onPrepareHome,
                        preparationProgress = preparationProgress,
                        awaitHome = awaitHome,
                        onFinished = onCompleteOnboarding
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupPage(active: Boolean, prepared: Boolean, content: @Composable (Boolean) -> Unit) {
    if (!active && !prepared) return
    // Keep a single display list through the handoff. The parent drives translation,
    // so switching render targets after the animation only invalidates a settled page.
    Box(Modifier.fillMaxSize().zIndex(if (active) 0f else -1f)
        .then(if (active) Modifier else Modifier.clearAndSetSemantics { })
        .graphicsLayer()) {
        content(!active)
        if (!active) Box(Modifier.fillMaxSize().pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WelcomeStageScreen(
    preparing: Boolean,
    onPrepareLogin: (Int) -> Unit,
    onChooseTheme: () -> Unit,
    onFinishWelcome: () -> Unit
) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val accentText = BreezeTheme.accentText
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { welcomeSlides.size })
    val effectivePage by remember { derivedStateOf { pagerState.settledPage } }
    val animatePages = motionEnabled()
    val goToPage: (Int) -> Unit = { target ->
        val page = target.coerceIn(0, welcomeSlides.lastIndex)
        if (!pagerState.isScrollInProgress) scope.launch {
            if (animatePages) {
                pagerState.animateScrollToPage(page, animationSpec = tween(260, easing = FastOutSlowInEasing))
            } else pagerState.scrollToPage(page)
        }
    }

    BackHandler(enabled = !preparing) {
        if (effectivePage == 0) return@BackHandler onChooseTheme()
        goToPage(effectivePage - 1)
    }

    val batterySaver = BreezeTheme.batterySaver
    val compact = LocalConfiguration.current.screenHeightDp < 700
    val moving by remember { derivedStateOf { pagerState.isScrollInProgress } }
    LaunchedEffect(preparing, moving, batterySaver) {
        if (!preparing && !moving && !batterySaver) {
            // Spread the sign-in layout across idle frames. A swipe cancels the
            // remaining work, and Skip always opens the complete screen.
            delay(360L)
            for (part in 1..3) {
                if (pagerState.isScrollInProgress) break
                onPrepareLogin(part)
                delay(190L)
            }
        }
    }
    // Stage the five static slides one at a time, never increasing the budget during a swipe.
    var adjacentPages by remember { mutableIntStateOf(0) }
    LaunchedEffect(preparing, moving, batterySaver) {
        if (!batterySaver && !moving) {
            delay(if (preparing) 90L else 270L)
            while (adjacentPages < welcomeSlides.lastIndex && !pagerState.isScrollInProgress) {
                adjacentPages++
                delay(145L)
            }
        }
    }
    val showSkip = effectivePage < welcomeSlides.lastIndex
    val isLastPage = effectivePage == welcomeSlides.lastIndex
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scaffoldBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Editorial Top Bar (naked Breeze emblem + Skip action)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.breeze_emblem),
                    contentDescription = "Breeze",
                    contentScale = ContentScale.Fit,
                    colorFilter = if (colors.isDark) null else ColorFilter.tint(colors.textPrimary),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Breeze",
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    )
                    Text(
                        text = uiText(R.string.intro_edition),
                        color = colors.textTertiary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                }

                if (showSkip) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onFinishWelcome()
                            }
                    ) {
                        Text(
                            text = uiText(R.string.ui_skip),
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.then(rememberControlGlass(colors.elevatedSurfaceBg)).padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondBoundsPageCount = adjacentPages,
                key = { welcomeSlides[it].indexLabel },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { pageIndex ->
                val slide = welcomeSlides[pageIndex]
                WelcomeEditorialSlide(
                    slide = slide,
                    compact = compact,
                    accent = accent,
                    accentText = accentText
                )
            }

            // Bottom Studio Controls (Canvas Draw-only Segmented Progress + Back/Next Pill)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 18.dp)
            ) {
                val trackInactive = colors.borderStrong
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                ) {
                    val continuousPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (welcomeSlides.size - 1).toFloat())
                    val count = welcomeSlides.size
                    val gapPx = 6.dp.toPx()
                    // Adjacent active fractions always sum to one.
                    val totalWeight = count + 1.4f
                    val usableWidth = (size.width - gapPx * (count - 1)).coerceAtLeast(1f)
                    var curX = 0f
                    val barH = size.height
                    val radius = CornerRadius(barH * 0.5f, barH * 0.5f)
                    for (i in 0 until count) {
                        val activeFactor = (1f - abs(continuousPage - i)).coerceIn(0f, 1f)
                        val w = usableWidth * ((1f + activeFactor * 1.4f) / totalWeight)
                        drawRoundRect(
                            color = lerp(trackInactive, accent, activeFactor),
                            topLeft = Offset(curX, 0f),
                            size = Size(w, barH),
                            cornerRadius = radius
                        )
                        curX += w + gapPx
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                val primaryInk = if (accent.luminance() > 0.60f) Color(0xFF0A0B0F) else Color.White

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(54.dp).clip(CircleShape).clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (effectivePage == 0) onChooseTheme() else goToPage(effectivePage - 1)
                    }) {
                        GlassBackIcon(54.dp, uiText(R.string.ui_previous))
                    }
                    Spacer(Modifier.width(10.dp))

                    Surface(
                        shape = CircleShape,
                        color = if (isLastPage) accent else colors.textPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isLastPage) {
                                    onFinishWelcome()
                                } else {
                                    goToPage(effectivePage + 1)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.then(rememberGlassFinish()).fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ink = if (isLastPage) primaryInk else colors.scaffoldBg
                            Text(
                                text = if (isLastPage) uiText(R.string.ui_get_started) else uiText(R.string.ui_continue),
                                color = ink,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeEditorialSlide(
    slide: WelcomeSlideSpec,
    compact: Boolean,
    accent: Color,
    accentText: Color
) {
    val colors = BreezeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { }
            .padding(horizontal = 22.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f)
                .background(colors.cardBg, RoundedCornerShape(28.dp))
                .padding(if (compact) 18.dp else 24.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(uiText(slide.eyebrow), color = accentText, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
                    modifier = Modifier.weight(1f))
                Text("${slide.indexLabel} / 05", color = colors.textTertiary,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .8.sp)
            }
            SlideIllustration(slide.visualType, accent, Modifier.fillMaxSize().padding(top = 26.dp))
        }

        Spacer(modifier = Modifier.height(if (compact) 18.dp else 26.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
        ) {
            Text(
                text = uiText(slide.title),
                color = colors.textPrimary,
                fontSize = if (compact) 28.sp else 33.sp,
                lineHeight = if (compact) 32.sp else 37.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = uiText(slide.subtitle),
                color = colors.textSecondary,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

// All slides use the same simple primitives. No nested clipped surfaces or live effects.
@Composable
private fun SlideIllustration(type: SlideVisualType, accent: Color, modifier: Modifier) {
    val colors = BreezeTheme.colors
    val ink = colors.textPrimary
    val muted = ink.copy(alpha = .17f)
    val soft = ink.copy(alpha = .065f)
    val bars = remember { floatArrayOf(.35f,.52f,.76f,.43f,.64f,.93f,.57f,.32f,.71f,.86f,.49f,.25f) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(260.dp)) {
            val u = minOf(size.width / 260f, size.height / 210f)
            if (u <= 0f) return@Canvas
            fun block(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color) {
                drawRoundRect(color, Offset(center.x + x*u, center.y + y*u),
                    Size(w*u, h*u), CornerRadius(r*u))
            }
            when (type) {
                SlideVisualType.SOUNDSTAGE -> {
                    for (i in 0..5) drawCircle(if (i == 5) muted else soft,
                        (37f + 12f*i)*u, style = Stroke(u))
                    drawArc(accent, -42f, 84f, false, center - Offset(73*u,73*u),
                        Size(146*u,146*u), style = Stroke(3*u, cap = StrokeCap.Round))
                }
                SlideVisualType.EQUALIZER -> {
                    bars.forEachIndexed { i, level ->
                        val x = -102f + i*18f
                        val top = 74f - 148f*level
                        val color = if (i == 5 || i == 9) accent else ink
                        block(x,-74f,6f,148f,3f,soft)
                        block(x,top,6f,74f-top,3f,color.copy(alpha = .42f))
                        drawCircle(color,5.5f*u, center + Offset((x+3)*u,top*u))
                    }
                }
                SlideVisualType.LYRICS -> {
                    for (i in -2..2) {
                        val width = when (i) { -2 -> 115f; -1 -> 188f; 0 -> 218f; 1 -> 160f; else -> 94f }
                        block(-109f, i*34f-6, width, 12f, 6f, if (abs(i) <= 1) muted else soft)
                    }
                    block(-109f,-6f,146f,12f,6f,accent)
                    block(-109f,13f,146f,2f,1f,accent)
                }
                SlideVisualType.LIVE_ROOMS -> {
                    for (i in 1..3) drawCircle(muted, i*30f*u, style = Stroke(u))
                    drawCircle(accent, 23f*u)
                    for (i in 0..5) {
                        val angle = i * Math.PI / 3 + .3
                        val radius = if (i % 2 == 0) 90f else 60f
                        val pos = center + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * (radius*u)
                        drawCircle(colors.cardBg,14*u,pos)
                        drawCircle(if (i % 3 == 0) accent else ink,9*u,pos)
                    }
                }
                SlideVisualType.DISCOVERY -> {
                    for (i in -1..1) {
                        val y = i * 58f
                        val x = if (i == 0) -114f else -99f
                        block(x,y-24, -2*x,48f,13f,if (i == 0) accent.copy(alpha = .14f) else soft)
                        drawCircle(if (i == 0) accent else muted,15*u,center+Offset((x+25)*u,y*u))
                        drawCircle(colors.cardBg,4*u,center+Offset((x+25)*u,y*u))
                        block(x+51,y-9, if (i == 0) 124f else 93f,7f,3.5f,if (i == 0) ink else muted)
                        block(x+51,y+5,68f,5f,2.5f,muted)
                    }
                }
            }
        }
        if (type == SlideVisualType.SOUNDSTAGE) {
            Image(painterResource(R.drawable.breeze_emblem), null,
                Modifier.size(40.dp), colorFilter = ColorFilter.tint(ink))
        }
        if (type == SlideVisualType.LIVE_ROOMS) {
            Icon(Icons.Rounded.Podcasts, null, Modifier.size(23.dp), tint = Color.White)
        }
    }
}

@Composable
private fun LoginStageScreen(
    preparing: Boolean,
    parts: Int,
    userProfile: CloudUserProfile?,
    isAuthBusy: Boolean,
    onBack: () -> Unit,
    onSignInClick: () -> Unit,
    onContinueExisting: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val accentText = BreezeTheme.accentText
    val haptics = LocalHapticFeedback.current

    BackHandler(enabled = !preparing) {
        if (!isAuthBusy) onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scaffoldBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Minimal Studio Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape)
                    .clickable(enabled = !isAuthBusy, onClick = onBack)
                ) {
                    GlassBackIcon(40.dp, uiText(R.string.ui_back))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.breeze_emblem),
                        contentDescription = null,
                        colorFilter = if (colors.isDark) null else ColorFilter.tint(colors.textPrimary),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "BREEZE CLOUD",
                        color = colors.textTertiary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .breezeVerticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 480.dp)
                ) {
                    Box(Modifier.size(64.dp).background(colors.cardBg, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.breeze_emblem),
                            contentDescription = "Breeze",
                            colorFilter = if (colors.isDark) null else ColorFilter.tint(colors.textPrimary),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Text(
                        text = if (userProfile != null) {
                            uiText(R.string.ui_welcome_back)
                        } else {
                            uiText(R.string.ui_keep_your_sound_in_sync_everywhere)
                        },
                        color = colors.textPrimary,
                        fontSize = 31.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.9).sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = if (userProfile != null) {
                            uiText(R.string.intro_signed_in, userProfile.displayName)
                        } else {
                            uiText(R.string.ui_back_up_playlists_liked_songs_listening_stats_and_host_live_)
                        },
                        color = colors.textSecondary,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    if (parts >= 2) {
                        Column(
                            modifier = Modifier.fillMaxWidth().background(colors.cardBg, RoundedCornerShape(22.dp))
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LoginFeatureRow(
                                icon = Icons.Rounded.CloudSync,
                                title = uiText(R.string.ui_seamless_cloud_backup),
                                subtitle = uiText(R.string.ui_restore_playlists_likes_listening_history_across_installs),
                                accent = accentText
                            )
                            HorizontalDivider(color = colors.divider)
                            LoginFeatureRow(
                                icon = Icons.Rounded.Podcasts,
                                title = uiText(R.string.ui_host_join_live_rooms),
                                subtitle = uiText(R.string.ui_listen_in_sync_with_friends_on_public_or_private_stages),
                                accent = accentText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (parts >= 3) {
                        Column(
                            modifier = Modifier.fillMaxWidth().background(colors.cardBg, RoundedCornerShape(24.dp))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (userProfile != null) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colors.elevatedSurfaceBg,
                                    border = BorderStroke(1.dp, colors.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ProfileAvatar(
                                            photoUrl = userProfile.photoUrl,
                                            displayName = userProfile.displayName,
                                            accentBorder = accent,
                                            size = 42.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = userProfile.displayName,
                                                    color = colors.textPrimary,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = null,
                                                    tint = accentText,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            if (userProfile.email.isNotEmpty()) {
                                                Text(
                                                    text = userProfile.email,
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                val primaryInk = if (accent.luminance() > 0.60f) Color(0xFF0A0B0F) else Color.White
                                Surface(
                                    shape = CircleShape,
                                    color = accent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isAuthBusy) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onContinueExisting()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.then(rememberGlassFinish()).fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = uiText(R.string.ui_continue_to_breeze),
                                            color = primaryInk,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            tint = primaryInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isAuthBusy) { onSignInClick() }
                                ) {
                                    Box(Modifier.then(rememberControlGlass(colors.elevatedSurfaceBg)), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (isAuthBusy) uiText(R.string.ui_switching_account) else uiText(R.string.ui_switch_google_account),
                                            color = colors.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            } else {
                                // Clean High-Contrast Google Sign-In Pill Button
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (colors.isDark) Color.White else Color(0xFF131314),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isAuthBusy) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSignInClick()
                                        }
                                ) {
                                    val btnInk = if (colors.isDark) Color(0xFF0F172A) else Color.White
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isAuthBusy) {
                                            CircularProgressIndicator(
                                                color = btnInk,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = uiText(R.string.ui_signing_in),
                                                color = btnInk,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            GoogleSignInMark(lightButton = colors.isDark)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = uiText(R.string.ui_continue_with_google),
                                                color = btnInk,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isAuthBusy) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onContinueAsGuest()
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.then(rememberControlGlass(colors.elevatedSurfaceBg)).fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonOutline,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = uiText(R.string.ui_continue_offline_as_guest),
                                            color = colors.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = uiText(R.string.ui_private_encrypted_backup_via_google_firebase),
                                    color = colors.textTertiary,
                                    fontSize = 11.sp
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
private fun LoginFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color
) {
    val colors = BreezeTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .then(rememberControlGlass(colors.elevatedSurfaceBg)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun GoogleSignInMark(lightButton: Boolean) {
    // Google Identity Android + Web @4x assets. The central 20dp contains the logo
    // and the outer 10dp on each edge belongs to the standalone icon button.
    val asset = ImageBitmap.imageResource(
        if (lightButton) R.drawable.google_sign_in_light else R.drawable.google_sign_in_dark
    )
    Canvas(Modifier.size(20.dp)) {
        val edge = size.minDimension.toInt()
        drawImage(
            image = asset,
            srcOffset = IntOffset(asset.width / 4, asset.height / 4),
            srcSize = IntSize(asset.width / 2, asset.height / 2),
            dstSize = IntSize(edge, edge)
        )
    }
}

@Composable
private fun OnboardingSplashLoaderStage(
    userProfile: CloudUserProfile?,
    isFeedLoading: Boolean,
    onPrepareHome: suspend () -> Unit,
    preparationProgress: () -> Float,
    awaitHome: suspend (Long) -> Unit,
    onFinished: () -> Unit
) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val host = androidx.compose.ui.platform.LocalView.current
    val saver = BreezeTheme.batterySaver
    val previewProgress = remember { mutableFloatStateOf(1f) }
    var preview by remember { mutableStateOf<PlaybackPreview?>(null) }
    var graphicsReady by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val loading by rememberUpdatedState(isFeedLoading)
    val status = when {
        finished -> uiText(R.string.ui_opening_breeze)
        graphicsReady -> uiText(R.string.ui_preparing_quick_picks)
        else -> uiText(R.string.ui_preparing_graphics)
    }
    val finishProgress = animateFloatAsState(
        targetValue = if (finished) 1f else 0f,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "splash_progress"
    )

    val firstName = remember(userProfile?.displayName) {
        userProfile?.displayName?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty()
    }

    val animateEntrance = motionEnabled()
    val waitForHome by rememberUpdatedState(awaitHome)
    // Both guest and account setup use this same covered path.
    LaunchedEffect(Unit) {
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        if (animateEntrance) delay(230L)
        onPrepareHome()
        // Release early on fast devices. A slow driver, missing artwork or an
        // offline feed must never leave a user stuck in setup.
        waitForHome(4_500L)
        if (!saver) {
            try {
                kotlinx.coroutines.withTimeoutOrNull(1_600L) {
                    for (pass in PlaybackPreview.entries) {
                        // Warm the moving layer first, then submit the direct draw at rest.
                        previewProgress.floatValue = .16f
                        preview = pass
                        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                        host.awaitCoveredDraw()
                        previewProgress.floatValue = .46f
                        androidx.compose.runtime.withFrameNanos { }
                        host.awaitCoveredDraw()
                        previewProgress.floatValue = 1f
                        androidx.compose.runtime.withFrameNanos { }
                        host.awaitCoveredDraw()
                    }
                }
            } finally {
                preview = null
            }
        }
        graphicsReady = true
        kotlinx.coroutines.withTimeoutOrNull(1_400L) {
            while (loading) delay(80L)
        }
        finished = true
        delay(280L)
        onFinished()
    }

    preview?.let { PlaybackGraphicsPreview(it, previewProgress) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.scaffoldBg)
            .pointerInput(Unit) { kotlinx.coroutines.awaitCancellation() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier.size(78.dp)
            ) {
                Box(Modifier.then(rememberPanelGlass(22.dp)), contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(id = R.drawable.breeze_emblem),
                        contentDescription = "Breeze",
                        colorFilter = if (colors.isDark) null else ColorFilter.tint(colors.textPrimary),
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = if (firstName.isNotEmpty()) uiText(R.string.ui_welcome_x1, firstName) else uiText(R.string.ui_welcome_to_breeze),
                color = colors.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = status,
                color = colors.textSecondary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(22.dp))

            Box(
                modifier = Modifier
                    .width(196.dp)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(colors.borderSubtle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            val base = when {
                                graphicsReady -> .94f
                                preview != null -> .67f + .09f * (preview?.ordinal ?: 0)
                                else -> .06f + .60f * preparationProgress()
                            }
                            scaleX = base + (1f - base) * finishProgress.value
                        }
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
    }
}

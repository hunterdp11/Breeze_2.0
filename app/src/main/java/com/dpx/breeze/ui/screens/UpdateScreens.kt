package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.uiText

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.data.AppUpdateState
import com.dpx.breeze.data.UpdateDownloadPhase
import com.dpx.breeze.ui.components.BreezeSwipeDownSheetHost
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
fun ForceUpdateScreen(viewModel: MainViewModel) {
    val update by viewModel.updateState.collectAsState()
    val forced by remember(viewModel) { derivedStateOf { update.isForced } }
    if (!forced) return
    BackHandler {}
    val colors = BreezeTheme.colors
    Surface(Modifier.fillMaxSize(), color = if (BreezeTheme.batterySaver) Color.Black else colors.scaffoldBg) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState(), 512.dp)
                .padding(horizontal = 24.dp, vertical = 28.dp)) {
                ReleaseContent(update, viewModel, required = true)
            }
        }
    }
}

@Composable
fun UpdateSheet(viewModel: MainViewModel) {
    val state by viewModel.updateState.collectAsState()
    val manual by viewModel.isUpdateCheckSheetOpen.collectAsState()
    val optional = state.isOptionalAvailable
    val dismiss = {
        viewModel.closeUpdateCheckSheet()
        if (optional) viewModel.dismissOptionalUpdate()
    }
    LaunchedEffect(manual, state.isForced) {
        if (manual && state.isForced) viewModel.closeUpdateCheckSheet()
    }
    if (state.isForced) return
    val colors = BreezeTheme.colors
    BreezeSwipeDownSheetHost(
        visible = manual || state.shouldShowOptionalSheet,
        onDismiss = dismiss,
        scrimAlpha = if (colors.isDark) 0.62f else 0.4f
    ) { gesture, _ ->
        Surface(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .widthIn(max = 560.dp).fillMaxWidth().then(gesture),
            color = colors.dialogBg,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            Column(Modifier.navigationBarsPadding().animateContentSize(tween(190))) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp)
                    .size(38.dp, 4.dp).background(colors.textTertiary.copy(alpha = 0.4f), CircleShape))
                Column(Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 22.dp, top = 4.dp, bottom = 18.dp)) {
                    if (optional) {
                        ReleaseContent(state, viewModel, required = false)
                        TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) {
                            Text(when (state.downloadPhase) {
                                UpdateDownloadPhase.DOWNLOADING -> uiText(R.string.ui_continue_in_background)
                                UpdateDownloadPhase.IDLE -> uiText(R.string.ui_not_now)
                                else -> uiText(R.string.ui_close)
                            }, color = colors.textSecondary)
                        }
                    } else {
                        CheckContent(state, viewModel::retryManualUpdateCheck, dismiss)
                    }
                }
            }
        }
    }
}

// A static record sleeve. Cache the grooves and label independently of download ticks.
@Composable
private fun ReleaseArtwork(version: String) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val ink = colors.textPrimary
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
        .background(colors.elevatedSurfaceBg)
        .drawWithCache {
            val wash = Brush.horizontalGradient(listOf(accent.copy(alpha = 0.06f), accent.copy(alpha = 0.17f)))
            val radius = minOf(size.width * 0.32f, size.height * 0.87f)
            val center = Offset(size.width - radius * 0.36f, size.height * 0.56f)
            val groove = Stroke(0.8.dp.toPx())
            val vinyl = Brush.sweepGradient(listOf(Color(0xFF191A20), Color(0xFF37383E),
                Color(0xFF14151A), Color(0xFF33343B), Color(0xFF191A20)), center)
            onDrawBehind {
                drawRect(wash)
                drawCircle(vinyl, radius, center)
                for (i in 9..21) drawCircle(Color.White.copy(alpha = if (i % 4 == 0) 0.16f else 0.07f),
                    radius * i / 22, center, style = groove)
                drawCircle(accent, radius * 0.35f, center)
                drawCircle(Color(0xFF17181D), radius * 0.065f, center)
            }
        }.heightIn(min = 126.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.fillMaxWidth(0.56f).padding(start = 18.dp, top = 18.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.breeze_emblem), null,
                    Modifier.size(22.dp), colorFilter = ColorFilter.tint(ink))
                Text("Breeze", Modifier.padding(start = 7.dp), color = ink, fontWeight = FontWeight.Bold,
                    fontSize = 18.sp, letterSpacing = (-0.4).sp)
            }
            Spacer(Modifier.height(20.dp))
            Text(uiText(R.string.ui_installed_version), fontSize = 12.sp, color = colors.textSecondary)
            Text(version, color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun UpdateTitle(title: String, description: String) {
    val colors = BreezeTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 18.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(title, Modifier.semantics { heading() }, color = colors.textPrimary, fontSize = 26.sp,
            lineHeight = 31.sp, letterSpacing = (-0.65).sp, fontWeight = FontWeight.Bold)
        Text(description, Modifier.padding(top = 6.dp), color = colors.textSecondary,
            fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun CheckContent(state: AppUpdateState, retry: () -> Unit, dismiss: () -> Unit) {
    ReleaseArtwork(state.currentVersion)
    when {
        state.isChecking || !state.checked -> {
            UpdateTitle(uiText(R.string.ui_checking_for_updates), uiText(R.string.ui_looking_for_a_newer_version_of_breeze))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = BreezeTheme.accentText,
                trackColor = BreezeTheme.colors.borderSubtle)
            Spacer(Modifier.height(16.dp))
        }
        state.lastCheckFailed -> {
            UpdateTitle(uiText(R.string.ui_couldn_t_check_for_updates), uiText(R.string.ui_check_your_connection_and_try_again))
            UpdateButton(uiText(R.string.ui_try_again_alt), Icons.Rounded.Refresh, retry)
            TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) {
                Text(uiText(R.string.ui_close), color = BreezeTheme.colors.textSecondary)
            }
        }
        else -> {
            UpdateTitle(uiText(R.string.ui_you_re_up_to_date), uiText(R.string.ui_you_ve_got_the_latest_version_of_breeze))
            UpdateButton(uiText(R.string.ui_done), Icons.Rounded.Check, dismiss)
        }
    }
}

@Composable
private fun ReleaseContent(state: AppUpdateState, viewModel: MainViewModel, required: Boolean) {
    val phase = state.downloadPhase
    val version = state.latestVersion?.takeIf { it.isNotBlank() }?.let { "Breeze $it" } ?: uiText(R.string.ui_the_latest_version)
    val hasLink = !state.downloadUrl.isNullOrBlank()
    ReleaseArtwork(state.currentVersion)
    UpdateTitle(
        if (required) uiText(R.string.ui_update_required) else uiText(R.string.ui_update_available),
        if (required) uiText(R.string.ui_install_x1_to_keep_listening, version) else uiText(R.string.ui_get_x1_now_or_update_later_in_settings, version)
    )
    state.releaseNotes?.takeIf { it.isNotBlank() }?.let { ReleaseNotes(it) }

    val message = when {
        phase == UpdateDownloadPhase.NEEDS_PERMISSION ->
            uiText(R.string.ui_allow_breeze_to_install_apps_in_android_settings_then_return)
        phase == UpdateDownloadPhase.FAILED && state.lastCheckFailed -> uiText(R.string.ui_couldn_t_check_for_updates)
        phase == UpdateDownloadPhase.FAILED && state.verificationFailed -> uiText(R.string.update_unverified)
        phase == UpdateDownloadPhase.FAILED -> uiText(R.string.ui_the_download_stopped_please_try_again)
        phase == UpdateDownloadPhase.READY_TO_INSTALL -> uiText(R.string.ui_download_complete_finish_installing_in_android)
        !hasLink -> uiText(R.string.ui_the_download_link_is_unavailable_check_again_in_a_moment)
        else -> null
    }
    if (message != null) {
        Text(message, Modifier.padding(bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = 14.sp, lineHeight = 20.sp, color = BreezeTheme.colors.textPrimary)
    }
    when {
        phase == UpdateDownloadPhase.DOWNLOADING -> DownloadProgress(state)
        phase == UpdateDownloadPhase.READY_TO_INSTALL ->
            UpdateButton(uiText(R.string.ui_install_update), Icons.Rounded.SystemUpdate, viewModel::retryPendingUpdateInstall)
        phase == UpdateDownloadPhase.NEEDS_PERMISSION ->
            UpdateButton(uiText(R.string.ui_open_settings), Icons.Rounded.Settings, viewModel::retryPendingUpdateInstall)
        state.isChecking -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = BreezeTheme.accentText)
        !hasLink -> UpdateButton(uiText(R.string.ui_check_again), Icons.Rounded.Refresh, viewModel::retryManualUpdateCheck)
        phase == UpdateDownloadPhase.FAILED ->
            UpdateButton(uiText(R.string.ui_retry_download), Icons.Rounded.Refresh, viewModel::startAppUpdate)
        else -> UpdateButton(uiText(R.string.ui_update_now), Icons.Rounded.Download, viewModel::startAppUpdate)
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    val colors = BreezeTheme.colors
    var expanded by rememberSaveable(notes) { mutableStateOf(false) }
    var overflow by remember(notes) { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().padding(bottom = 18.dp), shape = RoundedCornerShape(20.dp),
        color = colors.elevatedSurfaceBg) {
        Column(Modifier.padding(16.dp)) {
            Text(uiText(R.string.ui_what_s_new), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(notes, Modifier.padding(top = 8.dp), color = colors.textSecondary, fontSize = 14.sp,
                lineHeight = 21.sp, maxLines = if (expanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow })
            if (overflow || expanded) {
                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (expanded) uiText(R.string.ui_show_less) else uiText(R.string.ui_read_more), color = BreezeTheme.accentText)
                }
            }
        }
    }
}

@Composable
private fun UpdateButton(label: String, icon: ImageVector, action: () -> Unit) {
    val accent = BreezeTheme.palette.primary
    Button(onClick = action, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 10.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DownloadProgress(state: AppUpdateState) {
    val colors = BreezeTheme.colors
    val known = state.totalBytes > 0L
    val fraction = state.downloadProgress.coerceIn(0f, 1f)
    val received = state.downloadedBytes / 100_000L
    val total = state.totalBytes / 100_000L
    val size = remember(received, total, known) {
        fun mb(tenths: Long) = (tenths / 10).toString() + "." + (tenths % 10)
        if (known) mb(received) + (" " + uiText(R.string.ui_of) + " ") + mb(total) + " MB" else mb(received) + (" " + uiText(R.string.ui_mb_downloaded))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(uiText(R.string.ui_downloading), Modifier.weight(1f), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            if (known) Text((fraction * 100).toInt().toString() + "%", color = BreezeTheme.accentText,
                fontWeight = FontWeight.Bold)
        }
        val bar = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(7.dp).clip(CircleShape)
        if (known) {
            val fill = animateFloatAsState(fraction, tween(140), label = "download")
            LinearProgressIndicator(progress = { fill.value }, modifier = bar,
                color = BreezeTheme.accentText, trackColor = colors.borderSubtle)
        } else {
            LinearProgressIndicator(modifier = bar, color = BreezeTheme.accentText, trackColor = colors.borderSubtle)
        }
        Text(size, fontSize = 13.sp, color = colors.textSecondary)
    }
}

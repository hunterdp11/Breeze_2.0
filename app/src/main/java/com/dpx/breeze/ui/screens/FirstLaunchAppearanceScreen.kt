package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import android.app.ActivityManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.uiText

@Composable
internal fun FirstLaunchAppearanceScreen(
    previous: Boolean?, preparing: Boolean, onPrepareGlass: (Boolean) -> Unit,
    onBack: () -> Unit, onContinue: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val c = BreezeTheme.colors
    val saver = BreezeTheme.batterySaver
    var glass by rememberSaveable {
        val default = previous ?: run {
            val manager = context.getSystemService(ActivityManager::class.java)
            val memory = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
            manager?.isLowRamDevice != true && memory.totalMem > 4L * 1024 * 1024 * 1024
        }
        mutableStateOf(default && !saver)
    }
    BackHandler(enabled = !preparing, onBack = onBack)
    androidx.compose.runtime.LaunchedEffect(glass, preparing, saver) {
        if (!preparing && !saver) {
            kotlinx.coroutines.delay(355L)
            onPrepareGlass(glass)
        }
    }
    Box(Modifier.fillMaxSize().background(c.scaffoldBg), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, uiText(R.string.ui_back), tint = c.textPrimary)
                }
                Text(uiText(R.string.ui_appearance), color = c.textPrimary.copy(alpha = .76f),
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Column(Modifier.weight(1f).fillMaxWidth().breezeVerticalScroll(rememberScrollState(), 540.dp).padding(horizontal = 22.dp)
                .padding(vertical = 12.dp), verticalArrangement = Arrangement.Center) {
                Text(uiText(R.string.setup_style_title), color = c.textPrimary, fontSize = 30.sp,
                    lineHeight = 36.sp, letterSpacing = (-.7).sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(20.dp))
                DockPreview(glass)
                Spacer(Modifier.height(22.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StyleChoice(true, glass) { glass = true }
                    StyleChoice(false, !glass) { glass = false }
                }
                Text(uiText(R.string.setup_style_hint), Modifier.padding(top = 16.dp, start = 4.dp),
                    color = c.textPrimary.copy(alpha = .72f), fontSize = 13.sp, lineHeight = 19.sp)
            }
            SetupContinueButton(uiText(R.string.ui_continue)) { onContinue(glass) }
        }
    }
}

@Composable
private fun StyleChoice(glass: Boolean, selected: Boolean, choose: () -> Unit) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val shape = RoundedCornerShape(21.dp)
    val amount = if (selected) 1f else 0f
    Row(Modifier.fillMaxWidth().clip(shape)
        .background(lerp(c.cardBg, accent, .15f * amount))
        .border(1.dp, lerp(c.borderStrong, accent, amount), shape)
        .selectable(selected, role = Role.RadioButton, onClick = choose)
        .padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(uiText(if (glass) R.string.ui_glass_effects else R.string.setup_solid),
                color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(uiText(if (glass) R.string.setup_glass_body else R.string.setup_solid_body),
                Modifier.padding(top = 4.dp), color = c.textPrimary.copy(alpha = .8f),
                fontSize = 14.sp, lineHeight = 19.sp)
        }
        Box(Modifier.size(24.dp).background(if (selected) c.textPrimary else Color.Transparent, CircleShape)
            .border(1.dp, if (selected) c.textPrimary else c.textSecondary, CircleShape),
            contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = c.scaffoldBg)
        }
    }
}

// A static illustration keeps even the glass preview free of backdrop captures and blur.
@Composable
private fun DockPreview(glass: Boolean) {
    val accent = BreezeTheme.palette.primary
    val panel = RoundedCornerShape(26.dp)
    val surface = if (glass) Color.White.copy(alpha = .12f) else Color(0xFF19191F)
    val amount = if (glass) 1f else 0f
    Box(Modifier.fillMaxWidth().height(144.dp).clearAndSetSemantics { }.clip(panel)
        .background(Color(0xFF101016)).drawWithCache {
            val light = Brush.radialGradient(listOf(accent.copy(alpha = .88f), Color.Transparent),
                center = Offset(size.width * .28f, size.height * .84f), radius = size.height * 1.1f)
            val glow = Brush.radialGradient(listOf(accent.copy(alpha = .46f), Color.Transparent),
                center = Offset(size.width * .93f, 0f), radius = size.height)
            onDrawBehind { drawRect(light); drawRect(glow) }
        }.border(1.dp, Color.White.copy(alpha = .12f), panel).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 300.dp).fillMaxWidth().height(60.dp).clip(CircleShape)
            .background(surface)
            .border(1.dp, Color.White.copy(alpha = .12f + .26f * amount), CircleShape)
            .padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val icons = remember { listOf(Icons.Rounded.Home, Icons.Rounded.QueueMusic,
                Icons.Rounded.LibraryMusic, Icons.Rounded.Settings) }
            icons.forEachIndexed { index, icon ->
                val selection = if (index != 0) Modifier else Modifier
                    .background(Color.White.copy(alpha = .2f * amount), CircleShape)
                    .border(1.dp, lerp(accent, Color.White.copy(alpha = .6f), amount), CircleShape)
                Box(Modifier.weight(1f).fillMaxHeight().then(selection), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(22.dp), tint = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun FirstLaunchThemeScreen(
    preparing: Boolean, selected: String, onSelect: (String) -> Unit, onBack: () -> Unit, onContinue: () -> Unit
) {
    val c = BreezeTheme.colors
    BackHandler(enabled = !preparing, onBack = onBack)
    Column(Modifier.fillMaxSize().background(c.scaffoldBg).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, uiText(R.string.ui_back), tint = c.textPrimary)
            }
            Text(uiText(R.string.ui_theme), color = c.textPrimary.copy(alpha = .76f),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
        }
        PickerScroll(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center) {
            Text(uiText(R.string.ui_choose_how_breeze_looks), color = c.textPrimary,
                fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-.6).sp,
                fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(22.dp))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerRow(uiText(R.string.ui_light), uiText(R.string.ui_light_backgrounds_and_dark_text),
                    selected == "light", "light") { onSelect("light") }
                PickerRow(uiText(R.string.ui_dark), uiText(R.string.ui_dark_surfaces_with_softer_contrast),
                    selected == "dark", "dark") { onSelect("dark") }
                PickerRow("OLED", uiText(R.string.ui_true_black_backgrounds),
                    selected == "amoled", "amoled") { onSelect("amoled") }
            }
        }
        SetupContinueButton(uiText(R.string.ui_continue), onContinue)
    }
}

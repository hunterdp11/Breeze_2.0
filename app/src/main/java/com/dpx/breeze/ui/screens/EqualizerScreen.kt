package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.ui.components.PresetCurve
import com.dpx.breeze.ui.components.motionEnabled
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.dpx.breeze.audio.HeadsetProfile
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.audio.BreezeEqualizerEngine
import com.dpx.breeze.audio.EqualizerUiState
import com.dpx.breeze.ui.theme.BreezeTheme

private val presets = BreezeEqualizerEngine.PRESET_CURVES.keys.toList()
private val bassModes = listOf("natural", "pure", "subwoofer")
private val clarityModes = listOf("natural", "ozone", "xhifi")
private val frequencies = listOf("31 Hz", "63 Hz", "125 Hz", "250 Hz", "500 Hz", "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz")
private fun String.displayName() = removePrefix("Breeze ")

@Composable
fun EqualizerScreen(
    labEnabled: Boolean,
    openLab: () -> Unit,
    state: EqualizerUiState,
    deviceBands: Int,
    onSelectHeadset: (HeadsetProfile) -> Unit,
    onPreferDevice: (Boolean) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandGainChange: (bandIndex: Int, gainDb: Float) -> Unit,
    onResetBands: () -> Unit,
    onResetAll: () -> Unit,
    onPreampChange: (Float) -> Unit,
    onHeadroomChange: (Boolean) -> Unit,
    onBreezeBassChange: (Float) -> Unit,
    onBreezeBassModeSelect: (String) -> Unit,
    onBreezeBassFreqSelect: (Float) -> Unit,
    onBreezeClarityChange: (Float) -> Unit,
    onBreezeClarityModeSelect: (String) -> Unit,
    onLoudnessChange: (Float) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val colors = BreezeTheme.colors
    val ink = colors.textPrimary
    val accent = if (colors.isDark) Color(0xFFE7B289) else Color(0xFF894524)
    val panel = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
        .background(colors.cardBg, RoundedCornerShape(24.dp)).padding(20.dp)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }

    var showProfiles by rememberSaveable { mutableStateOf(false) }
    if (showProfiles) {
        HeadsetPicker(state.headset, accent, { showProfiles = false }) {
            onSelectHeadset(it)
            showProfiles = false
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(uiText(R.string.ui_reset_equalizer)) },
            text = { Text(uiText(R.string.ui_this_returns_the_headset_profile_bands_tone_controls_and_out)) },
            confirmButton = { TextButton(onClick = { onResetAll(); confirm = false }) { Text(uiText(R.string.ui_reset)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(uiText(R.string.ui_cancel)) } }
        )
    }
    Column(Modifier.fillMaxSize().background(colors.scaffoldBg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { GlassBackIcon() }
            Text(uiText(R.string.ui_equalizer), Modifier.weight(1f), color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            if (!labEnabled) TextButton(onClick = { confirm = true }) { Text(uiText(R.string.ui_reset), color = colors.textSecondary) }
        }
        BreezeLazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item("soundLab") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.cardBg)
                    .then(com.dpx.breeze.ui.components.rememberPanelGlass(24.dp))
                    .clickable(onClick = openLab).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Headphones, null, tint = accent)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("Sound Lab", color = ink, fontWeight = FontWeight.SemiBold)
                        Text(if (labEnabled) uiText(R.string.lab_active) else uiText(R.string.lab_try),
                            color = colors.textSecondary, fontSize = 13.sp)
                    }
                    Text("\u203a", color = accent, fontSize = 26.sp)
                }
            }
            if (labEnabled) return@BreezeLazyColumn
            item("profile") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)
                    .background(if (colors.isDark) Color(0xFF302A26) else Color(0xFFF4E8D9), RoundedCornerShape(28.dp))
                    .padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (state.enabled) uiText(R.string.ui_active_preset) else uiText(R.string.ui_equalizer_off),
                                color = accent, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                            Text(state.selectedPreset.displayName(), color = ink, fontSize = 28.sp,
                                lineHeight = 32.sp, letterSpacing = (-0.7).sp, fontWeight = FontWeight.SemiBold)
                        }
                        Switch(state.enabled, onToggleEnabled, Modifier.semantics { contentDescription = uiText(R.string.ui_equalizer) },
                            colors = SwitchDefaults.colors(checkedTrackColor = accent,
                                checkedThumbColor = if (colors.isDark) Color.Black else Color.White))
                    }
                    ToneCurve(state.effectiveGainsDb, state.selectedPreset, if (state.enabled) accent else colors.textSecondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (label in listOf("Bass", "Mids", "Treble")) {
                            Text(label, fontSize = 12.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
            item("presets") {
                Choices(presets, state.selectedPreset, true, onSelectPreset) { it.displayName() }
            }
            item("headset") {
                Column(panel) {
                    Row(Modifier.fillMaxWidth().clickable { showProfiles = true }.padding(bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, null, Modifier.size(42.dp)
                            .background(accent.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .padding(9.dp), tint = accent)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(uiText(R.string.ui_headset_preset), color = accent, fontSize = 11.sp,
                                letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                            Text(state.headset.label, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.Default.KeyboardArrowDown, null, tint = ink)
                    }
                    HorizontalDivider(color = colors.divider)
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(uiText(R.string.ui_use_device_eq), color = ink, fontWeight = FontWeight.Medium)
                            Text(when {
                                !state.enabled -> uiText(R.string.ui_equalizer_off_alt)
                                !state.preferDevice -> uiText(R.string.ui_breeze_10_band_eq)
                                deviceBands < 0 -> uiText(R.string.ui_waiting_for_playback)
                                deviceBands == 0 -> uiText(R.string.ui_device_eq_unavailable_using_breeze)
                                else -> uiText(R.string.ui_android_eq_with_x1_bands, deviceBands)
                            }, color = colors.textSecondary, fontSize = 13.sp)
                        }
                        Switch(state.preferDevice, onPreferDevice,
                            Modifier.semantics { contentDescription = uiText(R.string.ui_use_device_eq) },
                            colors = SwitchDefaults.colors(checkedTrackColor = accent,
                                checkedThumbColor = if (colors.isDark) Color.Black else Color.White))
                    }
                }
            }
            item("tone") {
                Column(panel) {
                    Text(uiText(R.string.ui_sound), color = ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    if (!state.enabled) Text(uiText(R.string.ui_choose_a_preset_to_start_listening), color = colors.textSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(16.dp))
                    Level(uiText(R.string.ui_bass), state.breezeBass, 0f..10f, state.enabled, onBreezeBassChange, false)
                    Level(uiText(R.string.ui_clarity), state.breezeClarity, 0f..10f, state.enabled, onBreezeClarityChange, false)
                    Level(uiText(R.string.ui_loudness), state.loudnessGainDb, 0f..12f, state.enabled, onLoudnessChange)
                    HorizontalDivider(color = colors.divider)
                    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(uiText(R.string.ui_fine_tuning), Modifier.weight(1f), color = ink, fontWeight = FontWeight.SemiBold)
                        Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            if (expanded) uiText(R.string.ui_collapse) else uiText(R.string.ui_expand), tint = ink)
                    }
                    if (!expanded) Text(uiText(R.string.ui_10_bands_tone_styles_and_output), fontSize = 13.sp, color = colors.textSecondary)
                }
            }
            if (expanded) {
                item("styles") {
                    Text(uiText(R.string.ui_bass_style), Modifier.padding(horizontal = 22.dp), color = ink, fontWeight = FontWeight.Medium)
                    Choices(bassModes, state.breezeBassMode, state.enabled, onBreezeBassModeSelect) {
                        when (it) { "pure" -> uiText(R.string.ui_focused); "subwoofer" -> uiText(R.string.ui_deep); else -> uiText(R.string.ui_natural) }
                    }
                    Text(uiText(R.string.ui_bass_frequency), Modifier.padding(horizontal = 22.dp), color = ink, fontWeight = FontWeight.Medium)
                    Choices(BreezeEqualizerEngine.BASS_FREQ_OPTIONS, state.breezeBassFreqHz, state.enabled,
                        onBreezeBassFreqSelect) { it.toInt().toString() + " Hz" }
                    Text(uiText(R.string.ui_clarity_style), Modifier.padding(horizontal = 22.dp), color = ink, fontWeight = FontWeight.Medium)
                    Choices(clarityModes, state.breezeClarityMode, state.enabled, onBreezeClarityModeSelect) {
                        when (it) { "ozone" -> uiText(R.string.ui_presence); "xhifi" -> uiText(R.string.ui_air); else -> uiText(R.string.ui_natural) }
                    }
                }
                item("bands") {
                    Column(panel) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(R.string.ui_10_band_curve), Modifier.weight(1f), color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = onResetBands) { Text(uiText(R.string.ui_flatten), color = ink) }
                        }
                        frequencies.forEachIndexed { i, label ->
                            Level(label, state.bandGainsDb[i], -15f..15f, state.enabled, { onBandGainChange(i, it) })
                        }
                    }
                }
                item("output") {
                    Column(panel) {
                        Level(uiText(R.string.ui_preamp), state.preampDb, -6f..6f, state.enabled, onPreampChange)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(uiText(R.string.ui_auto_headroom), Modifier.weight(1f), color = ink, fontWeight = FontWeight.Medium)
                            Switch(state.antiClippingEnabled, onHeadroomChange,
                                Modifier.semantics { contentDescription = uiText(R.string.ui_auto_headroom) }, enabled = state.enabled)
                        }
                        Text(uiText(R.string.ui_lowers_the_level_to_leave_room_for_boosted_bands_peak_limiti),
                            color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T : Any> Choices(options: List<T>, selected: T, enabled: Boolean, select: (T) -> Unit, label: (T) -> String) {
    val c = BreezeTheme.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options, key = { it }) { option ->
            FilterChip(selected = option == selected, onClick = { select(option) }, enabled = enabled,
                shape = RoundedCornerShape(50), border = null,
                colors = FilterChipDefaults.filterChipColors(containerColor = c.cardBg, labelColor = c.textPrimary,
                    selectedContainerColor = c.textPrimary, selectedLabelColor = c.scaffoldBg),
                label = { Text(label(option), Modifier.padding(vertical = 5.dp)) })
        }
    }
}

@Composable
private fun Level(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean,
    change: (Float) -> Unit, db: Boolean = true) {
    val c = BreezeTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(if (db) "$value dB" else "$value / 10", color = c.textSecondary, fontSize = 14.sp)
    }
    Slider(value, change, Modifier.semantics { contentDescription = label }, enabled = enabled, valueRange = range,
        colors = SliderDefaults.colors(thumbColor = c.textPrimary, activeTrackColor = c.textPrimary,
            inactiveTrackColor = c.textPrimary.copy(alpha = 0.12f)))
}

@Composable
private fun ToneCurve(gains: List<Float>, preset: String, tint: Color) {
    val enabled = motionEnabled()
    val blend = remember { Animatable(1f) }
    val curve = remember(gains.size) { PresetCurve(gains) }
    val manual = preset == "Custom" || !enabled
    if (manual) SideEffect { curve.retarget(gains, 1f) }
    var previousPreset by remember { mutableStateOf(preset) }
    LaunchedEffect(preset, enabled) {
        val changed = preset != previousPreset
        previousPreset = preset
        if (changed && !manual) {
            curve.retarget(gains, blend.value)
            blend.snapTo(0f)
            blend.animateTo(1f, tween(205))
        } else blend.snapTo(1f)
    }
    val path = remember { Path() }
    val fill = remember(tint) { Brush.verticalGradient(listOf(tint.copy(alpha = .24f), Color.Transparent)) }
    Canvas(Modifier.fillMaxWidth().height(112.dp).padding(vertical = 10.dp, horizontal = 4.dp)) {
        val step = size.width / gains.lastIndex
        val mid = size.height / 2
        val amount = if (manual) 1f else blend.value
        fun gain(i: Int) = if (amount == 1f) gains[i] else curve.value(i, amount)
        path.reset()
        var previous = mid
        for (i in gains.indices) {
            val x = step * i
            val y = mid - mid * gain(i) / 16f
            drawLine(tint.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            if (i == 0) path.moveTo(x, y)
            else path.cubicTo(x - step / 2, previous, x - step / 2, y, x, y)
            previous = y
        }
        drawLine(tint.copy(alpha = 0.22f), Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
        drawPath(path, tint, style = Stroke(2.dp.toPx()))
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        drawPath(path, fill)
        for (i in gains.indices) {
            drawCircle(tint, 3.dp.toPx(), Offset(i * step, mid - mid * gain(i) / 16f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeadsetPicker(
    selected: HeadsetProfile,
    accent: Color,
    dismiss: () -> Unit,
    choose: (HeadsetProfile) -> Unit
) {
    val colors = BreezeTheme.colors
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = colors.cardBg,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        BreezeLazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item {
                Text(uiText(R.string.ui_headset_presets), Modifier.padding(horizontal = 12.dp),
                    color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text(uiText(R.string.ui_choose_a_sound_to_layer_over_your_music_preset),
                    Modifier.padding(12.dp), color = colors.textSecondary, fontSize = 14.sp)
            }
            items(HeadsetProfile.entries, key = { it.name }) { profile ->
                val active = selected == profile
                Surface(color = if (active) accent.copy(alpha = 0.11f) else Color.Transparent,
                    shape = RoundedCornerShape(18.dp)) {
                    Row(Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton) { choose(profile) }
                        .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(profile.label, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            Text(profile.detail, fontSize = 13.sp, color = colors.textSecondary)
                        }
                        RadioButton(active, null, colors = RadioButtonDefaults.colors(
                            selectedColor = accent, unselectedColor = colors.textSecondary))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SoundLabPage(engine: BreezeEqualizerEngine, close: () -> Unit) {
    BackHandler(onBack = close)
    val profile by engine.lab.collectAsState()
    val rate by engine.labSampleRate.collectAsState()
    val colors = BreezeTheme.colors
    val accent = if (colors.isDark) Color(0xFFE7B289) else Color(0xFF894524)
    val ink = colors.textPrimary
    Column(Modifier.fillMaxSize().background(colors.scaffoldBg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = close) { GlassBackIcon() }
            Text("Sound Lab", Modifier.weight(1f), color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { engine.setLab(com.dpx.breeze.audio.SoundLabSettings(enabled = profile.enabled)) }) {
                Text(uiText(R.string.ui_reset), color = colors.textSecondary)
            }
        }
        BreezeLazyColumn(contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(if (colors.isDark) Color(0xFF302A26) else Color(0xFFF4E8D9), RoundedCornerShape(28.dp))
                    .then(com.dpx.breeze.ui.components.rememberPanelGlass(28.dp)).padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(uiText(if (profile.enabled) R.string.ui_on else R.string.ui_off),
                                color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(uiText(R.string.ui_natural), color = ink, fontWeight = FontWeight.SemiBold, fontSize = 26.sp)
                        }
                        Switch(profile.enabled, { engine.setLab(profile.copy(enabled = it)) },
                            Modifier.semantics { contentDescription = "Sound Lab" },
                            colors = SwitchDefaults.colors(checkedTrackColor = accent,
                                checkedThumbColor = if (colors.isDark) Color.Black else Color.White))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(uiText(R.string.lab_compare), color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    val status = if (profile.enabled && rate > 0) uiText(R.string.lab_rate, rate)
                        else uiText(R.string.lab_ready)
                    Text(status, Modifier.padding(top = 12.dp), color = accent, fontSize = 13.sp)
                }
            }
            item {
                Column(Modifier.fillMaxWidth().background(colors.cardBg, RoundedCornerShape(24.dp)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabControl(uiText(R.string.ui_bass_frequency), profile.bassHz, 30f..100f, accent, true) {
                        engine.setLab(profile.copy(bassHz = it))
                    }
                    LabControl(uiText(R.string.ui_bass), profile.bass, 1f..4f, accent) {
                        engine.setLab(profile.copy(bass = it))
                    }
                    LabControl(uiText(R.string.ui_clarity), profile.clarity, 1f..2.5f, accent) {
                        engine.setLab(profile.copy(clarity = it))
                    }
                }
            }
            item {
                Text(uiText(R.string.lab_hint), Modifier.padding(horizontal = 8.dp),
                    color = colors.textSecondary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}

@Composable
private fun LabControl(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    accent: Color, frequency: Boolean = false, change: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = BreezeTheme.colors.textPrimary, fontWeight = FontWeight.Medium)
            Text(if (frequency) value.toInt().toString() + " Hz" else "%.1f\u00d7".format(value),
                color = accent, fontWeight = FontWeight.SemiBold)
        }
        Slider(value, change, Modifier.semantics { contentDescription = label }, valueRange = range,
            steps = ((range.endInclusive - range.start) * (if (frequency) 1 else 10)).toInt() - 1,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                inactiveTrackColor = accent.copy(alpha = 0.18f), activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent))
    }
}

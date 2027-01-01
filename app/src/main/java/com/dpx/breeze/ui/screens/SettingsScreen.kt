package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.TabPass

import com.dpx.breeze.ui.components.glassAccentsEnabled
import com.dpx.breeze.ui.components.GlassIconButton
import com.dpx.breeze.ui.components.GlassSwitch

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.ui.components.elasticFeedback
import androidx.compose.foundation.LocalIndication
import com.dpx.breeze.ui.components.touchAction
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel
import com.dpx.breeze.AppLanguage
import com.dpx.breeze.data.MusicLanguage

import com.dpx.breeze.data.UpdateDownloadPhase
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.layout.ContentScale
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.data.TrackMetadata
import coil.compose.AsyncImage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.R
import com.dpx.breeze.ui.components.AccountCloudCard
import com.dpx.breeze.ui.components.BreezeDetailStack
import com.dpx.breeze.ui.components.BreezeSwipeDownSheetHost
import com.dpx.breeze.ui.components.DeleteAccountConfirmDialog
import com.dpx.breeze.ui.components.SignOutConfirmDialog
import com.dpx.breeze.ui.components.findComponentActivity
import com.dpx.breeze.ui.theme.BreezeAccentPalettes
import com.dpx.breeze.ui.theme.BreezeTheme
import com.dpx.breeze.ui.components.rememberPanelGlass
import com.dpx.breeze.ui.components.rememberControlGlass

private enum class SettingsSubMenu {
    LANGUAGE,
    MUSIC_LANGUAGE,
    APPEARANCE,
    ACCENT,
    QUALITY
}

private data class ThemeModeOption(
    val id: String,
    val label: String,
    val description: String,
    val icon: ImageVector
)

private data class QualityOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val bitrate: String,
    val icon: ImageVector
)

private val themeModeOptions = listOf(
    ThemeModeOption("system", "Auto", "Match system display settings", Icons.Rounded.BrightnessAuto),
    ThemeModeOption("light", "Light", "Light backgrounds and dark text", Icons.Rounded.LightMode),
    ThemeModeOption("dark", "Dark", "Dark surfaces with softer contrast", Icons.Rounded.DarkMode),
    ThemeModeOption("amoled", "OLED", "True black backgrounds", Icons.Rounded.Contrast)
)

private val qualityOptions = listOf(
    QualityOption("High", "High Fidelity", "Prioritize audio quality", "320 kbps", Icons.Rounded.HighQuality),
    QualityOption("Medium", "Balanced", "Balance quality and data use", "160 kbps", Icons.Rounded.Tune),
    QualityOption("Low", "Data Saver", "Use less mobile data", "96 kbps", Icons.Rounded.Speed)
)

@Composable
internal fun SettingsScreen(
    startupPass: androidx.compose.runtime.State<TabPass>?,
    viewModel: MainViewModel,
    onEditTaste: (() -> Unit)? = null
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val accentId by viewModel.accentId.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val glassEnabled = BreezeTheme.glassEnabled
    val batterySaver by viewModel.batterySaver.collectAsState()
    val lyricsEnabled by viewModel.lyricsEnabled.collectAsState()
    val currentMedia by viewModel.currentMediaItem.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()
    val lastSyncedAt by viewModel.lastSyncedAt.collectAsState()

    val context = LocalContext.current
    val musicLanguage by viewModel.musicLanguage.collectAsState()
    val selectedLanguage = remember(context) { AppLanguage.selected(context) }
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val hasMiniPlayer by remember { derivedStateOf { currentMedia != null } }
    val bottomPad = if (hasMiniPlayer) 168.dp else 96.dp
    val sheetBottomPad = if (hasMiniPlayer) 156.dp else 94.dp

    var activeSubMenu by remember { mutableStateOf<SettingsSubMenu?>(null) }
    var renderedSubMenu by remember { mutableStateOf<SettingsSubMenu?>(null) }
    if (activeSubMenu != null) renderedSubMenu = activeSubMenu
    var showBackup by rememberSaveable { mutableStateOf(false) }
    var editTaste by remember { mutableStateOf(false) }
    var showDeveloperPage by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val activeThemeOption = remember(themeMode) {
        themeModeOptions.firstOrNull { it.id == themeMode } ?: themeModeOptions[2]
    }
    val activeQualityOption = remember(audioQuality) {
        qualityOptions.firstOrNull { it.id == audioQuality } ?: qualityOptions[0]
    }

    BackHandler(enabled = showDeveloperPage || activeSubMenu != null) {
        when {
            activeSubMenu != null -> activeSubMenu = null
            showDeveloperPage -> showDeveloperPage = false
        }
    }

    if (showBackup) BackupDialog(viewModel) { showBackup = false }
    if (editTaste && onEditTaste == null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { editTaste = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false, decorFitsSystemWindows = false
            )
        ) {
            MusicTasteScreen(
                initial = remember(viewModel) { viewModel.musicTaste() },
                loadPortraits = viewModel::loadPreferencePortraits,
                search = viewModel::searchFavoriteArtists,
                onBack = { editTaste = false },
                onSave = { viewModel.saveMusicTaste(it); editTaste = false }
            )
        }
    }

    BreezeDetailStack(
        showDetail = showDeveloperPage,
        onSwipeBack = { showDeveloperPage = false },
        detailContent = {
            DeveloperProfileScreen(
                bottomContentPadding = bottomPad,
                onBack = { showDeveloperPage = false }
            )
        },
        baseContent = {
            Box(Modifier.fillMaxSize().background(colors.scaffoldBg)) {
                BreezeLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    maxContentWidth = 640.dp,
                    underStatusBar = true,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = bottomPad)
                ) {
                    item(key = "settings_header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                uiText(R.string.ui_settings), modifier = Modifier.weight(1f), color = colors.textPrimary,
                                fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp
                            )
                            Box(
                                Modifier.size(39.dp).then(rememberControlGlass()),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painterResource(R.drawable.breeze_emblem), contentDescription = null,
                                    modifier = Modifier.size(25.dp), colorFilter = ColorFilter.tint(BreezeTheme.accentText)
                                )
                            }
                        }
                    }
                    val pass = startupPass?.value ?: TabPass.COMPLETE
                    if (pass < TabPass.FEATURE) return@BreezeLazyColumn
                    item(key = "settings_account") {
                        AccountCloudCard(
                            userProfile = userProfile,
                            isAuthBusy = isAuthBusy,
                            isSyncing = isSyncing,
                            lastSyncedAt = lastSyncedAt,
                            onSignInClick = {
                                context.findComponentActivity()?.let { activity ->
                                    viewModel.signInWithGoogle(activity)
                                }
                            },
                            onSyncNowClick = { viewModel.syncCloudNow() },
                            onSignOutClick = { showSignOutDialog = true },
                            onDeleteAccountClick = { showDeleteAccountDialog = true }
                        )
                    }

                    if (pass < TabPass.CONTROLS) return@BreezeLazyColumn
                    item(key = "settings_appearance") {
                        SettingsGroup(uiText(R.string.ui_appearance_alt)) {
                            PreferenceRow(
                                icon = activeThemeOption.icon,
                                title = uiText(R.string.ui_theme),
                                inlineValue = true,
                                description = uiLabel(activeThemeOption.label),
                                onClick = { activeSubMenu = SettingsSubMenu.APPEARANCE }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.Palette,
                                title = uiText(R.string.ui_accent_colour),
                                inlineValue = true,
                                description = palette.name,
                                swatch = remember(palette) { palette.gradient },
                                onClick = { activeSubMenu = SettingsSubMenu.ACCENT }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.BlurOn,
                                title = uiText(R.string.ui_glass_effects),
                                description = if (batterySaver) uiText(R.string.ui_paused_in_battery_saver)
                                    else uiText(R.string.ui_use_translucent_controls_and_reflections_across_breeze),
                                checked = glassEnabled && !batterySaver,
                                enabled = !batterySaver,
                                onClick = { viewModel.setGlassEnabled(!glassEnabled) }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.BatterySaver,
                                title = uiText(R.string.ui_battery_saver),
                                description = if (batterySaver) {
                                    uiText(R.string.ui_black_theme_active_lyrics_effects_and_live_rooms_are_off)
                                } else {
                                    uiText(R.string.ui_use_a_black_theme_pause_lyrics_and_effects_and_leave_any_liv)
                                },
                                checked = batterySaver,
                                onClick = { viewModel.setBatterySaver(!batterySaver) }
                            )
                        }
                    }
                    if (pass < TabPass.COMPLETE) return@BreezeLazyColumn
                    item(key = "settings_languages") {
                        SettingsGroup(uiText(R.string.settings_languages)) {
                            PreferenceRow(
                                icon = Icons.Rounded.Language,
                                title = uiText(R.string.ui_app_language),
                                inlineValue = true,
                                description = AppLanguage.name(selectedLanguage),
                                onClick = { activeSubMenu = SettingsSubMenu.LANGUAGE }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = uiText(R.string.music_language),
                                inlineValue = true,
                                description = musicLanguage.nativeName.ifBlank { uiText(R.string.personalized) },
                                onClick = { activeSubMenu = SettingsSubMenu.MUSIC_LANGUAGE }
                            )
                        }
                    }
                    item(key = "settings_audio") {
                        val equalizerState by viewModel.equalizerState.collectAsState()
                        val lab by viewModel.equalizerEngine.lab.collectAsState()
                        val preset by remember {
                            derivedStateOf {
                                when {
                                    lab.enabled -> "Sound Lab"
                                    equalizerState.enabled -> equalizerState.selectedPreset
                                    else -> uiText(R.string.ui_off)
                                }
                            }
                        }
                        SettingsGroup(uiText(R.string.ui_playback)) {
                            PreferenceRow(
                                icon = Icons.Rounded.Tune,
                                title = uiText(R.string.ui_music_preferences),
                                description = uiText(R.string.ui_favorite_genres_and_artists),
                                onClick = { if (onEditTaste != null) onEditTaste() else editTaste = true }
                            )
                            PreferenceDivider()
                            HiddenTracksPreference(viewModel)
                            PreferenceDivider()
                            PreferenceRow(
                                icon = activeQualityOption.icon,
                                title = uiText(R.string.ui_stream_quality),
                                inlineValue = true,
                                description = uiLabel(activeQualityOption.title) + "  \u00b7  " + activeQualityOption.bitrate,
                                onClick = { activeSubMenu = SettingsSubMenu.QUALITY }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = uiText(R.string.ui_equalizer),
                                inlineValue = true,
                                description = preset,
                                onClick = { viewModel.openEqualizer() }
                            )
                            PreferenceDivider()
                            PreferenceRow(
                                icon = Icons.Rounded.Lyrics,
                                title = uiText(R.string.ui_lyrics),
                                description = if (batterySaver) uiText(R.string.ui_paused_in_battery_saver) else uiText(R.string.ui_show_synced_lyrics_and_word_highlights),
                                checked = lyricsEnabled && !batterySaver,
                                enabled = !batterySaver,
                                onClick = { viewModel.setLyricsEnabled(!lyricsEnabled) }
                            )
                        }
                    }
                    item(key = "settings_backup") {
                        SettingsGroup(uiText(R.string.ui_your_data)) {
                            PreferenceRow(
                                icon = Icons.Rounded.Backup,
                                title = uiText(R.string.ui_backup_restore),
                                description = uiText(R.string.ui_save_or_restore_a_local_json_file),
                                onClick = { showBackup = true }
                            )
                        }
                    }
                    item(key = "settings_about") {
                        SettingsGroup(uiText(R.string.ui_about)) {
                            PreferenceRow(
                                leading = { DeveloperPortrait(32.dp) },
                                title = uiText(R.string.ui_developer),
                                description = "DpXarma, creator of Breeze",
                                onClick = { showDeveloperPage = true }
                            )
                            if (viewModel.officialUpdatesEnabled) {
                                PreferenceDivider()
                                UpdatePreference(viewModel)
                            }
                        }
                    }
                }

                SettingsSubMenuOverlay(
                    visible = activeSubMenu != null,
                    title = when (renderedSubMenu) {
                        SettingsSubMenu.LANGUAGE -> uiText(R.string.ui_app_language)
                        SettingsSubMenu.MUSIC_LANGUAGE -> uiText(R.string.music_language)
                        SettingsSubMenu.APPEARANCE -> uiText(R.string.ui_theme)
                        SettingsSubMenu.ACCENT -> uiText(R.string.ui_accent_colour)
                        SettingsSubMenu.QUALITY -> uiText(R.string.ui_stream_quality)
                        null -> ""
                    },
                    subtitle = when (renderedSubMenu) {
                        SettingsSubMenu.LANGUAGE -> uiText(R.string.ui_choose_a_language)
                        SettingsSubMenu.MUSIC_LANGUAGE -> uiText(R.string.music_language_hint)
                        SettingsSubMenu.APPEARANCE -> uiText(R.string.ui_choose_how_breeze_looks)
                        SettingsSubMenu.ACCENT -> uiText(R.string.ui_personalize_highlights_across_breeze)
                        SettingsSubMenu.QUALITY -> uiText(R.string.ui_choose_your_preferred_audio_quality)
                        null -> ""
                    },
                    headerIcon = when (renderedSubMenu) {
                        SettingsSubMenu.LANGUAGE -> Icons.Rounded.Language
                        SettingsSubMenu.MUSIC_LANGUAGE -> Icons.Rounded.GraphicEq
                        SettingsSubMenu.APPEARANCE -> activeThemeOption.icon
                        SettingsSubMenu.ACCENT -> Icons.Rounded.Palette
                        SettingsSubMenu.QUALITY -> activeQualityOption.icon
                        null -> Icons.Rounded.Palette
                    },
                    picker = renderedSubMenu != SettingsSubMenu.QUALITY,
                    bottomPadding = sheetBottomPad,
                    onDismiss = { activeSubMenu = null }
                ) {
                    when (renderedSubMenu) {
                        SettingsSubMenu.MUSIC_LANGUAGE -> {
                            Column(Modifier.selectableGroup()) {
                                MusicLanguage.entries.forEach { choice ->
                                    PickerRow(
                                        title = choice.nativeName.ifBlank { uiText(R.string.personalized) },
                                        detail = if (choice == MusicLanguage.PERSONAL) uiText(R.string.personalized_hint) else choice.english,
                                        selected = choice == musicLanguage
                                    ) {
                                        activeSubMenu = null
                                        if (choice != musicLanguage) viewModel.requestLanguageSwitch(choice.code, music = true)
                                    }
                                    if (choice == MusicLanguage.PERSONAL) PickerDivider()
                                }
                            }
                        }
                        SettingsSubMenu.LANGUAGE -> {
                            Column(Modifier.selectableGroup()) {
                                AppLanguage.tags.forEach { tag ->
                                    val detail = when (tag) {
                                        "" -> uiText(R.string.ui_use_the_device_language)
                                        "brx" -> "Bodo"
                                        else -> remember(tag) {
                                            java.util.Locale.forLanguageTag(tag).getDisplayLanguage(java.util.Locale.ENGLISH)
                                        }
                                    }
                                    PickerRow(AppLanguage.name(tag), detail, tag == selectedLanguage) {
                                        activeSubMenu = null
                                        if (selectedLanguage != tag) viewModel.requestLanguageSwitch(tag, music = false)
                                    }
                                    if (tag.isEmpty()) PickerDivider()
                                }
                            }
                        }
                        SettingsSubMenu.APPEARANCE -> {
                            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                themeModeOptions.forEach { option ->
                                    PickerRow(uiLabel(option.label), uiLabel(option.description),
                                        option.id == themeMode, option.id) {
                                        viewModel.setThemeMode(option.id)
                                        activeSubMenu = null
                                    }
                                }
                            }
                        }
                        SettingsSubMenu.ACCENT -> {
                            AccentChoices(BreezeAccentPalettes.byId(accentId).id) { viewModel.setAccentId(it) }
                        }

                        SettingsSubMenu.QUALITY -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                qualityOptions.forEach { option ->
                                    val selected = option.id == audioQuality
                                    SettingsSheetSelectableRow(
                                        icon = option.icon,
                                        title = uiLabel(option.title),
                                        subtitle = uiLabel(option.subtitle),
                                        badgeText = option.bitrate,
                                        selected = selected,
                                        onClick = {
                                            viewModel.setAudioQuality(option.id)
                                            activeSubMenu = null
                                        }
                                    )
                                }
                            }
                        }

                        null -> Unit
                    }
                }
            }
        }
    )

    if (showSignOutDialog) {
        SignOutConfirmDialog(
            isBusy = isAuthBusy,
            onDismiss = { showSignOutDialog = false },
            onConfirm = {
                showSignOutDialog = false
                viewModel.signOut()
            }
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            email = userProfile?.email.orEmpty(),
            isBusy = isAuthBusy,
            onDismiss = { showDeleteAccountDialog = false },
            onConfirm = {
                context.findComponentActivity()?.let { activity ->
                    viewModel.deleteAccount(activity) {
                        showDeleteAccountDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = BreezeTheme.colors
    Text(
        title, modifier = Modifier.padding(start = 4.dp, top = 21.dp, bottom = 9.dp),
        color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    )
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.cardBg,
        border = BorderStroke(1.dp, colors.borderSubtle)
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), content = content)
    }
}

@Composable
private fun PreferenceDivider() {
    HorizontalDivider(Modifier.padding(start = 62.dp, end = 14.dp), color = BreezeTheme.colors.divider)
}

// Measure each label once. Long translations and larger font sizes can use a second line.
@Composable
private fun PreferenceLabels(title: String, description: String, inline: Boolean, enabled: Boolean, modifier: Modifier) {
    val colors = BreezeTheme.colors
    Layout(
        modifier = modifier,
        content = {
            Text(
                title, color = if (enabled) colors.textPrimary else colors.textTertiary,
                fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp
            )
            val glass = inline && BreezeTheme.glassEnabled
            Text(
                description, color = if (glass) colors.textPrimary else colors.textSecondary,
                fontSize = 13.sp, lineHeight = 18.sp,
                modifier = if (glass) rememberControlGlass().padding(horizontal = 12.dp, vertical = 5.dp)
                    else Modifier
            )
        }
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val label = children[0].measure(loose)
        val value = children[1].measure(loose)
        val width = constraints.maxWidth
        val together = inline && label.width + value.width + 12.dp.roundToPx() <= width
        val height = if (together) maxOf(label.height, value.height)
            else label.height + 2.dp.roundToPx() + value.height
        layout(width, height) {
            label.placeRelative(0, if (together) (height - label.height) / 2 else 0)
            value.placeRelative(if (together) width - value.width else 0,
                if (together) (height - value.height) / 2 else height - value.height)
        }
    }
}
@Composable
private fun HiddenTracksPreference(viewModel: MainViewModel) {
    val ids by viewModel.notInterestedIds.collectAsState()
    var open by remember { mutableStateOf(false) }
    PreferenceRow(
        icon = Icons.Rounded.VisibilityOff,
        title = uiText(R.string.ui_not_interested),
        description = uiText(R.string.ui_restore_hidden_tracks_x1, ids.size.toString()),
        enabled = ids.isNotEmpty(),
        onClick = { open = true }
    )
    if (!open || ids.isEmpty()) return
    val colors = BreezeTheme.colors
    val newest = remember(ids) { ids.toList().asReversed() }
    val details by produceState(initialValue = emptyMap<String, com.dpx.breeze.data.MediaItem>(), ids) {
        value = viewModel.hiddenTrackDetails(ids)
    }
    var selected by remember(ids) { mutableStateOf(emptySet<String>()) }
    val all = selected.size == ids.size
    androidx.compose.ui.window.Dialog(onDismissRequest = { open = false }) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialogBg) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(uiText(R.string.ui_not_interested), Modifier.padding(horizontal = 6.dp),
                    color = colors.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(uiText(R.string.ui_x1_selected, selected.size.toString()),
                        Modifier.weight(1f).padding(start = 6.dp), fontSize = 13.sp, color = colors.textSecondary)
                    TextButton(onClick = { selected = if (all) emptySet() else ids }) {
                        Text(uiText(if (all) R.string.ui_deselect_all else R.string.ui_select_all),
                            color = BreezeTheme.accentText)
                    }
                }
                BreezeLazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 390.dp)) {
                    items(newest, key = { it }) { id ->
                        val track = details[id]
                        val checked = id in selected
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .toggleable(checked, role = Role.Checkbox) {
                                selected = if (it) selected + id else selected - id
                            }.padding(horizontal = 6.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val image = track?.artUri ?: if (TrackMetadata.isValidVideoId(id))
                                "https://i.ytimg.com/vi/$id/mqdefault.jpg" else null
                            AsyncImage(rememberBreezeImageRequest(image, 144), null,
                                Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)).background(colors.cardBg),
                                contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(track?.title ?: id, color = colors.textPrimary, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (track != null) Text(track.artist, color = colors.textSecondary,
                                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(
                                checkedColor = BreezeTheme.palette.primary, uncheckedColor = colors.textSecondary))
                        }
                    }
                }
                Button(onClick = {
                    open = false
                    viewModel.restoreNotInterested(selected)
                }, enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.textPrimary,
                        contentColor = colors.dialogBg)) {
                    Text(uiText(R.string.ui_restore_hidden_tracks_x1, selected.size.toString()))
                }
                TextButton(onClick = { open = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(uiText(R.string.ui_cancel), color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun UpdatePreference(viewModel: MainViewModel) {
    val update by viewModel.updateState.collectAsState()
    val summary by remember(viewModel) {
        derivedStateOf {
            val action = when {
                update.isOptionalAvailable -> when (update.downloadPhase) {
                    UpdateDownloadPhase.DOWNLOADING -> uiText(R.string.ui_downloading_update)
                    UpdateDownloadPhase.READY_TO_INSTALL -> uiText(R.string.ui_ready_to_install)
                    UpdateDownloadPhase.NEEDS_PERMISSION -> uiText(R.string.ui_allow_installation)
                    UpdateDownloadPhase.FAILED -> uiText(R.string.ui_retry_download)
                    UpdateDownloadPhase.IDLE -> update.latestVersion?.let { uiText(R.string.ui_update_to_x1, it) } ?: uiText(R.string.ui_update_available)
                }
                update.isChecking -> uiText(R.string.ui_checking_for_updates)
                update.lastCheckFailed -> uiText(R.string.ui_check_again)
                update.checked -> uiText(R.string.ui_up_to_date)
                else -> uiText(R.string.ui_check_for_updates)
            }
            (uiText(R.string.ui_version) + " ") + update.currentVersion + "  \u00b7  " + action
        }
    }
    PreferenceRow(
        icon = Icons.Rounded.SystemUpdate,
        title = uiText(R.string.ui_app_updates),
        description = summary,
        onClick = viewModel::openUpdateCheckSheet
    )
}

@Composable
private fun PreferenceRow(
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    title: String,
    description: String,
    inlineValue: Boolean = false,
    swatch: Brush? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val source = remember { MutableInteractionSource() }
    val activate = touchAction(onClick)
    val action = if (checked == null) {
        Modifier.clickable(interactionSource = source, indication = LocalIndication.current,
            enabled = enabled, onClick = activate)
    } else {
        Modifier.toggleable(value = checked, interactionSource = source, indication = LocalIndication.current,
            enabled = enabled, role = Role.Switch) { activate() }
    }
    Row(
        Modifier.fillMaxWidth().then(action).heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).elasticFeedback(source).background(
                if (enabled) BreezeTheme.palette.primary.copy(alpha = if (colors.isDark) 0.14f else 0.09f)
                else colors.chipIdleBg, RoundedCornerShape(12.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            when {
                leading != null -> leading()
                swatch != null -> Box(Modifier.size(21.dp).background(swatch, CircleShape))
                icon != null -> Icon(icon, null, Modifier.size(19.dp),
                    tint = if (enabled) BreezeTheme.accentText else colors.textTertiary)
            }
        }
        PreferenceLabels(
            title, description, inlineValue, enabled,
            Modifier.weight(1f).padding(start = 12.dp, end = if (checked == null) 6.dp else 12.dp)
        )
        if (checked != null) {
            if (enabled && glassAccentsEnabled()) GlassSwitch(checked) else Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = BreezeTheme.palette.primary,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = colors.elevatedSurfaceBg,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedBorderColor = colors.borderStrong
                )
            )
        } else {
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
        }
    }
}

@Composable
private fun PickerDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        color = BreezeTheme.colors.divider, thickness = .5.dp)
}

@Composable
private fun SettingsSubMenuOverlay(
    picker: Boolean,
    visible: Boolean,
    title: String,
    subtitle: String,
    headerIcon: ImageVector,
    bottomPadding: Dp,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = BreezeTheme.colors

    BreezeSwipeDownSheetHost(
        visible = visible,
        scrimAlpha = if (colors.isDark) 0.64f else 0.42f,
        revealHeader = true,
        onDismiss = onDismiss
    ) { sheetGestureModifier, headerReveal ->
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(sheetGestureModifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, if (picker) colors.borderSubtle else colors.borderStrong)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = bottomPadding)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.textTertiary.copy(alpha = 0.45f))
                )

                if (picker) {
                    Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 540.dp)
                        .fillMaxWidth().then(headerReveal).padding(start = 24.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(title, color = colors.textPrimary, fontSize = 21.sp, lineHeight = 26.sp,
                                letterSpacing = (-.4).sp, fontWeight = FontWeight.SemiBold)
                            Text(subtitle, Modifier.padding(top = 3.dp), color = colors.textSecondary,
                                fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        GlassIconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, uiText(R.string.ui_close), Modifier.size(19.dp),
                                tint = colors.textPrimary)
                        }
                    }
                    HorizontalDivider(color = colors.divider, thickness = .5.dp)
                    PickerScroll(Modifier.fillMaxWidth().heightIn(max = 438.dp), content = content)
                } else {
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(headerReveal)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(38.dp).background(BreezeTheme.palette.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(headerIcon, null, Modifier.size(20.dp), tint = BreezeTheme.accentText)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            )
                            Text(
                                text = subtitle,
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = colors.divider, thickness = 0.8.dp)
                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 390.dp)
                            .breezeVerticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSheetSelectableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    badgeText: String? = null,
    swatch: Brush? = null,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val selection = if (selected) rememberPanelGlass(16.dp) else Modifier
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(selection)
            .selectable(selected = selected, role = Role.RadioButton, onClick = if (selected) onClick else touchAction(onClick))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (swatch == null) {
            Icon(icon, null, Modifier.size(24.dp), tint = colors.textPrimary)
        } else {
            Box(Modifier.size(21.dp).background(swatch, CircleShape))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (badgeText == null) subtitle else "$badgeText  \u00b7  $subtitle",
                color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp
            )
        }
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = BreezeTheme.accentText)
        }
    }
}

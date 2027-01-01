package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.uiText

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.MainViewModel.PlaylistImportStatus
import com.dpx.breeze.data.ImportedPlaylistPreview
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.ui.components.ClearFocusOnImeDismiss
import com.dpx.breeze.ui.components.formatCompactDuration
import com.dpx.breeze.ui.components.formatSmartDuration
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
fun ImportPlaylistScreen(
    state: MainViewModel.PlaylistImportUiState,
    hasMiniPlayer: Boolean,
    onInputChange: (String) -> Unit,
    onFetch: (String) -> Unit,
    onReset: () -> Unit,
    onConfirmImport: (customName: String, selectedTracks: List<MediaItem>) -> Unit,
    onClose: () -> Unit
) {
    val colors = BreezeTheme.colors
    val focus = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current
    val bottomPad = if (hasMiniPlayer) 96.dp else 20.dp
    ClearFocusOnImeDismiss()

    Column(
        Modifier.fillMaxSize().background(colors.scaffoldBg)
            .systemBarsPadding().imePadding()
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp)) {
            IconButton(
                onClick = {
                    focus.clearFocus()
                    onClose()
                },
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
            ) {
                GlassBackIcon()
            }
            if (state.status != PlaylistImportStatus.IDLE) {
                Text(
                    uiText(R.string.ui_import_playlist), color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp, modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        AnimatedContent(
            targetState = state.status,
            contentKey = { stage ->
                when (stage) {
                    PlaylistImportStatus.IMPORTING, PlaylistImportStatus.SUCCESS -> PlaylistImportStatus.PREVIEW
                    else -> stage
                }
            },
            transitionSpec = { fadeIn(tween(210)) togetherWith fadeOut(tween(140)) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "import_playlist_stage"
        ) { stage ->
            when (stage) {
                PlaylistImportStatus.IDLE -> ImportLink(
                    input = state.inputUrl,
                    bottomPad = bottomPad,
                    onChange = onInputChange,
                    onPaste = {
                        clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(onInputChange)
                    },
                    onSubmit = {
                        focus.clearFocus()
                        onFetch(state.inputUrl)
                    }
                )
                PlaylistImportStatus.ERROR, PlaylistImportStatus.FETCHING -> ImportStatus(
                    state, stage == PlaylistImportStatus.ERROR, bottomPad,
                    onRetry = { onFetch(state.inputUrl) }, onReset = onReset
                )
                else -> state.preview?.let { preview ->
                    ImportPreview(
                        preview, stage != PlaylistImportStatus.PREVIEW, bottomPad, onReset, onConfirmImport
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordSleeve() {
    Canvas(Modifier.size(156.dp, 108.dp)) {
        val unit = size.width / 156f
        val center = Offset(102f, 54f) * unit
        val paper = Color(0xFFF5E6CB)
        drawCircle(Color(0xFF242321), 48f * unit, center)
        for (radius in 20..46 step 3) {
            drawCircle(paper.copy(alpha = 0.16f), radius * unit, center, style = Stroke(0.6f * unit))
        }
        drawCircle(Color(0xFFCB805D), 16f * unit, center)
        drawCircle(paper, 3f * unit, center)
        rotate(-6f, Offset(55f, 54f) * unit) {
            val origin = Offset(7f, 6f) * unit
            val side = 96f * unit
            drawRoundRect(paper, origin, Size(side, side), CornerRadius(3f * unit))
            clipRect(origin.x + unit, origin.y + unit, origin.x + side - unit, origin.y + side - unit) {
                drawCircle(Color(0xFFBF6748), 24f * unit, Offset(69f, 40f) * unit)
                for (i in 0..13) {
                    drawCircle(
                        Color(0xFF353C35), (35f + i * 3.4f) * unit,
                        Offset(20f, 119f) * unit, style = Stroke(1.8f * unit)
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportLink(
    input: String,
    bottomPad: Dp,
    onChange: (String) -> Unit,
    onPaste: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = BreezeTheme.colors
    Column(
        Modifier.fillMaxSize().breezeVerticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp).padding(top = 12.dp, bottom = bottomPad),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RecordSleeve()
        Spacer(Modifier.height(24.dp))
        Text(
            uiText(R.string.ui_import_playlist), color = colors.textPrimary, fontSize = 32.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            uiText(R.string.ui_paste_a_link_or_breeze_code_to_review_your_tracks_before_add),
            color = colors.textSecondary, fontSize = 15.sp, lineHeight = 22.sp,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 330.dp)
        )
        Spacer(Modifier.height(30.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(colors.cardBg).border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.AddLink, null, Modifier.size(21.dp), tint = colors.textSecondary)
            BasicTextField(
                value = input,
                onValueChange = onChange,
                singleLine = true,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 18.dp)
                    .semantics { contentDescription = uiText(R.string.ui_playlist_link_or_code) },
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(colors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                keyboardActions = KeyboardActions(onGo = { if (input.isNotBlank()) onSubmit() }),
                decorationBox = { field ->
                    Box {
                        if (input.isEmpty()) {
                            Text(uiText(R.string.ui_link_or_code), color = colors.textSecondary, fontSize = 15.sp, maxLines = 1)
                        }
                        field()
                    }
                }
            )
            if (input.isEmpty()) {
                TextButton(onClick = onPaste) {
                    Text(uiText(R.string.ui_paste), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                GlassIconButton(onClick = { onChange("") }) {
                    Icon(Icons.Rounded.Close, uiText(R.string.ui_clear_link), tint = colors.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ImportButton(uiText(R.string.ui_preview_playlist), input.isNotBlank(), onSubmit)
        Spacer(Modifier.height(34.dp))
        Text(
            uiText(R.string.ui_supported_sources), color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        SourceRow(Icons.Rounded.PlayArrow, "YouTube & YouTube Music", uiText(R.string.ui_public_or_unlisted_playlists_and_playlist_ids))
        HorizontalDivider(color = colors.borderSubtle)
        SourceRow(Icons.Rounded.MusicNote, "Spotify", "Public playlists, matched on YouTube Music")
        HorizontalDivider(color = colors.borderSubtle)
        SourceRow(Icons.Rounded.LibraryMusic, "Breeze", uiText(R.string.ui_shared_links_or_brz_codes))
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, description: String) {
    val colors = BreezeTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = colors.textPrimary)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Text(description, color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ImportButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = BreezeTheme.colors
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.textPrimary, contentColor = colors.scaffoldBg,
            disabledContainerColor = colors.textPrimary.copy(alpha = 0.12f),
            disabledContentColor = colors.textSecondary
        )
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ImportStatus(
    state: MainViewModel.PlaylistImportUiState,
    failed: Boolean,
    bottomPad: Dp,
    onRetry: () -> Unit,
    onReset: () -> Unit
) {
    val colors = BreezeTheme.colors
    Column(
        Modifier.fillMaxSize().breezeVerticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp).padding(bottom = bottomPad),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RecordSleeve()
        Spacer(Modifier.height(24.dp))
        Text(
            if (failed) uiText(R.string.ui_couldn_t_load_playlist) else uiText(R.string.ui_reading_playlist),
            color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (failed) state.errorMessage ?: uiText(R.string.ui_check_the_link_and_try_again) else state.stageLabel,
            color = colors.textSecondary, fontSize = 15.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        if (failed) {
            ImportButton(uiText(R.string.ui_try_again_alt), true, onRetry)
        } else if (state.totalCount > 0) {
            val progress by animateFloatAsState(
                (state.fetchedCount.toFloat() / state.totalCount).coerceIn(0f, 1f),
                animationSpec = tween(220), label = "playlist_progress"
            )
            LinearProgressIndicator(
                progress = { progress }, color = colors.textPrimary, trackColor = colors.borderSubtle
            )
            Spacer(Modifier.height(10.dp))
            Text(uiText(R.string.ui_x1_of_x2, state.fetchedCount, state.totalCount), color = colors.textSecondary)
        } else {
            LinearProgressIndicator(color = colors.textPrimary, trackColor = colors.borderSubtle)
        }
        TextButton(onClick = onReset) {
            Text(if (failed) uiText(R.string.ui_use_another_link) else uiText(R.string.ui_cancel), color = colors.textPrimary)
        }
    }
}

@Composable
private fun ImportPreview(
    preview: ImportedPlaylistPreview,
    saving: Boolean,
    bottomPad: Dp,
    onChangeLink: () -> Unit,
    onConfirm: (String, List<MediaItem>) -> Unit
) {
    val colors = BreezeTheme.colors
    val focus = LocalFocusManager.current
    var name by remember(preview) { mutableStateOf(preview.name) }
    val excluded = remember(preview) { mutableStateMapOf<Int, Boolean>() }
    val chosen by remember(preview) {
        derivedStateOf { preview.songs.filterIndexed { index, _ -> index !in excluded } }
    }
    val duration = remember(chosen) { chosen.sumOf { (it.duration ?: 0L).coerceAtLeast(0L) } }
    Column(Modifier.fillMaxSize()) {
        BreezeLazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(82.dp).clip(RoundedCornerShape(14.dp)).background(colors.cardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, null, tint = colors.textSecondary)
                        if (!preview.thumbnailUrl.isNullOrBlank()) {
                            AlbumImage(preview.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(preview.sourceType.label, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text(preview.subtitle, color = colors.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (duration > 0L) {
                            Text(formatSmartDuration(duration), color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Text(uiText(R.string.ui_playlist_name), color = colors.textSecondary, fontSize = 13.sp)
                BasicTextField(
                    value = name, onValueChange = { name = it }, singleLine = true, enabled = !saving,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(colors.textPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        .semantics { contentDescription = uiText(R.string.ui_playlist_name) },
                    decorationBox = { field ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { field() }
                            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp), tint = colors.textSecondary)
                        }
                    }
                )
                HorizontalDivider(color = colors.borderSubtle)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        uiText(R.string.ui_x1_of_x2_selected, chosen.size, preview.songs.size), modifier = Modifier.weight(1f),
                        color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                    )
                    TextButton(enabled = !saving, onClick = {
                        if (excluded.isEmpty()) preview.songs.indices.forEach { excluded[it] = true }
                        else excluded.clear()
                    }) {
                        Text(if (excluded.isEmpty()) uiText(R.string.ui_deselect_all) else uiText(R.string.ui_select_all), color = colors.textSecondary)
                    }
                }
            }
            itemsIndexed(preview.songs) { index, song ->
                val selected = index !in excluded
                Row(
                    Modifier.fillMaxWidth().toggleable(selected, enabled = !saving, role = Role.Checkbox) {
                        if (it) excluded.remove(index) else excluded[index] = true
                    }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumImage(
                        song.artUri, null, Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(colors.cardBg),
                        contentScale = ContentScale.Crop
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            song.title, color = if (selected) colors.textPrimary else colors.textSecondary,
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val time = formatCompactDuration(song.duration)
                        Text(
                            if (time.isEmpty()) song.artist else "${song.artist} · $time",
                            color = colors.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        null, tint = if (selected) colors.textPrimary else colors.textTertiary
                    )
                }
            }
        }
        HorizontalDivider(color = colors.borderSubtle)
        Row(
            Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = bottomPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onChangeLink, enabled = !saving) {
                Text(uiText(R.string.ui_change_link), color = colors.textSecondary)
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                ImportButton(if (saving) uiText(R.string.ui_importing) else uiText(R.string.ui_import_x1, chosen.size), chosen.isNotEmpty() && !saving) {
                    focus.clearFocus()
                    onConfirm(name, chosen)
                }
            }
        }
    }
}

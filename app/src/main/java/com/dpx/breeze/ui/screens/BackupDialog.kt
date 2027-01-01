package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.R
import com.dpx.breeze.uiText

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.ui.theme.BreezeTheme
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

@Composable
internal fun BackupDialog(viewModel: MainViewModel, onClose: () -> Unit) {
    val state by viewModel.backupState.collectAsState()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(viewModel::exportBackup)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(viewModel::previewBackup)
    }
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val preview = state.preview
    val busy = state.busy
    val close = {
        if (state.busy == null) {
            viewModel.dismissBackup()
            onClose()
        }
    }
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(28.dp), color = c.dialogBg, contentColor = c.textPrimary) {
            Column(
                Modifier.fillMaxWidth().breezeVerticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(Modifier.background(accent.copy(alpha = .12f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Icon(if (preview == null) Icons.Rounded.Backup else Icons.Rounded.Restore, null, tint = accent)
                }
                Text(if (preview == null) uiText(R.string.ui_backup_restore) else uiText(R.string.ui_restore_this_backup),
                    fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp)
                if (busy != null) {
                    Text(busy, color = c.textSecondary)
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent, trackColor = c.elevatedSurfaceBg)
                } else if (preview != null) {
                    var download by rememberSaveable(preview.createdAt) { mutableStateOf(false) }
                    Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(preview.createdAt)), color = accent, fontWeight = FontWeight.Medium)
                    Column(Modifier.fillMaxWidth().background(c.elevatedSurfaceBg, RoundedCornerShape(18.dp))
                        .padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(uiText(R.string.ui_playlists) to preview.playlists, uiText(R.string.ui_liked_songs) to preview.likes,
                            uiText(R.string.ui_history) to preview.history, uiText(R.string.ui_audio_bookmarks) to preview.moments).forEach { (title, n) ->
                            Row(Modifier.fillMaxWidth()) {
                                Text(title, Modifier.weight(1f), color = c.textSecondary, fontSize = 14.sp)
                                Text(n.toString(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                    Text(uiText(R.string.ui_playback_will_stop_this_replaces_your_local_library_history_),
                        fontSize = 14.sp, lineHeight = 20.sp, color = c.textSecondary)
                    if (preview.downloads > 0) {
                        Row(Modifier.fillMaxWidth().toggleable(download, role = Role.Checkbox, onValueChange = { download = it }),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(download, null, colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = c.textSecondary))
                            Spacer(Modifier.width(12.dp))
                            Text((uiText(R.string.ui_download_missing_songs_from) + " ") + preview.downloads + (" " + uiText(R.string.ui_saved_tracks_may_use_mobile_data)),
                                fontSize = 14.sp, lineHeight = 19.sp)
                        }
                    }
                    BackupAction(uiText(R.string.ui_replace_and_restore)) { viewModel.restoreBackup(download) }
                    TextButton(onClick = { viewModel.dismissBackup() }, modifier = Modifier.fillMaxWidth()) {
                        Text(uiText(R.string.ui_cancel), color = c.textPrimary)
                    }
                } else {
                    state.message?.let {
                        Text(it, color = if (state.error) MaterialTheme.colorScheme.error else accent,
                            fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(uiText(R.string.ui_keep_your_personal_playlists_likes_history_bookmarks_listeni),
                        color = c.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Text(uiText(R.string.ui_keep_this_file_private_it_includes_searches_and_a_download_l),
                        Modifier.fillMaxWidth().background(c.elevatedSurfaceBg, RoundedCornerShape(16.dp)).padding(14.dp),
                        fontSize = 13.sp, lineHeight = 18.sp, color = c.textSecondary)
                    BackupAction(uiText(R.string.ui_save_backup)) { save.launch("Breeze-" + LocalDate.now() + ".json") }
                    OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.borderStrong)) {
                        Text(uiText(R.string.ui_choose_backup_file), color = c.textPrimary)
                    }
                    TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) {
                        Text(uiText(R.string.ui_close), color = c.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupAction(label: String, action: () -> Unit) {
    val c = BreezeTheme.colors
    Button(onClick = action, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.dialogBg)) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

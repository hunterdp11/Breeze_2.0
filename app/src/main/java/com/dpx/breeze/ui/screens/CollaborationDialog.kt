package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.R
import com.dpx.breeze.uiText

import com.dpx.breeze.ui.components.GlassIconButton

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dpx.breeze.MainViewModel
import com.dpx.breeze.data.UserPlaylist
import com.dpx.breeze.data.collaborationError
import com.dpx.breeze.ui.components.findComponentActivity
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.launch

@Composable
internal fun CollaborationButton(open: () -> Unit) {
    val c = BreezeTheme.colors
    Surface(onClick = open, color = c.cardBg, shape = CircleShape,
        border = BorderStroke(1.dp, c.borderSubtle)) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Group, null, Modifier.size(19.dp), tint = BreezeTheme.accentText)
            Spacer(Modifier.width(7.dp))
            Text(uiText(R.string.ui_collaborate), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
        }
    }
}

private class Confirmation(val title: String, val description: String, val action: suspend () -> Unit)

@Composable
internal fun CollaborationDialog(
    vm: MainViewModel, target: UserPlaylist?, onOpen: (String) -> Unit, dismiss: () -> Unit
) {
    val profile by vm.userProfile.collectAsState()
    val feed by vm.collaborationStatus.collectAsState()
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val clipboard = LocalClipboardManager.current
    val activity = LocalContext.current.findComponentActivity()
    val group = target?.collaboration
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(target?.name.orEmpty()) }
    var invite by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirmation?>(null) }

    fun runAction(action: suspend () -> Unit) {
        if (busy) return
        error = null
        busy = true
        scope.launch {
            try { action() }
            catch (e: Exception) { error = collaborationError(e) }
            finally { busy = false }
        }
    }

    val prompt = confirm
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 448.dp).fillMaxWidth().padding(18.dp),
            shape = RoundedCornerShape(28.dp), color = c.dialogBg,
            border = BorderStroke(1.dp, c.borderSubtle)) {
            Column(Modifier.breezeVerticalScroll(rememberScrollState()).padding(21.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).background(accent.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Group, null, tint = accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(uiText(R.string.ui_collaborative), color = accent, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                        Text(target?.name ?: uiText(R.string.ui_playlists_with_friends), color = c.textPrimary,
                            fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, letterSpacing = (-0.5).sp)
                    }
                    GlassIconButton(onClick = dismiss) { Icon(Icons.Rounded.Close, uiText(R.string.ui_close), tint = c.textSecondary) }
                }
                when {
                    prompt != null -> {
                        Text(prompt.title, color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(prompt.description, color = c.textSecondary)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { confirm = null }) { Text(uiText(R.string.ui_cancel), color = c.textSecondary) }
                            TextButton(onClick = { confirm = null; runAction(prompt.action) }) {
                                Text(uiText(R.string.ui_confirm), color = Color(0xFFED5361))
                            }
                        }
                    }
                    profile == null -> {
                        Text(uiText(R.string.ui_sign_in_to_create_or_join_a_playlist_with_friends_your_perso),
                            color = c.textSecondary)
                        CollaborationAction(uiText(R.string.ui_sign_in_with_google), activity != null) {
                            activity?.let { vm.signInWithGoogle(it) }
                        }
                    }
                    group == null -> {
                        Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.cardBg).padding(4.dp)) {
                            listOf(uiText(R.string.ui_create), uiText(R.string.ui_join)).forEachIndexed { index, label ->
                                val active = joining == (index == 1)
                                Surface(modifier = Modifier.weight(1f), shape = CircleShape, enabled = !busy,
                                    onClick = { joining = index == 1; error = null },
                                    color = if (active) c.textPrimary else Color.Transparent) {
                                    Box(Modifier.heightIn(min = 42.dp), contentAlignment = Alignment.Center) {
                                        Text(label, fontWeight = FontWeight.SemiBold,
                                            color = if (active) c.scaffoldBg else c.textSecondary)
                                    }
                                }
                            }
                        }
                        Text(if (joining) uiText(R.string.ui_paste_a_one_use_code_from_the_owner_members_can_see_your_dis)
                            else uiText(R.string.ui_start_a_separate_playlist_friends_can_add_remove_and_reorder),
                            color = c.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                        OutlinedTextField(
                            value = if (joining) invite else title,
                            onValueChange = { if (joining) invite = it.trim().take(100) else title = it.take(80) },
                            label = { Text(if (joining) uiText(R.string.ui_invitation_code) else uiText(R.string.ui_playlist_name)) },
                            singleLine = true, enabled = !busy, shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        CollaborationAction(if (joining) uiText(R.string.ui_join_playlist) else uiText(R.string.ui_create_playlist),
                            !busy && if (joining) invite.isNotBlank() else title.isNotBlank()) {
                            runAction {
                                val id = if (joining) vm.joinTogether(invite) else vm.createTogether(title)
                                onOpen(id)
                            }
                        }
                    }
                    else -> {
                        if (group.isOwner) {
                            if (renaming) {
                                OutlinedTextField(title, { title = it.take(80) }, singleLine = true,
                                    label = { Text(uiText(R.string.ui_playlist_name)) }, modifier = Modifier.fillMaxWidth())
                                CollaborationAction(uiText(R.string.ui_save_name), !busy && title.isNotBlank()) {
                                    runAction { vm.renameTogether(target.id, title); renaming = false }
                                }
                            } else {
                                Text(uiText(R.string.ui_each_code_works_once_for_24_hours_send_it_only_to_the_friend),
                                    color = c.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                                if (invite.isNotBlank()) {
                                    Surface(onClick = {
                                        clipboard.setText(AnnotatedString(invite))
                                        copied = true
                                    }, color = c.cardBg, shape = RoundedCornerShape(16.dp)) {
                                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                            Text(invite, color = c.textPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                            Text(if (copied) uiText(R.string.ui_copied_alt) else uiText(R.string.ui_copy_invite_code), color = accent,
                                                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                                        }
                                    }
                                }
                                CollaborationAction(if (invite.isEmpty()) uiText(R.string.ui_invite_a_friend) else uiText(R.string.ui_generate_another_code),
                                    !busy && group.members.size < 20) {
                                    runAction { invite = vm.issueInvite(target.id); copied = false }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(onClick = { title = target.name; renaming = true }, enabled = !busy) {
                                        Text(uiText(R.string.ui_rename), color = c.textPrimary)
                                    }
                                    TextButton(enabled = !busy, onClick = {
                                        confirm = Confirmation(uiText(R.string.ui_revoke_unused_codes),
                                            uiText(R.string.ui_existing_members_will_keep_their_access)) {
                                            vm.revokeInvites(target.id)
                                            invite = ""
                                        }
                                    }) { Text(uiText(R.string.ui_revoke_codes), color = c.textSecondary) }
                                }
                            }
                        }
                        Text((uiText(R.string.ui_members) + "  ") + group.members.size + " / 20", color = c.textSecondary,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        group.members.forEach { (uid, name) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).background(c.elevatedSurfaceBg, CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), color = c.textPrimary, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name + if (uid == group.viewer) (" " + uiText(R.string.ui_you)) else "", color = c.textPrimary,
                                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (uid == group.owner) uiText(R.string.ui_owner) else uiText(R.string.ui_editor), color = c.textSecondary, fontSize = 12.sp)
                                }
                                if (group.isOwner && uid != group.owner) GlassIconButton(enabled = !busy, onClick = {
                                    confirm = Confirmation(uiText(R.string.ui_remove_editor), name + (" " + uiText(R.string.ui_will_lose_access_to_this_playlist))) {
                                        vm.removeEditor(target.id, uid)
                                    }
                                }) { Icon(Icons.Rounded.PersonRemove, (uiText(R.string.ui_remove) + " ") + name, tint = c.textSecondary) }
                            }
                        }
                        HorizontalDivider(color = c.divider)
                        TextButton(enabled = !busy, onClick = {
                            confirm = if (group.isOwner) Confirmation(uiText(R.string.ui_delete_playlist_alt),
                                uiText(R.string.ui_this_removes_the_playlist_for_every_member_this_cannot_be_un)) {
                                vm.deleteTogether(target.id)
                                dismiss()
                            } else Confirmation(uiText(R.string.ui_leave_playlist), uiText(R.string.ui_you_will_need_a_new_invite_to_return)) {
                                vm.removeEditor(target.id, group.viewer)
                                dismiss()
                            }
                        }) { Text(if (group.isOwner) uiText(R.string.ui_delete_for_everyone) else uiText(R.string.ui_leave_playlist_alt), color = Color(0xFFED5361)) }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                (error ?: feed.error)?.let { Text(it, color = c.textSecondary, fontSize = 13.sp) }
            }
        }
    }
}

@Composable
private fun CollaborationAction(label: String, enabled: Boolean, action: () -> Unit) {
    val c = BreezeTheme.colors
    Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.scaffoldBg)) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

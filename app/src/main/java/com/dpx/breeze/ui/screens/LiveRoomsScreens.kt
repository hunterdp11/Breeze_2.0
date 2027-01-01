package com.dpx.breeze.ui.screens

import com.dpx.breeze.ui.components.breezeVerticalScroll
import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.R
import com.dpx.breeze.uiText
import com.dpx.breeze.uiLabel
import com.dpx.breeze.audio.PlaybackVibe
import com.dpx.breeze.ui.components.touchAction

import com.dpx.breeze.ui.components.GlassIconButton
import com.dpx.breeze.ui.components.rememberGlassFinish
import com.dpx.breeze.ui.components.rememberControlGlass

import com.dpx.breeze.ui.components.GlassBackIcon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.AlbumImage
import com.dpx.breeze.data.CloudUserProfile
import com.dpx.breeze.data.ListeningRoomRepository
import com.dpx.breeze.data.MediaItem
import com.dpx.breeze.data.SyncRoom
import com.dpx.breeze.ui.components.BreezePlayerIcons
import com.dpx.breeze.ui.components.ClearFocusOnImeDismiss
import com.dpx.breeze.ui.components.MinimalAudioBars
import com.dpx.breeze.ui.components.rememberBreezeImageRequest
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class RoomForm { CREATE, INVITE, UNLOCK }
private enum class RoomFilter(val title: String) { ALL("All"), PUBLIC("Public"), PRIVATE("Private") }

@Composable
private fun RoomButton(label: String, icon: ImageVector, modifier: Modifier = Modifier,
    primary: Boolean = false, enabled: Boolean = true, action: () -> Unit) {
    val c = BreezeTheme.colors
    val fill = when {
        !enabled -> lerp(c.dialogBg, c.textPrimary, .09f)
        primary -> BreezeTheme.palette.accentText(isDark = false)
        else -> c.elevatedSurfaceBg
    }
    val ink = when {
        !enabled -> c.textPrimary.copy(alpha = .65f)
        primary -> Color.White
        else -> c.textPrimary
    }
    Surface(onClick = action, enabled = enabled, modifier = modifier, shape = CircleShape,
        color = fill, contentColor = ink,
        border = BorderStroke(1.dp, if (enabled && primary) Color.White.copy(alpha = .2f) else c.borderStrong)) {
        Row(Modifier.heightIn(min = 50.dp).then(if (primary) rememberGlassFinish() else rememberControlGlass(fill))
            .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RoomCover(url: String?, modifier: Modifier, pixels: Int = 180) {
    val c = BreezeTheme.colors
    Box(modifier.background(c.elevatedSurfaceBg), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Podcasts, null, Modifier.fillMaxSize(0.44f), tint = BreezeTheme.accentText)
        if (!url.isNullOrBlank()) AlbumImage(rememberBreezeImageRequest(url, pixels), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun RoomConfirm(title: String, message: String, label: String, dismiss: () -> Unit, confirm: () -> Unit) {
    val c = BreezeTheme.colors
    AlertDialog(onDismissRequest = dismiss, containerColor = c.dialogBg,
        title = { Text(title, color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(message, color = c.textSecondary) },
        dismissButton = { TextButton(onClick = dismiss) { Text(uiText(R.string.ui_cancel), color = c.textPrimary) } },
        confirmButton = { TextButton(onClick = confirm) {
            Text(label, color = if (c.isDark) Color(0xFFFF9292) else Color(0xFFAF2835))
        } })
}

@Composable
fun LiveRoomsLobbyScreen(
    rooms: List<SyncRoom>,
    isLoading: Boolean,
    currentRoom: SyncRoom?,
    currentUserId: String?,
    userProfile: CloudUserProfile?,
    isBusy: Boolean,
    errorMessage: String?,
    currentSong: MediaItem?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSignInClick: () -> Unit,
    onCreateRoom: (name: String, isPublic: Boolean, accessKey: String?) -> Unit,
    onJoinRoom: (room: SyncRoom, passcode: String?) -> Unit,
    onJoinByInput: (rawInput: String, passcode: String?) -> Unit,
    onOpenActiveStage: () -> Unit,
    onLeaveActiveRoom: () -> Unit,
    onDeleteHostedRoom: (String) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val tone = BreezeTheme.palette.primary
    val context = LocalContext.current
    var filter by remember { mutableStateOf(RoomFilter.ALL) }
    var form by remember { mutableStateOf<RoomForm?>(null) }
    var locked by remember { mutableStateOf<SyncRoom?>(null) }
    var closing by remember { mutableStateOf<SyncRoom?>(null) }
    val filtered = remember(rooms, filter, currentRoom?.id) {
        rooms.filter { it.id != currentRoom?.id && when (filter) {
            RoomFilter.ALL -> true
            RoomFilter.PUBLIC -> it.isPublic
            RoomFilter.PRIVATE -> !it.isPublic
        } }
    }
    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            onClearError()
        }
    }
    BackHandler(onBack = onBack)
    Column(modifier.fillMaxSize().background(c.scaffoldBg).statusBarsPadding()
        .abovePlaybackControls(currentSong != null), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { GlassBackIcon() }
            Text(uiText(R.string.ui_live_rooms), Modifier.weight(1f), fontSize = 22.sp, letterSpacing = (-0.6).sp,
                fontWeight = FontWeight.Bold, color = c.textPrimary)
            if (isLoading || isBusy) CircularProgressIndicator(Modifier.size(48.dp).padding(14.dp), color = accent, strokeWidth = 2.dp)
            else GlassIconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, uiText(R.string.ui_refresh_rooms), tint = c.textPrimary) }
        }
        BreezeLazyColumn(Modifier.fillMaxWidth().weight(1f), maxContentWidth = 620.dp,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "studio") {
                val gradient = remember(c.cardBg, tone) {
                    Brush.linearGradient(listOf(lerp(c.cardBg, tone, 0.19f), c.cardBg))
                }
                Column(Modifier.fillMaxWidth().background(gradient, RoundedCornerShape(26.dp)).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(uiText(R.string.ui_listen_together), fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.8).sp,
                                fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(if (userProfile == null) uiText(R.string.ui_sign_in_with_google)
                                else uiText(R.string.ui_play_your_music_in_sync_with_friends),
                                Modifier.padding(top = 5.dp), color = c.textPrimary.copy(alpha = .8f), fontSize = 14.sp, lineHeight = 19.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(56.dp).background(c.scaffoldBg.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Podcasts, null, Modifier.size(30.dp), tint = accent)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RoomButton(if (userProfile == null) uiText(R.string.ui_sign_in_to_host) else uiText(R.string.ui_create_room), Icons.Rounded.Add,
                            Modifier.weight(1.1f).fillMaxHeight(), primary = true, enabled = !isBusy) {
                            if (userProfile == null) onSignInClick() else form = RoomForm.CREATE
                        }
                        RoomButton(uiText(R.string.ui_join_link), Icons.Rounded.Link, Modifier.weight(1f).fillMaxHeight(), enabled = !isBusy) {
                            if (userProfile == null) onSignInClick() else form = RoomForm.INVITE
                        }
                    }
                }
            }
            if (currentRoom != null) {
                item(key = "connected") {
                    LobbyRoom(currentRoom, currentRoom.hostId == currentUserId, true, !isBusy,
                        onOpenActiveStage, { closing = currentRoom })
                }
            }
            item(key = "filters") {
                Column(Modifier.padding(top = 8.dp)) {
                    Text(uiText(R.string.ui_browse_rooms), color = c.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth().background(c.cardBg, CircleShape).padding(4.dp).selectableGroup()) {
                        RoomFilter.entries.forEach { choice ->
                            val selected = choice == filter
                            Box(Modifier.weight(1f).clip(CircleShape)
                                .then(if (selected) rememberControlGlass(c.elevatedSurfaceBg) else Modifier)
                                .selectable(selected, role = Role.Tab, onClick = { filter = choice })
                                .heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                                Text(uiLabel(choice.title), color = if (selected) c.textPrimary else c.textSecondary,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Headphones, null, Modifier.size(34.dp), tint = accent)
                        Text(when {
                            isLoading -> uiText(R.string.ui_looking_for_rooms)
                            currentRoom != null -> uiText(R.string.ui_no_other_rooms_here)
                            filter == RoomFilter.ALL -> uiText(R.string.ui_no_rooms_live_yet)
                            else -> (uiText(R.string.ui_no) + " ") + filter.title.lowercase() + (" " + uiText(R.string.ui_rooms_live))
                        }, Modifier.padding(top = 10.dp), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        if (!isLoading) Text(uiText(R.string.ui_have_an_invite_join_with_a_link_or_room_id),
                            Modifier.padding(top = 5.dp), color = c.textSecondary, textAlign = TextAlign.Center, fontSize = 14.sp)
                    }
                }
            }
            items(filtered, key = { "room_" + it.id }, contentType = { "room" }) { room ->
                val owner = currentUserId == room.hostId
                LobbyRoom(room, owner, false, !isBusy, {
                    if (room.isPublic || owner) onJoinRoom(room, null)
                    else {
                        locked = room
                        form = RoomForm.UNLOCK
                    }
                }, { closing = room })
            }
        }
    }
    form?.let { mode ->
        val defaultName = userProfile?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
            ?.let { uiText(R.string.ui_x1_s_room, it) } ?: uiText(R.string.ui_live_room)
        RoomFormSheet(mode, defaultName, locked?.hostName, currentSong, isBusy, { form = null }) { text, public, passcode ->
            form = null
            when (mode) {
                RoomForm.CREATE -> onCreateRoom(text, public, passcode)
                RoomForm.INVITE -> onJoinByInput(text, passcode)
                RoomForm.UNLOCK -> locked?.let { onJoinRoom(it, passcode) }
            }
        }
    }
    closing?.let { target ->
        val owner = target.hostId == currentUserId
        RoomConfirm(if (owner) uiText(R.string.ui_end_room) else uiText(R.string.ui_leave_room),
            if (owner) (uiText(R.string.ui_this_ends) + " ") + target.hostName + (" " + uiText(R.string.ui_for_everyone)) else (uiText(R.string.ui_disconnect_from) + " ") + target.hostName + "?",
            if (owner) uiText(R.string.ui_end_room_alt) else uiText(R.string.ui_leave), { closing = null }) {
            closing = null
            if (target.id == currentRoom?.id) onLeaveActiveRoom() else if (owner) onDeleteHostedRoom(target.id)
        }
    }
}

@Composable
private fun LobbyRoom(room: SyncRoom, owner: Boolean, connected: Boolean, enabled: Boolean,
    open: () -> Unit, close: () -> Unit) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val state = room.state
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(if (connected) lerp(c.cardBg, BreezeTheme.palette.primary, 0.11f) else c.cardBg)
        .clickable(enabled = enabled, onClick = open).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoomCover(state?.songArtUrl, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(when {
                    connected && owner -> uiText(R.string.ui_hosting_now)
                    connected -> uiText(R.string.ui_connected)
                    owner -> uiText(R.string.ui_your_room)
                    room.isPublic -> uiText(R.string.ui_public_room)
                    else -> uiText(R.string.ui_private_room)
                }, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(room.hostName, color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(state?.songTitle, state?.songArtist).filter { it.isNotBlank() }
                    .joinToString(" \u00b7 ").ifEmpty { uiText(R.string.ui_waiting_for_music) }, color = c.textSecondary,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (owner || connected) GlassIconButton(onClick = close, enabled = enabled) {
                Icon(if (connected) Icons.AutoMirrored.Rounded.ExitToApp else Icons.Rounded.DeleteOutline,
                    if (owner) uiText(R.string.ui_end_room_alt) else uiText(R.string.ui_leave_room_alt), tint = c.textSecondary)
            }
        }
        HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = c.divider)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Headphones, null, Modifier.size(17.dp), tint = c.textSecondary)
            Text(room.listenerLabel(), Modifier.weight(1f).padding(start = 6.dp), color = c.textSecondary, fontSize = 13.sp)
            if (!room.isPublic) Icon(Icons.Rounded.Lock, uiText(R.string.ui_private), Modifier.size(16.dp), tint = accent)
            Text(when {
                connected -> uiText(R.string.ui_return_to_room)
                room.isPublic || owner -> uiText(R.string.ui_join_room)
                else -> uiText(R.string.ui_unlock)
            }, Modifier.padding(start = 5.dp).then(rememberControlGlass(c.elevatedSurfaceBg))
                .padding(horizontal = 12.dp, vertical = 7.dp),
                color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

private fun SyncRoom.listenerLabel() = if (listeners.size == 1) uiText(R.string.ui_1_listener) else "" + listeners.size + (" " + uiText(R.string.ui_listeners))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomFormSheet(mode: RoomForm, defaultName: String, lockedName: String?, song: MediaItem?,
    busy: Boolean, dismiss: () -> Unit, submit: (String, Boolean, String?) -> Unit) {
    val c = BreezeTheme.colors
    val accent = BreezeTheme.accentText
    val create = mode == RoomForm.CREATE
    val detail = c.textPrimary.copy(alpha = .8f)
    val highlight = lerp(accent, c.textPrimary, if (c.isDark) .32f else .12f)
    val tile = RoundedCornerShape(18.dp)
    val surface = lerp(c.dialogBg, c.textPrimary, if (c.isDark) .055f else .035f)
    var text by remember { mutableStateOf(if (create) defaultName else "") }
    var public by remember { mutableStateOf(create) }
    var passcode by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val valid = !busy && (mode != RoomForm.INVITE || text.isNotBlank())
    val focus = LocalFocusManager.current
    fun send() {
        if (valid) {
            focus.clearFocus()
            submit(text.trim().ifEmpty { defaultName }, public, passcode.trim().takeIf { !public && it.isNotEmpty() })
        }
    }
    // A modal window owns input and insets above both the dock and the player.
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.dialogBg, contentColor = c.textPrimary, shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        ClearFocusOnImeDismiss()
        Column(Modifier.fillMaxWidth().imePadding().breezeVerticalScroll(rememberScrollState())
            .padding(start = 22.dp, end = 22.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(when (mode) {
                    RoomForm.CREATE -> uiText(R.string.ui_create_room)
                    RoomForm.INVITE -> uiText(R.string.ui_join_a_room)
                    RoomForm.UNLOCK -> uiText(R.string.ui_private_room)
                }, Modifier.weight(1f), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 25.sp, letterSpacing = (-0.7).sp)
                GlassIconButton(onClick = dismiss) { Icon(Icons.Rounded.Close, uiText(R.string.ui_close), tint = c.textPrimary) }
            }
            if (create) {
                Row(Modifier.fillMaxWidth().background(surface, tile).border(1.dp, c.borderStrong, tile).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RoomCover(song?.artUri, Modifier.size(48.dp).clip(RoundedCornerShape(11.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (song == null) uiText(R.string.ui_no_track_selected) else uiText(R.string.ui_opening_track), color = highlight, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Text(song?.title ?: uiText(R.string.ui_choose_a_song_once_you_re_live), color = c.textPrimary,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else Text(if (mode == RoomForm.UNLOCK) (uiText(R.string.ui_enter_the_passcode_for) + " ") + lockedName.orEmpty()
                else uiText(R.string.ui_paste_a_breeze_invite_link_or_enter_the_room_id), color = c.textSecondary, fontSize = 15.sp)
            val fields = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = highlight, unfocusedBorderColor = c.textPrimary.copy(alpha = .36f),
                focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary,
                focusedLabelColor = highlight, unfocusedLabelColor = detail, cursorColor = highlight)
            if (mode != RoomForm.UNLOCK) {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (create) uiText(R.string.ui_room_name) else uiText(R.string.ui_invite_link_or_room_id)) }, colors = fields,
                    singleLine = true, shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = if (public) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { send() }))
            }
            if (create) {
                Row(Modifier.fillMaxWidth().selectableGroup().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (open in listOf(true, false)) {
                        val selected = open == public
                        val fill = if (selected) lerp(c.dialogBg, accent, if (c.isDark) .16f else .08f) else surface
                        Column(Modifier.weight(1f).fillMaxHeight().clip(tile)
                            .background(fill).then(rememberGlassFinish())
                            .border(1.dp, if (selected) highlight else c.borderStrong, tile)
                            .selectable(selected, role = Role.RadioButton, onClick = { public = open }).padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (open) Icons.Rounded.Public else Icons.Rounded.Lock, null,
                                    Modifier.size(23.dp), tint = if (selected) highlight else detail)
                                if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(21.dp)
                                    .background(BreezeTheme.palette.accentText(isDark = false), CircleShape).padding(3.dp), tint = Color.White)
                            }
                            Text(if (open) uiText(R.string.ui_public) else uiText(R.string.ui_private), Modifier.padding(top = 8.dp),
                                color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (open) uiText(R.string.ui_open_to_all) else uiText(R.string.ui_invite_or_key),
                                Modifier.padding(top = 2.dp), color = detail, fontSize = 13.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }
            if (!public) {
                OutlinedTextField(value = passcode, onValueChange = { passcode = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (mode == RoomForm.UNLOCK) uiText(R.string.ui_passcode) else uiText(R.string.ui_passcode_optional)) },
                    colors = fields, singleLine = true, shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        GlassIconButton(onClick = { reveal = !reveal }) {
                            Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                if (reveal) uiText(R.string.ui_hide_passcode) else uiText(R.string.ui_show_passcode), tint = detail)
                        }
                    }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                    keyboardActions = KeyboardActions(onDone = { send() }))
            }
            RoomButton(if (create) uiText(R.string.ui_go_live) else uiText(R.string.ui_join_room), Icons.Rounded.Podcasts,
                Modifier.fillMaxWidth(), primary = true, enabled = valid) { send() }
        }
    }
}

@Composable
fun LiveRoomStageScreen(
    room: SyncRoom?,
    isHost: Boolean,
    vibe: kotlinx.coroutines.flow.StateFlow<PlaybackVibe>,
    onSelectVibe: (PlaybackVibe) -> Unit,
    roomClosedNotice: Boolean,
    currentSong: MediaItem?,
    isPlaying: Boolean,
    positionProvider: () -> Long,
    durationMs: Long,
    progressProvider: () -> Float,
    listeningRoomRepo: ListeningRoomRepository,
    onMinimize: () -> Unit,
    onLeaveRoom: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenQueue: () -> Unit,
    onResync: () -> Unit,
    onDismissClosedNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BreezeTheme.colors
    val context = LocalContext.current
    val hostState = room?.state
    val title = if (isHost) currentSong?.title ?: hostState?.songTitle else hostState?.songTitle
    val artist = if (isHost) currentSong?.artist ?: hostState?.songArtist else hostState?.songArtist
    val art = if (isHost) currentSong?.artUri ?: hostState?.songArtUrl else hostState?.songArtUrl
    val live = if (isHost) isPlaying else hostState?.isPlaying == true
    val closed = roomClosedNotice || room == null
    val palette = rememberArtworkPalette(if (BreezeTheme.batterySaver) null else art, c.isDark,
        BreezeTheme.palette.primary, BreezeTheme.palette.tertiary)
    val accent = ensureReadableAccent(palette.accent, c.isDark)
    val wash = remember(c.scaffoldBg, palette.topGlow, palette.bottomGlow) {
        Brush.verticalGradient(listOf(
            lerp(c.scaffoldBg, palette.topGlow, if (c.isDark) 0.26f else 0.16f),
            lerp(c.scaffoldBg, palette.bottomGlow, 0.09f), c.scaffoldBg
        ))
    }
    var leave by remember(room?.id) { mutableStateOf(false) }
    fun minimize() {
        if (closed) onDismissClosedNotice()
        onMinimize()
    }
    BackHandler { minimize() }
    Box(modifier.fillMaxSize().background(wash)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
        .statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        if (room == null || roomClosedNotice) {
            Column(Modifier.align(Alignment.Center).breezeVerticalScroll(rememberScrollState()).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Podcasts, null, Modifier.size(60.dp), tint = accent)
                Text(uiText(R.string.ui_room_ended), color = c.textPrimary, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                Text(uiText(R.string.ui_this_listening_session_is_over), color = c.textSecondary)
                RoomButton(uiText(R.string.ui_back_to_breeze), Icons.AutoMirrored.Rounded.ArrowBack, primary = true) { minimize() }
            }
            return@Box
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = { minimize() }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, uiText(R.string.ui_minimize), Modifier.size(28.dp), tint = c.textPrimary)
                }
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(room.hostName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = c.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((if (room.isPublic) uiText(R.string.ui_public) else uiText(R.string.ui_private)) + " \u00b7 " + room.listenerLabel(),
                        color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                GlassIconButton(onClick = {
                    val invite = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, listeningRoomRepo.buildShareInviteText(room))
                    }
                    context.startActivity(Intent.createChooser(invite, uiText(R.string.ui_invite_to_room)))
                }) { Icon(Icons.Rounded.Share, uiText(R.string.ui_share_invite), tint = c.textPrimary) }
                GlassIconButton(onClick = { leave = true }) {
                    Icon(Icons.AutoMirrored.Rounded.ExitToApp, if (isHost) uiText(R.string.ui_end_room_alt) else uiText(R.string.ui_leave_room_alt),
                        Modifier.size(38.dp).background(c.cardBg, CircleShape).padding(9.dp),
                        tint = if (c.isDark) Color(0xFFFF9292) else Color(0xFFAF2835))
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val coverSize = minOf(minOf(maxWidth, 560.dp) * 0.72f, (maxHeight * 0.43f).coerceIn(144.dp, 336.dp))
                Column(Modifier.fillMaxSize().breezeVerticalScroll(rememberScrollState(), 560.dp)
                    .padding(horizontal = 24.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(coverSize)) {
                        RoomCover(art, Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)), 900)
                        Row(Modifier.align(Alignment.BottomStart).padding(14.dp)
                            .background(Color.Black.copy(alpha = 0.77f), CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            MinimalAudioBars(color = Color.White, isAnimating = live && !BreezeTheme.batterySaver,
                                barWidth = 2.dp, maxHeight = 13.dp)
                            Text(if (isHost) uiText(R.string.ui_hosting) else if (live) uiText(R.string.ui_listening_live) else uiText(R.string.ui_host_paused),
                                Modifier.padding(start = 8.dp), color = Color.White, fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(title?.takeIf { it.isNotBlank() } ?: if (isHost) uiText(R.string.ui_ready_to_play) else uiText(R.string.ui_waiting_for_music),
                        color = c.textPrimary, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp,
                        letterSpacing = (-0.6).sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(artist?.takeIf { it.isNotBlank() } ?: if (isHost) uiText(R.string.ui_choose_a_song_from_your_library) else uiText(R.string.ui_the_host_controls_playback),
                        Modifier.padding(top = 5.dp), color = c.textSecondary, fontSize = 16.sp,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(18.dp))
                    val sameSong = isHost || (currentSong != null && currentSong.id == hostState?.songId)
                    RoomTimeline(isHost, room, listeningRoomRepo, if (sameSong) durationMs else 0L,
                        positionProvider, progressProvider, accent, onSeek)
                    Spacer(Modifier.height(12.dp))
                    if (isHost) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton(onClick = onPrevious) {
                                Icon(BreezePlayerIcons.Previous, uiText(R.string.ui_previous), Modifier.size(28.dp), tint = c.textPrimary)
                            }
                            Surface(onClick = onPlayPause, shape = CircleShape, color = Color.Transparent,
                                modifier = Modifier.padding(horizontal = 22.dp).size(66.dp)) {
                                Box(Modifier.then(rememberControlGlass(c.elevatedSurfaceBg)), contentAlignment = Alignment.Center) {
                                    Icon(if (isPlaying) BreezePlayerIcons.Pause else BreezePlayerIcons.Play,
                                        if (isPlaying) uiText(R.string.ui_pause) else uiText(R.string.ui_play), Modifier.size(31.dp), tint = c.textPrimary)
                                }
                            }
                            GlassIconButton(onClick = onNext) {
                                Icon(BreezePlayerIcons.Next, uiText(R.string.ui_next_alt), Modifier.size(28.dp), tint = c.textPrimary)
                            }
                        }
                    }
                    val currentVibe by vibe.collectAsState()
                    if (isHost) {
                        var choosing by remember(room.id) { mutableStateOf(false) }
                        RoomButton(uiText(R.string.ui_vibes) + " · " + uiLabel(currentVibe.title),
                            Icons.Rounded.GraphicEq, Modifier.padding(top = 12.dp),
                            action = touchAction { choosing = true })
                        if (choosing) VibePicker(currentVibe, onSelectVibe, onClose = { choosing = false })
                    } else if (currentVibe != PlaybackVibe.ORIGINAL) {
                        Text(uiLabel(currentVibe.title), color = BreezeTheme.accentText,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (isHost) RoomButton(uiText(R.string.ui_up_next), Icons.AutoMirrored.Rounded.QueueMusic,
                            Modifier.weight(1f).fillMaxHeight(), action = onOpenQueue)
                        else RoomButton(uiText(R.string.ui_re_sync), Icons.Rounded.Sync, Modifier.weight(1f).fillMaxHeight(),
                            primary = true, enabled = hostState?.songId != null, action = onResync)
                        RoomButton(uiText(R.string.ui_copy_link_alt), Icons.Rounded.ContentCopy, Modifier.weight(1f).fillMaxHeight()) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Breeze Live Room", listeningRoomRepo.buildShareUrl(room)))
                            Toast.makeText(context, uiText(R.string.ui_room_link_copied), Toast.LENGTH_SHORT).show()
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    RoomAudience(room, isHost, listeningRoomRepo)
                }
            }
        }
        if (leave) RoomConfirm(if (isHost) uiText(R.string.ui_end_this_room) else uiText(R.string.ui_leave_this_room),
            if (isHost) uiText(R.string.ui_playback_will_end_for_everyone_in_this_room) else (uiText(R.string.ui_you_will_disconnect_from) + " ") + room.hostName + ".",
            if (isHost) uiText(R.string.ui_end_room_alt) else uiText(R.string.ui_leave), { leave = false }) {
            leave = false
            onLeaveRoom()
        }
    }
}

@Composable
private fun RoomAudience(room: SyncRoom, host: Boolean, repo: ListeningRoomRepository) {
    val c = BreezeTheme.colors
    Column(Modifier.fillMaxWidth().background(c.cardBg, RoundedCornerShape(22.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(uiText(R.string.ui_audience), Modifier.weight(1f), color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(room.listenerLabel(), color = c.textSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        if (room.listeners.isEmpty()) {
            Text(uiText(R.string.ui_share_the_invite_link_to_bring_friends_in), color = c.textSecondary, fontSize = 14.sp)
        } else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(room.listeners) { name ->
                Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(44.dp).background(c.elevatedSurfaceBg, CircleShape), contentAlignment = Alignment.Center) {
                        Text(name.take(1).uppercase(), color = BreezeTheme.accentText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(name, Modifier.padding(top = 6.dp), color = c.textPrimary, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (host && !room.isPublic && !room.accessKey.isNullOrBlank()) {
            var reveal by remember(room.id, room.accessKey) { mutableStateOf(false) }
            HorizontalDivider(Modifier.padding(top = 14.dp), color = c.divider)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(uiText(R.string.ui_passcode), color = c.textSecondary, fontSize = 14.sp)
                Text(if (reveal) room.accessKey else "\u2022\u2022\u2022\u2022", Modifier.weight(1f).padding(horizontal = 12.dp),
                    textAlign = TextAlign.End, color = c.textPrimary, fontWeight = FontWeight.Bold)
                GlassIconButton(onClick = { reveal = !reveal }) {
                    Icon(if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        if (reveal) uiText(R.string.ui_hide_passcode) else uiText(R.string.ui_show_passcode), tint = c.textSecondary)
                }
            }
        }
        if (host && !room.isPublic) {
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            var confirm by remember(room.id) { mutableStateOf(false) }
            var busy by remember(room.id) { mutableStateOf(false) }
            val label = uiText(R.string.room_reset_invite)
            val retry = uiText(R.string.ui_try_again_alt)
            TextButton(onClick = { confirm = true }, enabled = !busy) { Text(label, color = BreezeTheme.accentText) }
            if (confirm) RoomConfirm(label, uiText(R.string.room_reset_detail), label, { confirm = false }) {
                confirm = false
                busy = true
                scope.launch {
                    try {
                        repo.resetInvite(room.id)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, retry, Toast.LENGTH_SHORT).show()
                    } finally {
                        busy = false
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomTimeline(host: Boolean, room: SyncRoom, repo: ListeningRoomRepository, duration: Long,
    position: () -> Long, progress: () -> Float, accent: Color, seek: (Float) -> Unit) {
    val c = BreezeTheme.colors
    val state = room.state
    var scrub by remember(room.id, state?.songId) { mutableStateOf<Float?>(null) }
    val listenerTime = remember { mutableLongStateOf(0L) }
    LaunchedEffect(host, room.id, state) {
        if (host || state == null) return@LaunchedEffect
        do {
            listenerTime.longValue = repo.computeDriftAdjustedPositionMs(state)
            if (!state.isPlaying) break
            delay(250L)
        } while (true)
    }
    val seconds by remember(host, duration, position, room.id, state?.songId) {
        derivedStateOf {
            val time = if (host) scrub?.let { (duration * it).toLong() } ?: position() else listenerTime.longValue
            (if (duration > 0) time.coerceIn(0L, duration) else time.coerceAtLeast(0L)) / 1000L
        }
    }
    if (host) {
        BreezeFluidSeekBar(fractionProvider = { scrub ?: progress() }, durationMs = duration,
            activeStartColor = accent, inactiveTrackColor = c.textPrimary.copy(alpha = 0.16f),
            onScrubChanged = { scrub = it }, onSeekCommitted = { scrub = null; seek(it) })
    } else {
        LinearProgressIndicator(progress = {
            if (duration > 0) (listenerTime.longValue.toFloat() / duration).coerceIn(0f, 1f) else 0f
        }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(5.dp),
            color = accent, trackColor = c.textPrimary.copy(alpha = 0.16f))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatRoomTime(seconds * 1000), color = c.textSecondary, fontSize = 12.sp)
        Text(if (duration > 0L) formatRoomTime(duration) else "--:--", color = c.textSecondary, fontSize = 12.sp)
    }
}

private fun formatRoomTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

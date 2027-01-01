package com.dpx.breeze.ui.components

import com.dpx.breeze.uiText

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.dpx.breeze.R
import com.dpx.breeze.data.CloudUserProfile
import com.dpx.breeze.ui.theme.BreezeTheme
import java.util.Locale

fun Context.findComponentActivity(): ComponentActivity? {
    var cur: Context? = this
    while (cur is ContextWrapper) {
        if (cur is ComponentActivity) return cur
        cur = cur.baseContext
    }
    return null
}

@Composable
fun AccountCloudCard(
    userProfile: CloudUserProfile?,
    isAuthBusy: Boolean,
    isSyncing: Boolean,
    lastSyncedAt: Long,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    if (userProfile == null) {
        SignedOutCloudCard(
            isAuthBusy = isAuthBusy,
            onSignInClick = onSignInClick
        )
    } else {
        SignedInProfileCard(
            profile = userProfile,
            isAuthBusy = isAuthBusy,
            isSyncing = isSyncing,
            lastSyncedAt = lastSyncedAt,
            onSyncNowClick = onSyncNowClick,
            onSignOutClick = onSignOutClick,
            onDeleteAccountClick = onDeleteAccountClick
        )
    }
}

@Composable
private fun SettingsProfileSurface(content: @Composable () -> Unit) {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val effects = BreezeTheme.glassEnabled
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.cardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
    ) {
        Box(Modifier.fillMaxWidth().then(rememberPanelGlass(24.dp)).drawWithCache {
            val wash = Brush.radialGradient(
                listOf(accent.copy(alpha = if (colors.isDark) 0.22f else 0.13f), Color.Transparent),
                center = Offset(size.width * 0.94f, 0f), radius = size.width * 0.74f
            )
            val lines = if (!effects) emptyList() else List(9) { index ->
                val y = (18 + index * 6).dp.toPx()
                val w = size.width
                androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.50f, y)
                    cubicTo(w * 0.76f, y + 48.dp.toPx(), w * 0.76f, y - 55.dp.toPx(), w * 1.1f, y - 7.dp.toPx())
                }
            }
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(0.9.dp.toPx())
            val ink = Brush.horizontalGradient(
                listOf(Color.Transparent, accent.copy(alpha = 0.26f)), startX = size.width * 0.58f
            )
            onDrawBehind {
                drawRect(wash)
                lines.forEach { drawPath(it, ink, style = stroke) }
            }
        }) { content() }
    }
}

@Composable
private fun SignedOutCloudCard(
    isAuthBusy: Boolean,
    onSignInClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    SettingsProfileSurface {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).then(rememberControlGlass(colors.elevatedSurfaceBg)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudSync, null, tint = BreezeTheme.accentText)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Breeze Cloud", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        uiText(R.string.ui_sync_playlists_liked_songs_and_history_across_devices),
                        fontSize = 13.sp, lineHeight = 18.sp, color = colors.textSecondary
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onSignInClick, enabled = !isAuthBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.textPrimary, contentColor = colors.scaffoldBg,
                    disabledContainerColor = colors.elevatedSurfaceBg, disabledContentColor = colors.textSecondary
                )
            ) {
                if (isAuthBusy) {
                    CircularProgressIndicator(Modifier.size(17.dp), color = colors.textSecondary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isAuthBusy) "Signing in\u2026" else uiText(R.string.ui_continue_with_google), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun CloudFeaturePillItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = BreezeTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(13.5.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun SignedInProfileCard(
    profile: CloudUserProfile,
    isAuthBusy: Boolean,
    isSyncing: Boolean,
    lastSyncedAt: Long,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    val menuOpen = remember(profile.uid) { mutableStateOf(false) }
    SettingsProfileSurface {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(profile.photoUrl, profile.displayName, BreezeTheme.palette.primary, size = 50.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        profile.displayName.ifBlank { uiText(R.string.ui_breeze_account) },
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        profile.email, fontSize = 13.sp, color = colors.textSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen.value = true }, enabled = !isAuthBusy) {
                        Box(Modifier.size(34.dp).then(rememberControlGlass(colors.cardBg.copy(alpha = 0.76f))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreVert, uiText(R.string.ui_account_options), tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    val danger = if (colors.isDark) Color(0xFFFF8985) else Color(0xFFB3261E)
                    val menuShape = RoundedCornerShape(20.dp)
                    MaterialTheme(
                        colorScheme = MaterialTheme.colorScheme.copy(
                            surface = colors.dialogBg, surfaceTint = Color.Transparent,
                            onSurface = colors.textPrimary
                        ),
                        shapes = MaterialTheme.shapes.copy(extraSmall = menuShape)
                    ) {
                        DropdownMenu(
                            expanded = menuOpen.value,
                            onDismissRequest = { menuOpen.value = false },
                            modifier = Modifier.widthIn(min = 210.dp)
                                .border(BorderStroke(1.dp, colors.borderSubtle), menuShape),
                            offset = androidx.compose.ui.unit.DpOffset((-6).dp, 2.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(uiText(R.string.ui_sign_out), color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(20.dp), tint = colors.textSecondary)
                                },
                                enabled = !isAuthBusy,
                                onClick = {
                                    menuOpen.value = false
                                    onSignOutClick()
                                }
                            )
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.divider)
                            DropdownMenuItem(
                                text = { Text(uiText(R.string.ui_delete_account), color = danger, fontSize = 15.sp, fontWeight = FontWeight.Medium) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(20.dp), tint = danger) },
                                enabled = !isAuthBusy,
                                onClick = {
                                    menuOpen.value = false
                                    onDeleteAccountClick()
                                }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colors.divider)
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(Modifier.size(19.dp), color = BreezeTheme.accentText, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.CloudDone, null, Modifier.size(21.dp), tint = BreezeTheme.accentText)
                }
                Text(
                    if (isSyncing) "Syncing library\u2026" else formatSyncLabel(lastSyncedAt),
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    color = colors.textSecondary, fontSize = 13.sp
                )
                TextButton(onClick = onSyncNowClick, enabled = !isSyncing && !isAuthBusy) {
                    Text(uiText(R.string.ui_sync_now),
                        modifier = Modifier.background(BreezeTheme.palette.primary.copy(alpha = 0.12f), CircleShape)
                            .then(rememberControlGlass()).padding(horizontal = 14.dp, vertical = 7.dp),
                        fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        color = if (isSyncing || isAuthBusy) colors.textTertiary else BreezeTheme.accentText)
                }
            }
        }
    }
}

@Composable
private fun VaultStatChip(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = BreezeTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = count.toString(),
            color = colors.textPrimary,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            color = colors.textTertiary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun ProfileAvatar(
    photoUrl: String?,
    displayName: String,
    accentBorder: Color,
    size: Dp = 50.dp,
    borderWidth: Dp = 1.5.dp
) {
    val palette = BreezeTheme.palette
    val colors = BreezeTheme.colors
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B"
    val fontSp = remember(size) { (size.value * 0.38f).coerceIn(12f, 22f).sp }

    Surface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = palette.primary.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
        border = BorderStroke(borderWidth, accentBorder.copy(alpha = 0.50f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initial,
                color = BreezeTheme.accentText,
                fontSize = fontSp,
                fontWeight = FontWeight.ExtraBold
            )
            if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
    }
}

/**
 * Root-hosted zero-lag Account & Cloud sheet opened from the Home header avatar.
 */
@Composable
fun HomeAccountOverlay(
    visible: Boolean,
    userProfile: CloudUserProfile?,
    isAuthBusy: Boolean,
    isSyncing: Boolean,
    lastSyncedAt: Long,
    playlistCount: Int,
    likedCount: Int,
    playsCount: Int,
    onDismiss: () -> Unit,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    BreezeSwipeDownSheetHost(
        visible = visible,
        scrimAlpha = 0.56f,
        onDismiss = onDismiss
    ) { sheetGestureModifier, _ ->
        val palette = BreezeTheme.palette
        val colors = BreezeTheme.colors
        val accentText = BreezeTheme.accentText
        val emerald = Color(0xFF10B981)
        val dangerRed = Color(0xFFEF4444)
        val ctaContainer = if (colors.isDark) Color(0xFFF3F5F8) else Color(0xFF11131A)
        val ctaInk = if (colors.isDark) Color(0xFF0D0F14) else Color.White

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(sheetGestureModifier)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            color = colors.cardBg,
            border = BorderStroke(1.dp, colors.borderSubtle),
            shadowElevation = if (BreezeTheme.batterySaver) 0.dp else 24.dp
        ) {
                val isSheetBatterySaver = BreezeTheme.batterySaver
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .drawWithCache {
                            if (isSheetBatterySaver) {
                                onDrawBehind { }
                            } else {
                                val subtleWash = Brush.radialGradient(
                                    colors = listOf(
                                        palette.primary.copy(alpha = if (colors.isDark) 0.055f else 0.03f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.90f, size.height * 0.12f),
                                    radius = size.width * 0.65f
                                )
                                onDrawBehind { drawRect(brush = subtleWash) }
                            }
                        }
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.breeze_emblem),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(colors.textPrimary),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 18.dp, y = (-8).dp)
                            .size(104.dp)
                            .graphicsLayer {
                                rotationZ = -14f
                                alpha = if (colors.isDark) 0.042f else 0.032f
                            }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.textTertiary.copy(alpha = 0.42f))
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        if (userProfile == null) {
                            Column(modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        modifier = Modifier.size(48.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.elevatedSurfaceBg,
                                        border = BorderStroke(0.9.dp, colors.borderSubtle)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.CloudSync,
                                                contentDescription = null,
                                                tint = accentText,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "BREEZE CLOUD",
                                            color = accentText,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.4.sp
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = uiText(R.string.ui_cloud_library_sync),
                                            color = colors.textPrimary,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.3).sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = uiText(R.string.ui_restore_your_breeze_backup_keep_playlists_favorites_and_list),
                                    color = colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.5.sp
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Surface(
                                    shape = RoundedCornerShape(13.dp),
                                    color = colors.elevatedSurfaceBg,
                                    border = BorderStroke(0.8.dp, colors.borderSubtle)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CloudFeaturePillItem(
                                            icon = Icons.Rounded.FavoriteBorder,
                                            label = uiText(R.string.ui_favorites),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(16.dp)
                                                .background(colors.divider)
                                        )
                                        CloudFeaturePillItem(
                                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                            label = uiText(R.string.ui_playlists),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(16.dp)
                                                .background(colors.divider)
                                        )
                                        CloudFeaturePillItem(
                                            icon = Icons.Rounded.History,
                                            label = uiText(R.string.ui_history),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = !isAuthBusy, onClick = onSignInClick),
                                    shape = RoundedCornerShape(14.dp),
                                    color = ctaContainer
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 13.5.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isAuthBusy) {
                                            CircularProgressIndicator(
                                                color = ctaInk,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = uiText(R.string.ui_signing_in),
                                                color = ctaInk,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                                contentDescription = null,
                                                tint = ctaInk,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = uiText(R.string.ui_continue_with_google),
                                                color = ctaInk,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                tint = ctaInk.copy(alpha = 0.65f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Signed-In Flagship Studio Identity Card
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(colors.elevatedSurfaceBg)
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ProfileAvatar(
                                        photoUrl = userProfile.photoUrl,
                                        displayName = userProfile.displayName,
                                        accentBorder = palette.primary,
                                        size = 56.dp,
                                        borderWidth = 1.2.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "BREEZE ACCOUNT",
                                        color = colors.textTertiary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.3.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = userProfile.displayName,
                                            color = colors.textPrimary,
                                            fontSize = 17.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-0.3).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = accentText,
                                            modifier = Modifier.size(15.5.dp)
                                        )
                                    }
                                    if (userProfile.email.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(1.dp))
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

                            Spacer(modifier = Modifier.height(16.dp))

                            // Sculpted 3-Column Bento Stats Strip
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = colors.elevatedSurfaceBg,
                                border = BorderStroke(0.8.dp, colors.borderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VaultStatChip(
                                        label = uiText(R.string.ui_playlists),
                                        count = playlistCount,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(0.8.dp)
                                            .height(24.dp)
                                            .background(colors.divider)
                                    )
                                    VaultStatChip(
                                        label = uiText(R.string.ui_liked),
                                        count = likedCount,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(0.8.dp)
                                            .height(24.dp)
                                            .background(colors.divider)
                                    )
                                    VaultStatChip(
                                        label = uiText(R.string.ui_plays),
                                        count = playsCount,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Inset Cloud Backup Console Strip
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                shape = RoundedCornerShape(15.dp),
                                color = colors.elevatedSurfaceBg,
                                border = BorderStroke(0.8.dp, colors.borderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(34.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.cardBg,
                                        border = BorderStroke(0.8.dp, colors.borderSubtle)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isSyncing) {
                                                CircularProgressIndicator(
                                                    color = accentText,
                                                    strokeWidth = 1.8.dp,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.CloudDone,
                                                    contentDescription = null,
                                                    tint = emerald,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = uiText(R.string.ui_cloud_backup),
                                            color = colors.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSyncing) accentText else emerald)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isSyncing) uiText(R.string.ui_syncing_library) else formatSyncLabel(lastSyncedAt),
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !isSyncing && !isAuthBusy, onClick = onSyncNowClick),
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.cardBg,
                                        border = BorderStroke(0.9.dp, colors.borderSubtle)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = uiText(R.string.ui_sync_now),
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isSyncing) uiText(R.string.ui_syncing) else uiText(R.string.ui_sync_now_alt),
                                                color = colors.textPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(color = colors.divider, thickness = 0.8.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .clickable(enabled = !isAuthBusy, onClick = onSignOutClick),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    tint = dangerRed.copy(alpha = 0.90f),
                                    modifier = Modifier.size(15.5.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = uiText(R.string.ui_sign_out_alt),
                                    color = dangerRed.copy(alpha = 0.90f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
    }
}

private fun formatSyncLabel(lastSyncedAt: Long): String {
    if (lastSyncedAt <= 0L) return uiText(R.string.ui_cloud_sync_active)
    val diffSec = ((System.currentTimeMillis() - lastSyncedAt) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> uiText(R.string.ui_synced_just_now)
        diffSec < 3600L -> "Synced ${diffSec / 60L}m ago"
        diffSec < 86400L -> "Synced ${diffSec / 3600L}h ago"
        else -> String.format(Locale.US, "Synced %dd ago", diffSec / 86400L)
    }
}

@Composable
fun SignOutConfirmDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = BreezeTheme.colors
    val dangerRed = Color(0xFFEF4444)

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.borderStrong)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = uiText(R.string.ui_sign_out_alt_2),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiText(R.string.ui_your_playlists_favorites_and_listening_stats_remain_safely_b),
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(enabled = !isBusy, onClick = onDismiss),
                        shape = RoundedCornerShape(13.dp),
                        color = colors.elevatedSurfaceBg,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiText(R.string.ui_cancel),
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(enabled = !isBusy, onClick = onConfirm),
                        shape = RoundedCornerShape(13.dp),
                        color = dangerRed
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBusy) uiText(R.string.ui_signing_out) else uiText(R.string.ui_sign_out_alt),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteAccountConfirmDialog(
    email: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = BreezeTheme.colors
    val dangerRed = Color(0xFFEF4444)

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, dangerRed.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = RoundedCornerShape(11.dp),
                        color = dangerRed.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = dangerRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = uiText(R.string.ui_delete_account_alt),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = buildString {
                        append((uiText(R.string.ui_this_will_permanently_erase_your_breeze_cloud_backup_playlis) + " "))
                        if (email.isNotBlank()) append("for $email ")
                        append("and clear all local data on this device. This cannot be undone.")
                    },
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(enabled = !isBusy, onClick = onDismiss),
                        shape = RoundedCornerShape(13.dp),
                        color = colors.elevatedSurfaceBg,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiText(R.string.ui_cancel),
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable(enabled = !isBusy, onClick = onConfirm),
                        shape = RoundedCornerShape(13.dp),
                        color = dangerRed
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = uiText(R.string.ui_delete_forever),
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.dpx.breeze.ui.screens

import com.dpx.breeze.uiText

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import com.dpx.breeze.ui.components.BreezeLazyColumn
import com.dpx.breeze.ui.components.rememberControlGlass
import com.dpx.breeze.ui.components.rememberPanelGlass
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.dpx.breeze.ui.components.GlassBackIcon
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme
import kotlinx.coroutines.delay

private object DeveloperProfileMeta {
    const val NAME = "DpXarma"
    const val ROLE = "Android developer"
    const val BIO = "I design and build Breeze, an open-source music player for Android. My goal is to make discovering a new artist as easy as playing a favorite song, with simple controls and no ads."
    const val GITHUB_HANDLE = "github.com/hunterdp11"
    const val GITHUB_URL = "https://github.com/hunterdp11"
}

@Composable
fun DeveloperProfileScreen(
    bottomContentPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val email = context.getString(R.string.developer_email)
    val telegramHandle = context.getString(R.string.developer_telegram_handle)
    val telegramUrl = context.getString(R.string.developer_telegram_url)
    val upiId = context.getString(R.string.developer_upi_id)
    val paypalHandle = context.getString(R.string.developer_paypal_handle)
    val paypalUrl = context.getString(R.string.developer_paypal_url)
    val upiName = context.getString(R.string.developer_upi_name)
    val colors = BreezeTheme.colors
    var copiedLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedLabel) {
        if (copiedLabel != null) {
            delay(1800L)
            copiedLabel = null
        }
    }

    fun copyText(value: String, label: String, showToast: Boolean = true) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedLabel = label
        if (showToast) {
            Toast.makeText(context, uiText(R.string.ui_x1_copied, label), Toast.LENGTH_SHORT).show()
        }
    }

    fun openExternal(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, uiText(R.string.ui_unable_to_open_link), Toast.LENGTH_SHORT).show()
        }
    }

    fun openFeedbackEmail() {
        val subject = Uri.encode("Breeze App - Feedback")
        val mailUri = Uri.parse("mailto:${email}?subject=$subject")
        try {
            val intent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            copyText(email, "Email")
        }
    }

    fun launchUpiPayment() {
        copyText(upiId, "UPI ID", showToast = false)
        val upiUri = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId)
            .appendQueryParameter("pn", upiName)
            .appendQueryParameter("cu", "INR")
            .build()
        try {
            val intent = Intent(Intent.ACTION_VIEW, upiUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, uiText(R.string.ui_upi_id_copied_to_clipboard), Toast.LENGTH_SHORT).show()
        }
    }

    val ink = colors.textPrimary
    Column(Modifier.fillMaxSize().background(colors.scaffoldBg).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(min = 60.dp)
            .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                GlassBackIcon()
            }
            Text(uiText(R.string.ui_about_the_developer), modifier = Modifier.padding(start = 6.dp), color = ink, fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)
        }

        BreezeLazyColumn(
            modifier = Modifier.fillMaxWidth(),
            maxContentWidth = 620.dp,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp,
                bottom = bottomContentPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "profile") { DeveloperCard() }
            item(key = "contact") {
                ProfileSection(uiText(R.string.ui_get_in_touch)) {
                    if (email.isNotBlank()) {
                        DeveloperLinkRow(Icons.Rounded.MailOutline, uiText(R.string.ui_email), email,
                            copyLabel = "Email", copied = copiedLabel == "Email",
                            onCopy = { copyText(email, "Email") },
                            onClick = { openFeedbackEmail() })
                        LinkDivider()
                    }
                    DeveloperLinkRow(Icons.Rounded.Code, "GitHub", DeveloperProfileMeta.GITHUB_HANDLE) {
                        openExternal(DeveloperProfileMeta.GITHUB_URL)
                    }
                    if (telegramHandle.isNotBlank() && telegramUrl.isNotBlank()) {
                        LinkDivider()
                        DeveloperLinkRow(Icons.AutoMirrored.Rounded.Send, "Telegram", telegramHandle) {
                            openExternal(telegramUrl)
                        }
                    } else {
                        LinkDivider()
                        DeveloperLinkRow(Icons.Rounded.Code, "Breeze", "Source code and issues") {
                            openExternal("https://github.com/hunterdp11/Breeze_2.0")
                        }
                    }
                }
            }
            if (upiId.isNotBlank() && upiName.isNotBlank() && paypalHandle.isNotBlank() && paypalUrl.isNotBlank()) {
                item(key = "support") {
                    ProfileSection(uiText(R.string.ui_support_breeze), uiText(R.string.ui_optional_contributions_help_me_maintain_breeze_and_keep_it_f)) {
                        DeveloperLinkRow(Icons.Rounded.AccountBalanceWallet, uiText(R.string.ui_upi_india), upiId,
                            copyLabel = "UPI ID", copied = copiedLabel == "UPI ID",
                            onCopy = { copyText(upiId, "UPI ID") },
                            onClick = { launchUpiPayment() })
                        LinkDivider()
                        DeveloperLinkRow(Icons.Rounded.Payments, "PayPal", paypalHandle,
                            copyLabel = "PayPal link", copied = copiedLabel == "PayPal link",
                            onCopy = { copyText(paypalUrl, "PayPal link") },
                            onClick = { openExternal(paypalUrl) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeveloperPortrait(size: Dp, motion: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.30f)
    Image(
        painterResource(R.drawable.dev_profile), contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(shape).then(motion).border(1.dp, Color.White.copy(alpha = 0.18f), shape)
    )
}

@Composable
private fun DeveloperCard() {
    val colors = BreezeTheme.colors
    val accent = BreezeTheme.palette.primary
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).then(rememberPanelGlass(26.dp))
    ) {
        // Cache the ribbon geometry and brushes without an animation clock.
        Box(Modifier.fillMaxWidth().height(132.dp)) {
            if (!BreezeTheme.batterySaver) Box(Modifier.fillMaxWidth().height(110.dp).drawWithCache {
                val w = size.width
                val h = size.height
                val wash = Brush.verticalGradient(
                    0f to accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                    1f to accent.copy(alpha = 0f)
                )
                val lines = List(8) { index ->
                    val t = index / 7f
                    Path().apply {
                        moveTo(0f, h * (0.18f + 0.55f * t))
                        cubicTo(w * 0.18f, h * (1.05f - t), w * 0.33f, h * (0.05f + t), w * 0.49f, h * 0.54f)
                        cubicTo(w * 0.67f, h * (0.04f - 0.18f * t), w * 0.70f, h * (0.12f + t), w, h * (0.88f - t * 0.60f))
                    }
                }
                val stroke = Stroke(0.85.dp.toPx())
                val ribbon = Brush.horizontalGradient(
                    0f to accent.copy(alpha = 0.08f),
                    0.48f to lerp(accent, colors.textPrimary, 0.38f).copy(alpha = 0.52f),
                    0.79f to accent.copy(alpha = 0.62f),
                    1f to accent.copy(alpha = 0.04f)
                )
                onDrawBehind {
                    drawRect(wash)
                    for (path in lines) drawPath(path, ribbon, style = stroke)
                }
            })
            Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp)
                .clip(RoundedCornerShape(29.dp)).then(rememberPanelGlass(29.dp)).padding(4.dp)) {
                DeveloperPortrait(88.dp)
            }
            Row(Modifier.align(Alignment.BottomEnd).padding(start = 116.dp, end = 20.dp, bottom = 4.dp)
                .then(rememberControlGlass(colors.elevatedSurfaceBg))
                .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.breeze_emblem), null,
                    modifier = Modifier.size(16.dp), tint = BreezeTheme.accentText)
                Spacer(Modifier.width(6.dp))
                Text("Breeze", color = colors.textPrimary, fontSize = 14.sp, maxLines = 1,
                    fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp)
            }
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp)) {
            Text(DeveloperProfileMeta.NAME, color = colors.textPrimary, fontSize = 29.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            Text(DeveloperProfileMeta.ROLE, color = colors.textSecondary, fontSize = 14.sp,
                lineHeight = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            Text(DeveloperProfileMeta.BIO, color = colors.textPrimary.copy(alpha = 0.86f),
                fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun ProfileSection(
    title: String,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = BreezeTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.45).sp, fontSize = 19.sp)
        if (description != null) {
            Spacer(Modifier.height(5.dp))
            Text(description, color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).then(rememberPanelGlass(22.dp)),
            content = content)
    }
}

@Composable
private fun LinkDivider() {
    HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = BreezeTheme.colors.divider)
}

@Composable
private fun DeveloperLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    copyLabel: String? = null,
    copied: Boolean = false,
    onCopy: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = BreezeTheme.colors
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open $title", onClick = onClick)
        .heightIn(min = 76.dp).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).then(rememberControlGlass(colors.elevatedSurfaceBg)),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.textPrimary, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(subtitle, color = colors.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    if (copied) uiText(R.string.ui_copied_alt) else uiText(R.string.ui_copy_x1, copyLabel),
                    tint = if (copied) BreezeTheme.accentText else colors.textSecondary,
                    modifier = Modifier.size(34.dp).then(rememberControlGlass(colors.elevatedSurfaceBg))
                        .padding(8.dp))
            }
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp).size(17.dp))
    }
}

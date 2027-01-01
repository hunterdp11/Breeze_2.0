package com.dpx.breeze.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.ui.components.touchAction
import com.dpx.breeze.ui.theme.BreezeAccentPalettes
import com.dpx.breeze.ui.theme.BreezeAmoledBackground
import com.dpx.breeze.ui.theme.BreezeBackground
import com.dpx.breeze.ui.theme.BreezeLightBackground
import com.dpx.breeze.ui.theme.BreezeTheme

// Picker headers are already separate from the list. Keep its edges clear during a fling.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PickerScroll(
    modifier: Modifier,
    arrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        Column(modifier.verticalScroll(rememberScrollState()).wrapContentWidth()
            .widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = arrangement, content = content)
    }
}

@Composable
internal fun PickerMark(selected: Boolean) {
    val c = BreezeTheme.colors
    Box(Modifier.size(20.dp).then(if (selected) Modifier.background(c.textPrimary, CircleShape)
        else Modifier.border(1.dp, c.borderStrong, CircleShape)), contentAlignment = Alignment.Center) {
        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = c.dialogBg)
    }
}

@Composable
internal fun PickerRow(
    title: String, detail: String, selected: Boolean, theme: String? = null, onClick: () -> Unit
) {
    val c = BreezeTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = if (theme == null) 56.dp else 74.dp)
        .clip(shape).background(if (selected) c.textPrimary.copy(.07f) else Color.Transparent)
        .selectable(selected, role = Role.RadioButton, onClick = if (selected) onClick else touchAction(onClick))
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (theme != null) {
            ThemeSample(theme)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp, lineHeight = 22.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
            if (detail.isNotBlank() && !detail.equals(title, ignoreCase = true)) {
                Text(detail, color = c.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        PickerMark(selected)
    }
}

@Composable
private fun ThemeSample(mode: String) {
    val c = BreezeTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Canvas(Modifier.size(48.dp, 52.dp).clip(shape).border(1.dp, c.borderStrong, shape)) {
        val u = 1.dp.toPx()
        fun preview(bg: Color, ink: Color) {
            drawRect(bg)
            drawRoundRect(ink, Offset(7f, 8f) * u, Size(20f * u, 3f * u), CornerRadius(1.5f * u))
            drawRoundRect(ink.copy(.14f), Offset(7f, 16f) * u, Size(34f * u, 19f * u), CornerRadius(4f * u))
            drawRoundRect(ink.copy(.60f), Offset(7f, 40f) * u, Size(26f * u, 3f * u), CornerRadius(1.5f * u))
            drawCircle(ink, 2f * u, Offset(39f, 41.5f) * u)
        }
        if (mode == "light" || mode == "system") preview(BreezeLightBackground, BreezeBackground)
        if (mode == "system") clipRect(left = center.x) { preview(BreezeBackground, Color.White) }
        if (mode == "dark") preview(BreezeBackground, Color.White)
        if (mode == "amoled") preview(BreezeAmoledBackground, Color.White)
    }
}

@Composable
internal fun AccentChoices(selectedId: String, select: (String) -> Unit) {
    val c = BreezeTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth.value / fontScale >= 284f) 2 else 1
        val rows = remember(columns) { BreezeAccentPalettes.all.chunked(columns) }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { options ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    options.forEach { option ->
                        val selected = option.id == selectedId
                        Column(Modifier.weight(1f).fillMaxHeight().clip(shape)
                            .background(c.textPrimary.copy(if (selected) .065f else .025f))
                            .border(1.dp, if (selected) c.textPrimary else c.borderSubtle, shape)
                            .selectable(selected, role = Role.RadioButton, onClick = touchAction { select(option.id) })
                            .padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).padding(end = 10.dp).wrapContentWidth(Alignment.Start)
                                    .widthIn(max = 74.dp).fillMaxWidth().height(18.dp).clip(CircleShape)) {
                                    Spacer(Modifier.weight(2f).fillMaxHeight().background(option.primary))
                                    Spacer(Modifier.weight(1f).fillMaxHeight().background(option.secondary))
                                    Spacer(Modifier.weight(1f).fillMaxHeight().background(option.tertiary))
                                }
                                PickerMark(selected)
                            }
                            Text(option.name, color = c.textPrimary, fontSize = 14.sp, lineHeight = 19.sp,
                                fontWeight = FontWeight.Medium)
                        }
                    }
                    if (options.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

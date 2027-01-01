package com.dpx.breeze.ui.screens

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dpx.breeze.AppLanguage
import com.dpx.breeze.R
import com.dpx.breeze.ui.theme.BreezeTheme

@Composable
internal fun FirstLaunchLanguageScreen(current: String, onContinue: (String) -> Unit) {
    val colors = BreezeTheme.colors
    val context = LocalContext.current
    var choice by rememberSaveable { mutableStateOf(current.takeIf { it in AppLanguage.tags }.orEmpty()) }
    // Preview the copy locally. Changing the actual locale on every tap would restart the activity.
    val preview = remember(context, choice) {
        val locales = if (choice.isEmpty()) android.content.res.Resources.getSystem().configuration.locales
            else LocaleList.forLanguageTags(choice)
        context.createConfigurationContext(Configuration().apply { setLocales(locales) }).resources
    }
    val rows = remember { AppLanguage.tags.filter(String::isNotEmpty).chunked(2) }
    Box(Modifier.fillMaxSize().background(colors.scaffoldBg), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            PickerScroll(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.breeze_emblem), null, Modifier.size(30.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Breeze", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(26.dp))
                Text(preview.getString(R.string.ui_choose_a_language), color = colors.textPrimary,
                    fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp)
                Spacer(Modifier.height(22.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LanguageTile(preview.getString(R.string.ui_system_default), choice.isEmpty(),
                        Modifier.fillMaxWidth(), system = true) { choice = "" }
                    rows.forEach { pair ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { tag ->
                                LanguageTile(AppLanguage.name(tag), choice == tag,
                                    Modifier.weight(1f).fillMaxHeight()) { choice = tag }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            SetupContinueButton(preview.getString(R.string.ui_continue)) { onContinue(choice) }
        }
    }
}

@Composable
internal fun SetupContinueButton(label: String, onClick: () -> Unit) {
    val colors = BreezeTheme.colors
    Surface(onClick = onClick, shape = CircleShape, color = colors.textPrimary,
        contentColor = colors.scaffoldBg,
        modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().padding(horizontal = 22.dp)
            .padding(top = 12.dp, bottom = 18.dp)) {
        Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.width(10.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(19.dp))
        }
    }
}

@Composable
private fun LanguageTile(
    label: String, selected: Boolean, modifier: Modifier, system: Boolean = false, onSelect: () -> Unit
) {
    val colors = BreezeTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.heightIn(min = 60.dp).clip(shape)
            .background(colors.textPrimary.copy(if (selected) .07f else .025f))
            .border(1.dp, if (selected) colors.textPrimary else colors.borderSubtle, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (system) {
            Icon(Icons.Rounded.Language, null, Modifier.size(20.dp), tint = colors.textSecondary)
            Spacer(Modifier.width(10.dp))
        }
        Text(label, Modifier.weight(1f), color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp, lineHeight = 21.sp)
        Spacer(Modifier.width(6.dp))
        PickerMark(selected)
    }
}

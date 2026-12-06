@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.veyl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.FilterChip
import app.veyl.alert.WarningSound
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.theme.Sev
import app.veyl.ui.theme.ThemeMode
import app.veyl.ui.theme.ThemePrefs
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material3.RadioButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf

/** One adb call; works the same in Windows PowerShell, cmd and macOS/Linux shells. */
private const val DEVELOPER = "spido07"
private const val REPO_URL = "https://github.com/spido07/Telltale"
private const val COFFEE_URL = "https://buymeacoffee.com/salihpk013p"

private const val ADB_GRANT = "adb shell pm grant app.veyl android.permission.GET_APP_OPS_STATS"

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(s: VeylState, askNotifications: () -> Unit, openNotifications: () -> Unit = {}) {
    val ctx = LocalContext.current
    fun open(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text(L.s(app.veyl.R.string.settings_title), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) }
        item { SectionLabel(L.s(app.veyl.R.string.sec_setup)) }
        item {
            Group {
                Check(L.s(app.veyl.R.string.notifications), if (s.notificationsOn) L.s(app.veyl.R.string.notif_on) else L.s(app.veyl.R.string.notif_off), s.notificationsOn) { askNotifications() }
                Check(L.s(app.veyl.R.string.usage_access), if (s.usageAccess) L.s(app.veyl.R.string.usage_on)
                    else L.s(app.veyl.R.string.usage_off), s.usageAccess) {
                    open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
                Check(L.s(app.veyl.R.string.dnd_access), if (s.dndAccess) L.s(app.veyl.R.string.dnd_on) else L.s(app.veyl.R.string.dnd_off), s.dndAccess) {
                    open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
                Check(L.s(app.veyl.R.string.run_bg), (if (s.neverSleeping) L.s(app.veyl.R.string.run_bg_on) else L.s(app.veyl.R.string.run_bg_off)) +
                    (s.lastCheck?.let { L.s(app.veyl.R.string.last_check, app.veyl.ui.components.relTime(it).substringAfter(" · ")) } ?: ""), s.neverSleeping) {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }
            }
        }
        item { AdvancedSetup(s) }
        item { SectionLabel(L.s(app.veyl.R.string.sec_alerts)) }
        item {
            Group {
                Row(Modifier.fillMaxWidth().clickable { openNotifications() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L.s(app.veyl.R.string.notifications), style = MaterialTheme.typography.titleSmall)
                        Text(L.s(app.veyl.R.string.notif_summary, s.notifyPrefs.enabled.size, s.notifyPrefs.expectedAdded.size) +
                            if (s.notifyPrefs.quietEnabled) L.s(app.veyl.R.string.quiet_on_suffix) else "", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Toggle(L.s(app.veyl.R.string.respect_silent), L.s(app.veyl.R.string.respect_silent_sub), s.respectSilent, s::changeRespectSilent)
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.sec_sound)) }
        item {
            Group {
                Text(L.s(app.veyl.R.string.sound_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                // All sounds as one row of chips: tap to choose and hear it, tap the playing one again to stop it.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WarningSound.entries.forEach { w ->
                        val playing = s.playingSound == w
                        FilterChip(s.sound == w, { if (playing) s.previewSound(w) else s.chooseSound(w) }, { Text(w.label) },
                            leadingIcon = { Icon(if (playing) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                                if (playing) L.s(app.veyl.R.string.stop_sound, w.label) else L.s(app.veyl.R.string.play_sound, w.label), Modifier.size(18.dp)) },
                            shape = RoundedCornerShape(50))
                    }
                }
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.sec_appearance)) }
        item { Group { Appearance() } }
        item { SectionLabel(L.s(app.veyl.R.string.sec_language)) }
        item { Group { LanguagePicker() } }
        item { SectionLabel(L.s(app.veyl.R.string.sec_checking)) }
        item {
            Group {
                Text(L.s(app.veyl.R.string.realtime_title), style = MaterialTheme.typography.titleSmall)
                Text(L.s(app.veyl.R.string.realtime_body),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.sec_data)) }
        item {
            Group {
                Text(L.s(app.veyl.R.string.data_body),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                var confirm by remember { mutableStateOf(false) }
                TextButton(onClick = { confirm = true }) { Text(L.s(app.veyl.R.string.clear_history), color = Sev.red) }
                if (confirm) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text(L.s(app.veyl.R.string.clear_title)) },
                    text = {
                        Text(L.s(app.veyl.R.string.clear_body))
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirm = false
                            s.clearHistory()
                            Toast.makeText(ctx, L.s(app.veyl.R.string.history_cleared), Toast.LENGTH_SHORT).show()
                        }) { Text(L.s(app.veyl.R.string.clear), color = Sev.red) }
                    },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text(L.s(app.veyl.R.string.cancel)) } },
                )
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.sec_about)) }
        item {
            Group {
                val pi = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
                val updated = pi?.lastUpdateTime?.let { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it)) }
                Text(L.s(app.veyl.R.string.about_name, (pi?.versionName ?: "")), style = MaterialTheme.typography.titleSmall)
                Text(L.s(app.veyl.R.string.developed_by, DEVELOPER) + (updated?.let { L.s(app.veyl.R.string.updated_on, it) } ?: ""), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().clickable { open(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L.s(app.veyl.R.string.source_code), style = MaterialTheme.typography.titleSmall)
                        Text(REPO_URL.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth().clickable { open(Intent(Intent.ACTION_VIEW, Uri.parse(COFFEE_URL))) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L.s(app.veyl.R.string.buy_coffee), style = MaterialTheme.typography.titleSmall)
                        Text(COFFEE_URL.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(L.s(app.veyl.R.string.open_source), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.riseIn(60).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) { content() }
}

@Composable
private fun Check(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressClick(enabled = !ok || title == "Access history") { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // When a step turns green the tick pops in; until then the warning gently breathes a few times.
        val motion = LocalMotion.current
        val warn by finitePulse(ok, !ok, times = 3, periodMs = 1400)
        AnimatedContent(ok, label = "check", transitionSpec = {
            if (motion) (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.3f) + fadeIn()) togetherWith (scaleOut() + fadeOut())
            else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        }) { good ->
            Icon(if (good) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, Modifier.size(22.dp).graphicsLayer {
                val k = 1f + 0.18f * kotlin.math.sin(Math.PI * warn).toFloat(); scaleX = k; scaleY = k }, tint = if (good) Sev.green else Sev.amber)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Appearance() {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { m ->
            val on = ThemePrefs.mode == m
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(18.dp))
                .clickable { ThemePrefs.set(ctx, m) }.padding(horizontal = 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(when (m) { ThemeMode.SYSTEM -> Icons.Rounded.PhoneAndroid; ThemeMode.LIGHT -> Icons.Rounded.LightMode; ThemeMode.DARK -> Icons.Rounded.DarkMode },
                    null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when (m) { ThemeMode.SYSTEM -> L.s(app.veyl.R.string.theme_phone); ThemeMode.LIGHT -> L.s(app.veyl.R.string.theme_light); ThemeMode.DARK -> L.s(app.veyl.R.string.theme_dark) },
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(top = 6.dp),
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Text(when (m) { ThemeMode.SYSTEM -> L.s(app.veyl.R.string.theme_phone_sub); ThemeMode.LIGHT -> L.s(app.veyl.R.string.theme_light_sub); ThemeMode.DARK -> L.s(app.veyl.R.string.theme_dark_sub) },
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, set)
    }
}

/** Optional, for people with a computer: one extra permission adds the full access history. */
@Composable
private fun AdvancedSetup(s: VeylState) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(L.s(app.veyl.R.string.adv_title), style = MaterialTheme.typography.titleSmall)
                Text(if (s.grants.accessHistory) L.s(app.veyl.R.string.adv_on) else L.s(app.veyl.R.string.adv_off),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (open) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            Text(L.s(app.veyl.R.string.adv_body),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(ADB_GRANT, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 8.dp).clickable {
                    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", ADB_GRANT))
                    Toast.makeText(ctx, L.s(app.veyl.R.string.command_copied), Toast.LENGTH_SHORT).show()
                })
            Text(L.s(app.veyl.R.string.adv_hint), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Languages Telltale is translated into: the tag Android uses, and the name in that language. */
private val LANGUAGES = listOf("en" to "English", "hi" to "हिन्दी", "ta" to "தமிழ்", "ar" to "العربية", "es" to "Español", "in" to "Bahasa Indonesia")

@Composable
private fun LanguagePicker() {
    val ctx = LocalContext.current
    if (android.os.Build.VERSION.SDK_INT < 33) {
        Text(L.s(app.veyl.R.string.language_old_android), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val lm = ctx.getSystemService(android.app.LocaleManager::class.java)
    // Empty: follow the phone. Choosing one recreates the screen in that language.
    val current = lm.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()
    val options = listOf("" to L.s(app.veyl.R.string.language_phone)) + LANGUAGES
    fun isChosen(tag: String) = current == tag || (tag == "in" && current == "id")
    var open by remember { mutableStateOf(false) }
    // One row with the current language; the full list opens in a dialog, so the section stays short.
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(options.firstOrNull { isChosen(it.first) }?.second ?: options[0].second, style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(start = 12.dp))
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) androidx.compose.material3.AlertDialog(onDismissRequest = { open = false },
        title = { Text(L.s(app.veyl.R.string.sec_language)) },
        text = {
            Column {
                options.forEach { (tag, name) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                        open = false
                        lm.applicationLocales = if (tag.isEmpty()) android.os.LocaleList.getEmptyLocaleList() else android.os.LocaleList.forLanguageTags(tag)
                    }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = isChosen(tag), onClick = null)
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp),
                            fontWeight = if (isChosen(tag)) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text(L.s(app.veyl.R.string.cancel)) } })
}

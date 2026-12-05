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
private const val REPO_URL = "https://github.com/spido07/Veyl"

private const val ADB_GRANT = "adb shell \"pm grant app.veyl android.permission.GET_APP_OPS_STATS; pm grant app.veyl android.permission.BATTERY_STATS\""

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(s: VeylState, askNotifications: () -> Unit, openNotifications: () -> Unit = {}, openLinks: () -> Unit = {}) {
    val ctx = LocalContext.current
    fun open(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) }
        item { SectionLabel("Setup") }
        item {
            Group {
                Check("Notifications", if (s.notificationsOn) "Alerts can reach you" else "Tap to allow alerts", s.notificationsOn) { askNotifications() }
                Check("Usage access", if (s.usageAccess) "Veyl can tell which app used the camera or mic"
                    else "Tap, find Veyl and switch it on, so alerts can name the app", s.usageAccess) {
                    open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
                Check("Do Not Disturb access", if (s.dndAccess) "Alerts show even in Do Not Disturb" else "Tap, then switch on Veyl", s.dndAccess) {
                    open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
                Check("Battery unrestricted", (if (s.neverSleeping) "Your phone won't pause Veyl's checks" else "Tap and choose Allow, so checks keep running") +
                    (s.lastCheck?.let { " · last check " + app.veyl.ui.components.relTime(it).substringAfter(" · ") } ?: ""), s.neverSleeping) {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }
            }
        }
        item { AdvancedSetup(s) }
        item { SectionLabel("Alerts") }
        item {
            Group {
                Row(Modifier.fillMaxWidth().clickable { openNotifications() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Notifications", style = MaterialTheme.typography.titleSmall)
                        Text("${s.notifyPrefs.enabled.size} types on · ${s.notifyPrefs.expectedAdded.size} expected" +
                            if (s.notifyPrefs.quietEnabled) " · quiet hours on" else "", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Toggle("Respect silent mode", "Off: the warning plays even on Silent or Do Not Disturb, like an alarm.", s.respectSilent, s::changeRespectSilent)
            }
        }
        item { SectionLabel("Charge alarms") }
        item { ChargeAlarmsCard(s) }
        item { SectionLabel("Warning sound") }
        item {
            Group {
                Text("Plays at your alarm volume. Tap a sound to choose it.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                WarningSound.entries.forEachIndexed { i, w ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SoundRow(w.label, chosen = s.sound == w, playing = s.playingSound == w, choose = { s.chooseSound(w) }, play = { s.previewSound(w) })
                }
                Toggle("Spoken alerts", "Off by default. When on, a short English voice line follows the tone, e.g. " +
                    "\"An app read your contacts in the background\". Follows quiet hours and silent mode like the tone.", s.voiceOn, s::setVoice)
            }
        }
        item { SectionLabel("Appearance") }
        item { Group { Appearance() } }
        item { Group { Toggle("Button sounds", "A soft click on Fix, Manage, Stop and Check now.", s.buttonSounds, s::changeButtonSounds) } }
        item { SectionLabel("Link Guard") }
        item {
            Group {
                Text("Checks links for scams, look-alike addresses and IP loggers, entirely on this phone. " +
                    "Android only lets the app on screen read the clipboard, so Veyl checks a link when you:",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("Select text anywhere and choose \"Check with Veyl\"", "Share a link to Veyl",
                    "Tap the \"Check copied link\" Quick Settings tile (add it by editing your quick settings)",
                    "Open Veyl, if the setting below is on").forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp))
                }
                Toggle("Check copied links when Veyl opens", "Only links copied since the last check. A risky link shows a warning.",
                    s.linkCheckOnOpen, s::setLinkCheck)
                androidx.compose.material3.Button(onClick = openLinks, shape = RoundedCornerShape(50)) { Text("Open Link Guard") }
            }
        }
        item { SectionLabel("Checking") }
        item {
            Group {
                Toggle("Real-time protection", "Alerts within seconds when an app is given a permission, and checks app activity every minute. " +
                    "Shows a small permanent notification. Off: Veyl checks about every 15 minutes, so alerts can be 15–30 minutes late.",
                    s.fastMode, s::setFast)
            }
        }
        item { SectionLabel("Data") }
        item {
            Group {
                Text("History is kept on this phone for 90 days. Veyl has no internet permission, so nothing can leave the phone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                var confirm by remember { mutableStateOf(false) }
                TextButton(onClick = { confirm = true }) { Text("Clear history", color = Sev.red) }
                if (confirm) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Clear all history?") },
                    text = {
                        Text("This deletes everything Veyl has recorded on this phone: app and permission changes, camera, mic and data use, " +
                            "and battery readings (charts and the measured battery health start again). It can't be undone.\n\n" +
                            "Your settings and expected uses are kept.")
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirm = false
                            s.clearHistory()
                            Toast.makeText(ctx, "History cleared", Toast.LENGTH_SHORT).show()
                        }) { Text("Clear", color = Sev.red) }
                    },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
            }
        }
        item { SectionLabel("About") }
        item {
            Group {
                val pi = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
                val updated = pi?.lastUpdateTime?.let { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it)) }
                Text("Veyl: Privacy Guard ${pi?.versionName ?: ""}", style = MaterialTheme.typography.titleSmall)
                Text("Developed by $DEVELOPER" + (updated?.let { " · updated $it" } ?: ""), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().clickable { open(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Source code & updates", style = MaterialTheme.typography.titleSmall)
                        Text(REPO_URL.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Open source. Inter font under SIL Open Font License.", style = MaterialTheme.typography.labelMedium,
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
private fun SoundRow(name: String, chosen: Boolean, playing: Boolean, choose: () -> Unit, play: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = choose).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = chosen, onClick = choose)
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 4.dp),
            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal)
        IconButton(onClick = play) {
            Icon(if (playing) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle, if (playing) "Stop $name" else "Play $name",
                tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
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
                Text(when (m) { ThemeMode.SYSTEM -> "Phone"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" },
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(top = 6.dp),
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Text(when (m) { ThemeMode.SYSTEM -> "follows phone"; ThemeMode.LIGHT -> "always light"; ThemeMode.DARK -> "always dark" },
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

/** Optional, for people with a computer: two extra permissions add the full access history and per-app battery use. */
@Composable
private fun AdvancedSetup(s: VeylState) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Advanced: full access history", style = MaterialTheme.typography.titleSmall)
                Text(if (s.grants.accessHistory) "On: every camera and mic user is named; contacts, SMS, location and photo reads are tracked" else "Names every camera and mic user · needs a computer, once",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (open) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            Text("Android lets an app read the history of contacts, SMS, call log, location and photo use only after a one-time command from a computer " +
                "(Android's free platform-tools, with USB debugging on for a minute). Nothing is installed and nothing goes online. Run:",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(ADB_GRANT, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 8.dp).clickable {
                    ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", ADB_GRANT))
                    Toast.makeText(ctx, "Command copied", Toast.LENGTH_SHORT).show()
                })
            Text("Tap the command to copy it. You can switch USB debugging off again afterwards.", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

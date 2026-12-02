@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.veyl.ui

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

/** One adb call; works the same in Windows PowerShell, cmd and macOS/Linux shells. */
private const val DEVELOPER = "spido07"
private const val REPO_URL = "https://github.com/spido07/Veyl"

private const val ADB_GRANT = "adb shell \"pm grant app.veyl android.permission.GET_APP_OPS_STATS; pm grant app.veyl android.permission.BATTERY_STATS\""

@SuppressLint("BatteryLife")
@Composable
fun SettingsScreen(s: VeylState, askNotifications: () -> Unit, openNotifications: () -> Unit = {}) {
    val ctx = LocalContext.current
    fun open(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)) }
        item { SectionLabel("Setup") }
        item {
            Group {
                Check("Access history", if (s.grants.accessHistory) "On — Veyl can see background use of photos, mic, camera…"
                    else "Off. A computer is required, once: connect the phone by USB and run the command below. Tap to copy it.", s.grants.accessHistory) {
                    val cm = ctx.getSystemService(ClipboardManager::class.java)
                    cm.setPrimaryClip(ClipData.newPlainText("adb", ADB_GRANT))
                    Toast.makeText(ctx, "ADB command copied", Toast.LENGTH_SHORT).show()
                }
                if (!s.grants.accessHistory) Text(ADB_GRANT, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 34.dp, bottom = 8.dp))
                Check("Notifications", if (s.notificationsOn) "Alerts can reach you" else "Tap to allow alerts", s.notificationsOn) { askNotifications() }
                Check("Do Not Disturb access", if (s.dndAccess) "Alerts show even in Do Not Disturb" else "Tap, then switch on Veyl", s.dndAccess) {
                    open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
                Check("Never sleeping", (if (s.neverSleeping) "Samsung won't pause Veyl's checks" else "Tap to stop Samsung pausing Veyl") +
                    (s.lastCheck?.let { " · last check " + app.veyl.ui.components.relTime(it).substringAfter(" · ") } ?: ""), s.neverSleeping) {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                }
            }
        }
        item { SectionLabel("Alerts") }
        item {
            Group {
                Row(Modifier.fillMaxWidth().clickable { openNotifications() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Notifications", style = MaterialTheme.typography.titleSmall)
                        Text("${s.notifyPrefs.enabled.size} types on · ${s.notifyPrefs.mutedApps.size} muted apps" +
                            if (s.notifyPrefs.quietEnabled) " · quiet hours on" else "", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Toggle("Respect silent mode", "Off: the warning plays even on Silent or Do Not Disturb, like an alarm.", s.respectSilent, s::changeRespectSilent)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Warning sound", style = MaterialTheme.typography.titleSmall)
                        Text("Tap one to hear it and choose it. Uses your alarm volume.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = s::testSound, shape = RoundedCornerShape(50)) { Text("Test sound") }
                }
                FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WarningSound.entries.forEach { w ->
                        FilterChip(selected = s.sound == w, onClick = { s.chooseSound(w) }, label = { Text(w.label) },
                            leadingIcon = { Icon(if (s.sound == w) Icons.Rounded.CheckCircle else Icons.Rounded.MusicNote, null, Modifier.size(16.dp)) },
                            shape = RoundedCornerShape(50))
                    }
                }
                Toggle("Spoken alerts", "Off by default. When on, a short English voice line follows the tone, e.g. " +
                    "\"An app read your contacts in the background\". Follows quiet hours and silent mode like the tone.", s.voiceOn, s::setVoice)
            }
        }
        item { SectionLabel("Checking") }
        item {
            Group {
                Toggle("Fast mode", "Checks about every 2 minutes while the screen is on, and shows a small permanent notification. " +
                    "While the phone sleeps, checks continue about every 15 minutes. Uses more battery.",
                    s.fastMode, s::setFast)
            }
        }
        item { SectionLabel("Data") }
        item {
            Group {
                Text("History is kept on this phone for 90 days. Veyl has no internet permission, so nothing can leave the phone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = s::clearHistory) { Text("Clear history", color = Sev.red) }
            }
        }
        item { SectionLabel("About") }
        item {
            Group {
                val pi = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
                val updated = pi?.lastUpdateTime?.let { java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it)) }
                Text("Veyl ${pi?.versionName ?: ""}", style = MaterialTheme.typography.titleSmall)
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) { content() }
}

@Composable
private fun Check(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !ok || title == "Access history") { onClick() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, Modifier.size(22.dp), tint = if (ok) Sev.green else Sev.amber)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

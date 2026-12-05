package app.veyl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.veyl.alert.NotifyCategory
import app.veyl.ui.components.AppIcon
import app.veyl.ui.components.SectionLabel

private val PRIVACY = listOf(NotifyCategory.PHOTOS, NotifyCategory.CAMERA, NotifyCategory.MIC, NotifyCategory.SMS,
    NotifyCategory.CALL_LOG, NotifyCategory.CONTACTS, NotifyCategory.LOCATION, NotifyCategory.CLIPBOARD)
private val APPS = listOf(NotifyCategory.PERMISSION, NotifyCategory.NEW_APP, NotifyCategory.SPECIAL_ACCESS)
private val BATTERY = listOf(NotifyCategory.HEAT, NotifyCategory.UNPLUG)

@Composable
fun NotificationSettingsScreen(s: VeylState, back: () -> Unit) {
    val p = s.notifyPrefs
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Text("Choose what is worth interrupting you for. Everything else still appears in the Timeline. " +
                "Each app and type alerts at most once a day.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(4.dp, 8.dp))
        }
        listOf("Background use of your data" to PRIVACY, "Apps" to APPS, "Battery" to BATTERY).forEach { (title, cats) ->
            item { SectionLabel(title) }
            item {
                Group {
                    cats.forEachIndexed { i, c ->
                        ToggleRow(c.label, c.description, c in p.enabled) { s.setCategory(c, it) }
                        if (i < cats.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item { SectionLabel("Quiet hours") }
        item {
            Group {
                ToggleRow("Quiet hours", "Alerts still arrive, but without sound or vibration.", p.quietEnabled) { s.setQuiet(enabled = it) }
                if (p.quietEnabled) {
                    TimeStepper("From", p.quietStart) { s.setQuiet(start = it) }
                    TimeStepper("Until", p.quietEnd) { s.setQuiet(end = it) }
                }
            }
        }
        item { SectionLabel("Expected use") }
        item {
            Group {
                Text("Uses you marked \"I expected this\" are still recorded, but only unusual use notifies: much longer than usual, " +
                    "at night, with the screen off, or far more often. Camera and microphone are always checked until you mark them. " +
                    "Built-in system apps start as expected for other data only.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.expectedAdded.isEmpty()) Text("Nothing marked yet.", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                p.expectedAdded.sorted().forEach { k ->
                    val pkg = k.substringBeforeLast(':'); val cat = k.substringAfterLast(':')
                    val label = s.apps[pkg]?.label ?: s.label(pkg)
                    val kind = runCatching { app.veyl.alert.NotifyCategory.valueOf(cat).label }.getOrDefault(cat)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(pkg), label, 34.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { s.setExpected(pkg, cat, false) }) { Text("Remove") }
                    }
                }
            }
        }
        if (p.mutedApps.isNotEmpty()) item { SectionLabel("Muted apps") }
        if (p.mutedApps.isNotEmpty()) item {
            Group {
                p.mutedApps.sorted().forEach { pkg ->
                    val label = s.apps[pkg]?.label ?: pkg
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(pkg), label, 34.dp)
                        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        TextButton(onClick = { s.unmute(pkg) }) { Text("Unmute") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(horizontal = 14.dp, vertical = 8.dp)) { content() }
}

@Composable
private fun ToggleRow(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, set)
    }
}

@Composable
private fun TimeStepper(label: String, minutes: Int, set: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = { set((minutes - 30 + 1440) % 1440) }) { Icon(Icons.Rounded.Remove, "Earlier") }
        Text("%02d:%02d".format(minutes / 60, minutes % 60), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { set((minutes + 30) % 1440) }) { Icon(Icons.Rounded.Add, "Later") }
    }
}

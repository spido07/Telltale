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
private val APPS = listOf(NotifyCategory.PERMISSION, NotifyCategory.NEW_APP, NotifyCategory.SPECIAL_ACCESS, NotifyCategory.SCREEN)

@Composable
fun NotificationSettingsScreen(s: VeylState, back: () -> Unit) {
    val p = s.notifyPrefs
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(app.veyl.R.string.back)) }
                Text(L.s(app.veyl.R.string.notifications), style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Text(L.s(app.veyl.R.string.notif_intro),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(4.dp, 8.dp))
        }
        listOf(L.s(app.veyl.R.string.sec_bg_use) to PRIVACY, L.s(app.veyl.R.string.sec_apps) to APPS).forEach { (title, cats) ->
            item { SectionLabel(title) }
            item {
                Group {
                    cats.forEachIndexed { i, c ->
                        ToggleRow(c.title(), c.about(), c in p.enabled) { s.setCategory(c, it) }
                        if (i < cats.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.quiet_hours)) }
        item {
            Group {
                ToggleRow(L.s(app.veyl.R.string.quiet_hours), L.s(app.veyl.R.string.quiet_sub), p.quietEnabled) { s.setQuiet(enabled = it) }
                if (p.quietEnabled) {
                    TimeStepper(L.s(app.veyl.R.string.from), p.quietStart) { s.setQuiet(start = it) }
                    TimeStepper(L.s(app.veyl.R.string.until), p.quietEnd) { s.setQuiet(end = it) }
                }
            }
        }
        item { SectionLabel(L.s(app.veyl.R.string.expected_use)) }
        item {
            Group {
                Text(L.s(app.veyl.R.string.expected_body), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.expectedAdded.isEmpty()) Text(L.s(app.veyl.R.string.nothing_marked), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                p.expectedAdded.sorted().forEach { k ->
                    val pkg = k.substringBeforeLast(':'); val cat = k.substringAfterLast(':')
                    val label = s.apps[pkg]?.label ?: s.label(pkg)
                    val kind = runCatching { app.veyl.alert.NotifyCategory.valueOf(cat).title() }.getOrDefault(cat)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(pkg), label, 34.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { s.setExpected(pkg, cat, false) }) { Text(L.s(app.veyl.R.string.remove)) }
                    }
                }
            }
        }
        if (p.mutedApps.isNotEmpty()) item { SectionLabel(L.s(app.veyl.R.string.muted_apps)) }
        if (p.mutedApps.isNotEmpty()) item {
            Group {
                p.mutedApps.sorted().forEach { pkg ->
                    val label = s.apps[pkg]?.label ?: pkg
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(pkg), label, 34.dp)
                        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        TextButton(onClick = { s.unmute(pkg) }) { Text(L.s(app.veyl.R.string.unmute)) }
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
        IconButton(onClick = { set((minutes - 30 + 1440) % 1440) }) { Icon(Icons.Rounded.Remove, L.s(app.veyl.R.string.earlier)) }
        Text("%02d:%02d".format(minutes / 60, minutes % 60), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { set((minutes + 30) % 1440) }) { Icon(Icons.Rounded.Add, L.s(app.veyl.R.string.later)) }
    }
}

/** A notification type's name and explanation, in the chosen language. */
fun NotifyCategory.title(): String = when (this) {
    NotifyCategory.PHOTOS -> L.s(app.veyl.R.string.cat_photos)
    NotifyCategory.CAMERA -> L.s(app.veyl.R.string.cat_camera)
    NotifyCategory.MIC -> L.s(app.veyl.R.string.cat_mic)
    NotifyCategory.SMS -> L.s(app.veyl.R.string.cat_sms)
    NotifyCategory.CALL_LOG -> L.s(app.veyl.R.string.cat_call_log)
    NotifyCategory.CONTACTS -> L.s(app.veyl.R.string.cat_contacts)
    NotifyCategory.LOCATION -> L.s(app.veyl.R.string.cat_location)
    NotifyCategory.CLIPBOARD -> L.s(app.veyl.R.string.cat_clipboard)
    NotifyCategory.PERMISSION -> L.s(app.veyl.R.string.cat_permission)
    NotifyCategory.NEW_APP -> L.s(app.veyl.R.string.cat_new_app)
    NotifyCategory.SPECIAL_ACCESS -> L.s(app.veyl.R.string.cat_special)
    NotifyCategory.SCREEN -> L.s(app.veyl.R.string.cat_screen)
}

fun NotifyCategory.about(): String = when (this) {
    NotifyCategory.PHOTOS -> L.s(app.veyl.R.string.cat_photos_d)
    NotifyCategory.CAMERA -> L.s(app.veyl.R.string.cat_camera_d)
    NotifyCategory.MIC -> L.s(app.veyl.R.string.cat_mic_d)
    NotifyCategory.SMS -> L.s(app.veyl.R.string.cat_sms_d)
    NotifyCategory.CALL_LOG -> L.s(app.veyl.R.string.cat_call_log_d)
    NotifyCategory.CONTACTS -> L.s(app.veyl.R.string.cat_contacts_d)
    NotifyCategory.LOCATION -> L.s(app.veyl.R.string.cat_location_d)
    NotifyCategory.CLIPBOARD -> L.s(app.veyl.R.string.cat_clipboard_d)
    NotifyCategory.PERMISSION -> L.s(app.veyl.R.string.cat_permission_d)
    NotifyCategory.NEW_APP -> L.s(app.veyl.R.string.cat_new_app_d)
    NotifyCategory.SPECIAL_ACCESS -> L.s(app.veyl.R.string.cat_special_d)
    NotifyCategory.SCREEN -> L.s(app.veyl.R.string.cat_screen_d)
}

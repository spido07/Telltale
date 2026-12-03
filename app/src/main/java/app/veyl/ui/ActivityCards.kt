package app.veyl.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.veyl.ui.components.AppIcon
import app.veyl.ui.theme.Sev
import kotlinx.coroutines.delay

private fun openAppInfo(ctx: android.content.Context, pkg: String) = runCatching {
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun since(t: Long): String {
    val m = ((System.currentTimeMillis() - t) / 60_000).coerceAtLeast(0)
    return when { m < 1 -> "just started"; m < 60 -> "for $m min"; m < 1440 -> "for ${m / 60} h ${m % 60} min"; else -> "for ${m / 1440} days" }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) { content() }
}

/**
 * Apps running a background service right now (music, sync, navigation, VPN…). Android only lets the phone's own
 * system stop another app, so "Stop" opens the app's system page where Force stop is one tap.
 */
@Composable
fun RunningNowCard(s: VeylState) {
    val ctx = LocalContext.current
    // Fresh when the tab opens and every 15 s while it stays open (cheap: one read of the usage history).
    LaunchedEffect(Unit) { while (true) { s.refreshRunning(); delay(15_000) } }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (s.running.isEmpty()) MaterialTheme.colorScheme.outline else Sev.green))
            Text("  Running now", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (s.usageAccess) Text("${s.running.size} app${if (s.running.size == 1) "" else "s"}", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        if (!s.usageAccess) {
            Text("See which apps keep running in the background. Switch on Usage access for Veyl once; it stays on this phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }, Modifier.padding(top = 8.dp), shape = RoundedCornerShape(50)) { Text("Turn on Usage access") }
            return@Card
        }
        if (s.running.isEmpty()) {
            Text("No app is running a background service right now.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Card
        }
        Text("Tap Stop to open the app's page, then Force stop.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.running.entries.sortedBy { it.value }.forEach { (pkg, t) ->
            val label = s.apps[pkg]?.label ?: pkg
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(s.icon(pkg), label, 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text((if (pkg in s.trusted) "Trusted · " else "") + "running ${since(t)}", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { openAppInfo(ctx, pkg) }, shape = RoundedCornerShape(50)) { Text("Stop", color = Sev.red) }
            }
        }
    }
}

/** Apps not opened for 30+ days that still hold camera, location, SMS or similar: good candidates to remove. */
@Composable
fun SleepingAppsCard(s: VeylState, openApp: (String) -> Unit) {
    if (!s.usageAccess || s.sleeping.isEmpty()) return
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val turn by animatedTarget(if (open) 180f else 0f, 250)
    Card {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Bedtime, null, tint = Sev.amber, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("${s.sleeping.size} sleeping app${if (s.sleeping.size == 1) "" else "s"}", style = MaterialTheme.typography.titleMedium)
                Text("Not opened for a month, yet still allowed to use private data.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ExpandMore, if (open) "Hide" else "Show", Modifier.graphicsLayer { rotationZ = turn })
        }
        AnimatedVisibility(open) {
            Column {
                s.sleeping.forEach { a ->
                    val label = s.apps[a.pkg]?.label ?: a.pkg
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp).clickable { openApp(a.pkg) }, verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(a.pkg), label, 36.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text("${a.idleDays} days unused · ${a.permissions.joinToString()}", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        OutlinedButton(onClick = { openAppInfo(ctx, a.pkg) }, shape = RoundedCornerShape(50)) { Text("Review") }
                    }
                }
            }
        }
    }
}


private val kindWord = mapOf("PHOTOS" to "photos", "VIDEOS" to "videos", "CAMERA" to "camera", "MIC" to "microphone",
    "SMS" to "SMS", "CALL_LOG" to "call log", "CONTACTS" to "contacts", "LOCATION" to "location", "CLIPBOARD" to "clipboard")

/** Your week in privacy: which apps reached for private data most in the last 7 days, from Veyl's own records. */
@Composable
fun WeeklySummaryCard(s: VeylState) {
    val week = remember(s.events) { app.veyl.core.WeeklySummary.of(s.events, System.currentTimeMillis()) }
    // Trusted apps (the phone's own and the ones you trust) are left out, so the list shows apps worth a look.
    val trusted = s.trusted
    val shown = remember(week, trusted) { week.apps.filter { it.pkg !in trusted } }
    val hidden = week.apps.size - shown.size
    var open by remember { mutableStateOf(false) }
    Card {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("Your week in privacy", style = MaterialTheme.typography.titleMedium)
                Text(if (week.total == 0) "No app touched your private data in the last 7 days."
                    else "${week.total} private-data use${if (week.total == 1) "" else "s"} by ${week.apps.size} app${if (week.apps.size == 1) "" else "s"} · " +
                        "${week.alerts} alert${if (week.alerts == 1) "" else "s"} · ${week.installs} new app${if (week.installs == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (week.apps.isNotEmpty()) Icon(Icons.Rounded.ExpandMore, if (open) "Hide" else "Show",
                Modifier.graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp)) {
                if (shown.isEmpty()) Text("Only trusted apps used private data this week.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                shown.take(5).forEach { a ->
                    val label = s.apps[a.pkg]?.label ?: a.pkg
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(s.icon(a.pkg), label, 36.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(a.kinds.mapNotNull { kindWord[it] }.joinToString(", "), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${a.count}×", style = MaterialTheme.typography.titleSmall)
                            if (a.background > 0) Text("${a.background} in background", style = MaterialTheme.typography.labelSmall, color = Sev.amber)
                        }
                    }
                }
                if (hidden > 0) Text("$hidden trusted app${if (hidden == 1) "" else "s"} not shown", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

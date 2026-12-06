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
    return when { m < 1 -> L.s(app.veyl.R.string.since_started); m < 60 -> L.s(app.veyl.R.string.since_min, m.toInt()); m < 1440 -> L.s(app.veyl.R.string.since_h, (m / 60).toInt(), (m % 60).toInt()); else -> L.s(app.veyl.R.string.since_days, (m / 1440).toInt()) }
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
            Text("  " + L.s(app.veyl.R.string.running_now), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (s.usageAccess) Text(L.p(app.veyl.R.plurals.apps_count, s.running.size, s.running.size), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        if (!s.usageAccess) {
            Text(L.s(app.veyl.R.string.running_need_access),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }, Modifier.padding(top = 8.dp), shape = RoundedCornerShape(50)) { Text(L.s(app.veyl.R.string.turn_on_usage)) }
            return@Card
        }
        if (s.running.isEmpty()) {
            Text(L.s(app.veyl.R.string.running_none), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Card
        }
        Text(L.s(app.veyl.R.string.running_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.running.entries.sortedBy { it.value }.forEach { (pkg, t) ->
            val label = s.apps[pkg]?.label ?: pkg
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(s.icon(pkg), label, 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(L.s(app.veyl.R.string.running_for, since(t)), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { openAppInfo(ctx, pkg) }, shape = RoundedCornerShape(50)) { Text(L.s(app.veyl.R.string.stop), color = Sev.red) }
            }
        }
    }
}


private val kindWord get() = mapOf("PHOTOS" to L.s(app.veyl.R.string.kind_photos), "VIDEOS" to L.s(app.veyl.R.string.kind_videos), "CAMERA" to L.s(app.veyl.R.string.kind_camera), "MIC" to L.s(app.veyl.R.string.kind_mic),
    "SMS" to L.s(app.veyl.R.string.kind_sms), "CALL_LOG" to L.s(app.veyl.R.string.kind_call_log), "CONTACTS" to L.s(app.veyl.R.string.kind_contacts), "LOCATION" to L.s(app.veyl.R.string.kind_location), "CLIPBOARD" to L.s(app.veyl.R.string.kind_clipboard))

/** Seven small bars, one per day (today last, in full colour); the tallest day fills the height, a day with nothing shows a stub. */
@Composable
private fun WeekBars(daily: List<Int>, modifier: Modifier = Modifier) {
    val max = (daily.maxOrNull() ?: 0).coerceAtLeast(1)
    val grow by animatedTarget(1f, 700, 120)
    Row(modifier.fillMaxWidth().height(30.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        daily.forEachIndexed { i, n ->
            val h = if (n == 0) 3.dp else (30.dp * (n.toFloat() / max) * grow).coerceAtLeast(5.dp)
            Box(Modifier.weight(1f).height(h).clip(RoundedCornerShape(4.dp))
                .background(if (i == daily.lastIndex) MaterialTheme.colorScheme.primary
                    else if (n == 0) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)))
        }
    }
}

/** The week, inside the Today card: which apps reached for private data most in the last 7 days, from Telltale's own records. */
@Composable
fun WeekSection(s: VeylState) {
    val week = remember(s.events) { app.veyl.core.WeeklySummary.of(s.events, System.currentTimeMillis()) }
    // Built-in system apps are left out of the list (still counted), so it shows apps worth a look.
    val system = s.systemApps
    val shown = remember(week, system) { week.apps.filter { it.pkg !in system } }
    val hidden = week.apps.size - shown.size
    val today = startOfToday()
    val trend = remember(s.events, today) { app.veyl.core.WeekTrend.of(s.events, today, System.currentTimeMillis()) }
    val top = remember(shown) { shown.maxByOrNull { it.count } }
    var open by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(L.s(app.veyl.R.string.this_week), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(when (val w = week.line(s.grants.accessHistory)) {
                    is app.veyl.core.WeekLine.Uses -> listOfNotNull(L.p(app.veyl.R.plurals.week_uses, w.total, w.total) + (if (w.apps > 0) " " + L.p(app.veyl.R.plurals.week_by_apps, w.apps, w.apps) else ""),
                        L.p(app.veyl.R.plurals.week_alerts, w.alerts, w.alerts), L.p(app.veyl.R.plurals.week_new_apps, w.installs, w.installs)).joinToString(" · ")
                    app.veyl.core.WeekLine.NothingSeen -> L.s(app.veyl.R.string.week_nothing)
                    app.veyl.core.WeekLine.NoCameraOrMic -> L.s(app.veyl.R.string.week_no_cam)
                },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (week.apps.isNotEmpty()) Icon(Icons.Rounded.ExpandMore, if (open) L.s(app.veyl.R.string.hide) else L.s(app.veyl.R.string.show),
                Modifier.graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
        if (trend.daily.sum() > 0) WeekBars(trend.daily, Modifier.padding(top = 10.dp))
        // Against the 7 days before, on its own line so longer languages fit: fewer uses is good news (green), more is worth a look (amber).
        trend.changePercent?.let { p ->
            Text(when { p > 0 -> L.s(app.veyl.R.string.week_up, p); p < 0 -> L.s(app.veyl.R.string.week_down, -p); else -> L.s(app.veyl.R.string.week_same) },
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp),
                color = when { p > 0 -> Sev.amber; p < 0 -> Sev.green; else -> MaterialTheme.colorScheme.onSurfaceVariant })
        }
        if (trend.total > 0) {
            val parts = listOfNotNull(
                top?.let { L.s(app.veyl.R.string.week_top, s.apps[it.pkg]?.label ?: it.pkg, it.count) },
                trend.topKind?.let { k -> kindWord[k]?.let { L.s(app.veyl.R.string.week_top_kind, it) } })
            if (parts.isNotEmpty()) Text(parts.joinToString("  ·  "), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp)) {
                if (shown.isEmpty()) Text(L.s(app.veyl.R.string.week_only_system), style = MaterialTheme.typography.bodySmall,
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
                            if (a.background > 0) Text(L.s(app.veyl.R.string.in_background, a.background), style = MaterialTheme.typography.labelSmall, color = Sev.amber)
                        }
                    }
                }
                if (hidden > 0) Text(L.p(app.veyl.R.plurals.system_hidden, hidden, hidden), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

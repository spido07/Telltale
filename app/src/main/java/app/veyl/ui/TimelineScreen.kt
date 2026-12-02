@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.veyl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.alert.HeroState
import app.veyl.core.ChargeEstimator
import app.veyl.core.Event
import app.veyl.core.Severity
import app.veyl.data.Filter
import app.veyl.ui.components.EventCard
import app.veyl.ui.components.Ring
import app.veyl.ui.components.Stat
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun Event.matches(f: Filter) = when (f) {
    Filter.ALL -> true
    Filter.ALERTS -> severity == Severity.ALERT
    Filter.BACKGROUND -> kind == "access" && title.endsWith("in the background")
    Filter.PERMISSIONS -> kind in setOf("grant", "revoke", "special_on", "special_off")
    Filter.APPS -> kind in setOf("install", "update", "uninstall")
}

private fun dayLabel(t: Long): String {
    val today = startOfToday()
    return when {
        t >= today -> "Today"
        t >= today - 86_400_000L -> "Yesterday"
        else -> SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(t))
    }
}

@Composable
fun TimelineScreen(s: VeylState, openBattery: () -> Unit, openApp: (String) -> Unit) {
    var filter by remember { mutableStateOf(Filter.ALL) }
    val today = startOfToday()
    val todayEvents = s.events.filter { it.time >= today }
    val alerts = todayEvents.count { it.severity == Severity.ALERT }
    val shown = s.events.filter { it.matches(filter) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
                    contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Shield, null, tint = Color(0xFF14163A), modifier = Modifier.size(20.dp)) }
                Text("  Veyl", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { s.refresh(runCheck = true) }) { Icon(Icons.Rounded.Refresh, "Check now") }
            }
        }
        item {
            val state = if (!s.loaded) null else HeroState.of(alerts, s.grants.accessHistory, todayEvents.any { it.kind == "read_error" })
            Hero(s, alerts, state, openBattery)
        }
        if (s.loaded && !s.neverSleeping) item {
            // Without this exemption Samsung pauses the 15-minute check, so alerts only arrive when Veyl is opened.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp)).background(Sev.amberBg)
                .clickable {
                    runCatching {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Alerts may be delayed", style = MaterialTheme.typography.titleSmall, color = Sev.amber)
                    Text("Samsung is pausing Veyl's background checks. Tap and choose Allow so alerts arrive without opening the app.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(" ›", style = MaterialTheme.typography.titleLarge, color = Sev.amber)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(todayEvents.count { it.kind in setOf("install", "update", "uninstall") }.toString(), "apps changed", Modifier.weight(1f))
                Stat(todayEvents.count { it.kind in setOf("grant", "revoke", "special_on", "special_off") }.toString(), "permissions changed", Modifier.weight(1f))
                Stat(todayEvents.count { it.matches(Filter.BACKGROUND) }.toString(), "background accesses", Modifier.weight(1f))
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                items(Filter.entries) { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f },
                        label = { Text(f.name.lowercase().replaceFirstChar { it.uppercase() }) }, shape = RoundedCornerShape(50))
                }
            }
        }
        if (shown.isEmpty()) item {
            Text(if (s.checking) "Checking your phone…" else "Nothing here yet.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        shown.groupBy { dayLabel(it.time) }.forEach { (day, list) ->
            stickyHeader {
                Text(day.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
            }
            items(list, key = { it.key }) { e ->
                val label = e.pkg?.let { s.apps[it]?.label } ?: e.pkg ?: "Veyl"
                EventCard(e, s.icon(e.pkg), label, e.pkg?.takeIf { it in s.apps }?.let { p -> { openApp(p) } })
            }
        }
    }
}

@Composable
private fun Hero(s: VeylState, alerts: Int, state: HeroState?, openBattery: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), MaterialTheme.colorScheme.surfaceContainer)))
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), shape).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val warn = listOf(Color(0xFFFF8A7A), Sev.amber, Color(0xFFFF8A7A))
            val ringColors = when (state) {
                HeroState.ALERTS -> warn
                HeroState.CANT_READ, HeroState.SETUP_NEEDED -> listOf(Sev.amber, Sev.amber.copy(alpha = 0.6f), Sev.amber)
                HeroState.CLEAR -> listOf(Sev.green, Color(0xFF5CD6FF), Sev.green)
                null -> listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)
            }
            Ring(if (state == HeroState.ALERTS) (alerts / 5f).coerceIn(0.25f, 1f) else 1f, ringColors, Color.White.copy(alpha = 0.1f), 92.dp, 10.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (state) { HeroState.ALERTS -> "$alerts"; HeroState.CLEAR -> "✓"; null -> "…"; else -> "!" }, style = MaterialTheme.typography.displayMedium)
                    Text(when (state) { HeroState.ALERTS -> "ALERTS"; HeroState.CLEAR -> "CLEAR"; HeroState.CANT_READ -> "CHECK"; HeroState.SETUP_NEEDED -> "SETUP"; null -> "LOADING" },
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.size(16.dp))
            Column {
                Text(when (state) {
                    HeroState.ALERTS -> if (alerts == 1) "1 thing needs your attention today" else "$alerts things need your attention today"
                    HeroState.CANT_READ -> "Couldn't read access history today"
                    HeroState.SETUP_NEEDED -> "Finish setup to see background access"
                    HeroState.CLEAR -> "All clear today"
                    null -> "Checking your phone…"
                }, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(when (state) {
                    HeroState.ALERTS -> "Apps used private data in the background or gained powerful access."
                    HeroState.CANT_READ -> "App and permission changes are still tracked. Open Settings to check setup."
                    HeroState.SETUP_NEEDED -> "Access history is off: finish setup in Settings."
                    HeroState.CLEAR -> "No app used your private data in the background."
                    null -> "Reading app, permission and access changes."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        s.battery?.let { b ->
            Spacer(Modifier.height(14.dp))
            val by = ChargeEstimator.chargeBy(s.samples, System.currentTimeMillis())
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f))
                .clickable { openBattery() }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BatteryChargingFull, null, modifier = Modifier.size(18.dp), tint = Sev.green)
                Text(" ${b.level}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(" · %.1f °C · %s".format(b.tempC, ChargeEstimator.tempLabel(b.tempC)), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(when {
                    b.plugged -> "Charging ›"
                    by != null -> "Charge by " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(by)) + " ›"
                    else -> "Battery ›"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

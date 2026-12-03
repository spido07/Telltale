@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.veyl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import app.veyl.core.DailyBrief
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Link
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
    Filter.BACKGROUND -> (kind == "access" || kind == "sensor") && title.contains("in the background")
    Filter.PERMISSIONS -> kind in setOf("grant", "revoke", "special_on", "special_off")
    Filter.APPS -> kind in setOf("install", "update", "uninstall")
}

private val dayFormat = SimpleDateFormat("EEEE, d MMM", Locale.getDefault())

private fun dayLabel(t: Long, today: Long): String = when {
    t >= today -> "Today"
    t >= today - 86_400_000L -> "Yesterday"
    else -> dayFormat.format(Date(t))
}

/** Everything the Timeline derives from the event list, worked out once per data or filter change (not every frame). */
private class TimelineData(events: List<Event>, filter: Filter, val today: Long) {
    val todayEvents = events.filter { it.time >= today }
    val alerts = todayEvents.count { it.severity == Severity.ALERT }
    val appsChanged = todayEvents.count { it.kind in setOf("install", "update", "uninstall") }
    val permsChanged = todayEvents.count { it.kind in setOf("grant", "revoke", "special_on", "special_off") }
    val background = todayEvents.count { it.matches(Filter.BACKGROUND) }
    val readErrorToday = todayEvents.any { it.kind == "read_error" }
    val groups: List<Pair<String, List<Event>>> = events.filter { it.matches(filter) }.groupBy { dayLabel(it.time, today) }.toList()
}

@Composable
fun TimelineScreen(s: VeylState, openBattery: () -> Unit, openApp: (String) -> Unit, openLinks: () -> Unit = {}) {
    var filter by remember { mutableStateOf(Filter.ALL) }
    val today = startOfToday()
    val data = remember(s.events, filter, today) { TimelineData(s.events, filter, today) }
    val todayEvents = data.todayEvents
    val alerts = data.alerts
    val seen = remember { SeenKeys() }
    val spin by loopWhile(s.checking, 900)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.riseIn().size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(app.veyl.R.drawable.ic_logo_mark), "Veyl", Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Veyl", style = MaterialTheme.typography.headlineLarge)
                    Text("Privacy Guard", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = openLinks) { Icon(Icons.Rounded.Link, "Link Guard") }
                IconButton(onClick = { s.refresh(runCheck = true) }, enabled = !s.checking) {
                    Icon(Icons.Rounded.Refresh, if (s.checking) "Checking" else "Check now", Modifier.graphicsLayer { rotationZ = 360f * spin })
                }
            }
        }
        item {
            val state = if (!s.loaded) null else HeroState.of(alerts, s.grants.accessHistory, data.readErrorToday)
            Box(Modifier.riseIn(60)) { Hero(s, alerts, state, openBattery) }
        }
        if (s.loaded) item { Box(Modifier.riseIn(160)) { BriefCard(s, todayEvents) } }
        if (s.loaded) item { Box(Modifier.padding(top = 12.dp).riseIn(190)) { WeeklySummaryCard(s) } }
        if (s.loaded && !s.neverSleeping) item {
            // Without this exemption the phone may pause the 15-minute check, so alerts only arrive when Veyl is opened.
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
                    Text("Your phone may pause Veyl's background checks to save battery. Tap and choose Allow so alerts arrive without opening the app.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(" ›", style = MaterialTheme.typography.titleLarge, color = Sev.amber)
            }
        }
        if (s.loaded && !s.grants.accessHistory) item { Box(Modifier.padding(top = 12.dp)) { PrivacyDashboardCard() } }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(data.appsChanged.toString(), "apps changed", Modifier.weight(1f).riseIn(220))
                Stat(data.permsChanged.toString(), "permissions changed", Modifier.weight(1f).riseIn(280))
                Stat(data.background.toString(), "background accesses", Modifier.weight(1f).riseIn(340))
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
        if (data.groups.isEmpty()) item {
            Text(if (s.checking) "Checking your phone…" else "Nothing here yet.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        data.groups.forEach { (day, list) ->
            stickyHeader {
                Text(day.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
            }
            itemsIndexed(list, key = { _, e -> e.key }) { i, e ->
                val label = e.pkg?.let { s.apps[it]?.label } ?: e.pkg ?: "Veyl"
                // Slides in once per visit (staggered), and glides into place when a filter adds or removes cards.
                Box(Modifier.animateItem().enterOnce(seen, e.key, i)) {
                    EventCard(e, s.icon(e.pkg), label, e.pkg?.takeIf { it in s.apps }?.let { p -> { openApp(p) } })
                }
            }
        }
    }
}

@Composable
private fun Hero(s: VeylState, alerts: Int, state: HeroState?, openBattery: () -> Unit) {
    val motionAllowed = LocalMotion.current
    val shape = RoundedCornerShape(30.dp)
    val sweep by animatedTarget(1f, 1500, 450) // one light sweep across the card when it appears
    Column(Modifier.fillMaxWidth().clip(shape)
        .drawWithContent {
            drawContent()
            if (sweep > 0.001f && sweep < 0.999f) {
                val x = size.width * (sweep * 1.6f - 0.3f)
                drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent),
                    start = Offset(x - 140f, 0f), end = Offset(x + 140f, size.height)))
            }
        }
        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), MaterialTheme.colorScheme.surfaceContainer)))
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), shape).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val warn = listOf(Color(0xFFFF8A7A), Sev.amber, Color(0xFFFF8A7A))
            val ringColors = when (state) {
                HeroState.ALERTS -> warn
                HeroState.BASIC -> listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)
                HeroState.CANT_READ -> listOf(Sev.amber, Sev.amber.copy(alpha = 0.6f), Sev.amber)
                HeroState.CLEAR -> listOf(Sev.green, Color(0xFF5CD6FF), Sev.green)
                null -> listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)
            }
            Ring(if (state == HeroState.ALERTS) (alerts / 5f).coerceIn(0.25f, 1f) else 1f, ringColors, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), 92.dp, 10.dp,
                pulse = state == HeroState.ALERTS, spin = s.checking) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (state) { HeroState.ALERTS -> "${countUp(alerts, 700)}"; HeroState.CLEAR, HeroState.BASIC -> "✓"; null -> "…"; else -> "!" }, style = MaterialTheme.typography.displayMedium)
                    Text(when (state) { HeroState.ALERTS -> "ALERTS"; HeroState.CLEAR -> "CLEAR"; HeroState.CANT_READ -> "CHECK"; HeroState.BASIC -> "LIVE"; null -> "LOADING" },
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.size(16.dp))
            AnimatedContent(state, label = "hero", transitionSpec = {
                if (motionAllowed) (slideInVertically(tween(320)) { it / 3 } + fadeIn(tween(320))) togetherWith (slideOutVertically(tween(200)) { -it / 3 } + fadeOut(tween(200)))
                else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            }) { state ->
            Column {
                Text(when (state) {
                    HeroState.ALERTS -> if (alerts == 1) "1 thing needs your attention today" else "$alerts things need your attention today"
                    HeroState.CANT_READ -> "Couldn't read access history today"
                    HeroState.BASIC -> "Camera and mic are watched live"
                    HeroState.CLEAR -> "All clear today"
                    null -> "Checking your phone…"
                }, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(when (state) {
                    HeroState.ALERTS -> "Apps used private data in the background or gained powerful access."
                    HeroState.CANT_READ -> "App and permission changes are still tracked. Open Settings to check setup."
                    HeroState.BASIC -> "New apps, permissions and powerful access are tracked too."
                    HeroState.CLEAR -> "No app used your private data in the background."
                    null -> "Reading app, permission and access changes."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
        s.battery?.let { b ->
            Spacer(Modifier.height(14.dp))
            val by = remember(s.samples) { ChargeEstimator.chargeBy(s.samples, System.currentTimeMillis()) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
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

/**
 * "Today's brief": a few plain sentences about the day, written on this phone by rules over Veyl's own records
 * (no model, no internet). It types itself out once and the sparkle turns while it writes.
 */
@Composable
private fun BriefCard(s: VeylState, today: List<Event>) {
    val clock = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val lines = remember(today, s.battery, s.samples) {
        DailyBrief.build(today, s.battery, ChargeEstimator.chargeBy(s.samples, System.currentTimeMillis()),
            { p -> s.apps[p]?.label ?: p }, { t -> clock.format(Date(t)) })
    }
    val text = lines.joinToString(" ")
    val twinkle by animatedTarget(1f, 1600, 200)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), MaterialTheme.colorScheme.surfaceContainer)))
        .padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 360f * twinkle; val k = 1f + 0.25f * kotlin.math.sin(Math.PI * twinkle).toFloat(); scaleX = k; scaleY = k })
            Text("  Today's brief", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("made on this phone", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        TypewriterText(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * Android keeps the history of contacts, SMS, call log, location and photo reads to itself: no normal app can see it.
 * Veyl says so plainly and opens the phone's own Privacy dashboard (Android 12+), or privacy settings on older phones.
 */
@Composable
fun PrivacyDashboardCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
        Text("Contacts, SMS and location history", style = MaterialTheme.typography.titleSmall)
        Text("Android shows which apps read these only in its own Privacy dashboard. Veyl can't see that list without a one-time step on a computer (Settings › Advanced).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        androidx.compose.material3.FilledTonalButton(onClick = { openPrivacyDashboard(ctx) }, shape = RoundedCornerShape(50)) { Text("Open Privacy dashboard") }
    }
}

fun openPrivacyDashboard(ctx: android.content.Context) {
    val intents = buildList {
        if (android.os.Build.VERSION.SDK_INT >= 31) add(android.content.Intent("android.intent.action.REVIEW_PERMISSION_USAGE")) // Privacy dashboard
        add(android.content.Intent(android.provider.Settings.ACTION_PRIVACY_SETTINGS))
        add(android.content.Intent(android.provider.Settings.ACTION_SETTINGS))
    }
    intents.firstOrNull { runCatching { ctx.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
}

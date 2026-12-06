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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import app.veyl.core.Event
import app.veyl.core.AccessReview
import app.veyl.core.CheckStatus
import app.veyl.core.Overview
import app.veyl.core.OverviewKind
import app.veyl.core.OverviewLine
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import app.veyl.core.Severity
import app.veyl.core.matches
import app.veyl.data.Filter
import app.veyl.ui.components.EventCard
import app.veyl.ui.components.Ring
import app.veyl.ui.components.Stat
import app.veyl.ui.theme.Sev
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis



private fun dayLabel(t: Long, today: Long): String = when {
    t >= today -> L.s(app.veyl.R.string.today)
    t >= today - 86_400_000L -> L.s(app.veyl.R.string.yesterday)
    else -> SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(t))
}

/** Everything the Timeline derives from the event list, worked out once per data or filter change (not every frame). */
private class TimelineData(events: List<Event>, filter: Filter, val today: Long) {
    val todayEvents = events.filter { it.time >= today }
    // The same list the "Alerts today" screen shows, so the number and the list always agree.
    val alerts = app.veyl.core.TodayAlerts.of(events, today).size
    val readErrorToday = todayEvents.any { it.kind == "read_error" }
    val counts = app.veyl.core.filterCounts(todayEvents)
    val groups: List<Pair<String, List<Pair<Event, Int>>>> = app.veyl.core.SensorCollapse
        .collapse(events.filter { it.matches(filter) }) { t -> (t - today).floorDiv(86_400_000L) }
        .groupBy { dayLabel(it.first.time, today) }.toList()
}

@Composable
fun TimelineScreen(s: VeylState, openApp: (String) -> Unit, openApps: () -> Unit = {}) {
    var filter by remember { mutableStateOf(Filter.ALL) }
    val today = startOfToday()
    // Left open past midnight: reload once the day turns, so Today's review and This week move to the new day.
    androidx.compose.runtime.LaunchedEffect(today) {
        kotlinx.coroutines.delay((today + 86_400_000L - System.currentTimeMillis()).coerceAtLeast(1_000L) + 2_000L)
        s.refresh()
    }
    val data = remember(s.events, filter, today) { TimelineData(s.events, filter, today) }
    val todayEvents = data.todayEvents
    val alerts = data.alerts
    val seen = remember { SeenKeys() }
    val spin by loopWhile(s.checking, 900)
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The filter buttons' place in the list: header, main card, then the optional delay banner and a spacer.
    val chipsIndex = 3 + (if (s.loaded && !s.neverSleeping) 1 else 0)
    val showImportant = {
        filter = Filter.ALERTS
        // The newest important event sits right under the filter buttons.
        scope.launch { list.animateScrollToItem(chipsIndex) }
    }
    val showFilter = { f: Filter -> filter = f; scope.launch { list.animateScrollToItem(chipsIndex) }; Unit }

    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.riseIn().size(34.dp).clip(RoundedCornerShape(11.dp))
                    .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary))),
                    contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(app.veyl.R.drawable.ic_logo_mark), "Telltale", Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Telltale", style = MaterialTheme.typography.headlineLarge)
                    Text(L.s(app.veyl.R.string.app_tagline), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { s.refresh(runCheck = true) }, enabled = !s.checking) {
                    Icon(Icons.Rounded.Refresh, if (s.checking) L.s(app.veyl.R.string.checking) else L.s(app.veyl.R.string.check_now), Modifier.graphicsLayer { rotationZ = 360f * spin })
                }
            }
        }
        item {
            val state = if (!s.loaded) null else HeroState.of(alerts, s.grants.accessHistory, data.readErrorToday)
            Box(Modifier.riseIn(60)) { Hero(s, alerts, state, showFilter) { k -> when (k) {
                OverviewKind.ALERTS -> showImportant()
            } } }
        }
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
                    Text(L.s(app.veyl.R.string.delay_title), style = MaterialTheme.typography.titleSmall, color = Sev.amber)
                    Text(L.s(app.veyl.R.string.delay_body),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(" ›", style = MaterialTheme.typography.titleLarge, color = Sev.amber)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                items(Filter.entries) { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f },
                        label = { Text(when (f) { Filter.ALL -> L.s(app.veyl.R.string.filter_all); Filter.ALERTS -> L.s(app.veyl.R.string.filter_important); Filter.BACKGROUND -> L.s(app.veyl.R.string.filter_background); Filter.PERMISSIONS -> L.s(app.veyl.R.string.filter_permissions); Filter.APPS -> L.s(app.veyl.R.string.filter_apps) } + (data.counts[f]?.takeIf { f != Filter.ALL && it > 0 }?.let { " · $it" } ?: "")) },
                        shape = RoundedCornerShape(50))
                }
            }
        }
        if (data.groups.isEmpty()) item {
            Text(if (s.checking) L.s(app.veyl.R.string.checking_phone) else when (filter) {
                Filter.ALERTS -> L.s(app.veyl.R.string.empty_important)
                Filter.BACKGROUND -> L.s(app.veyl.R.string.empty_background)
                Filter.PERMISSIONS -> L.s(app.veyl.R.string.empty_permissions)
                Filter.APPS -> L.s(app.veyl.R.string.empty_apps)
                Filter.ALL -> L.s(app.veyl.R.string.empty_all)
            }, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        data.groups.forEach { (day, list) ->
            stickyHeader {
                Text(day.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
            }
            itemsIndexed(list, key = { _, p -> p.first.key }) { i, (e, count) ->
                val label = e.pkg?.let { s.apps[it]?.label } ?: e.pkg ?: "Telltale"
                // Slides in once per visit (staggered), and glides into place when a filter adds or removes cards.
                Box(Modifier.animateItem().enterOnce(seen, e.key, i)) {
                    if (e.kind == "sensor") SensorCard(s, e, count, label, openApp)
                    else EventCard(e, s.icon(e.pkg), label, e.pkg?.takeIf { it in s.apps }?.let { p -> { openApp(p) } })
                }
            }
        }
    }
}

@Composable
private fun Hero(s: VeylState, alerts: Int, state: HeroState?, show: (Filter) -> Unit, go: (OverviewKind) -> Unit) {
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
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(18.dp)) {
        Row(Modifier.clickable(enabled = state == HeroState.ALERTS) { go(OverviewKind.ALERTS) }, verticalAlignment = Alignment.CenterVertically) {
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
                    Text(when (state) { HeroState.ALERTS -> L.s(app.veyl.R.string.ring_alerts); HeroState.CLEAR -> L.s(app.veyl.R.string.ring_clear); HeroState.CANT_READ -> L.s(app.veyl.R.string.ring_check); HeroState.BASIC -> L.s(app.veyl.R.string.ring_clear); null -> L.s(app.veyl.R.string.ring_loading) },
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
                    HeroState.ALERTS -> L.p(app.veyl.R.plurals.hero_attention, alerts, alerts)
                    HeroState.CANT_READ -> L.s(app.veyl.R.string.hero_cant_read)
                    HeroState.BASIC -> L.s(app.veyl.R.string.hero_all_clear)
                    HeroState.CLEAR -> L.s(app.veyl.R.string.hero_all_clear)
                    null -> L.s(app.veyl.R.string.checking_phone)
                }, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(when (state) {
                    HeroState.ALERTS -> app.veyl.core.TodayAlerts.summary(app.veyl.core.TodayAlerts.of(s.events, startOfToday())) { first, n -> L.s(app.veyl.R.string.hero_more, first, n) }
                    HeroState.CANT_READ -> L.s(app.veyl.R.string.hero_cant_read_sub)
                    HeroState.BASIC -> L.s(app.veyl.R.string.hero_basic_sub)
                    HeroState.CLEAR -> L.s(app.veyl.R.string.hero_clear_sub)
                    null -> L.s(app.veyl.R.string.hero_loading_sub)
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
        // Today's review: three small tiles (alerts, camera & mic, changes). Coral only when there are alerts; tap a tile to see those events.
        if (state != null) {
            val today = startOfToday()
            val t = remember(s.events, today) { app.veyl.core.TodayStats.of(s.events, today) }
            Spacer(Modifier.height(14.dp))
            Text(L.s(app.veyl.R.string.todays_review), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            // Same height for all three, even when a longer language wraps one caption to two lines.
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewTile(Modifier.weight(1f), "$alerts", L.s(app.veyl.R.string.tile_alerts),
                    if (alerts > 0) Sev.red else Sev.green, if (alerts > 0) Sev.redBg else null) { go(OverviewKind.ALERTS) }
                ReviewTile(Modifier.weight(1f), "${t.camMic}×", L.s(app.veyl.R.string.tile_cam_mic),
                    if (t.camMic > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, null) { show(Filter.ALL) }
                ReviewTile(Modifier.weight(1f), "${t.changes}", L.s(app.veyl.R.string.tile_changes),
                    if (t.changes > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, null) {
                    show(if (t.permissionChanges > 0 || t.appChanges == 0) Filter.PERMISSIONS else Filter.APPS)
                }
            }
        }
        if (state != null) {
            androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            WeekSection(s)
        }
    }
}


/** One Today's review tile: a big number counting up, a one-line caption; [bg] tints the tile (null: the plain raised surface). */
@Composable
private fun ReviewTile(modifier: Modifier, value: String, label: String, color: Color, bg: Color?, onClick: () -> Unit) {
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(bg ?: MaterialTheme.colorScheme.surfaceContainerHigh)
        .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp)) {
        val n = value.takeWhile { it.isDigit() }.toIntOrNull()
        Text(if (n != null) "${countUp(n, 700)}" + value.drop(n.toString().length) else value,
            style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** A camera/mic use: two lines (who, then how long · screen · times today); opened, the details. */
@Composable
private fun SensorCard(s: VeylState, e: Event, count: Int, label: String, openApp: (String) -> Unit) {
    val sensor = e.key.split(':').getOrNull(1) ?: "CAMERA"
    val use = remember(s.sensorUses, e.key) { s.sensorUses.firstOrNull { it.pkg == e.pkg && it.sensor == sensor && it.time / 1000 == e.time / 1000 } }
    val summary = use?.let { app.veyl.core.SensorText.summary(it.copy(ongoing = e.key.endsWith(":live")), count) }
        ?: if (count > 1) L.s(app.veyl.R.string.times_today, count) else null
    val pkg = e.pkg
    EventCard(e, s.icon(pkg), label, pkg?.takeIf { it in s.apps }?.let { p -> { openApp(p) } }, summary, actions = null)
}

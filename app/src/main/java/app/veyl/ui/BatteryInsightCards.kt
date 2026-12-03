package app.veyl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.material.icons.rounded.TrendingDown
import app.veyl.core.AppDrain
import app.veyl.core.DrainAttribution
import app.veyl.core.DrainSpikes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.core.HealthMath
import app.veyl.core.HeatDetective
import app.veyl.core.LifeScore
import app.veyl.core.NightGuard
import app.veyl.core.NightVerdict
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val DAY = 86_400_000L
private const val QUARTER = 15 * 60_000L

@Composable
fun NightGuardCard(s: VeylState) {
    val (a, b) = NightGuard.lastNight(System.currentTimeMillis())
    val r = NightGuard.summarize(s.allSamples, s.events, a, b)
    InsightCard(Icons.Rounded.Bedtime, Color(0xFF8E8CFF), "Night Guard", "last night, 00:00–06:00", order = 0) {
        if (r == null) { Muted("Your first report appears after a night with Veyl running."); return@InsightCard }
        val (headline, color) = when (r.verdict) {
            NightVerdict.CHARGING -> "Charged overnight" to Sev.green
            NightVerdict.NORMAL -> "Lost ${r.dropPercent}% · normal" to Sev.green
            NightVerdict.MODERATE -> "Lost ${r.dropPercent}% · a bit high" to Sev.amber
            NightVerdict.HEAVY -> "Lost ${r.dropPercent}% · heavy drain" to Sev.red
        }
        Text(headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        r.perHour?.let { Muted("%.1f%% per hour while you slept. Idle phones usually lose under 1%% an hour.".format(it)) }
        Spacer(Modifier.height(4.dp))
        if (r.backgroundAccesses == 0) Muted("No app touched your private data in the background.")
        else Text("${r.backgroundAccesses} background data access${if (r.backgroundAccesses == 1) "" else "es"} by " +
            r.apps.take(4).joinToString(", ") { s.apps[it]?.label ?: it } + if (r.apps.size > 4) " +${r.apps.size - 4}" else "",
            style = MaterialTheme.typography.bodySmall, color = Sev.amber)
        val drain = DrainAttribution.window(s.power, a, b).take(4)
        if (drain.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Battery used overnight, by app", style = MaterialTheme.typography.labelMedium)
            drain.forEachIndexed { i, d -> DrainBar(s.apps[d.pkg]?.label ?: d.pkg, d, i, Color(0xFF8E8CFF)) }
        } else if (s.grants.batteryStats) Muted("A per-app breakdown appears after a night of battery readings.")
    }
}

/** Unplugged stretches where the battery fell fast, with the apps that used the most battery then. */
@Composable
fun SuddenDrainCard(s: VeylState) {
    val week = s.allSamples.filter { it.time >= System.currentTimeMillis() - 7 * DAY }
    val spikes = DrainSpikes.find(week)
    InsightCard(Icons.Rounded.TrendingDown, Sev.amber, "Sudden drain", "last 7 days, falling 8%+ an hour", order = 2) {
        if (spikes.isEmpty()) { Muted("No sudden drops this week."); return@InsightCard }
        val fmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        spikes.take(3).forEachIndexed { i, sp ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("−${sp.drop}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        color = if (sp.perHour >= 15) Sev.red else Sev.amber, modifier = Modifier.padding(end = 10.dp))
                    Text(fmt.format(Date(sp.start)) + " · %.0f%% an hour".format(sp.perHour), style = MaterialTheme.typography.bodyMedium)
                }
                val apps = DrainAttribution.window(s.power, sp.start - QUARTER, sp.end).take(3)
                if (apps.isEmpty()) Muted("No per-app battery readings for that time.")
                else apps.forEachIndexed { j, d -> DrainBar(s.apps[d.pkg]?.label ?: d.pkg, d, i * 3 + j, Sev.amber) }
            }
        }
        if (spikes.size > 3) Muted("+${spikes.size - 3} more")
    }
}

/** App name, mAh and share, with a bar that grows in the draw phase only (no relayout while it animates). */
@Composable
private fun DrainBar(name: String, d: AppDrain, index: Int, color: Color) {
    val motion = LocalMotion.current
    val frac = remember { Animatable(if (motion) 0f else d.share.toFloat()) }
    LaunchedEffect(d.share, motion) {
        frac.animateTo(d.share.toFloat(), motionSpec(motion, tween(700, 70 * index, FastOutSlowInEasing)))
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.padding(top = 4.dp)) {
        Row {
            Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f))
            Text("%.0f mAh · %d%%".format(d.mah, (d.share * 100).roundToInt()), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(track)
            .drawBehind { drawRoundRect(color, size = Size(size.width * frac.value, size.height), cornerRadius = CornerRadius(3.dp.toPx())) })
    }
}

@Composable
fun HeatDetectiveCard(s: VeylState) {
    val week = s.allSamples.filter { it.time >= System.currentTimeMillis() - 7 * DAY }
    val moments = HeatDetective.moments(week, s.events)
    InsightCard(Icons.Rounded.LocalFireDepartment, Sev.red, "Heat Detective", "last 7 days, above 40 °C", order = 3) {
        if (moments.isEmpty()) { Muted("No hot moments this week. Nice and cool."); return@InsightCard }
        val fmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        moments.take(3).forEach { m ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("%.1f°".format(m.peakC), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = if (m.peakC >= 43) Sev.red else Sev.amber, modifier = Modifier.padding(end = 10.dp))
                Column {
                    Text(fmt.format(Date(m.start)) + if (m.charging) " · while charging" else "", style = MaterialTheme.typography.bodyMedium)
                    // Prefer measured battery use around the hot moment; fall back to apps seen active then.
                    val heavy = DrainAttribution.window(s.power, m.start - QUARTER, m.end + QUARTER).take(3)
                    Muted(when {
                        heavy.isNotEmpty() -> "Using the most battery then: " +
                            heavy.joinToString(", ") { (s.apps[it.pkg]?.label ?: it.pkg) + " (%d%%)".format((it.share * 100).roundToInt()) }
                        m.suspects.isNotEmpty() -> "Active then: " + m.suspects.joinToString(", ") { s.apps[it]?.label ?: it }
                        else -> "No app activity seen around then"
                    })
                }
            }
        }
        if (moments.size > 3) Muted("+${moments.size - 3} more")
        if (moments.any { it.charging }) Muted("Tip: avoid gaming or navigation while charging — it's the hottest combination.")
    }
}

@Composable
fun LifeScoreCard(s: VeylState) {
    val month = s.allSamples.filter { it.time >= System.currentTimeMillis() - 30 * DAY }
    val h = LifeScore.habits(month)
    InsightCard(Icons.Rounded.Speed, Sev.green, "Battery Life Score", "your habits, last 30 days", order = 1) {
        if (h == null) { Muted("Needs about 6 hours of readings to score your habits."); return@InsightCard }
        val color = when { h.score >= 80 -> Sev.green; h.score >= 55 -> Sev.amber; else -> Sev.red }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${countUp(h.score)}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = color)
            Text(" / 100", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp))
        }
        val shown = countUp(h.score)
        LinearProgressIndicator(progress = { shown / 100f }, color = color, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        Habit("Time above 40 °C", h.heatPct, 5)
        Habit("Charging time spent at 95–100%", h.fullChargePct, 30)
        Habit("Time below 15%", h.deepPct, 5)
        val days = month.takeIf { it.size >= 2 }?.let { (it.maxOf { x -> x.time } - it.minOf { x -> x.time }).toDouble() / DAY } ?: 0.0
        val perDay = if (days >= 1) HealthMath.cycles(month) / days else 0.0
        val hi = s.batteryHealth
        val months = LifeScore.monthsTo80(hi?.maxCapacity, hi?.androidCycles, perDay)
        Spacer(Modifier.height(6.dp))
        Text(when {
            months == null -> "Reaching 80% capacity: Veyl needs a day of readings to project this."
            months == 0.0 -> "Capacity is already below 80% — a battery replacement will bring back full days."
            else -> "At this pace, capacity reaches 80% around " +
                SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(System.currentTimeMillis() + (months * 30.44 * DAY).toLong())) +
                " (about ${months.roundToInt()} months)."
        }, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Habit(label: String, pct: Int, okBelow: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("$pct%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = if (pct <= okBelow) Sev.green else Sev.amber)
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))

@Composable
private fun InsightCard(icon: ImageVector, color: Color, title: String, sub: String, order: Int = 0, content: @Composable () -> Unit) {
    Column(Modifier.riseIn(delayMs = 70 * order).fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp), tint = color)
            }
            Column(Modifier.padding(start = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}

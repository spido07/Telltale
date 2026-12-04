package app.veyl.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.core.ChargeEstimator
import app.veyl.ui.components.LineChart
import app.veyl.ui.components.Ring
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private fun dur(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60} h ${m % 60} m" else "$m min" }

@Composable
fun BatteryScreen(s: VeylState, openHealth: () -> Unit = {}) {
    val b = s.battery
    val now = System.currentTimeMillis()
    val day = s.samples.filter { it.time >= now - 86_400_000L }
    val by = ChargeEstimator.chargeBy(s.samples, now)
    val dailyUse = ChargeEstimator.dailyUsePercent(s.samples)
    val target = ChargeEstimator.targetPercent(dailyUse)
    // Live current for the top card and the Live power card, every 2 s while the Battery tab is open.
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { s.readLivePower(); kotlinx.coroutines.delay(2_000) } }
    val liveMa = kotlin.math.abs(app.veyl.core.LivePower.milliamps(s.liveCurrentRaw)).takeIf { it > 0 }
    val pace = app.veyl.core.TimeLeft.pacePerHour(if (b?.plugged == false) liveMa else null, s.fullMah,
        ChargeEstimator.usualPerHour(s.samples.filter { it.time >= now - 7 * 86_400_000L }))
    val emptyIn = b?.let { if (it.plugged) null else app.veyl.core.TimeLeft.untilLevel(it.level, 0, pace) }
    val lowAt = b?.let { if (it.plugged) null else app.veyl.core.TimeLeft.untilLevel(it.level, ChargeEstimator.LOW_LEVEL, pace) }?.let { now + it } ?: by
    val fullIn = b?.let { if (!it.plugged) null else s.chargeLeftMs ?: app.veyl.core.TimeLeft.chargeFull(it.level, liveMa, s.fullMah) }
    val to80 = b?.let { if (!it.plugged) null else app.veyl.core.TimeLeft.chargeTo(it.level, 80, liveMa, s.fullMah) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text("Battery", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)) }
        if (b == null) { item { Text("Reading battery…") }; return@LazyColumn }
        item {
            val shape = RoundedCornerShape(30.dp)
            // While charging: energy bubbles rise through the card, a comet circles the ring and the bolt beats.
            val flow by loopWhile(b.plugged, 2600)
            val beat by loopWhile(b.plugged, 1100)
            Row(Modifier.riseIn().fillMaxWidth().clip(shape)
                .background(Brush.linearGradient(listOf(Sev.green.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainer)))
                .drawBehind {
                    if (b.plugged) for (i in 0 until 7) {
                        val t = (flow + i / 7f) % 1f
                        val x = size.width * (0.08f + 0.84f * ((i * 0.37f) % 1f))
                        val y = size.height * (1.05f - 1.1f * t)
                        drawCircle(Sev.green.copy(alpha = 0.22f * kotlin.math.sin(Math.PI * t).toFloat()), radius = (3 + (i % 3) * 2).dp.toPx(), center = Offset(x, y))
                    }
                }
                .border(1.dp, Sev.green.copy(alpha = 0.25f), shape).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(b.level / 100f, listOf(Sev.green, Color(0xFF5CD6FF), Sev.green), MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), 118.dp, 12.dp, spin = b.plugged) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${countUp(b.level, 1100)}%", style = MaterialTheme.typography.displayLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (b.plugged) Icon(Icons.Rounded.Bolt, null, tint = Sev.green, modifier = Modifier.size(12.dp).graphicsLayer {
                                val k = 1f + 0.35f * kotlin.math.sin(Math.PI * beat).toFloat(); scaleX = k; scaleY = k })
                            Text(if (b.plugged) "CHARGING" else "ON BATTERY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.size(16.dp))
                Column {
                    val clock = SimpleDateFormat("h:mm a", Locale.getDefault())
                    Text(when {
                        b.plugged -> if (fullIn != null) "FULL IN" else "STATUS"
                        emptyIn != null -> "TIME LEFT"
                        else -> "CHARGE BY"
                    }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(when {
                        b.plugged -> fullIn?.let { dur(it) } ?: "Charging"
                        emptyIn != null -> dur(emptyIn)
                        else -> "Learning…"
                    }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    Text(when {
                        b.plugged && to80 != null -> "80% in ${dur(to80)}. Unplug at $target% to slow battery wear."
                        b.plugged -> "Unplug at $target% to slow battery wear."
                        emptyIn != null && lowAt != null -> "Charge by ${clock.format(Date(lowAt))}, when it reaches ${ChargeEstimator.LOW_LEVEL}%."
                        else -> "Veyl needs about an hour of readings off the charger to estimate this."
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            val tiles = listOf(
                Tile(Icons.Rounded.Thermostat, "Temperature", "%.1f".format(b.tempC), "°C", ChargeEstimator.tempLabel(b.tempC),
                    when (ChargeEstimator.tempLabel(b.tempC)) { "Hot" -> Sev.red; "Warm" -> Sev.amber; else -> Sev.green }),
                Tile(Icons.Rounded.Favorite, "Health", s.batteryHealth?.maxCapacity?.toString() ?: "—", if (s.batteryHealth?.maxCapacity != null) "%" else "",
                    "Battery Health ›", when { (s.batteryHealth?.maxCapacity ?: 100) >= 80 -> Sev.green; (s.batteryHealth?.maxCapacity ?: 100) >= 70 -> Sev.amber; else -> Sev.red },
                    onClick = openHealth),
                Tile(Icons.Rounded.Bolt, "Voltage", s.voltage?.let { "%.2f".format(it) } ?: "—", "V", if (b.plugged) "plugged in" else "on battery",
                    MaterialTheme.colorScheme.onSurfaceVariant),
                Tile(Icons.Rounded.Whatshot, "Hottest seen", s.allSamples.maxOfOrNull { it.tempC }?.let { "%.1f".format(it) } ?: "—", "°C",
                    "recorded by Veyl", if ((s.allSamples.maxOfOrNull { it.tempC } ?: 0.0) > 42) Sev.red else MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Column(Modifier.padding(top = 10.dp)) {
                tiles.chunked(2).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { c, t -> TileView(t, Modifier.weight(1f).riseIn(120 + 70 * (r * 2 + c))) }
                    }
                }
            }
        }
        item {
            Column(Modifier.riseIn(380).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
                Row { Text("Battery level", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("last 24 h", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Spacer(Modifier.height(8.dp))
                if (day.size < 2) Text("Building your chart — a reading is taken every 15 minutes.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                else LineChart(day.map { it.time to it.level.toFloat() }, Sev.green)
                if (day.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    Row { Text("Temperature", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text("%.0f–%.0f °C".format(day.minOf { it.tempC }, day.maxOf { it.tempC }), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Spacer(Modifier.height(8.dp))
                    LineChart(day.map { it.time to it.tempC.toFloat() }, Sev.amber, 60.dp, 20f, 50f)
                }
            }
        }
        item { LivePowerCard(s) }
        item { SectionLabel("Charging history") }
        item { ChargeSessionsCard(s) }
        item { SectionLabel("Insights") }
        item { NightGuardCard(s) }
        item { LifeScoreCard(s) }
        item { SuddenDrainCard(s) }
        item { HeatDetectiveCard(s) }
        item { ExportCard(s) }
        item { SectionLabel("Tips") }
        item {
            Tip(Icons.Rounded.Power, Sev.green, "Charge to $target% — it covers your day",
                (dailyUse?.let { "Your usual day uses about $it%. " } ?: "") + "Stopping at 80% slows battery wear. Turn on Battery protection in Settings › Battery.")
        }
        if (s.topApps.isNotEmpty()) item {
            Tip(Icons.Rounded.Apps, Sev.amber, "Top battery users since last charge",
                s.topApps.joinToString(" · ") { (name, pct) -> "$name ${"%.0f".format(pct)}%" })
        }
    }
}

private data class Tile(val icon: ImageVector, val key: String, val value: String, val unit: String, val tag: String, val tagColor: Color, val onClick: (() -> Unit)? = null)

@Composable
private fun TileView(t: Tile, modifier: Modifier) {
    val tag by animateColorAsState(t.tagColor, tween(600), label = "tag")
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .then(if (t.onClick != null) Modifier.pressClick { t.onClick.invoke() } else Modifier).padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(t.icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(" ${t.key}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text(t.value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Text(" ${t.unit}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(t.tag, style = MaterialTheme.typography.labelMedium, color = tag,
            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(tag.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun Tip(icon: ImageVector, color: Color, title: String, body: String) {
    Row(Modifier.riseIn(80).fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(13.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = color)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

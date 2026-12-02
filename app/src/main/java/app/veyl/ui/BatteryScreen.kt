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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text("Battery", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)) }
        if (b == null) { item { Text("Reading battery…") }; return@LazyColumn }
        item {
            val shape = RoundedCornerShape(30.dp)
            Row(Modifier.fillMaxWidth().clip(shape)
                .background(Brush.linearGradient(listOf(Sev.green.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainer)))
                .border(1.dp, Sev.green.copy(alpha = 0.25f), shape).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(b.level / 100f, listOf(Sev.green, Color(0xFF5CD6FF), Sev.green), Color.White.copy(alpha = 0.08f), 118.dp, 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${b.level}%", style = MaterialTheme.typography.displayLarge)
                        Text(if (b.plugged) "CHARGING" else "ON BATTERY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.size(16.dp))
                Column {
                    val clock = SimpleDateFormat("h:mm a", Locale.getDefault())
                    Text(if (b.plugged) (if (s.chargeLeftMs != null) "FULL IN" else "STATUS") else "CHARGE BY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(when {
                        b.plugged -> s.chargeLeftMs?.let { dur(it) } ?: "Charging"
                        by != null -> clock.format(Date(by))
                        else -> "Learning…"
                    }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    Text(when {
                        b.plugged -> "Unplug at $target% to slow battery wear."
                        by != null -> "About ${dur(by - now)} left at your usual pace."
                        else -> "Veyl needs about 2 hours of readings off the charger to estimate this."
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            val tiles = listOf(
                Tile(Icons.Rounded.Thermostat, "Temperature", "%.1f".format(b.tempC), "°C", ChargeEstimator.tempLabel(b.tempC),
                    when (ChargeEstimator.tempLabel(b.tempC)) { "Hot" -> Sev.red; "Warm" -> Sev.amber; else -> Sev.green }),
                Tile(Icons.Rounded.Favorite, "Health", s.batteryHealth?.maxCapacity?.toString() ?: "—", if (s.batteryHealth?.maxCapacity != null) "%" else "",
                    "Battery Health ›", when { (s.batteryHealth?.maxCapacity ?: 100) >= 90 -> Sev.green; (s.batteryHealth?.maxCapacity ?: 100) >= 80 -> Sev.amber; else -> Sev.red },
                    onClick = openHealth),
                Tile(Icons.Rounded.Bolt, "Voltage", s.voltage?.let { "%.2f".format(it) } ?: "—", "V", if (b.plugged) "plugged in" else "on battery",
                    MaterialTheme.colorScheme.onSurfaceVariant),
                Tile(Icons.Rounded.Whatshot, "Hottest seen", s.allSamples.maxOfOrNull { it.tempC }?.let { "%.1f".format(it) } ?: "—", "°C",
                    "recorded by Veyl", if ((s.allSamples.maxOfOrNull { it.tempC } ?: 0.0) > 42) Sev.red else MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Column(Modifier.padding(top = 10.dp)) {
                tiles.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { TileView(it, Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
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
        item { SectionLabel("Insights") }
        item { NightGuardCard(s) }
        item { LifeScoreCard(s) }
        item { HeatDetectiveCard(s) }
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
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .then(if (t.onClick != null) Modifier.clickable { t.onClick.invoke() } else Modifier).padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(t.icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(" ${t.key}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text(t.value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Text(" ${t.unit}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(t.tag, style = MaterialTheme.typography.labelMedium, color = t.tagColor,
            modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(t.tagColor.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun Tip(icon: ImageVector, color: Color, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(13.dp)) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = color)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

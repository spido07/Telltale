package app.veyl.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.alert.NotifyCategory
import app.veyl.core.ChargeSessions
import app.veyl.core.LivePower
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun ToolCard(icon: ImageVector, color: Color, title: String, sub: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(22.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Text("  $title", style = MaterialTheme.typography.titleMedium)
        }
        sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

/** Watts and milliamps going in or out right now, refreshed every 2 s while the card is on screen. */
@Composable
fun LivePowerCard(s: VeylState) {
    val b = s.battery ?: return
    val ma = LivePower.milliamps(s.liveCurrentRaw)
    val w = LivePower.watts(s.liveCurrentRaw, s.voltage)
    // Some phones report charging current as negative; the plug state decides the direction.
    val dir = if (b.plugged) "Charging" else "Using"
    ToolCard(Icons.Rounded.Bolt, if (b.plugged) Sev.green else MaterialTheme.colorScheme.primary, "Live power") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Metric(w?.let { "%.1f".format(it) } ?: "—", "W", dir, Modifier.weight(1f))
            Metric(if (ma == 0) "—" else "${kotlin.math.abs(ma)}", "mA", "current", Modifier.weight(1f))
            Metric(s.voltage?.let { "%.2f".format(it) } ?: "—", "V", "voltage", Modifier.weight(1f))
        }
        if (b.plugged) ChargerVerdictRow(app.veyl.core.ChargerCheck.verdict(s.chargeReadings, b.level, b.tempC))
    }
}

/** One word on how good the charger and cable are, with a plain reason. */
@Composable
private fun ChargerVerdictRow(v: app.veyl.core.ChargerVerdict) {
    val (color, title, sub) = when (v.speed) {
        app.veyl.core.ChargeSpeed.FAST -> Triple(Sev.green, "Fast charger", "Your charger and cable are working well.")
        app.veyl.core.ChargeSpeed.NORMAL -> Triple(Sev.green, "Normal charging", "A standard charger. Fine for overnight.")
        app.veyl.core.ChargeSpeed.SLOW -> Triple(Sev.amber, "Slow charging", "Try a stronger charger or a shorter, better cable.")
        app.veyl.core.ChargeSpeed.VERY_SLOW -> Triple(Sev.red, "Very slow", "The cable or charger may be faulty, or this is a computer's USB port.")
        null -> if (v.limited) Triple(MaterialTheme.colorScheme.onSurfaceVariant, "Charging slowed on purpose",
            "Near full or warm, the phone charges gently to protect the battery. Check again below 80%.")
            else Triple(MaterialTheme.colorScheme.onSurfaceVariant, "Checking your charger…", "Keep it plugged in for about 20 seconds.")
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.12f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (v.peakW > 0) Text("best %.1f W".format(v.peakW), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Metric(value: String, unit: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(" $unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Charge window (unplug at the upper limit, plug in at the lower one) and the heat alarm, with their limits. */
@Composable
fun ChargeAlarmsCard(s: VeylState) {
    val p = s.notifyPrefs
    ToolCard(Icons.Rounded.Alarm, Sev.amber, "Charge alarms", "Keeping the battery between 20% and 80% and away from heat makes it last longer.") {
        AlarmRow("Charge window", "Unplug at ${p.chargeHigh}%, plug in at ${p.chargeLow}%", NotifyCategory.UNPLUG in p.enabled) { s.setCategory(NotifyCategory.UNPLUG, it) }
        Stepper("Unplug at", "${p.chargeHigh}%", { s.setChargeLimits(high = p.chargeHigh - 5) }, { s.setChargeLimits(high = p.chargeHigh + 5) })
        Stepper("Plug in at", "${p.chargeLow}%", { s.setChargeLimits(low = p.chargeLow - 5) }, { s.setChargeLimits(low = p.chargeLow + 5) })
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        AlarmRow("Heat alarm", "Warns when the battery passes ${p.heatLimit} °C", NotifyCategory.HEAT in p.enabled) { s.setCategory(NotifyCategory.HEAT, it) }
        Stepper("Warn above", "${p.heatLimit} °C", { s.setChargeLimits(heat = p.heatLimit - 1) }, { s.setChargeLimits(heat = p.heatLimit + 1) })
    }
}

@Composable
private fun AlarmRow(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, set)
    }
}

@Composable
private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = minus) { Icon(Icons.Rounded.Remove, "Lower") }
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
        IconButton(onClick = plus) { Icon(Icons.Rounded.Add, "Higher") }
    }
}

/** The last charges: from what level to what level, how long, and how fast. */
@Composable
fun ChargeSessionsCard(s: VeylState) {
    val sessions = remember(s.allSamples) { ChargeSessions.from(s.allSamples).take(6) }
    val fmt = remember { SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault()) }
    ToolCard(Icons.Rounded.History, MaterialTheme.colorScheme.primary, "Charge history",
        if (sessions.isEmpty()) "Your charges appear here after Veyl has seen one (it takes a reading every 15 minutes)." else null) {
        sessions.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${c.fromLevel}% → ${c.toLevel}%" + if (c.ongoing) "  · now" else "", style = MaterialTheme.typography.titleSmall)
                    val mins = (c.end - c.start) / 60_000
                    Text("${fmt.format(Date(c.start))} · ${if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("%.0f%%/h".format(c.percentPerHour), style = MaterialTheme.typography.titleSmall,
                    color = if (c.percentPerHour >= 40) Sev.green else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Saves the whole battery history as a CSV file wherever the user picks (no storage permission needed). */
@Composable
fun ExportCard(s: VeylState) {
    val ctx = LocalContext.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) s.exportBatteryCsv(uri) { ok -> Toast.makeText(ctx, if (ok) "Battery history saved" else "Couldn't save the file", Toast.LENGTH_SHORT).show() }
    }
    ToolCard(Icons.Rounded.SaveAlt, MaterialTheme.colorScheme.secondary, "Save battery history",
        "Every reading Veyl kept (up to 90 days) as a spreadsheet file. It stays on your phone unless you share it.") {
        FilledTonalButton(onClick = { save.launch("veyl-battery-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv") },
            shape = RoundedCornerShape(50)) { Text("Save as CSV") }
    }
}

package app.veyl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.core.HealthMath
import app.veyl.core.PeakPerformance
import app.veyl.ui.components.Ring
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HealthScreen(s: VeylState, back: () -> Unit) {
    val h = s.batteryHealth
    val max = h?.maxCapacity
    val peak = HealthMath.peak(max)
    val color = when (peak) { PeakPerformance.NORMAL -> Sev.green; PeakPerformance.DEGRADED -> Sev.red; PeakPerformance.UNKNOWN -> Sev.amber }
    val cycles = HealthMath.cycles(s.allSamples)
    val since = s.allSamples.minOfOrNull { it.time }
    val hottest = s.allSamples.maxOfOrNull { it.tempC }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Battery Health", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Text("Phone batteries, like all rechargeable batteries, are consumable parts that become less effective as they age.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        }
        // Maximum capacity hero
        item {
            val shape = RoundedCornerShape(30.dp)
            Row(Modifier.fillMaxWidth().clip(shape)
                .background(Brush.linearGradient(listOf(color.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceContainer)))
                .border(1.dp, color.copy(alpha = 0.25f), shape).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring((max ?: 0) / 100f, listOf(color, Color(0xFF5CD6FF), color), Color.White.copy(alpha = 0.08f), 112.dp, 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(max?.let { "$it%" } ?: "—", style = MaterialTheme.typography.displayMedium)
                        Text("CAPACITY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.size(16.dp))
                Column {
                    Text("Maximum Capacity", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text("How much charge the battery holds compared to when it was new. Lower capacity means fewer hours per charge.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
                Text("Peak Performance Capability", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(when (peak) {
                    PeakPerformance.NORMAL -> "Your battery is currently supporting normal peak performance."
                    PeakPerformance.DEGRADED -> "Your battery's health is significantly degraded. A replacement at a Samsung service centre would restore full performance and battery life."
                    PeakPerformance.UNKNOWN -> "Veyl is still measuring. Keep using the phone off the charger; the reading appears once the battery is above 20%."
                }, style = MaterialTheme.typography.bodyMedium, color = color)
                if (max != null) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { max / 100f }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHigh, drawStopIndicator = {})
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text("0%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text("80% service level", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("  100%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionLabel("Details") }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 14.dp)) {
                Line("Capacity when new", h?.designMah?.let { "$it mAh" })
                Line("Capacity now (full charge)", h?.fullMah?.let { "≈ $it mAh" })
                Line("Condition", h?.condition)
                Line("Charge cycles", h?.androidCycles?.toString()
                    ?: since?.let { if (cycles < 0.1) "Counting since ${ageText(it)}" else "≈ %.1f in %s".format(cycles, ageText(it)) })
                Line("Temperature now", s.battery?.let { "%.1f °C".format(it.tempC) })
                Line("Hottest seen by Veyl", hottest?.let { "%.1f °C".format(it) }, last = true)
            }
        }
        item { SectionLabel("Keep it healthy") }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Turn on Battery protection (Settings › Battery) to stop at 80%.",
                    "Avoid charging while gaming or in hot places; heat ages a battery fastest.",
                    "Prefer the wired 25 W charger over wireless; wireless charging runs warmer.",
                    "Try to keep it between 20% and 80% day to day.",
                ).forEach { Text("•  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item {
            Text("Capacity is estimated from the battery's fuel gauge (charge counter) against its design capacity, averaged over many readings. " +
                "It can differ by a few percent from Samsung's own figure.",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp, 14.dp))
        }
    }
}

private fun ageText(since: Long): String {
    val days = ((System.currentTimeMillis() - since) / 86_400_000L).toInt()
    return if (days < 1) "today" else "$days day${if (days == 1) "" else "s"}"
}

@Composable
private fun Line(key: String, value: String?, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(key, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value ?: "Not available", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

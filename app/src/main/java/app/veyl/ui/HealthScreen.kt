package app.veyl.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.veyl.core.HealthMath
import app.veyl.core.HealthSource
import app.veyl.ui.components.Ring
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.theme.Sev

/** Battery Health: one number you can read at a glance, where it came from, and the details on request. */
@Composable
fun HealthScreen(s: VeylState, back: () -> Unit) {
    val h = s.batteryHealth
    val pct = h?.maxCapacity
    val color = when { pct == null -> MaterialTheme.colorScheme.primary; pct >= 90 -> Sev.green; pct >= 80 -> Sev.green
        pct >= 70 -> Sev.amber; else -> Sev.red }
    var details by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Battery Health", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            val shape = RoundedCornerShape(30.dp)
            Column(Modifier.riseIn().padding(top = 8.dp).fillMaxWidth().clip(shape)
                .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.20f), MaterialTheme.colorScheme.surfaceContainer)))
                .border(1.dp, color.copy(alpha = 0.25f), shape).padding(vertical = 26.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Ring((pct ?: 0) / 100f, listOf(color, color.copy(alpha = 0.7f), color), MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), 170.dp, 14.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(pct?.let { "${countUp(it)}%" } ?: "—", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraBold)
                        Text(pct?.let { HealthMath.word(it) } ?: "Measuring", style = MaterialTheme.typography.titleMedium, color = color)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(when {
                    pct != null -> "Your battery holds about $pct% of the charge it held when it was new."
                    h?.designMah == null && h?.fullMah != null -> "Your battery holds about ${h.fullMah} mAh when full. Add its capacity when new to see the health percentage."
                    else -> "Veyl is measuring. A first figure appears once the battery is above 50%, and it gets exact after the level has moved by 10 points a couple of times."
                }, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                Text(when (h?.source) {
                    HealthSource.SYSTEM -> "Reported by your phone"
                    HealthSource.MEASURED -> "Measured by Veyl · ${h.readings} readings"
                    HealthSource.ESTIMATE -> "First estimate · gets more exact as you use your phone"
                    else -> "No reading yet"
                }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp))
                if (h?.designMah == null) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = { ask = true }, shape = RoundedCornerShape(50)) { Text("Add capacity when new") }
                }
            }
        }
        item {
            Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().clickable { details = !details }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Details", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, if (details) "Hide details" else "Show details", Modifier.graphicsLayer { rotationZ = if (details) 180f else 0f })
                }
                AnimatedVisibility(details) {
                    Column(Modifier.padding(horizontal = 14.dp)) {
                        val hottest = s.allSamples.maxOfOrNull { it.tempC }
                        val cycles = HealthMath.cycles(s.allSamples)
                        Line("Capacity when new", h?.designMah?.let { "$it mAh" + when (h.designFrom) { "you" -> " (yours)"; "profile" -> " (Android)"; else -> "" } }) { ask = true }
                        Line("Capacity now (full)", h?.fullMah?.let { "≈ $it mAh" })
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val since = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime }.getOrNull()
                            ?.let { java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(it)) } }
                        // The battery's own count (Android 14+) covers the phone's whole life; Veyl's count starts at install.
                        Line("Charge cycles", h?.androidCycles?.let { "$it · since new" }
                            ?: "≈ %.1f · since %s".format(cycles, since ?: "Veyl was installed"))
                        if (h?.androidCycles == null) Text(
                            "This phone doesn't share its lifetime cycle count with apps, so Veyl counts from the day it was installed. " +
                                "Your phone's own count since new is usually in Settings › Battery › Battery information.",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable {
                                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_POWER_USAGE_SUMMARY)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }.padding(bottom = 10.dp))
                        Line("Condition", h?.condition)
                        Line("Temperature now", s.battery?.let { "%.1f °C".format(it.tempC) })
                        Line("Hottest seen by Veyl", hottest?.let { "%.1f °C".format(it) }, last = true)
                    }
                }
            }
        }
        item { SectionLabel("Keep it healthy") }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Keep it between 20% and 80% day to day. Many phones have a setting to stop charging at 80% or 85%.",
                    "Heat ages a battery fastest: avoid charging while gaming, in the sun or under a pillow.",
                    "Wired charging runs cooler than wireless.",
                ).forEach { Text("•  $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item {
            Text((if (h?.source == HealthSource.SYSTEM) "This figure comes from your phone's own battery report. "
                else "Measured from the battery's own charge counter: how much charge goes in or out while the level moves by 10 points or more. ") +
                "Everything stays on this phone.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(4.dp, 14.dp))
        }
    }
    if (ask) DesignDialog(h?.designMah, { ask = false }) { s.setDesignCapacity(it); ask = false }
}

@Composable
private fun DesignDialog(current: Int?, dismiss: () -> Unit, save: (Int) -> Unit) {
    var text by remember { mutableStateOf(current?.toString() ?: "") }
    val value = text.toIntOrNull()
    AlertDialog(onDismissRequest = dismiss, title = { Text("Capacity when new") },
        text = {
            Column {
                Text("Find it on the box or your phone's spec page, for example 5000 mAh.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(text, { t -> text = t.filter { it.isDigit() }.take(5) }, singleLine = true, suffix = { Text("mAh") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = value != null && value !in 1000..20_000)
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(save) }, enabled = value != null && value in 1000..20_000) { Text("Save") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun Line(key: String, value: String?, last: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(key, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value ?: "Not available", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
    }
    if (!last) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

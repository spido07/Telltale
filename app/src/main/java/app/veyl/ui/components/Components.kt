package app.veyl.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.veyl.core.Event
import app.veyl.core.Severity
import app.veyl.ui.theme.Sev
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Ring(progress: Float, colors: List<Color>, track: Color, size: Dp, stroke: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = s)
            drawArc(Brush.sweepGradient(colors), -90f, 360f * progress.coerceIn(0.02f, 1f), false, Offset(inset, inset), arcSize, style = s)
        }
        content()
    }
}

@Composable
fun SeverityChip(sev: Severity) {
    val (fg, bg, label) = when (sev) {
        Severity.ALERT -> Triple(Sev.red, Sev.redBg, "Alert")
        Severity.NOTICE -> Triple(Sev.amber, Sev.amberBg, "Notice")
        Severity.NORMAL -> Triple(Sev.green, Sev.greenBg, "Normal")
    }
    Text(label, color = fg, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
fun AppIcon(icon: ImageBitmap?, fallback: String, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.size(size))
        else Text(fallback.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
    }
}

fun relTime(t: Long, now: Long = System.currentTimeMillis()): String {
    val d = (now - t) / 60_000
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))
    return when {
        d < 1 -> "$clock · just now"
        d < 60 -> "$clock · $d min ago"
        d < 24 * 60 -> "$clock · ${d / 60} h ago"
        else -> SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(t))
    }
}

@Composable
fun EventCard(e: Event, icon: ImageBitmap?, label: String, onOpen: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    val alert = e.severity == Severity.ALERT
    val shape = RoundedCornerShape(22.dp)
    var m = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape)
    m = if (alert) m.background(Brush.horizontalGradient(listOf(Sev.redBg, MaterialTheme.colorScheme.surfaceContainer)))
        .border(1.dp, Sev.red.copy(alpha = 0.3f), shape)
    else m.background(MaterialTheme.colorScheme.surfaceContainer)
    Row(m.clickable { open = !open }.padding(12.dp).animateContentSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(icon, label)
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SeverityChip(e.severity)
                Text(relTime(e.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (open) {
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(10.dp)) {
                    Text(e.details.ifBlank { "No extra details." }, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (onOpen != null) {
                        Spacer(Modifier.height(6.dp))
                        Text("Open app details ›", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpen() })
                    }
                }
            }
        }
    }
}

@Composable
fun LineChart(values: List<Pair<Long, Float>>, color: Color, height: Dp = 80.dp, minY: Float = 0f, maxY: Float = 100f) {
    Canvas(Modifier.fillMaxWidth().height(height)) {
        if (values.size < 2) return@Canvas
        val t0 = values.first().first; val t1 = values.last().first
        val span = (t1 - t0).coerceAtLeast(1).toFloat()
        fun pt(p: Pair<Long, Float>) = Offset((p.first - t0) / span * size.width,
            size.height - ((p.second - minY) / (maxY - minY)).coerceIn(0f, 1f) * size.height)
        val line = Path().apply { values.forEachIndexed { i, p -> val o = pt(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        val fill = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) { content() }
}

@Composable
fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

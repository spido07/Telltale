package app.veyl.ui.components

import app.veyl.ui.L

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import app.veyl.ui.LocalMotion
import app.veyl.ui.animatedTarget
import app.veyl.ui.countUp
import app.veyl.ui.finitePulse
import app.veyl.ui.loopWhile
import app.veyl.ui.pressClick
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
/**
 * Progress ring. It sweeps in from empty on first show and glides to each new value. [pulse] sends a few
 * expanding halos (an alert); [spin] runs a light comet around the ring while something is happening (checking,
 * charging). All of it is drawn in the draw phase and stops in Battery Saver.
 */
fun Ring(progress: Float, colors: List<Color>, track: Color, size: Dp, stroke: Dp, pulse: Boolean = false, spin: Boolean = false,
         content: @Composable () -> Unit) {
    val p by animatedTarget(progress.coerceIn(0.02f, 1f), 1200)
    val halo by finitePulse(pulse, pulse, times = 3, periodMs = 1400)
    val turn by loopWhile(spin, 1600)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            if (halo > 0f) drawCircle(colors.first().copy(alpha = 0.45f * (1f - halo)), radius = this.size.minDimension / 2 * (0.92f + 0.22f * halo),
                style = Stroke(stroke.toPx() * (1.2f - halo)))
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = s)
            drawArc(Brush.sweepGradient(colors), -90f, 360f * p, false, Offset(inset, inset), arcSize, style = s)
            if (spin) {
                val start = -90f + 360f * turn
                drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.6f), Color.Transparent)),
                    start, 50f, false, Offset(inset, inset), arcSize, style = s)
            }
        }
        content()
    }
}

@Composable
fun SeverityChip(sev: Severity) {
    val (fg, bg, label) = when (sev) {
        Severity.ALERT -> Triple(Sev.red, Sev.redBg, L.s(app.veyl.R.string.sev_alert))
        Severity.NOTICE -> Triple(Sev.amber, Sev.amberBg, L.s(app.veyl.R.string.sev_notice))
        Severity.NORMAL -> Triple(Sev.green, Sev.greenBg, L.s(app.veyl.R.string.sev_normal))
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
        d < 1 -> L.s(app.veyl.R.string.just_now, clock)
        d < 60 -> L.s(app.veyl.R.string.min_ago, clock, d.toInt())
        d < 24 * 60 -> L.s(app.veyl.R.string.h_ago, clock, (d / 60).toInt())
        else -> SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(t))
    }
}

@Composable
fun EventCard(e: Event, icon: ImageBitmap?, label: String, onOpen: (() -> Unit)?, summary: String? = null,
              actions: (@Composable () -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    val motion = LocalMotion.current
    val alert = e.severity == Severity.ALERT
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(if (motion) 250 else 0), label = "chevron")
    val dot by finitePulse(e.key, alert && System.currentTimeMillis() - e.time < 3_600_000, times = 4, periodMs = 1200)
    val shape = RoundedCornerShape(22.dp)
    var m = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape)
    m = m.background(MaterialTheme.colorScheme.surfaceContainer)
    Row(m.pressClick { open = !open }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box {
            AppIcon(icon, label)
            // A fresh alert (last hour) breathes a red dot a few times so it catches the eye, then rests.
            if (alert) Canvas(Modifier.size(12.dp).align(Alignment.TopEnd)) {
                if (dot > 0f) drawCircle(Sev.red.copy(alpha = 0.5f * (1f - dot)), radius = this.size.minDimension / 2 * (1f + dot))
                drawCircle(Sev.red, radius = this.size.minDimension / 3)
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(e.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ExpandMore, if (open) L.s(app.veyl.R.string.hide_details) else L.s(app.veyl.R.string.show_details), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn })
            }
            // Camera/mic: how long, screen on or off, how many times today, right under the title.
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (alert) SeverityChip(e.severity)
                Text(relTime(e.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AnimatedVisibility(open,
                enter = if (motion) expandVertically(tween(260)) + fadeIn(tween(260, 60)) else EnterTransition.None,
                exit = if (motion) shrinkVertically(tween(200)) + fadeOut(tween(120)) else ExitTransition.None) {
              Column {
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(10.dp)) {
                    Text(e.details.ifBlank { L.s(app.veyl.R.string.no_details) }, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (actions != null) { Spacer(Modifier.height(6.dp)); actions() }
                    if (onOpen != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(L.s(app.veyl.R.string.open_app_details), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpen() })
                    }
                }
              }
            }
        }
    }
}

@Composable
fun LineChart(values: List<Pair<Long, Float>>, color: Color, height: Dp = 80.dp, minY: Float = 0f, maxY: Float = 100f) {
    val reveal by animatedTarget(if (values.size < 2) 0f else 1f, 1400, 150)
    val tip by finitePulse(values.lastOrNull()?.first, values.size >= 2, times = 3, periodMs = 1500)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        if (values.size < 2) return@Canvas
        val t0 = values.first().first; val t1 = values.last().first
        val span = (t1 - t0).coerceAtLeast(1).toFloat()
        fun pt(p: Pair<Long, Float>) = Offset((p.first - t0) / span * size.width,
            size.height - ((p.second - minY) / (maxY - minY)).coerceIn(0f, 1f) * size.height)
        val line = Path().apply { values.forEachIndexed { i, p -> val o = pt(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        val fill = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        clipRect(right = size.width * reveal) {
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        if (reveal >= 0.999f) {
            val end = pt(values.last())
            if (tip > 0f) drawCircle(color.copy(alpha = 0.4f * (1f - tip)), radius = 4.dp.toPx() + 10.dp.toPx() * tip, center = end)
            drawCircle(color, radius = 4.dp.toPx(), center = end)
        }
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
        val m = Regex("""^(\d+)(.*)$""").find(value)
        val shown = if (m != null) "${countUp(m.groupValues[1].toInt())}${m.groupValues[2]}" else value
        Text(shown, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

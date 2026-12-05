package app.veyl.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.veyl.core.CheckId
import app.veyl.core.CheckItem
import app.veyl.core.CheckStatus
import app.veyl.core.FixTarget
import app.veyl.core.GuidedFix
import app.veyl.ui.components.Ring
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.theme.Sev
import kotlinx.coroutines.delay

private fun CheckStatus.color() = when (this) { CheckStatus.RISK -> Sev.red; CheckStatus.WARN -> Sev.amber; CheckStatus.OK -> Sev.green }

private fun scoreColor(score: Int) = when { score >= 85 -> Sev.green; score >= 60 -> Sev.amber; else -> Sev.red }

/** Opens the exact switch: Settings scrolls to it and highlights it (see GuidedFix). */
private fun openFix(ctx: Context, id: CheckId) {
    for (target in GuidedFix.forCheck(id) + FixTarget(Settings.ACTION_SETTINGS, null)) {
        if (runCatching { ctx.startActivity(guidedIntent(target)) }.isSuccess) return
    }
}

fun guidedIntent(t: FixTarget, data: android.net.Uri? = null): Intent = Intent(t.action).apply {
    if (data != null) setData(data)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (t.highlight != null) {
        putExtra(GuidedFix.EXTRA_KEY, t.highlight)
        putExtra(GuidedFix.EXTRA_ARGS, android.os.Bundle().apply { putString(GuidedFix.EXTRA_KEY, t.highlight) })
    }
}


/** Main-page box: the security score, how many things to fix, and a storage/memory warning when there is one. */
@Composable
fun DeviceCheckCard(s: VeylState, open: () -> Unit) {
    val r = s.deviceReport ?: return
    val click = rememberClick()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .clickable { click(); open() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Ring(r.score / 100f, listOf(scoreColor(r.score), scoreColor(r.score)), MaterialTheme.colorScheme.surfaceContainerHigh, 52.dp, 6.dp) {
            Text("${r.score}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Device Check", style = MaterialTheme.typography.titleSmall)
            Text(if (r.toFix == 0) "${r.grade} · your phone's security looks good" else "${r.grade} · ${r.toFix} thing${if (r.toFix == 1) "" else "s"} to fix",
                style = MaterialTheme.typography.bodySmall, color = scoreColor(r.score))
            s.healthIssues.firstOrNull()?.let { Text(it.title, style = MaterialTheme.typography.bodySmall, color = it.status.color()) }
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun DeviceCheckScreen(s: VeylState, back: () -> Unit, openApp: (String) -> Unit) {
    val ctx = LocalContext.current
    // Settings may have changed while the person was away fixing something: re-check every few seconds while open.
    LaunchedEffect(Unit) { while (true) { s.refreshDevice(); delay(3000) } }
    val r = s.deviceReport
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Device Check", style = MaterialTheme.typography.titleLarge)
            }
        }
        if (r != null) {
            item { ScoreHero(r.score, r.grade, r.reason, r.toFix) }
            // Only problems are listed; everything that passed folds into one line that opens on tap.
            val problems = r.items.filter { it.status != CheckStatus.OK }
            val passed = r.items.filter { it.status == CheckStatus.OK }
            if (problems.isNotEmpty()) item { SectionLabel("To fix") }
            items(problems, key = { it.id.name }) { CheckRow(s, it, { openFix(ctx, it.id) }, openApp) }
            item { PassedRow(passed) }
        }
        // Shown only when something is wrong: a full disk or low memory, never a list of healthy numbers.
        if (s.healthIssues.isNotEmpty()) {
            item { SectionLabel("Phone health") }
            items(s.healthIssues, key = { it.id.name }) { CheckRow(s, it, { openFix(ctx, it.id) }, openApp) }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}

@Composable
private fun ScoreHero(score: Int, grade: String, reason: String, toFix: Int) {
    val c = scoreColor(score)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Ring(score / 100f, listOf(c, c), MaterialTheme.colorScheme.surfaceContainerHigh, 96.dp, 10.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$score", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                Text("of 100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(grade, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c)
            Text(if (toFix == 0) reason else "$reason${if (toFix > 1) " and ${toFix - 1} more" else ""}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One problem: a line with Fix; tapped, what someone could do, how to fix it, and the apps behind it. */
@Composable
private fun CheckRow(s: VeylState, item: CheckItem, fix: () -> Unit, openApp: (String) -> Unit) {
    val ctx = LocalContext.current
    val click = rememberClick()
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val col = item.status.color()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).clickable { expanded = !expanded }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (item.status == CheckStatus.RISK) Icons.Rounded.Error else Icons.Rounded.Warning, null, Modifier.size(22.dp), tint = col)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall)
                if (item.apps.isNotEmpty() && !expanded)
                    Text(item.apps.take(3).joinToString { s.label(it) } + if (item.apps.size > 3) " +${item.apps.size - 3}" else "",
                        style = MaterialTheme.typography.bodySmall, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(onClick = { click(); fix() }, modifier = Modifier.padding(start = 8.dp)) { Text("Fix") }
        }
        if (expanded) Column(Modifier.padding(start = 34.dp, top = 8.dp)) {
            if (item.risk.isNotBlank()) {
                Text("What someone could do", style = MaterialTheme.typography.labelMedium, color = col)
                Text(item.risk, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(6.dp))
            }
            Text("How to fix", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            item.apps.forEach { pkg ->
                Row(Modifier.fillMaxWidth().clickable { openApp(pkg) }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = s.icon(pkg)
                    if (icon != null) Image(icon, null, Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)))
                    else Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
                    Spacer(Modifier.width(10.dp))
                    Text(s.label(pkg), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { click(); openAppSettings(ctx, pkg) }) { Text("Manage") }
                }
            }
        }
    }
}

/** Everything that passed, folded into one line; opened, one short line per check, tap a line for its note. */
@Composable
private fun PassedRow(passed: List<CheckItem>) {
    if (passed.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).clickable { open = !open }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = Sev.green)
            Spacer(Modifier.width(12.dp))
            Text("${passed.size} checks passed", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (open) "⌃" else "›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) passed.forEach { p ->
            Column(Modifier.fillMaxWidth().clickable { note = if (note == p.id.name) null else p.id.name }.padding(start = 34.dp, top = 8.dp)) {
                Text("✓ ${p.title}", style = MaterialTheme.typography.bodyMedium)
                if (note == p.id.name) Text(p.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

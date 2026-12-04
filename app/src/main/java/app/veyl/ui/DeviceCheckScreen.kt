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
            Text(if (r.toFix == 0) "Your phone's security looks good" else "${r.toFix} thing${if (r.toFix == 1) "" else "s"} to fix",
                style = MaterialTheme.typography.bodySmall, color = if (r.toFix == 0) Sev.green else Sev.amber)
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
            item { ScoreHero(r.score, r.toFix) }
            item { SectionLabel("Security") }
            items(r.items, key = { it.id.name }) { CheckRow(s, it, { openFix(ctx, it.id) }, openApp) }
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
private fun ScoreHero(score: Int, toFix: Int) {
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
            Text(when { score >= 85 -> "Well protected"; score >= 60 -> "Could be safer"; else -> "At risk" },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = c)
            Text(if (toFix == 0) "Nothing to fix right now." else "$toFix thing${if (toFix == 1) "" else "s"} to fix. Tap Fix to open the right setting.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CheckRow(s: VeylState, item: CheckItem, fix: () -> Unit, openApp: (String) -> Unit) {
    val ctx = LocalContext.current
    val click = rememberClick()
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val col = item.status.color()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer).clickable(enabled = item.apps.isNotEmpty()) { expanded = !expanded }
        .padding(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(when (item.status) { CheckStatus.RISK -> Icons.Rounded.Error; CheckStatus.WARN -> Icons.Rounded.Warning; CheckStatus.OK -> Icons.Rounded.CheckCircle },
                null, Modifier.size(22.dp), tint = col)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall)
                if (item.status != CheckStatus.OK || item.apps.isEmpty())
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.apps.isNotEmpty() && !expanded)
                    Text(item.apps.take(3).joinToString { s.label(it) } + if (item.apps.size > 3) " +${item.apps.size - 3}" else "",
                        style = MaterialTheme.typography.bodySmall, color = col, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (item.status != CheckStatus.OK) FilledTonalButton(onClick = { click(); fix() }, modifier = Modifier.padding(start = 8.dp)) { Text("Fix") }
        }
        if (expanded) item.apps.forEach { pkg ->
            Row(Modifier.fillMaxWidth().clickable { openApp(pkg) }.padding(top = 10.dp, start = 34.dp), verticalAlignment = Alignment.CenterVertically) {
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


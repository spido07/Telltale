@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.veyl.ui

import androidx.compose.foundation.lazy.itemsIndexed
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.veyl.core.AppSnapshot
import app.veyl.core.PrivacyScore
import app.veyl.core.Rules
import app.veyl.core.Severity
import app.veyl.ui.components.AppIcon
import app.veyl.ui.components.EventCard
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.components.relTime
import app.veyl.ui.theme.Sev

/** Category shown as an icon: friendly permission name, icon, access-title word. */
private val CATS: List<Triple<String, ImageVector, String>> = listOf(
    Triple("photos", Icons.Rounded.Photo, "photos"), Triple("camera", Icons.Rounded.PhotoCamera, "camera"),
    Triple("mic", Icons.Rounded.Mic, "microphone"), Triple("location", Icons.Rounded.LocationOn, "location"),
    Triple("contacts", Icons.Rounded.Contacts, "contacts"), Triple("SMS", Icons.Rounded.Sms, "SMS"),
    Triple("call log", Icons.Rounded.Call, "call log"),
)

private enum class Sort(val label: String) { ACCESS("Most access"), RECENT("Recently changed"), SIDELOADED("Sideloaded"), ALL("A–Z") }

private fun weekAlerts(s: VeylState, pkg: String): Int = weekAlertCounts(s.events)[pkg] ?: 0

/** Alerts per app in the last 7 days, counted once per event list instead of once per row and frame. */
private var weekCache: Pair<List<app.veyl.core.Event>, Map<String, Int>>? = null
private fun weekAlertCounts(events: List<app.veyl.core.Event>): Map<String, Int> {
    weekCache?.let { if (it.first === events) return it.second }
    val since = System.currentTimeMillis() - 7 * 86_400_000L
    val m = events.filter { it.pkg != null && (it.kind == "access" || it.kind == "sensor") && it.severity == Severity.ALERT && it.time >= since }.groupingBy { it.pkg!! }.eachCount()
    weekCache = events to m
    return m
}

private fun scoreColor(score: Int) = when { score >= 80 -> Sev.green; score >= 50 -> Sev.amber; else -> Sev.red }

@Composable
fun AppsScreen(s: VeylState, openApp: (String) -> Unit, openAccess: (app.veyl.core.AccessKind?) -> Unit = {}) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.ACCESS) }
    // User-installed apps, plus any app (system included) holding a sensitive permission.
    val launchable = remember(s.apps) { s.apps.values.filter { a -> a.installer != null || PrivacyScore.sensitiveGranted(a).isNotEmpty() } }
    val lastChange = remember(s.events) { s.events.filter { it.pkg != null }.groupBy { it.pkg!! }.mapValues { (_, v) -> v.maxOf { it.time } } }
    val bgTitles = remember(s.events) { s.events.filter { it.pkg != null && it.severity == Severity.ALERT && (it.kind == "access" || it.kind == "sensor") }.groupBy({ it.pkg!! }, { it.title }) }
    val list = remember(launchable, query, sort, s.events) { launchable.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }.let { l ->
        when (sort) {
            Sort.ACCESS -> l.sortedBy { PrivacyScore.score(it, weekAlerts(s, it.pkg)) }
            Sort.RECENT -> l.filter { it.pkg in lastChange }.sortedByDescending { lastChange[it.pkg] }
            Sort.SIDELOADED -> l.filter { it.installer != null && !Rules.isTrustedInstaller(it.installer) }.sortedBy { it.label.lowercase() }
            Sort.ALL -> l.sortedBy { it.label.lowercase() }
        }
    } }
    val seen = remember { SeenKeys() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { Text("Apps", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)) }
        item { RunningNowCard(s) }
        if (s.loaded) item { Box(Modifier.padding(bottom = 12.dp)) { AccessSummaryCard(s, openAccess) } }
        item {
            TextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search ${s.apps.size} apps") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                items(Sort.entries) { o -> FilterChip(sort == o, { sort = o }, { Text(o.label) }, shape = RoundedCornerShape(50)) }
            }
        }
        itemsIndexed(list, key = { _, it -> it.pkg }) { i, a ->
            val score = PrivacyScore.score(a, weekAlerts(s, a.pkg))
            val granted = PrivacyScore.sensitiveGranted(a)
            val bgCats = bgTitles[a.pkg].orEmpty()
            Row(Modifier.animateItem().enterOnce(seen, a.pkg, i).fillMaxWidth().pressClick { openApp(a.pkg) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(s.icon(a.pkg), a.label)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.label, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        CATS.forEach { (name, icon, word) ->
                            val on = name in granted
                            val hot = bgCats.any { it.contains(word) }
                            Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(when {
                                hot -> Sev.redBg; on -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f); else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }), contentAlignment = Alignment.Center) {
                                Icon(icon, null, Modifier.size(13.dp), tint = when { hot -> Sev.red; on -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) })
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$score", style = MaterialTheme.typography.titleLarge, color = scoreColor(score))
                    Text("privacy", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun AppDetailScreen(s: VeylState, pkg: String, back: () -> Unit) {
    val a: AppSnapshot = s.apps[pkg] ?: run { back(); return }
    val ctx = LocalContext.current
    val score = PrivacyScore.score(a, weekAlerts(s, pkg))
    val history = remember(s.events, pkg) { s.events.filter { it.pkg == pkg } }
    val granted = PrivacyScore.sensitiveGranted(a)
    val trusted = pkg in s.trusted
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text(a.label, style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(s.icon(pkg), a.label, 64.dp)
                Spacer(Modifier.height(8.dp))
                Text(a.label, style = MaterialTheme.typography.headlineMedium)
                Text("v${a.versionName ?: a.versionCode} · from ${Rules.installerName(a.installer)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp)) {
                Row { Text("Privacy score", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("$score / 100", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = scoreColor(score)) }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { score / 100f }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = scoreColor(score), trackColor = MaterialTheme.colorScheme.surfaceContainerHigh, drawStopIndicator = {})
                Spacer(Modifier.height(8.dp))
                Text(when {
                    weekAlerts(s, pkg) > 0 -> "Low because it used private data in the background this week."
                    granted.isEmpty() -> "This app has no sensitive permissions."
                    else -> "It holds ${granted.size} sensitive permission${if (granted.size == 1) "" else "s"}: ${granted.joinToString()}."
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable { s.setTrusted(pkg, !trusted) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (trusted) Icons.Rounded.VerifiedUser else Icons.Rounded.Shield, null, Modifier.size(22.dp),
                    tint = if (trusted) Sev.green else MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Trusted app", style = MaterialTheme.typography.titleSmall)
                    Text(if (trusted) "Still recorded here, but no notifications about its data use or new permissions. Powerful access still alerts."
                        else "Turn on for apps you rely on, like your phone or contacts app, to stop their notifications.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(trusted, { s.setTrusted(pkg, it) })
            }
        }
        item { SectionLabel("Access") }
        item {
            val tiles = CATS.filter { it.first in granted }
            if (tiles.isEmpty()) Text("No sensitive access granted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (name, icon, word) ->
                        val last = history.firstOrNull { it.kind == "access" && it.title.contains(word) }
                        val bad = last?.severity == Severity.ALERT
                        val shape = RoundedCornerShape(18.dp)
                        Row(Modifier.weight(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
                            .then(if (bad) Modifier.border(1.dp, Sev.red.copy(alpha = 0.3f), shape) else Modifier).padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(18.dp), tint = if (bad) Sev.red else MaterialTheme.colorScheme.primary)
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(name.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                                Text(last?.let { (if (bad) "Background · " else "") + relTime(it.time).substringAfter(" · ") } ?: "Allowed · no use seen",
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item {
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(50.dp), shape = RoundedCornerShape(50)) {
                Text("Manage permissions", style = MaterialTheme.typography.titleMedium)
            }
        }
        item { SectionLabel("History") }
        if (history.isEmpty()) item { Text("No changes recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(history, key = { it.key }) { e -> EventCard(e, s.icon(pkg), a.label, null) }
    }
}

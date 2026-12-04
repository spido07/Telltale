package app.veyl.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.veyl.core.AccessEntry
import app.veyl.core.AccessKind
import app.veyl.core.AccessReview
import app.veyl.core.AppAccess
import app.veyl.core.ReviewItem
import app.veyl.ui.theme.Sev

fun AccessKind.icon(): ImageVector = when (this) {
    AccessKind.LOCATION -> Icons.Rounded.LocationOn
    AccessKind.CAMERA -> Icons.Rounded.CameraAlt
    AccessKind.MIC -> Icons.Rounded.Mic
    AccessKind.CONTACTS -> Icons.Rounded.Contacts
    AccessKind.SMS -> Icons.Rounded.Sms
    AccessKind.CALL_LOG -> Icons.Rounded.History
    AccessKind.PHOTOS -> Icons.Rounded.Photo
}

/** Opens the app's own system page, where Permissions is one tap away (Android lets only the user change another app's access). */
fun openAppSettings(ctx: android.content.Context, pkg: String) {
    runCatching {
        ctx.startActivity(guidedIntent(app.veyl.core.FixTarget(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app.veyl.core.GuidedFix.APP_PERMISSIONS_KEY), Uri.parse("package:$pkg")))
    }
}

/** Timeline card: how many apps can reach your private data. A tile opens that kind; the rest opens the full list. */
@Composable
fun AccessSummaryCard(s: VeylState, open: (AccessKind?) -> Unit) {
    val userApps = { k: AccessKind -> s.access[k].orEmpty().filterNot { it.system } }
    val review = remember(s.access, s.lastUsed) { AccessReview.worthReviewing(s.access, s.lastUsed, System.currentTimeMillis()) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .clickable { open(null) }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Who can access what", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(if (review.isNotEmpty()) "${review.size} app${if (review.size == 1) "" else "s"} worth reviewing"
            else "Apps that can reach your location, camera, contacts and more",
            style = MaterialTheme.typography.bodySmall, color = if (review.isNotEmpty()) Sev.amber else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AccessKind.LOCATION, AccessKind.CAMERA, AccessKind.MIC, AccessKind.CONTACTS, AccessKind.SMS).forEach { k ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { open(k) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(k.icon(), k.label, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("${userApps(k).size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AccessScreen(s: VeylState, back: () -> Unit, openApp: (String) -> Unit, initial: AccessKind? = null) {
    val ctx = LocalContext.current
    var byApp by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(initial ?: AccessKind.LOCATION) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val review = remember(s.access, s.lastUsed) { AccessReview.worthReviewing(s.access, s.lastUsed, now) }
    val apps = remember(s.access) { AccessReview.byApp(s.access) }
    val all = s.access[kind].orEmpty()
    val user = all.filterNot { it.system }
    val system = all.filter { it.system }
    val manage = { pkg: String -> openAppSettings(ctx, pkg) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Who can access what", style = MaterialTheme.typography.titleLarge)
            }
            Text("Apps that can reach your private data right now. Manage takes you straight to the app's permissions.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp))
        }
        if (initial == null && review.isNotEmpty()) item { ReviewCard(s, review, openApp, manage) }
        item {
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !byApp, onClick = { byApp = false }, label = { Text("By data") }, shape = RoundedCornerShape(50))
                FilterChip(selected = byApp, onClick = { byApp = true }, label = { Text("By app") }, shape = RoundedCornerShape(50))
            }
        }
        if (byApp) {
            val shown = apps.filter { showSystem || !it.system }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                    shown.forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        AppRow(s, a.pkg, a.label, { openApp(a.pkg) }, { manage(a.pkg) }) { KindIcons(a) }
                    }
                }
            }
            val sys = apps.count { it.system }
            if (sys > 0) item {
                TextButton(onClick = { showSystem = !showSystem }, modifier = Modifier.padding(top = 6.dp)) {
                    Text(if (showSystem) "Hide system apps" else "Show $sys system app${if (sys == 1) "" else "s"}")
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    items(AccessKind.entries) { k ->
                        val n = s.access[k].orEmpty().count { !it.system }
                        FilterChip(selected = kind == k, onClick = { kind = k; showSystem = false }, shape = RoundedCornerShape(50),
                            leadingIcon = { Icon(k.icon(), null, Modifier.size(18.dp)) }, label = { Text("${k.label} · $n") })
                    }
                }
            }
            item { Hero(kind, user) }
            item { Spacer(Modifier.height(12.dp)) }
            if (user.isEmpty()) item {
                Text("No app you installed can reach your ${kind.label.lowercase()}.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            } else item { EntryList(s, user, now, openApp, manage) }
            if (system.isNotEmpty()) item {
                TextButton(onClick = { showSystem = !showSystem }, modifier = Modifier.padding(top = 6.dp)) {
                    Text(if (showSystem) "Hide system apps" else "Show ${system.size} system app${if (system.size == 1) "" else "s"}")
                }
            }
            if (showSystem && system.isNotEmpty()) item { EntryList(s, system, now, openApp, manage) }
        }
        if (initial != null && review.isNotEmpty()) item { Box(Modifier.padding(top = 12.dp)) { ReviewCard(s, review, openApp, manage) } }
    }
}

@Composable
private fun ReviewCard(s: VeylState, review: List<ReviewItem>, openApp: (String) -> Unit, manage: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Sev.amberBg)) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp)) {
            Text("Worth reviewing", style = MaterialTheme.typography.titleSmall, color = Sev.amber)
            Text(if (s.lastUsed == null) "Apps that can see your location all the time. Allow usage access to also find apps you no longer open."
                else "Apps you haven't opened in a month that can still reach your data, and apps that see your location all the time.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        review.take(8).forEach { r ->
            AppRow(s, r.app.pkg, r.app.label, { openApp(r.app.pkg) }, { manage(r.app.pkg) }) {
                Text(listOfNotNull(
                    r.unusedDays?.let { if (it >= AccessReview.WINDOW_DAYS) "Not opened in 60+ days" else "Not opened in $it days" },
                    if (r.app.allTheTime) "Location all the time" else null,
                ).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Sev.amber, maxLines = 1, overflow = TextOverflow.Ellipsis)
                KindIcons(r.app)
            }
        }
        if (review.size > 8) Text("+${review.size - 8} more in By app", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp, bottom = 12.dp))
        else Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun KindIcons(a: AppAccess) {
    Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        a.kinds.forEach { k ->
            Icon(k.icon(), k.label, Modifier.size(15.dp),
                tint = if (k == AccessKind.LOCATION && a.allTheTime) Sev.red else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EntryList(s: VeylState, list: List<AccessEntry>, now: Long, openApp: (String) -> Unit, manage: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        list.forEachIndexed { i, e ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AppRow(s, e.pkg, e.label, { openApp(e.pkg) }, { manage(e.pkg) }) {
                val last = s.lastUsed?.let { it[e.pkg] }
                when {
                    e.allTheTime -> Tag("All the time", Sev.red)
                    e.partial -> Tag("Only photos you picked", MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Text(when {
                        e.system -> "System app"
                        s.lastUsed != null && last == null -> "Not opened in 60+ days"
                        last != null -> ((now - last) / 86_400_000L).let { d -> when (d) { 0L -> "Opened today"; 1L -> "Opened yesterday"; else -> "Last opened $d days ago" } }
                        else -> "Allowed"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Hero(kind: AccessKind, user: List<AccessEntry>) {
    val c = MaterialTheme.colorScheme
    val always = user.count { it.allTheTime }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(c.primary.copy(alpha = 0.26f), c.surfaceContainer))).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(c.primary, c.secondary))),
            contentAlignment = Alignment.Center) { Icon(kind.icon(), null, Modifier.size(28.dp), tint = c.onPrimary) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("${user.size} app${if (user.size == 1) "" else "s"}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(when {
                kind == AccessKind.LOCATION && always > 0 -> "can see your location · $always all the time"
                else -> "can reach your ${kind.label.lowercase()}"
            }, style = MaterialTheme.typography.bodyMedium, color = if (always > 0) Sev.amber else c.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppRow(s: VeylState, pkg: String, label: String, openDetail: () -> Unit, manage: () -> Unit, sub: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = openDetail).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val icon = s.icon(pkg)
        val click = rememberClick()
        if (icon != null) Image(icon, null, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
        else Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub()
        }
        TextButton(onClick = { click(); manage() }) { Text("Manage") }
    }
}

@Composable
private fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text("  $text", style = MaterialTheme.typography.bodySmall, color = color)
    }
}

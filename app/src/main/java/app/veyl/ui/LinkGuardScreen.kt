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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.veyl.core.LinkLevel
import app.veyl.core.LinkLog
import app.veyl.core.LinkVerdict
import app.veyl.system.LinkScanner
import app.veyl.ui.components.SectionLabel
import app.veyl.ui.components.relTime

private fun levelName(l: LinkLevel) = when (l) { LinkLevel.SAFE -> "Safe"; LinkLevel.SUSPICIOUS -> "Suspicious"; LinkLevel.DANGEROUS -> "Dangerous" }
private fun levelIcon(l: LinkLevel) = when (l) { LinkLevel.SAFE -> Icons.Rounded.GppGood; LinkLevel.SUSPICIOUS -> Icons.Rounded.GppMaybe; LinkLevel.DANGEROUS -> Icons.Rounded.GppBad }

/**
 * Link Guard: paste or type a link (or a whole message) and Veyl says whether it looks safe, with the reasons.
 * Everything runs on this phone against Veyl's own rules and blocklist; the link is never opened or sent anywhere.
 */
@Composable
fun LinkGuardScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<List<LinkVerdict>?>(null) }
    var history by remember { mutableStateOf(LinkScanner.history(ctx)) }
    fun check(t: String = text) {
        keyboard?.hide()
        val r = LinkScanner.guard(ctx).checkText(t.take(20_000))
        result = r
        LinkScanner.record(ctx, r)
        history = LinkScanner.history(ctx)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Link Guard", style = MaterialTheme.typography.titleLarge)
            }
            Text("Paste a link or a whole message. Veyl checks it for scams, look-alike addresses and IP loggers on this " +
                "phone; the link is never opened and nothing is sent anywhere.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp))
        }
        item {
            TextField(text, { text = it; result = null }, Modifier.fillMaxWidth().riseIn(),
                placeholder = { Text("https://…") }, minLines = 2, maxLines = 6, shape = RoundedCornerShape(20.dp),
                trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = ""; result = null }) { Icon(Icons.Rounded.Close, "Clear") } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) check() }),
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    // Veyl is on screen here, so Android allows reading the clipboard.
                    val clip = LinkScanner.clipText(ctx).orEmpty()
                    text = clip
                    if (clip.isNotBlank()) check(clip)
                }, Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp)); Text("  Paste & check")
                }
                Button(onClick = { check() }, enabled = text.isNotBlank(), modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(50)) {
                    Text("Check")
                }
            }
        }
        result?.let { r ->
            item {
                Spacer(Modifier.height(14.dp))
                if (r.isEmpty()) Text("No link found in that text.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            }
            items(r, key = { "r:" + it.url }) { v -> VerdictCard(v) }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionLabel("Recent checks") }
                if (history.isNotEmpty()) TextButton(onClick = { LinkScanner.clearHistory(ctx); history = emptyList() }) { Text("Clear") }
            }
            if (history.isEmpty()) Text("Links you check appear here, including ones checked from Share, the text menu or the Quick Settings tile.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(history, key = { "h:" + it.url + it.time }) { e -> HistoryRow(e) { text = e.url; check(e.url) } }
    }
}

@Composable
private fun VerdictCard(v: LinkVerdict) {
    val c = levelColor(v.level)
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).riseIn().clip(shape).background(c.copy(alpha = 0.10f))
        .border(1.dp, c.copy(alpha = 0.35f), shape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(levelIcon(v.level), null, tint = c, modifier = Modifier.size(26.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text(levelName(v.level), style = MaterialTheme.typography.titleMedium, color = c)
                Text(v.host, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (v.reasons.isEmpty()) Text("No warning signs found. Still check the address before typing a password.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        v.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
        if (v.level != LinkLevel.SAFE) Text("Don't open it or enter passwords there.", style = MaterialTheme.typography.labelLarge,
            color = c, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun HistoryRow(e: LinkLog.Entry, again: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = again).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(levelColor(e.level)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(e.host, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(e.url, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text("${levelName(e.level)} · ${relTime(e.time).substringAfter(" · ")}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

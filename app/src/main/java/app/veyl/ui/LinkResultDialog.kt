package app.veyl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.veyl.core.LinkLevel
import app.veyl.core.LinkVerdict
import app.veyl.ui.theme.Sev

fun levelColor(l: LinkLevel): Color = when (l) { LinkLevel.SAFE -> Sev.green; LinkLevel.SUSPICIOUS -> Sev.amber; LinkLevel.DANGEROUS -> Sev.red }

/** [verdicts] null = still reading; empty = no link in the text. */
@Composable
fun LinkResultDialog(verdicts: List<LinkVerdict>?, canClearClipboard: Boolean, onClear: () -> Unit, onDismiss: () -> Unit,
                     onWindowFocused: (() -> Unit)? = null) {
    val worst = verdicts?.maxOfOrNull { it.level }
    val (icon, title) = when {
        verdicts == null -> Icons.Rounded.GppMaybe to "Checking…"
        verdicts.isEmpty() -> Icons.Rounded.LinkOff to "No link found"
        worst == LinkLevel.DANGEROUS -> Icons.Rounded.GppBad to "Don't open this link"
        worst == LinkLevel.SUSPICIOUS -> Icons.Rounded.GppMaybe to "Be careful with this link"
        else -> Icons.Rounded.VerifiedUser to "No warning signs"
    }
    val tint = worst?.let(::levelColor) ?: MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null, tint = tint, modifier = Modifier.size(32.dp).riseIn()) },
        title = { Text(title) },
        text = {
            // The dialog has its own window, which takes focus from the activity; clipboard reads wait for it.
            val focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(focused) { if (focused) onWindowFocused?.invoke() }
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                when {
                    verdicts == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    verdicts.isEmpty() -> Text("The text has no web address in it.", style = MaterialTheme.typography.bodyMedium)
                    else -> verdicts.forEachIndexed { i, v -> VerdictRow(v, Modifier.riseIn(delayMs = 60 * i)) }
                }
                if (!verdicts.isNullOrEmpty()) Text(
                    "Checked on this phone with Veyl's offline rules and blocklist. Nothing was opened or sent anywhere.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = if (canClearClipboard && worst != null && worst != LinkLevel.SAFE) {
            { TextButton(onClick = onClear) { Text("Clear clipboard", color = Sev.red) } }
        } else null,
    )
}

@Composable
private fun VerdictRow(v: LinkVerdict, modifier: Modifier) {
    val c = levelColor(v.level)
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp))
        .background(c.copy(alpha = 0.10f)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(c))
            Text(v.host.ifEmpty { v.url }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f))
            Text(when (v.level) { LinkLevel.SAFE -> "Safe"; LinkLevel.SUSPICIOUS -> "Suspicious"; LinkLevel.DANGEROUS -> "Dangerous" },
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = c)
        }
        if (v.reasons.isEmpty()) Text("No warning signs found. Veyl can't see the page itself, so still never enter passwords from a link you didn't expect.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        v.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
    }
}

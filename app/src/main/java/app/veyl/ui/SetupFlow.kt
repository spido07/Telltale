package app.veyl.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.veyl.core.SetupStep
import app.veyl.core.SetupSteps

private data class StepText(val icon: ImageVector, val title: String, val why: String, val how: String, val button: String)

private fun textOf(step: SetupStep) = when (step) {
    SetupStep.NOTIFICATIONS -> StepText(Icons.Rounded.Notifications, L.s(app.veyl.R.string.step_notif_title),
        L.s(app.veyl.R.string.step_notif_why), L.s(app.veyl.R.string.step_tap_allow), L.s(app.veyl.R.string.step_notif_button))
    SetupStep.USAGE -> StepText(Icons.Rounded.Insights, L.s(app.veyl.R.string.step_usage_title),
        L.s(app.veyl.R.string.step_usage_why), L.s(app.veyl.R.string.step_usage_how), L.s(app.veyl.R.string.step_usage_button))
    SetupStep.BATTERY -> StepText(Icons.Rounded.Autorenew, L.s(app.veyl.R.string.step_bg_title),
        L.s(app.veyl.R.string.step_bg_why), L.s(app.veyl.R.string.step_tap_allow), L.s(app.veyl.R.string.step_bg_button))
    SetupStep.DND -> StepText(Icons.Rounded.DoNotDisturbOn, L.s(app.veyl.R.string.step_dnd_title),
        L.s(app.veyl.R.string.step_dnd_why), L.s(app.veyl.R.string.step_dnd_how), L.s(app.veyl.R.string.step_dnd_button))
}

/**
 * First-launch setup: asks, one screen at a time, for every switch Veyl needs. Steps already on are left out,
 * and granting a step (then coming back to Veyl) moves on by itself. Nothing is forced: each step can be skipped.
 */
@Composable
fun SetupFlow(s: VeylState, askNotifications: () -> Unit, finish: () -> Unit) {
    val ctx = LocalContext.current
    fun open(i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    // The steps this run started with, for the progress dots.
    val steps = remember { SetupSteps.pending(s.setupStatus) }
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var notifTries by rememberSaveable { mutableIntStateOf(0) }
    val current = SetupSteps.current(s.setupStatus, skipped.map { SetupStep.valueOf(it) }.toSet())
    BackHandler { finish() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.forEach { st ->
                        val done = current == null || steps.indexOf(st) < steps.indexOf(current)
                        val now = st == current
                        Box(Modifier.height(6.dp).width(if (now) 22.dp else 6.dp).clip(CircleShape).background(
                            if (done || now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                    }
                }
                if (current != null) TextButton(onClick = finish) { Text(L.s(app.veyl.R.string.later)) }
            }

            AnimatedContent(targetState = current, modifier = Modifier.weight(1f), label = "setup", transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 5 } + fadeIn(tween(260))) togetherWith fadeOut(tween(160))
            }) { step ->
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (step == null) {
                        val allOn = SetupSteps.pending(s.setupStatus).isEmpty()
                        Badge(Icons.Rounded.CheckCircle)
                        Spacer(Modifier.height(28.dp))
                        Text(if (allOn) L.s(app.veyl.R.string.all_set) else L.s(app.veyl.R.string.almost_there), style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text(if (allOn) L.s(app.veyl.R.string.all_set_body) else L.s(app.veyl.R.string.almost_body),
                            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val t = textOf(step)
                        Badge(t.icon)
                        Spacer(Modifier.height(28.dp))
                        Text(L.s(app.veyl.R.string.step_of, steps.indexOf(step) + 1, steps.size), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Text(t.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        Text(t.why, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(t.how, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (current == null) {
                Button(onClick = finish, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50)) { Text(L.s(app.veyl.R.string.open_sentri)) }
                Spacer(Modifier.height(48.dp))
            } else {
                Button(onClick = {
                    when (current) {
                        SetupStep.NOTIFICATIONS -> {
                            // After a refusal Android stops showing its dialog, so the second tap opens Veyl's notification settings.
                            if (notifTries == 0 && android.os.Build.VERSION.SDK_INT >= 33) askNotifications()
                            else open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                            notifTries++
                        }
                        SetupStep.USAGE -> open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        SetupStep.BATTERY -> open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                        SetupStep.DND -> open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                }, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50)) { Text(textOf(current).button) }
                TextButton(onClick = { skipped = skipped + current.name }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(L.s(app.veyl.R.string.skip_for_now), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(112.dp).clip(RoundedCornerShape(34.dp)).background(Brush.linearGradient(listOf(c.primary, c.secondary))),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(56.dp), tint = c.onPrimary)
    }
}

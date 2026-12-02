package app.veyl.ui

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.veyl.alert.Alerter
import app.veyl.ui.theme.VeylTheme
import app.veyl.work.Scheduler

private const val HEALTH = "#battery-health"
private const val NOTIFY = "#notifications"

class MainActivity : ComponentActivity() {
    private lateinit var state: VeylState
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { state.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Splash exit: the eye zooms forward and fades into the app.
        splashScreen.setOnExitAnimationListener { v ->
            // Let the eye animation finish even when the app is ready sooner, then zoom out.
            val start = v.iconAnimationStart?.toEpochMilli() ?: 0L
            val left = (start + (v.iconAnimationDuration?.toMillis() ?: 0L) - System.currentTimeMillis()).coerceIn(0L, 900L)
            v.postDelayed({
                v.iconView?.animate()?.scaleX(1.8f)?.scaleY(1.8f)?.alpha(0f)?.setDuration(340)
                    ?.setInterpolator(android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f))?.start()
                v.animate().alpha(0f).setStartDelay(60).setDuration(320).withEndAction { v.remove() }.start()
            }, left)
        }
        enableEdgeToEdge()
        state = VeylState.get(applicationContext)
        Alerter.ensureChannels(this)
        Scheduler.ensureScheduled(this)
        val ask = { notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        if (savedInstanceState == null) ask()

        setContent {
            VeylTheme {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var detail by rememberSaveable { mutableStateOf<String?>(null) }
                BackHandler(enabled = detail != null || tab != 0) { if (detail != null) detail = null else tab = 0 }
                // App entrance: content rises and fades in as the splash leaves.
                var entered by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { entered = true }
                val alpha by animateFloatAsState(if (entered) 1f else 0f, tween(480, delayMillis = 120), label = "enter")
                val rise by animateDpAsState(if (entered) 0.dp else 28.dp, tween(560, delayMillis = 120, easing = FastOutSlowInEasing), label = "rise")
                Scaffold(modifier = Modifier.graphicsLayer { this.alpha = alpha; translationY = rise.toPx() },
                    containerColor = MaterialTheme.colorScheme.background, bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        listOf(
                            Triple("Timeline", Icons.AutoMirrored.Rounded.List, 0), Triple("Apps", Icons.Rounded.GridView, 1),
                            Triple("Battery", Icons.Rounded.BatteryFull, 2), Triple("Settings", Icons.Rounded.Settings, 3),
                        ).forEach { (label, icon, i) ->
                            NavigationBarItem(selected = tab == i && detail == null, onClick = { tab = i; detail = null },
                                icon = { Icon(icon, label) }, label = { Text(label) })
                        }
                    }
                }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        val open = { p: String -> detail = p }
                        Crossfade(targetState = detail to tab, animationSpec = tween(220), label = "screens") { (d, t) ->
                            when {
                                d == HEALTH -> HealthScreen(state) { detail = null }
                                d == NOTIFY -> NotificationSettingsScreen(state) { detail = null }
                                d != null -> AppDetailScreen(state, d) { detail = null }
                                t == 0 -> TimelineScreen(state, openBattery = { tab = 2 }, openApp = open)
                                t == 1 -> AppsScreen(state, open)
                                t == 2 -> BatteryScreen(state, openHealth = { detail = HEALTH })
                                else -> SettingsScreen(state, ask, openNotifications = { detail = NOTIFY })
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        state.refresh(runCheck = true)
    }
}

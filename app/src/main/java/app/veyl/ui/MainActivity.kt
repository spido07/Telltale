package app.veyl.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
private const val LINKS = "#link-guard"
private const val ACCESS = "#access"
private const val DEVICE = "#device-check"

class MainActivity : ComponentActivity() {
    private lateinit var state: VeylState
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { state.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Splash exit: the eye zooms forward and fades into the app.
        if (android.os.Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { v ->
            // Let the eye animation finish even when the app is ready sooner, then zoom out.
            val start = v.iconAnimationStart?.toEpochMilli() ?: 0L
            val left = (start + (v.iconAnimationDuration?.toMillis() ?: 0L) - System.currentTimeMillis()).coerceIn(0L, 300L)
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
        val ask = { if (android.os.Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        // Notifications are asked for by the first-launch setup (SetupFlow), together with the other switches.

        setContent {
            VeylTheme {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var detail by rememberSaveable { mutableStateOf<String?>(null) }
                var accessKind by rememberSaveable { mutableStateOf<app.veyl.core.AccessKind?>(null) }
                BackHandler(enabled = detail != null || tab != 0) { if (detail != null) detail = null else tab = 0 }
                // App entrance: content rises and fades in as the splash leaves.
                var entered by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { entered = true }
                val motion = LocalMotion.current
                val alpha by animateFloatAsState(if (entered) 1f else 0f, motionSpec(motion, tween(260)), label = "enter")
                val rise by animateDpAsState(if (entered) 0.dp else 16.dp, motionSpec(motion, tween(320, easing = FastOutSlowInEasing)), label = "rise")
                state.linkAlert?.let { v ->
                    LinkResultDialog(v, canClearClipboard = true,
                        onClear = { app.veyl.system.LinkScanner.clearClip(this@MainActivity); state.linkAlert = null },
                        onDismiss = { state.linkAlert = null })
                }
                // First-launch setup: decided once per launch, as soon as the switches have been read.
                var setupOpen by rememberSaveable { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(state.setupKnown) {
                    if (setupOpen == null && state.setupKnown) setupOpen = app.veyl.core.SetupSteps.shouldShow(state.setupStatus, dismissed = false)
                }
                Box(Modifier.fillMaxSize()) {
                Scaffold(modifier = Modifier.graphicsLayer { this.alpha = alpha; translationY = rise.toPx() },
                    containerColor = MaterialTheme.colorScheme.background, bottomBar = {
                    VeylNavBar(selected = if (detail == null) tab else null) { tab = it; detail = null }
                }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        val open = { p: String -> detail = p }
                        val motion = LocalMotion.current
                        // Tabs slide sideways in the direction you moved; detail screens rise up and sink back down.
                        AnimatedContent(targetState = detail to tab, label = "screens", transitionSpec = {
                            val (d0, t0) = initialState; val (d1, t1) = targetState
                            when {
                                !motion -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                d0 == null && d1 != null -> (slideInVertically(tween(320)) { it / 4 } + fadeIn(tween(260))) togetherWith fadeOut(tween(180))
                                d0 != null && d1 == null -> fadeIn(tween(220)) togetherWith (slideOutVertically(tween(260)) { it / 4 } + fadeOut(tween(200)))
                                else -> {
                                    val dir = if (t1 > t0) 1 else -1
                                    (slideInHorizontally(tween(300)) { dir * it / 5 } + fadeIn(tween(260))) togetherWith
                                        (slideOutHorizontally(tween(240)) { -dir * it / 5 } + fadeOut(tween(180)))
                                }
                            }
                        }) { (d, t) ->
                            val entranceUntil = remember { android.os.SystemClock.uptimeMillis() + ENTRANCE_WINDOW_MS }
                            androidx.compose.runtime.CompositionLocalProvider(LocalEntranceUntil provides entranceUntil) {
                            when {
                                d == HEALTH -> HealthScreen(state) { detail = null }
                                d == NOTIFY -> NotificationSettingsScreen(state) { detail = null }
                                d == LINKS -> LinkGuardScreen { detail = null }
                                d == ACCESS -> AccessScreen(state, { detail = null }, open, accessKind)
                                d == DEVICE -> DeviceCheckScreen(state, { detail = null }, open)
                                d != null -> AppDetailScreen(state, d) { detail = null }
                                t == 0 -> TimelineScreen(state, openBattery = { tab = 2 }, openApp = open, openLinks = { detail = LINKS }, openDevice = { detail = DEVICE }, openApps = { tab = 1 })
                                t == 1 -> AppsScreen(state, open, openAccess = { k -> accessKind = k; detail = ACCESS })
                                t == 2 -> BatteryScreen(state, openHealth = { detail = HEALTH })
                                else -> SettingsScreen(state, ask, openNotifications = { detail = NOTIFY }, openLinks = { detail = LINKS })
                            }
                            }
                        }
                    }
                }
                if (setupOpen == true) SetupFlow(state, ask) { setupOpen = false }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) runCatching { state.checkClipboardOnOpen() }
    }

    override fun onResume() {
        super.onResume()
        state.refresh(runCheck = true)
    }
}

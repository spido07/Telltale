package app.veyl.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.veyl.core.MotionPolicy

/** True when decorative animation is allowed: not in Battery Saver and system animations not switched off. */
val LocalMotion = staticCompositionLocalOf { true }

/**
 * Entrance animations only play for what is on screen when a screen opens. Anything composed after this moment
 * (cards scrolled into view later) appears instantly, so scrolling never shows empty space that fills in.
 */
val LocalEntranceUntil = staticCompositionLocalOf { Long.MAX_VALUE }

/** How long after a screen opens its entrance animations may still start. */
const val ENTRANCE_WINDOW_MS = 500L

/** True when this element is part of the screen's opening view and motion is allowed. Fixed at first composition. */
@Composable
fun entranceAllowed(): Boolean {
    val motion = LocalMotion.current
    val until = LocalEntranceUntil.current
    return remember { motion && android.os.SystemClock.uptimeMillis() < until }
}

/** Reads Battery Saver (live) and the system animator scale; animation stops the moment Battery Saver turns on. */
@Composable
fun rememberMotionAllowed(): Boolean {
    val ctx = LocalContext.current.applicationContext
    val pm = remember { ctx.getSystemService(PowerManager::class.java) }
    fun scale() = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    var allowed by remember { mutableStateOf(MotionPolicy.allowed(pm.isPowerSaveMode, scale())) }
    DisposableEffect(ctx) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { allowed = MotionPolicy.allowed(pm.isPowerSaveMode, scale()) }
        }
        val f = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        if (android.os.Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(r, f)
        onDispose { runCatching { ctx.unregisterReceiver(r) } }
    }
    return allowed
}

/** [spec] when motion is allowed, otherwise an instant jump. */
fun <T> motionSpec(allowed: Boolean, spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (allowed) spec else snap()

/**
 * One-time entrance: fades and rises into place. Only alpha and translation change, applied in the draw layer
 * (GPU), so layout is never redone while it runs. Static when motion is off.
 */
@Composable
fun Modifier.riseIn(delayMs: Int = 0): Modifier {
    val animate = entranceAllowed()
    if (!animate) return this
    val p = remember { Animatable(0f) }
    // Short and barely staggered: the whole first view is in place within about half a second.
    LaunchedEffect(Unit) { p.animateTo(1f, tween(320, delayMs.coerceAtMost(150), FastOutSlowInEasing)) }
    return graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 20.dp.toPx() }
}

/** Counts up from 0 to [target] once motion is allowed; shows [target] directly otherwise. */
@Composable
fun countUp(target: Int, durationMs: Int = 900): Int {
    val motion = LocalMotion.current
    val start = entranceAllowed()
    val a = remember { Animatable(if (start) 0f else target.toFloat()) }
    LaunchedEffect(target, motion) { a.animateTo(target.toFloat(), motionSpec(motion, tween(durationMs.coerceAtMost(600), easing = FastOutSlowInEasing))) }
    return a.value.toInt()
}

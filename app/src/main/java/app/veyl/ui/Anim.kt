package app.veyl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/*
 * Motion building blocks. Rules that keep them cheap:
 *  - every value is read inside draw / graphicsLayer lambdas where possible, so frames redraw without relayout;
 *  - loops run only while something temporary is happening (charging, checking) and never in Battery Saver;
 *  - everything snaps to its end state when LocalMotion is false.
 */

/** Animates from 0 to [target] on first show, then to each new target. */
@Composable
fun animatedTarget(target: Float, durationMs: Int = 1000, delayMs: Int = 0): State<Float> {
    val motion = LocalMotion.current
    val a = remember { Animatable(if (motion) 0f else target) }
    LaunchedEffect(target, motion) {
        if (motion) a.animateTo(target, tween(durationMs, delayMs, FastOutSlowInEasing)) else a.snapTo(target)
    }
    return a.asState()
}

/** A 0..1 loop while [active] (and motion is allowed); rests at 0 otherwise. */
@Composable
fun loopWhile(active: Boolean, periodMs: Int): State<Float> {
    val motion = LocalMotion.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(active && motion) {
        if (active && motion) while (isActive) { a.snapTo(0f); a.animateTo(1f, tween(periodMs, easing = LinearEasing)) }
        else a.snapTo(0f)
    }
    return a.asState()
}

/** A pulse that plays [times] times whenever [key] changes, then stops (no endless redraws). */
@Composable
fun finitePulse(key: Any?, enabled: Boolean, times: Int = 3, periodMs: Int = 1300): State<Float> {
    val motion = LocalMotion.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(key, enabled && motion) {
        if (!(enabled && motion)) { a.snapTo(0f); return@LaunchedEffect }
        repeat(times) { a.snapTo(0f); a.animateTo(1f, tween(periodMs, easing = FastOutSlowInEasing)) }
        a.snapTo(0f)
    }
    return a.asState()
}

/** Click with a soft press-down scale (draw layer only) on top of the normal ripple. */
fun Modifier.pressClick(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val motion = LocalMotion.current
    val scale by animateFloatAsState(if (pressed && motion) 0.97f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = src, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
}

/** Remembers which list items already made their entrance, so scrolling back does not replay it. */
class SeenKeys { internal val keys = HashSet<Any>() }

/** Staggered entrance for the first items of a list, once per key per screen visit. */
@Composable
fun Modifier.enterOnce(seen: SeenKeys, key: Any, index: Int): Modifier {
    val first = remember(key) { seen.keys.add(key) }
    return if (first && index < 10) riseIn(delayMs = 45 * index) else this
}

/**
 * Text that types itself out. The full text is laid out invisibly underneath, so the card keeps its final height
 * and nothing below it jumps while letters appear.
 */
@Composable
fun TypewriterText(text: String, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, charMs: Long = 30) {
    val motion = entranceAllowed()
    var shown by remember(text) { mutableIntStateOf(if (motion) 0 else text.length) }
    LaunchedEffect(text, motion) {
        if (!motion) { shown = text.length; return@LaunchedEffect }
        delay(120)
        while (shown < text.length) { delay(charMs); shown = minOf(text.length, shown + 4) }
    }
    Box {
        Text(text, style = style, color = Color.Transparent)
        Text(text.take(shown), style = style, color = color)
    }
}

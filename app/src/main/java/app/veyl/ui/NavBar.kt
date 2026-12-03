package app.veyl.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Tab(val label: String, val on: ImageVector, val off: ImageVector)

private val TABS = listOf(
    Tab("Timeline", Icons.Rounded.Timeline, Icons.Outlined.Timeline),
    Tab("Apps", Icons.Rounded.Widgets, Icons.Outlined.Widgets),
    Tab("Battery", Icons.Rounded.ElectricBolt, Icons.Outlined.ElectricBolt),
    Tab("Settings", Icons.Rounded.Tune, Icons.Outlined.Tune),
)

/**
 * A floating glass pill. The selected tab grows into a lit capsule with a filled icon and its name; the others stay
 * as quiet outline icons. Every tab keeps its name for screen readers.
 */
@Composable
fun VeylNavBar(selected: Int?, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 10.dp, top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().height(64.dp)
                .shadow(18.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(cs.surfaceContainerHigh, cs.surfaceContainer)))
                .border(1.dp, Brush.verticalGradient(listOf(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))), shape)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEachIndexed { i, t -> NavItem(t, selected == i) { onSelect(i) } }
        }
    }
}

@Composable
private fun NavItem(t: Tab, sel: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(if (sel) cs.primary.copy(alpha = 0.20f) else Color.Transparent, motionSpec(motion, tween(260)), label = "tabBg")
    val tint by animateColorAsState(if (sel) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.75f), motionSpec(motion, tween(260)), label = "tabTint")
    val pop by animateFloatAsState(if (sel && motion) 1f else 0.92f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "tabPop")
    Row(
        Modifier.height(46.dp).clip(RoundedCornerShape(23.dp)).background(bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                if (!sel) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics { selected = sel; contentDescription = t.label }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (sel) t.on else t.off, null, tint = tint, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop })
        AnimatedVisibility(sel,
            enter = if (motion) expandHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200, 60)) else fadeIn(tween(0)),
            exit = if (motion) shrinkHorizontally(tween(200)) + fadeOut(tween(120)) else fadeOut(tween(0))) {
            Row {
                Spacer(Modifier.width(8.dp))
                Text(t.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.primary, maxLines = 1)
            }
        }
    }
}

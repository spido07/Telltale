package app.veyl.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.veyl.R

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

object Sev {
    val red = Color(0xFFFF6B6B); val redBg = Color(0x24FF6B6B)
    val amber = Color(0xFFFFC35C); val amberBg = Color(0x24FFC35C)
    val green = Color(0xFF4FD69C); val greenBg = Color(0x244FD69C)
}

private fun t(size: Int, w: FontWeight, track: Double = 0.0, line: Int = (size * 1.35).toInt()) = TextStyle(
    fontFamily = Inter, fontWeight = w, fontSize = size.sp, letterSpacing = track.em, lineHeight = line.sp,
    fontFeatureSettings = "tnum, cv11, ss01",
)

private val VeylType = Typography(
    displayLarge = t(40, FontWeight.ExtraBold, -0.04), displayMedium = t(32, FontWeight.ExtraBold, -0.035),
    headlineLarge = t(28, FontWeight.ExtraBold, -0.03), headlineMedium = t(22, FontWeight.Bold, -0.02),
    headlineSmall = t(19, FontWeight.Bold, -0.02), titleLarge = t(17, FontWeight.Bold, -0.015),
    titleMedium = t(14, FontWeight.SemiBold, -0.01), titleSmall = t(13, FontWeight.SemiBold),
    bodyLarge = t(15, FontWeight.Normal), bodyMedium = t(13, FontWeight.Normal), bodySmall = t(12, FontWeight.Normal),
    labelLarge = t(13, FontWeight.SemiBold), labelMedium = t(11, FontWeight.SemiBold, 0.02), labelSmall = t(10, FontWeight.Bold, 0.1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8B9CFF), onPrimary = Color(0xFF11132A), secondary = Color(0xFFC3A6FF), tertiary = Color(0xFF5CD6FF),
    background = Color(0xFF0C0D12), surface = Color(0xFF14151C), surfaceContainer = Color(0xFF1B1D27),
    surfaceContainerHigh = Color(0xFF232634), onBackground = Color(0xFFF2F3F8), onSurface = Color(0xFFF2F3F8),
    onSurfaceVariant = Color(0xFF9499AD), outlineVariant = Color(0xFF2A2D3D),
)

private val Light = lightColorScheme(
    primary = Color(0xFF4F5FD6), secondary = Color(0xFF7A5BD9), tertiary = Color(0xFF0E8FB8),
    background = Color(0xFFF6F7FB), surface = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFEEF0F7),
    surfaceContainerHigh = Color(0xFFE4E7F2), onSurfaceVariant = Color(0xFF5E6378), outlineVariant = Color(0xFFDADDE8),
)

@Composable
fun VeylTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    // Wallpaper colours for accents; Veyl's own deep surfaces keep the look consistent.
    val scheme = if (dark) dynamicDarkColorScheme(ctx).copy(
        background = Dark.background, surface = Dark.surface, surfaceContainer = Dark.surfaceContainer,
        surfaceContainerHigh = Dark.surfaceContainerHigh, onSurfaceVariant = Dark.onSurfaceVariant, outlineVariant = Dark.outlineVariant,
    ) else dynamicLightColorScheme(ctx).copy(background = Light.background, surface = Light.surface)
    MaterialTheme(colorScheme = scheme, typography = VeylType, content = content)
}

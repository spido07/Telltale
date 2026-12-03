package app.veyl.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.enableEdgeToEdge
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

/** The user's choice in Settings › Appearance. */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Same as phone"), LIGHT("light", "Light"), DARK("dark", "Dark");
    companion object { fun fromKey(k: String?) = entries.firstOrNull { it.key == k } ?: SYSTEM }
}

/** Kept in plain preferences so the right theme is there on the very first frame, with no flash. */
object ThemePrefs {
    var mode by androidx.compose.runtime.mutableStateOf(ThemeMode.SYSTEM); private set
    private var loaded = false
    fun load(ctx: android.content.Context) {
        if (loaded) return
        mode = ThemeMode.fromKey(ctx.getSharedPreferences("ui", 0).getString("theme_mode", null)); loaded = true
    }
    fun set(ctx: android.content.Context, m: ThemeMode) {
        mode = m; loaded = true
        ctx.getSharedPreferences("ui", 0).edit().putString("theme_mode", m.key).apply()
    }
}

@Composable
fun VeylTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    ThemePrefs.load(ctx.applicationContext)
    val dark = when (ThemePrefs.mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    // Status bar icons follow Veyl's theme, not only the phone's.
    val activity = ctx as? androidx.activity.ComponentActivity
    androidx.compose.runtime.LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear),
            navigationBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear))
    }
    // Wallpaper colours for accents; Veyl's own deep surfaces keep the look consistent.
    // Android 11 has no wallpaper colours: Veyl's own schemes are used there.
    val scheme = if (android.os.Build.VERSION.SDK_INT < 31) (if (dark) Dark else Light) else if (dark) dynamicDarkColorScheme(ctx).copy(
        background = Dark.background, surface = Dark.surface, surfaceContainer = Dark.surfaceContainer,
        surfaceContainerHigh = Dark.surfaceContainerHigh, onSurfaceVariant = Dark.onSurfaceVariant, outlineVariant = Dark.outlineVariant,
    ) else dynamicLightColorScheme(ctx).copy(background = Light.background, surface = Light.surface)
    androidx.compose.runtime.CompositionLocalProvider(app.veyl.ui.LocalMotion provides app.veyl.ui.rememberMotionAllowed()) {
        MaterialTheme(colorScheme = scheme, typography = VeylType, content = content)
    }
}

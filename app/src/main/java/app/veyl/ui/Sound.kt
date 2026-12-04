package app.veyl.ui

import android.media.AudioManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Veyl's own "Button sounds" switch (Settings › Appearance). Set by VeylState when it loads and when the switch changes. */
object ButtonSounds {
    @Volatile var enabled = true
}

/**
 * A soft click for the few buttons that act (Fix, Manage, Stop, Check now, setup's main button) — not for every tap.
 * It plays through AudioManager so it works even when the phone's own touch sounds are off; Veyl's switch turns it off.
 */
@Composable
fun rememberClick(): () -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) {
        val audio: AudioManager? = ctx.getSystemService(AudioManager::class.java)
        val play: () -> Unit = { if (ButtonSounds.enabled) runCatching { audio?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.6f) } }
        play
    }
}

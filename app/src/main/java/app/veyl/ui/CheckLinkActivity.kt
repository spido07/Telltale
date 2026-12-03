package app.veyl.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.veyl.core.LinkVerdict
import app.veyl.system.LinkScanner
import app.veyl.ui.theme.VeylTheme

/**
 * Small see-through screen that checks a link and shows the verdict. Opened from the text-selection menu
 * ("Check with Veyl"), from Share, from the Quick Settings tile or from Veyl's settings. With the clipboard
 * action it reads the clipboard once the window has focus: Android allows that only for the app in front.
 */
class CheckLinkActivity : ComponentActivity() {
    private var verdicts by mutableStateOf<List<LinkVerdict>?>(null)
    private var fromClipboard = false
    private var clipboardRead = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = when (intent?.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
        fromClipboard = intent?.action == ACTION_CHECK_CLIPBOARD
        if (!fromClipboard) show(text.orEmpty())
        setContent {
            VeylTheme {
                LinkResultDialog(verdicts, canClearClipboard = fromClipboard,
                    onClear = { LinkScanner.clearClip(this); Toast.makeText(this, "Clipboard cleared", Toast.LENGTH_SHORT).show(); finish() },
                    onDismiss = ::finish, onWindowFocused = ::readClipboardOnce)
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) readClipboardOnce()
    }

    private fun readClipboardOnce() {
        if (!fromClipboard || clipboardRead) return
        clipboardRead = true
        show(LinkScanner.clipText(this).orEmpty())
    }

    private fun show(text: String) {
        val result = LinkScanner.guard(this).checkText(text.take(20_000))
        verdicts = result
        LinkScanner.record(this, result)
        LinkScanner.warn(this, result)
    }

    companion object {
        const val ACTION_CHECK_CLIPBOARD = "app.veyl.action.CHECK_CLIPBOARD"
    }
}

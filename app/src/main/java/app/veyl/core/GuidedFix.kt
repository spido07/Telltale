package app.veyl.core

/** A system Settings page, and the option on it that Settings should scroll to and highlight (null: just open the page). */
data class FixTarget(val action: String, val highlight: String?)

/**
 * Settings honours the highlight key on Android 9+ and One UI: it scrolls to that switch and flashes it.
 * A phone that ignores the key still opens the page.
 */
object GuidedFix {
    const val EXTRA_KEY = ":settings:fragment_args_key"
    const val EXTRA_ARGS = ":settings:show_fragment_args"
    const val APP_PERMISSIONS_KEY = "permission_settings"

}

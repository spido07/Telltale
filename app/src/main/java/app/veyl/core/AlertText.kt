package app.veyl.core

/**
 * The second line of an alert notification: what happened in everyday words and what to do about it.
 * The technical detail (Android permission and op names) stays in the timeline, never in a notification.
 */
object AlertText {
    fun body(e: Event): String = when (e.kind) {
        "sensor", "security", "screen" -> e.details // already written for people
        "access" -> if (e.key.contains(":BACKGROUND:"))
            "You weren't using the app when this happened. If you didn't expect it, tap to check its permissions."
            else "Tap to see what it used and when."
        "grant" -> "If you didn't allow this, tap to review it in Telltale. You can take the access away in your phone's settings."
        "install" -> "It didn't come from an app store. Keep it only if you trust where you got it."
        "special_on" -> "This lets an app see or control a lot on your phone. If you didn't turn it on, tap to check."
        else -> "Tap to see what happened."
    }
}

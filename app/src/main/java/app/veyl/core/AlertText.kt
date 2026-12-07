package app.veyl.core

/**
 * The second line of an alert notification: one short sentence anyone understands at a glance. Everything else
 * (who made the app, how long, Android's names) stays in the timeline, never in a notification.
 */
object AlertText {
    /** Which line of a camera or microphone record says the most, best first. */
    private val SENSOR_LINES = listOf("Why this alert", "Probably", "Phones do this", "Your screen", "It was the app")

    fun body(e: Event): String = when (e.kind) {
        "sensor" -> e.details.lines().let { l -> SENSOR_LINES.firstNotNullOfOrNull { start -> l.firstOrNull { it.startsWith(start) } } } ?: "Tap to see more."
        "screen" -> e.details // already one short line
        "security" -> e.details.substringBefore(". ").removeSuffix(".") + "."
        "access" -> if (e.key.contains(":BACKGROUND:")) "You weren't using it. Tap to check." else "Tap to see more."
        "grant" -> "Not you? Tap to check."
        "install" -> "It didn't come from an app store. Tap to check."
        "special_on" -> "It can see or control a lot on your phone. Not you? Tap to check."
        else -> "Tap to see more."
    }
}

package app.veyl.core

/** An app's latest screen capture, from Android's own record (the PROJECT_MEDIA app-op): when it last started recording or sharing the screen. */
data class ScreenCapture(val pkg: String, val time: Long)

/** Screen recording, screen sharing and casting to another display, turned into timeline events. */
object ScreenWatch {
    /**
     * Screen captures since [floor]. An installed app → Alert: it could see everything on screen. A built-in app (the
     * phone's own recorder, casting) → Normal: logged, no noise. The key stays the same for the same capture, so a
     * record seen again on the next check is not stored twice.
     */
    fun captureEvents(caps: List<ScreenCapture>, floor: Long, now: Long, labelOf: (String) -> String, isSystem: (String) -> Boolean): List<Event> =
        caps.filter { it.time >= floor && it.time <= now + 60_000 }.map { c ->
            val system = isSystem(c.pkg)
            Event(c.time, if (system) Severity.NORMAL else Severity.ALERT, "screen", c.pkg,
                "${labelOf(c.pkg)} started recording or sharing your screen",
                if (system) "A built-in app captured your screen, for example the screen recorder or casting to a TV."
                else "This app could see everything on your screen, including messages and anything you type. If you didn't start this, stop it from the notification shade and check the app.",
                "screen:capture:${c.pkg}:${c.time / 60_000}")
        }

    /**
     * Casting or mirroring to a TV or another display. [oldPrint] is what the previous check saw ([fingerprint]); null on
     * the very first look, which only sets the baseline. A display that appears, or a different set of displays, alerts once.
     */
    fun displayEvents(oldPrint: Long?, names: List<String>, now: Long): List<Event> {
        val print = fingerprint(names)
        if (oldPrint == null || names.isEmpty() || print == oldPrint) return emptyList()
        return listOf(Event(now, Severity.ALERT, "screen", null, "Your screen is being shown on another display",
            "Shown on: ${names.joinToString()}. If you didn't start casting or screen mirroring, stop it from the notification shade.",
            "screen:display:$print:${now / 60_000}"))
    }

    /** One number for a set of display names, so it fits the store's key/value table; 0 means no display. */
    fun fingerprint(names: List<String>): Long =
        if (names.isEmpty()) 0L else (names.sorted().joinToString("\n").hashCode().toLong() and 0xFFFFFFFFL) or (1L shl 40)
}

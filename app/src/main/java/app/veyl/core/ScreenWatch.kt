package app.veyl.core

/**
 * An app recording or sharing the screen, or asking to. [pkg] is null when the app is not known. [started]: the capture is
 * known to have begun, not only asked for. [asked]: when Android's prompt opened, which tells two captures apart.
 */
data class ScreenCapture(val pkg: String?, val time: Long, val started: Boolean = true, val asked: Long = time)

/** Screen recording, screen sharing and casting to another display, turned into timeline events. */
object ScreenWatch {
    /**
     * Screen captures since [floor]. An installed app → Alert: it could see everything on screen. A built-in app (the
     * phone's own recorder, casting) → Normal: logged, no noise. The key stays the same for the same capture, so a
     * record seen again on the next check is not stored twice.
     */
    fun captureEvents(caps: List<ScreenCapture>, floor: Long, now: Long, labelOf: (String) -> String, isSystem: (String) -> Boolean): List<Event> =
        caps.filter { it.time >= floor && it.time <= now + 60_000 }.map { c ->
            val system = c.pkg != null && isSystem(c.pkg)
            Event(c.time, if (system) Severity.NORMAL else Severity.ALERT, "screen", c.pkg,
                "${c.pkg?.let(labelOf) ?: "An app"} ${if (c.started) "can see" else "asked to see"} your screen",
                if (system) "A built-in app captured your screen, for example the screen recorder or casting to a TV."
                else "Not you? Stop it from the notification shade.",
                "screen:capture:${c.pkg ?: "?"}:${c.asked / 1000}")
        }

    /**
     * While an app captures the screen Android lets it draw over other apps, and takes that back at the end. That is part
     * of the share, not a permission the user gave: for apps in [captures] it is left out, unless they had it before.
     * [captures] holds recent shares only, so an app that keeps the access afterwards is still reported.
     */
    fun withoutShareOverlay(now: Map<String, AppSnapshot>, before: Map<String, AppSnapshot>?, captures: List<ScreenCapture>): Map<String, AppSnapshot> {
        val sharing = captures.mapNotNullTo(HashSet()) { it.pkg }
        if (sharing.isEmpty()) return now
        return now.mapValues { (pkg, a) ->
            if (pkg in sharing && before?.get(pkg)?.special?.contains("overlay") == false) a.copy(special = a.special - "overlay") else a
        }
    }

    /**
     * Casting or mirroring to a TV or another display. [oldPrint] is what the previous check saw ([fingerprint]); null on
     * the very first look, which only sets the baseline. A display that appears, or a different set of displays, alerts once.
     */
    fun displayEvents(oldPrint: Long?, names: List<String>, now: Long): List<Event> {
        val print = fingerprint(names)
        if (oldPrint == null || names.isEmpty() || print == oldPrint) return emptyList()
        return listOf(Event(now, Severity.ALERT, "screen", null, "Your screen is being shown on another display",
            "Shown on: ${names.joinToString()}. Not you? Stop it from the notification shade.",
            "screen:display:$print:${now / 60_000}"))
    }

    /** One number for a set of display names, so it fits the store's key/value table; 0 means no display. */
    fun fingerprint(names: List<String>): Long =
        if (names.isEmpty()) 0L else (names.sorted().joinToString("\n").hashCode().toLong() and 0xFFFFFFFFL) or (1L shl 40)
}

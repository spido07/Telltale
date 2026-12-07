package app.veyl.core

/** One camera/mic access from Android's app-ops record. [op] is CAMERA or MIC; [tag] the app's declared feature; [proxy] the app it acted for. */
data class OpAccess(val pkg: String, val op: String, val time: Long, val durationMs: Long, val tag: String?, val proxy: String?)

/**
 * One use of the camera or microphone. [pkg] is null when Android did not name the app; [candidates] then lists the
 * apps that could have been it. [lens] is "front", "back" or null. [onScreen]: the app was the one on screen.
 * [ongoing]: still in use when recorded (reported early for long uses). [guess]: what it probably was, in words, when
 * Veyl ruled out the apps instead of reading the name from Android.
 */
data class SensorUse(
    val time: Long, val sensor: String, val pkg: String?, val candidates: List<String>, val durationMs: Long,
    val lens: String?, val screenOn: Boolean, val onScreen: Boolean, val tag: String?, val proxy: String?, val ongoing: Boolean = false, val guess: String? = null,
)

/** Finds which app's access matches a camera/mic use Veyl saw open at [start] and close at [end]. */
object OpMatch {
    private const val BEFORE_MS = 3_000L
    private const val AFTER_MS = 1_000L

    fun pick(ops: List<OpAccess>, sensor: String, start: Long, end: Long, self: String): OpAccess? =
        ops.filter { it.op == sensor && it.pkg != self && it.time in (start - BEFORE_MS)..(end + AFTER_MS) }
            .minByOrNull { kotlin.math.abs(it.time - start) }
}

/** Plain words for a camera/mic use: the title, the one-line summary and the opened details. */
object SensorText {
    fun duration(ms: Long): String = when {
        ms < 1_000 -> "%.1f s".format(ms / 1000.0)
        ms < 60_000 -> "${(ms + 500) / 1000} s"
        else -> "${ms / 60_000} min ${(ms % 60_000) / 1000} s"
    }

    private fun noun(u: SensorUse) = when {
        u.sensor == "MIC" -> "microphone"
        u.lens != null -> "${u.lens} camera"
        else -> "camera"
    }

    fun title(u: SensorUse, label: (String) -> String): String {
        val n = noun(u)
        return when {
            u.guess != null -> "${u.guess} ${if (u.ongoing) "is probably using" else "probably used"} the $n"
            u.pkg != null -> "${label(u.pkg)} ${if (u.ongoing) "is using" else "used"} the $n"
            u.candidates.isNotEmpty() -> "${n.substringAfterLast(' ').replaceFirstChar(Char::uppercase)} used by one of: ${u.candidates.joinToString { label(it) }}"
            else -> "An app used the $n"
        }
    }

    fun summary(u: SensorUse, todayCount: Int): String = buildList {
        add(if (u.ongoing) "${duration(u.durationMs)}+" else duration(u.durationMs))
        add(if (u.screenOn) "screen on" else "screen off")
        if (todayCount > 1) add("$todayCount× today")
    }.joinToString(" · ")

    fun details(
        u: SensorUse, company: String?, system: Boolean, purpose: String?, reason: String?,
        label: (String) -> String, grantMissing: Boolean,
    ): String = buildList {
        if (reason != null) add("Why this alert: $reason.")
        val maker = listOfNotNull(company, if (system) "system app" else null).joinToString(" · ")
        if (u.pkg != null && maker.isNotEmpty()) add(maker)
        if (purpose != null) add("Probably $purpose.")
        if (u.proxy != null) add("On behalf of ${label(u.proxy)}")
        add(when {
            u.onScreen -> "It was the app on your screen."
            u.screenOn -> "Your screen was on, showing another app."
            else -> "Your screen was off."
        })
        if (u.guess != null) {
            add("No app that can use the ${if (u.sensor == "MIC") "microphone" else "camera"} was seen running, so this was most likely the phone's own software.")
            if (u.pkg == null && u.sensor == "CAMERA" && u.lens == "front") add("Phones do this for face unlock, or to keep the screen on while you look at it.")
        }
        if (u.pkg == null || u.guess != null) add(if (grantMissing) "Turn on Settings › Advanced: full access history and Telltale will name every app, Samsung and Google ones included."
            else "Android kept no record of which app it was.")
    }.joinToString("\n")

    /** Whether the user was using the app: it was on screen when the use started (or still is), with the screen on. */
    fun onScreen(pkg: String?, topAtStart: String?, topAtEnd: String?, screenOn: Boolean): Boolean =
        screenOn && pkg != null && (pkg == topAtStart || pkg == topAtEnd)

    /** Use by the app on screen is a plain record; otherwise the expected-use decision sets alert or notice. */
    fun event(u: SensorUse, d: ExpectedUse.Decision, label: (String) -> String, details: String): Event {
        val sev = when {
            u.onScreen && u.pkg != null -> Severity.NORMAL
            d.alert -> Severity.ALERT
            else -> Severity.NOTICE
        }
        val who = u.pkg ?: "?"
        return Event(u.time, sev, "sensor", u.pkg, title(u, label), details,
            "sensor:${u.sensor}:$who:${u.time / 1000}${if (u.ongoing) ":live" else ""}")
    }
}

/** On the Timeline, one app's uses of one sensor on one day show as a single card (the latest) with a count. */
object SensorCollapse {
    fun collapse(events: List<Event>, dayOf: (Long) -> Long): List<Pair<Event, Int>> {
        val counts = HashMap<String, Int>()
        fun id(e: Event) = e.key.split(':').let { p -> "${p.getOrNull(1)}:${e.pkg ?: "?"}:${dayOf(e.time)}" }
        for (e in events) if (e.kind == "sensor") counts.merge(id(e), 1, Int::plus)
        val seen = HashSet<String>()
        return events.mapNotNull { e ->
            if (e.kind != "sensor") e to 1
            else { val k = id(e); if (seen.add(k)) e to counts.getValue(k) else null }
        }
    }
}

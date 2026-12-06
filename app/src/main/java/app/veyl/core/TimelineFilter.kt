package app.veyl.core

import app.veyl.data.Filter

internal val PERMISSION_KINDS = setOf("grant", "revoke", "special_on", "special_off")
internal val APP_KINDS = setOf("install", "update", "uninstall")

/** Which Timeline button an event shows under. */
fun Event.matches(f: Filter) = when (f) {
    Filter.ALL -> true
    // Anything Veyl rates above routine: red alerts, plus notices such as a user app getting access or a new app.
    Filter.ALERTS -> severity != Severity.NORMAL
    Filter.BACKGROUND -> (kind == "access" || kind == "sensor") && title.contains("in the background")
    Filter.PERMISSIONS -> kind in PERMISSION_KINDS
    Filter.APPS -> kind in APP_KINDS
}

/** Event kinds older versions saved for features that are gone (battery use, overheating); never shown. */
private val RETIRED_KINDS = setOf("unusual_use", "heat")

fun withoutRetired(events: List<Event>): List<Event> = events.filter { it.kind !in RETIRED_KINDS }

/**
 * A long camera/mic use is saved once while it runs (key ends in ":live") and again when it ends. Once the final record
 * exists, the live one is dropped so the use shows and counts once.
 */
fun withoutSuperseded(events: List<Event>): List<Event> {
    val finished = events.filter { it.kind == "sensor" && !it.key.endsWith(":live") }.mapTo(HashSet()) { it.key }
    return events.filter { !(it.kind == "sensor" && it.key.endsWith(":live") && it.key.removeSuffix(":live") in finished) }
}

/** How many of [events] each Timeline button would show. */
private val OLD_NAME = Regex("""\b(Veyl|Sentri|OnGuard)\b""")

/** Rows saved before the rename to Telltale still carry the old name; show the current one. */
fun withCurrentName(events: List<Event>): List<Event> = events.map { e ->
    if (OLD_NAME.containsMatchIn(e.title) || OLD_NAME.containsMatchIn(e.details))
        e.copy(title = OLD_NAME.replace(e.title, "Telltale"), details = OLD_NAME.replace(e.details, "Telltale")) else e
}

fun filterCounts(events: List<Event>): Map<Filter, Int> = Filter.entries.associateWith { f -> events.count { it.matches(f) } }

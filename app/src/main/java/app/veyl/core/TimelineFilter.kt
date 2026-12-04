package app.veyl.core

import app.veyl.data.Filter

private val PERMISSION_KINDS = setOf("grant", "revoke", "special_on", "special_off")
private val APP_KINDS = setOf("install", "update", "uninstall")

/** Which Timeline button an event shows under. */
fun Event.matches(f: Filter) = when (f) {
    Filter.ALL -> true
    // Anything Veyl rates above routine: red alerts, plus notices such as a user app getting access or a new app.
    Filter.ALERTS -> severity != Severity.NORMAL
    Filter.BACKGROUND -> (kind == "access" || kind == "sensor") && title.contains("in the background")
    Filter.PERMISSIONS -> kind in PERMISSION_KINDS
    Filter.APPS -> kind in APP_KINDS
}

/** How many of [events] each Timeline button would show. */
fun filterCounts(events: List<Event>): Map<Filter, Int> = Filter.entries.associateWith { f -> events.count { it.matches(f) } }

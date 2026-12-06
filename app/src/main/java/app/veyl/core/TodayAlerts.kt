package app.veyl.core

/** The red alerts behind the main card's number: what the "alerts today" screen lists. */
object TodayAlerts {
    fun of(events: List<Event>, startOfToday: Long): List<Event> =
        withoutSuperseded(events).filter { it.time >= startOfToday && it.severity == Severity.ALERT }.sortedByDescending { it.time }

    /** One line saying what actually happened, newest first; [more] words "first title, and N more" in the chosen language. */
    fun summary(alerts: List<Event>, more: (String, Int) -> String): String = when (alerts.size) {
        0 -> ""
        1 -> alerts[0].title
        else -> more(alerts[0].title, alerts.size - 1)
    }
}

package app.veyl.core

/** One app's private-data use over the week. [kinds] are Rules category names (CAMERA, MIC, CONTACTS…). */
data class WeeklyApp(val pkg: String, val count: Int, val background: Int, val kinds: Set<String>)

data class WeeklySummary(val apps: List<WeeklyApp>, val total: Int, val alerts: Int, val installs: Int, val grants: Int) {
    companion object {
        private const val WEEK = 7 * 86_400_000L

        /** The last 7 days of Veyl's own records: who touched private data most, plus alerts and app changes. */
        fun of(events: List<Event>, now: Long): WeeklySummary {
            val week = events.filter { it.time in (now - WEEK)..now }
            val access = week.filter { it.kind == "access" && it.pkg != null }
            val apps = access.groupBy { it.pkg!! }.map { (pkg, list) ->
                val parts = list.map { it.key.split(':') }
                WeeklyApp(pkg, list.size, parts.count { it.getOrNull(3) == "BACKGROUND" },
                    parts.mapNotNull { it.getOrNull(2) }.toSortedSet())
            }.sortedWith(compareByDescending<WeeklyApp> { it.background }.thenByDescending { it.count })
            return WeeklySummary(apps, access.size, week.count { it.severity == Severity.ALERT },
                week.count { it.kind == "install" }, week.count { it.kind == "grant" })
        }
    }
}

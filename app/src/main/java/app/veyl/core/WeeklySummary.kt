package app.veyl.core

/** One app's private-data use over the week. [kinds] are Rules category names (CAMERA, MIC, CONTACTS…). */
data class WeeklyApp(val pkg: String, val count: Int, val background: Int, val kinds: Set<String>)

sealed interface WeekLine {
    /** [apps] is 0 when Android named no app for any of the uses. */
    data class Uses(val total: Int, val apps: Int, val alerts: Int, val installs: Int) : WeekLine
    data object NothingSeen : WeekLine
    data object NoCameraOrMic : WeekLine
}

data class WeeklySummary(val apps: List<WeeklyApp>, val total: Int, val alerts: Int, val installs: Int, val grants: Int) {
    /**
     * What the line under "This week" says (the screen words it in the chosen language). Without the access-history
     * permission only camera and microphone use is seen, so an empty week must not claim that nothing touched private data.
     */
    fun line(accessHistoryOn: Boolean): WeekLine = when {
        total > 0 -> WeekLine.Uses(total, apps.size, alerts, installs)
        accessHistoryOn -> WeekLine.NothingSeen
        else -> WeekLine.NoCameraOrMic
    }

    companion object {
        private const val WEEK = 7 * 86_400_000L

        /** One private-data use: who (null when Android named no app), what kind, and whether it was in the background. */
        private class Use(val pkg: String?, val kind: String?, val background: Boolean)

        /**
         * The last 7 days of Veyl's own records: who touched private data most (data reads and camera/mic use),
         * plus alerts and app changes.
         */
        fun of(events: List<Event>, now: Long): WeeklySummary {
            val week = withoutSuperseded(events.filter { it.time in (now - WEEK)..now })
            val uses = week.mapNotNull { e ->
                val p = e.key.split(':')
                when {
                    e.kind == "access" && e.pkg != null -> Use(e.pkg, p.getOrNull(2), p.getOrNull(3) == "BACKGROUND")
                    e.kind == "sensor" ->
                        Use(e.pkg, p.getOrNull(1), e.title.contains("in the background"))
                    else -> null
                }
            }
            val apps = uses.filter { it.pkg != null }.groupBy { it.pkg!! }.map { (pkg, list) ->
                WeeklyApp(pkg, list.size, list.count { it.background }, list.mapNotNull { it.kind }.toSortedSet())
            }.sortedWith(compareByDescending<WeeklyApp> { it.background }.thenByDescending { it.count })
            return WeeklySummary(apps, uses.size, week.count { it.severity == Severity.ALERT },
                week.count { it.kind == "install" }, week.count { it.kind == "grant" })
        }
    }
}

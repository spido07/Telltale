package app.veyl.core

import kotlin.math.roundToInt

/**
 * Today's review tiles. [alerts] follows the same rule as TodayAlerts; [camMic] counts camera and microphone uses
 * (a long use saved twice counts once); [permissionChanges] and [appChanges] are the day's permission and app changes.
 */
data class TodayStats(val alerts: Int, val camMic: Int, val camMicApps: Int, val permissionChanges: Int, val appChanges: Int) {
    val changes get() = permissionChanges + appChanges

    companion object {
        fun of(events: List<Event>, startOfToday: Long): TodayStats {
            val day = withoutSuperseded(events).filter { it.time >= startOfToday }
            val sensor = day.filter { it.kind == "sensor" }
            return TodayStats(day.count { it.severity == Severity.ALERT }, sensor.size, sensor.mapNotNullTo(HashSet()) { it.pkg }.size,
                day.count { it.kind in PERMISSION_KINDS }, day.count { it.kind in APP_KINDS })
        }
    }
}

/**
 * This week's shape: private-data uses per calendar day (oldest first, today last), the 7 days before for comparison,
 * and the kind of data used most (Rules category names: CAMERA, MIC, CONTACTS…).
 */
data class WeekTrend(val daily: List<Int>, val total: Int, val previous: Int, val topKind: String?) {
    /** Change against the week before, in percent; null when the week before had nothing to compare with. */
    val changePercent: Int? get() = if (previous == 0) null else ((total - previous) * 100.0 / previous).roundToInt()

    companion object {
        private const val DAY = 86_400_000L

        /**
         * [daily] uses calendar days (for the bars). [total] and [previous] are whole 7×24-hour spans ending [now], so a
         * half-over today is never weighed against seven full days. The week before counts only when the records reach
         * back two full weeks: after a new install, a cleared history or a capped list it would look falsely empty.
         */
        fun of(events: List<Event>, startOfToday: Long, now: Long): WeekTrend {
            val all = withoutSuperseded(events)
            val uses = all.filter { it.isPrivateUse() }
            val first = startOfToday - 6 * DAY
            val daily = (0 until 7).map { i -> val from = first + i * DAY; uses.count { it.time >= from && it.time < from + DAY } }
            val week = uses.filter { it.time > now - 7 * DAY && it.time <= now }
            val reachesBack = all.any { it.time <= now - 14 * DAY }
            val previous = if (reachesBack) uses.count { it.time > now - 14 * DAY && it.time <= now - 7 * DAY } else 0
            val topKind = week.mapNotNull { it.useKind() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            return WeekTrend(daily, week.size, previous, topKind)
        }
    }
}

private fun Event.isPrivateUse() = (kind == "access" && pkg != null) || kind == "sensor"
private fun Event.useKind(): String? = key.split(':').let { p -> if (kind == "access") p.getOrNull(2) else p.getOrNull(1) }

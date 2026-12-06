package app.veyl.core

enum class CheckStatus { RISK, WARN, OK }

enum class OverviewKind { ALERTS }

/** One line of the review on the main page. [value] + [label] are the tile's big number and caption; [text] is the full sentence. */
data class OverviewLine(val kind: OverviewKind, val status: CheckStatus, val text: String, val value: String = "", val label: String = "")

/** The day at a glance. Unused apps with access live in their own tab in Apps, not here. */
object Overview {
    fun build(alertsToday: Int): List<OverviewLine> = buildList {
        fun s(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        add(if (alertsToday > 0) OverviewLine(OverviewKind.ALERTS, CheckStatus.RISK, s(alertsToday, "alert today", "alerts today"),
                "$alertsToday", if (alertsToday == 1) "alert today" else "alerts today")
            else OverviewLine(OverviewKind.ALERTS, CheckStatus.OK, "No alerts today", "0", "alerts today"))
    }
}

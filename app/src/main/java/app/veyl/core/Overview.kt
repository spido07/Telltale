package app.veyl.core

enum class OverviewKind { ALERTS, SECURITY, APPS, BATTERY, PHONE }

/** One line of the all-in-one review on the main page. [value] + [label] are the tile's big number and caption; [text] is the full sentence. */
data class OverviewLine(val kind: OverviewKind, val status: CheckStatus, val text: String, val value: String = "", val label: String = "") {
    /** One word under the number on the small tiles. */
    val short get() = when (kind) { OverviewKind.ALERTS -> "Alerts"; OverviewKind.SECURITY -> "Security"; OverviewKind.APPS -> "Apps"; OverviewKind.BATTERY -> "Battery"; OverviewKind.PHONE -> "Phone" }
}

/** The day at a glance: alerts, phone security, apps to review, battery, and storage/memory only when something is wrong. */
object Overview {
    fun build(alertsToday: Int, securityToFix: Int, appsToReview: Int, phoneIssues: List<CheckItem>, battery: BatterySample?, healthPercent: Int?): List<OverviewLine> = buildList {
        fun s(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        add(if (alertsToday > 0) OverviewLine(OverviewKind.ALERTS, CheckStatus.RISK, s(alertsToday, "alert today", "alerts today"),
                "$alertsToday", if (alertsToday == 1) "alert today" else "alerts today")
            else OverviewLine(OverviewKind.ALERTS, CheckStatus.OK, "No alerts today", "0", "alerts today"))
        add(if (securityToFix > 0) OverviewLine(OverviewKind.SECURITY, CheckStatus.WARN, s(securityToFix, "security setting to fix", "security settings to fix"),
                "$securityToFix", "to fix")
            else OverviewLine(OverviewKind.SECURITY, CheckStatus.OK, "Security settings look good", "✓", "secure"))
        add(if (appsToReview > 0) OverviewLine(OverviewKind.APPS, CheckStatus.WARN, s(appsToReview, "app worth reviewing", "apps worth reviewing"),
                "$appsToReview", if (appsToReview == 1) "app to review" else "apps to review")
            else OverviewLine(OverviewKind.APPS, CheckStatus.OK, "No apps need a look", "✓", "apps look fine"))
        if (battery != null) add(battery(battery, healthPercent))
        phoneIssues.maxByOrNull { -it.status.ordinal }?.let { add(OverviewLine(OverviewKind.PHONE, it.status, it.title, "!", it.title)) }
    }

    private fun battery(b: BatterySample, health: Int?): OverviewLine {
        val t = "%.0f °C".format(b.tempC)
        val pct = "${b.level}%"
        return when {
            b.tempC >= 45 -> OverviewLine(OverviewKind.BATTERY, CheckStatus.RISK, "Battery is very hot ($t)", pct, "very hot · $t")
            b.tempC >= 40 -> OverviewLine(OverviewKind.BATTERY, CheckStatus.WARN, "Battery is warm ($t)", pct, "warm · $t")
            b.level <= 15 && !b.plugged -> OverviewLine(OverviewKind.BATTERY, CheckStatus.WARN, "Battery low (${b.level}%)", pct, "low · charge soon")
            health != null && health < 80 -> OverviewLine(OverviewKind.BATTERY, CheckStatus.WARN, "Battery health $health%: holds less charge", pct, "health $health%")
            else -> OverviewLine(OverviewKind.BATTERY, CheckStatus.OK, "Battery ${b.level}%${if (b.plugged) ", charging" else ""} · $t", pct,
                "${if (b.plugged) "charging" else "battery"} · $t")
        }
    }
}

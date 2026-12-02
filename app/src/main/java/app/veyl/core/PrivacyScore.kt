package app.veyl.core

/** 100 − 12 per background sensitive access this week − 4 per granted sensitive permission (by friendly name); floor 0. */
object PrivacyScore {
    fun sensitiveGranted(app: AppSnapshot): Set<String> = app.granted.mapNotNull { Rules.friendlyPermission(it) }.toSet()

    fun score(app: AppSnapshot, backgroundAlertsThisWeek: Int): Int =
        (100 - 12 * backgroundAlertsThisWeek - 4 * sensitiveGranted(app).size).coerceAtLeast(0)
}

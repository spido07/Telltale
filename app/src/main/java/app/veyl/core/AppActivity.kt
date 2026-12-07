package app.veyl.core

/** A foreground-service start or stop, as Android's usage history records it. [service]: the service's class name. */
data class ServiceEvent(val pkg: String, val started: Boolean, val time: Long, val service: String = "")

/** An app not opened for a long time that still holds sensitive permissions. */
data class SleepingApp(val pkg: String, val idleDays: Int, val permissions: List<String>)

/** Pure rules over Android's usage history (read with the user's Usage access switch; nothing leaves the phone). */
object AppActivity {
    const val SLEEP_DAYS = 30
    private const val DAY = 86_400_000L

    /**
     * Apps whose background service is running right now, with the time it started. Nothing survives a restart, but a
     * phone that goes off writes no stop for what was running, so events before [bootTime] do not count. An app can run
     * several services: it is running until the last one stops.
     */
    fun runningNow(events: List<ServiceEvent>, self: String, bootTime: Long = 0L): Map<String, Long> {
        val since = HashMap<Pair<String, String>, Long>()
        for (e in events.sortedBy { it.time }) {
            if (e.pkg == self || e.time < bootTime) continue
            val k = e.pkg to e.service
            if (e.started) since[k] = e.time else since.remove(k)
        }
        return since.entries.groupBy({ it.key.first }, { it.value }).mapValues { it.value.min() }
    }

    /**
     * Apps you installed, with a sensitive permission, not opened for [SLEEP_DAYS] days (counted from install when
     * never opened). Most idle first. System apps are left out: they cannot be uninstalled and are trusted.
     */
    fun sleeping(apps: Map<String, AppSnapshot>, lastUsed: Map<String, Long>, installed: Map<String, Long>, now: Long): List<SleepingApp> =
        apps.values.mapNotNull { a ->
            if (a.installer == null) return@mapNotNull null
            val perms = PrivacyScore.sensitiveGranted(a).toList()
            if (perms.isEmpty()) return@mapNotNull null
            val since = lastUsed[a.pkg]?.takeIf { it > 0 } ?: installed[a.pkg] ?: return@mapNotNull null
            val idle = ((now - since) / DAY).toInt()
            if (idle < SLEEP_DAYS) null else SleepingApp(a.pkg, idle, perms)
        }.sortedByDescending { it.idleDays }
}

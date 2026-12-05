package app.veyl.work

import app.veyl.core.AccessRecord
import app.veyl.core.AppSnapshot
import app.veyl.core.BatterySample
import app.veyl.core.Event
import app.veyl.core.PowerSnapshot
import app.veyl.core.UsageBaseline
import app.veyl.core.Rules
import app.veyl.core.Severity
import app.veyl.core.SnapshotDiff
import java.time.Instant
import java.time.ZoneId

interface EventStore {
    /** Stores events whose key is new; returns only the ones actually stored. */
    fun insertIfNew(events: List<Event>): List<Event>
    fun lastSnapshot(): Map<String, AppSnapshot>?
    fun saveSnapshot(s: Map<String, AppSnapshot>)
    fun getLong(key: String): Long?
    fun putLong(key: String, value: Long)
    fun addBatterySample(s: BatterySample)
    /** Camera/mic uses the live watcher recorded since [since]. */
    fun sensorUses(since: Long): List<app.veyl.core.SensorUse> = emptyList()
    fun prune(olderThan: Long)
    fun addPowerSnapshot(s: PowerSnapshot)
    fun powerSnapshots(since: Long): List<PowerSnapshot>
    fun prunePower(olderThan: Long)
}

interface Source {
    fun snapshot(): Map<String, AppSnapshot>
    /** Last access per app and op from Android's app-ops service (binder call, no dumpsys); null if unreadable. */
    fun accessRecords(): List<AccessRecord>?
    fun grants(): Grants
    fun battery(): BatterySample
    fun labelOf(pkg: String): String
    /** Built-in system app: its background access is logged as Normal, never Alert. */
    fun isSystem(pkg: String): Boolean
    /** Each app's battery use since the last full charge (mAh, needs BATTERY_STATS); null if unreadable. */
    fun appPower(): Map<String, Double>? = null
    /** Phone-wide security settings and heat right now; null if unreadable. */
    fun securityState(): app.veyl.core.SecurityState? = null
}

/** Developer permissions granted once over adb: GET_APP_OPS_STATS (access history) and BATTERY_STATS (battery usage). */
data class Grants(val appOps: Boolean, val batteryStats: Boolean) {
    val accessHistory get() = appOps
}

/** A user app was given a sensitive permission (system apps' grants are Normal and stay quiet). */
private fun Event.isUserGrant() = kind == "grant" && severity == Severity.NOTICE

/** [freshAlerts] = new Alert events, plus permissions given to user apps, that happened since the previous check; these make noise. First run: none. */
data class CheckResult(val newEvents: List<Event>, val freshAlerts: List<Event>) {
    val alerts get() = freshAlerts.size
}

/** One check: collect, compare, store. Alerting is the caller's job. */
class CheckRunner(
    private val store: EventStore,
    private val source: Source,
    private val clock: () -> Long,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    fun run(): CheckResult {
        val now = clock()
        val events = ArrayList<Event>()

        val snap = source.snapshot()
        val previous = store.lastSnapshot()
        events += SnapshotDiff.diff(previous, snap, now, source::isSystem)

        if (store.getLong(ACCESS_FLOOR) == null) store.putLong(ACCESS_FLOOR, now - SEVEN_DAYS)
        val floor = maxOf(store.getLong(ACCESS_FLOOR)!!, now - NINETY_DAYS)
        if (source.grants().accessHistory) events += accessEvents(now, floor)

        store.addBatterySample(source.battery().copy(time = now))
        store.prune(now - NINETY_DAYS)
        if (source.grants().batteryStats) events += powerReading(now)

        val security = runCatching { source.securityState() }.getOrNull()
        if (security != null) events += app.veyl.core.SecurityWatch.diff(app.veyl.core.SecurityState.decode(store.getLong(SECURITY)), security, now)

        val stored = store.insertIfNew(events)
        if (security != null) store.putLong(SECURITY, security.encode())
        // Only now: if the process dies before this point, the next check re-diffs and reports the change.
        store.saveSnapshot(snap)
        val lastCheck = store.getLong(LAST_CHECK)
        store.putLong(LAST_CHECK, now)
        val fresh = if (lastCheck == null) emptyList()
        else stored.filter { (it.severity == Severity.ALERT || it.isUserGrant()) && it.time > lastCheck - FRESH_SLACK }
        return CheckResult(stored, fresh)
    }

    /** Per-app battery reading (at most every 10 minutes), then the hour-of-day baseline check on it. */
    private fun powerReading(now: Long): List<Event> {
        val last = store.getLong(LAST_POWER)
        if (last != null && now - last in 0 until POWER_EVERY) return emptyList()
        val use = runCatching { source.appPower() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        store.addPowerSnapshot(PowerSnapshot(now, use.entries.sortedByDescending { it.value }.take(POWER_APPS).associate { it.key to it.value }))
        store.putLong(LAST_POWER, now)
        store.prunePower(now - POWER_KEEP)
        return UsageBaseline.findUnusual(store.powerSnapshots(now - POWER_KEEP), now).map { u ->
            val label = source.labelOf(u.pkg)
            Event(now, Severity.NOTICE, "unusual_use", u.pkg, "$label used unusually much battery",
                "About %.0f mAh in the last hour. At this time of day it usually uses about %.0f mAh, so this is %.0f× its normal."
                    .format(u.mah, u.typical, minOf(u.ratio, 999.0)),
                "unusual_use:${u.pkg}:${now / 3_600_000L}")
        }
    }

    private fun accessEvents(now: Long, floor: Long): List<Event> {
        val records = source.accessRecords()
        // A real phone always has some access history: an empty answer is a failed read, never "nothing happened".
        if (records.isNullOrEmpty()) {
            val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val reason = if (records == null) "the app-ops service did not answer" else "it returned no records"
            return listOf(Event(now, Severity.NORMAL, "read_error", null, "Couldn't read access history",
                "Android's access record could not be read ($reason). App and permission changes are still tracked.",
                "read_error:$day"))
        }
        val recent = records.filter { it.timeMillis >= floor && it.timeMillis <= now + 60_000 }
        return Rules.accessEvents(Rules.notCovered(recent, store.sensorUses(floor - 86_400_000L)),
            source::labelOf, source::isSystem)
    }

    companion object {
        /** After "Clear history", access records from before now must not come back. */
        fun onHistoryCleared(store: EventStore, now: Long) = store.putLong(ACCESS_FLOOR, now)

        const val ACCESS_FLOOR = "access_floor"
        const val LAST_CHECK = "last_check"
        const val LAST_POWER = "last_power"
        const val SECURITY = "security_state"
        const val POWER_EVERY = 10 * 60_000L
        const val POWER_APPS = 40
        const val POWER_KEEP = 15 * 86_400_000L
        /** Android may write an access record a moment after it happened; allow one minute of overlap. */
        const val FRESH_SLACK = 60_000L
        const val SEVEN_DAYS = 7 * 86_400_000L
        const val NINETY_DAYS = 90 * 86_400_000L
    }
}

package app.veyl.work

import app.veyl.core.AccessRecord
import app.veyl.core.AppSnapshot
import app.veyl.core.BatterySample
import app.veyl.core.Event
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
    fun prune(olderThan: Long)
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
}

/** Developer permissions granted once over adb: GET_APP_OPS_STATS (access history) and BATTERY_STATS (battery usage). */
data class Grants(val appOps: Boolean, val batteryStats: Boolean) {
    val accessHistory get() = appOps
}

/** [freshAlerts] = new Alert events that happened since the previous check; these make noise. First run: none. */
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
        events += SnapshotDiff.diff(previous, snap, now)

        if (store.getLong(ACCESS_FLOOR) == null) store.putLong(ACCESS_FLOOR, now - SEVEN_DAYS)
        val floor = maxOf(store.getLong(ACCESS_FLOOR)!!, now - NINETY_DAYS)
        if (source.grants().accessHistory) events += accessEvents(now, floor)

        store.addBatterySample(source.battery().copy(time = now))
        store.prune(now - NINETY_DAYS)

        val stored = store.insertIfNew(events)
        // Only now: if the process dies before this point, the next check re-diffs and reports the change.
        store.saveSnapshot(snap)
        val lastCheck = store.getLong(LAST_CHECK)
        store.putLong(LAST_CHECK, now)
        val fresh = if (lastCheck == null) emptyList()
        else stored.filter { it.severity == Severity.ALERT && it.time > lastCheck - FRESH_SLACK }
        return CheckResult(stored, fresh)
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
        return Rules.accessEvents(records.filter { it.timeMillis >= floor && it.timeMillis <= now + 60_000 },
            source::labelOf, source::isSystem)
    }

    companion object {
        /** After "Clear history", access records from before now must not come back. */
        fun onHistoryCleared(store: EventStore, now: Long) = store.putLong(ACCESS_FLOOR, now)

        const val ACCESS_FLOOR = "access_floor"
        const val LAST_CHECK = "last_check"
        /** Android may write an access record a moment after it happened; allow one minute of overlap. */
        const val FRESH_SLACK = 60_000L
        const val SEVEN_DAYS = 7 * 86_400_000L
        const val NINETY_DAYS = 90 * 86_400_000L
    }
}

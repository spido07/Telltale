package app.veyl.work

import app.veyl.core.AccessRecord
import app.veyl.core.AppSnapshot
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
    /** Camera/mic uses the live watcher recorded since [since]. */
    fun sensorUses(since: Long): List<app.veyl.core.SensorUse> = emptyList()
    fun prune(olderThan: Long)
}

interface Source {
    fun snapshot(): Map<String, AppSnapshot>
    /** Last access per app and op from Android's app-ops service (binder call, no dumpsys); null if unreadable. */
    fun accessRecords(): List<AccessRecord>?
    fun grants(): Grants
    fun labelOf(pkg: String): String
    /** Built-in system app: its background access is logged as Normal, never Alert. */
    fun isSystem(pkg: String): Boolean
    /** Phone-wide security settings right now; null if unreadable. */
    fun securityState(): app.veyl.core.SecurityState? = null
    /** Recent screen recording or sharing (needs Usage access or the access-history permission); null if unreadable. */
    fun screenCaptures(): List<app.veyl.core.ScreenCapture>? = null
    /** Names of the TVs or displays the screen is cast or mirrored to right now; null if unreadable. */
    fun externalDisplays(): List<String>? = null
}

/** The developer permission granted once over adb: GET_APP_OPS_STATS (access history). */
data class Grants(val appOps: Boolean) {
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

        val previous = store.lastSnapshot()
        val found = source.snapshot()
        // Read after the snapshot: a share that begins in between is then known when its overlay access is judged.
        val captures = runCatching { source.screenCaptures() }.getOrNull().orEmpty()
        val snap = app.veyl.core.ScreenWatch.withoutShareOverlay(found, previous, captures)
        events += SnapshotDiff.diff(previous, snap, now, source::isSystem)

        if (store.getLong(ACCESS_FLOOR) == null) store.putLong(ACCESS_FLOOR, now - SEVEN_DAYS)
        val floor = maxOf(store.getLong(ACCESS_FLOOR)!!, now - NINETY_DAYS)
        if (source.grants().accessHistory) events += accessEvents(now, floor)
        events += app.veyl.core.ScreenWatch.captureEvents(captures, floor, now, source::labelOf, source::isSystem)
        val displays = runCatching { source.externalDisplays() }.getOrNull()
        // Many apps share through a display of their own: that is the share just reported, not a second one.
        val sharing = captures.any { it.started && it.time > now - SHARE_DISPLAY }
        if (displays != null && !sharing) events += app.veyl.core.ScreenWatch.displayEvents(store.getLong(DISPLAYS), displays, now)

        store.prune(now - NINETY_DAYS)

        val security = runCatching { source.securityState() }.getOrNull()
        if (security != null) events += app.veyl.core.SecurityWatch.diff(app.veyl.core.SecurityState.decode(store.getLong(SECURITY)), security, now)

        val stored = store.insertIfNew(events)
        if (security != null) store.putLong(SECURITY, security.encode())
        if (displays != null) store.putLong(DISPLAYS, app.veyl.core.ScreenWatch.fingerprint(displays))
        // Only now: if the process dies before this point, the next check re-diffs and reports the change.
        store.saveSnapshot(snap)
        val lastCheck = store.getLong(LAST_CHECK)
        store.putLong(LAST_CHECK, now)
        val fresh = if (lastCheck == null) emptyList()
        else stored.filter { (it.severity == Severity.ALERT || it.isUserGrant()) && it.time > lastCheck - FRESH_SLACK }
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
        val recent = records.filter { it.timeMillis >= floor && it.timeMillis <= now + 60_000 }
        return Rules.accessEvents(Rules.notCovered(recent, store.sensorUses(floor - 86_400_000L)),
            source::labelOf, source::isSystem)
    }

    companion object {
        /** After "Clear history", access records from before now must not come back. */
        fun onHistoryCleared(store: EventStore, now: Long) = store.putLong(ACCESS_FLOOR, now)

        const val ACCESS_FLOOR = "access_floor"
        const val LAST_CHECK = "last_check"
        const val SECURITY = "security_state"
        const val DISPLAYS = "external_displays"
        /** Android may write an access record a moment after it happened; allow one minute of overlap. */
        const val FRESH_SLACK = 60_000L
        /** A display that appears this soon after a screen share started belongs to it. */
        const val SHARE_DISPLAY = 30_000L
        const val SEVEN_DAYS = 7 * 86_400_000L
        const val NINETY_DAYS = 90 * 86_400_000L
    }
}

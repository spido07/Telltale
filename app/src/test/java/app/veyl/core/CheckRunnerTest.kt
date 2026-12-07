package app.veyl.core

import app.veyl.work.CheckRunner
import app.veyl.work.EventStore
import app.veyl.work.Grants
import app.veyl.work.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class FakeStore : EventStore {
    val events = LinkedHashMap<String, Event>()
    var snap: Map<String, AppSnapshot>? = null
    val longs = HashMap<String, Long>()
    override fun insertIfNew(events: List<Event>) = events.filter { this.events.putIfAbsent(it.key, it) == null }
    override fun lastSnapshot() = snap
    override fun saveSnapshot(s: Map<String, AppSnapshot>) { snap = s }
    override fun getLong(key: String) = longs[key]
    override fun putLong(key: String, value: Long) { longs[key] = value }
    override fun prune(olderThan: Long) { events.values.removeIf { it.time < olderThan } }
}

class FakeSource(var apps: Map<String, AppSnapshot> = emptyMap(), var ops: List<AccessRecord>? = emptyList(), var grants: Grants = Grants(appOps = true),
                 val system: Set<String> = emptySet()) : Source {
    override fun isSystem(pkg: String) = pkg in system
    override fun snapshot() = apps
    var throwOnOps = false
    override fun accessRecords(): List<AccessRecord>? { if (throwOnOps) throw RuntimeException("process killed"); return ops }
    override fun grants() = grants
    override fun labelOf(pkg: String) = pkg
    var security: SecurityState? = null
    override fun securityState() = security
    var captures: List<ScreenCapture>? = null
    override fun screenCaptures() = captures
    var displays: List<String>? = null
    override fun externalDisplays() = displays
}

class CheckRunnerTest {
    private val day = 86_400_000L
    private val now = 1_796_200_000_000L // 2026-12-02 ~13:16 IST
    private val ist = ZoneId.of("Asia/Kolkata")
    // Background camera use by each app at the given time, as Android's app-ops API reports it.
    private fun opsText(vararg lines: Pair<String, Long>) = lines.map { (pkg, t) -> AccessRecord(pkg, "CAMERA", AccessState.BACKGROUND, t, false) }
    private fun accessAt(ms: Long) = ms

    private fun runner(store: FakeStore, src: FakeSource, at: Long = now) = CheckRunner(store, src, { at })

    @Test fun securityChangeBetweenChecksIsAFreshAlert() {
        val store = FakeStore()
        val src = FakeSource(grants = Grants(appOps = false)).apply { security = SecurityState(true, false, false, "2026-11-01") }
        assertTrue(runner(store, src).run().newEvents.none { it.kind == "security" })
        src.security = src.security!!.copy(screenLock = false)
        val r = runner(store, src, now + 900_000).run()
        assertEquals(listOf("security"), r.newEvents.map { it.kind })
        assertEquals(1, r.alerts)
        assertTrue(runner(store, src, now + 1_800_000).run().newEvents.isEmpty())
    }

    @Test fun sameAccessTwiceNoDuplicate() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("a.b" to accessAt(now - 3_600_000)))
        runner(store, src).run()
        val second = runner(store, src, now + 900_000).run()
        assertTrue(second.newEvents.isEmpty())
        assertEquals(0, second.alerts)
    }

    @Test fun missingGrantsSkipsAccessButTracksApps() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("a.b" to accessAt(now - 3_600_000)), grants = Grants(appOps = false))
        runner(store, src).run()
        src.apps = mapOf("x" to AppSnapshot("x", "X", "1", 1, "com.android.vending", emptySet(), emptySet()))
        val r = runner(store, src, now + 900_000).run()
        assertEquals(1, r.newEvents.size)
        assertEquals("install", r.newEvents[0].kind)
    }

    @Test fun readFailureLogsOncePerDay() {
        val store = FakeStore()
        val src = FakeSource(ops = null)
        runner(store, src).run()
        runner(store, src, now + 900_000).run()
        assertEquals(1, store.events.values.count { it.kind == "read_error" })
    }

    @Test fun firstRunShowsOnly7DaysOfAccess() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("recent.app" to accessAt(now - 3 * day), "old.app" to accessAt(now - 10 * day)))
        runner(store, src).run()
        val pkgs = store.events.values.filter { it.kind == "access" }.map { it.pkg }
        assertEquals(listOf("recent.app"), pkgs)
        // the 10-day-old record must not appear on a later run either
        runner(store, src, now + 900_000).run()
        assertEquals(listOf("recent.app"), store.events.values.filter { it.kind == "access" }.map { it.pkg })
    }

    @Test fun firstRunBackfillMakesNoNoise() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("a.b" to accessAt(now - 3_600_000), "c.d" to accessAt(now - 7_200_000)))
        val r = runner(store, src).run()
        assertEquals(2, store.events.values.count { it.severity == Severity.ALERT })
        assertEquals(0, r.alerts)
    }

    @Test fun alertsCountOnlyEventsSinceLastCheck() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("a.b" to accessAt(now - 3_600_000)))
        runner(store, src).run()
        val later = now + 900_000
        src.ops = opsText("a.b" to accessAt(now - 3_600_000), "c.d" to accessAt(now + 300_000), "e.f" to accessAt(now + 600_000))
        assertEquals(2, runner(store, src, later).run().alerts)
    }

    @Test fun systemAppsNeverAlert() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("sys.app" to accessAt(now - 3_600_000)), system = setOf("sys.app"))
        runner(store, src).run()
        assertEquals(0, store.events.values.count { it.severity == Severity.ALERT })
    }

    private fun appWith(pkg: String, vararg perms: String) =
        AppSnapshot(pkg, pkg, "1", 1, "com.android.vending", perms.map { "android.permission.$it" }.toSet(), emptySet())

    @Test fun permissionGrantToAUserAppIsAFreshAlert() {
        val store = FakeStore()
        val src = FakeSource(apps = mapOf("t.app" to appWith("t.app")))
        runner(store, src).run()
        src.apps = mapOf("t.app" to appWith("t.app", "CAMERA"))
        val r = runner(store, src, now + 60_000).run()
        assertEquals(listOf("grant"), r.freshAlerts.map { it.kind })
    }

    @Test fun permissionGrantToASystemAppMakesNoNoise() {
        val store = FakeStore()
        val src = FakeSource(apps = mapOf("sys.app" to appWith("sys.app")), system = setOf("sys.app"))
        runner(store, src).run()
        src.apps = mapOf("sys.app" to appWith("sys.app", "CAMERA"))
        val r = runner(store, src, now + 60_000).run()
        assertTrue(r.freshAlerts.isEmpty())
        assertEquals(1, r.newEvents.count { it.kind == "grant" })
    }

    @Test fun crashMidCheckDoesNotLoseChanges() {
        val store = FakeStore()
        val src = FakeSource()
        runner(store, src).run() // baseline
        src.apps = mapOf("x" to AppSnapshot("x", "X", "1", 1, "com.android.vending", emptySet(), setOf("accessibility")))
        src.throwOnOps = true
        runCatching { runner(store, src, now + 900_000).run() }
        src.throwOnOps = false
        runner(store, src, now + 1_800_000).run()
        assertTrue(store.events.values.any { it.kind == "install" && it.pkg == "x" })
    }

    @Test fun clearedHistoryDoesNotComeBack() {
        val store = FakeStore()
        val src = FakeSource(ops = opsText("a.b" to accessAt(now - 3_600_000)))
        runner(store, src).run()
        store.events.clear()
        CheckRunner.onHistoryCleared(store, now + 60_000)
        runner(store, src, now + 900_000).run()
        assertTrue(store.events.values.none { it.kind == "access" })
    }

    @Test fun accessOlderThan90DaysNeverInserted() {
        val store = FakeStore()
        store.longs[CheckRunner.ACCESS_FLOOR] = now - 200 * day
        store.longs[CheckRunner.LAST_CHECK] = now - 900_000
        store.snap = emptyMap()
        val src = FakeSource(ops = opsText("old.app" to accessAt(now - 100 * day)))
        runner(store, src).run()
        assertTrue(store.events.values.none { it.kind == "access" })
    }

    @Test fun pruneRemovesOlderThan90Days() {
        val store = FakeStore()
        store.events["old"] = Event(now - 91 * day, Severity.NORMAL, "x", null, "old", "", "old")
        runner(store, FakeSource()).run()
        assertTrue("old" !in store.events)
    }
    @Test fun aDisplayAppearingBetweenChecksIsAFreshAlert() {
        val store = FakeStore(); val src = FakeSource().apply { displays = emptyList() }
        runner(store, src).run()
        src.displays = listOf("Living room TV")
        val r = runner(store, src, now + 60_000).run()
        assertEquals(listOf("screen"), r.freshAlerts.map { it.kind })
        assertTrue(runner(store, src, now + 120_000).run().freshAlerts.isEmpty())   // still connected: once only
    }

    @Test fun anInstalledAppCapturingTheScreenIsAFreshAlert() {
        val store = FakeStore(); val src = FakeSource()
        runner(store, src).run()
        src.captures = listOf(ScreenCapture("rec", now + 30_000))
        val r = runner(store, src, now + 60_000).run()
        assertEquals(listOf("rec"), r.freshAlerts.filter { it.kind == "screen" }.map { it.pkg })
    }

    @Test fun aShareThatAlsoShowsAsADisplayAlertsOnce() {
        val store = FakeStore(); val src = FakeSource().apply { displays = emptyList() }
        runner(store, src).run()
        src.captures = listOf(ScreenCapture("rec", now + 30_000)); src.displays = listOf("WebRTC_ScreenCapture")
        assertEquals(listOf("rec"), runner(store, src, now + 35_000).run().freshAlerts.filter { it.kind == "screen" }.map { it.pkg })
        assertTrue(runner(store, src, now + 200_000).run().newEvents.none { it.kind == "screen" })
    }

    @Test fun aDisplayLongAfterAShareStillAlerts() {
        val store = FakeStore(); val src = FakeSource().apply { displays = emptyList() }
        runner(store, src).run()
        src.captures = listOf(ScreenCapture("rec", now + 30_000))
        runner(store, src, now + 35_000).run()
        src.displays = listOf("Living room TV")
        assertEquals(1, runner(store, src, now + 600_000).run().freshAlerts.count { it.key.startsWith("screen:display:") })
    }

    private fun overlay(on: Boolean) = mapOf("rec" to AppSnapshot("rec", "Rec", "1", 1, "com.android.vending", emptySet(), if (on) setOf("overlay") else emptySet()))

    @Test fun drawingOverAppsWhileSharingIsNotReportedAsAChange() {
        val store = FakeStore(); val src = FakeSource(apps = overlay(false))
        runner(store, src).run()
        src.apps = overlay(true); src.captures = listOf(ScreenCapture("rec", now + 30_000))
        val during = runner(store, src, now + 32_000).run().newEvents + runner(store, src, now + 92_000).run().newEvents
        src.apps = overlay(false)
        val after = runner(store, src, now + 120_000).run().newEvents
        assertEquals(listOf("screen"), (during + after).filter { it.pkg == "rec" }.map { it.kind })
    }

    @Test fun drawingOverAppsThatStaysAfterTheShareIsReported() {
        val store = FakeStore(); val src = FakeSource(apps = overlay(false))
        runner(store, src).run()
        src.apps = overlay(true); src.captures = listOf(ScreenCapture("rec", now + 30_000))
        runner(store, src, now + 32_000).run()
        src.captures = emptyList() // the share is no longer recent
        assertEquals(listOf("special_on"), runner(store, src, now + 3_600_000).run().newEvents.filter { it.pkg == "rec" }.map { it.kind })
    }

    @Test fun screenSharesAlertWithoutTheAccessHistoryPermission() {
        val store = FakeStore(); val src = FakeSource(grants = Grants(appOps = false))
        runner(store, src).run()
        src.captures = listOf(ScreenCapture("rec", now + 30_000))
        assertEquals(listOf("rec"), runner(store, src, now + 60_000).run().freshAlerts.filter { it.kind == "screen" }.map { it.pkg })
    }

}

class CheckRunnerEmptyTest {
    @Test fun emptyAccessListIsReadError() {
        // A real phone always has some access history; an empty answer means the read failed.
        val store = FakeStore()
        CheckRunner(store, FakeSource(ops = emptyList()), { 1_796_200_000_000L }).run()
        assertEquals(1, store.events.values.count { it.kind == "read_error" })
    }

}

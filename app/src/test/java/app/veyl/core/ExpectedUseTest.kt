package app.veyl.core

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpectedUseTest {
    private val zone = ZoneOffset.UTC
    private val pkg = "com.samsung.android.smartface"
    private fun at(day: Int, hour: Int, min: Int = 0) = LocalDateTime.of(2026, 12, day, hour, min).toInstant(zone).toEpochMilli()
    private fun use(t: Long, dur: Long = 300, screenOn: Boolean = true, p: String? = pkg) =
        SensorUse(t, "CAMERA", p, emptyList(), dur, "front", screenOn, false, null, null)
    private val expected = setOf("$pkg:CAMERA")

    @Test fun notExpectedAlerts() {
        val d = ExpectedUse.decide(use(at(5, 12)), emptySet(), emptyList(), zone)
        assertTrue(d.alert); assertNull(d.reason)
    }

    @Test fun unknownAppAlwaysAlerts() {
        assertTrue(ExpectedUse.decide(use(at(5, 12), p = null), expected, emptyList(), zone).alert)
    }

    @Test fun expectedAndOrdinaryIsQuiet() {
        val past = listOf(use(at(4, 10)), use(at(4, 15)))
        assertFalse(ExpectedUse.decide(use(at(5, 12)), expected, past, zone).alert)
    }

    @Test fun muchLongerThanUsualAlerts() {
        val past = listOf(use(at(4, 10), dur = 2_000))
        val d = ExpectedUse.decide(use(at(5, 12), dur = 15_000), expected, past, zone)
        assertTrue(d.alert); assertTrue(d.reason!!.contains("longer"))
        // 3× longer but under 10 s stays quiet.
        assertFalse(ExpectedUse.decide(use(at(5, 12), dur = 7_000), expected, past, zone).alert)
    }

    @Test fun atNightAlerts() {
        val d = ExpectedUse.decide(use(at(5, 3)), expected, listOf(use(at(4, 10))), zone)
        assertTrue(d.alert); assertTrue(d.reason!!.contains("night"))
    }

    @Test fun screenOffWhenAlwaysOnBeforeAlerts() {
        val d = ExpectedUse.decide(use(at(5, 12), screenOn = false), expected, listOf(use(at(4, 10)), use(at(4, 11))), zone)
        assertTrue(d.alert); assertTrue(d.reason!!.contains("screen off"))
    }

    @Test fun farMoreOftenThanUsualAlerts() {
        val past = (0 until 4).map { use(at(4, 10, it)) } + (0 until 30).map { use(at(5, 9, it)) }
        val d = ExpectedUse.decide(use(at(5, 12)), expected, past, zone)
        assertTrue(d.alert); assertTrue(d.reason!!.contains("times today"))
    }

    @Test fun expectationRules() {
        assertTrue(ExpectedUse.isExpected("sys", "LOCATION", system = true, added = emptySet(), removed = emptySet()))
        assertFalse(ExpectedUse.isExpected("sys", "CAMERA", system = true, added = emptySet(), removed = emptySet()))
        assertFalse(ExpectedUse.isExpected("sys", "MIC", system = true, added = emptySet(), removed = emptySet()))
        assertFalse(ExpectedUse.isExpected("sys", "LOCATION", system = true, added = emptySet(), removed = setOf("sys:LOCATION")))
        assertTrue(ExpectedUse.isExpected("app", "CAMERA", system = false, added = setOf("app:CAMERA"), removed = emptySet()))
        assertFalse(ExpectedUse.isExpected("app", "NEW_APP", system = true, added = setOf("app:NEW_APP"), removed = emptySet()))
        assertEquals("app:CAMERA", ExpectedUse.key("app", "CAMERA"))
    }
}

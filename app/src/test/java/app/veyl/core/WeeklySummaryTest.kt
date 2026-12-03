package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklySummaryTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun access(pkg: String, cat: String, state: String, t: Long, sev: Severity = Severity.NORMAL) =
        Event(t, sev, "access", pkg, "x", "", "access:$pkg:$cat:$state:${t / 60_000}")

    @Test fun ranksAppsByAccessesInLastSevenDays() {
        val ev = listOf(
            access("a", "CAMERA", "OPEN", now - day), access("a", "MIC", "BACKGROUND", now - 2 * day),
            access("b", "CONTACTS", "BACKGROUND", now - day),
            access("c", "LOCATION", "OPEN", now - 9 * day), // too old
        )
        val s = WeeklySummary.of(ev, now)
        assertEquals(listOf("a", "b"), s.apps.map { it.pkg })
        assertEquals(2, s.apps[0].count)
        assertEquals(setOf("CAMERA", "MIC"), s.apps[0].kinds)
        assertEquals(1, s.apps[0].background)
        assertEquals(3, s.total)
    }

    @Test fun countsAlertsAndAppChanges() {
        val ev = listOf(
            access("a", "SMS", "BACKGROUND", now - day, Severity.ALERT),
            Event(now - day, Severity.ALERT, "install", "z", "z installed", "", "install:z"),
            Event(now - day, Severity.NOTICE, "grant", "z", "z got camera", "", "grant:z"),
        )
        val s = WeeklySummary.of(ev, now)
        assertEquals(2, s.alerts)
        assertEquals(1, s.installs)
        assertEquals(1, s.grants)
    }

    @Test fun emptyWeekIsEmpty() {
        val s = WeeklySummary.of(emptyList(), now)
        assertTrue(s.apps.isEmpty())
        assertEquals(0, s.total)
    }
}

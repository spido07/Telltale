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

    private fun sensor(pkg: String?, s: String, t: Long, background: Boolean, live: Boolean = false) =
        Event(t, Severity.NOTICE, "sensor", pkg, if (background) "X used the $s in the background" else "X used the $s while you were using it", "",
            "sensor:$s:${pkg ?: "?"}:${t / 1000}${if (live) ":live" else ""}")

    @Test fun cameraAndMicUseCountsAsPrivateDataUse() {
        // Without the access-history permission these are the only records; the week must not read "no app touched your data".
        val s = WeeklySummary.of(listOf(sensor("cam.app", "CAMERA", now - day, background = true), sensor("cam.app", "MIC", now - 2 * day, background = false)), now)
        assertEquals(2, s.total)
        assertEquals(listOf("cam.app"), s.apps.map { it.pkg })
        assertEquals(setOf("CAMERA", "MIC"), s.apps[0].kinds)
        assertEquals(1, s.apps[0].background)
    }

    @Test fun aLongUseReportedLiveCountsOnce() {
        val t = now - day
        val s = WeeklySummary.of(listOf(sensor("a", "MIC", t, true, live = true), sensor("a", "MIC", t, true)), now)
        assertEquals(1, s.total)
        assertEquals(1, s.apps.single().count)
    }

    @Test fun aUseStillGoingCountsToo() {
        assertEquals(1, WeeklySummary.of(listOf(sensor("a", "MIC", now - 60_000, true, live = true)), now).total)
    }

    @Test fun unnamedAppUseCountsButIsNotListed() {
        val s = WeeklySummary.of(listOf(sensor(null, "CAMERA", now - day, true)), now)
        assertEquals(1, s.total)
        assertTrue(s.apps.isEmpty())
    }

    @Test fun lineIsHonestAboutWhatWasWatched() {
        val empty = WeeklySummary.of(emptyList(), now)
        assertEquals(WeekLine.NothingSeen, empty.line(accessHistoryOn = true))
        assertEquals(WeekLine.NoCameraOrMic, empty.line(accessHistoryOn = false))
        val one = WeeklySummary.of(listOf(sensor("a", "CAMERA", now - day, true)), now)
        assertEquals(WeekLine.Uses(total = 1, apps = 1, alerts = 0, installs = 0), one.line(accessHistoryOn = false))
    }

    @Test fun unnamedUseHasNoAppCount() {
        val s = WeeklySummary.of(listOf(sensor(null, "MIC", now - day, true)), now)
        assertEquals(WeekLine.Uses(total = 1, apps = 0, alerts = 0, installs = 0), s.line(accessHistoryOn = false))
    }
}

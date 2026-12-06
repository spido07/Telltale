package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayStatsTest {
    private val day = 86_400_000L
    private val today = 100 * day
    private fun ev(t: Long, kind: String, key: String, sev: Severity = Severity.NORMAL, pkg: String? = "p") = Event(t, sev, kind, pkg, "t", "", key)
    private fun mic(t: Long, pkg: String = "p", live: Boolean = false) = ev(t, "sensor", "sensor:MIC:$pkg:$t" + (if (live) ":live" else ""), pkg = pkg)

    @Test fun todayCountsAlertsCameraMicAndChanges() {
        val events = listOf(
            ev(today - 1, "grant", "old", Severity.ALERT),                      // yesterday: not counted
            mic(today + 10, live = true), mic(today + 10),                       // one long use saved twice: counts once
            mic(today + 20, pkg = "q"),
            ev(today + 30, "access", "a", Severity.ALERT),
            ev(today + 40, "grant", "g", Severity.NOTICE), ev(today + 50, "install", "i"))
        val t = TodayStats.of(events, today)
        assertEquals(1, t.alerts)
        assertEquals(2, t.camMic)
        assertEquals(2, t.camMicApps)
        assertEquals(1, t.permissionChanges)
        assertEquals(1, t.appChanges)
        assertEquals(2, t.changes)
    }

    private val now = today + day / 2                                   // midday: today is only half over
    private fun old() = ev(today - 15 * day, "install", "old")              // history reaches back past both weeks

    @Test fun weekTrendCountsEachDayAndComparesWithTheWeekBefore() {
        val events = listOf(
            mic(today - 6 * day + 5), mic(today - 6 * day + 6),                 // first day of the week: 2
            ev(today + 5, "access", "access:x:CONTACTS:BACKGROUND"),             // today: 2
            mic(today + 6),
            ev(today - 8 * day, "access", "access:x:CONTACTS:FOREGROUND"),      // week before: 4
            mic(today - 9 * day), mic(today - 10 * day), mic(today - 12 * day),
            ev(today + 7, "install", "i"), old())                                // not private-data uses
        val w = WeekTrend.of(events, today, now)
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 2), w.daily)
        assertEquals(4, w.total)
        assertEquals(4, w.previous)
        assertEquals(0, w.changePercent)
        assertEquals("MIC", w.topKind)
    }

    @Test fun fewerUsesThanLastWeekIsANegativeChange() {
        val w = WeekTrend.of(listOf(mic(today), mic(today - 8 * day), mic(today - 9 * day), mic(today - 10 * day), mic(today - 11 * day), old()), today, now)
        assertEquals(-75, w.changePercent)
    }

    @Test fun weeksAreWholeSevenDaySpansNotCalendarDays() {
        // 7.5 days back is outside this week but inside the one before, even though today is only half over.
        val w = WeekTrend.of(listOf(mic(now - 1), mic(now - 7 * day - day / 2), old()), today, now)
        assertEquals(1, w.total)
        assertEquals(1, w.previous)
    }

    @Test fun noComparisonWhenRecordsDoNotReachBackTwoWeeks() {
        // A new install, cleared history, or a capped list: the week before looks empty or short, so compare nothing.
        assertNull(WeekTrend.of(listOf(mic(today), mic(today - 8 * day)), today, now).changePercent)
    }

    @Test fun nothingLastWeekMeansNoComparison() = assertNull(WeekTrend.of(listOf(mic(today), old()), today, now).changePercent)
}

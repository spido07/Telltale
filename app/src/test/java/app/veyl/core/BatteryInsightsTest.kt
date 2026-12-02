package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class BatteryInsightsTest {
    private val H = 3_600_000L
    private val M = 60_000L
    private fun s(t: Long, level: Int, plugged: Boolean = false, temp: Double = 30.0) = BatterySample(t, level, plugged, temp)
    private fun bg(pkg: String, t: Long, cat: String = "CONTACTS") =
        Event(t, Severity.ALERT, "access", pkg, "", "", "access:$pkg:$cat:BACKGROUND:${t / M}")

    // ---- Night Guard ----

    @Test fun nightDrainAndBackgroundAccess() {
        val start = 100 * H
        val samples = (0..6).map { s(start + it * H, 80 - it) } // 80 → 74 over 6 h
        val events = listOf(bg("a", start + 2 * H), bg("a", start + 3 * H, "SMS"), bg("b", start + 4 * H), bg("c", start + 9 * H))
        val r = NightGuard.summarize(samples, events, start, start + 6 * H)!!
        assertEquals(6, r.dropPercent)
        assertEquals(1.0, r.perHour!!, 0.01)
        assertEquals(3, r.backgroundAccesses)
        assertEquals(listOf("a", "b"), r.apps)
        assertEquals(NightVerdict.NORMAL, r.verdict)
    }

    @Test fun chargingNightHasNoDrain() {
        val start = 0L
        val r = NightGuard.summarize(listOf(s(0, 50), s(H, 60, plugged = true), s(6 * H, 100, plugged = true)), emptyList(), start, 6 * H)!!
        assertTrue(r.charging)
        assertNull(r.dropPercent)
        assertEquals(NightVerdict.CHARGING, r.verdict)
    }

    @Test fun heavyNightDrain() {
        val r = NightGuard.summarize(listOf(s(0, 90), s(6 * H, 72)), emptyList(), 0, 6 * H)!!
        assertEquals(NightVerdict.HEAVY, r.verdict) // 3 %/h
    }

    @Test fun tooFewSamplesGivesNothing() = assertNull(NightGuard.summarize(listOf(s(H, 50)), emptyList(), 0, 6 * H))

    @Test fun lastNightWindowIsMidnightToSix() {
        val z = ZoneOffset.UTC
        val morning = LocalDateTime.of(2026, 12, 2, 9, 30).toInstant(z).toEpochMilli()
        val (a, b) = NightGuard.lastNight(morning, z)
        assertEquals(LocalDateTime.of(2026, 12, 2, 0, 0).toInstant(z).toEpochMilli(), a)
        assertEquals(LocalDateTime.of(2026, 12, 2, 6, 0).toInstant(z).toEpochMilli(), b)
        val early = LocalDateTime.of(2026, 12, 2, 3, 0).toInstant(z).toEpochMilli()
        assertEquals(LocalDateTime.of(2026, 12, 1, 6, 0).toInstant(z).toEpochMilli(), NightGuard.lastNight(early, z).second)
    }

    // ---- Heat Detective ----

    @Test fun groupsHotSamplesAndNamesSuspects() {
        val t = 10 * H
        val samples = listOf(s(t, 60, temp = 35.0), s(t + 15 * M, 58, temp = 41.0), s(t + 30 * M, 55, temp = 43.5),
            s(t + 45 * M, 53, temp = 38.0), s(t + 5 * H, 40, plugged = true, temp = 42.0))
        val events = listOf(bg("game", t + 20 * M), bg("game", t + 25 * M, "MIC"), bg("maps", t + 40 * M), bg("old", t - 3 * H))
        val m = HeatDetective.moments(samples, events)
        assertEquals(2, m.size)
        val first = m.last() // newest first
        assertEquals(43.5, first.peakC, 0.01)
        assertEquals(t + 15 * M, first.start)
        assertEquals(t + 30 * M, first.end)
        assertEquals(listOf("game", "maps"), first.suspects)
        assertTrue(!first.charging)
        assertTrue(m.first().charging)
    }

    @Test fun noHeatNoMoments() = assertTrue(HeatDetective.moments(listOf(s(0, 50), s(H, 49)), emptyList()).isEmpty())

    @Test fun longGapSplitsHeatMoments() {
        val m = HeatDetective.moments(listOf(s(0, 50, temp = 41.0), s(2 * H, 49, temp = 41.0)), emptyList())
        assertEquals(2, m.size)
    }

    // ---- Battery Life Score ----

    @Test fun goodHabitsScoreHigh() {
        val samples = (0 until 96).map { s(it * 15 * M, 70 - it % 30, temp = 32.0) }
        assertEquals(100, LifeScore.habits(samples)!!.score)
    }

    @Test fun heatFullChargeAndDeepDischargeCostPoints() {
        val samples = (0 until 40).map { i ->
            when {
                i < 10 -> s(i * 15 * M, 100, plugged = true)          // sitting at 100 % on the charger
                i < 20 -> s(i * 15 * M, 60, temp = 44.0)              // hot
                i < 30 -> s(i * 15 * M, 8)                            // nearly empty
                else -> s(i * 15 * M, 60)
            }
        }
        val h = LifeScore.habits(samples)!!
        assertTrue("score ${h.score}", h.score < 40)
        assertEquals(25, h.heatPct)
        assertEquals(100, h.fullChargePct)
        assertEquals(25, h.deepPct)
    }

    @Test fun habitsNeedSixHoursOfData() = assertNull(LifeScore.habits((0 until 10).map { s(it * 15 * M, 50) }))

    @Test fun monthsTo80FromOwnWearRate() {
        // 95 % after 200 cycles = 0.025 %/cycle; 1 cycle/day → 15 / 0.025 = 600 days ≈ 19.7 months.
        assertEquals(19.7, LifeScore.monthsTo80(95, 200, 1.0)!!, 0.1)
    }

    @Test fun monthsTo80UsesTypicalWearWhenCyclesUnknown() {
        assertEquals(19.7, LifeScore.monthsTo80(95, null, 1.0)!!, 0.1)
    }

    @Test fun alreadyBelow80IsZeroAndNoUsageIsUnknown() {
        assertEquals(0.0, LifeScore.monthsTo80(78, 500, 1.0)!!, 0.0)
        assertNull(LifeScore.monthsTo80(95, 200, 0.0))
        assertNull(LifeScore.monthsTo80(null, 200, 1.0))
    }
}

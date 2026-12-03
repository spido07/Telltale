package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrainTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private val t0 = 1_796_200_000_000L
    private fun snap(t: Long, vararg m: Pair<String, Double>) = PowerSnapshot(t, m.toMap())
    private fun s(t: Long, level: Int, plugged: Boolean = false) = BatterySample(t, level, plugged, 30.0)

    @Test fun windowSumsDeltasFromTheSnapshotBeforeTheStart() {
        val snaps = listOf(snap(t0, "a" to 10.0, "b" to 5.0), snap(t0 + 15 * min, "a" to 30.0, "b" to 6.0),
            snap(t0 + 30 * min, "a" to 50.0, "b" to 16.0))
        val r = DrainAttribution.window(snaps, t0 + 5 * min, t0 + 30 * min)
        assertEquals(listOf("a", "b"), r.map { it.pkg })
        assertEquals(40.0, r[0].mah, 1e-9)
        assertEquals(11.0, r[1].mah, 1e-9)
        assertEquals(40.0 / 51.0, r[0].share, 1e-9)
    }

    @Test fun statsResetAfterFullChargeCountsTheNewTotals() {
        val snaps = listOf(snap(t0, "a" to 400.0, "b" to 300.0), snap(t0 + 15 * min, "a" to 12.0, "b" to 3.0))
        val r = DrainAttribution.window(snaps, t0, t0 + 15 * min)
        assertEquals(12.0, r.first { it.pkg == "a" }.mah, 1e-9)
        assertEquals(3.0, r.first { it.pkg == "b" }.mah, 1e-9)
    }

    @Test fun appMissingFromTheEarlierSnapshotIsNotCountedAsItsWholeTotal() {
        val snaps = listOf(snap(t0, "a" to 10.0), snap(t0 + 15 * min, "a" to 12.0, "new" to 90.0))
        val r = DrainAttribution.window(snaps, t0, t0 + 15 * min)
        assertEquals(listOf("a"), r.map { it.pkg })
    }

    @Test fun noAttributionWithoutTwoSnapshots() {
        assertTrue(DrainAttribution.window(listOf(snap(t0, "a" to 1.0)), t0 - hour, t0 + hour).isEmpty())
    }

    @Test fun findsASuddenDrainWindow() {
        val q = 15 * min
        val samples = listOf(s(t0, 80), s(t0 + q, 79), s(t0 + 2 * q, 78), s(t0 + 3 * q, 75), s(t0 + 4 * q, 72), s(t0 + 5 * q, 69), s(t0 + 6 * q, 69))
        val spikes = DrainSpikes.find(samples)
        assertEquals(1, spikes.size)
        assertEquals(t0 + 2 * q, spikes[0].start)
        assertEquals(t0 + 5 * q, spikes[0].end)
        assertEquals(9, spikes[0].drop)
        assertEquals(12.0, spikes[0].perHour, 1e-9)
    }

    @Test fun chargingAndGapsSplitOrBlockDrainWindows() {
        val q = 15 * min
        val charging = listOf(s(t0, 80, true), s(t0 + q, 70, true), s(t0 + 2 * q, 60, true))
        assertTrue(DrainSpikes.find(charging).isEmpty())
        val gap = listOf(s(t0, 80), s(t0 + 3 * hour, 60))
        assertTrue(DrainSpikes.find(gap).isEmpty())
    }

    @Test fun smallDropsAreIgnored() {
        val q = 15 * min
        assertTrue(DrainSpikes.find(listOf(s(t0, 80), s(t0 + q, 77))).isEmpty())
    }

    @Test fun newestDrainWindowFirst() {
        val q = 15 * min
        val samples = listOf(s(t0, 90), s(t0 + q, 86), s(t0 + 2 * q, 82), s(t0 + 3 * q, 82),
            s(t0 + day, 60), s(t0 + day + q, 55), s(t0 + day + 2 * q, 50))
        val spikes = DrainSpikes.find(samples)
        assertEquals(2, spikes.size)
        assertTrue(spikes[0].start > spikes[1].start)
    }

    // ---- hour-of-day baseline

    /** Snapshots every 15 min for [days] days; app "x" uses [perHour] mAh an hour, except [spike] in the final hour. */
    private fun history(days: Int, perHour: Double, spike: Double? = null, end: Long = t0): List<PowerSnapshot> {
        val out = ArrayList<PowerSnapshot>()
        var total = 0.0
        var t = end - days * day
        while (t <= end) {
            out += snap(t, "x" to total, "y" to (t - (end - days * day)) / hour.toDouble() * 2.0) // y: steady 2 mAh/h
            val inLastHour = t >= end - hour
            total += (if (spike != null && inLastHour) spike else perHour) / 4
            t += 15 * min
        }
        return out
    }

    @Test fun flagsAnAppFarAboveItsUsualUseAtThisHour() {
        val u = UsageBaseline.findUnusual(history(7, perHour = 4.0, spike = 60.0), t0)
        assertEquals(listOf("x"), u.map { it.pkg })
        assertTrue(u[0].mah > 40 && u[0].typical in 3.0..5.0)
    }

    @Test fun normalUseIsNotFlagged() {
        assertTrue(UsageBaseline.findUnusual(history(7, perHour = 4.0), t0).isEmpty())
    }

    @Test fun needsFiveDaysOfHistoryBeforeJudging() {
        assertTrue(UsageBaseline.findUnusual(history(3, perHour = 4.0, spike = 60.0), t0).isEmpty())
    }

    @Test fun robustScoreIgnoresTinyAbsoluteAmounts() {
        assertNull(UsageBaseline.judge("x", recent = 6.0, history = listOf(0.5, 0.4, 0.6, 0.5, 0.5)))
        val hit = UsageBaseline.judge("x", recent = 80.0, history = listOf(5.0, 6.0, 4.0, 5.0, 7.0, 5.0))
        assertEquals(5.0, hit!!.typical, 1e-9)
        assertEquals(16.0, hit.ratio, 1e-9)
    }
}

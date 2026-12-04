package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeLeftTest {
    private val min = 60_000L
    private val hour = 60 * min

    @Test fun paceBlendsLiveAndUsual() {
        // 500 mA from a 4000 mAh battery = 12.5 %/h; blended 30/70 with the usual 5 %/h.
        assertEquals(7.25, TimeLeft.pacePerHour(500, 4000, 5.0)!!, 0.001)
    }

    @Test fun paceUsesWhicheverIsKnown() {
        assertEquals(12.5, TimeLeft.pacePerHour(500, 4000, null)!!, 0.001)
        assertEquals(5.0, TimeLeft.pacePerHour(null, 4000, 5.0)!!, 0.001)
        assertEquals(5.0, TimeLeft.pacePerHour(0, 4000, 5.0)!!, 0.001)
        assertEquals(5.0, TimeLeft.pacePerHour(500, null, 5.0)!!, 0.001)
        assertNull(TimeLeft.pacePerHour(null, null, null))
    }

    @Test fun timeUntilEmpty() {
        assertEquals(5 * hour, TimeLeft.untilLevel(50, 0, 10.0))
        assertEquals(0L, TimeLeft.untilLevel(15, 20, 10.0))
        assertNull(TimeLeft.untilLevel(50, 0, null))
    }

    @Test fun chargeTo80() {
        // 40 % of 4000 mAh = 1600 mAh at 2000 mA = 48 min.
        assertEquals(48 * min, TimeLeft.chargeTo(40, 80, 2000, 4000))
        assertNull(TimeLeft.chargeTo(85, 80, 2000, 4000))
        assertNull(TimeLeft.chargeTo(40, 80, 0, 4000))
        assertNull(TimeLeft.chargeTo(40, 80, 2000, null))
    }

    @Test fun chargeFullSlowsAfter80() {
        // 48 min to 80 %, then 800 mAh at half speed (1000 mA) = 48 min.
        assertEquals(96 * min, TimeLeft.chargeFull(40, 2000, 4000))
        assertEquals(24 * min, TimeLeft.chargeFull(90, 2000, 4000))
        assertNull(TimeLeft.chargeFull(100, 2000, 4000))
    }

    @Test fun usualPaceFromUnpluggedHistory() {
        val s = listOf(
            BatterySample(0, 100, false, 30.0), BatterySample(hour, 95, false, 30.0), BatterySample(2 * hour, 90, false, 30.0),
            BatterySample(3 * hour, 95, true, 30.0), BatterySample(4 * hour, 100, true, 30.0),
        )
        assertEquals(5.0, ChargeEstimator.usualPerHour(s)!!, 0.001)
    }

    @Test fun usualPaceNeedsAnHour() {
        assertNull(ChargeEstimator.usualPerHour(listOf(BatterySample(0, 100, false, 30.0), BatterySample(30 * min, 98, false, 30.0))))
    }
}

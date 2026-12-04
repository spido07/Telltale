package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargerCheckTest {
    /** One reading every 2 s from t=0 for [seconds], all at [w] watts. */
    private fun steady(w: Double, seconds: Int) = (0..seconds step 2).map { PowerReading(it * 1000L, w) }

    @Test fun thresholds() {
        assertEquals(ChargeSpeed.FAST, ChargerCheck.speedOf(15.0))
        assertEquals(ChargeSpeed.NORMAL, ChargerCheck.speedOf(7.5))
        assertEquals(ChargeSpeed.SLOW, ChargerCheck.speedOf(2.5))
        assertEquals(ChargeSpeed.VERY_SLOW, ChargerCheck.speedOf(2.4))
    }

    @Test fun waitsForTwentySecondsOfReadings() {
        val v = ChargerCheck.verdict(steady(20.0, 18), level = 40, tempC = 30.0)
        assertNull(v.speed)
        assertEquals(false, v.limited)
    }

    @Test fun fastChargerAfterWarmUp() {
        val v = ChargerCheck.verdict(steady(20.0, 30), level = 40, tempC = 30.0)
        assertEquals(ChargeSpeed.FAST, v.speed)
        assertEquals(20.0, v.peakW, 0.01)
    }

    @Test fun rampUpReadingsAreIgnored() {
        // First 4 s at 1 W while the charger negotiates, then 10 W.
        val r = (0..30 step 2).map { PowerReading(it * 1000L, if (it < 5) 1.0 else 10.0) }
        assertEquals(ChargeSpeed.NORMAL, ChargerCheck.verdict(r, level = 40, tempC = 30.0).speed)
    }

    @Test fun medianIgnoresOneSpike() {
        val r = steady(4.0, 30).toMutableList().also { it[8] = PowerReading(it[8].time, 25.0) }
        val v = ChargerCheck.verdict(r, level = 40, tempC = 30.0)
        assertEquals(ChargeSpeed.SLOW, v.speed)
        assertEquals(25.0, v.peakW, 0.01)
    }

    @Test fun noVerdictAbove80Percent() {
        val v = ChargerCheck.verdict(steady(3.0, 30), level = 85, tempC = 30.0)
        assertNull(v.speed)
        assertTrue(v.limited)
    }

    @Test fun noVerdictWhenWarm() {
        val v = ChargerCheck.verdict(steady(3.0, 30), level = 40, tempC = 41.0)
        assertNull(v.speed)
        assertTrue(v.limited)
    }

    @Test fun noReadingsMeansMeasuring() {
        val v = ChargerCheck.verdict(emptyList(), level = 40, tempC = 30.0)
        assertNull(v.speed)
        assertEquals(0.0, v.peakW, 0.0)
    }
}

package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChargeEstimatorTest {
    private val ist = ZoneId.of("Asia/Kolkata")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(ist).toInstant().toEpochMilli()
    private fun s(t: Long, level: Int, plugged: Boolean = false) = BatterySample(t, level, plugged, 30.0)

    @Test fun under2HoursIsNull() {
        assertNull(ChargeEstimator.chargeBy(listOf(s(at(2, 10), 95), s(at(2, 11, 30), 90)), at(2, 11, 30)))
    }

    @Test fun steadyDrainProjects() {
        val samples = listOf(s(at(2, 10), 95), s(at(2, 11), 90), s(at(2, 12), 85))
        assertEquals(at(3, 1), ChargeEstimator.chargeBy(samples, at(2, 12)))
    }

    @Test fun chargingRunIsIgnored() {
        val samples = listOf(s(at(2, 6), 40), s(at(2, 9), 25), s(at(2, 9, 30), 60, true), s(at(2, 10), 95), s(at(2, 12), 85))
        // latest unplugged run is 10:00 (95) -> 12:00 (85); the earlier run before charging is not used
        assertEquals(at(3, 1), ChargeEstimator.chargeBy(samples, at(2, 12)))
    }

    @Test fun noDrainIsNull() {
        assertNull(ChargeEstimator.chargeBy(listOf(s(at(2, 9), 80), s(at(2, 12), 80)), at(2, 12)))
    }

    @Test fun dailyUseFromUnpluggedDrops() {
        val samples = listOf(s(at(1, 8), 100), s(at(1, 22), 45), s(at(1, 23), 50, true), s(at(2, 8), 100), s(at(2, 22), 45))
        assertEquals(55, ChargeEstimator.dailyUsePercent(samples, ist))
    }

    @Test fun targetPercentRules() {
        assertEquals(80, ChargeEstimator.targetPercent(null))
        assertEquals(80, ChargeEstimator.targetPercent(55))
        assertEquals(90, ChargeEstimator.targetPercent(70))
        assertEquals(100, ChargeEstimator.targetPercent(95))
    }

    @Test fun tempLabels() {
        assertEquals("Cool", ChargeEstimator.tempLabel(28.0))
        assertEquals("Normal", ChargeEstimator.tempLabel(34.3))
        assertEquals("Warm", ChargeEstimator.tempLabel(39.0))
        assertEquals("Hot", ChargeEstimator.tempLabel(42.0))
    }
}

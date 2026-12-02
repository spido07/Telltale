package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HealthMathTest {
    @Test fun fullCapacityFromChargeCounter() {
        // 3,519,750 µAh at 95 % -> 3,705 mAh when full
        assertEquals(3705, HealthMath.fullCapacityMah(3_519_750, 95))
    }

    @Test fun lowLevelOrBadCounterIsNull() {
        assertNull(HealthMath.fullCapacityMah(500_000, 15))
        assertNull(HealthMath.fullCapacityMah(0, 80))
        assertNull(HealthMath.fullCapacityMah(-1, 80))
    }

    @Test fun maxCapacityPercentCapped() {
        assertEquals(95, HealthMath.maxCapacityPercent(3705, 3900))
        assertEquals(100, HealthMath.maxCapacityPercent(4100, 3900))
        assertNull(HealthMath.maxCapacityPercent(null, 3900))
        assertNull(HealthMath.maxCapacityPercent(3705, null))
    }

    @Test fun smoothingMovesSlowly() {
        assertEquals(3705.0, HealthMath.smooth(null, 3705), 0.001)
        assertEquals(3700.0 * 0.8 + 3800 * 0.2, HealthMath.smooth(3700.0, 3800), 0.001)
    }

    @Test fun peakPerformanceThresholds() {
        assertEquals(PeakPerformance.NORMAL, HealthMath.peak(95))
        assertEquals(PeakPerformance.NORMAL, HealthMath.peak(80))
        assertEquals(PeakPerformance.DEGRADED, HealthMath.peak(79))
        assertEquals(PeakPerformance.UNKNOWN, HealthMath.peak(null))
    }

    @Test fun cyclesFromUnpluggedDrops() {
        val s = listOf(
            BatterySample(0, 100, false, 30.0), BatterySample(1, 60, false, 30.0), // -40
            BatterySample(2, 70, true, 30.0), BatterySample(3, 100, true, 30.0),   // charging, ignored
            BatterySample(4, 100, false, 30.0), BatterySample(5, 40, false, 30.0), // -60
        )
        assertEquals(1.0, HealthMath.cycles(s), 0.001)
    }
}

package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HealthMeasureTest {
    private val h = 3_600_000L
    private fun s(t: Long, level: Int, uah: Long, plugged: Boolean = false) = BatterySample(t * h, level, plugged, 30.0, uah)

    @Test fun normalizesUnits() {
        assertEquals(3_500_000L, HealthMath.normalizeUah(3_500_000))
        assertEquals(3_500_000L, HealthMath.normalizeUah(3_500))   // phone reports mAh
        assertNull(HealthMath.normalizeUah(0)); assertNull(HealthMath.normalizeUah(-5))
    }

    @Test fun measuresFromChargeChangeOverTenPoints() {
        // 4,000,000 -> 2,000,000 µAh while the level falls 80 -> 40: 2000 mAh per 40 points = 5000 mAh full
        val m = HealthMath.measuredFullMah(listOf(s(0, 80, 4_000_000), s(1, 60, 3_000_000), s(2, 40, 2_000_000)))!!
        assertEquals(5000, m.first)
    }

    @Test fun ignoresSmallSteps() {
        assertNull(HealthMath.measuredFullMah(listOf(s(0, 80, 4_000_000), s(1, 75, 3_750_000))))
    }

    @Test fun ignoresSamplesWithoutCounterAndImpossibleValues() {
        assertNull(HealthMath.measuredFullMah(listOf(s(0, 80, -1), s(1, 40, -1))))
        // 40 points for 20 µAh -> 0 mAh: impossible, dropped
        assertNull(HealthMath.measuredFullMah(listOf(s(0, 80, 1_000_020), s(1, 40, 1_000_000))))
    }

    @Test fun usesMedianOfSpansAndWorksWhileCharging() {
        val samples = listOf(
            s(0, 90, 4_500_000), s(1, 70, 3_500_000),            // 5000
            s(2, 50, 2_400_000), s(3, 30, 1_500_000),            // 4500 (70->50 span: 1.1M/20 = 5500)
            s(4, 30, 1_500_000, true), s(5, 60, 3_000_000, true), // 5000 while charging
        )
        val m = HealthMath.measuredFullMah(samples)!!
        assertEquals(5000, m.first)
        assertEquals(true, m.second >= 3)
    }

    @Test fun skipsSpansLongerThanADay() {
        assertNull(HealthMath.measuredFullMah(listOf(s(0, 80, 4_000_000), s(30, 40, 2_000_000))))
    }

    @Test fun readingPrefersSystemThenMeasuredThenEstimate() {
        val spans = listOf(s(0, 80, 3_800_000), s(1, 60, 2_850_000), s(2, 40, 1_900_000))   // 4750 mAh
        assertEquals(HealthSource.SYSTEM, HealthMath.reading(91, spans, 3_000_000, 70, 5000).source)
        assertEquals(91, HealthMath.reading(91, spans, 3_000_000, 70, 5000).percent)
        val m = HealthMath.reading(null, spans, 3_000_000, 70, 5000)
        assertEquals(HealthSource.MEASURED, m.source); assertEquals(95, m.percent)
        val e = HealthMath.reading(null, emptyList(), 3_325_000, 70, 5000)  // 3325/0.70 = 4750
        assertEquals(HealthSource.ESTIMATE, e.source); assertEquals(95, e.percent)
        assertEquals(HealthSource.NONE, HealthMath.reading(null, emptyList(), 1_000_000, 30, 5000).source) // level too low
        assertNull(HealthMath.reading(null, spans, 3_000_000, 70, null).percent)                      // no design capacity
        assertEquals(100, HealthMath.reading(null, spans, 3_000_000, 70, 4000).percent)               // capped
    }

    @Test fun words() {
        assertEquals("Excellent", HealthMath.word(95)); assertEquals("Good", HealthMath.word(85))
        assertEquals("Fair", HealthMath.word(72)); assertEquals("Replace soon", HealthMath.word(60))
    }
}

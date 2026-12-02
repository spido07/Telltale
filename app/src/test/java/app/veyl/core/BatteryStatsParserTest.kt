package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatsParserTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun capacityAndTopAppUids() {
        val r = BatteryStatsParser.parse(res("batterystats_sample.txt"))
        assertEquals(4000, r.capacityMah)
        // top app (not system) in the sample is u0a210 = uid 10210 with 120 mAh
        val first = r.appUsage.first()
        assertEquals(10210, first.first)
        assertEquals(120.0, first.second, 0.01)
        assertTrue(r.appUsage.none { it.first < 10000 })
    }

    @Test fun garbageGivesEmpty() {
        val r = BatteryStatsParser.parse("nothing here")
        assertEquals(null, r.capacityMah)
        assertTrue(r.appUsage.isEmpty())
    }
}

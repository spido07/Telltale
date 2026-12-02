package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BatteryDumpParserTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun batteryHealthFields() {
        val h = BatteryDumpParser.parse(res("battery_sample.txt"))
        assertEquals(92, h.healthPercent)
        assertEquals(LocalDate.of(2025, 1, 10), h.firstUseDate)
        assertEquals(45.1, h.maxTempC!!, 0.001)
    }

    @Test fun batteryMissingFieldsAreNull() {
        val h = BatteryDumpParser.parse("Current Battery Service state:\n  level: 50\n  temperature: 300\n")
        assertNull(h.healthPercent)
        assertNull(h.firstUseDate)
        assertNull(h.maxTempC)
    }
}

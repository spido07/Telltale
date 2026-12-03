package app.veyl.core

import app.veyl.alert.AlertPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargeToolsTest {
    private val min = 60_000L
    private fun s(m: Long, level: Int, plugged: Boolean, t: Double = 30.0) = BatterySample(m * min, level, plugged, t)

    @Test fun unplugReminderUsesTheChosenUpperLimit() {
        assertTrue(AlertPolicy.unplugNotice(86, plugged = true, notifiedThisCharge = false, high = 85))
        assertFalse(AlertPolicy.unplugNotice(85, plugged = true, notifiedThisCharge = false, high = 85))
    }

    @Test fun plugInReminderAtOrBelowTheLowerLimitWhileUnplugged() {
        assertTrue(AlertPolicy.plugInNotice(20, plugged = false, notifiedThisDischarge = false, low = 20))
        assertFalse(AlertPolicy.plugInNotice(21, plugged = false, notifiedThisDischarge = false, low = 20))
        assertFalse(AlertPolicy.plugInNotice(10, plugged = true, notifiedThisDischarge = false, low = 20))
        assertFalse(AlertPolicy.plugInNotice(10, plugged = false, notifiedThisDischarge = true, low = 20))
    }

    @Test fun heatAlarmUsesTheChosenLimit() {
        assertTrue(AlertPolicy.heatNotice(39.1, notifiedInLastHour = false, limit = 39.0))
        assertFalse(AlertPolicy.heatNotice(38.9, notifiedInLastHour = false, limit = 39.0))
    }

    @Test fun chargeSessionsFromSamples() {
        val samples = listOf(
            s(0, 30, false), s(15, 28, true), s(45, 58, true), s(75, 80, true), s(90, 80, false), s(120, 77, false),
            s(200, 60, true), s(230, 70, true),
        )
        val out = ChargeSessions.from(samples)
        assertEquals(2, out.size)
        // Newest first.
        assertEquals(60, out[0].fromLevel); assertEquals(70, out[0].toLevel); assertTrue(out[0].ongoing)
        val first = out[1]
        assertEquals(28, first.fromLevel); assertEquals(80, first.toLevel); assertFalse(first.ongoing)
        assertEquals(15 * min, first.start); assertEquals(75 * min, first.end)
        assertEquals(52.0, first.percentPerHour, 0.01)
    }

    @Test fun livePowerFromCurrentAndVoltage() {
        // Samsung reports µA, some phones mA; both give the same watts.
        assertEquals(10.0, LivePower.watts(2_500_000, 4.0)!!, 0.01)
        assertEquals(10.0, LivePower.watts(2_500, 4.0)!!, 0.01)
        assertEquals(2500, LivePower.milliamps(2_500_000))
        assertEquals(null, LivePower.watts(0, 4.0))
    }
}

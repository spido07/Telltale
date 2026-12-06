package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TodayAlertsTest {
    private fun e(time: Long, sev: Severity, title: String) = Event(time, sev, "security", null, title, "", "$title:$time")
    private val events = listOf(e(50, Severity.ALERT, "old"), e(150, Severity.NOTICE, "notice"), e(160, Severity.ALERT, "Screen lock was turned off"),
        e(170, Severity.NORMAL, "normal"), e(200, Severity.ALERT, "Maps used your location in the background"))

    @Test fun onlyRedAlertsFromTodayNewestFirst() {
        assertEquals(listOf("Maps used your location in the background", "Screen lock was turned off"), TodayAlerts.of(events, startOfToday = 100).map { it.title })
    }

    @Test fun summaryNamesWhatActuallyHappened() {
        val a = TodayAlerts.of(events, 100)
        val more = { first: String, n: Int -> "$first, and $n more. Tap to see." }
        assertEquals("Screen lock was turned off", TodayAlerts.summary(a.takeLast(1), more))
        assertEquals("Maps used your location in the background, and 1 more. Tap to see.", TodayAlerts.summary(a, more))
    }

    @Test fun aLongCameraUseIsOneAlert() {
        // Saved once while it ran (":live") and again when it ended.
        fun s(key: String) = Event(300, Severity.ALERT, "sensor", "a", "A used the camera in the background", "", key)
        val a = TodayAlerts.of(listOf(s("sensor:CAMERA:a:0:live"), s("sensor:CAMERA:a:0")), 100)
        assertEquals(listOf("sensor:CAMERA:a:0"), a.map { it.key })
    }
}

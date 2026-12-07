package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenWatchTest {
    private val now = 1_000_000_000L
    private val floor = now - 3_600_000L
    private fun caps(vararg c: ScreenCapture) = ScreenWatch.captureEvents(c.toList(), floor, now, { "Label $it" }, { it == "sys" })

    @Test fun anInstalledAppCapturingTheScreenIsAnAlert() {
        val e = caps(ScreenCapture("rec", now - 60_000)).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("screen", e.kind)
        assertEquals("rec", e.pkg)
        assertEquals("Label rec can see your screen", e.title)
    }

    @Test fun aBuiltInAppCapturingTheScreenIsOnlyLogged() =
        assertEquals(Severity.NORMAL, caps(ScreenCapture("sys", now - 60_000)).single().severity)

    @Test fun aRequestNotKnownToHaveStartedSaysAsked() {
        val e = caps(ScreenCapture("rec", now - 60_000, started = false)).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("Label rec asked to see your screen", e.title)
        assertEquals("Not you? Stop it from the notification shade.", e.details)
    }

    @Test fun anUnnamedRequestIsStillAnAlert() {
        val e = caps(ScreenCapture(null, now - 60_000, started = false)).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("An app asked to see your screen", e.title)
    }

    @Test fun twoSharesInTheSameMinuteAreTwoEvents() {
        val (a, b) = caps(ScreenCapture("rec", now - 60_000), ScreenCapture("rec", now - 50_000))
        assertTrue(a.key != b.key)
    }

    @Test fun capturesBeforeTheFloorAreIgnored() = assertTrue(caps(ScreenCapture("rec", floor - 1)).isEmpty())

    @Test fun theSameCaptureGivesTheSameKeyEveryCheck() =
        assertEquals(caps(ScreenCapture("rec", now - 60_000)).single().key, caps(ScreenCapture("rec", now - 60_000)).single().key)

    @Test fun firstLookAtDisplaysReportsNothing() = assertTrue(ScreenWatch.displayEvents(null, listOf("Living room TV"), now).isEmpty())

    @Test fun aNewExternalDisplayIsAnAlert() {
        val e = ScreenWatch.displayEvents(ScreenWatch.fingerprint(emptyList()), listOf("Living room TV"), now).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("screen", e.kind)
        assertEquals(null, e.pkg)
        assertEquals("Your screen is being shown on another display", e.title)
        assertTrue(e.details.contains("Living room TV"))
    }

    @Test fun theSameDisplayStillConnectedReportsNothing() {
        val tv = listOf("Living room TV")
        assertTrue(ScreenWatch.displayEvents(ScreenWatch.fingerprint(tv), tv, now).isEmpty())
    }

    @Test fun noDisplayReportsNothing() = assertTrue(ScreenWatch.displayEvents(ScreenWatch.fingerprint(listOf("TV")), emptyList(), now).isEmpty())

    @Test fun reconnectingAfterDisconnectAlertsAgain() {
        val gone = ScreenWatch.fingerprint(emptyList())
        assertEquals(1, ScreenWatch.displayEvents(gone, listOf("TV"), now).size)
        assertEquals(0L, gone)
    }
}

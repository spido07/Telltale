package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityWatchTest {
    private val safe = SecurityState(screenLock = true, developerOptions = false, usbDebugging = false, thermal = 0, patch = "2026-11-01")
    private fun diff(old: SecurityState?, new: SecurityState) = SecurityWatch.diff(old, new, 1_000L)

    @Test fun firstLookReportsNothing() {
        assertTrue(diff(null, safe.copy(screenLock = false, usbDebugging = true)).isEmpty())
    }

    @Test fun nothingChangedReportsNothing() {
        assertTrue(diff(safe, safe).isEmpty())
    }

    @Test fun screenLockRemovedIsAnAlert() {
        val e = diff(safe, safe.copy(screenLock = false)).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("security", e.kind)
        assertEquals("Screen lock was turned off", e.title)
    }

    @Test fun usbDebuggingTurnedOnIsAnAlertAndOffIsQuiet() {
        assertEquals(Severity.ALERT, diff(safe, safe.copy(usbDebugging = true)).single().severity)
        assertEquals(Severity.NORMAL, diff(safe.copy(usbDebugging = true), safe).single().severity)
    }

    @Test fun developerOptionsOnIsANotice() {
        assertEquals(Severity.NOTICE, diff(safe, safe.copy(developerOptions = true)).single().severity)
    }

    @Test fun overheatingAlertsOnceWhenItCrossesSevere() {
        val hot = diff(safe, safe.copy(thermal = 3)).single()
        assertEquals(Severity.ALERT, hot.severity)
        assertEquals("heat", hot.kind)
        assertTrue(diff(safe.copy(thermal = 3), safe.copy(thermal = 4)).isEmpty())
        assertTrue(diff(safe, safe.copy(thermal = 2)).isEmpty())
    }

    @Test fun newSecurityUpdateIsLoggedQuietly() {
        val e = diff(safe, safe.copy(patch = "2026-12-01")).single()
        assertEquals(Severity.NORMAL, e.severity)
    }

    @Test fun eachChangeHasItsOwnKey() {
        val all = diff(safe, safe.copy(screenLock = false, usbDebugging = true, developerOptions = true))
        assertEquals(3, all.map { it.key }.toSet().size)
    }

    @Test fun stateSurvivesTheStoreRoundTrip() {
        val s = safe.copy(usbDebugging = true, thermal = 2)
        assertEquals(s, SecurityState.decode(s.encode()))
        assertEquals(null, SecurityState.decode(null))
        assertEquals(safe.copy(patch = ""), SecurityState.decode(safe.copy(patch = "").encode()))
    }
}

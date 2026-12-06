package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityWatchTest {
    private val safe = SecurityState(screenLock = true, developerOptions = false, usbDebugging = false, patch = "2026-11-01")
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

    @Test fun noHeatAlertsAnyMore() {
        assertTrue(diff(safe, safe).none { it.kind == "heat" })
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
        val s = safe.copy(usbDebugging = true)
        assertEquals(s, SecurityState.decode(s.encode()))
        assertEquals(null, SecurityState.decode(null))
        assertEquals(safe.copy(patch = ""), SecurityState.decode(safe.copy(patch = "").encode()))
    }

    @Test fun aStateSavedWithAHeatLevelStillReads() {
        // Older versions stored the phone's heat level in bits 3-5; it is ignored now.
        val old = safe.encode() or (3L shl 3)
        assertEquals(safe, SecurityState.decode(old))
    }

    @Test fun wirelessDebuggingTurnedOnIsAnAlert() {
        val e = diff(safe, safe.copy(adbWifi = true)).single()
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("Wireless debugging was turned on", e.title)
        assertTrue(e.key.startsWith("security:wifi_debug_on:"))
    }

    @Test fun wirelessDebuggingSurvivesBeingStored() =
        assertEquals(safe.copy(adbWifi = true, usbDebugging = true), SecurityState.decode(safe.copy(adbWifi = true, usbDebugging = true).encode()))
}

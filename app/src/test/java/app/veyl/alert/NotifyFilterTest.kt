package app.veyl.alert

import app.veyl.core.Event
import app.veyl.core.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyFilterTest {
    private fun access(pkg: String, cat: String, min: Long = 1) =
        Event(min * 60_000, Severity.ALERT, "access", pkg, "$pkg read something", "", "access:$pkg:$cat:BACKGROUND:$min")
    private val defaults = NotifyPrefs()

    @Test fun categoryFromEvent() {
        assertEquals(NotifyCategory.CONTACTS, NotifyFilter.categoryOf(access("a", "CONTACTS")))
        assertEquals(NotifyCategory.PHOTOS, NotifyFilter.categoryOf(access("a", "PHOTOS")))
        assertEquals(NotifyCategory.SPECIAL_ACCESS,
            NotifyFilter.categoryOf(Event(0, Severity.ALERT, "special_on", "a", "", "", "special_on:a:accessibility:0")))
        assertEquals(NotifyCategory.NEW_APP,
            NotifyFilter.categoryOf(Event(0, Severity.ALERT, "install", "a", "", "", "install:a:1:0")))
    }

    @Test fun permissionGrantHasItsOwnCategoryOnByDefault() {
        assertEquals(NotifyCategory.PERMISSION, NotifyFilter.categoryOf(Event(0, Severity.NOTICE, "grant", "a", "", "", "grant:a:camera:0")))
        assertTrue(NotifyCategory.PERMISSION in NotifyPrefs().enabled)
    }

    @Test fun mutedAppIsNotNotified() {
        val r = NotifyFilter.select(listOf(access("com.whatsapp", "CONTACTS")), defaults.copy(mutedApps = setOf("com.whatsapp")), emptySet(), 12 * 60)
        assertTrue(r.notify.isEmpty())
        assertFalse(r.sound)
    }

    @Test fun disabledCategoryIsNotNotified() {
        val prefs = defaults.copy(enabled = defaults.enabled - NotifyCategory.CONTACTS)
        assertTrue(NotifyFilter.select(listOf(access("a", "CONTACTS")), prefs, emptySet(), 600).notify.isEmpty())
    }

    @Test fun sameAppAndCategoryAtMostOnceAnHour() {
        val first = NotifyFilter.select(listOf(access("a", "SMS", 1), access("a", "SMS", 5)), defaults, emptySet(), 600)
        assertEquals(1, first.notify.size)
        assertEquals(setOf("a:SMS:10"), first.newlyNotified)
        val sameHour = NotifyFilter.select(listOf(access("a", "SMS", 30)), defaults, first.newlyNotified, 640)
        assertTrue(sameHour.notify.isEmpty())
        // A later background read the same day warns again instead of staying silent until tomorrow.
        val nextHour = NotifyFilter.select(listOf(access("a", "SMS", 70)), defaults, first.newlyNotified, 670)
        assertEquals(1, nextHour.notify.size)
    }

    @Test fun differentCategorySameAppStillNotified() {
        val r = NotifyFilter.select(listOf(access("a", "SMS"), access("a", "CALL_LOG")), defaults, setOf("a:CONTACTS:10"), 600)
        assertEquals(2, r.notify.size)
    }

    @Test fun quietHoursNotifySilently() {
        val prefs = defaults.copy(quietStart = 23 * 60, quietEnd = 7 * 60, quietEnabled = true)
        val night = NotifyFilter.select(listOf(access("a", "PHOTOS")), prefs, emptySet(), 2 * 60)
        assertEquals(1, night.notify.size)
        assertFalse(night.sound)
        val day = NotifyFilter.select(listOf(access("a", "PHOTOS")), prefs, emptySet(), 14 * 60)
        assertTrue(day.sound)
    }

    @Test fun defaultsAreImportantOnly() {
        assertTrue(NotifyCategory.PHOTOS in defaults.enabled)
        assertTrue(NotifyCategory.SPECIAL_ACCESS in defaults.enabled)
        assertFalse(NotifyCategory.UNPLUG in defaults.enabled)
        assertTrue(NotifyCategory.LOCATION in defaults.enabled)
    }

    @Test fun checkGateSkipsRecentChecks() {
        assertTrue(CheckGate.shouldRun(lastCheck = null, now = 1_000_000, force = false))
        assertFalse(CheckGate.shouldRun(lastCheck = 1_000_000 - 5 * 60_000, now = 1_000_000, force = false))
        assertTrue(CheckGate.shouldRun(lastCheck = 1_000_000 - 11 * 60_000, now = 1_000_000, force = false))
        assertTrue(CheckGate.shouldRun(lastCheck = 1_000_000 - 60_000, now = 1_000_000, force = true))
    }
}

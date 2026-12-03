package app.veyl.alert

import app.veyl.core.Event
import app.veyl.core.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedAppsTest {
    private fun access(pkg: String, cat: String) =
        Event(60_000, Severity.ALERT, "access", pkg, "$pkg read something", "", "access:$pkg:$cat:BACKGROUND:1")

    @Test fun defaultsPlusAddedMinusRemoved() {
        val t = TrustedApps.resolve(defaults = setOf("dialer", "contacts"), added = setOf("com.whatsapp"), removed = setOf("contacts"))
        assertEquals(setOf("dialer", "com.whatsapp"), t)
    }

    @Test fun trustedAppReadingContactsIsNotNotified() {
        val r = NotifyFilter.select(listOf(access("com.whatsapp", "CONTACTS")), NotifyPrefs(), emptySet(), 600, trusted = setOf("com.whatsapp"))
        assertTrue(r.notify.isEmpty())
    }

    @Test fun trustedAppGivenAPermissionIsNotNotified() {
        val grant = Event(0, Severity.NOTICE, "grant", "dialer", "Phone was given access to your camera", "", "grant:dialer:camera:0")
        assertTrue(NotifyFilter.select(listOf(grant), NotifyPrefs(), emptySet(), 600, trusted = setOf("dialer")).notify.isEmpty())
    }

    @Test fun trustedAppGivenControlOfTheScreenStillAlerts() {
        val special = Event(0, Severity.ALERT, "special_on", "dialer", "Phone was given control of your screen", "", "special_on:dialer:accessibility:0")
        assertEquals(1, NotifyFilter.select(listOf(special), NotifyPrefs(), emptySet(), 600, trusted = setOf("dialer")).notify.size)
    }

    @Test fun untrustedAppStillNotifies() {
        assertEquals(1, NotifyFilter.select(listOf(access("evil", "SMS")), NotifyPrefs(), emptySet(), 600, trusted = setOf("dialer")).notify.size)
    }
}

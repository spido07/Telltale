package app.veyl.alert

import app.veyl.core.Event
import app.veyl.core.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expected use replaces Trusted apps: an expected app+kind does not notify, except where Veyl always warns. */
class ExpectedAlertsTest {
    private fun access(pkg: String, cat: String) =
        Event(60_000, Severity.ALERT, "access", pkg, "$pkg read something", "", "access:$pkg:$cat:BACKGROUND:1")
    private val everything: (String, NotifyCategory) -> Boolean = { _, _ -> true }

    @Test fun expectedAppReadingContactsIsNotNotified() {
        val r = NotifyFilter.select(listOf(access("com.whatsapp", "CONTACTS")), NotifyPrefs(), emptySet(), 600) { p, c -> p == "com.whatsapp" && c == NotifyCategory.CONTACTS }
        assertTrue(r.notify.isEmpty())
    }

    @Test fun expectedForOneKindStillAlertsForAnother() {
        val r = NotifyFilter.select(listOf(access("com.whatsapp", "SMS")), NotifyPrefs(), emptySet(), 600) { p, c -> p == "com.whatsapp" && c == NotifyCategory.CONTACTS }
        assertEquals(1, r.notify.size)
    }

    @Test fun controlOfTheScreenAlwaysAlerts() {
        val special = Event(60_000, Severity.ALERT, "special_on", "dialer", "Dialer can control your screen", "", "special_on:dialer:accessibility:1")
        assertEquals(1, NotifyFilter.select(listOf(special), NotifyPrefs(), emptySet(), 600, everything).notify.size)
    }

    @Test fun cameraAlertIsDecidedWhenRecorded() {
        // An expected app's unusual camera use arrives as an ALERT; the filter must not silence it again.
        val cam = Event(60_000, Severity.ALERT, "sensor", "com.samsung.android.smartface", "Smart stay used the front camera", "", "sensor:CAMERA:com.samsung.android.smartface:60")
        assertEquals(1, NotifyFilter.select(listOf(cam), NotifyPrefs(), emptySet(), 600, everything).notify.size)
    }

    @Test fun unexpectedAppNotifies() {
        assertEquals(1, NotifyFilter.select(listOf(access("evil", "SMS")), NotifyPrefs(), emptySet(), 600) { _, _ -> false }.notify.size)
    }
}

package app.veyl.core

import app.veyl.data.Filter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineFilterTest {
    private fun ev(kind: String, sev: Severity = Severity.NORMAL, title: String = "t") = Event(0, sev, kind, "p", title, "", "$kind:$sev:$title")

    @Test fun alertsIncludeEverythingImportantNotJustRedAlerts() {
        assertTrue(ev("access", Severity.ALERT).matches(Filter.ALERTS))
        assertTrue(ev("grant", Severity.NOTICE).matches(Filter.ALERTS))        // a user app got camera access
        assertTrue(ev("install", Severity.NOTICE).matches(Filter.ALERTS))      // new app from a store
        assertTrue(ev("special_on", Severity.NOTICE).matches(Filter.ALERTS))
        assertTrue(ev("unusual_use", Severity.NOTICE).matches(Filter.ALERTS))
    }

    @Test fun alertsLeaveOutRoutineEvents() {
        assertFalse(ev("update").matches(Filter.ALERTS))
        assertFalse(ev("grant", Severity.NORMAL).matches(Filter.ALERTS))       // system app grant
        assertFalse(ev("baseline").matches(Filter.ALERTS))
    }

    @Test fun backgroundShowsBackgroundUseAndUnusualBattery() {
        assertTrue(ev("access", title = "X read your contacts in the background").matches(Filter.BACKGROUND))
        assertTrue(ev("sensor", Severity.ALERT, "X used the microphone in the background").matches(Filter.BACKGROUND))
        org.junit.Assert.assertFalse(ev("unusual_use", Severity.NOTICE).matches(Filter.BACKGROUND)) // Background = private data used in the background, as before
        assertFalse(ev("sensor", title = "X used the camera while you were using it").matches(Filter.BACKGROUND))
        assertFalse(ev("install").matches(Filter.BACKGROUND))
    }

    @Test fun permissionsShowGrantsRevokesAndSpecialAccess() {
        listOf("grant", "revoke", "special_on", "special_off").forEach { assertTrue(it, ev(it).matches(Filter.PERMISSIONS)) }
        assertFalse(ev("install").matches(Filter.PERMISSIONS))
    }

    @Test fun appsShowInstallsUpdatesAndRemovals() {
        listOf("install", "update", "uninstall").forEach { assertTrue(it, ev(it).matches(Filter.APPS)) }
        assertFalse(ev("grant").matches(Filter.APPS))
    }

    @Test fun allShowsEverything() {
        listOf("install", "grant", "access", "sensor", "baseline", "read_error").forEach { assertTrue(ev(it).matches(Filter.ALL)) }
    }
}

class FilterCountsTest {
    private fun e(sev: Severity, kind: String, title: String) = Event(1, sev, kind, "p", title, "", "$kind:$title")

    @org.junit.Test fun countsPerFilter() {
        val c = filterCounts(listOf(e(Severity.ALERT, "access", "X used camera in the background"), e(Severity.NORMAL, "install", "Y installed"), e(Severity.NOTICE, "grant", "Z got mic")))
        org.junit.Assert.assertEquals(mapOf(app.veyl.data.Filter.ALL to 3, app.veyl.data.Filter.ALERTS to 2, app.veyl.data.Filter.BACKGROUND to 1,
            app.veyl.data.Filter.PERMISSIONS to 1, app.veyl.data.Filter.APPS to 1), c)
    }
}

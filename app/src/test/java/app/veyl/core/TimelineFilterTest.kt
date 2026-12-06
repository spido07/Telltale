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
    }

    @Test fun oldBatteryAndHeatEventsAreHidden() {
        // Saved by older versions (battery use and overheating); the app no longer covers them.
        val shown = withoutRetired(listOf(ev("unusual_use", Severity.NOTICE), ev("heat", Severity.ALERT), ev("install")))
        org.junit.Assert.assertEquals(listOf("install"), shown.map { it.kind })
    }

    @Test fun alertsLeaveOutRoutineEvents() {
        assertFalse(ev("update").matches(Filter.ALERTS))
        assertFalse(ev("grant", Severity.NORMAL).matches(Filter.ALERTS))       // system app grant
        assertFalse(ev("baseline").matches(Filter.ALERTS))
    }

    @Test fun backgroundShowsBackgroundUse() {
        assertTrue(ev("access", title = "X read your contacts in the background").matches(Filter.BACKGROUND))
        assertTrue(ev("sensor", Severity.ALERT, "X used the microphone in the background").matches(Filter.BACKGROUND))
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

    @Test fun aFinishedUseReplacesItsLiveRecord() {
        fun s(key: String) = Event(0, Severity.ALERT, "sensor", "a", "t", "", key)
        val still = s("sensor:MIC:a:9:live")
        org.junit.Assert.assertEquals(listOf("sensor:MIC:a:0", "sensor:MIC:a:9:live"),
            withoutSuperseded(listOf(s("sensor:MIC:a:0:live"), s("sensor:MIC:a:0"), still)).map { it.key })
    }

    @Test fun oldAppNamesInSavedHistoryShowAsTelltale() {
        // Rows saved before the rename still carry the old name in their text.
        val old = listOf(Event(0, Severity.NORMAL, "baseline", null, "Veyl checked your 600 apps", "", "b"),
            Event(0, Severity.NOTICE, "grant", "p", "Camera given", "tap to review it in Sentri.", "g"),
            Event(0, Severity.NORMAL, "install", "p", "Sentrix installed", "", "i"),
            Event(0, Severity.NOTICE, "grant", "p", "Mic given", "tap to review it in OnGuard.", "o"))
        val shown = withCurrentName(old)
        org.junit.Assert.assertEquals("Telltale checked your 600 apps", shown[0].title)
        org.junit.Assert.assertEquals("tap to review it in Telltale.", shown[1].details)
        org.junit.Assert.assertEquals("Sentrix installed", shown[2].title)   // a whole word only, never part of another name
        org.junit.Assert.assertEquals("tap to review it in Telltale.", shown[3].details)
    }
}

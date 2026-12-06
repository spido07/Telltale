package app.veyl.alert

import app.veyl.core.Event
import app.veyl.core.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceLinesTest {
    private fun access(pkg: String, cat: String) =
        Event(60_000, Severity.ALERT, "access", pkg, "", "", "access:$pkg:$cat:BACKGROUND:1")

    @Test fun singleCategorySpeaksItsOwnLine() {
        assertEquals("contacts", VoiceLines.keyFor(listOf(access("a", "CONTACTS"))))
        assertEquals("photos", VoiceLines.keyFor(listOf(access("a", "VIDEOS"))))
        assertEquals("call_log", VoiceLines.keyFor(listOf(access("a", "CALL_LOG"))))
        assertEquals("special", VoiceLines.keyFor(listOf(Event(0, Severity.ALERT, "special_on", "a", "", "", "special_on:a:x:0"))))
        assertEquals("new_app", VoiceLines.keyFor(listOf(Event(0, Severity.ALERT, "install", "a", "", "", "install:a:1:0"))))
    }

    @Test fun sameCategoryFromTwoAppsStillSpecific() {
        assertEquals("mic", VoiceLines.keyFor(listOf(access("a", "MIC"), access("b", "MIC"))))
    }

    @Test fun mixedOrUnvoicedCategoriesUseGeneralLine() {
        assertEquals("general", VoiceLines.keyFor(listOf(access("a", "MIC"), access("b", "SMS"))))
        assertEquals("general", VoiceLines.keyFor(listOf(access("a", "LOCATION"))))
    }

    @Test fun noAlertsNoLine() = assertNull(VoiceLines.keyFor(emptyList()))

    @Test fun englishOnly() {
        assertEquals("voice_en_mic", VoiceLines.resourceName("mic"))
        assertEquals(9, VoiceLines.KEYS.size)
        org.junit.Assert.assertFalse("heat" in VoiceLines.KEYS)
    }

    @Test fun spokenAlertsAreOffUntilTheUserTurnsThemOn() = assertFalse(VoiceLines.DEFAULT_ON)
}

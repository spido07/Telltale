package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AlertTextTest {
    private fun ev(kind: String, details: String, key: String = "$kind:x") = Event(0, Severity.ALERT, kind, "x", "t", details, key)

    @Test fun permissionGrantNeverShowsAndroidNames() {
        val b = AlertText.body(ev("grant", "READ_MEDIA_VISUAL_USER_SELECTED, READ_MEDIA_IMAGES", "grant:x:photos:1"))
        assertFalse(b.contains("READ_"))
        assertEquals("Not you? Tap to check.", b)
    }

    @Test fun backgroundUseSaysYouWerentUsingIt() = assertEquals(
        "You weren't using it. Tap to check.",
        AlertText.body(ev("access", "android:read_contacts (background)", "access:x:CONTACTS:BACKGROUND:5")))

    private fun camera(vararg lines: String) = AlertText.body(ev("sensor", lines.joinToString("\n"), "sensor:CAMERA:x:1"))

    @Test fun cameraAlertIsOneLineSayingWhatItProbablyWas() = assertEquals("Probably Smart stay: keeps the screen on.",
        camera("Samsung · system app", "Probably Smart stay: keeps the screen on.", "Your screen was on, showing another app.", "Turn on Settings › Advanced."))

    @Test fun cameraAlertSaysWhyFirst() = assertEquals("Why this alert: used it at night.",
        camera("Why this alert: used it at night.", "Probably Smart stay.", "Your screen was off."))

    @Test fun cameraAlertOtherwiseSaysWhatTheScreenShowed() = assertEquals("Your screen was off.", camera("Meta", "Your screen was off."))

    @Test fun phoneSettingAlertIsItsFirstSentence() = assertEquals("Anyone who picks up your phone can now open it.",
        AlertText.body(ev("security", "Anyone who picks up your phone can now open it. If you didn't do this, set a PIN again.")))

    @Test fun appFromOutsideTheStores() = assertEquals(
        "It didn't come from an app store. Tap to check.",
        AlertText.body(ev("install", "Version 1. Installer: com.x.", "install:x:1:0")))

    @Test fun powerfulAccess() = assertEquals(
        "It can see or control a lot on your phone. Not you? Tap to check.",
        AlertText.body(ev("special_on", "accessibility", "special_on:x:accessibility:0")))
}

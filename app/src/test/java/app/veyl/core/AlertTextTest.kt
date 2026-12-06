package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AlertTextTest {
    private fun ev(kind: String, details: String, key: String = "$kind:x") = Event(0, Severity.ALERT, kind, "x", "t", details, key)

    @Test fun permissionGrantNeverShowsAndroidNames() {
        val b = AlertText.body(ev("grant", "READ_MEDIA_VISUAL_USER_SELECTED, READ_MEDIA_IMAGES", "grant:x:photos:1"))
        assertFalse(b.contains("READ_"))
        assertEquals("If you didn't allow this, tap to review it in Telltale. You can take the access away in your phone's settings.", b)
    }

    @Test fun backgroundUseSaysYouWerentUsingIt() = assertEquals(
        "You weren't using the app when this happened. If you didn't expect it, tap to check its permissions.",
        AlertText.body(ev("access", "android:read_contacts (background)", "access:x:CONTACTS:BACKGROUND:5")))

    @Test fun cameraAndMicKeepTheirOwnExplanation() =
        assertEquals("plain words", AlertText.body(ev("sensor", "plain words", "sensor:CAMERA:x:1")))

    @Test fun appFromOutsideTheStores() = assertEquals(
        "It didn't come from an app store. Keep it only if you trust where you got it.",
        AlertText.body(ev("install", "Version 1. Installer: com.x.", "install:x:1:0")))

    @Test fun powerfulAccess() = assertEquals(
        "This lets an app see or control a lot on your phone. If you didn't turn it on, tap to check.",
        AlertText.body(ev("special_on", "accessibility", "special_on:x:accessibility:0")))
}

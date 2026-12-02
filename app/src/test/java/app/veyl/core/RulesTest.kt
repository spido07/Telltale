package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val t = 1_796_000_000_000L
    private val labels = mapOf("com.example.carrier" to "CarrierApp", "cam.app" to "CamApp", "c" to "Clip")
    private fun ev(vararg r: AccessRecord) = Rules.accessEvents(r.toList(), labelOf = { labels[it] ?: it })

    @Test fun backgroundPhotosAlertTitle() {
        val e = ev(
            AccessRecord("com.example.carrier", "READ_MEDIA_IMAGES", AccessState.BACKGROUND, t, false),
            AccessRecord("com.example.carrier", "READ_MEDIA_VIDEO", AccessState.BACKGROUND, t + 3, false),
        ).single()
        assertEquals("CarrierApp read your photos and videos in the background", e.title)
        assertEquals(Severity.ALERT, e.severity)
    }

    @Test fun openCameraIsNormal() {
        val e = ev(AccessRecord("cam.app", "CAMERA", AccessState.OPEN, t, false)).single()
        assertEquals(Severity.NORMAL, e.severity)
        assertEquals("CamApp used your camera while you were using it", e.title)
    }

    @Test fun backgroundClipboardIsNotice() {
        val e = ev(AccessRecord("c", "READ_CLIPBOARD", AccessState.BACKGROUND, t, false)).single()
        assertEquals(Severity.NOTICE, e.severity)
    }

    @Test fun systemAppBackgroundIsNormal() {
        val e = Rules.accessEvents(listOf(AccessRecord("com.samsung.android.dialer", "READ_CONTACTS", AccessState.BACKGROUND, t, false)),
            { "Phone" }, { true }).single()
        assertEquals(Severity.NORMAL, e.severity)
        assertEquals("Phone read your contacts in the background", e.title)
    }

    @Test fun proxyIgnored() {
        assertTrue(ev(AccessRecord("cam.app", "RECORD_AUDIO", AccessState.BACKGROUND, t, true)).isEmpty())
    }

    @Test fun nonSensitiveOpIgnored() {
        assertTrue(ev(AccessRecord("cam.app", "VIBRATE", AccessState.BACKGROUND, t, false)).isEmpty())
    }

    @Test fun sameRecordSameKey() {
        val r = AccessRecord("cam.app", "CAMERA", AccessState.BACKGROUND, t, false)
        assertEquals(ev(r).single().key, ev(r).single().key)
    }

    @Test fun trustedInstallers() {
        assertTrue(Rules.isTrustedInstaller("com.android.vending"))
        assertTrue(Rules.isTrustedInstaller("com.sec.android.app.samsungapps"))
        assertTrue(!Rules.isTrustedInstaller(null))
    }
}

package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedFixTest {
    @Test fun usbDebuggingHighlightsEnableAdb() {
        assertEquals(FixTarget("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "enable_adb"), GuidedFix.forCheck(CheckId.USB_DEBUGGING).first())
    }

    @Test fun everyCheckHasATarget() {
        assertTrue(CheckId.entries.all { GuidedFix.forCheck(it).isNotEmpty() })
    }

    @Test fun securityUpdateFallsBackToDeviceInfo() {
        assertEquals("android.settings.DEVICE_INFO_SETTINGS", GuidedFix.forCheck(CheckId.SECURITY_UPDATE).last().action)
    }
}

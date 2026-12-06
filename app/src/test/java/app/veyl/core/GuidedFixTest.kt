package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GuidedFixTest {
    @Test fun appPageHighlightsPermissions() {
        assertEquals("permission_settings", GuidedFix.APP_PERMISSIONS_KEY)
    }
}

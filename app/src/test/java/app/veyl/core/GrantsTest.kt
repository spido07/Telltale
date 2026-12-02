package app.veyl.core

import app.veyl.work.Grants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrantsTest {
    @Test fun accessHistoryNeedsOnlyAppOpsStats() {
        assertTrue(Grants(appOps = true, batteryStats = false).accessHistory)
        assertFalse(Grants(appOps = false, batteryStats = true).accessHistory)
    }
}

package app.veyl.core

import app.veyl.work.Grants
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrantsTest {
    @Test fun usageStatsRequiredForAccessHistory() {
        assertFalse(Grants(dump = true, appOps = true, acrossUsers = true, usageStats = false).accessHistory)
    }

    @Test fun allFourGivesAccessHistory() {
        assertTrue(Grants(dump = true, appOps = true, acrossUsers = true, usageStats = true).accessHistory)
    }
}

package app.veyl.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupGateTest {
    private val none = SetupStatus(notifications = false, usageAccess = false, batteryUnrestricted = false, dndAccess = false)
    private var saved = false
    private fun launch() = SetupGate(read = { saved }, write = { saved = true })

    @Test fun firstLaunchShowsTheGuide() {
        assertTrue(launch().shouldShow(none))
    }

    @Test fun onceClosedItNeverComesBackOnLaterLaunches() {
        launch().close()
        assertFalse(launch().shouldShow(none))
    }
}

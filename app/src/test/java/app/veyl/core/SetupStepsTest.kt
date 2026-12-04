package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStepsTest {
    private val none = SetupStatus(notifications = false, usageAccess = false, batteryUnrestricted = false, dndAccess = false, realtime = false)
    private val all = SetupStatus(notifications = true, usageAccess = true, batteryUnrestricted = true, dndAccess = true, realtime = true)

    @Test fun freshInstallAsksEverythingInOrder() {
        assertEquals(listOf(SetupStep.NOTIFICATIONS, SetupStep.USAGE, SetupStep.BATTERY, SetupStep.DND, SetupStep.REALTIME),
            SetupSteps.pending(none))
    }

    @Test fun stepsAlreadyOnAreLeftOut() {
        assertEquals(listOf(SetupStep.USAGE, SetupStep.REALTIME),
            SetupSteps.pending(all.copy(usageAccess = false, realtime = false)))
    }

    @Test fun nothingPendingWhenAllOn() {
        assertTrue(SetupSteps.pending(all).isEmpty())
        assertFalse(SetupSteps.shouldShow(all, dismissed = false))
    }

    @Test fun showsAtLaunchWhileSomethingIsOff() {
        assertTrue(SetupSteps.shouldShow(all.copy(batteryUnrestricted = false), dismissed = false))
    }

    @Test fun laterHidesItForThisLaunch() {
        assertFalse(SetupSteps.shouldShow(none, dismissed = true))
    }

    @Test fun currentSkipsStepsSkippedInThisRun() {
        assertEquals(SetupStep.BATTERY, SetupSteps.current(none, skipped = setOf(SetupStep.NOTIFICATIONS, SetupStep.USAGE)))
    }

    @Test fun currentIsNullWhenEverythingLeftWasSkipped() {
        assertNull(SetupSteps.current(all.copy(dndAccess = false), skipped = setOf(SetupStep.DND)))
    }

    @Test fun grantingAStepMovesToTheNextOne() {
        val before = none.copy(notifications = true)
        assertEquals(SetupStep.USAGE, SetupSteps.current(before, emptySet()))
        assertEquals(SetupStep.BATTERY, SetupSteps.current(before.copy(usageAccess = true), emptySet()))
    }
}

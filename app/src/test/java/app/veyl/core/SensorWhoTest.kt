package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SensorWhoTest {
    private val self = "app.veyl"
    private val camApps = setOf("cam.app", "spy.app", "other.spy", self, "launcher")
    private fun who(fg: String?, screenOn: Boolean, services: Set<String>, ignore: Set<String> = setOf("launcher")) =
        SensorWho.attribute(fg, screenOn, services, self, ignore) { it in camApps }

    @Test fun appOnScreenWithPermissionIsNamedAsOnScreen() =
        assertEquals(Who.OnScreen("cam.app"), who("cam.app", true, setOf("spy.app")))

    @Test fun screenOffNamesTheSingleForegroundServiceApp() =
        assertEquals(Who.Background("spy.app"), who("cam.app", false, setOf("spy.app", "no.perm")))

    @Test fun onScreenAppWithoutPermissionFallsBackToServices() =
        assertEquals(Who.Background("spy.app"), who("no.perm", true, setOf("spy.app")))

    @Test fun launcherOnScreenIsNotBlamed() =
        assertEquals(Who.Background("spy.app"), who("launcher", true, setOf("spy.app")))

    @Test fun twoCandidatesGiveOneOfNeverAGuess() =
        assertEquals(Who.OneOf(listOf("other.spy", "spy.app")), who(null, false, setOf("spy.app", "other.spy")))

    @Test fun veylItselfIsNeverACandidate() {
        assertEquals(Who.Unknown, who(self, true, setOf(self)))
    }

    @Test fun nothingKnownIsUnknown() = assertEquals(Who.Unknown, who(null, false, emptySet()))
}

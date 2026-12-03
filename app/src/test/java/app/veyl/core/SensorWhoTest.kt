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

    private val label: (String) -> String = { it.substringBefore('.').replaceFirstChar(Char::uppercase) }

    @Test fun onScreenUseIsRecordedQuietly() {
        val e = SensorWho.event("CAMERA", Who.OnScreen("cam.app"), 120_000, label)
        assertEquals("sensor", e.kind)
        assertEquals("sensor:CAMERA:cam.app:2", e.key)
        assertEquals(Severity.NORMAL, e.severity)
        assertEquals("Cam used the camera while you were using it", e.title)
    }

    @Test fun backgroundUseIsAnAlert() {
        val e = SensorWho.event("MIC", Who.Background("spy.app"), 60_000, label)
        assertEquals(Severity.ALERT, e.severity)
        assertEquals("spy.app", e.pkg)
        assertEquals("Spy used the microphone in the background", e.title)
    }

    @Test fun oneOfNamesEveryCandidateAndNoPackage() {
        val e = SensorWho.event("CAMERA", Who.OneOf(listOf("other.spy", "spy.app")), 60_000, label)
        assertNull(e.pkg)
        assertEquals("sensor:CAMERA:?:1", e.key)
        assertEquals("Camera used in the background by one of: Other, Spy", e.title)
    }

    @Test fun unknownSaysSo() =
        assertEquals("An app used the camera; Android did not say which", SensorWho.event("CAMERA", Who.Unknown, 0, label).title)
}

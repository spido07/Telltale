package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppActivityTest {
    private val day = 86_400_000L
    private val now = 1_796_000_000_000L

    @Test fun serviceStartedAndNotStoppedIsRunning() {
        val ev = listOf(
            ServiceEvent("music", true, now - 600_000), ServiceEvent("sync", true, now - 500_000),
            ServiceEvent("sync", false, now - 400_000),
        )
        assertEquals(mapOf("music" to now - 600_000), AppActivity.runningNow(ev, self = "app.veyl"))
    }

    @Test fun restartedServiceKeepsTheLatestStart() {
        val ev = listOf(ServiceEvent("a", true, 1), ServiceEvent("a", false, 2), ServiceEvent("a", true, 3))
        assertEquals(mapOf("a" to 3L), AppActivity.runningNow(ev, self = "app.veyl"))
    }

    @Test fun eventsOutOfOrderAreSortedFirst() {
        val ev = listOf(ServiceEvent("a", false, 5), ServiceEvent("a", true, 4))
        assertTrue(AppActivity.runningNow(ev, self = "x").isEmpty())
    }

    @Test fun veylItselfIsLeftOut() {
        assertTrue(AppActivity.runningNow(listOf(ServiceEvent("app.veyl", true, 1)), self = "app.veyl").isEmpty())
    }

    @Test fun aServiceFromBeforeTheLastRestartIsNotRunning() {
        // The phone went off 3 s after the music started: Android never wrote a stop.
        val boot = now - 1_000_000
        val ev = listOf(ServiceEvent("music", true, boot - 60_000), ServiceEvent("vpn", true, boot + 5_000))
        assertEquals(mapOf("vpn" to boot + 5_000), AppActivity.runningNow(ev, self = "app.veyl", bootTime = boot))
    }

    @Test fun stoppingOneServiceKeepsTheAppsOtherServiceRunning() {
        val ev = listOf(ServiceEvent("a", true, 1, "Player"), ServiceEvent("a", true, 2, "Download"), ServiceEvent("a", false, 3, "Download"))
        assertEquals(mapOf("a" to 1L), AppActivity.runningNow(ev, self = "x"))
    }

    private fun app(pkg: String, granted: Set<String>, installer: String? = "com.android.vending") =
        AppSnapshot(pkg, pkg, "1", 1, installer, granted, emptySet())

    @Test fun sleepingAppHoldsSensitivePermissionAndWasNotOpenedFor30Days() {
        val apps = mapOf(
            "old" to app("old", setOf("android.permission.CAMERA")),
            "used" to app("used", setOf("android.permission.CAMERA")),
            "harmless" to app("harmless", emptySet()),
            "new" to app("new", setOf("android.permission.READ_SMS")),
            "system" to app("system", setOf("android.permission.CAMERA"), installer = null),
        )
        val lastUsed = mapOf("used" to now - 2 * day, "old" to now - 40 * day)
        val installed = mapOf("old" to now - 200 * day, "used" to now - 200 * day, "harmless" to now - 200 * day, "new" to now - 3 * day, "system" to now - 900 * day)
        val s = AppActivity.sleeping(apps, lastUsed, installed, now)
        assertEquals(listOf("old"), s.map { it.pkg })
        assertEquals(40, s.single().idleDays)
    }

    @Test fun neverOpenedAppInstalledLongAgoIsSleeping() {
        val apps = mapOf("never" to app("never", setOf("android.permission.ACCESS_FINE_LOCATION")))
        val s = AppActivity.sleeping(apps, emptyMap(), mapOf("never" to now - 60 * day), now)
        assertEquals(60, s.single().idleDays)
    }
}

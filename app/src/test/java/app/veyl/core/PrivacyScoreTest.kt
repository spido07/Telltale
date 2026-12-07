package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyScoreTest {
    private fun app(vararg perms: String) = AppSnapshot("p", "P", "1", 1, null, perms.map { "android.permission.$it" }.toSet(), emptySet())

    @Test fun cleanAppIs100() = assertEquals(100, PrivacyScore.score(app(), backgroundAlertsThisWeek = 0))

    @Test fun grantedSensitiveCountsByFriendlyName() {
        // READ_SMS + RECEIVE_SMS are one "SMS"; CAMERA one; POST_NOTIFICATIONS untracked -> 2 x 4 = 8
        assertEquals(92, PrivacyScore.score(app("READ_SMS", "RECEIVE_SMS", "CAMERA", "POST_NOTIFICATIONS"), 0))
    }

    @Test fun backgroundAlertsWeighMore() = assertEquals(76, PrivacyScore.score(app(), backgroundAlertsThisWeek = 2))

    @Test fun mostAccessListsDownloadedAppsFirstThenBuiltInOnes() {
        fun named(pkg: String, vararg perms: String) = app(*perms).copy(pkg = pkg)
        val apps = listOf(named("sys.much", "CAMERA", "READ_SMS", "READ_CONTACTS"), named("mine.little", "CAMERA"),
            named("sys.little", "CAMERA"), named("mine.much", "CAMERA", "READ_SMS"))
        assertEquals(listOf("mine.much", "mine.little", "sys.much", "sys.little"),
            PrivacyScore.mostAccess(apps, { 0 }, { it.startsWith("sys.") }).map { it.pkg })
    }

    @Test fun neverBelowZero() = assertEquals(0, PrivacyScore.score(app("CAMERA"), backgroundAlertsThisWeek = 20))
}

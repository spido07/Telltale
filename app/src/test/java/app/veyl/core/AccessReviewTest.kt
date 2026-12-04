package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessReviewTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private fun entry(pkg: String, always: Boolean = false, system: Boolean = false) = AccessEntry(pkg, pkg.uppercase(), always, false, system)
    private val map = mapOf(
        AccessKind.LOCATION to listOf(entry("a", always = true), entry("b"), entry("sys", system = true)),
        AccessKind.CAMERA to listOf(entry("b"), entry("c")),
        AccessKind.MIC to listOf(entry("b")),
    )

    @Test fun byAppMergesKindsAndSortsByMost() {
        val apps = AccessReview.byApp(map)
        assertEquals("b", apps.first().pkg)
        assertEquals(listOf(AccessKind.LOCATION, AccessKind.CAMERA, AccessKind.MIC), apps.first().kinds)
        assertTrue(apps.first { it.pkg == "a" }.allTheTime)
    }

    @Test fun unusedFor30DaysIsFlagged() {
        val r = AccessReview.worthReviewing(map, mapOf("a" to now, "b" to now - 35 * day, "c" to now), now)
        assertEquals(35, r.first { it.app.pkg == "b" }.unusedDays)
    }

    @Test fun recentlyUsedIsNotFlagged() {
        val r = AccessReview.worthReviewing(map, mapOf("a" to now, "b" to now - 5 * day, "c" to now - day), now)
        assertEquals(listOf("a"), r.map { it.app.pkg }) // only for location all the time
        assertEquals(null, r.single().unusedDays)
    }

    @Test fun neverOpenedInWindowShowsSixtyPlus() {
        val r = AccessReview.worthReviewing(map, mapOf("a" to now, "b" to now), now)
        assertEquals(60, r.first { it.app.pkg == "c" }.unusedDays)
    }

    @Test fun withoutUsageAccessOnlyBackgroundLocation() {
        assertEquals(listOf("a"), AccessReview.worthReviewing(map, null, now).map { it.app.pkg })
    }

    @Test fun systemAppsNeverListed() {
        assertTrue(AccessReview.worthReviewing(map, emptyMap(), now).none { it.app.system })
        assertTrue(AccessReview.byApp(map).any { it.system }) // still shown in the full list
    }
}

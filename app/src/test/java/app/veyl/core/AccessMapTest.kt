package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessMapTest {
    private fun app(pkg: String, label: String, vararg perms: String) = AppSnapshot(pkg, label, null, 1, null, perms.toSet(), emptySet())
    private val sys = setOf("com.android.camera")
    private fun build(vararg a: AppSnapshot) = AccessMap.build(a.toList()) { it in sys }

    @Test fun groupsAppsByWhatTheyCanReach() {
        val m = build(app("a", "Alpha", "android.permission.CAMERA", "android.permission.READ_CONTACTS"), app("b", "Beta", "android.permission.RECORD_AUDIO"))
        assertEquals(listOf("a"), m.getValue(AccessKind.CAMERA).map { it.pkg })
        assertEquals(listOf("a"), m.getValue(AccessKind.CONTACTS).map { it.pkg })
        assertEquals(listOf("b"), m.getValue(AccessKind.MIC).map { it.pkg })
        assertTrue(m.getValue(AccessKind.SMS).isEmpty())
    }

    @Test fun eitherLocationPermissionCountsAndBackgroundIsFlagged() {
        val m = build(app("a", "Alpha", "android.permission.ACCESS_COARSE_LOCATION"),
            app("b", "Beta", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION"))
        val loc = m.getValue(AccessKind.LOCATION)
        assertEquals(setOf("a", "b"), loc.map { it.pkg }.toSet())
        assertTrue(loc.first { it.pkg == "b" }.allTheTime)
        assertFalse(loc.first { it.pkg == "a" }.allTheTime)
    }

    @Test fun selectedPhotosOnlyIsMarkedPartial() {
        val m = build(app("a", "Alpha", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"), app("b", "Beta", "android.permission.READ_MEDIA_IMAGES"))
        val photos = m.getValue(AccessKind.PHOTOS)
        assertTrue(photos.first { it.pkg == "a" }.partial)
        assertFalse(photos.first { it.pkg == "b" }.partial)
    }

    @Test fun userAppsComeFirstThenRiskiestThenByName() {
        val m = build(app("com.android.camera", "Camera", "android.permission.ACCESS_FINE_LOCATION"),
            app("z", "Zed", "android.permission.ACCESS_FINE_LOCATION"),
            app("y", "Yak", "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION"),
            app("x", "Xray", "android.permission.ACCESS_FINE_LOCATION"))
        assertEquals(listOf("y", "x", "z", "com.android.camera"), m.getValue(AccessKind.LOCATION).map { it.pkg })
        assertTrue(m.getValue(AccessKind.LOCATION).last().system)
    }

    @Test fun everyKindIsPresentEvenWhenEmpty() {
        assertEquals(AccessKind.entries.toSet(), build().keys)
    }
}

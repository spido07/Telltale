package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotDiffTest {
    private val now = 1_796_000_000_000L
    private fun app(
        pkg: String, label: String = pkg, ver: String = "1.0", code: Long = 1,
        installer: String? = "com.android.vending", granted: Set<String> = emptySet(), special: Set<String> = emptySet(),
    ) = AppSnapshot(pkg, label, ver, code, installer, granted, special)
    private fun p(vararg names: String) = names.map { "android.permission.$it" }.toSet()

    @Test fun firstRunGivesSingleBaseline() {
        val apps = (1..600).associate { "pkg$it" to app("pkg$it") }
        val ev = SnapshotDiff.diff(null, apps, now)
        assertEquals(1, ev.size)
        assertEquals("baseline", ev[0].kind)
        assertEquals("Veyl started watching 600 apps", ev[0].title)
    }

    @Test fun installFromPlayIsNotice() {
        val ev = SnapshotDiff.diff(emptyMap(), mapOf("a" to app("a", "Alpha")), now).single()
        assertEquals(Severity.NOTICE, ev.severity)
        assertEquals("install", ev.kind)
    }

    @Test fun installSideloadedIsAlert() {
        val ev = SnapshotDiff.diff(emptyMap(), mapOf("a" to app("a", "Alpha", installer = "com.android.shell")), now).single()
        assertEquals(Severity.ALERT, ev.severity)
    }

    @Test fun updateTitle() {
        val old = mapOf("w" to app("w", "WhatsApp", "2.26.10", 10))
        val new = mapOf("w" to app("w", "WhatsApp", "2.26.11", 11))
        val ev = SnapshotDiff.diff(old, new, now).single()
        assertEquals("WhatsApp updated 2.26.10 → 2.26.11", ev.title)
        assertEquals(Severity.NORMAL, ev.severity)
    }

    @Test fun uninstallIsNormal() {
        val ev = SnapshotDiff.diff(mapOf("j" to app("j", "CarrierApp")), emptyMap(), now).single()
        assertEquals("CarrierApp was uninstalled", ev.title)
        assertEquals(Severity.NORMAL, ev.severity)
    }

    @Test fun permissionGrantedTitle() {
        val old = mapOf("t" to app("t", "Telegram"))
        val new = mapOf("t" to app("t", "Telegram", granted = p("READ_CALL_LOG")))
        val ev = SnapshotDiff.diff(old, new, now).single()
        assertEquals("Telegram was given access to your call log", ev.title)
        assertEquals(Severity.NOTICE, ev.severity)
    }

    @Test fun permissionsRemovedGrouped() {
        val removed = p("READ_SMS", "RECEIVE_SMS", "READ_CONTACTS", "RECORD_AUDIO", "CAMERA", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION")
        val old = mapOf("m" to app("m", "LenderApp", granted = removed))
        val new = mapOf("m" to app("m", "LenderApp"))
        val ev = SnapshotDiff.diff(old, new, now).single()
        assertEquals("LenderApp lost 7 permissions — SMS, contacts, mic, camera…", ev.title)
        assertEquals(Severity.NORMAL, ev.severity)
    }

    @Test fun untrackedPermissionIgnored() {
        val old = mapOf("x" to app("x"))
        val new = mapOf("x" to app("x", granted = p("POST_NOTIFICATIONS")))
        assertTrue(SnapshotDiff.diff(old, new, now).isEmpty())
    }

    @Test fun accessibilityOnIsAlert() {
        val old = mapOf("x" to app("x", "Xapp"))
        val new = mapOf("x" to app("x", "Xapp", special = setOf("accessibility")))
        val ev = SnapshotDiff.diff(old, new, now).single()
        assertEquals(Severity.ALERT, ev.severity)
        assertEquals("Xapp was given control of your screen (Accessibility)", ev.title)
    }

    private val sys = { pkg: String -> pkg.startsWith("com.samsung") }

    @Test fun systemAppPermissionGrantIsLoggedButNotNotified() {
        val old = mapOf("com.samsung.x" to app("com.samsung.x", "Samsung X"))
        val new = mapOf("com.samsung.x" to app("com.samsung.x", "Samsung X", granted = p("CAMERA")))
        val ev = SnapshotDiff.diff(old, new, now, sys).single()
        assertEquals(Severity.NORMAL, ev.severity)
        assertTrue(ev.details.contains("built-in system app"))
    }

    @Test fun systemAppSpecialAccessIsLoggedButNotNotified() {
        val old = mapOf("com.samsung.x" to app("com.samsung.x", "Samsung X"))
        val new = mapOf("com.samsung.x" to app("com.samsung.x", "Samsung X", special = setOf("accessibility")))
        assertEquals(Severity.NORMAL, SnapshotDiff.diff(old, new, now, sys).single().severity)
    }

    @Test fun userAppGrantStillNotifiesWhenSystemCheckGiven() {
        val old = mapOf("t" to app("t", "Telegram"))
        val new = mapOf("t" to app("t", "Telegram", granted = p("CAMERA")))
        assertEquals(Severity.NOTICE, SnapshotDiff.diff(old, new, now, sys).single().severity)
    }
}

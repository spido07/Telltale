package app.veyl.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCheckTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val good = DeviceFacts(screenLock = true, securityPatch = "2026-11-01", developerOptions = false, usbDebugging = false)
    private fun app(pkg: String, vararg special: String) = AppSnapshot(pkg, pkg.uppercase(), null, 1, null, emptySet(), special.toSet())
    private fun run(f: DeviceFacts = good, apps: List<AppSnapshot> = emptyList(), sys: Set<String> = emptySet()) =
        DeviceCheck.run(f, apps, today) { it in sys }

    private fun DeviceReport.status(id: CheckId) = items.first { it.id == id }.status

    @Test fun aWellSetUpPhoneScoresFull() {
        val r = run()
        assertEquals(100, r.score)
        assertTrue(r.items.all { it.status == CheckStatus.OK })
    }

    @Test fun noScreenLockIsARisk() {
        val r = run(good.copy(screenLock = false))
        assertEquals(CheckStatus.RISK, r.status(CheckId.SCREEN_LOCK))
        assertEquals(30, r.score) // capped: nothing else makes up for an open phone
    }

    @Test fun securityUpdateAgeIsGraded() {
        assertEquals(CheckStatus.OK, run(good.copy(securityPatch = "2026-10-01")).status(CheckId.SECURITY_UPDATE))
        assertEquals(CheckStatus.WARN, run(good.copy(securityPatch = "2026-07-01")).status(CheckId.SECURITY_UPDATE))
        assertEquals(CheckStatus.RISK, run(good.copy(securityPatch = "2025-12-01")).status(CheckId.SECURITY_UPDATE))
    }

    @Test fun unreadablePatchDateIsNotPunished() {
        assertEquals(CheckStatus.OK, run(good.copy(securityPatch = "")).status(CheckId.SECURITY_UPDATE))
    }

    @Test fun developerOptionsAndUsbDebuggingAreWarnings() {
        val r = run(good.copy(developerOptions = true, usbDebugging = true))
        // Developer options alone cost nothing; the debugging switches inside them do.
        assertEquals(CheckStatus.OK, r.status(CheckId.DEVELOPER_OPTIONS))
        assertEquals(CheckStatus.WARN, r.status(CheckId.USB_DEBUGGING))
        assertEquals(92, r.score)
    }

    @Test fun powerfulAccessByUserAppsIsListedSystemAppsIgnored() {
        val r = run(apps = listOf(app("x", "accessibility"), app("sys", "accessibility"), app("y", "device_admin"),
            app("z", "notification_listener"), app("w", "install_unknown")), sys = setOf("sys"))
        val acc = r.items.first { it.id == CheckId.ACCESSIBILITY }
        assertEquals(CheckStatus.WARN, acc.status)
        assertEquals(listOf("x"), acc.apps)
        assertEquals(listOf("y"), r.items.first { it.id == CheckId.DEVICE_ADMIN }.apps)
        assertEquals(listOf("z"), r.items.first { it.id == CheckId.NOTIFICATION_ACCESS }.apps)
        assertEquals(listOf("w"), r.items.first { it.id == CheckId.UNKNOWN_APPS }.apps)
    }

    @Test fun scoreNeverGoesBelowZeroAndRisksSortFirst() {
        val many = (1..20).map { app("a$it", "accessibility", "device_admin", "notification_listener", "install_unknown") }
        val r = run(good.copy(screenLock = false, securityPatch = "2024-01-01", developerOptions = true, usbDebugging = true), many)
        assertTrue(r.score >= 0)
        assertEquals(CheckStatus.RISK, r.items.first().status)
        assertEquals(CheckStatus.OK, run().items.last().status)
    }

    @Test fun fixCountIsTheNumberOfItemsNotOk() {
        assertEquals(2, run(good.copy(screenLock = false, usbDebugging = true)).toFix)
    }
}

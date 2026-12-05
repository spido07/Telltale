package app.veyl.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCheckStrictTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val good = DeviceFacts(screenLock = true, securityPatch = "2026-11-01", developerOptions = false, usbDebugging = false)
    private fun app(pkg: String, vararg special: String) = AppSnapshot(pkg, pkg.uppercase(), null, 1, null, emptySet(), special.toSet())
    private fun run(f: DeviceFacts = good, apps: List<AppSnapshot> = emptyList(), sys: Set<String> = emptySet()) =
        DeviceCheck.run(f, apps, today) { it in sys }
    private fun DeviceReport.item(id: CheckId) = items.first { it.id == id }

    @Test fun cleanPhoneIsStrong() {
        val r = run()
        assertEquals(100, r.score); assertEquals("Strong", r.grade)
        assertTrue(r.items.all { it.status == CheckStatus.OK })
    }

    @Test fun wirelessDebuggingIsARisk() {
        assertEquals(CheckStatus.RISK, run(good.copy(wirelessDebugging = true)).item(CheckId.WIRELESS_DEBUGGING).status)
    }

    @Test fun rootedOrUnlockedCapsAt40() {
        val r = run(good.copy(rooted = true))
        assertEquals(CheckStatus.RISK, r.item(CheckId.ROOT).status)
        assertEquals(40, r.score); assertEquals("Weak", r.grade)
        assertEquals(40, run(good.copy(bootUnlocked = true)).score)
    }

    @Test fun userCertificatesCapAt50() {
        val r = run(good.copy(userCaCerts = 2))
        assertEquals(CheckStatus.RISK, r.item(CheckId.USER_CERTS).status)
        assertTrue(r.item(CheckId.USER_CERTS).title.contains("2"))
        assertEquals(50, r.score)
    }

    @Test fun oldSecurityUpdateCapsAt60() {
        assertEquals(60, run(good.copy(securityPatch = "2026-01-01")).score)
    }

    @Test fun thirdPartyKeyboardIsNamed() {
        val r = run(good.copy(keyboard = "com.kb", keyboardLabel = "Fancy Keys", keyboardSystem = false))
        val k = r.item(CheckId.KEYBOARD)
        assertEquals(CheckStatus.WARN, k.status); assertTrue(k.title.contains("Fancy Keys")); assertEquals(listOf("com.kb"), k.apps)
        assertEquals(CheckStatus.OK, run(good.copy(keyboard = "com.samsung.kb", keyboardLabel = "Samsung Keyboard", keyboardSystem = true)).item(CheckId.KEYBOARD).status)
    }

    @Test fun lockScreenContentAndLongTimeoutWarn() {
        assertEquals(CheckStatus.WARN, run(good.copy(lockScreenContent = true)).item(CheckId.LOCK_SCREEN_CONTENT).status)
        assertEquals(CheckStatus.WARN, run(good.copy(screenTimeoutMs = 10 * 60_000L)).item(CheckId.SCREEN_TIMEOUT).status)
        assertEquals(CheckStatus.OK, run(good.copy(screenTimeoutMs = 60_000L)).item(CheckId.SCREEN_TIMEOUT).status)
    }

    @Test fun overlayAllFilesAndUsageAccessListUserApps() {
        val r = run(apps = listOf(app("o", "overlay"), app("f", "all_files"), app("u", "usage_access"), app("app.veyl", "usage_access"), app("s", "overlay")),
            sys = setOf("s"))
        assertEquals(listOf("o"), r.item(CheckId.OVERLAY).apps)
        assertEquals(listOf("f"), r.item(CheckId.ALL_FILES).apps)
        assertEquals(listOf("u"), r.item(CheckId.USAGE_ACCESS).apps) // Veyl itself is not counted
        assertEquals(CheckStatus.WARN, r.item(CheckId.OVERLAY).status)
    }

    @Test fun vpnAndPrivateDnsAreInformationOnly() {
        val r = run(good.copy(vpnActive = true, privateDns = false))
        assertEquals(CheckStatus.OK, r.item(CheckId.VPN).status)
        assertEquals(CheckStatus.OK, r.item(CheckId.PRIVATE_DNS).status)
        assertEquals(100, r.score)
    }

    @Test fun gradeBandsAndReasonNameTheWorstProblem() {
        val fair = run(good.copy(usbDebugging = true, lockScreenContent = true, screenTimeoutMs = 600_000L))
        assertEquals(76, fair.score); assertEquals("Fair", fair.grade)
        val weak = run(good.copy(screenLock = false))
        assertEquals("No screen lock", weak.reason)
        assertEquals("Everything checked looks good", run().reason)
    }

    @Test fun everyProblemSaysWhatSomeoneCouldDo() {
        val r = run(good.copy(screenLock = false, wirelessDebugging = true, rooted = true, userCaCerts = 1, lockScreenContent = true))
        assertTrue(r.items.filter { it.status != CheckStatus.OK }.all { it.risk.isNotBlank() })
    }
}

package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthCheckTest {
    private val gb = 1L shl 30
    private val fine = HealthFacts(storageFree = 100 * gb, storageTotal = 256 * gb, ramFree = 3 * gb, ramTotal = 8 * gb, lowMemory = false)

    @Test fun healthyPhoneShowsNothing() {
        assertTrue(DeviceCheck.health(fine).isEmpty())
    }

    @Test fun storageUnderTenPercentIsAWarning() {
        val i = DeviceCheck.health(fine.copy(storageFree = 20 * gb)).single()
        assertEquals(CheckId.STORAGE, i.id)
        assertEquals(CheckStatus.WARN, i.status)
    }

    @Test fun storageNearlyFullIsARisk() {
        assertEquals(CheckStatus.RISK, DeviceCheck.health(fine.copy(storageFree = gb / 2)).single().status)
    }

    @Test fun lowMemoryIsAWarning() {
        assertEquals(CheckId.MEMORY, DeviceCheck.health(fine.copy(lowMemory = true)).single().id)
        assertEquals(CheckId.MEMORY, DeviceCheck.health(fine.copy(ramFree = gb / 2)).single().id)
    }

    @Test fun healthDoesNotTouchTheSecurityScore() {
        val r = DeviceCheck.run(DeviceFacts(true, "2026-11-01", false, false), emptyList(), java.time.LocalDate.of(2026, 12, 4)) { false }
        assertEquals(100, r.score)
        assertTrue(r.items.none { it.id == CheckId.STORAGE || it.id == CheckId.MEMORY })
    }
}

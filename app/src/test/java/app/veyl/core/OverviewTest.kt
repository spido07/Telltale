package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewTest {
    @Test fun noAlertsIsGreen() {
        val o = Overview.build(0)
        assertEquals(listOf(OverviewKind.ALERTS), o.map { it.kind })
        assertEquals(CheckStatus.OK, o.single().status)
    }

    @Test fun alertsAreRed() {
        val l = Overview.build(alertsToday = 2).single()
        assertEquals(CheckStatus.RISK, l.status)
        assertEquals("2 alerts today", l.text)
    }

    // Unused apps moved to their own tab in Apps; the day's review no longer counts them.
    @Test fun noAppsLine() = assertEquals(listOf("ALERTS"), OverviewKind.entries.map { it.name })
}

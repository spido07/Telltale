package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewTest {
    private val cool = BatterySample(0, 80, false, 31.0)
    private fun build(alerts: Int = 0, toFix: Int = 0, review: Int = 0, issues: List<CheckItem> = emptyList(), b: BatterySample? = cool, health: Int? = 95) =
        Overview.build(alerts, toFix, review, issues, b, health)
    private fun List<OverviewLine>.of(k: OverviewKind) = first { it.kind == k }

    @Test fun allGoodIsAllGreen() {
        val o = build()
        assertEquals(listOf(OverviewKind.ALERTS, OverviewKind.SECURITY, OverviewKind.APPS, OverviewKind.BATTERY), o.map { it.kind })
        assertTrue(o.all { it.status == CheckStatus.OK })
    }

    @Test fun alertsAreRed() {
        val l = build(alerts = 2).of(OverviewKind.ALERTS)
        assertEquals(CheckStatus.RISK, l.status)
        assertEquals("2 alerts today", l.text)
    }

    @Test fun securityAndAppsToReviewAreAmber() {
        assertEquals("4 security settings to fix", build(toFix = 4).of(OverviewKind.SECURITY).text)
        assertEquals(CheckStatus.WARN, build(review = 17).of(OverviewKind.APPS).status)
    }

    @Test fun batteryProblemsShowTheWorst() {
        assertEquals(CheckStatus.RISK, build(b = cool.copy(tempC = 46.0)).of(OverviewKind.BATTERY).status)
        assertEquals(CheckStatus.WARN, build(b = cool.copy(tempC = 41.0)).of(OverviewKind.BATTERY).status)
        assertEquals(CheckStatus.WARN, build(b = cool.copy(level = 12)).of(OverviewKind.BATTERY).status)
        assertEquals(CheckStatus.OK, build(b = cool.copy(level = 12, plugged = true)).of(OverviewKind.BATTERY).status)
        assertEquals(CheckStatus.WARN, build(health = 76).of(OverviewKind.BATTERY).status)
    }

    @Test fun storageLineOnlyWhenThereIsAProblem() {
        assertTrue(build().none { it.kind == OverviewKind.PHONE })
        val issue = CheckItem(CheckId.STORAGE, CheckStatus.RISK, "Storage is almost full", "")
        assertEquals("Storage is almost full", build(issues = listOf(issue)).of(OverviewKind.PHONE).text)
    }
}

class OverviewTileTest {
    @org.junit.Test fun tilesCarryABigValueAndAShortLabel() {
        val o = Overview.build(2, 4, 17, emptyList(), BatterySample(0, 100, true, 33.0), 95)
        org.junit.Assert.assertEquals("2" to "alerts today", o[0].value to o[0].label)
        org.junit.Assert.assertEquals("4" to "to fix", o[1].value to o[1].label)
        org.junit.Assert.assertEquals("17" to "apps to review", o[2].value to o[2].label)
        org.junit.Assert.assertEquals("100%" to "charging · 33 °C", o[3].value to o[3].label)
        val calm = Overview.build(0, 0, 0, emptyList(), null, null)
        org.junit.Assert.assertEquals(listOf("0", "✓", "✓"), calm.map { it.value })
    }
}

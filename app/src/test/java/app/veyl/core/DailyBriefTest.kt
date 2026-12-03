package app.veyl.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBriefTest {
    private val now = 1_796_300_000_000L
    private fun ev(sev: Severity, kind: String, pkg: String?, title: String, t: Long = now - 60_000) =
        Event(t, sev, kind, pkg, title, "", "$kind:$pkg:$title:$t")
    private val labels = mapOf("ig" to "Instagram", "wa" to "WhatsApp", "tg" to "Telegram")
    private fun brief(events: List<Event>, battery: BatterySample? = BatterySample(now, 70, false, 31.0), chargeBy: Long? = null) =
        DailyBrief.build(events, battery, chargeBy, { labels[it] ?: it }, { "9:40 pm" })

    @Test fun quietDaySaysSo() {
        val b = brief(listOf(ev(Severity.NORMAL, "access", "ig", "Instagram used your camera while you were using it")))
        assertEquals("No app touched your private data in the background today.", b.first())
    }

    @Test fun alertsNameTheAppBehindMostOfThem() {
        val b = brief(listOf(
            ev(Severity.ALERT, "access", "ig", "Instagram used your microphone in the background"),
            ev(Severity.ALERT, "access", "ig", "Instagram used your camera in the background", now - 120_000),
            ev(Severity.ALERT, "access", "wa", "WhatsApp read your contacts in the background")))
        assertEquals("3 alerts today. Instagram caused 2 of them (microphone, camera).", b.first())
    }

    @Test fun singleAlertIsWordedNaturally() {
        val b = brief(listOf(ev(Severity.ALERT, "access", "tg", "Telegram used your location in the background")))
        assertEquals("1 alert today, from Telegram (location).", b.first())
    }

    @Test fun appAndPermissionChangesAreCounted() {
        val b = brief(listOf(ev(Severity.NOTICE, "install", "x", "X installed"), ev(Severity.NOTICE, "grant", "x", "X got camera"),
            ev(Severity.NOTICE, "grant", "y", "Y got location")))
        assertTrue(b.contains("1 app installed or updated and 2 permission changes."))
    }

    @Test fun unusualBatteryUseComesBeforeTheChargeEstimate() {
        val b = brief(listOf(ev(Severity.NOTICE, "unusual_use", "wa", "WhatsApp used unusually much battery")), chargeBy = now + 3_600_000)
        assertEquals("WhatsApp used unusually much battery this hour.", b.last())
    }

    @Test fun hotBatteryIsMentioned() {
        val b = brief(emptyList(), battery = BatterySample(now, 50, true, 41.4))
        assertEquals("The battery is hot (41 °C). Let it cool before heavy use.", b.last())
    }

    @Test fun chargeByEstimateWhenNothingElseIsUrgent() {
        assertEquals("At your usual pace, charge by 9:40 pm.", brief(emptyList(), chargeBy = now + 3_600_000).last())
    }

    @Test fun neverMoreThanThreeSentences() {
        val many = (1..5).map { ev(Severity.ALERT, "access", "ig", "Instagram used your camera in the background", now - it * 60_000L) } +
            ev(Severity.NOTICE, "install", "x", "X installed") + ev(Severity.NOTICE, "unusual_use", "wa", "WhatsApp used unusually much battery")
        assertTrue(brief(many, chargeBy = now + 1).size <= 3)
    }
}

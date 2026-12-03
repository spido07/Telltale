package app.veyl.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {
    @Test fun oneSoundForManyAlerts() {
        var plays = 0
        val sound = SoundGate(play = { plays++ })
        sound.onCheck(alerts = 5, respectSilent = false, ringerSilentOrDnd = false)
        assertEquals(1, plays)
    }

    @Test fun respectSilentStillVibrates() {
        var plays = 0; var buzzes = 0
        SoundGate(play = { plays++ }, buzz = { buzzes++ }).onCheck(alerts = 2, respectSilent = true, ringerSilentOrDnd = true)
        assertEquals(0, plays)
        assertEquals(1, buzzes)
    }

    @Test fun soundIncludesVibration() {
        var plays = 0; var buzzes = 0
        SoundGate(play = { plays++ }, buzz = { buzzes++ }).onCheck(alerts = 1, respectSilent = false, ringerSilentOrDnd = true)
        assertEquals(1, plays)
        assertEquals(1, buzzes)
    }

    @Test fun warningSoundKeys() {
        assertEquals(WarningSound.PULSE, WarningSound.fromKey("nope"))
        assertEquals(WarningSound.SIREN, WarningSound.fromKey("siren"))
        assertEquals(WarningSound.entries.size, WarningSound.entries.map { it.key }.toSet().size)
        assertTrue(WarningSound.entries.size >= 5)
    }

    @Test fun heroSaysCannotReadWhenReadErrorToday() {
        assertEquals(HeroState.CANT_READ, HeroState.of(alertsToday = 0, accessHistoryOn = true, readErrorToday = true))
        assertEquals(HeroState.ALERTS, HeroState.of(alertsToday = 2, accessHistoryOn = true, readErrorToday = true))
        assertEquals(HeroState.BASIC, HeroState.of(0, accessHistoryOn = false, readErrorToday = false))
        assertEquals(HeroState.ALERTS, HeroState.of(1, accessHistoryOn = false, readErrorToday = false))
        assertEquals(HeroState.CLEAR, HeroState.of(0, accessHistoryOn = true, readErrorToday = false))
    }

    @Test fun noSoundWithoutAlerts() = assertFalse(AlertPolicy.shouldPlaySound(0, false, false))
    @Test fun respectSilentBlocks() = assertFalse(AlertPolicy.shouldPlaySound(1, true, true))
    @Test fun respectSilentAllowsWhenRingerOn() = assertTrue(AlertPolicy.shouldPlaySound(1, true, false))
    @Test fun alwaysPlayIgnoresSilent() = assertTrue(AlertPolicy.shouldPlaySound(1, false, true))

    @Test fun heatNoticeAbove42() {
        assertTrue(AlertPolicy.heatNotice(42.1, notifiedInLastHour = false))
        assertFalse(AlertPolicy.heatNotice(42.0, notifiedInLastHour = false))
        assertFalse(AlertPolicy.heatNotice(45.0, notifiedInLastHour = true))
    }

    @Test fun unplugAt81WhilePlugged() {
        assertTrue(AlertPolicy.unplugNotice(81, plugged = true, notifiedThisCharge = false))
        assertFalse(AlertPolicy.unplugNotice(80, plugged = true, notifiedThisCharge = false))
        assertFalse(AlertPolicy.unplugNotice(95, plugged = false, notifiedThisCharge = false))
        assertFalse(AlertPolicy.unplugNotice(90, plugged = true, notifiedThisCharge = true))
    }
}

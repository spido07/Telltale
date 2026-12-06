package app.veyl.alert

/** Pure decisions about when Veyl makes noise. */
object AlertPolicy {
    fun shouldPlaySound(alerts: Int, respectSilent: Boolean, ringerSilentOrDnd: Boolean): Boolean =
        alerts > 0 && !(respectSilent && ringerSilentOrDnd)
}

/**
 * One warning per check, however many alerts it found. The vibration always comes with an alert;
 * "Respect silent mode" only suppresses the sound (spec: "vibrate + notification only").
 */
class SoundGate(private val play: () -> Unit, private val buzz: () -> Unit = {}) {
    fun onCheck(alerts: Int, respectSilent: Boolean, ringerSilentOrDnd: Boolean): Boolean {
        if (alerts <= 0) return false
        val sound = AlertPolicy.shouldPlaySound(alerts, respectSilent, ringerSilentOrDnd)
        if (sound) play()
        buzz()
        return sound
    }
}

/** The warning tones bundled in res/raw as veyl_<key>.wav. */
enum class WarningSound(val key: String, val label: String) {
    PULSE("pulse", "Pulse"), CHIME("chime", "Chime"), RADAR("radar", "Radar"), SIREN("siren", "Siren"), BEACON("beacon", "Beacon");

    companion object {
        fun fromKey(key: String?): WarningSound = entries.firstOrNull { it.key == key } ?: PULSE
    }
}

/** What the Timeline hero card says. */
enum class HeroState {
    ALERTS, CANT_READ, BASIC, CLEAR;

    companion object {
        fun of(alertsToday: Int, accessHistoryOn: Boolean, readErrorToday: Boolean): HeroState = when {
            alertsToday > 0 -> ALERTS
            !accessHistoryOn -> BASIC
            readErrorToday -> CANT_READ
            else -> CLEAR
        }
    }
}

package app.veyl.alert

/** Pure decisions about when Veyl makes noise or posts battery notices. */
object AlertPolicy {
    const val HEAT_LIMIT_C = 42.0

    fun shouldPlaySound(alerts: Int, respectSilent: Boolean, ringerSilentOrDnd: Boolean): Boolean =
        alerts > 0 && !(respectSilent && ringerSilentOrDnd)

    fun heatNotice(tempC: Double, notifiedInLastHour: Boolean): Boolean = tempC > HEAT_LIMIT_C && !notifiedInLastHour

    /** Level rising past 80 % while plugged means Battery protection is off. */
    fun unplugNotice(level: Int, plugged: Boolean, notifiedThisCharge: Boolean): Boolean =
        plugged && level >= 81 && !notifiedThisCharge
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
    ALERTS, CANT_READ, SETUP_NEEDED, CLEAR;

    companion object {
        fun of(alertsToday: Int, accessHistoryOn: Boolean, readErrorToday: Boolean): HeroState = when {
            alertsToday > 0 -> ALERTS
            !accessHistoryOn -> SETUP_NEEDED
            readErrorToday -> CANT_READ
            else -> CLEAR
        }
    }
}

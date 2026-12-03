package app.veyl.core

/** Which app used the camera or microphone, as far as Android lets an ordinary app tell. */
sealed class Who {
    data class OnScreen(val pkg: String) : Who()
    data class Background(val pkg: String) : Who()
    data class OneOf(val pkgs: List<String>) : Who()
    data object Unknown : Who()
}

/**
 * Camera and microphone use is reported by Android without the app's name. Since Android 11 an app can only use
 * them from the background while it runs a foreground service, so the user of the sensor is either the app on
 * screen or one of the apps running such a service. Several candidates are all named: never a guess shown as fact.
 */
object SensorWho {
    fun attribute(
        foreground: String?, screenOn: Boolean, fgServices: Set<String>, self: String,
        ignore: Set<String>, hasPermission: (String) -> Boolean,
    ): Who {
        if (screenOn && foreground != null && foreground != self && foreground !in ignore && hasPermission(foreground))
            return Who.OnScreen(foreground)
        val c = fgServices.filter { it != self && hasPermission(it) }.sorted()
        return when (c.size) {
            0 -> Who.Unknown
            1 -> Who.Background(c[0])
            else -> Who.OneOf(c)
        }
    }

    /** [sensor] is CAMERA or MIC. Use by the app on screen is recorded; any other use is an alert. */
    fun event(sensor: String, who: Who, time: Long, label: (String) -> String): Event {
        val noun = if (sensor == "MIC") "microphone" else "camera"
        val cap = noun.replaceFirstChar(Char::uppercase)
        val pkg = when (who) { is Who.OnScreen -> who.pkg; is Who.Background -> who.pkg; else -> null }
        val title = when (who) {
            is Who.OnScreen -> "${label(who.pkg)} used the $noun while you were using it"
            is Who.Background -> "${label(who.pkg)} used the $noun in the background"
            is Who.OneOf -> "$cap used in the background by one of: ${who.pkgs.joinToString { label(it) }}"
            Who.Unknown -> "An app used the $noun; Android did not say which"
        }
        val details = when (who) {
            is Who.OnScreen -> "It was the app on your screen at that moment."
            is Who.Background -> "Your screen was off or showed another app, and it was the only app able to use the $noun right then."
            is Who.OneOf -> "These apps were running in the background with $noun permission; Android does not say which one it was."
            Who.Unknown -> "Turn on Usage access for Veyl so it can tell which app was on screen or running."
        }
        val sev = if (who is Who.OnScreen) Severity.NORMAL else Severity.ALERT
        return Event(time, sev, "sensor", pkg, title, details, "sensor:$sensor:${pkg ?: "?"}:${time / 60_000}")
    }
}

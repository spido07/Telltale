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
}

package app.veyl.core

/** Which app used the camera or microphone, as far as Android lets an ordinary app tell. */
sealed class Who {
    data class OnScreen(val pkg: String) : Who()
    data class Background(val pkg: String) : Who()
    data class OneOf(val pkgs: List<String>) : Who()
    /** Part of the phone itself, by ruling out every app; [pkg] is the likely feature, null when this phone has no known one. */
    data class BuiltIn(val pkg: String?) : Who()
    data object Unknown : Who()
}

/**
 * Camera and microphone use is reported by Android without the app's name. Since Android 11 an app can only use
 * them from the background while it runs a foreground service, so the user of the sensor is either the app on
 * screen or one of the apps running such a service. Several candidates are all named: never a guess shown as fact.
 * When no app fits, it was the phone's own software, which is exempt from that rule. That only holds when Usage access
 * lets Veyl see the apps ([usageAccess]). [builtIn]: a feature of this phone that fits this use, like Samsung's Smart stay.
 */
object SensorWho {
    fun attribute(
        foreground: String?, screenOn: Boolean, fgServices: Set<String>, self: String,
        ignore: Set<String>, builtIn: String? = null, usageAccess: Boolean = false, hasPermission: (String) -> Boolean,
    ): Who {
        if (screenOn && foreground != null && foreground != self && foreground !in ignore && hasPermission(foreground))
            return Who.OnScreen(foreground)
        val c = fgServices.filter { it != self && hasPermission(it) }
        if (c.isEmpty()) return if (usageAccess) Who.BuiltIn(builtIn) else Who.Unknown
        val all = (c + listOfNotNull(builtIn)).distinct().sorted()
        return if (all.size == 1) Who.Background(all[0]) else Who.OneOf(all)
    }
}

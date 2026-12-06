package app.veyl.core

import java.time.LocalDate

/** What the background check remembers about the phone between runs. */
data class SecurityState(val screenLock: Boolean, val developerOptions: Boolean, val usbDebugging: Boolean, val patch: String, val adbWifi: Boolean = false) {
    /** Packed into one number so it fits the event store's key/value table. Bits 3-5 held the heat level in 2.0 and stay unused; bit 6 is wireless debugging. */
    fun encode(): Long {
        val day = runCatching { LocalDate.parse(patch).toEpochDay() + 1 }.getOrDefault(0L)
        return (if (screenLock) 1L else 0) or (if (developerOptions) 2L else 0) or (if (usbDebugging) 4L else 0) or (if (adbWifi) 64L else 0) or (day shl 8)
    }

    companion object {
        fun decode(v: Long?): SecurityState? {
            if (v == null || v < 0) return null
            val day = v shr 8
            return SecurityState(v and 1L != 0L, v and 2L != 0L, v and 4L != 0L,
                if (day == 0L) "" else LocalDate.ofEpochDay(day - 1).toString(), v and 64L != 0L)
        }
    }
}

/** Turns a change in phone-wide security settings into timeline events. The first look sets the baseline and reports nothing. */
object SecurityWatch {
    fun diff(old: SecurityState?, new: SecurityState, now: Long): List<Event> {
        if (old == null) return emptyList()
        val out = ArrayList<Event>()
        fun add(sev: Severity, kind: String, id: String, title: String, details: String) =
            out.add(Event(now, sev, kind, null, title, details, "$kind:$id:$now"))

        if (old.screenLock && !new.screenLock) add(Severity.ALERT, "security", "lock_off", "Screen lock was turned off",
            "Anyone who picks up your phone can now open it. If you didn't do this, set a PIN or fingerprint again.")
        if (!old.screenLock && new.screenLock) add(Severity.NORMAL, "security", "lock_on", "Screen lock was turned on", "Your phone needs a PIN, pattern or fingerprint again.")
        if (!old.usbDebugging && new.usbDebugging) add(Severity.ALERT, "security", "usb_on", "USB debugging was turned on",
            "A computer plugged into your phone can now install apps, read data and see your screen. If you didn't do this, turn it off in Developer options.")
        if (!old.adbWifi && new.adbWifi) add(Severity.ALERT, "security", "wifi_debug_on", "Wireless debugging was turned on",
            "A computer on the same Wi-Fi can now control your phone and see its screen. If you didn't do this, turn it off in Developer options.")
        if (old.adbWifi && !new.adbWifi) add(Severity.NORMAL, "security", "wifi_debug_off", "Wireless debugging was turned off", "Computers can no longer control your phone over Wi-Fi.")
        if (old.usbDebugging && !new.usbDebugging) add(Severity.NORMAL, "security", "usb_off", "USB debugging was turned off", "Computers can no longer control your phone over USB.")
        if (!old.developerOptions && new.developerOptions) add(Severity.NOTICE, "security", "dev_on", "Developer options were turned on",
            "These settings are meant for app makers. Turn them off if you don't need them.")
        if (old.developerOptions && !new.developerOptions) add(Severity.NORMAL, "security", "dev_off", "Developer options were turned off", "Advanced developer settings are hidden again.")
        if (new.patch.isNotEmpty() && old.patch.isNotEmpty() && new.patch > old.patch) add(Severity.NORMAL, "security", "patch_${new.patch}",
            "Security update installed", "Your phone now has the ${new.patch} security update.")
        return out
    }
}

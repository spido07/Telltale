package app.veyl.alert

import app.veyl.core.Event

/** What a notification can be about; each one has its own switch in Settings › Notifications. */
enum class NotifyCategory(val label: String, val description: String) {
    PHOTOS("Photos & videos", "An app read your gallery in the background"),
    CAMERA("Camera", "An app used the camera in the background"),
    MIC("Microphone", "An app used the microphone in the background"),
    SMS("SMS messages", "An app read your SMS in the background"),
    CALL_LOG("Call log", "An app read your call history in the background"),
    CONTACTS("Contacts", "An app read your contacts in the background"),
    LOCATION("Location", "An app used your location in the background"),
    CLIPBOARD("Clipboard", "An app read your clipboard in the background"),
    NEW_APP("Apps from outside the stores", "An app was installed from outside Play Store / Galaxy Store"),
    SPECIAL_ACCESS("Powerful access", "Accessibility, device admin, notification access or installing other apps"),
    HEAT("Battery too hot", "Battery passes 42 °C"),
    UNPLUG("Unplug reminder", "Charging passes 80% while Battery protection is off"),
}

/** The user's notification choices. Defaults: important privacy alerts only. */
data class NotifyPrefs(
    val enabled: Set<NotifyCategory> = NotifyCategory.entries.toSet() - setOf(NotifyCategory.LOCATION, NotifyCategory.CLIPBOARD, NotifyCategory.UNPLUG),
    val mutedApps: Set<String> = emptySet(),
    val quietEnabled: Boolean = false,
    val quietStart: Int = 23 * 60, // minutes after midnight
    val quietEnd: Int = 7 * 60,
)

data class NotifyDecision(val notify: List<Event>, val sound: Boolean, val newlyNotified: Set<String>)

object NotifyFilter {
    fun categoryOf(e: Event): NotifyCategory? = when (e.kind) {
        "access" -> when (e.key.split(':').getOrNull(2)) {
            "PHOTOS", "VIDEOS" -> NotifyCategory.PHOTOS
            "CAMERA" -> NotifyCategory.CAMERA
            "MIC" -> NotifyCategory.MIC
            "SMS" -> NotifyCategory.SMS
            "CALL_LOG" -> NotifyCategory.CALL_LOG
            "CONTACTS" -> NotifyCategory.CONTACTS
            "LOCATION" -> NotifyCategory.LOCATION
            "CLIPBOARD" -> NotifyCategory.CLIPBOARD
            else -> null
        }
        "special_on" -> NotifyCategory.SPECIAL_ACCESS
        "install" -> NotifyCategory.NEW_APP
        else -> null
    }

    /**
     * Picks which fresh alerts become a notification: category switched on, app not muted, and not
     * already notified today for the same app and category. Quiet hours keep the notification but drop the sound.
     */
    fun select(fresh: List<Event>, prefs: NotifyPrefs, notifiedToday: Set<String>, minuteOfDay: Int): NotifyDecision {
        val seen = notifiedToday.toMutableSet()
        val added = LinkedHashSet<String>()
        val out = fresh.filter { e ->
            val cat = categoryOf(e) ?: return@filter false
            val pkg = e.pkg ?: return@filter false
            if (cat !in prefs.enabled || pkg in prefs.mutedApps) return@filter false
            val k = "$pkg:${cat.name}"
            if (!seen.add(k)) return@filter false
            added += k
            true
        }
        return NotifyDecision(out, out.isNotEmpty() && !inQuietHours(prefs, minuteOfDay), added)
    }

    fun inQuietHours(p: NotifyPrefs, minute: Int): Boolean {
        if (!p.quietEnabled || p.quietStart == p.quietEnd) return false
        return if (p.quietStart < p.quietEnd) minute in p.quietStart until p.quietEnd
        else minute >= p.quietStart || minute < p.quietEnd // wraps midnight
    }
}

/** Keeps the backup trigger from doubling up with the scheduled job. */
object CheckGate {
    const val MIN_GAP_MS = 10 * 60_000L
    fun shouldRun(lastCheck: Long?, now: Long, force: Boolean): Boolean =
        force || lastCheck == null || now - lastCheck >= MIN_GAP_MS
}

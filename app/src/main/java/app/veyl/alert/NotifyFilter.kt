package app.veyl.alert

import app.veyl.core.Event
import app.veyl.core.Severity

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
    PERMISSION("New permissions", "An app you installed was given camera, microphone, location, SMS or another sensitive permission"),
    NEW_APP("Apps from outside the stores", "An app was installed from outside your phone's app stores"),
    SPECIAL_ACCESS("Powerful access", "Accessibility, device admin, notification access or installing other apps"),
    SCREEN("Screen recording & sharing", "An app recorded or shared your screen, your screen was shown on another display, or USB or wireless debugging was turned on"),
}

/** The user's notification choices. Defaults: important privacy alerts only. */
data class NotifyPrefs(
    val enabled: Set<NotifyCategory> = NotifyCategory.entries.toSet() - setOf(NotifyCategory.CLIPBOARD),
    val mutedApps: Set<String> = emptySet(),
    val quietEnabled: Boolean = false,
    val quietStart: Int = 23 * 60, // minutes after midnight
    val quietEnd: Int = 7 * 60,
    /** Expected use, as "pkg:CATEGORY": what the user marked expected, and default-expected entries the user took out. */
    val expectedAdded: Set<String> = emptySet(),
    val expectedRemoved: Set<String> = emptySet(),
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
        "sensor" -> if (e.severity != Severity.ALERT) null else when (e.key.split(':').getOrNull(1)) {
            "CAMERA" -> NotifyCategory.CAMERA
            "MIC" -> NotifyCategory.MIC
            else -> null
        }
        "special_on" -> NotifyCategory.SPECIAL_ACCESS
        // A built-in recorder or casting app is only logged (Normal); an installed app capturing the screen alerts.
        "screen" -> if (e.severity == Severity.ALERT) NotifyCategory.SCREEN else null
        // Debugging lets a computer see and control the screen (screen mirroring tools work this way).
        "security" -> if (e.key.startsWith("security:usb_on:") || e.key.startsWith("security:wifi_debug_on:")) NotifyCategory.SCREEN else null
        "grant" -> NotifyCategory.PERMISSION
        "install" -> NotifyCategory.NEW_APP
        else -> null
    }

    /**
     * Picks which fresh alerts become a notification: category switched on, app not muted, and not
     * already notified today for the same app and category. Quiet hours keep the notification but drop the sound.
     */
    /** Kinds that always warn, whatever the user expects. */
    private val ALWAYS = setOf(NotifyCategory.SPECIAL_ACCESS, NotifyCategory.NEW_APP, NotifyCategory.SCREEN)

    /**
     * [expected]: whether the user expects this app to use this kind of data (Expected use). Camera and mic events are
     * decided when recorded (ordinary expected use arrives as a notice), so the filter does not judge them again.
     */
    fun select(fresh: List<Event>, prefs: NotifyPrefs, notifiedToday: Set<String>, minuteOfDay: Int,
               expected: (String, NotifyCategory) -> Boolean = { _, _ -> false }): NotifyDecision {
        val seen = notifiedToday.toMutableSet()
        val added = LinkedHashSet<String>()
        val out = fresh.filter { e ->
            val cat = categoryOf(e) ?: return@filter false
            // A camera/mic use with several possible apps has no single package; it still alerts.
            // Screen and debugging warnings may have no app (a TV, a computer); they still alert.
            val pkg = e.pkg ?: if (e.kind == "sensor" || cat == NotifyCategory.SCREEN) "?" else return@filter false
            if (cat !in prefs.enabled || pkg in prefs.mutedApps) return@filter false
            if (e.kind != "sensor" && cat !in ALWAYS && expected(pkg, cat)) return@filter false
            // At most one warning per app and kind each hour: a later read the same day warns again.
            // Each screen share is a separate act, so every one warns.
            val k = if (e.kind == "screen") e.key else "$pkg:${cat.name}:${minuteOfDay / 60}"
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

package app.veyl.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Phone-wide security facts, read from public Android settings (no special access needed). */
data class DeviceFacts(
    val screenLock: Boolean,
    /** Build.VERSION.SECURITY_PATCH, e.g. "2026-11-01"; empty if the phone doesn't say. */
    val securityPatch: String,
    val developerOptions: Boolean,
    val usbDebugging: Boolean,
)

enum class CheckId { SCREEN_LOCK, SECURITY_UPDATE, USB_DEBUGGING, DEVELOPER_OPTIONS, ACCESSIBILITY, DEVICE_ADMIN, NOTIFICATION_ACCESS, UNKNOWN_APPS, STORAGE, MEMORY }

/** Storage and memory right now, in bytes. [lowMemory]: Android's own "the system is short of memory" flag. */
data class HealthFacts(val storageFree: Long, val storageTotal: Long, val ramFree: Long, val ramTotal: Long, val lowMemory: Boolean)
enum class CheckStatus(val penalty: Int) { RISK(20), WARN(8), OK(0) }

/** One line of the Device Check. [apps]: the user apps behind it, by package. */
data class CheckItem(val id: CheckId, val status: CheckStatus, val title: String, val detail: String, val apps: List<String> = emptyList())

data class DeviceReport(val score: Int, val items: List<CheckItem>) {
    val toFix get() = items.count { it.status != CheckStatus.OK }
}

object DeviceCheck {
    fun run(f: DeviceFacts, apps: Collection<AppSnapshot>, today: LocalDate, isSystem: (String) -> Boolean): DeviceReport {
        val items = buildList {
            add(if (f.screenLock) CheckItem(CheckId.SCREEN_LOCK, CheckStatus.OK, "Screen lock is on", "Your phone needs a PIN, pattern, password or fingerprint to open.")
                else CheckItem(CheckId.SCREEN_LOCK, CheckStatus.RISK, "No screen lock", "Anyone who picks up your phone can open it and see everything. Set a PIN or fingerprint."))
            add(patch(f.securityPatch, today))
            add(if (f.usbDebugging) CheckItem(CheckId.USB_DEBUGGING, CheckStatus.WARN, "USB debugging is on",
                    "A computer plugged into your phone can install apps and read data. Turn it off when you're not using it.")
                else CheckItem(CheckId.USB_DEBUGGING, CheckStatus.OK, "USB debugging is off", "Computers can't control your phone over USB."))
            add(if (f.developerOptions) CheckItem(CheckId.DEVELOPER_OPTIONS, CheckStatus.WARN, "Developer options are on",
                    "These settings are meant for app makers. Turn them off if you don't need them.")
                else CheckItem(CheckId.DEVELOPER_OPTIONS, CheckStatus.OK, "Developer options are off", "Advanced developer settings are hidden."))
            val user = apps.filterNot { isSystem(it.pkg) }
            fun with(id: String) = user.filter { id in it.special }.sortedBy { it.label.lowercase() }
            add(access(CheckId.ACCESSIBILITY, with("accessibility"), "No app can control your screen", "can see and control your screen",
                "Accessibility lets an app read everything on screen and tap for you. Keep it only for apps you trust."))
            add(access(CheckId.DEVICE_ADMIN, with("device_admin"), "No device admin apps", "can lock or wipe your phone",
                "Device admin apps can lock or wipe your phone and are harder to uninstall."))
            add(access(CheckId.NOTIFICATION_ACCESS, with("notification_listener"), "No app reads your notifications", "can read your notifications",
                "These apps see every notification, including messages and one-time codes."))
            add(access(CheckId.UNKNOWN_APPS, with("install_unknown"), "No app can install other apps", "can install other apps",
                "These apps can install apps from outside the app store."))
        }.sortedBy { it.status.ordinal }
        return DeviceReport((100 - items.sumOf { it.status.penalty }).coerceAtLeast(0), items)
    }

    /** Phone health problems only: storage nearly full, memory running out. Nothing when all is well; never part of the security score. */
    fun health(h: HealthFacts): List<CheckItem> = buildList {
        val gb = 1L shl 30
        val pct = if (h.storageTotal > 0) h.storageFree * 100 / h.storageTotal else 100
        val free = if (h.storageFree >= gb) "%.1f GB".format(h.storageFree.toDouble() / gb) else "${h.storageFree / (1024 * 1024)} MB"
        when {
            h.storageFree < gb || pct < 3 -> add(CheckItem(CheckId.STORAGE, CheckStatus.RISK, "Storage is almost full",
                "Only $free left. Apps may stop working and photos may fail to save. Free up space now."))
            pct < 10 -> add(CheckItem(CheckId.STORAGE, CheckStatus.WARN, "Storage is running low",
                "$free left ($pct%). Clear old videos, downloads and unused apps."))
        }
        if (h.lowMemory || (h.ramTotal > 0 && h.ramFree * 10 < h.ramTotal)) add(CheckItem(CheckId.MEMORY, CheckStatus.WARN, "Memory is running low",
            "Apps may close or slow down. Close apps you aren't using, or restart your phone."))
    }

    private fun patch(raw: String, today: LocalDate): CheckItem {
        val date = runCatching { LocalDate.parse(raw) }.getOrNull()
            ?: return CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.OK, "Security update", "Your phone doesn't report its security update date.")
        val days = ChronoUnit.DAYS.between(date, today)
        val months = (days / 30).coerceAtLeast(0)
        val label = date.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + " ${date.year}"
        return when {
            days > 180 -> CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.RISK, "Security update is $months months old",
                "Last update: $label. Old phones miss fixes for known attacks. Check Settings › Software update.")
            days > 90 -> CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.WARN, "Security update is $months months old",
                "Last update: $label. Check Settings › Software update for a newer one.")
            else -> CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.OK, "Security update is recent", "Last update: $label.")
        }
    }

    private fun access(id: CheckId, apps: List<AppSnapshot>, okTitle: String, what: String, why: String): CheckItem =
        if (apps.isEmpty()) CheckItem(id, CheckStatus.OK, okTitle, why)
        else CheckItem(id, CheckStatus.WARN, "${apps.size} app${if (apps.size == 1) "" else "s"} $what", why, apps.map { it.pkg })
}

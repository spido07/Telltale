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
    val wirelessDebugging: Boolean = false,
    /** A su binary or root manager is present. */
    val rooted: Boolean = false,
    /** The bootloader is unlocked (verified boot not green), so the system can be replaced. */
    val bootUnlocked: Boolean = false,
    /** Certificate authorities someone installed; they can read encrypted traffic. */
    val userCaCerts: Int = 0,
    /** The default keyboard's package and name; [keyboardSystem] when it came with the phone. */
    val keyboard: String? = null,
    val keyboardLabel: String? = null,
    val keyboardSystem: Boolean = true,
    /** Notification content (messages, codes) shows on the lock screen. */
    val lockScreenContent: Boolean = false,
    val screenTimeoutMs: Long = 30_000,
    val vpnActive: Boolean = false,
    /** Private DNS in use; null when unknown. */
    val privateDns: Boolean? = null,
)

enum class CheckId {
    SCREEN_LOCK, SECURITY_UPDATE, ROOT, USER_CERTS, WIRELESS_DEBUGGING, USB_DEBUGGING, DEVELOPER_OPTIONS, ACCESSIBILITY, DEVICE_ADMIN,
    NOTIFICATION_ACCESS, UNKNOWN_APPS, OVERLAY, ALL_FILES, USAGE_ACCESS, KEYBOARD, LOCK_SCREEN_CONTENT, SCREEN_TIMEOUT, VPN, PRIVATE_DNS,
    STORAGE, MEMORY,
}

/** Storage and memory right now, in bytes. [lowMemory]: Android's own "the system is short of memory" flag. */
data class HealthFacts(val storageFree: Long, val storageTotal: Long, val ramFree: Long, val ramTotal: Long, val lowMemory: Boolean)
enum class CheckStatus(val penalty: Int) { RISK(20), WARN(8), OK(0) }

/** One line of the Device Check. [apps]: the user apps behind it, by package. */
/** [detail]: why it matters and how to fix it; [risk]: what someone could do because of it (problems only). */
data class CheckItem(val id: CheckId, val status: CheckStatus, val title: String, val detail: String, val apps: List<String> = emptyList(), val risk: String = "")

/** [grade]: Strong, Fair or Weak; [reason]: the worst problem in a few words. */
data class DeviceReport(val score: Int, val items: List<CheckItem>, val grade: String = "Strong", val reason: String = "") {
    val toFix get() = items.count { it.status != CheckStatus.OK }
}

object DeviceCheck {
    /** Critical problems cap the score: nothing else makes up for them. */
    private const val CAP_NO_LOCK = 30
    private const val CAP_ROOT = 40
    private const val CAP_CERTS = 50
    private const val CAP_OLD_PATCH = 60
    private const val LONG_TIMEOUT_MS = 5 * 60_000L
    private const val SELF = "app.veyl"

    fun run(f: DeviceFacts, apps: Collection<AppSnapshot>, today: LocalDate, isSystem: (String) -> Boolean): DeviceReport {
        val items = buildList {
            add(if (f.screenLock) CheckItem(CheckId.SCREEN_LOCK, CheckStatus.OK, "Screen lock is on", "Your phone needs a PIN, pattern, password or fingerprint to open.")
                else CheckItem(CheckId.SCREEN_LOCK, CheckStatus.RISK, "No screen lock", "Set a PIN or fingerprint in Settings › Lock screen.",
                    risk = "Anyone who picks up your phone can open it and read your messages, photos and accounts."))
            add(patch(f.securityPatch, today))
            add(if (f.rooted || f.bootUnlocked) CheckItem(CheckId.ROOT, CheckStatus.RISK,
                    if (f.rooted) "Phone is rooted" else "Bootloader is unlocked",
                    "Android's built-in protections can be switched off. Only keep this if you set it up yourself and know why.",
                    risk = "Any app given root, or anyone with the phone for a few minutes, can read all data and hide spyware in the system.")
                else CheckItem(CheckId.ROOT, CheckStatus.OK, "System is locked and not rooted", "Android's built-in protections are intact."))
            val certs = f.userCaCerts
            add(if (certs > 0) CheckItem(CheckId.USER_CERTS, CheckStatus.RISK,
                    "$certs installed certificate${if (certs == 1) "" else "s"} can read secure traffic",
                    "Remove it in Settings › Security › Other security settings › User certificates, unless your work or school installed it.",
                    risk = "Whoever owns the certificate can read your passwords and messages as they travel over the internet.")
                else CheckItem(CheckId.USER_CERTS, CheckStatus.OK, "No extra security certificates", "Nobody added a certificate that can read your encrypted traffic."))
            add(if (f.wirelessDebugging) CheckItem(CheckId.WIRELESS_DEBUGGING, CheckStatus.RISK, "Wireless debugging is on",
                    "Turn it off in Developer options when you're not using it.",
                    risk = "A computer on the same Wi-Fi can install apps and read data without touching your phone.")
                else CheckItem(CheckId.WIRELESS_DEBUGGING, CheckStatus.OK, "Wireless debugging is off", "Computers on your Wi-Fi can't control your phone."))
            add(if (f.usbDebugging) CheckItem(CheckId.USB_DEBUGGING, CheckStatus.WARN, "USB debugging is on",
                    "Turn it off in Developer options when you're not using it.",
                    risk = "A computer or charging station plugged into your phone can install apps and read data.")
                else CheckItem(CheckId.USB_DEBUGGING, CheckStatus.OK, "USB debugging is off", "Computers can't control your phone over USB."))
            // Developer options alone change nothing; the debugging switches inside them are checked above.
            add(CheckItem(CheckId.DEVELOPER_OPTIONS, CheckStatus.OK, if (f.developerOptions) "Developer options are on" else "Developer options are off",
                if (f.developerOptions) "Fine as long as USB and wireless debugging stay off. Turn them off if you don't need them."
                else "Advanced developer settings are hidden."))
            val user = apps.filterNot { isSystem(it.pkg) || it.pkg == SELF }
            fun with(id: String) = user.filter { id in it.special }.sortedBy { it.label.lowercase() }
            add(access(CheckId.ACCESSIBILITY, with("accessibility"), "No app can control your screen", "can see and control your screen",
                "Keep it only for apps you trust, like a screen reader.", "They can read everything on screen, including passwords, and tap for you."))
            add(access(CheckId.DEVICE_ADMIN, with("device_admin"), "No device admin apps", "can lock or wipe your phone",
                "Remove it unless your work set it up.", "They can lock or erase your phone and are harder to uninstall."))
            add(access(CheckId.NOTIFICATION_ACCESS, with("notification_listener"), "No app reads your notifications", "can read your notifications",
                "Keep it only for apps like smartwatches that need it.", "They see every notification, including messages and one-time login codes."))
            add(access(CheckId.UNKNOWN_APPS, with("install_unknown"), "No app can install other apps", "can install other apps",
                "Turn it off for apps that don't need to install apps.", "They can install apps from outside the app store without the store's checks."))
            add(access(CheckId.OVERLAY, with("overlay"), "No app can draw over other apps", "can draw over other apps",
                "Turn it off for apps that don't need bubbles or floating windows.", "They can show fake screens on top of your banking or login apps to steal what you type."))
            add(access(CheckId.ALL_FILES, with("all_files"), "No app can read all your files", "can read all your files",
                "Keep it only for file managers and backup apps.", "They can read and change every document, download and photo on your phone."))
            add(access(CheckId.USAGE_ACCESS, with("usage_access"), "No other app watches your app use", "can see which apps you use",
                "Keep it only for apps you trust with your habits.", "They know which apps you open, when and for how long."))
            add(keyboard(f))
            add(if (f.lockScreenContent) CheckItem(CheckId.LOCK_SCREEN_CONTENT, CheckStatus.WARN, "Messages show on the lock screen",
                    "Hide notification content in Settings › Notifications › Lock screen notifications.",
                    risk = "Anyone near your locked phone can read your messages and one-time login codes.")
                else CheckItem(CheckId.LOCK_SCREEN_CONTENT, CheckStatus.OK, "Lock screen hides message content", "Messages and codes stay hidden until you unlock."))
            val min = f.screenTimeoutMs / 60_000
            add(if (f.screenTimeoutMs > LONG_TIMEOUT_MS) CheckItem(CheckId.SCREEN_TIMEOUT, CheckStatus.WARN, "Screen stays on for $min minutes",
                    "Set Settings › Display › Screen timeout to 1 minute or less.",
                    risk = "A phone left on a table stays unlocked long enough for someone to use it.")
                else CheckItem(CheckId.SCREEN_TIMEOUT, CheckStatus.OK, "Screen locks quickly",
                    "Your screen turns off within ${maxOf(min, 1)} minute${if (min > 1) "s" else ""}."))
            add(CheckItem(CheckId.VPN, CheckStatus.OK, if (f.vpnActive) "A VPN is on" else "No VPN is on",
                if (f.vpnActive) "Fine if you chose it: the VPN app can see the websites you visit." else "Your traffic goes straight to your network."))
            f.privateDns?.let { on ->
                add(CheckItem(CheckId.PRIVATE_DNS, CheckStatus.OK, if (on) "Private DNS is on" else "Private DNS is off",
                    if (on) "The websites you look up are hidden from the Wi-Fi owner."
                    else "Optional: Settings › Connections › More connection settings › Private DNS hides the websites you look up from the Wi-Fi owner."))
            }
        }.sortedBy { it.status.ordinal }
        var score = (100 - items.sumOf { it.status.penalty }).coerceAtLeast(0)
        fun bad(id: CheckId) = items.any { it.id == id && it.status == CheckStatus.RISK }
        if (bad(CheckId.SCREEN_LOCK)) score = minOf(score, CAP_NO_LOCK)
        if (bad(CheckId.ROOT)) score = minOf(score, CAP_ROOT)
        if (bad(CheckId.USER_CERTS)) score = minOf(score, CAP_CERTS)
        if (bad(CheckId.SECURITY_UPDATE)) score = minOf(score, CAP_OLD_PATCH)
        val grade = when { score >= 85 -> "Strong"; score >= 60 -> "Fair"; else -> "Weak" }
        val reason = items.firstOrNull { it.status != CheckStatus.OK }?.title ?: "Everything checked looks good"
        return DeviceReport(score, items, grade, reason)
    }

    private fun keyboard(f: DeviceFacts): CheckItem {
        val name = f.keyboardLabel ?: f.keyboard ?: "Your keyboard"
        return if (f.keyboard != null && !f.keyboardSystem) CheckItem(CheckId.KEYBOARD, CheckStatus.WARN, "Keyboard \"$name\" sees everything you type",
            "Use it only if you trust its maker, or switch to your phone's own keyboard in Settings › General management › Keyboard.",
            listOf(f.keyboard), risk = "A keyboard sees every password, message and card number you type.")
        else CheckItem(CheckId.KEYBOARD, CheckStatus.OK, "Keyboard came with your phone", "$name is the keyboard your phone shipped with.")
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
                "Last update: $label. Check Settings › Software update.", risk = "Attacks fixed since then still work on your phone.")
            days > 90 -> CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.WARN, "Security update is $months months old",
                "Last update: $label. Check Settings › Software update for a newer one.", risk = "Recent attack fixes are missing.")
            else -> CheckItem(CheckId.SECURITY_UPDATE, CheckStatus.OK, "Security update is recent", "Last update: $label.")
        }
    }

    private fun access(id: CheckId, apps: List<AppSnapshot>, okTitle: String, what: String, fix: String, risk: String): CheckItem =
        if (apps.isEmpty()) CheckItem(id, CheckStatus.OK, okTitle, "Nothing to do.")
        else CheckItem(id, CheckStatus.WARN, "${apps.size} app${if (apps.size == 1) "" else "s"} " + what, fix, apps.map { it.pkg }, risk)
}

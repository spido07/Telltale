package app.veyl.core

/** A system Settings page, and the option on it that Settings should scroll to and highlight (null: just open the page). */
data class FixTarget(val action: String, val highlight: String?)

/**
 * Where each Fix button goes. Settings honours the highlight key on Android 9+ and One UI: it scrolls to that switch and
 * flashes it. Targets are tried in order; a phone that ignores the key still opens the page.
 */
object GuidedFix {
    const val EXTRA_KEY = ":settings:fragment_args_key"
    const val EXTRA_ARGS = ":settings:show_fragment_args"
    const val APP_PERMISSIONS_KEY = "permission_settings"

    fun forCheck(id: CheckId): List<FixTarget> = when (id) {
        CheckId.SCREEN_LOCK -> listOf(FixTarget("android.settings.SECURITY_SETTINGS", "unlock_set_or_change"))
        CheckId.SECURITY_UPDATE -> listOf(FixTarget("android.settings.SYSTEM_UPDATE_SETTINGS", null), FixTarget("android.settings.DEVICE_INFO_SETTINGS", null))
        CheckId.USB_DEBUGGING -> listOf(FixTarget("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "enable_adb"))
        CheckId.DEVELOPER_OPTIONS -> listOf(FixTarget("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "development_settings_enable"))
        CheckId.ACCESSIBILITY -> listOf(FixTarget("android.settings.ACCESSIBILITY_SETTINGS", null))
        CheckId.DEVICE_ADMIN -> listOf(FixTarget("android.settings.SECURITY_SETTINGS", "device_admin_settings"))
        CheckId.NOTIFICATION_ACCESS -> listOf(FixTarget("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", null))
        CheckId.UNKNOWN_APPS -> listOf(FixTarget("android.settings.MANAGE_UNKNOWN_APP_SOURCES", null))
        CheckId.ROOT -> listOf(FixTarget("android.settings.DEVICE_INFO_SETTINGS", null))
        CheckId.USER_CERTS -> listOf(FixTarget("com.android.settings.TRUSTED_CREDENTIALS_USER", null), FixTarget("android.settings.SECURITY_SETTINGS", "credentials_management"))
        CheckId.WIRELESS_DEBUGGING -> listOf(FixTarget("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "toggle_adb_wireless"))
        CheckId.OVERLAY -> listOf(FixTarget("android.settings.action.MANAGE_OVERLAY_PERMISSION", null))
        CheckId.ALL_FILES -> listOf(FixTarget("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION", null))
        CheckId.USAGE_ACCESS -> listOf(FixTarget("android.settings.USAGE_ACCESS_SETTINGS", null))
        CheckId.KEYBOARD -> listOf(FixTarget("android.settings.INPUT_METHOD_SETTINGS", null))
        CheckId.LOCK_SCREEN_CONTENT -> listOf(FixTarget("android.settings.LOCK_SCREEN_SETTINGS", null), FixTarget("android.settings.NOTIFICATION_SETTINGS", null))
        CheckId.SCREEN_TIMEOUT -> listOf(FixTarget("android.settings.DISPLAY_SETTINGS", "screen_timeout"))
        CheckId.VPN -> listOf(FixTarget("android.settings.VPN_SETTINGS", null))
        CheckId.PRIVATE_DNS -> listOf(FixTarget("android.settings.WIRELESS_SETTINGS", "private_dns_settings"))
        CheckId.STORAGE -> listOf(FixTarget("android.settings.INTERNAL_STORAGE_SETTINGS", null))
        CheckId.MEMORY -> listOf(FixTarget("android.settings.APPLICATION_SETTINGS", null))
    }
}

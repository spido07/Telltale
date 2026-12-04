package app.veyl.core

/** The private data a person cares about, and the Android permissions that open each one. */
enum class AccessKind(val label: String, val perms: Set<String>) {
    LOCATION("Location", setOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION")),
    CAMERA("Camera", setOf("android.permission.CAMERA")),
    MIC("Microphone", setOf("android.permission.RECORD_AUDIO")),
    CONTACTS("Contacts", setOf("android.permission.READ_CONTACTS")),
    SMS("SMS", setOf("android.permission.READ_SMS", "android.permission.RECEIVE_SMS")),
    CALL_LOG("Call log", setOf("android.permission.READ_CALL_LOG")),
    PHOTOS("Photos & videos", setOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED", "android.permission.READ_EXTERNAL_STORAGE")),
}

/** One app that can reach one kind of data. [allTheTime]: location even when the app is closed. [partial]: only photos you picked. */
data class AccessEntry(val pkg: String, val label: String, val allTheTime: Boolean, val partial: Boolean, val system: Boolean)

/** "Who can access what", built from the permissions Android reports as granted (readable by any app, no special access). */
object AccessMap {
    private const val BG_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    private const val SELECTED_PHOTOS = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    private val FULL_PHOTOS = AccessKind.PHOTOS.perms - SELECTED_PHOTOS

    fun build(apps: Collection<AppSnapshot>, isSystem: (String) -> Boolean): Map<AccessKind, List<AccessEntry>> =
        AccessKind.entries.associateWith { kind ->
            apps.filter { a -> a.granted.any { it in kind.perms } }.map { a ->
                AccessEntry(a.pkg, a.label,
                    allTheTime = kind == AccessKind.LOCATION && BG_LOCATION in a.granted,
                    partial = kind == AccessKind.PHOTOS && a.granted.none { it in FULL_PHOTOS },
                    system = isSystem(a.pkg))
            }.sortedWith(compareBy<AccessEntry> { it.system }.thenByDescending { it.allTheTime }.thenBy { it.label.lowercase() })
        }
}

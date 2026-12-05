package app.veyl.core

/** Severity rules and plain-English wording, from the design spec §8. */
object Rules {
    private enum class Cat(val phrase: String, val alertInBackground: Boolean) {
        PHOTOS("read your photos", true),
        VIDEOS("read your videos", true),
        CAMERA("used your camera", true),
        MIC("used your microphone", true),
        SMS("read your SMS messages", true),
        CALL_LOG("read your call log", true),
        CONTACTS("read your contacts", true),
        LOCATION("used your location", false),
        CLIPBOARD("read your clipboard", false),
    }

    private val opCat = mapOf(
        "READ_MEDIA_IMAGES" to Cat.PHOTOS, "READ_MEDIA_VISUAL_USER_SELECTED" to Cat.PHOTOS,
        "READ_MEDIA_VIDEO" to Cat.VIDEOS, "CAMERA" to Cat.CAMERA, "RECORD_AUDIO" to Cat.MIC,
        "READ_SMS" to Cat.SMS, "RECEIVE_SMS" to Cat.SMS, "READ_CALL_LOG" to Cat.CALL_LOG,
        "READ_CONTACTS" to Cat.CONTACTS, "FINE_LOCATION" to Cat.LOCATION, "COARSE_LOCATION" to Cat.LOCATION,
        "READ_CLIPBOARD" to Cat.CLIPBOARD,
    )
    val SENSITIVE_OPS: Set<String> = opCat.keys

    private const val SLACK_MS = 3_000L

    /** Camera/mic records the live watcher already recorded (with duration and lens) are dropped, so one use is one card. */
    fun notCovered(records: List<AccessRecord>, live: List<SensorUse>): List<AccessRecord> = records.filterNot { r ->
        val sensor = when (r.op) { "CAMERA" -> "CAMERA"; "RECORD_AUDIO" -> "MIC"; else -> return@filterNot false }
        live.any { it.pkg == r.pkg && it.sensor == sensor && r.timeMillis in (it.time - SLACK_MS)..(it.time + it.durationMs + SLACK_MS) }
    }

    /** Groups records (same app, same state, same minute); photos+videos become one event. */
    fun accessEvents(records: List<AccessRecord>, labelOf: (String) -> String, isSystem: (String) -> Boolean = { false }): List<Event> {
        val out = ArrayList<Event>()
        records.filter { !it.viaProxy && it.op in opCat }
            .groupBy { Triple(it.pkg, it.state, it.timeMillis / 60_000) }
            .forEach { (k, group) ->
                val cats = group.mapNotNull { opCat[it.op] }.toSortedSet()
                val time = group.minOf { it.timeMillis }
                val merged = if (Cat.PHOTOS in cats && Cat.VIDEOS in cats) {
                    cats.remove(Cat.PHOTOS); cats.remove(Cat.VIDEOS)
                    listOf("read your photos and videos" to Cat.PHOTOS)
                } else emptyList()
                (merged + cats.map { it.phrase to it }).forEach { (phrase, cat) ->
                    val sev = when (k.second) {
                        AccessState.BACKGROUND -> when {
                            isSystem(k.first) -> Severity.NORMAL
                            cat.alertInBackground -> Severity.ALERT
                            else -> Severity.NOTICE
                        }
                        else -> Severity.NORMAL
                    }
                    val where = when (k.second) {
                        AccessState.BACKGROUND -> "in the background"
                        AccessState.FOREGROUND_SERVICE -> "while showing a notification"
                        else -> "while you were using it"
                    }
                    out += Event(
                        time = time, severity = sev, kind = "access", pkg = k.first,
                        title = "${labelOf(k.first)} $phrase $where",
                        details = group.joinToString { "${it.op} (${it.state.name.lowercase()})" },
                        key = "access:${k.first}:${cat.name}:${k.second}:${k.third}",
                    )
                }
            }
        return out
    }

    private val permNames = linkedMapOf(
        "READ_SMS" to "SMS", "RECEIVE_SMS" to "SMS", "SEND_SMS" to "SMS", "RECEIVE_MMS" to "SMS",
        "READ_CONTACTS" to "contacts", "WRITE_CONTACTS" to "contacts", "GET_ACCOUNTS" to "contacts",
        "READ_CALL_LOG" to "call log", "WRITE_CALL_LOG" to "call log",
        "RECORD_AUDIO" to "mic", "CAMERA" to "camera",
        "ACCESS_FINE_LOCATION" to "location", "ACCESS_COARSE_LOCATION" to "location",
        "ACCESS_BACKGROUND_LOCATION" to "background location",
        "READ_MEDIA_IMAGES" to "photos", "READ_MEDIA_VISUAL_USER_SELECTED" to "photos",
        "READ_MEDIA_VIDEO" to "videos", "READ_MEDIA_AUDIO" to "music and audio",
        "READ_EXTERNAL_STORAGE" to "files", "READ_CALENDAR" to "calendar",
        "BODY_SENSORS" to "body sensors", "ACTIVITY_RECOGNITION" to "physical activity",
    )

    /** "android.permission.READ_CONTACTS" -> "contacts"; null when Veyl does not track it. */
    fun friendlyPermission(perm: String): String? = permNames[perm.substringAfterLast('.')]

    fun isBackgroundLocation(perm: String) = perm.endsWith("ACCESS_BACKGROUND_LOCATION")

    fun isTrustedInstaller(installer: String?): Boolean =
        installer == "com.android.vending" || installer == "com.sec.android.app.samsungapps"

    fun installerName(installer: String?): String = when (installer) {
        "com.android.vending" -> "Play Store"
        "com.sec.android.app.samsungapps" -> "Galaxy Store"
        else -> "outside the app stores"
    }

    /** Special access ids used in [AppSnapshot.special] -> (wording, alert when switched on). */
    val SPECIAL: Map<String, Pair<String, Boolean>> = mapOf(
        "accessibility" to ("control of your screen (Accessibility)" to true),
        "device_admin" to ("device admin rights" to true),
        "notification_listener" to ("access to all your notifications" to true),
        "install_unknown" to ("permission to install other apps" to true),
        "all_files" to ("access to all your files" to false),
        "usage_access" to ("access to your app usage" to false),
        "overlay" to ("permission to draw over other apps" to false),
    )
}

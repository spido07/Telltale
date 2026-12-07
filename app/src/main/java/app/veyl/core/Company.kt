package app.veyl.core

/** Which company made an app: from its signing certificate first, then its package name. */
object Company {
    private val orgs = listOf(
        "samsung" to "Samsung", "google" to "Google", "android open source" to null, "xiaomi" to "Xiaomi", "oppo" to "OPPO / realme",
        "realme" to "OPPO / realme", "oneplus" to "OnePlus", "vivo" to "vivo", "huawei" to "Huawei", "honor" to "Honor",
        "motorola" to "Motorola", "lenovo" to "Lenovo", "facebook" to "Meta", "meta platforms" to "Meta", "whatsapp" to "WhatsApp",
        "microsoft" to "Microsoft", "amazon" to "Amazon", "tencent" to "Tencent", "bytedance" to "ByteDance", "qualcomm" to "Qualcomm",
        "sony" to "Sony", "nokia" to "Nokia", "hmd" to "Nokia", "transsion" to "Transsion", "asus" to "ASUS", "nothing" to "Nothing",
    )

    private val prefixes = listOf(
        "com.samsung." to "Samsung", "com.sec." to "Samsung", "com.google." to "Google", "com.android.vending" to "Google",
        "com.miui." to "Xiaomi", "com.xiaomi." to "Xiaomi", "com.mi." to "Xiaomi", "com.coloros." to "OPPO / realme",
        "com.oplus." to "OPPO / realme", "com.oppo." to "OPPO / realme", "com.heytap." to "OPPO / realme", "com.realme." to "OPPO / realme",
        "com.oneplus." to "OnePlus", "com.vivo." to "vivo", "com.bbk." to "vivo", "com.iqoo." to "vivo", "com.huawei." to "Huawei",
        "com.hihonor." to "Honor", "com.motorola." to "Motorola", "com.facebook." to "Meta", "com.instagram." to "Meta",
        "com.whatsapp" to "Meta", "com.microsoft." to "Microsoft", "com.amazon." to "Amazon", "com.tencent." to "Tencent",
        "com.ss.android." to "ByteDance", "com.zhiliaoapp." to "ByteDance", "com.qualcomm." to "Qualcomm", "com.sonyericsson." to "Sony",
        "com.sony." to "Sony", "com.transsion." to "Transsion", "com.asus." to "ASUS", "com.nothing." to "Nothing",
    )

    /** The organisation (O=) in a certificate subject, as a short company name; null for AOSP test keys and unknown orgs. */
    fun fromCert(subject: String?): String? {
        val org = subject?.split(',')?.map { it.trim() }?.firstOrNull { it.startsWith("O=") }?.removePrefix("O=")?.trim() ?: return null
        if (org.equals("Android", ignoreCase = true)) return null
        val lower = org.lowercase()
        return orgs.firstOrNull { lower.contains(it.first) }?.let { it.second }
    }

    fun fromPackage(pkg: String): String? = prefixes.firstOrNull { pkg.startsWith(it.first) }?.second

    /** [platform]: signed with the phone's own platform key, so it belongs to the phone maker. */
    fun of(pkg: String, certSubject: String?, platform: Boolean, manufacturer: String): String? =
        fromCert(certSubject) ?: fromPackage(pkg) ?: if (platform) maker(manufacturer) else null

    fun maker(m: String): String = fromCert("O=$m") ?: m.replaceFirstChar(Char::uppercase)
}

/** Common built-in phone features that use the camera or microphone, so a short use can be explained. */
object KnownFeatures {
    private val features = mapOf(
        "com.samsung.android.smartface:CAMERA" to "Smart stay: checks whether you're looking at the screen so it stays on",
        "com.samsung.android.biometrics.app.setting:CAMERA" to "face unlock",
        "com.samsung.android.bixby.agent:MIC" to "Bixby listening for a voice command",
        "com.samsung.android.bixby.wakeup:MIC" to "Bixby listening for \"Hi Bixby\"",
        "com.samsung.android.visionintelligence:CAMERA" to "Bixby Vision",
        "com.sec.android.app.camera:CAMERA" to "the Camera app",
        "com.google.android.as:CAMERA" to "Screen attention or Look and talk (Android System Intelligence)",
        "com.google.android.as:MIC" to "Now Playing or Live Caption (Android System Intelligence)",
        "com.google.android.googlequicksearchbox:MIC" to "Google Assistant listening for \"Hey Google\"",
        "com.google.android.apps.googleassistant:MIC" to "Google Assistant",
        "com.google.android.GoogleCamera:CAMERA" to "the Camera app",
        "com.google.android.apps.lens:CAMERA" to "Google Lens",
        "com.android.systemui:CAMERA" to "the camera shortcut or QR scanner in quick settings",
        "com.android.camera:CAMERA" to "the Camera app",
        "com.miui.face:CAMERA" to "face unlock",
        "com.oplus.faceunlock:CAMERA" to "face unlock",
        "com.coloros.faceunlock:CAMERA" to "face unlock",
    )

    /** Features that look through the front camera for a moment to see whether someone is watching the screen. */
    private val faceChecks = linkedMapOf(
        "com.samsung.android.smartface" to "Samsung Smart stay",
        "com.google.android.as" to "Google Screen attention",
    )
    private const val FACE_CHECK_MS = 3_000L

    /** The face-check feature of this phone that fits a use: front camera, a moment long, screen on. [usable]: built in and allowed to use the camera. */
    fun faceCheck(sensor: String, lens: String?, durationMs: Long, screenOn: Boolean, usable: (String) -> Boolean): String? =
        if (sensor == "CAMERA" && lens == "front" && screenOn && durationMs <= FACE_CHECK_MS) faceChecks.keys.firstOrNull(usable) else null

    /** A name people know, for a service whose own label is technical ("SmartFaceService"). */
    fun name(pkg: String): String? = faceChecks[pkg]

    fun purpose(pkg: String, sensor: String): String? = features["$pkg:$sensor"]
}

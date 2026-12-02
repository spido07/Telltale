package app.veyl.alert

import app.veyl.core.Event

/** Which spoken line goes with a set of alerts. */
object VoiceLines {
    /** Spoken alerts are opt-in: off until the user switches them on in Settings. */
    const val DEFAULT_ON = false
    val KEYS = listOf("contacts", "photos", "camera", "mic", "sms", "call_log", "new_app", "special", "heat", "general")

    private fun keyOf(c: NotifyCategory?): String = when (c) {
        NotifyCategory.CONTACTS -> "contacts"
        NotifyCategory.PHOTOS -> "photos"
        NotifyCategory.CAMERA -> "camera"
        NotifyCategory.MIC -> "mic"
        NotifyCategory.SMS -> "sms"
        NotifyCategory.CALL_LOG -> "call_log"
        NotifyCategory.NEW_APP -> "new_app"
        NotifyCategory.SPECIAL_ACCESS -> "special"
        NotifyCategory.HEAT -> "heat"
        else -> "general"
    }

    /** One category → its own line; mixed categories → the general line; nothing → null. */
    fun keyFor(alerts: List<Event>): String? {
        if (alerts.isEmpty()) return null
        return alerts.map { keyOf(NotifyFilter.categoryOf(it)) }.distinct().singleOrNull() ?: "general"
    }

    /** English clips bundled as res/raw/voice_en_<key>.mp3. */
    fun resourceName(key: String) = "voice_en_$key"
}

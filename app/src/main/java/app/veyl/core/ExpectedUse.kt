package app.veyl.core

import java.time.Instant
import java.time.ZoneId

/**
 * Replaces Trusted apps. An app the user marked "expected" for a kind of data is still recorded, but only unusual use
 * notifies. Camera and microphone are never expected until the user says so; other kinds start expected for system apps.
 */
object ExpectedUse {
    /** [reason] says why an expected use still alerts; null for an ordinary alert. */
    data class Decision(val alert: Boolean, val reason: String?)

    private val NEVER_DEFAULT = setOf("CAMERA", "MIC")
    private val NEVER_QUIET = setOf("SPECIAL_ACCESS", "NEW_APP")
    private const val LONG_MIN_MS = 10_000L

    fun key(pkg: String, category: String) = "$pkg:$category"

    fun isExpected(pkg: String, category: String, system: Boolean, added: Set<String>, removed: Set<String>): Boolean {
        if (category in NEVER_QUIET) return false
        val k = key(pkg, category)
        return when {
            k in added -> true
            k in removed -> false
            else -> system && category !in NEVER_DEFAULT
        }
    }

    /** [past]: this app's earlier uses of the same sensor. */
    fun decide(u: SensorUse, expected: Set<String>, past: List<SensorUse>, zone: ZoneId = ZoneId.systemDefault()): Decision {
        val pkg = u.pkg ?: return Decision(true, null)
        if (key(pkg, u.sensor) !in expected) return Decision(true, null)
        val mine = past.filter { it.pkg == pkg && it.sensor == u.sensor && it.time < u.time }
        val longest = mine.maxOfOrNull { it.durationMs } ?: 0L
        if (u.durationMs > maxOf(3 * longest, LONG_MIN_MS))
            return Decision(true, "used it for ${SensorText.duration(u.durationMs)}, much longer than usual")
        val hour = Instant.ofEpochMilli(u.time).atZone(zone).hour
        if (hour < 5) return Decision(true, "used it at night")
        if (!u.screenOn && mine.isNotEmpty() && mine.all { it.screenOn }) return Decision(true, "used it with the screen off, which it hadn't before")
        val day = { t: Long -> Instant.ofEpochMilli(t).atZone(zone).toLocalDate() }
        val today = day(u.time)
        val todayCount = mine.count { day(it.time) == today } + 1
        val before = mine.filter { day(it.time) != today }
        val usual = if (before.isEmpty()) 0.0 else before.size.toDouble() / before.map { day(it.time) }.distinct().size
        if (before.isNotEmpty() && todayCount > maxOf(20.0, 3 * usual)) return Decision(true, "used it $todayCount times today, far more than usual")
        return Decision(false, null)
    }
}

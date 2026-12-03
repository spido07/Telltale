package app.veyl.core

import kotlin.math.abs

/** One time the phone was on the charger, built from Veyl's battery readings. */
data class ChargeSession(val start: Long, val end: Long, val fromLevel: Int, val toLevel: Int, val ongoing: Boolean) {
    val percentPerHour: Double get() = if (end <= start) 0.0 else (toLevel - fromLevel) * 3_600_000.0 / (end - start)
}

object ChargeSessions {
    /** A gap this long between readings means the phone was unplugged and plugged in again unseen. */
    private const val SPLIT_GAP = 3 * 3_600_000L

    /** Newest first. A session needs at least two readings on the charger. */
    fun from(samples: List<BatterySample>): List<ChargeSession> {
        val sorted = samples.sortedBy { it.time }
        val out = ArrayList<ChargeSession>()
        var run = ArrayList<BatterySample>()
        fun close(ongoing: Boolean) {
            if (run.size >= 2) out += ChargeSession(run.first().time, run.last().time, run.first().level, run.maxOf { it.level }, ongoing)
            run = ArrayList()
        }
        for (s in sorted) {
            if (!s.plugged) { close(false); continue }
            if (run.isNotEmpty() && s.time - run.last().time > SPLIT_GAP) close(false)
            run += s
        }
        close(ongoing = sorted.lastOrNull()?.plugged == true)
        return out.reversed()
    }
}

/** Live charging or drain power from the battery's current sensor (public API, no permission). */
object LivePower {
    /** Phones report the current either in µA (most, Samsung included) or in mA. */
    fun milliamps(raw: Int): Int = if (abs(raw) > 20_000) raw / 1000 else raw

    fun watts(raw: Int, volts: Double?): Double? {
        if (raw == 0 || volts == null || volts <= 0) return null
        return abs(milliamps(raw)) / 1000.0 * volts
    }
}

package app.veyl.core

import java.time.Instant
import java.time.ZoneId

/** Battery projections from Veyl's own samples. */
object ChargeEstimator {
    private const val HOUR = 3_600_000.0
    private const val MIN_SPAN = 2 * 3_600_000L
    const val LOW_LEVEL = 20

    /** When the battery reaches 20 % at the pace of the current unplugged run; null without 2 h of data or any drain. */
    fun chargeBy(samples: List<BatterySample>, now: Long): Long? {
        val sorted = samples.sortedBy { it.time }
        if (sorted.isEmpty() || sorted.last().plugged) return null
        val run = sorted.takeLastWhile { !it.plugged }
        val first = run.first(); val last = run.last()
        if (last.time - first.time < MIN_SPAN) return null
        val rate = (first.level - last.level) / ((last.time - first.time) / HOUR) // percent per hour
        if (rate <= 0) return null
        if (last.level <= LOW_LEVEL) return now
        return now + ((last.level - LOW_LEVEL) / rate * HOUR).toLong()
    }

    /** Mean battery used per day while unplugged, over the days present (callers pass the last 7 days). */
    fun dailyUsePercent(samples: List<BatterySample>, zone: ZoneId = ZoneId.systemDefault()): Int? {
        val sorted = samples.sortedBy { it.time }
        val perDay = HashMap<java.time.LocalDate, Int>()
        for ((a, b) in sorted.zipWithNext()) {
            if (a.plugged || b.plugged || b.level >= a.level) continue
            val day = Instant.ofEpochMilli(a.time).atZone(zone).toLocalDate()
            perDay.merge(day, a.level - b.level, Int::plus)
        }
        return if (perDay.isEmpty()) null else perDay.values.average().toInt()
    }

    /** Usual battery use in percent per hour off the charger; null with under an hour of unplugged readings. */
    fun usualPerHour(samples: List<BatterySample>): Double? {
        var drop = 0; var ms = 0L
        for ((a, b) in samples.sortedBy { it.time }.zipWithNext()) {
            if (a.plugged || b.plugged || b.level > a.level) continue
            drop += a.level - b.level; ms += b.time - a.time
        }
        if (ms < HOUR || drop <= 0) return null
        return drop / (ms / HOUR)
    }

    /** Charge target that covers a usual day with a 20 % margin, never below 80 %. */
    fun targetPercent(dailyUse: Int?): Int {
        if (dailyUse == null) return 80
        val withMargin = ((dailyUse + 20 + 4) / 5) * 5
        return withMargin.coerceIn(80, 100)
    }

    fun tempLabel(c: Double): String = when {
        c < 30 -> "Cool"
        c < 38 -> "Normal"
        c < 42 -> "Warm"
        else -> "Hot"
    }
}

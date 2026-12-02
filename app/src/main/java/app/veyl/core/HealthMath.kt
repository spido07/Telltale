package app.veyl.core

import kotlin.math.roundToInt

enum class PeakPerformance { NORMAL, DEGRADED, UNKNOWN }

/**
 * iPhone-style battery health from data any app can read:
 * the fuel gauge's charge counter (µAh at the current level) and the design capacity.
 */
object HealthMath {
    private const val MIN_LEVEL = 20
    private const val ALPHA = 0.2

    /** Capacity the battery holds when full right now, in mAh; null when the reading is unreliable. */
    fun fullCapacityMah(chargeCounterUah: Long, level: Int): Int? {
        if (chargeCounterUah <= 0 || level < MIN_LEVEL || level > 100) return null
        return (chargeCounterUah / 1000.0 / (level / 100.0)).roundToInt()
    }

    /** Maximum capacity relative to when new, like iPhone's "Maximum Capacity". */
    fun maxCapacityPercent(fullMah: Int?, designMah: Int?): Int? {
        if (fullMah == null || designMah == null || designMah <= 0) return null
        return (fullMah * 100.0 / designMah).roundToInt().coerceAtMost(100)
    }

    /** Exponential moving average so one noisy reading does not jump the number. */
    fun smooth(previous: Double?, sample: Int): Double = previous?.let { it * (1 - ALPHA) + sample * ALPHA } ?: sample.toDouble()

    /** Apple's threshold: below 80 % the battery is considered significantly degraded. */
    fun peak(maxCapacity: Int?): PeakPerformance = when {
        maxCapacity == null -> PeakPerformance.UNKNOWN
        maxCapacity >= 80 -> PeakPerformance.NORMAL
        else -> PeakPerformance.DEGRADED
    }

    /** Full discharge cycles counted from Veyl's own samples (sum of unplugged drops / 100). */
    fun cycles(samples: List<BatterySample>): Double = samples.sortedBy { it.time }.zipWithNext()
        .filter { (a, b) -> !a.plugged && !b.plugged && b.level < a.level }
        .sumOf { (a, b) -> (a.level - b.level).toDouble() } / 100.0
}

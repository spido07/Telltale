package app.veyl.core

import kotlin.math.roundToInt

enum class PeakPerformance { NORMAL, DEGRADED, UNKNOWN }

enum class HealthSource { SYSTEM, MEASURED, ESTIMATE, NONE }

/** [percent] needs the design capacity; [fullMah] is what the battery holds when full now. */
data class HealthReading(val percent: Int?, val fullMah: Int?, val source: HealthSource, val readings: Int)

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

    // ---- Accurate health (v2) ----

    private const val MIN_SPAN = 10
    private const val MAX_SPAN_MS = 24 * 3_600_000L
    private const val MIN_MAH = 500
    private const val MAX_MAH = 20_000

    /** Most phones report the counter in µAh, some in mAh. Returns µAh, or null when the phone gives nothing usable. */
    fun normalizeUah(raw: Long): Long? = when {
        raw <= 0 -> null
        raw < 20_000 -> raw * 1000
        else -> raw
    }

    /**
     * Full capacity measured from how much charge went in or out while the level moved at least 10 points
     * (charging or discharging): change in counter / change in level x 100. Taking a difference cancels the fuel
     * gauge offset and the level rounding, which a single reading cannot. Returns (median mAh, number of spans).
     */
    fun measuredFullMah(samples: List<BatterySample>): Pair<Int, Int>? {
        val s = samples.filter { it.chargeUah > 0 }.sortedBy { it.time }
        val spans = ArrayList<Double>()
        var i = 0
        while (i < s.size) {
            var j = i + 1
            while (j < s.size && kotlin.math.abs(s[j].level - s[i].level) < MIN_SPAN) j++
            if (j >= s.size) break
            if (s[j].time - s[i].time <= MAX_SPAN_MS) {
                val mah = (s[j].chargeUah - s[i].chargeUah) / 1000.0 / ((s[j].level - s[i].level) / 100.0)
                if (mah in MIN_MAH.toDouble()..MAX_MAH.toDouble()) spans += mah
            }
            i = j
        }
        if (spans.isEmpty()) return null
        val recent = spans.takeLast(20).sorted()
        val mid = recent.size / 2
        val median = if (recent.size % 2 == 1) recent[mid] else (recent[mid - 1] + recent[mid]) / 2
        return median.roundToInt() to spans.size
    }

    /**
     * The health figure and where it came from, best source first: the phone's own figure, Veyl's measurement
     * (two or more spans), then a first estimate (one span, or a single reading at 50 % or more).
     */
    fun reading(systemSoh: Int?, samples: List<BatterySample>, nowCounterUah: Long?, level: Int, designMah: Int?): HealthReading {
        val measured = measuredFullMah(samples)
        val single = nowCounterUah?.takeIf { level in 50..100 }?.let { (it / 1000.0 / (level / 100.0)).roundToInt() }
            ?.takeIf { it in MIN_MAH..MAX_MAH }
        fun pct(full: Int?) = maxCapacityPercent(full, designMah)
        return when {
            systemSoh != null && systemSoh in 1..100 -> HealthReading(systemSoh, measured?.first ?: single, HealthSource.SYSTEM, measured?.second ?: 0)
            measured != null && measured.second >= 2 -> HealthReading(pct(measured.first), measured.first, HealthSource.MEASURED, measured.second)
            measured != null -> HealthReading(pct(measured.first), measured.first, HealthSource.ESTIMATE, 1)
            single != null -> HealthReading(pct(single), single, HealthSource.ESTIMATE, 0)
            else -> HealthReading(null, null, HealthSource.NONE, 0)
        }
    }

    fun word(p: Int): String = when { p >= 90 -> "Excellent"; p >= 80 -> "Good"; p >= 70 -> "Fair"; else -> "Replace soon" }

    /** Full discharge cycles counted from Veyl's own samples (sum of unplugged drops / 100). */
    fun cycles(samples: List<BatterySample>): Double = samples.sortedBy { it.time }.zipWithNext()
        .filter { (a, b) -> !a.plugged && !b.plugged && b.level < a.level }
        .sumOf { (a, b) -> (a.level - b.level).toDouble() } / 100.0
}

package app.veyl.core

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private const val MIN = 60_000L
private const val HOUR = 3_600_000L

private fun isBackground(e: Event) = e.kind == "access" && e.key.contains(":BACKGROUND:")

// ---------------------------------------------------------------- Night Guard

enum class NightVerdict { NORMAL, MODERATE, HEAVY, CHARGING }

data class NightReport(
    val start: Long, val end: Long, val charging: Boolean,
    val dropPercent: Int?, val perHour: Double?,
    val backgroundAccesses: Int, val apps: List<String>, val verdict: NightVerdict,
)

/** What the phone did while you slept: battery lost, and which apps touched private data in the background. */
object NightGuard {
    fun summarize(samples: List<BatterySample>, events: List<Event>, start: Long, end: Long): NightReport? {
        val w = samples.filter { it.time in start..end }.sortedBy { it.time }
        if (w.size < 2) return null
        val acc = events.filter { isBackground(it) && it.time in start..end }.sortedBy { it.time }
        val apps = acc.mapNotNull { it.pkg }.distinct()
        if (w.any { it.plugged }) return NightReport(start, end, true, null, null, acc.size, apps, NightVerdict.CHARGING)
        val drop = (w.first().level - w.last().level).coerceAtLeast(0)
        val hours = (w.last().time - w.first().time).toDouble() / HOUR
        val perHour = if (hours > 0) drop / hours else 0.0
        val verdict = when { perHour <= 1.0 -> NightVerdict.NORMAL; perHour <= 2.0 -> NightVerdict.MODERATE; else -> NightVerdict.HEAVY }
        return NightReport(start, end, false, drop, perHour, acc.size, apps, verdict)
    }

    /** The most recent 00:00–06:00 window that has fully passed. */
    fun lastNight(now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val six = today.atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        val end = if (now >= six) six else today.minusDays(1).atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        return end - 6 * HOUR to end
    }
}

// ---------------------------------------------------------------- Heat Detective

data class HeatMoment(val start: Long, val end: Long, val peakC: Double, val charging: Boolean, val suspects: List<String>)

/** Finds the times the battery ran hot and the apps that were busy around then. */
object HeatDetective {
    const val HOT_C = 40.0
    private const val MAX_GAP = 45 * MIN
    private const val AROUND = 15 * MIN

    /** Newest first. */
    fun moments(samples: List<BatterySample>, events: List<Event>, threshold: Double = HOT_C): List<HeatMoment> {
        val runs = mutableListOf<MutableList<BatterySample>>()
        var prev: BatterySample? = null
        for (x in samples.sortedBy { it.time }) {
            if (x.tempC >= threshold) {
                val p = prev
                if (p != null && p.tempC >= threshold && x.time - p.time <= MAX_GAP) runs.last() += x else runs += mutableListOf(x)
            }
            prev = x
        }
        return runs.map { r ->
            val a = r.first().time; val b = r.last().time
            val suspects = events.filter { it.pkg != null && it.time in (a - AROUND)..(b + AROUND) }
                .groupingBy { it.pkg!! }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
            HeatMoment(a, b, r.maxOf { it.tempC }, r.any { it.plugged }, suspects)
        }.sortedByDescending { it.start }
    }
}

// ---------------------------------------------------------------- Battery Life Score

data class Habits(val score: Int, val heatPct: Int, val fullChargePct: Int, val deepPct: Int)

/** How your charging habits treat the battery, and when it will likely reach 80 % capacity. */
object LifeScore {
    const val MIN_SAMPLES = 24 // ~6 hours of 15-minute checks
    /** Typical lithium-ion wear: 80 % after roughly 800 full cycles. */
    const val TYPICAL_WEAR_PER_CYCLE = 20.0 / 800

    fun habits(samples: List<BatterySample>): Habits? {
        if (samples.size < MIN_SAMPLES) return null
        val n = samples.size.toDouble()
        val heat = (samples.count { it.tempC >= HeatDetective.HOT_C } * 100 / n).roundToInt()
        val plugged = samples.filter { it.plugged }
        val full = if (plugged.isEmpty()) 0 else (plugged.count { it.level >= 95 } * 100.0 / plugged.size).roundToInt()
        val deep = (samples.count { it.level <= 15 } * 100 / n).roundToInt()
        val penalty = minOf(35.0, heat * 1.4) + minOf(25.0, full * 0.25) + minOf(25.0, deep * 1.0)
        return Habits((100 - penalty).roundToInt().coerceIn(0, 100), heat, full, deep)
    }

    /**
     * Months until maximum capacity reaches 80 %, from this phone's own wear per cycle when the
     * cycle count is known, otherwise from typical wear. Null when usage is unknown.
     */
    fun monthsTo80(maxCapacity: Int?, cycles: Int?, cyclesPerDay: Double): Double? {
        if (maxCapacity == null) return null
        if (maxCapacity <= 80) return 0.0
        if (cyclesPerDay <= 0) return null
        val own = if (cycles != null && cycles >= 20 && maxCapacity < 100) (100.0 - maxCapacity) / cycles else null
        val wear = own ?: TYPICAL_WEAR_PER_CYCLE
        val days = (maxCapacity - 80) / wear / cyclesPerDay
        return days / 30.44
    }
}

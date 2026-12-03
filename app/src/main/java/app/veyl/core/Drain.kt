package app.veyl.core

import kotlin.math.abs

/** Each app's battery use since the last full charge (mAh, from Android's battery stats) at one moment. */
data class PowerSnapshot(val time: Long, val mah: Map<String, Double>)

/** Battery one app used in a window and its share of everything the apps used then. */
data class AppDrain(val pkg: String, val mah: Double, val share: Double)

/** A stretch where the battery fell unusually fast while unplugged. */
data class DrainSpike(val start: Long, val end: Long, val drop: Int, val perHour: Double)

/** An app using far more battery than it normally does at this hour. */
data class UnusualUse(val pkg: String, val mah: Double, val typical: Double, val ratio: Double)

/**
 * Which apps used the battery in a window. Android has no per-app wakeup count, so Veyl reads each app's
 * cumulative use at every check and adds up the differences between consecutive readings.
 */
object DrainAttribution {
    fun window(snapshots: List<PowerSnapshot>, start: Long, end: Long): List<AppDrain> {
        val sorted = snapshots.sortedBy { it.time }
        val first = sorted.indexOfLast { it.time <= start }.takeIf { it >= 0 } ?: sorted.indexOfFirst { it.time >= start }
        if (first < 0) return emptyList()
        val inWindow = sorted.subList(first, sorted.size).takeWhile { it.time <= end }
        if (inWindow.size < 2) return emptyList()
        val total = HashMap<String, Double>()
        inWindow.zipWithNext { a, b ->
            // Android restarts the counters after a full charge: then the new values are this step's use.
            val reset = b.mah.values.sum() < a.mah.values.sum() * 0.9
            for ((pkg, now) in b.mah) {
                val d = if (reset) now else a.mah[pkg]?.let { (now - it).coerceAtLeast(0.0) } ?: 0.0
                if (d > 0) total.merge(pkg, d, Double::plus)
            }
        }
        val sum = total.values.sum()
        return total.entries.sortedByDescending { it.value }.map { AppDrain(it.key, it.value, if (sum > 0) it.value / sum else 0.0) }
    }
}

object DrainSpikes {
    private const val MAX_GAP = 45 * 60_000L

    /** Unplugged stretches losing at least [minPerHour] %/h and [minDrop] % in total, newest first. */
    fun find(samples: List<BatterySample>, minPerHour: Double = 8.0, minDrop: Int = 4): List<DrainSpike> {
        val s = samples.sortedBy { it.time }
        val out = ArrayList<DrainSpike>()
        var runStart = -1
        fun close(endIdx: Int) {
            if (runStart < 0) return
            val a = s[runStart]; val b = s[endIdx]
            val drop = a.level - b.level
            val hours = (b.time - a.time) / 3_600_000.0
            if (drop >= minDrop && hours > 0) out += DrainSpike(a.time, b.time, drop, drop / hours)
            runStart = -1
        }
        for (i in 1 until s.size) {
            val a = s[i - 1]; val b = s[i]
            val dt = b.time - a.time
            val fast = !a.plugged && !b.plugged && dt in 1..MAX_GAP &&
                (a.level - b.level) / (dt / 3_600_000.0) >= minPerHour
            if (fast) { if (runStart < 0) runStart = i - 1 } else close(i - 1)
        }
        close(s.size - 1)
        return out.sortedByDescending { it.start }
    }
}

/**
 * On-device statistical baseline, no ML library and no data leaving the phone: an app's use in the last hour is
 * compared with the same clock hour on previous days (median and median absolute deviation, a robust z-score).
 */
object UsageBaseline {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    const val MIN_DAYS = 5
    const val MIN_MAH = 20.0
    const val MIN_RATIO = 3.0
    const val MIN_Z = 3.5

    fun findUnusual(snapshots: List<PowerSnapshot>, now: Long, maxDays: Int = 14): List<UnusualUse> {
        val sorted = snapshots.sortedBy { it.time }
        fun covered(start: Long, end: Long) = sorted.any { it.time <= start } && sorted.any { it.time in (end - 16 * 60_000L)..end }
        fun use(start: Long, end: Long) = DrainAttribution.window(sorted, start, end).associate { it.pkg to it.mah }
        if (!covered(now - HOUR, now)) return emptyList()
        val recent = use(now - HOUR, now)
        val days = (1..maxDays).map { d -> now - d * DAY }.filter { covered(it - HOUR, it) }.map { use(it - HOUR, it) }
        if (days.size < MIN_DAYS) return emptyList()
        return recent.mapNotNull { (pkg, mah) -> judge(pkg, mah, days.map { it[pkg] ?: 0.0 }) }.sortedByDescending { it.ratio }
    }

    fun judge(pkg: String, recent: Double, history: List<Double>): UnusualUse? {
        if (history.size < MIN_DAYS || recent < MIN_MAH) return null
        val med = median(history)
        val mad = maxOf(median(history.map { abs(it - med) }), 0.1 * med, 1.0)
        val z = (recent - med) / (1.4826 * mad)
        val ratio = if (med > 0) recent / med else Double.POSITIVE_INFINITY
        return if (z >= MIN_Z && ratio >= MIN_RATIO) UnusualUse(pkg, recent, med, ratio) else null
    }

    private fun median(v: List<Double>): Double {
        val s = v.sorted(); val n = s.size
        return if (n == 0) 0.0 else if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }
}

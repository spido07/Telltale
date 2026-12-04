package app.veyl.core

/** One live charging-power reading. */
data class PowerReading(val time: Long, val watts: Double)

enum class ChargeSpeed { FAST, NORMAL, SLOW, VERY_SLOW }

/** [speed] is null while still measuring or when the phone is slowing the charge on purpose ([limited]). */
data class ChargerVerdict(val speed: ChargeSpeed?, val limited: Boolean, val peakW: Double)

/** How good the charger and cable are, judged from a short run of live power readings. */
object ChargerCheck {
    const val WARM_UP_MS = 5_000L
    const val MEASURE_MS = 20_000L
    const val LIMIT_LEVEL = 80
    const val LIMIT_TEMP = 40.0

    fun speedOf(w: Double): ChargeSpeed = when {
        w >= 15.0 -> ChargeSpeed.FAST
        w >= 7.5 -> ChargeSpeed.NORMAL
        w >= 2.5 -> ChargeSpeed.SLOW
        else -> ChargeSpeed.VERY_SLOW
    }

    /** [readings] are the ones taken since the phone was plugged in. */
    fun verdict(readings: List<PowerReading>, level: Int, tempC: Double): ChargerVerdict {
        val peak = readings.maxOfOrNull { it.watts } ?: 0.0
        if (level >= LIMIT_LEVEL || tempC >= LIMIT_TEMP) return ChargerVerdict(null, true, peak)
        if (readings.isEmpty()) return ChargerVerdict(null, false, 0.0)
        val start = readings.minOf { it.time }
        if (readings.maxOf { it.time } - start < MEASURE_MS) return ChargerVerdict(null, false, peak)
        val settled = readings.filter { it.time >= start + WARM_UP_MS }.map { it.watts }.sorted()
        val median = settled[settled.size / 2]
        return ChargerVerdict(speedOf(median), false, peak)
    }
}

package app.veyl.core

/** How long the battery lasts, or how long until it is charged, from the live current and the usual pace. */
object TimeLeft {
    private const val HOUR = 3_600_000.0
    private const val LIVE_WEIGHT = 0.3

    /** Battery use in percent per hour: live drain blended with the usual pace, or whichever is known. */
    fun pacePerHour(liveMa: Int?, fullMah: Int?, usualPerHour: Double?): Double? {
        val live = if (liveMa != null && liveMa > 0 && fullMah != null && fullMah > 0) liveMa * 100.0 / fullMah else null
        val usual = usualPerHour?.takeIf { it > 0 }
        return when {
            live != null && usual != null -> LIVE_WEIGHT * live + (1 - LIVE_WEIGHT) * usual
            else -> live ?: usual
        }
    }

    /** Time until the battery falls from [level] to [target] at [pacePerHour]. */
    fun untilLevel(level: Int, target: Int, pacePerHour: Double?): Long? {
        if (pacePerHour == null || pacePerHour <= 0) return null
        if (level <= target) return 0L
        return ((level - target) / pacePerHour * HOUR).toLong()
    }

    /** Time to charge from [level] to [target] at [chargeMa]. */
    fun chargeTo(level: Int, target: Int, chargeMa: Int?, fullMah: Int?): Long? {
        if (chargeMa == null || chargeMa <= 0 || fullMah == null || fullMah <= 0 || level >= target) return null
        return ((target - level) / 100.0 * fullMah / chargeMa * HOUR).toLong()
    }

    /** Time to 100 %: full speed up to 80 %, half speed after (phones slow down near full). */
    fun chargeFull(level: Int, chargeMa: Int?, fullMah: Int?): Long? {
        if (chargeMa == null || chargeMa <= 0 || fullMah == null || fullMah <= 0 || level >= 100) return null
        val fast = chargeTo(level, 80, chargeMa, fullMah) ?: 0L
        val slow = chargeTo(maxOf(level, 80), 100, chargeMa / 2, fullMah) ?: 0L
        return fast + slow
    }
}

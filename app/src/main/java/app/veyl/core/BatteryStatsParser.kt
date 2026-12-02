package app.veyl.core

/** Per-app battery use from `dumpsys batterystats --charged` (the "Estimated power use" section). */
object BatteryStatsParser {
    data class Result(val capacityMah: Int?, val appUsage: List<Pair<Int, Double>>) // (uid, mAh), largest first

    private val capacity = Regex("""^\s*Capacity: (\d+)""", RegexOption.MULTILINE)
    private val appUid = Regex("""^  UID u(\d+)a(\d+): ([\d.]+)""", RegexOption.MULTILINE)

    fun parse(text: String): Result {
        val cap = capacity.find(text)?.groupValues?.get(1)?.toIntOrNull()
        val apps = appUid.findAll(text).mapNotNull { m ->
            val user = m.groupValues[1].toInt(); val app = m.groupValues[2].toInt()
            val mah = m.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
            (user * 100_000 + 10_000 + app) to mah
        }.distinctBy { it.first }.sortedByDescending { it.second }.toList()
        return Result(cap, apps)
    }
}

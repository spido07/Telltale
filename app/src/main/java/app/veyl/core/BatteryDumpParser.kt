package app.veyl.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Reads Samsung's battery counters from `dumpsys battery`; missing fields stay null. */
object BatteryDumpParser {
    private val asoc = Regex("""mSavedBatteryAsoc:\s*\[?(\d+)""")
    private val firstUse = Regex("""FirstUseDate:\s*\[?(\d{8})""")
    private val maxTemp = Regex("""mSavedBatteryMaxTemp:\s*\[?(-?\d+)""")

    fun parse(text: String): BatteryHealth = BatteryHealth(
        healthPercent = asoc.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..100 },
        firstUseDate = firstUse.find(text)?.groupValues?.get(1)?.let {
            runCatching { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
        },
        maxTempC = maxTemp.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let { it / 10.0 },
    )
}

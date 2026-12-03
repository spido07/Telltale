package app.veyl.core

import kotlin.math.roundToInt

/**
 * "Today's brief": a short plain-language summary of the day, written on the phone from Veyl's own records
 * (rules over today's events and the battery). Nothing is sent anywhere and no model is downloaded.
 */
object DailyBrief {
    private val APP_KINDS = setOf("install", "update")
    private val PERM_KINDS = setOf("grant", "revoke", "special_on", "special_off")

    fun build(today: List<Event>, battery: BatterySample?, chargeBy: Long?, labelOf: (String) -> String, clock: (Long) -> String): List<String> {
        val out = ArrayList<String>()

        val alerts = today.filter { it.severity == Severity.ALERT }
        if (alerts.isEmpty()) out += "No app touched your private data in the background today."
        else {
            val top = alerts.filter { it.pkg != null }.groupBy { it.pkg!! }.maxByOrNull { it.value.size }
            val what = top?.value?.mapNotNull(::dataType)?.distinct()?.take(3).orEmpty()
            val detail = if (what.isEmpty()) "" else " (${what.joinToString(", ")})"
            out += when {
                top == null -> "${alerts.size} alert${if (alerts.size == 1) "" else "s"} today."
                alerts.size == 1 -> "1 alert today, from ${labelOf(top.key)}$detail."
                top.value.size == alerts.size -> "${alerts.size} alerts today, all from ${labelOf(top.key)}$detail."
                else -> "${alerts.size} alerts today. ${labelOf(top.key)} caused ${top.value.size} of them$detail."
            }
        }

        val apps = today.count { it.kind in APP_KINDS }
        val perms = today.count { it.kind in PERM_KINDS }
        if (apps + perms > 0) out += listOfNotNull(
            apps.takeIf { it > 0 }?.let { "$it app${if (it == 1) "" else "s"} installed or updated" },
            perms.takeIf { it > 0 }?.let { "$it permission change${if (it == 1) "" else "s"}" },
        ).joinToString(" and ") + "."

        val unusual = today.filter { it.kind == "unusual_use" }.maxByOrNull { it.time }
        out += when {
            unusual?.pkg != null -> "${labelOf(unusual.pkg)} used unusually much battery this hour."
            battery != null && battery.tempC >= 40.0 -> "The battery is hot (${battery.tempC.roundToInt()} °C). Let it cool before heavy use."
            battery?.plugged == true -> "Charging now, at ${battery.level}%."
            chargeBy != null -> "At your usual pace, charge by ${clock(chargeBy)}."
            else -> null
        } ?: return out.take(3)
        // Keep the battery line even when there are many privacy facts: at most three sentences in all.
        return if (out.size > 3) listOf(out[0], out[1], out.last()) else out
    }

    /** "Instagram used your microphone in the background" -> "microphone". */
    private fun dataType(e: Event): String? =
        Regex("""\byour ([a-z ]+?) (?:in the background|while)""").find(e.title)?.groupValues?.get(1)
}

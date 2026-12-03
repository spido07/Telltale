package app.veyl.core

/** The last links Veyl checked, kept on the phone so the Link Guard screen can show them again. */
object LinkLog {
    const val MAX = 30

    data class Entry(val url: String, val host: String, val level: LinkLevel, val time: Long)

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun add(log: List<Entry>, verdicts: List<LinkVerdict>, now: Long): List<Entry> {
        val fresh = verdicts.map { Entry(clean(it.url.take(500)), clean(it.host), it.level, now) }
        val urls = fresh.map { it.url }.toSet()
        return (fresh.distinctBy { it.url } + log.filter { it.url !in urls }).take(MAX)
    }

    /** One line per entry: level, time, host, url (tabs and line breaks are removed from the text first). */
    fun encode(log: List<Entry>): String = log.joinToString("\n") { "${it.level.name}\t${it.time}\t${it.host}\t${it.url}" }

    fun decode(s: String?): List<Entry> = s.orEmpty().lineSequence().mapNotNull { line ->
        val p = line.split('\t', limit = 4)
        if (p.size < 4) return@mapNotNull null
        val level = runCatching { LinkLevel.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
        Entry(p[3], p[2], level, p[1].toLongOrNull() ?: return@mapNotNull null)
    }.toList()
}

package app.veyl.core

/** One app and every kind of private data it can reach. */
data class AppAccess(val pkg: String, val label: String, val kinds: List<AccessKind>, val allTheTime: Boolean, val system: Boolean)

/** An app worth a second look. [unusedDays]: not opened for this long (60 = not in the last 60 days); null = flagged for location all the time only. */
data class ReviewItem(val app: AppAccess, val unusedDays: Int?)

object AccessReview {
    private const val DAY = 86_400_000L
    const val UNUSED_DAYS = 30
    const val WINDOW_DAYS = 60

    fun byApp(m: Map<AccessKind, List<AccessEntry>>): List<AppAccess> {
        val by = LinkedHashMap<String, MutableList<Pair<AccessKind, AccessEntry>>>()
        for (k in AccessKind.entries) for (e in m[k].orEmpty()) by.getOrPut(e.pkg) { ArrayList() } += k to e
        return by.map { (pkg, list) ->
            val first = list.first().second
            AppAccess(pkg, first.label, list.map { it.first }, list.any { it.second.allTheTime }, first.system)
        }.sortedWith(compareBy<AppAccess> { it.system }.thenByDescending { it.kinds.size }.thenBy { it.label.lowercase() })
    }

    /** User apps holding private-data access they don't seem to need. [lastUsed] null = no usage access, so only location-all-the-time is judged. */
    fun worthReviewing(m: Map<AccessKind, List<AccessEntry>>, lastUsed: Map<String, Long>?, now: Long): List<ReviewItem> =
        byApp(m).filterNot { it.system }.mapNotNull { a ->
            val unused = lastUsed?.let { lu ->
                val t = lu[a.pkg] ?: return@let WINDOW_DAYS
                ((now - t) / DAY).toInt().takeIf { it >= UNUSED_DAYS }
            }
            if (unused == null && !a.allTheTime) null else ReviewItem(a, unused)
        }.sortedByDescending { it.unusedDays ?: 0 }
}

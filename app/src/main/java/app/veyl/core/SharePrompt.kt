package app.veyl.core

/** One step from Android's usage history: a screen opening or closing, or a foreground service starting. */
data class UsageStep(val time: Long, val kind: Kind, val pkg: String, val cls: String) {
    enum class Kind { RESUMED, PAUSED, SERVICE_START }
}

/**
 * Finds screen recording and sharing without any special permission. Before an app can capture the screen, Android
 * itself asks "Start recording or casting?", and that prompt is a screen in the usage history. The app in front when it
 * opened is the one asking. The answer is not recorded, so a start counts as proven only when the app's screen-share
 * service starts, a new display appears (many apps capture into one), Android changes the app's access (see
 * [ScreenWatch.withoutShareOverlay]), or another app opens after "share one app"; anything else is reported as a request, not as a fact.
 */
object SharePrompt {
    private const val SELECTOR = "MediaProjectionAppSelectorActivity"
    private const val NEXT_MS = 2_000L // the "which app?" screen follows the prompt at once
    private const val PROOF_MS = 5_000L // how long after the prompt a start can still show up

    /**
     * [prompt]: the prompt's component on this phone, as "package/class". [home]: launcher and system bars, never the app
     * asking. [displays]: when new displays appeared. [changes]: apps whose
     * access Android just changed, and when. [shares]: whether an app's service is declared for screen sharing.
     */
    fun find(steps: List<UsageStep>, prompt: String, home: Set<String>, now: Long, displays: List<Long> = emptyList(),
             changes: List<Pair<String, Long>> = emptyList(), shares: (String, String) -> Boolean): List<ScreenCapture> {
        val s = steps.sortedBy { it.time }
        val ui = prompt.substringBefore('/')
        fun UsageStep.isPrompt() = pkg == ui && cls == prompt.substringAfter('/')
        fun UsageStep.isDialog() = isPrompt() || (pkg == ui && cls.endsWith(SELECTOR))
        val out = ArrayList<ScreenCapture>()
        var i = 0
        var last: ScreenCapture? = null // the previous prompt, until it is clear that no second try followed at once
        while (i < s.size) {
            val open = s[i]
            if (open.kind != UsageStep.Kind.RESUMED || !open.isPrompt()) { i++; continue }
            val before = s.subList(0, i).lastOrNull { it.kind != UsageStep.Kind.SERVICE_START && !it.isDialog() }?.pkg?.takeIf { it !in home }
            // Follow the prompt, and the app choice after it, until the last of them closes.
            var end: UsageStep? = null
            var j = i + 1
            while (j < s.size && (end == null || s[j].time <= end.time + NEXT_MS)) {
                if (s[j].isDialog()) end = if (s[j].kind == UsageStep.Kind.PAUSED) s[j] else null
                j++
            }
            if (end == null) { i = j; continue } // still open
            val after = s.filter { it.time >= end.time && it.time <= end.time + PROOF_MS && !it.isDialog() }
            val service = after.firstOrNull { it.kind == UsageStep.Kind.SERVICE_START && (before == null || it.pkg == before) && shares(it.pkg, it.cls) }
            val next = after.firstOrNull { it.kind == UsageStep.Kind.RESUMED }?.pkg
            val choseApp = end.cls.endsWith(SELECTOR) && next != null && next != before && next !in home
            val soon = end.time..(end.time + PROOF_MS)
            val started = service != null || choseApp || displays.any { it in soon } || changes.any { (p, t) -> p == before && t in soon }
            // Backing out and asking again at once is one act: only the last try counts.
            last?.let { if (!it.started && it.pkg == before && open.time <= it.time + PROOF_MS) out.remove(it) }
            last = ScreenCapture(before ?: service?.pkg, end.time, started, open.time)
            if (started || now >= end.time + PROOF_MS) out += last
            i = s.indexOf(end) + 1
        }
        return out
    }
}

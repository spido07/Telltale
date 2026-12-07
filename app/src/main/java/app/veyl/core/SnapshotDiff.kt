package app.veyl.core

/**
 * Compares two app snapshots and describes what changed. Permission changes of built-in system apps are
 * recorded but kept quiet (Normal): the phone grants those itself, often during updates, so they are noise.
 */
object SnapshotDiff {
    private const val SYSTEM_NOTE = " (built-in system app)"

    fun diff(old: Map<String, AppSnapshot>?, new: Map<String, AppSnapshot>, now: Long, isSystem: (String) -> Boolean = { false }): List<Event> {
        if (old == null) return listOf(
            Event(now, Severity.NORMAL, "baseline", null, "Telltale checked your ${new.size} apps",
                "From now on, every change is recorded here.", "baseline")
        )
        val out = ArrayList<Event>()
        for ((pkg, n) in new) {
            val o = old[pkg]
            if (o == null) {
                val trusted = Rules.isTrustedInstaller(n.installer)
                out += Event(now, if (trusted) Severity.NOTICE else Severity.ALERT, "install", pkg,
                    "${n.label} was installed from ${Rules.installerName(n.installer)}",
                    "Version ${n.versionName ?: n.versionCode}. Installer: ${n.installer ?: "unknown"}.",
                    "install:$pkg:${n.versionCode}:$now")
                continue
            }
            if (n.versionCode != o.versionCode) {
                out += Event(now, Severity.NORMAL, "update", pkg,
                    "${n.label} updated ${o.versionName ?: o.versionCode} → ${n.versionName ?: n.versionCode}",
                    "Version code ${o.versionCode} → ${n.versionCode}.", "update:$pkg:${o.versionCode}:${n.versionCode}")
            }
            val sys = isSystem(pkg)
            permChanges(n, o, now, out, sys)
            specialChanges(n, o, now, out, sys)
        }
        for ((pkg, o) in old) if (pkg !in new) {
            out += Event(now, Severity.NORMAL, "uninstall", pkg, "${o.label} was uninstalled", "", "uninstall:$pkg:$now")
        }
        return out
    }

    private fun permChanges(n: AppSnapshot, o: AppSnapshot, now: Long, out: MutableList<Event>, sys: Boolean) {
        val gained = (n.granted - o.granted).filter { Rules.friendlyPermission(it) != null }
        val lost = (o.granted - n.granted).filter { Rules.friendlyPermission(it) != null }
        gained.groupBy { Rules.friendlyPermission(it)!! }.forEach { (name, perms) ->
            val sev = if (sys) Severity.NORMAL else Severity.NOTICE
            out += Event(now, sev, "grant", n.pkg, "${n.label} can now use your ${if (name == "background location") "location all the time" else name}",
                perms.joinToString { it.substringAfterLast('.') } + if (sys) SYSTEM_NOTE else "", "grant:${n.pkg}:$name:$now")
        }
        if (lost.isNotEmpty()) {
            val names = lost.map { Rules.friendlyPermission(it)!! }.distinct()
            val title = if (lost.size == 1) "${n.label} lost access to your ${names[0]}"
            else "${n.label} lost ${lost.size} permissions — " + names.take(4).joinToString(", ") + if (names.size > 4) "…" else ""
            out += Event(now, Severity.NORMAL, "revoke", n.pkg, title,
                lost.joinToString { it.substringAfterLast('.') }, "revoke:${n.pkg}:$now")
        }
    }

    private fun specialChanges(n: AppSnapshot, o: AppSnapshot, now: Long, out: MutableList<Event>, sys: Boolean) {
        for (id in n.special - o.special) {
            val (what, alert) = Rules.SPECIAL[id] ?: (id to false)
            val sev = when { sys -> Severity.NORMAL; alert -> Severity.ALERT; else -> Severity.NOTICE }
            out += Event(now, sev, "special_on", n.pkg, "${n.label} was given $what", id + if (sys) SYSTEM_NOTE else "", "special_on:${n.pkg}:$id:$now")
        }
        for (id in o.special - n.special) {
            val (what, _) = Rules.SPECIAL[id] ?: (id to false)
            out += Event(now, Severity.NORMAL, "special_off", n.pkg, "${n.label} lost $what", id, "special_off:${n.pkg}:$id:$now")
        }
    }
}

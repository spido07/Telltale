package app.veyl.core

/** Compares two app snapshots and describes what changed. */
object SnapshotDiff {
    fun diff(old: Map<String, AppSnapshot>?, new: Map<String, AppSnapshot>, now: Long): List<Event> {
        if (old == null) return listOf(
            Event(now, Severity.NORMAL, "baseline", null, "Veyl started watching ${new.size} apps",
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
            permChanges(n, o, now, out)
            specialChanges(n, o, now, out)
        }
        for ((pkg, o) in old) if (pkg !in new) {
            out += Event(now, Severity.NORMAL, "uninstall", pkg, "${o.label} was uninstalled", "", "uninstall:$pkg:$now")
        }
        return out
    }

    private fun permChanges(n: AppSnapshot, o: AppSnapshot, now: Long, out: MutableList<Event>) {
        val gained = (n.granted - o.granted).filter { Rules.friendlyPermission(it) != null }
        val lost = (o.granted - n.granted).filter { Rules.friendlyPermission(it) != null }
        gained.groupBy { Rules.friendlyPermission(it)!! }.forEach { (name, perms) ->
            val sev = Severity.NOTICE
            out += Event(now, sev, "grant", n.pkg, "${n.label} was given access to your $name",
                perms.joinToString { it.substringAfterLast('.') }, "grant:${n.pkg}:$name:$now")
        }
        if (lost.isNotEmpty()) {
            val names = lost.map { Rules.friendlyPermission(it)!! }.distinct()
            val title = if (lost.size == 1) "${n.label} lost access to your ${names[0]}"
            else "${n.label} lost ${lost.size} permissions — " + names.take(4).joinToString(", ") + if (names.size > 4) "…" else ""
            out += Event(now, Severity.NORMAL, "revoke", n.pkg, title,
                lost.joinToString { it.substringAfterLast('.') }, "revoke:${n.pkg}:$now")
        }
    }

    private fun specialChanges(n: AppSnapshot, o: AppSnapshot, now: Long, out: MutableList<Event>) {
        for (id in n.special - o.special) {
            val (what, alert) = Rules.SPECIAL[id] ?: (id to false)
            out += Event(now, if (alert) Severity.ALERT else Severity.NOTICE, "special_on", n.pkg,
                "${n.label} was given $what", id, "special_on:${n.pkg}:$id:$now")
        }
        for (id in o.special - n.special) {
            val (what, _) = Rules.SPECIAL[id] ?: (id to false)
            out += Event(now, Severity.NORMAL, "special_off", n.pkg, "${n.label} lost $what", id, "special_off:${n.pkg}:$id:$now")
        }
    }
}

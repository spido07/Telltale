package app.veyl.alert

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.veyl.data.VeylDb
import app.veyl.work.CheckRunner
import app.veyl.work.Checks
import java.time.LocalDate

/** The user's notification choices, kept in the app's private preferences (never backed up). */
class NotifySettings(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("notify", Context.MODE_PRIVATE)

    fun load(): NotifyPrefs {
        val d = NotifyPrefs()
        val saved = sp.getStringSet("enabled", null)?.mapNotNull { n -> NotifyCategory.entries.firstOrNull { it.name == n } }?.toSet()
        // "New permissions" arrived in 1.5: choices saved before it existed get it switched on once.
        var enabled = if (saved != null && !sp.getBoolean(PERM_CAT_SEEN, false)) saved + NotifyCategory.PERMISSION else saved
        // Location warnings are on by default from 2.0: choices saved before then get them switched on once.
        if (enabled != null && !sp.getBoolean(LOC_CAT_SEEN, false)) enabled = enabled + NotifyCategory.LOCATION
        // Screen recording & sharing warnings arrived later: choices saved before then get them switched on once.
        if (enabled != null && !sp.getBoolean(SCREEN_CAT_SEEN, false)) enabled = enabled + NotifyCategory.SCREEN
        return NotifyPrefs(
            enabled = enabled ?: d.enabled,
            mutedApps = sp.getStringSet("muted", emptySet())!!.toSet(),
            quietEnabled = sp.getBoolean("quiet_on", d.quietEnabled),
            quietStart = sp.getInt("quiet_start", d.quietStart),
            quietEnd = sp.getInt("quiet_end", d.quietEnd),
            expectedAdded = sp.getStringSet("expected_added", emptySet())!!.toSet(),
            expectedRemoved = sp.getStringSet("expected_removed", emptySet())!!.toSet(),
        )
    }

    fun save(p: NotifyPrefs) {
        sp.edit().putStringSet("enabled", p.enabled.map { it.name }.toSet()).putStringSet("muted", p.mutedApps)
            .putBoolean(PERM_CAT_SEEN, true).putBoolean(LOC_CAT_SEEN, true).putBoolean(SCREEN_CAT_SEEN, true).putBoolean("quiet_on", p.quietEnabled).putInt("quiet_start", p.quietStart).putInt("quiet_end", p.quietEnd)
            .putStringSet("expected_added", p.expectedAdded).putStringSet("expected_removed", p.expectedRemoved)
            .remove("charge_low").remove("charge_high").remove("heat_limit").apply()
    }

    private companion object { const val PERM_CAT_SEEN = "perm_cat_seen"; const val LOC_CAT_SEEN = "loc_cat_seen"; const val SCREEN_CAT_SEEN = "screen_cat_seen" }

    fun mute(pkg: String) = save(load().let { it.copy(mutedApps = it.mutedApps + pkg) })

    fun expect(key: String) = save(load().let { it.copy(expectedAdded = it.expectedAdded + key, expectedRemoved = it.expectedRemoved - key) })

    /** "pkg:CATEGORY" keys already notified today; older days are dropped. */
    fun notifiedToday(): Set<String> =
        if (sp.getString("notified_day", null) == LocalDate.now().toString()) sp.getStringSet("notified", emptySet())!!.toSet() else emptySet()

    fun addNotified(keys: Set<String>) {
        if (keys.isEmpty()) return
        sp.edit().putString("notified_day", LocalDate.now().toString()).putStringSet("notified", notifiedToday() + keys).apply()
    }
}

/** "I expected this" button on an alert notification: this app's use of this kind of data becomes expected. */
class MuteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_PKG) ?: return
        NotifySettings(ctx).expect(key)
        ctx.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra(EXTRA_ID, 0))
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_ID = "id"
    }
}

/**
 * Backup for the 15-minute job: Samsung can pause JobScheduler jobs for hours. An inexact
 * allow-while-idle alarm wakes Veyl roughly every 15 minutes; it runs a check only if none ran recently.
 */
class BackupAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                runCatching { app.veyl.work.Scheduler.ensureRealTime(ctx) }
                val last = VeylDb.get(ctx).getLong(CheckRunner.LAST_CHECK)
                if (CheckGate.shouldRun(last, System.currentTimeMillis(), force = false)) runCatching { Checks.runOnce(ctx) }
            } finally {
                schedule(ctx)
                pending.finish()
            }
        }.start()
    }

    companion object {
        private const val INTERVAL_MS = 15 * 60_000L

        fun schedule(ctx: Context) {
            val am = ctx.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(ctx, 7001, Intent(ctx, BackupAlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + INTERVAL_MS, pi)
        }
    }
}

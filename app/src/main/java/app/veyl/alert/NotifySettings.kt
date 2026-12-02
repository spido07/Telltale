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
        val enabled = sp.getStringSet("enabled", null)?.mapNotNull { n -> NotifyCategory.entries.firstOrNull { it.name == n } }?.toSet()
        return NotifyPrefs(
            enabled = enabled ?: d.enabled,
            mutedApps = sp.getStringSet("muted", emptySet())!!.toSet(),
            quietEnabled = sp.getBoolean("quiet_on", d.quietEnabled),
            quietStart = sp.getInt("quiet_start", d.quietStart),
            quietEnd = sp.getInt("quiet_end", d.quietEnd),
        )
    }

    fun save(p: NotifyPrefs) {
        sp.edit().putStringSet("enabled", p.enabled.map { it.name }.toSet()).putStringSet("muted", p.mutedApps)
            .putBoolean("quiet_on", p.quietEnabled).putInt("quiet_start", p.quietStart).putInt("quiet_end", p.quietEnd).apply()
    }

    fun mute(pkg: String) = save(load().let { it.copy(mutedApps = it.mutedApps + pkg) })

    /** "pkg:CATEGORY" keys already notified today; older days are dropped. */
    fun notifiedToday(): Set<String> =
        if (sp.getString("notified_day", null) == LocalDate.now().toString()) sp.getStringSet("notified", emptySet())!!.toSet() else emptySet()

    fun addNotified(keys: Set<String>) {
        if (keys.isEmpty()) return
        sp.edit().putString("notified_day", LocalDate.now().toString()).putStringSet("notified", notifiedToday() + keys).apply()
    }
}

/** "Mute this app" button on an alert notification. */
class MuteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: return
        NotifySettings(ctx).mute(pkg)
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

package app.veyl.work

import android.app.Notification
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import app.veyl.R
import app.veyl.alert.Alerter
import app.veyl.data.VeylDb
import app.veyl.system.Collector

/** Runs one full check. Serialised so the job, real-time protection and the UI never overlap. */
object Checks {
    private val lock = Any()
    fun runOnce(ctx: Context): CheckResult = synchronized(lock) {
        val app = ctx.applicationContext
        val collector = Collector(app)
        val db = VeylDb.get(app)
        val result = CheckRunner(db, collector, System::currentTimeMillis).run()
        Alerter(app).onCheck(result)
        result
    }
}

object Scheduler {
    const val JOB_ID = 1001
    private const val PERIOD_MS = 15 * 60_000L

    fun ensureScheduled(ctx: Context) {
        app.veyl.alert.BackupAlarmReceiver.schedule(ctx)
        ensureRealTime(ctx)
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, CheckJobService::class.java))
            .setPeriodic(PERIOD_MS).setPersisted(true).build())
    }

    /**
     * Starts Real-time protection if it is not running (it is always on: after install, an app update, or when the
     * system stopped it). Called from app open, boot, update, the 15-minute job and the backup alarm. Veyl is
     * exempt from battery optimisation, which lets it start the service from the background.
     */
    fun ensureRealTime(ctx: Context) {
        if (FastModeService.running) return
        runCatching { ctx.startForegroundService(Intent(ctx, FastModeService::class.java)) }
            .onFailure { android.util.Log.w("VeylLive", "could not restart real-time protection: $it") }
    }
}

class CheckJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            runCatching { Scheduler.ensureRealTime(this) }
            runCatching { Checks.runOnce(this) }
            jobFinished(params, false)
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = false
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Scheduler.ensureScheduled(ctx) // also starts Real-time protection
    }
}

/**
 * Real-time protection, always on: a visible foreground service that keeps Veyl running so
 * [LiveWatch] hears permission changes the moment they happen, with a full check every minute as a safety net.
 */
class FastModeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            Thread { runCatching { Checks.runOnce(this@FastModeService) } }.start()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Alerter.ensureChannels(this)
        val n = Notification.Builder(this, Alerter.CH_WATCHING).setSmallIcon(R.drawable.ic_stat_veyl)
            .setContentTitle(getString(R.string.n_realtime_title)).setContentText(getString(R.string.n_realtime_text)).setOngoing(true).build()
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(7, n)
        running = true
        handler.removeCallbacks(tick); handler.post(tick)
        LiveWatch.start(this)
        SensorWatch.start(this)
        return START_STICKY
    }

    override fun onDestroy() { running = false; handler.removeCallbacks(tick); LiveWatch.stop(this); SensorWatch.stop(this); super.onDestroy() }

    companion object {
        const val TICK_MS = 60_000L
        @Volatile var running = false; private set
    }
    override fun onBind(intent: Intent?): IBinder? = null
}

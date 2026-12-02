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

/** Runs one full check. Serialised so the job, Fast mode and the UI never overlap. */
object Checks {
    private val lock = Any()
    fun runOnce(ctx: Context): CheckResult = synchronized(lock) {
        val app = ctx.applicationContext
        val collector = Collector(app)
        val result = CheckRunner(VeylDb.get(app), collector, System::currentTimeMillis).run()
        Alerter(app).onCheck(result, collector.battery())
        result
    }
}

object Scheduler {
    const val JOB_ID = 1001
    private const val PERIOD_MS = 15 * 60_000L

    fun ensureScheduled(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, CheckJobService::class.java))
            .setPeriodic(PERIOD_MS).setPersisted(true).build())
    }

    fun setFastMode(ctx: Context, on: Boolean) {
        VeylDb.get(ctx).setFlag(VeylDb.FAST_MODE, on)
        val i = Intent(ctx, FastModeService::class.java)
        if (on) ctx.startForegroundService(i) else ctx.stopService(i)
    }
}

class CheckJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            runCatching { Checks.runOnce(this) }
            jobFinished(params, false)
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = false
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Scheduler.ensureScheduled(ctx)
        if (VeylDb.get(ctx).getFlag(VeylDb.FAST_MODE, false)) Scheduler.setFastMode(ctx, true)
    }
}

/** Fast mode: a visible foreground service checking about every 2 minutes. */
class FastModeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            Thread { runCatching { Checks.runOnce(this@FastModeService) } }.start()
            handler.postDelayed(this, 2 * 60_000L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Alerter.ensureChannels(this)
        val n = Notification.Builder(this, Alerter.CH_WATCHING).setSmallIcon(R.drawable.ic_stat_veyl)
            .setContentTitle("Veyl is watching").setContentText("Fast mode: checking about every 2 minutes while the screen is on").setOngoing(true).build()
        startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        handler.removeCallbacks(tick); handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() { handler.removeCallbacks(tick); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}

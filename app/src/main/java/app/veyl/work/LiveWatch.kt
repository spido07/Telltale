package app.veyl.work

import android.app.AppOpsManager
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import app.veyl.core.Rules

/**
 * Instant detection while Real-time protection runs. Android calls Veyl the moment an app-op changes
 * (a permission granted or taken away) and, where the system lets Veyl see it, the moment an app starts using
 * the camera, microphone or location. Each call triggers a full check a moment later, so the alert arrives within
 * seconds instead of at the next timer. Nothing is polled here and nothing leaves the phone.
 */
object LiveWatch {
    private const val TAG = "VeylLive"
    private const val SETTLE_MS = 1_500L // several ops often change together; check once after they settle

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val modeListener = AppOpsManager.OnOpChangedListener { op, pkg -> poke("mode $op $pkg") }
    private var activeListener: Any? = null
    var activeWatching = false; private set

    @Synchronized fun start(ctx: Context) {
        if (thread != null) return
        val app = ctx.applicationContext
        val t = HandlerThread("veyl-live").also { it.start() }
        thread = t; handler = Handler(t.looper)
        val aom = app.getSystemService(AppOpsManager::class.java)
        val ops = (Rules.SENSITIVE_OPS.map { "android:" + it.lowercase() } +
            listOf(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, AppOpsManager.OPSTR_GET_USAGE_STATS)).distinct()
        var watched = 0
        for (op in ops) runCatching { aom.startWatchingMode(op, null, modeListener); watched++ }
            .onFailure { Log.w(TAG, "mode watch $op: $it") }
        // Seeing other apps start using an op needs a system-only permission on most phones; try, and fall back quietly.
        runCatching {
            val l = AppOpsManager.OnOpActiveChangedListener { op, _, pkg, active -> if (active) poke("active $op $pkg") }
            aom.startWatchingActive(ops.toTypedArray(), app.mainExecutor, l)
            activeListener = l; activeWatching = true
        }.onFailure { Log.i(TAG, "active watch unavailable: $it") }
        appCtx = app
        Log.i(TAG, "watching $watched ops for mode changes, active=$activeWatching")
    }

    @Synchronized fun stop(ctx: Context) {
        val aom = ctx.applicationContext.getSystemService(AppOpsManager::class.java)
        runCatching { aom.stopWatchingMode(modeListener) }
        (activeListener as? AppOpsManager.OnOpActiveChangedListener)?.let { runCatching { aom.stopWatchingActive(it) } }
        activeListener = null; activeWatching = false
        thread?.quitSafely(); thread = null; handler = null
    }

    private var appCtx: Context? = null
    private val check = Runnable { appCtx?.let { runCatching { Checks.runOnce(it) }.onFailure { e -> Log.w(TAG, "check failed", e) } } }

    private fun poke(why: String) {
        val h = handler ?: return
        Log.d(TAG, why)
        h.removeCallbacks(check)
        h.postDelayed(check, SETTLE_MS)
    }
}

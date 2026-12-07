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

    private const val SHARE_MS = 10_000L // Android has no callback for a screen share: look this often while the screen is on

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private val modeListener = AppOpsManager.OnOpChangedListener { op, pkg ->
        if (pkg != null) accessChanged = (accessChanged + (pkg to System.currentTimeMillis())).takeLast(20)
        poke("mode $op $pkg")
    }
    private var activeListener: Any? = null
    private var displayListener: android.hardware.display.DisplayManager.DisplayListener? = null
    private var debugObserver: android.database.ContentObserver? = null
    var activeWatching = false; private set
    /** When the latest new displays appeared: an app sharing the screen often captures into one. */
    @Volatile var displaysAdded = emptyList<Long>(); private set
    /** The apps whose access Android changed most recently, and when. */
    @Volatile var accessChanged = emptyList<Pair<String, Long>>(); private set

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
        // Casting or mirroring to a TV, and USB or wireless debugging being switched on: check at once, not at the next timer.
        runCatching {
            val l = object : android.hardware.display.DisplayManager.DisplayListener {
                override fun onDisplayAdded(id: Int) { displaysAdded = (displaysAdded + System.currentTimeMillis()).takeLast(20); poke("display + $id") }
                override fun onDisplayRemoved(id: Int) = poke("display - $id")
                override fun onDisplayChanged(id: Int) {}
            }
            app.getSystemService(android.hardware.display.DisplayManager::class.java).registerDisplayListener(l, handler)
            displayListener = l
        }.onFailure { Log.i(TAG, "display watch unavailable: $it") }
        runCatching {
            val o = object : android.database.ContentObserver(handler) { override fun onChange(selfChange: Boolean) = poke("debugging setting") }
            for (name in listOf(android.provider.Settings.Global.ADB_ENABLED, "adb_wifi_enabled"))
                app.contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(name), false, o)
            debugObserver = o
        }.onFailure { Log.i(TAG, "settings watch unavailable: $it") }
        appCtx = app
        handler?.postDelayed(shareLook, SHARE_MS)
        Log.i(TAG, "watching $watched ops for mode changes, active=$activeWatching")
    }

    @Synchronized fun stop(ctx: Context) {
        val aom = ctx.applicationContext.getSystemService(AppOpsManager::class.java)
        runCatching { aom.stopWatchingMode(modeListener) }
        (activeListener as? AppOpsManager.OnOpActiveChangedListener)?.let { runCatching { aom.stopWatchingActive(it) } }
        activeListener = null; activeWatching = false
        displayListener?.let { l -> runCatching { ctx.applicationContext.getSystemService(android.hardware.display.DisplayManager::class.java).unregisterDisplayListener(l) } }
        debugObserver?.let { o -> runCatching { ctx.applicationContext.contentResolver.unregisterContentObserver(o) } }
        displayListener = null; debugObserver = null
        thread?.quitSafely(); thread = null; handler = null
    }

    private var appCtx: Context? = null
    private val check = Runnable { appCtx?.let { runCatching { Checks.runOnce(it) }.onFailure { e -> Log.w(TAG, "check failed", e) } } }

    private var lastShare = 0L
    /** A short look at the last minutes of usage history; a new screen share starts a full check, which alerts. */
    private val shareLook = object : Runnable {
        override fun run() {
            val ctx = appCtx ?: return
            if (ctx.getSystemService(android.os.PowerManager::class.java).isInteractive) {
                val latest = app.veyl.system.Collector(ctx).let { if (it.usageAccess()) it.sharePrompts(minutes = 3) else null }?.maxOfOrNull { it.asked } ?: 0L
                if (latest > lastShare) { lastShare = latest; poke("screen share") }
            }
            handler?.postDelayed(this, SHARE_MS)
        }
    }

    private fun poke(why: String) {
        val h = handler ?: return
        Log.d(TAG, why)
        h.removeCallbacks(check)
        h.postDelayed(check, SETTLE_MS)
    }
}

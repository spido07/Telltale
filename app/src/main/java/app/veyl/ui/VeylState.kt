package app.veyl.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.veyl.alert.Alerter
import app.veyl.core.AppSnapshot
import app.veyl.core.Event
import app.veyl.data.VeylDb
import app.veyl.system.Collector
import app.veyl.work.Checks
import app.veyl.work.Grants
import java.util.concurrent.Executors

private fun lowPriority(name: String) = java.util.concurrent.ThreadFactory { r ->
    Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, name)
}

/** Everything the screens show, loaded off the main thread. */
class VeylState(private val ctx: Context) {
    private val db = VeylDb.get(ctx)
    private val collector = Collector(ctx)
    // Background priority: the check and the icon drawing must never compete with scrolling for the CPU.
    private val io = Executors.newSingleThreadExecutor(lowPriority("veyl-io"))
    private val main = Handler(Looper.getMainLooper())
    private val iconIo = Executors.newSingleThreadExecutor(lowPriority("veyl-icons"))
    // Read during composition, so a newly drawn icon redraws the row that asked for it. Touched on the main thread only.
    private val icons = androidx.compose.runtime.mutableStateMapOf<String, ImageBitmap?>()
    private val pending = java.util.Collections.synchronizedSet(HashSet<String>())

    var events by mutableStateOf(emptyList<Event>())
    /** Camera and microphone uses of the last 7 days, for the counts and durations on the Timeline cards. */
    var sensorUses by mutableStateOf(emptyList<app.veyl.core.SensorUse>())
    var apps by mutableStateOf(emptyMap<String, AppSnapshot>())
    var grants by mutableStateOf(Grants(appOps = false))
    var notificationsOn by mutableStateOf(false)
    var dndAccess by mutableStateOf(false)
    var neverSleeping by mutableStateOf(false)
    var respectSilent by mutableStateOf(false)
    var checking by mutableStateOf(false)
    var loaded by mutableStateOf(false)
    /** True once the setup switches (notifications, usage access, background running, DND) have been read at least once. */
    var setupKnown by mutableStateOf(false)
    private var setupSeen = false
    /** The first-launch guide: remembered in the database, so it is offered once. */
    val setupGate = app.veyl.core.SetupGate({ setupSeen }) { setupSeen = true; io.execute { db.setFlag(app.veyl.data.VeylDb.SETUP_SEEN, true) } }
    val setupStatus get() = app.veyl.core.SetupStatus(notificationsOn, usageAccess, neverSleeping, dndAccess)

    var sound by mutableStateOf(app.veyl.alert.WarningSound.PULSE)
    var voiceOn by mutableStateOf(app.veyl.alert.VoiceLines.DEFAULT_ON)
    var notifyPrefs by mutableStateOf(app.veyl.alert.NotifyPrefs())
    var lastCheck by mutableStateOf<Long?>(null)
    private val notify = app.veyl.alert.NotifySettings(ctx)
    var usageAccess by mutableStateOf(false)
    /** Apps with a background service running now, and since when. */
    var running by mutableStateOf(emptyMap<String, Long>())
    var sleeping by mutableStateOf(emptyList<app.veyl.core.SleepingApp>())
    /** Built-in system apps: their use of data other than camera and mic starts as expected (see ExpectedUse). */
    var systemApps by mutableStateOf(emptySet<String>())
    /** Who can access what: apps holding each kind of private-data permission. */
    /** Storage/memory problems; empty when the phone is fine. */
    /** When each app was last opened (60-day window); null without usage access. */
    var lastUsed by mutableStateOf<Map<String, Long>?>(null)
    var access by mutableStateOf(emptyMap<app.veyl.core.AccessKind, List<app.veyl.core.AccessEntry>>())
    fun isExpected(pkg: String, category: String) =
        app.veyl.core.ExpectedUse.isExpected(pkg, category, pkg in systemApps, notifyPrefs.expectedAdded, notifyPrefs.expectedRemoved)
    fun refresh(runCheck: Boolean = false) {
        if (runCheck) checking = true
        io.execute {
            // A failure here must never crash the app or leave "checking" stuck.
            runCatching { load(runCheck) }.onFailure { main.post { checking = false } }
        }
    }

    private fun load(runCheck: Boolean) {
        // Show what Veyl already saved straight away; the fresh check below updates it a moment later. Before this,
        // the screen sat on "Checking your phone…" with zeros until the whole check had finished.
        if (runCheck) {
            if (!loaded) runCatching {
                val ev = db.events(limit = 1000); val snap = db.lastSnapshot().orEmpty()
                val g = collector.grants()
                prefetchIcons(ev)
                main.post { if (!loaded) { events = ev; apps = snap; grants = g; loaded = true } }
            }
            runCatching { Checks.runOnce(ctx) }
        }
        run {
            val ev = db.events(limit = 1000)
            val snap = db.lastSnapshot().orEmpty()
            val g = collector.grants()
            val alerter = Alerter(ctx)
            val notif = ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
            val dnd = alerter.dndAccessGranted()
            val sleep = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
            val seenSetup = db.getFlag(VeylDb.SETUP_SEEN, false)
            val silent = db.getFlag(VeylDb.RESPECT_SILENT, false)
            val snd = alerter.selectedSound()
            val vOn = alerter.voiceOn()
            val np = notify.load()
            val lc = db.getLong(app.veyl.work.CheckRunner.LAST_CHECK)
            val ua = collector.usageAccess()
            val run = if (ua) app.veyl.core.AppActivity.runningNow(collector.serviceEvents(), ctx.packageName) else emptyMap()
            val slp = if (ua) runCatching {
                // Two years back (Android keeps yearly usage that long): with only 60 days, an app last opened earlier fell back to its install date.
                app.veyl.core.AppActivity.sleeping(snap, collector.lastUsed(730), collector.installTimes(snap.keys), System.currentTimeMillis())
            }.getOrDefault(emptyList()) else emptyList()
            val td = snap.keys.filterTo(HashSet()) { collector.isSystem(it) }
            val su = runCatching { db.sensorUses(System.currentTimeMillis() - 7 * 86_400_000L) }.getOrDefault(emptyList())
            val lu = if (ua) runCatching { collector.lastUsed(app.veyl.core.AccessReview.WINDOW_DAYS) }.getOrNull() else null
            val am = runCatching { app.veyl.core.AccessMap.build(snap.values, collector::isSystem) }.getOrDefault(emptyMap())
            prefetchIcons(ev)
            main.post {
                usageAccess = ua; running = run; sleeping = slp; systemApps = td; sensorUses = su; access = am; lastUsed = lu; notifyPrefs = np; lastCheck = lc; 
                events = ev; apps = snap
                grants = g; notificationsOn = notif; dndAccess = dnd
                neverSleeping = sleep; setupSeen = setupSeen || seenSetup; respectSilent = silent; sound = snd; voiceOn = vOn; checking = false; loaded = true; setupKnown = true
            }
        }
    }

    /**
     * App icons are drawn off the main thread (drawing them during scrolling made lists stutter). The first call for an
     * app returns null and queues the icon; the list redraws itself when it is ready.
     */
    fun icon(pkg: String?): ImageBitmap? {
        if (pkg == null) return null
        if (icons.containsKey(pkg)) return icons[pkg]
        if (pending.add(pkg)) iconIo.execute {
            val bmp = drawIcon(pkg)
            main.post { icons[pkg] = bmp; pending.remove(pkg) }
        }
        return null
    }

    private fun drawIcon(pkg: String): ImageBitmap? = runCatching {
        val d = ctx.packageManager.getApplicationIcon(pkg)
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, 96, 96); d.draw(c)
        bmp.asImageBitmap()
    }.getOrNull()

    /** Draws the icons of the newest events ahead of time, so the first screen opens with its icons in place. */
    private fun prefetchIcons(ev: List<Event>) {
        val want = ev.asSequence().mapNotNull { it.pkg }.distinct().take(40).filter { it !in icons && it !in pending }.toList()
        if (want.isEmpty()) return
        val drawn = want.associateWith { drawIcon(it) }
        main.post { icons.putAll(drawn) }
    }

    fun changeRespectSilent(on: Boolean) { respectSilent = on; io.execute { db.setFlag(VeylDb.RESPECT_SILENT, on) } }
    private fun updatePrefs(f: (app.veyl.alert.NotifyPrefs) -> app.veyl.alert.NotifyPrefs) {
        notifyPrefs = f(notifyPrefs); val p = notifyPrefs; io.execute { notify.save(p) }
    }
    fun setCategory(c: app.veyl.alert.NotifyCategory, on: Boolean) = updatePrefs { it.copy(enabled = if (on) it.enabled + c else it.enabled - c) }
    fun unmute(pkg: String) = updatePrefs { it.copy(mutedApps = it.mutedApps - pkg) }
    /** Marks or unmarks one app's use of one kind of data (a NotifyCategory name) as expected. */
    fun setExpected(pkg: String, category: String, on: Boolean) = updatePrefs {
        val k = app.veyl.core.ExpectedUse.key(pkg, category)
        if (on) it.copy(expectedAdded = it.expectedAdded + k, expectedRemoved = it.expectedRemoved - k)
        else it.copy(expectedAdded = it.expectedAdded - k, expectedRemoved = it.expectedRemoved + k)
    }
    fun setQuiet(enabled: Boolean? = null, start: Int? = null, end: Int? = null) = updatePrefs {
        it.copy(quietEnabled = enabled ?: it.quietEnabled, quietStart = start ?: it.quietStart, quietEnd = end ?: it.quietEnd)
    }

/** The sound whose preview is playing, for the play/stop icon in Settings. */
    var playingSound by mutableStateOf<app.veyl.alert.WarningSound?>(null)
    private val previewDone = Runnable { playingSound = null }
    fun previewSound(w: app.veyl.alert.WarningSound) {
        main.removeCallbacks(previewDone)
        if (playingSound == w) { Alerter.stopPreview(); playingSound = null; return }
        Alerter(ctx).testSound(w, withVoice = false)
        playingSound = w
        main.postDelayed(previewDone, 3_000)
    }
    fun chooseSound(s: app.veyl.alert.WarningSound) {
        sound = s
        io.execute { db.putLong(Alerter.SOUND_KEY, s.ordinal.toLong()) }
        playingSound = null; previewSound(s)
    }
    fun setVoice(on: Boolean) {
        voiceOn = on
        // Switching on plays a sample so the user hears what they enabled.
        io.execute { db.setFlag(Alerter.VOICE_ON, on); if (on) Alerter(ctx).previewVoice() }
    }

    /** Re-reads only the running list (cheap), e.g. when the Apps tab opens or after returning from Force stop. */
    private val labelCache = HashMap<String, String>()
    fun label(pkg: String): String = labelCache.getOrPut(pkg) { runCatching { collector.labelOf(pkg) }.getOrDefault(pkg) }

    fun refreshRunning() = io.execute {
        val ua = collector.usageAccess()
        val run = if (ua) app.veyl.core.AppActivity.runningNow(collector.serviceEvents(), ctx.packageName) else emptyMap()
        main.post { usageAccess = ua; running = run }
    }


    companion object {
        @Volatile private var instance: VeylState? = null
        /** One state holder per process, so Activity recreation does not leak executors. */
        fun get(ctx: Context): VeylState = instance ?: synchronized(this) { instance ?: VeylState(ctx.applicationContext).also { instance = it } }
    }
    fun clearHistory() = io.execute { db.clearHistory(); refresh() }
}

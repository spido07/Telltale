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
import app.veyl.core.BatterySample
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
    var samples by mutableStateOf(emptyList<BatterySample>())
    var battery by mutableStateOf<BatterySample?>(null)
    var voltage by mutableStateOf<Double?>(null)
    var chargeLeftMs by mutableStateOf<Long?>(null)
    var topApps by mutableStateOf(emptyList<Pair<String, Double>>())
    var grants by mutableStateOf(Grants(appOps = false, batteryStats = false))
    var notificationsOn by mutableStateOf(false)
    var dndAccess by mutableStateOf(false)
    var neverSleeping by mutableStateOf(false)
    var fastMode by mutableStateOf(false)
    var respectSilent by mutableStateOf(false)
    var checking by mutableStateOf(false)
    var loaded by mutableStateOf(false)
    /** True once the setup switches (notifications, usage access, battery, DND, real-time) have been read at least once. */
    var setupKnown by mutableStateOf(false)
    val setupStatus get() = app.veyl.core.SetupStatus(notificationsOn, usageAccess, neverSleeping, dndAccess, fastMode)

    var sound by mutableStateOf(app.veyl.alert.WarningSound.PULSE)
    var voiceOn by mutableStateOf(app.veyl.alert.VoiceLines.DEFAULT_ON)
    var batteryHealth by mutableStateOf<HealthInfo?>(null)
    var notifyPrefs by mutableStateOf(app.veyl.alert.NotifyPrefs())
    var lastCheck by mutableStateOf<Long?>(null)
    private val notify = app.veyl.alert.NotifySettings(ctx)
    var allSamples by mutableStateOf(emptyList<BatterySample>())
    /** Per-app battery readings of the last 15 days, for drain attribution on the Battery tab. */
    var power by mutableStateOf(emptyList<app.veyl.core.PowerSnapshot>())
    var linkCheckOnOpen by mutableStateOf(true)
    var buttonSounds by mutableStateOf(true)
    var usageAccess by mutableStateOf(false)
    /** Apps with a background service running now, and since when. */
    var running by mutableStateOf(emptyMap<String, Long>())
    var sleeping by mutableStateOf(emptyList<app.veyl.core.SleepingApp>())
    /** Built-in system apps: their use of data other than camera and mic starts as expected (see ExpectedUse). */
    var systemApps by mutableStateOf(emptySet<String>())
    /** Who can access what: apps holding each kind of private-data permission. */
    var deviceReport by mutableStateOf<app.veyl.core.DeviceReport?>(null)
    /** Storage/memory problems; empty when the phone is fine. */
    var healthIssues by mutableStateOf(emptyList<app.veyl.core.CheckItem>())
    /** When each app was last opened (60-day window); null without usage access. */
    var lastUsed by mutableStateOf<Map<String, Long>?>(null)
    var access by mutableStateOf(emptyMap<app.veyl.core.AccessKind, List<app.veyl.core.AccessEntry>>())
    fun isExpected(pkg: String, category: String) =
        app.veyl.core.ExpectedUse.isExpected(pkg, category, pkg in systemApps, notifyPrefs.expectedAdded, notifyPrefs.expectedRemoved)
    /** Risky links found in the clipboard when Veyl was opened; shown as a dialog until dismissed. */
    var linkAlert by mutableStateOf<List<app.veyl.core.LinkVerdict>?>(null)

    /** What the Battery Health screen shows. Fields are null when the phone does not expose them. */
    data class HealthInfo(
        val maxCapacity: Int?, val fullMah: Int?, val designMah: Int?, val condition: String,
        val androidCycles: Int?,
        val source: app.veyl.core.HealthSource = app.veyl.core.HealthSource.NONE, val readings: Int = 0,
        /** Where the design capacity came from: "system", "you" or "profile"; null when unknown. */
        val designFrom: String? = null,
    )

    /** Saves the capacity-when-new the user typed (from the box or spec sheet); 0 clears it. */
    fun setDesignCapacity(mah: Int) {
        io.execute { if (mah in 1000..20_000) db.putLong(Checks.DESIGN_MAH_USER, mah.toLong()) else db.putLong(Checks.DESIGN_MAH_USER, 0); load(false) }
    }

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
                val smp = db.batterySamples(System.currentTimeMillis() - 7 * 86_400_000L)
                val b = collector.battery(); val g = collector.grants()
                prefetchIcons(ev)
                main.post { if (!loaded) { events = ev; apps = snap; samples = smp; battery = b; grants = g; loaded = true } }
            }
            runCatching { Checks.runOnce(ctx) }
        }
        run {
            val ev = db.events(limit = 1000)
            val snap = db.lastSnapshot().orEmpty()
            val smp = db.batterySamples(System.currentTimeMillis() - 7 * 86_400_000L)
            val b = collector.battery()
            val v = collector.voltage()
            val left = if (b.plugged) collector.chargeTimeRemainingMs() else null
            val g = collector.grants()
            val top = if (g.batteryStats) runCatching { collector.topBatteryApps() }.getOrDefault(emptyList()) else emptyList()
            val alerter = Alerter(ctx)
            val notif = ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
            val dnd = alerter.dndAccessGranted()
            val sleep = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
            val fast = db.getFlag(VeylDb.FAST_MODE, false)
            val silent = db.getFlag(VeylDb.RESPECT_SILENT, false)
            val snd = alerter.selectedSound()
            val vOn = alerter.voiceOn()
            val all = db.batterySamples(0)
            // Capacity when new: the system's figure, else the user's, else Android's power profile.
            val sysDesign = db.getLong(Checks.DESIGN_MAH)?.toInt() ?: collector.designCapacityMah()
            val userDesign = db.getLong(Checks.DESIGN_MAH_USER)?.toInt()?.takeIf { it > 0 }
            val profDesign = if (sysDesign == null && userDesign == null) collector.powerProfileMah() else null
            val design = sysDesign ?: userDesign ?: profDesign
            val designFrom = when { sysDesign != null -> "system"; userDesign != null -> "you"; profDesign != null -> "profile"; else -> null }
            val reading = app.veyl.core.HealthMath.reading(collector.systemHealthPercent(), db.batterySamples(System.currentTimeMillis() - 30 * 86_400_000L),
                app.veyl.core.HealthMath.normalizeUah(collector.chargeCounterUah()), b.level, design)
            val (cond, cyc) = collector.conditionAndCycles()
            val hi = HealthInfo(reading.percent, reading.fullMah, design, cond, cyc, reading.source, reading.readings, designFrom)
            val np = notify.load()
            val lc = db.getLong(app.veyl.work.CheckRunner.LAST_CHECK)
            val pw = db.powerSnapshots(System.currentTimeMillis() - app.veyl.work.CheckRunner.POWER_KEEP)
            val linkOn = db.getFlag(LINK_ON_OPEN, true)
            val sounds = db.getFlag(BUTTON_SOUNDS, true)
            val ua = collector.usageAccess()
            val run = if (ua) app.veyl.core.AppActivity.runningNow(collector.serviceEvents(), ctx.packageName) else emptyMap()
            val slp = if (ua) runCatching {
                app.veyl.core.AppActivity.sleeping(snap, collector.lastUsed(), collector.installTimes(snap.keys), System.currentTimeMillis())
            }.getOrDefault(emptyList()) else emptyList()
            val td = snap.keys.filterTo(HashSet()) { collector.isSystem(it) }
            val su = runCatching { db.sensorUses(System.currentTimeMillis() - 7 * 86_400_000L) }.getOrDefault(emptyList())
            val dr = runCatching { app.veyl.core.DeviceCheck.run(collector.deviceFacts(), snap.values, java.time.LocalDate.now(), collector::isSystem) }.getOrNull()
            val lu = if (ua) runCatching { collector.lastUsed(app.veyl.core.AccessReview.WINDOW_DAYS) }.getOrNull() else null
            val hi2 = runCatching { app.veyl.core.DeviceCheck.health(collector.healthFacts()) }.getOrDefault(emptyList())
            val am = runCatching { app.veyl.core.AccessMap.build(snap.values, collector::isSystem) }.getOrDefault(emptyMap())
            prefetchIcons(ev)
            main.post {
                usageAccess = ua; running = run; sleeping = slp; systemApps = td; sensorUses = su; access = am; lastUsed = lu; deviceReport = dr; healthIssues = hi2; notifyPrefs = np; lastCheck = lc; power = pw; linkCheckOnOpen = linkOn; buttonSounds = sounds; ButtonSounds.enabled = sounds
                batteryHealth = hi; allSamples = all
                events = ev; apps = snap; samples = smp; battery = b; voltage = v; chargeLeftMs = left
                grants = g; topApps = top; notificationsOn = notif; dndAccess = dnd
                neverSleeping = sleep; fastMode = fast; respectSilent = silent; sound = snd; voiceOn = vOn; checking = false; loaded = true; setupKnown = true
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
    fun setFast(on: Boolean) { fastMode = on; app.veyl.work.Scheduler.setFastMode(ctx, on) }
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
    /** Re-reads the Device Check (cheap: public settings and the last app snapshot). */
    fun refreshDevice() = io.execute {
        val dr = runCatching { app.veyl.core.DeviceCheck.run(collector.deviceFacts(), db.lastSnapshot().orEmpty().values, java.time.LocalDate.now(), collector::isSystem) }.getOrNull()
        val hi = runCatching { app.veyl.core.DeviceCheck.health(collector.healthFacts()) }.getOrDefault(emptyList())
        main.post { if (dr != null) deviceReport = dr; healthIssues = hi }
    }

    private val labelCache = HashMap<String, String>()
    fun label(pkg: String): String = labelCache.getOrPut(pkg) { runCatching { collector.labelOf(pkg) }.getOrDefault(pkg) }

    fun refreshRunning() = io.execute {
        val ua = collector.usageAccess()
        val run = if (ua) app.veyl.core.AppActivity.runningNow(collector.serviceEvents(), ctx.packageName) else emptyMap()
        main.post { usageAccess = ua; running = run }
    }

    /** Live current and voltage for the power card; read every couple of seconds only while that card is on screen. */
    var liveCurrentRaw by mutableStateOf(0)
    fun readLivePower() = io.execute {
        val c = collector.currentNowRaw(); val v = collector.voltage(); val b = collector.battery(); val left = if (b.plugged) collector.chargeTimeRemainingMs() else null
        val w = app.veyl.core.LivePower.watts(c, v)
        val t = System.currentTimeMillis()
        main.post {
            liveCurrentRaw = c; voltage = v; battery = b; chargeLeftMs = left
            chargeReadings = if (!b.plugged) emptyList() else if (w == null) chargeReadings else (chargeReadings + app.veyl.core.PowerReading(t, w)).takeLast(600)
        }
    }

    /** Live power readings since the phone was plugged in, for the charger check. Cleared when unplugged. */
    var chargeReadings by mutableStateOf<List<app.veyl.core.PowerReading>>(emptyList())

    /** Full-charge capacity in mAh: measured if known, else the design figure. */
    val fullMah: Int? get() = batteryHealth?.fullMah ?: batteryHealth?.designMah

    fun setChargeLimits(low: Int? = null, high: Int? = null, heat: Int? = null) = updatePrefs {
        it.copy(chargeLow = (low ?: it.chargeLow).coerceIn(5, 50), chargeHigh = (high ?: it.chargeHigh).coerceIn(60, 100),
            heatLimit = (heat ?: it.heatLimit).coerceIn(35, 50))
    }

    /** Writes the battery history as CSV to a file the user picked in the system "save" screen. */
    fun exportBatteryCsv(uri: android.net.Uri, done: (Boolean) -> Unit) = io.execute {
        val ok = runCatching {
            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
            ctx.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { w ->
                w.write("time,level_percent,charging,temperature_c"); w.newLine()
                db.batterySamples(0).forEach { s -> w.write("${fmt.format(java.util.Date(s.time))},${s.level},${if (s.plugged) 1 else 0},${s.tempC}"); w.newLine() }
            }
        }.isSuccess
        main.post { done(ok) }
    }

    fun changeButtonSounds(on: Boolean) { buttonSounds = on; ButtonSounds.enabled = on; io.execute { db.setFlag(BUTTON_SOUNDS, on) } }
    fun setLinkCheck(on: Boolean) { linkCheckOnOpen = on; io.execute { db.setFlag(LINK_ON_OPEN, on) } }

    /**
     * Called when Veyl's window gains focus (Android allows clipboard reads only then). Reads the clip only if it
     * is new and may hold a link, so the system "pasted from clipboard" notice is not shown for every copy.
     */
    fun checkClipboardOnOpen() {
        if (!linkCheckOnOpen) return
        val ts = app.veyl.system.LinkScanner.newClipMayHoldLink(ctx, db.getLong(CLIP_SEEN) ?: -1L) ?: return
        db.putLong(CLIP_SEEN, ts)
        val text = app.veyl.system.LinkScanner.clipText(ctx) ?: return
        val v = app.veyl.system.LinkScanner.guard(ctx).checkText(text.take(20_000))
        if (v.any { it.level != app.veyl.core.LinkLevel.SAFE }) linkAlert = v
    }

    companion object {
        const val LINK_ON_OPEN = "link_check_on_open"
        const val BUTTON_SOUNDS = "button_sounds"
        const val CLIP_SEEN = "clip_seen_ts"
        @Volatile private var instance: VeylState? = null
        /** One state holder per process, so Activity recreation does not leak executors. */
        fun get(ctx: Context): VeylState = instance ?: synchronized(this) { instance ?: VeylState(ctx.applicationContext).also { instance = it } }
    }
    fun clearHistory() = io.execute { db.clearHistory(); refresh() }
}

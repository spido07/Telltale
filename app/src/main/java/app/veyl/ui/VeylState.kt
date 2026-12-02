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

/** Everything the screens show, loaded off the main thread. */
class VeylState(private val ctx: Context) {
    private val db = VeylDb.get(ctx)
    private val collector = Collector(ctx)
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val icons = HashMap<String, ImageBitmap?>()

    var events by mutableStateOf(emptyList<Event>())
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

    var sound by mutableStateOf(app.veyl.alert.WarningSound.PULSE)
    var voiceOn by mutableStateOf(app.veyl.alert.VoiceLines.DEFAULT_ON)
    var batteryHealth by mutableStateOf<HealthInfo?>(null)
    var notifyPrefs by mutableStateOf(app.veyl.alert.NotifyPrefs())
    var lastCheck by mutableStateOf<Long?>(null)
    private val notify = app.veyl.alert.NotifySettings(ctx)
    var allSamples by mutableStateOf(emptyList<BatterySample>())

    /** What the Battery Health screen shows. Fields are null when the phone does not expose them. */
    data class HealthInfo(
        val maxCapacity: Int?, val fullMah: Int?, val designMah: Int?, val condition: String,
        val androidCycles: Int?,
    )

    fun refresh(runCheck: Boolean = false) {
        if (runCheck) checking = true
        io.execute {
            // A failure here must never crash the app or leave "checking" stuck.
            runCatching { load(runCheck) }.onFailure { main.post { checking = false } }
        }
    }

    private fun load(runCheck: Boolean) {
        run {
            if (runCheck) runCatching { Checks.runOnce(ctx) }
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
            val design = db.getLong(Checks.DESIGN_MAH)?.toInt() ?: collector.designCapacityMah()
            // Smoothed value from background checks; fall back to a live reading on first open.
            val full = db.getLong(Checks.FULL_MAH_X10)?.let { (it / 10.0).toInt() }
                ?: app.veyl.core.HealthMath.fullCapacityMah(collector.chargeCounterUah(), b.level)
            val (cond, cyc) = collector.conditionAndCycles()
            val hi = HealthInfo(app.veyl.core.HealthMath.maxCapacityPercent(full, design), full, design, cond, cyc)
            val np = notify.load()
            val lc = db.getLong(app.veyl.work.CheckRunner.LAST_CHECK)
            main.post {
                notifyPrefs = np; lastCheck = lc
                batteryHealth = hi; allSamples = all
                events = ev; apps = snap; samples = smp; battery = b; voltage = v; chargeLeftMs = left
                grants = g; topApps = top; notificationsOn = notif; dndAccess = dnd
                neverSleeping = sleep; fastMode = fast; respectSilent = silent; sound = snd; voiceOn = vOn; checking = false; loaded = true
            }
        }
    }

    fun icon(pkg: String?): ImageBitmap? {
        if (pkg == null) return null
        return icons.getOrPut(pkg) {
            runCatching {
                val d = ctx.packageManager.getApplicationIcon(pkg)
                val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp)
                d.setBounds(0, 0, 96, 96); d.draw(c)
                bmp.asImageBitmap()
            }.getOrNull()
        }
    }

    fun changeRespectSilent(on: Boolean) { respectSilent = on; io.execute { db.setFlag(VeylDb.RESPECT_SILENT, on) } }
    fun setFast(on: Boolean) { fastMode = on; app.veyl.work.Scheduler.setFastMode(ctx, on) }
    private fun updatePrefs(f: (app.veyl.alert.NotifyPrefs) -> app.veyl.alert.NotifyPrefs) {
        notifyPrefs = f(notifyPrefs); val p = notifyPrefs; io.execute { notify.save(p) }
    }
    fun setCategory(c: app.veyl.alert.NotifyCategory, on: Boolean) = updatePrefs { it.copy(enabled = if (on) it.enabled + c else it.enabled - c) }
    fun unmute(pkg: String) = updatePrefs { it.copy(mutedApps = it.mutedApps - pkg) }
    fun setQuiet(enabled: Boolean? = null, start: Int? = null, end: Int? = null) = updatePrefs {
        it.copy(quietEnabled = enabled ?: it.quietEnabled, quietStart = start ?: it.quietStart, quietEnd = end ?: it.quietEnd)
    }

    fun testSound() = Alerter(ctx).testSound(sound)
    fun chooseSound(s: app.veyl.alert.WarningSound) {
        sound = s
        io.execute { db.putLong(Alerter.SOUND_KEY, s.ordinal.toLong()) }
        Alerter(ctx).testSound(s, withVoice = false)
    }
    fun setVoice(on: Boolean) {
        voiceOn = on
        // Switching on plays a sample so the user hears what they enabled.
        io.execute { db.setFlag(Alerter.VOICE_ON, on); if (on) Alerter(ctx).speak("general", force = true) }
    }

    companion object {
        @Volatile private var instance: VeylState? = null
        /** One state holder per process, so Activity recreation does not leak executors. */
        fun get(ctx: Context): VeylState = instance ?: synchronized(this) { instance ?: VeylState(ctx.applicationContext).also { instance = it } }
    }
    fun clearHistory() = io.execute { db.clearHistory(); refresh() }
}

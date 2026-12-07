package app.veyl.work

import android.Manifest
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import app.veyl.alert.Alerter
import app.veyl.alert.NotifySettings
import app.veyl.core.Company
import app.veyl.core.ExpectedUse
import app.veyl.core.KnownFeatures
import app.veyl.core.OpMatch
import app.veyl.core.SensorText
import app.veyl.core.SensorUse
import app.veyl.core.SensorWho
import app.veyl.core.Who
import app.veyl.data.VeylDb
import app.veyl.system.Collector

/**
 * Watches the camera and microphone through public Android callbacks, which need no permission: a camera becoming
 * unavailable means some app opened it; a new recording means some app started the mic. When the sensor is released
 * Veyl knows how long it was used, and Android's access record (with the optional grant) names the app.
 * Runs inside the real-time protection service.
 */
object SensorWatch {
    private const val TAG = "VeylSensor"
    private const val STARTUP_MS = 3_000L // the camera callback reports cameras already in use when it is registered
    private const val LONG_USE_MS = 30_000L // a use still running after this is reported without waiting for the end
    private const val SETTLE_MS = 400L // lets Android finish writing its access record
    private const val TOP_MS = 700L // lets the usage history record the app that just came to the screen

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var appCtx: Context? = null
    private var startedAt = 0L

    /** An open use: when it started (elapsed and wall clock), which camera, and whether the early report went out. */
    private class Session(val startElapsed: Long, val startWall: Long, val lens: String?, val screenOn: Boolean,
                          var reportedLive: Boolean = false, var top: String? = null)
    private val open = HashMap<String, Session>()
    private val openCameras = HashSet<String>()
    private var recording = 0

    private val camera = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            if (SystemClock.elapsedRealtime() - startedAt < STARTUP_MS) return
            // One session can open several camera ids (logical + physical); it lasts until all are free again.
            if (openCameras.add(cameraId) && openCameras.size == 1) begin("CAMERA", lensOf(cameraId))
        }
        override fun onCameraAvailable(cameraId: String) {
            if (openCameras.remove(cameraId) && openCameras.isEmpty()) end("CAMERA")
        }
    }

    private val audio = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            // The always-on "Hey ..." hotword listener is not an app recording you.
            val n = configs.count { it.clientAudioSource != HOTWORD }
            if (n > 0 && recording == 0) begin("MIC", null)
            if (n == 0 && recording > 0) end("MIC")
            recording = n
        }
    }

    /** MediaRecorder.AudioSource.HOTWORD is hidden from apps; its value is fixed at 1999. */
    private const val HOTWORD = 1999

    @Synchronized fun start(ctx: Context) {
        if (thread != null) return
        val app = ctx.applicationContext
        appCtx = app
        val t = HandlerThread("veyl-sensor").also { it.start() }
        thread = t; handler = Handler(t.looper)
        startedAt = SystemClock.elapsedRealtime()
        runCatching { app.getSystemService(CameraManager::class.java).registerAvailabilityCallback(camera, handler) }
            .onFailure { Log.w(TAG, "camera watch: $it") }
        runCatching {
            val am = app.getSystemService(AudioManager::class.java)
            recording = am.activeRecordingConfigurations.count { it.clientAudioSource != HOTWORD }
            am.registerAudioRecordingCallback(audio, handler)
        }.onFailure { Log.w(TAG, "mic watch: $it") }
    }

    @Synchronized fun stop(ctx: Context) {
        val app = ctx.applicationContext
        runCatching { app.getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(camera) }
        runCatching { app.getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(audio) }
        thread?.quitSafely(); thread = null; handler = null
        open.clear(); openCameras.clear()
    }

    private fun lensOf(id: String): String? = runCatching {
        when (appCtx!!.getSystemService(CameraManager::class.java).getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)) {
            CameraCharacteristics.LENS_FACING_FRONT -> "front"
            CameraCharacteristics.LENS_FACING_BACK -> "back"
            else -> null
        }
    }.getOrNull()

    private fun begin(sensor: String, lens: String?) {
        val screenOn = appCtx?.getSystemService(PowerManager::class.java)?.isInteractive ?: true
        val s = Session(SystemClock.elapsedRealtime(), System.currentTimeMillis(), lens, screenOn)
        open[sensor] = s
        // Which app the user had on screen as the use began; by the end they may have left it.
        handler?.postDelayed({ appCtx?.let { s.top = runCatching { Collector(it).topApp() }.getOrNull() } }, TOP_MS)
        handler?.postDelayed({
            if (open[sensor] === s) { s.reportedLive = true; report(sensor, s, live = true) }
        }, LONG_USE_MS)
    }

    private fun end(sensor: String) {
        val s = open.remove(sensor) ?: return
        val endElapsed = SystemClock.elapsedRealtime()
        handler?.postDelayed({ report(sensor, s, live = false, endElapsed = endElapsed) }, SETTLE_MS)
    }

    private fun report(sensor: String, s: Session, live: Boolean, endElapsed: Long = SystemClock.elapsedRealtime()) {
        val ctx = appCtx ?: return
        runCatching { record(ctx, sensor, s, live, endElapsed) }.onFailure { Log.w(TAG, "record failed", it) }
    }

    private fun record(ctx: Context, sensor: String, s: Session, live: Boolean, endElapsed: Long) {
        val collector = Collector(ctx)
        val db = VeylDb.get(ctx)
        val duration = endElapsed - s.startElapsed
        val endWall = s.startWall + duration
        val screenOn = s.screenOn
        val topNow = collector.topApp()
        val ops = collector.sensorOps()
        val op = ops?.let { OpMatch.pick(it, sensor, s.startWall, endWall, ctx.packageName) }
        // Without Android's record: the app on screen, the only background app able to use the sensor, or the phone itself.
        val who = if (op != null) null else {
            val permission = if (sensor == "MIC") Manifest.permission.RECORD_AUDIO else Manifest.permission.CAMERA
            val faceCheck = KnownFeatures.faceCheck(sensor, s.lens, duration, screenOn) { collector.isSystem(it) && collector.holds(it, permission) }
            // A service may have been running for days: look back a week, not only at what started lately.
            SensorWho.attribute(s.top ?: topNow, screenOn, collector.runningServices(hours = 7 * 24).keys, ctx.packageName, collector.homeAndSystemUi(),
                faceCheck, collector.usageAccess()) { collector.holds(it, permission) }
        }
        val guess = (who as? Who.BuiltIn)?.let { b -> b.pkg?.let(KnownFeatures::name) ?: "A built-in ${Company.maker(Build.MANUFACTURER)} feature" }
        val pkg = op?.pkg ?: when (who) { is Who.OnScreen -> who.pkg; is Who.Background -> who.pkg; is Who.BuiltIn -> who.pkg; else -> null }
        val use = SensorUse(s.startWall, sensor, pkg, (who as? Who.OneOf)?.pkgs.orEmpty(), duration, s.lens,
            screenOn, SensorText.onScreen(pkg, s.top, topNow, screenOn), op?.tag, op?.proxy, ongoing = live, guess = guess)

        val prefs = NotifySettings(ctx).load()
        val system = pkg != null && collector.isSystem(pkg)
        val expected = if (pkg != null && ExpectedUse.isExpected(pkg, sensor, system, prefs.expectedAdded, prefs.expectedRemoved))
            setOf(ExpectedUse.key(pkg, sensor)) else emptySet()
        val past = db.sensorUses(System.currentTimeMillis() - 30 * 86_400_000L)
        val decision = ExpectedUse.decide(use, expected, past)
        val pm = ctx.packageManager
        val label = { p: String -> KnownFeatures.name(p) ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrDefault(p) }
        val company = pkg?.let { Company.of(it, collector.signerSubject(it), collector.platformSigned(it), Build.MANUFACTURER) }
        val details = SensorText.details(use, company, system, pkg?.let { KnownFeatures.purpose(it, sensor) }, decision.reason, label, grantMissing = ops == null)
        val event = SensorText.event(use, decision, label, details)
        // The long-use early report and its final record are one use: only the final one counts in the history.
        if (!live) db.addSensorUse(use)
        val fresh = db.insertIfNew(listOf(event))
        Log.i(TAG, "$sensor -> ${pkg ?: who} ${duration}ms live=$live")
        // A long use already notified when it was reported live; its final record only updates the Timeline.
        if (fresh.isNotEmpty() && !(s.reportedLive && !live))
            Alerter(ctx).notifyAlerts(fresh)
    }
}

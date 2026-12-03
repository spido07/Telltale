package app.veyl.work

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import app.veyl.alert.Alerter
import app.veyl.core.SensorWho
import app.veyl.data.VeylDb
import app.veyl.system.Collector

/**
 * Watches the camera and microphone live through public Android callbacks, which need no permission:
 * a camera becoming unavailable means some app opened it; a new recording means some app started the mic.
 * Runs inside the real-time protection service.
 */
object SensorWatch {
    private const val TAG = "VeylSensor"
    private const val DEBOUNCE_MS = 5_000L
    private const val STARTUP_MS = 3_000L // the camera callback reports cameras already in use when it is registered

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var appCtx: Context? = null
    private var startedAt = 0L
    private val lastUse = HashMap<String, Long>()
    private var recording = 0

    private val camera = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) = used("CAMERA")
    }

    private val audio = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            // The always-on "Hey ..." hotword listener is not an app recording you.
            val n = configs.count { it.clientAudioSource != HOTWORD }
            if (n > recording) used("MIC")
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
    }

    private fun used(sensor: String) {
        val now = SystemClock.elapsedRealtime()
        if (sensor == "CAMERA" && now - startedAt < STARTUP_MS) return
        if (now - (lastUse[sensor] ?: Long.MIN_VALUE / 2) < DEBOUNCE_MS) return
        lastUse[sensor] = now
        val ctx = appCtx ?: return
        // Give the usage history a moment to record the app that just came to the screen.
        handler?.postDelayed({ runCatching { record(ctx, sensor) }.onFailure { Log.w(TAG, "record failed", it) } }, 700)
    }

    private fun record(ctx: Context, sensor: String) {
        val collector = Collector(ctx)
        val (top, services) = collector.liveApps()
        val permission = if (sensor == "MIC") Manifest.permission.RECORD_AUDIO else Manifest.permission.CAMERA
        val screenOn = ctx.getSystemService(PowerManager::class.java).isInteractive
        val who = SensorWho.attribute(top, screenOn, services, ctx.packageName, ignored(ctx)) { collector.holds(it, permission) }
        val pm = ctx.packageManager
        val label = { p: String -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }.getOrDefault(p) }
        val event = SensorWho.event(sensor, who, System.currentTimeMillis(), label)
        val fresh = VeylDb.get(ctx).insertIfNew(listOf(event))
        Log.i(TAG, "$sensor -> $who")
        if (fresh.isNotEmpty()) Alerter(ctx).notifyAlerts(fresh)
    }

    /** The home screen and the system bars are on screen often but never the ones using the camera. */
    private fun ignored(ctx: Context): Set<String> {
        val home = runCatching {
            ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
        }.getOrNull()
        return setOfNotNull(home, "com.android.systemui", "android")
    }
}

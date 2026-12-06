package app.veyl.alert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.app.Notification
import app.veyl.R
import app.veyl.core.Severity
import app.veyl.core.Event
import app.veyl.data.VeylDb
import app.veyl.ui.MainActivity
import app.veyl.work.CheckResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Alerter(private val ctx: Context) {
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val db = VeylDb.get(ctx)

    init { ensureChannels(ctx) }

    /** Posts notifications and plays the sound for one check. Blocks until the sound has finished. */
    fun onCheck(result: CheckResult) = notifyAlerts(result.freshAlerts)

    /** Posts one notification for the alerts worth telling the user about, with the warning sound. */
    fun notifyAlerts(fresh: List<Event>) {
        val settings = NotifySettings(ctx)
        val prefs = settings.load()
        val now = java.time.LocalTime.now()
        // Only important, switched-on, unmuted alerts, once per app and category per day.
        val collector = app.veyl.system.Collector(ctx)
        val decision = NotifyFilter.select(fresh, prefs, settings.notifiedToday(), now.hour * 60 + now.minute) { pkg, cat ->
            app.veyl.core.ExpectedUse.isExpected(pkg, cat.name, collector.isSystem(pkg), prefs.expectedAdded, prefs.expectedRemoved)
        }
        settings.addNotified(decision.newlyNotified)
        val alerts = decision.notify
        if (alerts.isNotEmpty()) {
            val id = 1000 + ((System.currentTimeMillis() / 1000) % 100_000).toInt()
            val title = if (alerts.size == 1) alerts[0].title else ctx.resources.getQuantityString(app.veyl.R.plurals.n_privacy_alerts, alerts.size, alerts.size)
            val style = Notification.InboxStyle().also { s -> alerts.take(6).forEach { s.addLine(it.title) } }
            // The lock screen shows only a generic line; details appear after unlocking.
            val public = Notification.Builder(ctx, CH_ALERTS).setSmallIcon(R.drawable.ic_stat_veyl)
                .setContentTitle(if (alerts.size == 1) ctx.getString(app.veyl.R.string.n_privacy_alert) else ctx.resources.getQuantityString(app.veyl.R.plurals.n_privacy_alerts, alerts.size, alerts.size))
                .setContentText(ctx.getString(app.veyl.R.string.n_unlock)).build()
            val builder = Notification.Builder(ctx, CH_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_veyl).setContentTitle(title)
                .setContentText(if (alerts.size == 1) app.veyl.core.AlertText.body(alerts[0]) else alerts.first().title)
                // One alert: a plain explanation in full; several: one line each.
                .setStyle(if (alerts.size == 1) Notification.BigTextStyle().bigText(app.veyl.core.AlertText.body(alerts[0])) else style).setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(public).setContentIntent(openApp()).setAutoCancel(true)
            // One tap marks this app's use of this kind of data as expected: still recorded, only unusual use notifies.
            alerts.singleOrNull()?.let { a ->
                val cat = NotifyFilter.categoryOf(a)
                if (a.pkg != null && cat != null && cat !in setOf(NotifyCategory.SPECIAL_ACCESS, NotifyCategory.NEW_APP, NotifyCategory.SCREEN)) {
                    val key = app.veyl.core.ExpectedUse.key(a.pkg, cat.name)
                    val mute = Intent(ctx, MuteReceiver::class.java).putExtra(MuteReceiver.EXTRA_PKG, key).putExtra(MuteReceiver.EXTRA_ID, id)
                    val pi = PendingIntent.getBroadcast(ctx, id, mute, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    builder.addAction(Notification.Action.Builder(null, ctx.getString(app.veyl.R.string.i_expected), pi).build())
                }
            }
            nm.notify(id, builder.build())
            if (decision.sound) SoundGate(play = { playWarning(selectedSound()); speak(VoiceLines.keyFor(alerts)) }, buzz = { vibrate() })
                .onCheck(alerts.size, db.getFlag(VeylDb.RESPECT_SILENT, false), ringerSilentOrDnd())
        }
    }

    /**
     * Preview from Settings. A new preview stops the one still playing, so tapping through the sounds never stacks
     * several alarms on top of each other. Choosing a sound plays only the tone; "Test sound" adds voice and vibration.
     */
    fun testSound(sound: WarningSound = selectedSound(), withVoice: Boolean = true) {
        val gen = synchronized(previewLock) { stopPreviewLocked(); ++previewGen }
        Thread {
            playRaw(rawOf(sound), 4, previewGen = gen)
            if (gen != previewGen) return@Thread
            if (withVoice) { if (voiceOn()) playRaw(voiceRes("general"), 12, previewGen = gen); vibrate() }
        }.start()
    }

    /** Sample of the spoken line, played when the user switches spoken alerts on; also stops any other preview. */
    fun previewVoice() {
        val gen = synchronized(previewLock) { stopPreviewLocked(); ++previewGen }
        Thread { playRaw(voiceRes("general"), 12, previewGen = gen) }.start()
    }

    private fun voiceRes(key: String) = ctx.resources.getIdentifier(VoiceLines.resourceName(key), "raw", ctx.packageName)

    fun voiceOn() = db.getFlag(VOICE_ON, VoiceLines.DEFAULT_ON)

    /** Plays the spoken line for [key] after the tone, if spoken alerts are on. Blocks until it ends. */
    fun speak(key: String?, force: Boolean = false) {
        if (key == null || !(force || voiceOn())) return
        val id = ctx.resources.getIdentifier(VoiceLines.resourceName(key), "raw", ctx.packageName)
        if (id != 0) playRaw(id, 12)
    }

    fun selectedSound(): WarningSound = WarningSound.entries.getOrElse((db.getLong(SOUND_KEY) ?: 0).toInt()) { WarningSound.PULSE }

    private fun rawOf(s: WarningSound) = when (s) {
        WarningSound.PULSE -> R.raw.veyl_pulse
        WarningSound.CHIME -> R.raw.veyl_chime
        WarningSound.RADAR -> R.raw.veyl_radar
        WarningSound.SIREN -> R.raw.veyl_siren
        WarningSound.BEACON -> R.raw.veyl_beacon
    }

    fun dndAccessGranted() = nm.isNotificationPolicyAccessGranted

    private fun ringerSilentOrDnd(): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java)
        return am.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }

    /** Alarm stream: Android lets it through Silent and Vibrate. */
    private fun playWarning(sound: WarningSound) = playRaw(rawOf(sound), 4)

    private fun playRaw(resId: Int, timeoutSec: Long, previewGen: Int? = null) {
        if (resId == 0) return
        val done = CountDownLatch(1)
        runCatching {
            MediaPlayer().apply {
                if (previewGen != null) synchronized(previewLock) {
                    if (previewGen != Companion.previewGen) { release(); done.countDown(); return@runCatching }
                    previewPlayer = this
                }
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(ctx, Uri.parse("android.resource://${ctx.packageName}/$resId"))
                setOnCompletionListener { synchronized(previewLock) { if (previewPlayer === it) previewPlayer = null }; runCatching { it.release() }; done.countDown() }
                setOnErrorListener { mp, _, _ -> synchronized(previewLock) { if (previewPlayer === mp) previewPlayer = null }; runCatching { mp.release() }; done.countDown(); true }
                prepare(); start()
            }
        }.onFailure { done.countDown() }
        done.await(timeoutSec, TimeUnit.SECONDS)
    }

    private fun vibrate() {
        runCatching {
            val effect = VibrationEffect.createWaveform(longArrayOf(0, 150, 120, 150), -1)
            if (android.os.Build.VERSION.SDK_INT >= 33) ctx.getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(
                effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") ctx.getSystemService(android.os.Vibrator::class.java).vibrate(effect,
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun openApp() = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        private val previewLock = Any()
        private var previewPlayer: MediaPlayer? = null
        @Volatile private var previewGen = 0
        /** Stops any sound preview now playing. */
        fun stopPreview() = synchronized(previewLock) { stopPreviewLocked(); ++previewGen }
        private fun stopPreviewLocked() { previewPlayer?.let { runCatching { it.stop() }; runCatching { it.release() } }; previewPlayer = null }

        const val CH_ALERTS = "privacy_alerts"
        const val CH_WATCHING = "watching"
        const val SOUND_KEY = "warning_sound"
        const val VOICE_ON = "voice_on"

        fun ensureChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel("alerts") // v1 channel showed full text on the lock screen
            nm.createNotificationChannel(NotificationChannel(CH_ALERTS, ctx.getString(app.veyl.R.string.ch_alerts), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(app.veyl.R.string.ch_alerts_d)
                setSound(null, null) // Veyl plays its own warning on the alarm stream
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            })
            nm.createNotificationChannel(NotificationChannel(CH_WATCHING, ctx.getString(app.veyl.R.string.ch_watching), NotificationManager.IMPORTANCE_MIN))
            // Battery notices and Link Guard were removed after 2.0; take their old channels out of the phone's settings.
            nm.deleteNotificationChannel("notices")
            nm.deleteNotificationChannel("link_warnings")
        }
    }
}

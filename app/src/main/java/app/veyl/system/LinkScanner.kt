package app.veyl.system

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.textclassifier.TextClassifier
import app.veyl.R
import app.veyl.alert.Alerter
import app.veyl.core.LinkGuard
import app.veyl.core.LinkLevel
import app.veyl.core.LinkVerdict
import app.veyl.ui.CheckLinkActivity

/**
 * Android side of Link Guard: the bundled blocklist, clipboard access and the warning notification.
 * Android 10+ lets an app read the clipboard only while it is on screen, so this is called from the
 * foreground (Veyl opened, the Quick Settings tile, the text-selection menu or Share), never from the background.
 */
object LinkScanner {
    @Volatile private var cached: LinkGuard? = null

    fun guard(ctx: Context): LinkGuard = cached ?: synchronized(this) {
        cached ?: LinkGuard(runCatching {
            ctx.assets.open("blocklist.txt").bufferedReader().use { LinkGuard.parseBlocklist(it.readText()) }
        }.getOrDefault(emptySet())).also { cached = it }
    }

    fun clipText(ctx: Context): String? = runCatching {
        val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip ?: return null
        if (clip.itemCount == 0) null else clip.getItemAt(0).coerceToText(ctx)?.toString()
    }.getOrNull()

    fun clearClip(ctx: Context) = runCatching { ctx.getSystemService(ClipboardManager::class.java).clearPrimaryClip() }

    /**
     * Timestamp of a clip that is new since [lastSeen] and may hold a link, else null. Reads only the clip's
     * description, which shows no "pasted from clipboard" toast; when Android has classified the text, anything
     * it did not see as a link is skipped.
     */
    fun newClipMayHoldLink(ctx: Context, lastSeen: Long): Long? = runCatching {
        val d = ctx.getSystemService(ClipboardManager::class.java).primaryClipDescription ?: return null
        if (d.timestamp == lastSeen || !d.hasMimeType("text/*")) return null
        val maybeLink = if (android.os.Build.VERSION.SDK_INT >= 31 && d.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE)
            d.getConfidenceScore(TextClassifier.TYPE_URL) >= 0.5f else true
        if (maybeLink) d.timestamp else null
    }.getOrNull()

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("links", Context.MODE_PRIVATE)
    fun history(ctx: Context): List<app.veyl.core.LinkLog.Entry> = app.veyl.core.LinkLog.decode(prefs(ctx).getString("log", null))
    @Synchronized fun record(ctx: Context, verdicts: List<LinkVerdict>) {
        if (verdicts.isEmpty()) return
        prefs(ctx).edit().putString("log", app.veyl.core.LinkLog.encode(app.veyl.core.LinkLog.add(history(ctx), verdicts, System.currentTimeMillis()))).apply()
    }
    fun clearHistory(ctx: Context) = prefs(ctx).edit().remove("log").apply()

    /** Posts a local warning when any verdict is not safe; returns whether it did. */
    fun warn(ctx: Context, verdicts: List<LinkVerdict>): Boolean {
        val worst = verdicts.filter { it.level != LinkLevel.SAFE }.maxByOrNull { it.level.ordinal } ?: return false
        Alerter.ensureChannels(ctx)
        val title = if (worst.level == LinkLevel.DANGEROUS) "Dangerous link: ${worst.host}" else "Suspicious link: ${worst.host}"
        val body = worst.reasons.joinToString("\n• ", prefix = "• ") + "\nDon't open it or enter passwords there."
        val open = PendingIntent.getActivity(ctx, worst.host.hashCode(),
            Intent(ctx, CheckLinkActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, verdicts.joinToString(" ") { it.url }).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        ctx.getSystemService(NotificationManager::class.java).notify(9_000 + (worst.host.hashCode() and 0xFF),
            Notification.Builder(ctx, Alerter.CH_LINKS).setSmallIcon(R.drawable.ic_stat_veyl)
                .setContentTitle(title).setContentText(worst.reasons.firstOrNull())
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_STATUS).setContentIntent(open).setAutoCancel(true).build())
        return true
    }
}

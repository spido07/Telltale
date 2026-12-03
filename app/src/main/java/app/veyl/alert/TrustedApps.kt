package app.veyl.alert

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.ContactsContract

/**
 * Trusted apps: everything they do is still recorded on the Timeline, but they never send a notification for
 * background data use or new permissions. Giving any app control of the screen, device admin or similar powerful
 * access still alerts, trusted or not, because that is how phones get taken over.
 *
 * Trusted by default: built-in system apps and the apps you chose as phone, messages, contacts and home screen.
 * A newly installed app is never trusted automatically.
 */
object TrustedApps {
    val ALWAYS_ALERT = setOf(NotifyCategory.SPECIAL_ACCESS, NotifyCategory.NEW_APP)

    fun resolve(defaults: Set<String>, added: Set<String>, removed: Set<String>): Set<String> = (defaults + added) - removed

    /** System apps plus the current dialer, SMS, contacts and launcher apps. */
    fun defaults(ctx: Context): Set<String> {
        val pm = ctx.packageManager
        val out = HashSet<String>()
        runCatching {
            (if (android.os.Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getInstalledApplications(0))
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }.mapTo(out) { it.packageName }
        }
        fun handler(i: Intent) = runCatching {
            (if (android.os.Build.VERSION.SDK_INT >= 33) pm.resolveActivity(i, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            else @Suppress("DEPRECATION") pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY))?.activityInfo?.packageName
        }.getOrNull()?.takeIf { it != "android" }
        listOfNotNull(
            handler(Intent(Intent.ACTION_DIAL)),
            handler(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:"))),
            handler(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)),
            handler(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)),
        ).forEach { out += it }
        // Role holders where Android lets an ordinary app ask (it answers only for itself on some versions).
        runCatching {
            val rm = ctx.getSystemService(RoleManager::class.java)
            listOf(RoleManager.ROLE_DIALER, RoleManager.ROLE_SMS, RoleManager.ROLE_HOME).forEach { r ->
                @Suppress("UNCHECKED_CAST")
                (RoleManager::class.java.getMethod("getRoleHolders", String::class.java).invoke(rm, r) as? List<String>)?.let(out::addAll)
            }
        }
        out -= ctx.packageName
        return out
    }

    /** The trusted set as notifications use it right now. */
    fun current(ctx: Context, prefs: NotifyPrefs): Set<String> = resolve(defaults(ctx), prefs.trustedAdded, prefs.trustedRemoved)
}

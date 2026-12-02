package app.veyl.system

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.veyl.core.AppSnapshot
import app.veyl.core.BatteryDumpParser
import app.veyl.core.BatteryHealth
import app.veyl.core.BatterySample
import app.veyl.work.Grants
import app.veyl.work.Source

class Collector(private val ctx: Context) : Source {
    private val pm = ctx.packageManager
    private val labels = HashMap<String, String>()
    private val system = HashSet<String>()

    override fun isSystem(pkg: String): Boolean = pkg in system || runCatching {
        (pm.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }.getOrDefault(false)

    override fun snapshot(): Map<String, AppSnapshot> {
        val pkgs = pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        val accessibility = runCatching {
            ctx.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .map { it.resolveInfo.serviceInfo.packageName }.toSet()
        }.getOrDefault(emptySet())
        val admins = runCatching {
            ctx.getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        val listeners = runCatching {
            Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
                .split(':').mapNotNull { it.substringBefore('/').takeIf(String::isNotBlank) }.toSet()
        }.getOrDefault(emptySet())
        val appOps = ctx.getSystemService(AppOpsManager::class.java)

        return pkgs.associate { pi ->
            val pkg = pi.packageName
            val label = runCatching { pi.applicationInfo?.loadLabel(pm)?.toString() }.getOrNull() ?: pkg
            labels[pkg] = label
            if (((pi.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0) system += pkg
            val requested = pi.requestedPermissions.orEmpty()
            val special = buildSet {
                if (pkg in accessibility) add("accessibility")
                if (pkg in admins) add("device_admin")
                if (pkg in listeners) add("notification_listener")
                fun op(perm: String, opStr: String, id: String) {
                    if (perm !in requested) return
                    val uid = pi.applicationInfo?.uid ?: return
                    val mode = runCatching { appOps.unsafeCheckOpNoThrow(opStr, uid, pkg) }.getOrNull()
                    if (mode == AppOpsManager.MODE_ALLOWED) add(id)
                }
                op(Manifest.permission.MANAGE_EXTERNAL_STORAGE, "android:manage_external_storage", "all_files")
                op(Manifest.permission.SYSTEM_ALERT_WINDOW, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, "overlay")
                op(Manifest.permission.PACKAGE_USAGE_STATS, AppOpsManager.OPSTR_GET_USAGE_STATS, "usage_access")
                op(Manifest.permission.REQUEST_INSTALL_PACKAGES, "android:request_install_packages", "install_unknown")
            }
            pkg to AppSnapshot(pkg, label, pi.versionName, pi.longVersionCode, installerOf(pkg), granted(pi), special)
        }
    }

    private fun granted(pi: PackageInfo): Set<String> {
        val req = pi.requestedPermissions ?: return emptySet()
        val flags = pi.requestedPermissionsFlags ?: return emptySet()
        return req.indices.filter { flags[it] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0 }.map { req[it] }.toSet()
    }

    private fun installerOf(pkg: String): String? =
        runCatching { pm.getInstallSourceInfo(pkg).installingPackageName }.getOrNull()

    override fun appOpsText(): String? =
        Shell.run("sh", "-c", "dumpsys appops | grep -E 'Package |^ {6}[A-Z]|Access: '", timeoutMs = 20_000)

    override fun grants() = Grants(
        dump = has("android.permission.DUMP"),
        appOps = has("android.permission.GET_APP_OPS_STATS"),
        acrossUsers = has("android.permission.INTERACT_ACROSS_USERS"),
        usageStats = has("android.permission.PACKAGE_USAGE_STATS"),
    )

    private fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun battery(): BatterySample {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        return BatterySample(System.currentTimeMillis(), if (level >= 0) level * 100 / scale else 0, plugged, temp)
    }

    fun voltage(): Double? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.takeIf { it > 0 }?.let { it / 1000.0 }

    fun chargeTimeRemainingMs(): Long? =
        ctx.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining().takeIf { it > 0 }

    fun health(): BatteryHealth = BatteryDumpParser.parse(Shell.run("dumpsys", "battery").orEmpty())

    /** Apps that used the most battery since the last full charge, as (label, percent of capacity). */
    fun topBatteryApps(limit: Int = 4): List<Pair<String, Double>> {
        val r = app.veyl.core.BatteryStatsParser.parse(Shell.run("dumpsys", "batterystats", "--charged", timeoutMs = 20_000).orEmpty())
        val cap = r.capacityMah ?: return emptyList()
        return r.appUsage.take(limit).mapNotNull { (uid, mah) ->
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: return@mapNotNull null
            labelOf(pkg) to mah * 100.0 / cap
        }
    }

    override fun labelOf(pkg: String): String = labels[pkg]
        ?: runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull()
        ?: pkg
}

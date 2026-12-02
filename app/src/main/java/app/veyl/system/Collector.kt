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
import app.veyl.core.AccessRecord
import app.veyl.core.AccessState
import app.veyl.core.AppSnapshot
import app.veyl.core.Rules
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

    /**
     * Last foreground/background access per app for the sensitive ops, straight from AppOpsService over binder.
     * The service builds the answer under its lock and returns it as a parcel, so nothing on Veyl's side can
     * hold that lock. (Never use `dumpsys appops` here: it writes while holding the lock; a stalled reader
     * hangs system_server until the watchdog restarts the framework.)
     */
    override fun accessRecords(): List<AccessRecord>? = runCatching<List<AccessRecord>?> {
        val aom = ctx.getSystemService(AppOpsManager::class.java)
        val ops = Rules.SENSITIVE_OPS.map { "android:" + it.lowercase() }.toTypedArray()
        val list = AppOpsManager::class.java.getMethod("getPackagesForOps", Array<String>::class.java)
            .invoke(aom, ops) as? List<*> ?: return@runCatching null
        val selfOnly = 1 // OP_FLAG_SELF: skip accesses made on another app's behalf (proxies)
        buildList<AccessRecord> {
            for (po in list) {
                po ?: continue
                val pkg = po.javaClass.getMethod("getPackageName").invoke(po) as String
                val entries = po.javaClass.getMethod("getOps").invoke(po) as List<*>
                for (e in entries) {
                    e ?: continue
                    val c = e.javaClass
                    val op = (c.getMethod("getOpStr").invoke(e) as String).removePrefix("android:").uppercase()
                    val fg = c.getMethod("getLastAccessForegroundTime", Int::class.javaPrimitiveType).invoke(e, selfOnly) as Long
                    val bg = c.getMethod("getLastAccessBackgroundTime", Int::class.javaPrimitiveType).invoke(e, selfOnly) as Long
                    if (fg > 0) add(AccessRecord(pkg, op, AccessState.OPEN, fg, false))
                    if (bg > 0) add(AccessRecord(pkg, op, AccessState.BACKGROUND, bg, false))
                }
            }
        }
    }.getOrNull()

    override fun grants() = Grants(
        appOps = has("android.permission.GET_APP_OPS_STATS"),
        batteryStats = has("android.permission.BATTERY_STATS"),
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

    /** Fuel-gauge charge counter in µAh at the current level (public API, no permission needed). */
    fun chargeCounterUah(): Long = runCatching {
        ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).toLong()
    }.getOrDefault(-1L)

    /** Battery usage since the last full charge from BatteryStatsManager over binder (needs BATTERY_STATS); null if unavailable. */
    private fun usageStats(): Pair<Double, List<Pair<Int, Double>>>? = runCatching<Pair<Double, List<Pair<Int, Double>>>?> {
        val bsm = ctx.getSystemService("batterystats") ?: return@runCatching null
        val stats = bsm.javaClass.getMethod("getBatteryUsageStats").invoke(bsm) ?: return@runCatching null
        try {
            val cap = stats.javaClass.getMethod("getBatteryCapacity").invoke(stats) as Double
            val uids = (stats.javaClass.getMethod("getUidBatteryConsumers").invoke(stats) as List<*>).mapNotNull { u ->
                u ?: return@mapNotNull null
                val uid = u.javaClass.getMethod("getUid").invoke(u) as Int
                val mah = u.javaClass.getMethod("getConsumedPower").invoke(u) as Double
                if (uid >= 10_000) uid to mah else null
            }.sortedByDescending { it.second }
            cap to uids
        } finally { runCatching { stats.javaClass.getMethod("close").invoke(stats) } }
    }.getOrNull()

    /** Design capacity in mAh; null if the phone does not report it. */
    fun designCapacityMah(): Int? = usageStats()?.first?.takeIf { it > 0 }?.toInt()

    /** Android's condition flag and (Android 14+) cycle count; Samsung often reports 0 cycles. */
    fun conditionAndCycles(): Pair<String, Int?> {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val cond = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Too cold"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
            else -> "Unknown"
        }
        val cycles = i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it > 0 }
        return cond to cycles
    }

    /** Apps that used the most battery since the last full charge, as (label, percent of capacity). */
    fun topBatteryApps(limit: Int = 4): List<Pair<String, Double>> {
        val (cap, uids) = usageStats() ?: return emptyList()
        if (cap <= 0) return emptyList()
        return uids.take(limit).mapNotNull { (uid, mah) ->
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: return@mapNotNull null
            labelOf(pkg) to mah * 100.0 / cap
        }
    }

    override fun labelOf(pkg: String): String = labels[pkg]
        ?: runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull()
        ?: pkg
}

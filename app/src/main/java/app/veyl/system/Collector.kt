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
        val pkgs = if (android.os.Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            else @Suppress("DEPRECATION") pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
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

    /**
     * Latest camera and microphone access per app from Android's own record: time, duration, the app's declared
     * feature tag and the app it acted for. Needs GET_APP_OPS_STATS; null without it. Same binder call as above.
     */
    fun sensorOps(): List<app.veyl.core.OpAccess>? = runCatching<List<app.veyl.core.OpAccess>?> {
        val aom = ctx.getSystemService(AppOpsManager::class.java)
        val list = AppOpsManager::class.java.getMethod("getPackagesForOps", Array<String>::class.java)
            .invoke(aom, arrayOf(AppOpsManager.OPSTR_CAMERA, AppOpsManager.OPSTR_RECORD_AUDIO)) as? List<*> ?: return@runCatching null
        val all = 0x1F // every OP_FLAG_*: the app itself and accesses through or for another app
        val ip = Int::class.javaPrimitiveType
        buildList {
            for (po in list) {
                po ?: continue
                val pkg = po.javaClass.getMethod("getPackageName").invoke(po) as String
                for (e in po.javaClass.getMethod("getOps").invoke(po) as List<*>) {
                    e ?: continue
                    val c = e.javaClass
                    val op = when (c.getMethod("getOpStr").invoke(e) as String) {
                        AppOpsManager.OPSTR_CAMERA -> "CAMERA"; AppOpsManager.OPSTR_RECORD_AUDIO -> "MIC"; else -> continue
                    }
                    val time = c.getMethod("getLastAccessTime", ip).invoke(e, all) as Long
                    if (time <= 0) continue
                    val dur = runCatching { c.getMethod("getLastDuration", ip).invoke(e, all) as Long }.getOrDefault(-1L)
                    val proxy = runCatching {
                        c.getMethod("getLastProxyInfo", ip).invoke(e, all)?.let { p -> p.javaClass.getMethod("getPackageName").invoke(p) as String? }
                    }.getOrNull()
                    // The feature tag whose access is the latest, when the app declared tags.
                    val tag = runCatching {
                        (c.getMethod("getAttributedOpEntries").invoke(e) as Map<*, *>).entries
                            .maxByOrNull { (_, v) -> v!!.javaClass.getMethod("getLastAccessTime", ip).invoke(v, all) as Long }?.key as String?
                    }.getOrNull()
                    add(app.veyl.core.OpAccess(pkg, op, time, dur, tag, proxy?.takeIf { it != pkg }))
                }
            }
        }
    }.getOrNull()

    /** The signing certificate's subject, e.g. "CN=…, O=Samsung Corporation, …"; null if unreadable. */
    fun signerSubject(pkg: String): String? = runCatching {
        val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo ?: return@runCatching null
        val sig = (if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory).firstOrNull() ?: return@runCatching null
        val cert = java.security.cert.CertificateFactory.getInstance("X.509")
            .generateCertificate(sig.toByteArray().inputStream()) as java.security.cert.X509Certificate
        cert.subjectX500Principal.name
    }.getOrNull()

    /** Signed with the phone's own platform key (the same as Android itself): made by the phone maker. */
    fun platformSigned(pkg: String): Boolean = runCatching { pm.checkSignatures("android", pkg) == PackageManager.SIGNATURE_MATCH }.getOrDefault(false)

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
        val charge = app.veyl.core.HealthMath.normalizeUah(chargeCounterUah()) ?: -1L
        return BatterySample(System.currentTimeMillis(), if (level >= 0) level * 100 / scale else 0, plugged, temp, charge)
    }

    /**
     * The phone's own battery health in percent (Android 14+), only where it reports one; null otherwise.
     * BatteryManager.BATTERY_PROPERTY_STATE_OF_HEALTH (10) is readable only with BATTERY_STATS on most phones.
     */
    fun systemHealthPercent(): Int? = if (android.os.Build.VERSION.SDK_INT < 34) null else runCatching {
        ctx.getSystemService(BatteryManager::class.java).getIntProperty(10).takeIf { it in 1..100 }
    }.getOrNull()

    /** Capacity when new from Android's power profile (no permission). Rejects the 1000 mAh placeholder some phones ship. */
    fun powerProfileMah(): Int? = runCatching {
        val c = Class.forName("com.android.internal.os.PowerProfile")
        val p = c.getConstructor(android.content.Context::class.java).newInstance(ctx)
        (c.getMethod("getBatteryCapacity").invoke(p) as Double).toInt().takeIf { it in 1500..20_000 }
    }.getOrNull()

    /** Phone-wide security settings for the Device Check: all public, read-only. */
    fun deviceFacts(): app.veyl.core.DeviceFacts {
        val cr = ctx.contentResolver
        fun global(name: String) = runCatching { Settings.Global.getInt(cr, name, 0) == 1 }.getOrDefault(false)
        fun secure(name: String, def: Int) = runCatching { Settings.Secure.getInt(cr, name, def) }.getOrDefault(def)
        val ime = runCatching { Settings.Secure.getString(cr, Settings.Secure.DEFAULT_INPUT_METHOD) }.getOrNull()?.substringBefore('/')
        return app.veyl.core.DeviceFacts(
            screenLock = runCatching { ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure }.getOrDefault(true),
            securityPatch = android.os.Build.VERSION.SECURITY_PATCH.orEmpty(),
            developerOptions = global(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
            usbDebugging = global(Settings.Global.ADB_ENABLED),
            wirelessDebugging = global("adb_wifi_enabled"),
            rooted = rooted(),
            bootUnlocked = sysProp("ro.boot.verifiedbootstate").let { it.isNotEmpty() && it != "green" } || sysProp("ro.boot.flash.locked") == "0",
            userCaCerts = runCatching {
                val ks = java.security.KeyStore.getInstance("AndroidCAStore").apply { load(null) }
                ks.aliases().toList().count { it.startsWith("user:") }
            }.getOrDefault(0),
            keyboard = ime,
            keyboardLabel = ime?.let { labelOf(it) },
            keyboardSystem = ime == null || isSystem(ime),
            // Shown only when notifications are on the lock screen and their content is allowed there.
            lockScreenContent = secure("lock_screen_show_notifications", 1) == 1 && secure("lock_screen_allow_private_notifications", 1) == 1,
            screenTimeoutMs = runCatching { Settings.System.getLong(cr, Settings.System.SCREEN_OFF_TIMEOUT) }.getOrDefault(30_000L),
            // No network permission (Veyl promises none): a VPN shows up as a tun/ppp interface; Private DNS from its setting.
            vpnActive = runCatching { java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().any { it.isUp && (it.name.startsWith("tun") || it.name.startsWith("ppp")) } }.getOrDefault(false),
            privateDns = runCatching { Settings.Global.getString(cr, "private_dns_mode") }.getOrNull()?.let { it != "off" },
        )
    }

    /** A su binary in the usual places, or a root manager app. Reads files and the app list only; never runs anything. */
    private fun rooted(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/sd/xbin/su", "/data/local/xbin/su",
            "/data/local/bin/su", "/system/bin/failsafe/su", "/debug_ramdisk/su")
        if (paths.any { runCatching { java.io.File(it).exists() }.getOrDefault(false) }) return true
        return listOf("com.topjohnwu.magisk", "me.weishu.kernelsu", "eu.chainfire.supersu", "com.noshufou.android.su")
            .any { runCatching { pm.getPackageInfo(it, 0); true }.getOrDefault(false) }
    }

    /** A read-only system property ("" when unknown or not readable). */
    private fun sysProp(name: String): String = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as String
    }.getOrDefault("")

    override fun securityState(): app.veyl.core.SecurityState =
        app.veyl.core.SecurityState.of(deviceFacts(), runCatching { ctx.getSystemService(android.os.PowerManager::class.java).currentThermalStatus }.getOrDefault(0))

    /** Storage and memory right now, for Device Check's health warnings. */
    fun healthFacts(): app.veyl.core.HealthFacts {
        val stat = runCatching { android.os.StatFs(android.os.Environment.getDataDirectory().path) }.getOrNull()
        val mem = android.app.ActivityManager.MemoryInfo().also { m -> runCatching { ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(m) } }
        return app.veyl.core.HealthFacts(stat?.availableBytes ?: 0, stat?.totalBytes ?: 0, mem.availMem, mem.totalMem, mem.lowMemory)
    }

    fun voltage(): Double? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.takeIf { it > 0 }?.let { it / 1000.0 }

    /** Battery current right now (µA or mA depending on the phone; see LivePower). 0 when unknown. */
    fun currentNowRaw(): Int = runCatching {
        ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    }.getOrDefault(0).let { if (it == Int.MIN_VALUE) 0 else it }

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

    /** Each app's battery use since the last full charge, by package (shared-uid apps count under their first package). */
    override fun appPower(): Map<String, Double>? {
        val (_, uids) = usageStats() ?: return null
        return uids.filter { it.second > 0.05 }.mapNotNull { (uid, mah) ->
            pm.getPackagesForUid(uid)?.firstOrNull()?.let { it to mah }
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
    }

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
        val cycles = if (android.os.Build.VERSION.SDK_INT < 34) null else i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it > 0 }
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

    /** True when the user switched on Usage access for Veyl in phone settings. */
    fun usageAccess(): Boolean = runCatching {
        ctx.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** Foreground-service starts and stops of the last [hours] hours, from Android's usage history. */
    fun serviceEvents(hours: Int = 72): List<app.veyl.core.ServiceEvent> = runCatching {
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val q = usm.queryEvents(now - hours * 3_600_000L, now)
        val e = android.app.usage.UsageEvents.Event()
        buildList {
            while (q.hasNextEvent()) {
                q.getNextEvent(e)
                when (e.eventType) {
                    android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_START -> add(app.veyl.core.ServiceEvent(e.packageName, true, e.timeStamp))
                    android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_STOP -> add(app.veyl.core.ServiceEvent(e.packageName, false, e.timeStamp))
                }
            }
        }
    }.getOrDefault(emptyList())

    /**
     * From the last [minutes] of usage history: the app on screen now (null if unknown) and the apps running a
     * foreground service now. Needs Usage access; without it both are empty.
     */
    fun liveApps(minutes: Int = 30): Pair<String?, Set<String>> = runCatching {
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val q = usm.queryEvents(now - minutes * 60_000L, now + 1_000)
        val e = android.app.usage.UsageEvents.Event()
        var top: String? = null
        val services = HashSet<String>()
        while (q.hasNextEvent()) {
            q.getNextEvent(e)
            when (e.eventType) {
                android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> top = e.packageName
                android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED -> if (top == e.packageName) top = null
                android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_START -> services += e.packageName
                android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_STOP -> services -= e.packageName
            }
        }
        top to services
    }.getOrDefault(null to emptySet())

    /** True when [pkg] holds [permission] right now. */
    fun holds(pkg: String, permission: String): Boolean =
        runCatching { pm.checkPermission(permission, pkg) == android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    /** When each app was last on screen, over the last [days] days. */
    fun lastUsed(days: Int = 60): Map<String, Long> = runCatching {
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        usm.queryAndAggregateUsageStats(now - days * 86_400_000L, now).mapValues { it.value.lastTimeUsed }
    }.getOrDefault(emptyMap())

    fun installTimes(pkgs: Collection<String>): Map<String, Long> = pkgs.mapNotNull { p ->
        runCatching { p to pm.getPackageInfo(p, 0).firstInstallTime }.getOrNull()
    }.toMap()

    override fun labelOf(pkg: String): String = labels[pkg]
        ?: runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull()
        ?: pkg
}

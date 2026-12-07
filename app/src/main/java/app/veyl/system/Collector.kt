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
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.veyl.core.AccessRecord
import app.veyl.core.AccessState
import app.veyl.core.AppSnapshot
import app.veyl.core.Rules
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

    override fun screenCaptures(): List<app.veyl.core.ScreenCapture>? = if (usageAccess()) sharePrompts() else captureOps()

    /** Screen-share prompts of the last [minutes], from the usage history (Usage access). See [app.veyl.core.SharePrompt]. */
    fun sharePrompts(minutes: Int = 30): List<app.veyl.core.ScreenCapture>? = runCatching<List<app.veyl.core.ScreenCapture>?> {
        // Android's own intent for the prompt names its screen, also on phones whose maker replaced it.
        val prompt = ctx.getSystemService(android.media.projection.MediaProjectionManager::class.java).createScreenCaptureIntent().component ?: return@runCatching null
        val now = System.currentTimeMillis()
        val q = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java).queryEvents(now - minutes * 60_000L, now + 1_000)
        val e = android.app.usage.UsageEvents.Event()
        val steps = buildList {
            while (q.hasNextEvent()) {
                q.getNextEvent(e)
                val kind = when (e.eventType) {
                    android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> app.veyl.core.UsageStep.Kind.RESUMED
                    android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED -> app.veyl.core.UsageStep.Kind.PAUSED
                    android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_START -> app.veyl.core.UsageStep.Kind.SERVICE_START
                    else -> continue
                }
                add(app.veyl.core.UsageStep(e.timeStamp, kind, e.packageName, e.className.orEmpty()))
            }
        }
        app.veyl.core.SharePrompt.find(steps, "${prompt.packageName}/${prompt.className}", homeAndSystemUi(), now,
            app.veyl.work.LiveWatch.displaysAdded, app.veyl.work.LiveWatch.accessChanged, ::sharesScreen)
    }.getOrNull()

    /** True when [cls] is a service [pkg] declares for recording or sharing the screen. */
    private fun sharesScreen(pkg: String, cls: String): Boolean = runCatching {
        pm.getServiceInfo(android.content.ComponentName(pkg, cls), 0).foregroundServiceType and
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION != 0
    }.getOrDefault(false)

    /** The home screen and the system bars: on screen often, but never the app using the camera or sharing the screen. */
    fun homeAndSystemUi(): Set<String> {
        val home = runCatching {
            pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        return setOfNotNull(home, "com.android.systemui", "android")
    }

    /**
     * Latest screen recording or sharing per app from the PROJECT_MEDIA app-op, for phones without Usage access. Android
     * checks the op before it shows its prompt, and writes that as a rejection even when the user then allows it: a
     * rejection means the app asked. Needs GET_APP_OPS_STATS; null without it. Same binder call as above.
     */
    private fun captureOps(): List<app.veyl.core.ScreenCapture>? = runCatching<List<app.veyl.core.ScreenCapture>?> {
        val aom = ctx.getSystemService(AppOpsManager::class.java)
        val list = AppOpsManager::class.java.getMethod("getPackagesForOps", Array<String>::class.java)
            .invoke(aom, arrayOf("android:project_media")) as? List<*> ?: return@runCatching null
        val all = 0x1F
        buildList {
            for (po in list) {
                po ?: continue
                val pkg = po.javaClass.getMethod("getPackageName").invoke(po) as String
                for (e in po.javaClass.getMethod("getOps").invoke(po) as List<*>) {
                    e ?: continue
                    val used = e.javaClass.getMethod("getLastAccessTime", Int::class.javaPrimitiveType).invoke(e, all) as Long
                    val asked = e.javaClass.getMethod("getLastRejectTime", Int::class.javaPrimitiveType).invoke(e, all) as Long
                    if (maxOf(used, asked) > 0) add(app.veyl.core.ScreenCapture(pkg, maxOf(used, asked), started = used >= asked))
                }
            }
        }
    }.getOrNull()

    /** TVs and other displays the screen is cast or mirrored to (public "presentation" displays; built-in screens are not listed). */
    override fun externalDisplays(): List<String>? = runCatching {
        ctx.getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplays(android.hardware.display.DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .filter { it.displayId != android.view.Display.DEFAULT_DISPLAY }.map { it.name }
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
    )

    private fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** Phone-wide security settings watched for changes (all public, read-only). */
    override fun securityState(): app.veyl.core.SecurityState {
        fun global(name: String) = runCatching { Settings.Global.getInt(ctx.contentResolver, name, 0) == 1 }.getOrDefault(false)
        return app.veyl.core.SecurityState(
            screenLock = runCatching { ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure }.getOrDefault(true),
            developerOptions = global(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
            usbDebugging = global(Settings.Global.ADB_ENABLED),
            adbWifi = global("adb_wifi_enabled"), // Settings.Global.ADB_WIFI_ENABLED, readable by any app
            patch = android.os.Build.VERSION.SECURITY_PATCH.orEmpty(),
        )
    }

    /** True when the user switched on Usage access for Veyl in phone settings. */
    fun usageAccess(): Boolean = runCatching {
        ctx.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** When the phone last started (wall clock). */
    private fun bootTime() = System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()

    /** Apps running a foreground service now, and since when. Needs Usage access; empty without it. */
    fun runningServices(hours: Int = 72): Map<String, Long> =
        app.veyl.core.AppActivity.runningNow(serviceEvents(hours), ctx.packageName, bootTime())

    /** Foreground-service starts and stops of the last [hours] hours, from Android's usage history. */
    private fun serviceEvents(hours: Int): List<app.veyl.core.ServiceEvent> = runCatching {
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val q = usm.queryEvents(now - hours * 3_600_000L, now)
        val e = android.app.usage.UsageEvents.Event()
        buildList {
            while (q.hasNextEvent()) {
                q.getNextEvent(e)
                when (e.eventType) {
                    android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_START -> add(app.veyl.core.ServiceEvent(e.packageName, true, e.timeStamp, e.className.orEmpty()))
                    android.app.usage.UsageEvents.Event.FOREGROUND_SERVICE_STOP -> add(app.veyl.core.ServiceEvent(e.packageName, false, e.timeStamp, e.className.orEmpty()))
                }
            }
        }
    }.getOrDefault(emptyList())

    /** The app on screen now, from the last [minutes] of usage history since the phone started; null if unknown or without Usage access. */
    fun topApp(minutes: Int = 30): String? = runCatching {
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val q = usm.queryEvents(maxOf(now - minutes * 60_000L, bootTime()), now + 1_000)
        val e = android.app.usage.UsageEvents.Event()
        var top: String? = null
        while (q.hasNextEvent()) {
            q.getNextEvent(e)
            when (e.eventType) {
                android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> top = e.packageName
                android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED -> if (top == e.packageName) top = null
            }
        }
        top
    }.getOrNull()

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

package com.skillquest.android.enforcement

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.domain.EnforcementMechanism
import com.skillquest.core.domain.EnforcementStatus
import com.skillquest.core.domain.PlatformType
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.CompiledDevicePolicy
import com.skillquest.core.ports.DeviceControlAdapter
import com.skillquest.core.ports.EnforcementAck
import com.skillquest.core.ports.SessionUnlockLease
import java.util.concurrent.atomic.AtomicReference

/**
 * Shared in-process enforcement state synchronized between [AndroidPlayControlAdapter]
 * and [PlayControlMonitorService]. Persisted policy snapshots live in `skillquest.db` (`device_policies`).
 */
object AndroidEnforcementRuntime {
    val restrictedPackages = AtomicReference<Set<String>>(emptySet())
    val activeSessionPackage = AtomicReference<String?>(null)
    val activeSessionMonotonicEndMs = AtomicReference<Long>(0L)
    val activeSessionId = AtomicReference<String?>(null)
    val tempUnlockMonotonicEndMs = AtomicReference<Long>(0L)
    val tempUnlockDurationMinutes = AtomicReference<Int>(0)

    fun startTemporaryUnlock(durationMinutes: Int) {
        val clamped = durationMinutes.coerceIn(1, 240)
        tempUnlockDurationMinutes.set(clamped)
        tempUnlockMonotonicEndMs.set(SystemClock.elapsedRealtime() + clamped * 60_000L)
    }

    fun endTemporaryUnlock() {
        tempUnlockMonotonicEndMs.set(0L)
        tempUnlockDurationMinutes.set(0)
    }

    fun remainingTemporaryUnlockSeconds(): Int {
        val end = tempUnlockMonotonicEndMs.get()
        if (end <= 0L) return 0
        val remMs = end - SystemClock.elapsedRealtime()
        if (remMs <= 0L) {
            endTemporaryUnlock()
            return 0
        }
        return ((remMs + 999L) / 1000L).toInt()
    }
}

/**
 * Android Device Admin / Device Owner Receiver (Tier B Dedicated Child Device, ADR-004).
 */
class PlayControlDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }
}

/**
 * Boot Receiver: ensures default-deny PlayControl monitoring resumes on device boot
 * before the child opens entertainment apps (DEVICE_INTEGRATION.md §2).
 */
class PlayControlBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (AndroidPlayControlAdapter.hasTierAPermissions(context)) {
                val svc = Intent(context, PlayControlMonitorService::class.java)
                context.startForegroundService(svc)
            }
        }
    }
}

/**
 * Android Tier A Foreground Monitor Service (`UsageStatsManager` + `SYSTEM_ALERT_WINDOW` overlay
 * + monotonic `SystemClock.elapsedRealtime()` expiration, PRD §9.3 & ADR-004).
 *
 * Does NOT use AccessibilityService.
 */
class PlayControlMonitorService : Service() {

    companion object {
        private const val CHANNEL_ID = "playcontrol_guard_channel"
        private const val NOTIFICATION_ID = 4101
        private const val POLL_INTERVAL_MS = 1000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var overlayView: LinearLayout? = null
    private var windowManager: WindowManager? = null

    private val pollRunnable = object : Runnable {
        override fun run() {
            evaluateForegroundPackage()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Clocky the Finder PlayControl Active")
            .setContentText("Monitoring approved entertainment app allowances")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        handler.post(pollRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        dismissLockOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun evaluateForegroundPackage() {
        val nowMono = SystemClock.elapsedRealtime()
        val endMono = AndroidEnforcementRuntime.activeSessionMonotonicEndMs.get()
        if (AndroidEnforcementRuntime.activeSessionPackage.get() != null && nowMono >= endMono) {
            // Monotonic timer expired (resilient to wall-clock rollback!) -> immediately relock
            AndroidEnforcementRuntime.activeSessionPackage.set(null)
            AndroidEnforcementRuntime.activeSessionId.set(null)
            AndroidEnforcementRuntime.activeSessionMonotonicEndMs.set(0L)
        }

        // Check parent temporary unlock lift (auto-relocks on monotonic expiration)
        val tempEndMono = AndroidEnforcementRuntime.tempUnlockMonotonicEndMs.get()
        if (tempEndMono > 0L) {
            if (nowMono < tempEndMono) {
                dismissLockOverlay()
                return
            } else {
                AndroidEnforcementRuntime.endTemporaryUnlock()
            }
        }

        val restricted = AndroidEnforcementRuntime.restrictedPackages.get()
        if (restricted.isEmpty()) {
            dismissLockOverlay()
            return
        }

        val fgPkg = queryCurrentForegroundPackage() ?: return
        val allowedPkg = AndroidEnforcementRuntime.activeSessionPackage.get()
        if (fgPkg in restricted && fgPkg != allowedPkg) {
            showLockOverlay(fgPkg)
        } else {
            dismissLockOverlay()
        }
    }

    private fun queryCurrentForegroundPackage(): String? {
        val usm = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val end = System.currentTimeMillis()
        val begin = end - 10_000L
        val events = usm.queryEvents(begin, end)
        val event = UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastPkg = event.packageName
            }
        }
        return lastPkg
    }

    private fun showLockOverlay(blockedPackage: String) {
        if (overlayView != null || !Settings.canDrawOverlays(this)) return
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#EE0F172A"))
            setPadding(48, 48, 48, 48)

            val title = TextView(context).apply {
                text = "App Locked by PlayControl"
                textSize = 24f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }
            val sub = TextView(context).apply {
                text = "Complete learning quests in Clocky the Finder to earn tokens and unlock $blockedPackage."
                textSize = 16f
                setTextColor(Color.parseColor("#CBD5E1"))
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 36)
            }
            val btn = Button(context).apply {
                text = "Return to Clocky the Finder"
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    if (launch != null) startActivity(launch)
                    dismissLockOverlay()
                }
            }
            addView(title)
            addView(sub)
            addView(btn)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        runCatching {
            windowManager?.addView(layout, params)
            overlayView = layout
        }
    }

    private fun dismissLockOverlay() {
        val current = overlayView ?: return
        runCatching { windowManager?.removeView(current) }
        overlayView = null
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "PlayControl Guard",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)
    }
}

/**
 * Production Android [DeviceControlAdapter] supporting both Tier B (Device Owner `setPackagesSuspended`)
 * and Tier A (Standard `UsageStatsManager` + `SYSTEM_ALERT_WINDOW`).
 *
 * Honesty Invariant (PRD §9.6):
 * - Never fakes `ACTIVE` if required OS permissions are absent.
 * - `hardwareVerified` remains `false` until `HW-01...HW-10` pass on physical Android hardware.
 */
class AndroidPlayControlAdapter(
    private val context: Context,
    private val clock: ClockPort,
    private val hardwareVerifiedFlag: Boolean = false
) : DeviceControlAdapter {

    private val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val adminComponent = ComponentName(context, PlayControlDeviceAdminReceiver::class.java)

    override val platform: PlatformType = PlatformType.ANDROID

    override val mechanism: EnforcementMechanism
        get() = if (isDeviceOwner()) EnforcementMechanism.ANDROID_DEVICE_OWNER else EnforcementMechanism.ANDROID_STANDARD

    private fun isDeviceOwner(): Boolean =
        runCatching { dpm.isDeviceOwnerApp(context.packageName) }.getOrDefault(false)

    override suspend fun getDeviceStatus(activeChildId: String?): EnforcementHealth {
        val checkedAt = clock.nowUtc().toString()
        if (isDeviceOwner()) {
            return EnforcementHealth(
                platform = PlatformType.ANDROID,
                mechanism = EnforcementMechanism.ANDROID_DEVICE_OWNER,
                status = EnforcementStatus.ACTIVE,
                missingPermissions = emptyList(),
                hardwareVerified = hardwareVerifiedFlag,
                activeChildId = activeChildId,
                checkedAtUtc = checkedAt
            )
        }

        val missing = missingTierAPermissions(context)
        val status = if (missing.isEmpty()) EnforcementStatus.ACTIVE else EnforcementStatus.PERMISSIONS_MISSING
        return EnforcementHealth(
            platform = PlatformType.ANDROID,
            mechanism = EnforcementMechanism.ANDROID_STANDARD,
            status = status,
            missingPermissions = missing,
            hardwareVerified = hardwareVerifiedFlag,
            activeChildId = activeChildId,
            checkedAtUtc = checkedAt
        )
    }

    override suspend fun syncPolicies(policy: CompiledDevicePolicy): EnforcementAck {
        AndroidEnforcementRuntime.restrictedPackages.set(policy.restrictedAndroidPackages.toSet())
        return applyRestrictions(policy)
    }

    override suspend fun applyRestrictions(policy: CompiledDevicePolicy): EnforcementAck {
        val packages = policy.restrictedAndroidPackages.toTypedArray()
        AndroidEnforcementRuntime.restrictedPackages.set(packages.toSet())

        if (isDeviceOwner()) {
            return runCatching {
                dpm.setUninstallBlocked(adminComponent, context.packageName, true)
                dpm.addUserRestriction(adminComponent, UserManager.DISALLOW_SAFE_BOOT)
                dpm.addUserRestriction(adminComponent, UserManager.DISALLOW_CONFIG_DATE_TIME)
                val allowed = AndroidEnforcementRuntime.activeSessionPackage.get()
                val toSuspend = packages.filter { it != allowed }.toTypedArray()
                if (toSuspend.isNotEmpty()) {
                    dpm.setPackagesSuspended(adminComponent, toSuspend, true)
                }
                EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Device Owner suspension applied")
            }.getOrElse {
                EnforcementAck(applied = false, statusAfter = EnforcementStatus.DEGRADED, detail = "Device Owner call failed: ${it.message}")
            }
        }

        if (!hasTierAPermissions(context)) {
            return EnforcementAck(
                applied = false,
                statusAfter = EnforcementStatus.PERMISSIONS_MISSING,
                detail = "Missing permissions: ${missingTierAPermissions(context).joinToString(", ")}"
            )
        }

        runCatching {
            context.startForegroundService(Intent(context, PlayControlMonitorService::class.java))
        }
        return EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Tier A foreground monitor active")
    }

    override suspend fun authorizeSession(lease: SessionUnlockLease): EnforcementAck {
        val pkg = lease.androidPackage
            ?: return EnforcementAck(applied = false, statusAfter = EnforcementStatus.DEGRADED, detail = "Missing Android package ID")

        val durationMs = lease.authorizedMinutes * 60_000L
        AndroidEnforcementRuntime.activeSessionId.set(lease.sessionId)
        AndroidEnforcementRuntime.activeSessionPackage.set(pkg)
        AndroidEnforcementRuntime.activeSessionMonotonicEndMs.set(lease.startedMonotonicMs + durationMs)

        if (isDeviceOwner()) {
            return runCatching {
                dpm.setPackagesSuspended(adminComponent, arrayOf(pkg), false)
                EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Device Owner unsuspended $pkg")
            }.getOrElse {
                AndroidEnforcementRuntime.activeSessionPackage.set(null)
                EnforcementAck(applied = false, statusAfter = EnforcementStatus.DEGRADED, detail = "Failed to unsuspend $pkg")
            }
        }

        if (!hasTierAPermissions(context)) {
            AndroidEnforcementRuntime.activeSessionPackage.set(null)
            return EnforcementAck(applied = false, statusAfter = EnforcementStatus.PERMISSIONS_MISSING, detail = "Tier A permissions missing")
        }

        return EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Tier A lease active for $pkg")
    }

    override suspend fun revokeSession(sessionId: String): EnforcementAck {
        val currentPkg = AndroidEnforcementRuntime.activeSessionPackage.get()
        AndroidEnforcementRuntime.activeSessionId.set(null)
        AndroidEnforcementRuntime.activeSessionPackage.set(null)
        AndroidEnforcementRuntime.activeSessionMonotonicEndMs.set(0L)

        if (isDeviceOwner() && currentPkg != null) {
            runCatching { dpm.setPackagesSuspended(adminComponent, arrayOf(currentPkg), true) }
        }
        return EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Session revoked & restrictions restored")
    }

    override suspend fun emergencyLock(): EnforcementAck {
        AndroidEnforcementRuntime.activeSessionId.set(null)
        AndroidEnforcementRuntime.activeSessionPackage.set(null)
        AndroidEnforcementRuntime.activeSessionMonotonicEndMs.set(0L)

        val pkgs = AndroidEnforcementRuntime.restrictedPackages.get().toTypedArray()
        if (isDeviceOwner() && pkgs.isNotEmpty()) {
            runCatching { dpm.setPackagesSuspended(adminComponent, pkgs, true) }
        }
        return EnforcementAck(applied = true, statusAfter = EnforcementStatus.ACTIVE, detail = "Emergency lock enforced")
    }

    companion object {
        fun hasTierAPermissions(context: Context): Boolean = missingTierAPermissions(context).isEmpty()

        fun missingTierAPermissions(context: Context): List<String> {
            val missing = mutableListOf<String>()
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
            if (mode != AppOpsManager.MODE_ALLOWED) {
                missing += "PACKAGE_USAGE_STATS"
            }
            if (!Settings.canDrawOverlays(context)) {
                missing += "SYSTEM_ALERT_WINDOW"
            }
            return missing
        }
    }
}

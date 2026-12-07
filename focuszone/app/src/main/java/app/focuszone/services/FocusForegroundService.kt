package app.focuszone.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.focuszone.blocking.AppUsageMonitor
import app.focuszone.blocking.BlockingPolicy
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSession
import app.focuszone.core.SessionPhase
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.sensors.MotionDetectionEngine
import app.focuszone.sensors.SensorRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps a real foreground session alive while the phone is face-down or the app is in the
 * background. The service owns sensor collection so placement, pickup detection and the timer do
 * not depend on a visible Compose screen.
 *
 * This is a normal foreground service with a visible, ongoing notification. It does not hide
 * itself, read screen content, or use private APIs.
 */
@AndroidEntryPoint
class FocusForegroundService : Service() {
    companion object {
        const val ACTION_START = "app.focuszone.action.START"
        const val ACTION_END = "app.focuszone.action.END"

        fun start(context: Context) {
            val intent = Intent(context, FocusForegroundService::class.java)
                .setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun end(context: Context) {
            val intent = Intent(context, FocusForegroundService::class.java)
                .setAction(ACTION_END)
            context.startService(intent)
        }
    }

    @Inject lateinit var sessionManager: FocusSessionManager
    @Inject lateinit var sensorRepository: SensorRepository
    @Inject lateinit var motionEngine: MotionDetectionEngine
    @Inject lateinit var notifications: FocusNotificationManager
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var usageMonitor: AppUsageMonitor

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sensorJob: Job? = null
    private var notificationJob: Job? = null
    private var lastFlaggedPackage: String? = null
    private var lastFlaggedAt = 0L

    override fun onCreate() {
        super.onCreate()
        notifications.ensureChannels()
        ServiceCompat.startForeground(
            this,
            FocusNotificationManager.ONGOING_ID,
            notifications.ongoing(null, 0),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        notificationJob = serviceScope.launch {
            while (isActive) {
                val session = sessionManager.session.value
                if (session == null) {
                    stopSessionService()
                    break
                }
                if (session.isFinished) {
                    notifications.showComplete(session)
                    notifications.cancelWarning()
                    notifications.cancelPlacement()
                    notifications.cancelDistraction()
                    stopSessionService()
                    break
                }
                ServiceCompat.startForeground(
                    this@FocusForegroundService,
                    FocusNotificationManager.ONGOING_ID,
                    notifications.ongoing(session, sessionManager.remainingMs.value),
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else {
                        0
                    },
                )
                updateGuard(session)
                delay(1_000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END -> {
                sessionManager.cancelSession()
                return START_NOT_STICKY
            }
            else -> startMonitoring()
        }
        return START_STICKY
    }

    private fun startMonitoring() {
        if (sensorJob?.isActive == true) return
        notifications.cancelWarning()
        notifications.cancelPlacement()
        syncSensitivity()
        sensorJob = serviceScope.launch {
            launch {
                settingsRepository.settings.collectLatest { settings ->
                    motionEngine.setSensitivity(settings.motionSensitivity)
                }
            }
            launch {
                motionEngine.events.collect { event -> sessionManager.onMotionEvent(event) }
            }
            launch {
                sensorRepository.samples().collect { sample -> motionEngine.onSample(sample) }
            }
        }
        sessionManager.session.value?.let { session ->
            if (session.phase is SessionPhase.AwaitingPlacement) {
                notifications.showPlacementReminder()
            }
        }
    }

    private fun syncSensitivity() {
        motionEngine.setSensitivity(settingsRepository.settings.value.motionSensitivity)
    }

    private fun updateGuard(session: FocusSession) {
        if (session.phase !is SessionPhase.LockedIn) return
        val settings = settingsRepository.settings.value
        if (!settings.appGuardEnabled || settings.selectedPackages.isEmpty()) return
        // UsageStats is comparatively expensive; a 3 second cadence is enough to catch a
        // distraction without draining the battery.
        if (SystemClock.elapsedRealtime() % 3_000L > 1_100L) return
        val packageName = usageMonitor.foregroundPackage() ?: return
        if (packageName == lastFlaggedPackage &&
            SystemClock.elapsedRealtime() - lastFlaggedAt < 60_000L
        ) {
            return
        }
        val decision = BlockingPolicy.decide(
            packageName = packageName,
            selectedPackages = settings.selectedPackages,
            sessionActive = true,
            appGuardEnabled = settings.appGuardEnabled,
            strictMode = session.mode == FocusMode.STRICT,
            // Background activity launches are restricted; the notification is the reliable
            // path. Home redirection is handled by the optional accessibility service.
            returnHomeEnabled = false,
            accessibilityEnabled = false,
            ownPackage = this.packageName,
            launcherPackage = launcherPackage(),
            essentialPackages = emptySet(),
        )
        if (!decision.shouldNotify) return
        lastFlaggedPackage = packageName
        lastFlaggedAt = SystemClock.elapsedRealtime()
        notifications.showDistraction(
            packageLabel = appLabel(packageName),
            remainingMs = sessionManager.remainingMs.value,
        )
    }

    private fun launcherPackage(): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }?.activityInfo?.packageName
    }

    private fun appLabel(packageName: String): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, 0)
        }
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    private fun stopSessionService() {
        sensorJob?.cancel()
        sensorJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        sensorJob?.cancel()
        notificationJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

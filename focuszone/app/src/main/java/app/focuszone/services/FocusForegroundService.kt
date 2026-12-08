package app.focuszone.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
    @Inject lateinit var sounds: SoundManager
    @Inject lateinit var haptics: HapticManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cpuLock: PowerManager.WakeLock? = null
    private var sensorJob: Job? = null
    private var notificationJob: Job? = null
    private var lastFlaggedPackage: String? = null
    private var lastFlaggedAt = 0L
    private var lastGuardPollAt = 0L
    private var warningShown = false
    private data class AlertOutput(val sessionId: String, val sound: Boolean, val vibration: Boolean)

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
        serviceScope.launch {
            combine(sessionManager.session, settingsRepository.settings) { session, settings ->
                session?.takeIf { it.isWarning }?.let {
                    AlertOutput(it.id, settings.soundsEnabled, settings.hapticsEnabled)
                }
            }.distinctUntilChanged().collectLatest { alert ->
                if (alert == null || (!alert.sound && !alert.vibration)) return@collectLatest
                try {
                    var pulse = 0
                    while (isActive) {
                        if (alert.sound) sounds.playMovementAlarm()
                        // Leave a quiet sensor window long enough to recognize a face-down return.
                        if (alert.vibration && pulse == 0) haptics.movementAlarm()
                        pulse = (pulse + 1) % 5
                        delay(720L)
                    }
                } finally {
                    if (alert.sound) sounds.stopMovementAlarm()
                    if (alert.vibration) haptics.stopMovementAlarm()
                }
            }
        }
        notificationJob = serviceScope.launch {
            sessionManager.awaitRestored()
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
                val placement = session.phase as? SessionPhase.AwaitingPlacement
                if (placement != null &&
                    SystemClock.elapsedRealtime() - placement.sinceElapsedRealtimeMs >= 10 * 60_000L
                ) {
                    sessionManager.cancelSession()
                    continue
                }
                if (session.timerOnly) sensorJob?.cancel()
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
                if (session.isWarning != warningShown) {
                    warningShown = session.isWarning
                    if (warningShown) notifications.showWarning(session)
                    else notifications.cancelWarning()
                }
                if (session.phase !is SessionPhase.AwaitingPlacement) notifications.cancelPlacement()
                updateGuard(session)
                delay(1_000L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_END -> {
                serviceScope.launch {
                    sessionManager.awaitRestored()
                    sessionManager.cancelSession()
                }
                return START_NOT_STICKY
            }
            else -> startMonitoring()
        }
        return START_STICKY
    }

    private fun startMonitoring() {
        if (cpuLock?.isHeld != true) {
            // Partial only: the display can turn off normally. Bound the lock even if cleanup fails.
            cpuLock = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:focusSession")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(135 * 60_000L)
                }
        }
        if (sensorJob?.isActive == true) return
        notifications.cancelWarning()
        notifications.cancelPlacement()
        syncSensitivity()
        sensorJob = serviceScope.launch {
            sessionManager.awaitRestored()
            val session = sessionManager.session.value ?: return@launch
            if (session.isFinished || session.timerOnly) return@launch
            motionEngine.reset()
            motionEngine.setSensorAvailability(sensorRepository.hasMotionSensors)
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
        if (session.deadlineElapsedRealtimeMs == null || session.isFinished) return
        val settings = settingsRepository.settings.value
        if (!settings.appGuardEnabled || session.selectedPackages.isEmpty()) return
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive != true) return
        // UsageStats is comparatively expensive; a 3 second cadence is enough to catch a
        // distraction without draining the battery.
        val now = SystemClock.elapsedRealtime()
        if (now - lastGuardPollAt < 3_000L) return
        lastGuardPollAt = now
        val packageName = usageMonitor.foregroundPackage() ?: return
        if (packageName == lastFlaggedPackage &&
            SystemClock.elapsedRealtime() - lastFlaggedAt < 60_000L
        ) {
            return
        }
        val decision = BlockingPolicy.decide(
            packageName = packageName,
            selectedPackages = session.selectedPackages,
            sessionActive = true,
            appGuardEnabled = settings.appGuardEnabled,
            strictMode = session.mode == FocusMode.STRICT,
            // Background activity launches are restricted; the notification is the reliable
            // path. Home redirection is handled by the optional accessibility service.
            returnHomeEnabled = false,
            accessibilityEnabled = false,
            ownPackage = this.packageName,
            launcherPackage = launcherPackage(),
            essentialPackages = setOfNotNull(
                getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage,
                android.provider.Telephony.Sms.getDefaultSmsPackage(this),
            ),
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
        cpuLock?.let { if (it.isHeld) it.release() }
        cpuLock = null
        sensorJob?.cancel()
        notificationJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

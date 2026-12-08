package app.focuszone.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.focuszone.blocking.AppUsageMonitor
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSettings
import app.focuszone.core.FocusStatistics
import app.focuszone.core.SessionPhase
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.domain.repository.StatisticsRepository
import app.focuszone.sensors.MotionDetectionEngine
import app.focuszone.sensors.MotionStatus
import app.focuszone.services.FocusForegroundService
import app.focuszone.services.FocusSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

@HiltViewModel
class FocusViewModel @Inject constructor(
    private val sessionManager: FocusSessionManager,
    private val settingsRepository: SettingsRepository,
    private val statisticsRepository: StatisticsRepository,
    motionEngine: MotionDetectionEngine,
    private val usageMonitor: AppUsageMonitor,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val session = sessionManager.session
    val restored = sessionManager.restored
    val remainingMs = sessionManager.remainingMs
    val motionStatus: StateFlow<MotionStatus> = motionEngine.status
    val settings: StateFlow<FocusSettings> = settingsRepository.settings

    val statistics: StateFlow<FocusStatistics> = statisticsRepository.statistics()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FocusStatistics(),
        )

    val history: StateFlow<List<FocusSessionRecord>> = statisticsRepository.history
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private val _loadingApps = MutableStateFlow(false)
    val loadingApps: StateFlow<Boolean> = _loadingApps.asStateFlow()

    init {
        loadInstalledApps()
    }

    fun startFocus(minutes: Int, mode: FocusMode) {
        sessionManager.configure(minutes * 60_000L, mode)
    }

    fun beginScan() {
        sessionManager.beginScan()
    }

    fun observeZone(sessionId: String, inside: Boolean?) {
        sessionManager.observeZone(sessionId, inside, motionStatus.value)
    }

    fun beginWithoutAr() {
        sessionManager.beginPlacementWithoutAr()
        FocusForegroundService.start(context)
    }

    fun finishZone() {
        val phase = sessionManager.session.value?.phase
        if (phase is SessionPhase.ScanningSurface || phase is SessionPhase.Configuring) {
            sessionManager.zonePlaced()
        }
        sessionManager.awaitPlacement()
        FocusForegroundService.start(context)
    }

    fun confirmPlacementWithoutAr() {
        sessionManager.beginPlacementWithoutAr()
        FocusForegroundService.start(context)
    }

    fun startTimerOnly() {
        sessionManager.phonePlaced(timerOnly = true)
        FocusForegroundService.start(context)
    }

    fun cancelSession() {
        sessionManager.cancelSession()
    }

    fun clearResult() {
        sessionManager.reset()
    }

    fun updateSettings(transform: (FocusSettings) -> FocusSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun setSelectedPackages(packages: Set<String>) {
        updateSettings { it.copy(selectedPackages = packages) }
    }

    fun clearHistory() {
        viewModelScope.launch { statisticsRepository.deleteAll() }
    }

    fun hasUsageAccess(): Boolean = usageMonitor.hasUsageAccess()

    fun isAccessibilityEnabled(): Boolean {
        return isServiceEnabled(app.focuszone.blocking.FocusAccessibilityService::class.java)
    }

    fun isSocialGuardEnabled(): Boolean {
        return isServiceEnabled(app.focuszone.blocking.SocialAccessibilityService::class.java)
    }

    private fun isServiceEnabled(serviceClass: Class<*>): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any {
                val info = it.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == serviceClass.name
            }
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openUsageAccessSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { openAppSettings() }
    }

    fun openAccessibilitySettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { openAppSettings() }
    }

    fun openBatterySettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { openAppSettings() }
    }

    fun openAppSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun loadInstalledApps() {
        if (_loadingApps.value) return
        _loadingApps.value = true
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.queryIntentActivities(
                        intent,
                        PackageManager.ResolveInfoFlags.of(0L),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.queryIntentActivities(intent, 0)
                }
                resolved.asSequence()
                    .mapNotNull { info -> info.activityInfo?.packageName }
                    .distinct()
                    .filter { it != context.packageName }
                    .map { packageName ->
                        val label = runCatching {
                            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                context.packageManager.getApplicationInfo(
                                    packageName,
                                    PackageManager.ApplicationInfoFlags.of(0L),
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                context.packageManager.getApplicationInfo(packageName, 0)
                            }
                            context.packageManager.getApplicationLabel(appInfo).toString()
                        }.getOrDefault(packageName)
                        InstalledApp(
                            packageName = packageName,
                            label = label,
                            icon = appIcon(packageName),
                        )
                    }
                    .sortedBy { it.label.lowercase() }
                    .toList()
            }
            _installedApps.value = apps
            _loadingApps.value = false
        }
    }

    private fun appIcon(packageName: String): ImageBitmap? = runCatching {
        val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
        drawable.toBitmap(width = 96, height = 96).asImageBitmap()
    }.getOrNull()
}

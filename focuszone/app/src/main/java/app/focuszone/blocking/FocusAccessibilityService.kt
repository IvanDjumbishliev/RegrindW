package app.focuszone.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.app.KeyguardManager
import android.os.PowerManager
import app.focuszone.core.FocusMode
import app.focuszone.core.SessionPhase
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.services.FocusNotificationManager
import app.focuszone.services.FocusSessionManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Optional app guard. It receives only window-state package names and never retrieves window
 * content, text, passwords, or keystrokes (`canRetrieveWindowContent=false`).
 *
 * Even when enabled it acts only during an active Locked In phase, only for apps the user has
 * explicitly selected, and never for dialers, messaging, settings, system UI, launchers,
 * permission controllers, or Focus Zone itself.
 */
@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {
    @Inject lateinit var sessionManager: FocusSessionManager
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var notifications: FocusNotificationManager

    private var lastPackage: String? = null
    private var lastActionAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }
        val packageName = event.packageName?.toString() ?: return
        if (packageName == lastPackage) return
        lastPackage = packageName

        val session = sessionManager.session.value ?: return
        if (session.deadlineElapsedRealtimeMs == null || session.isFinished ||
            sessionManager.remainingFor(session) == 0L
        ) return
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            getSystemService(PowerManager::class.java)?.isInteractive != true
        ) return
        val settings = settingsRepository.settings.value
        if (!settings.appGuardEnabled) return

        val decision = BlockingPolicy.decide(
            packageName = packageName,
            selectedPackages = session.selectedPackages,
            sessionActive = true,
            appGuardEnabled = settings.appGuardEnabled,
            strictMode = session.mode == FocusMode.STRICT,
            returnHomeEnabled = settings.returnHomeEnabled,
            accessibilityEnabled = true,
            ownPackage = this.packageName,
            launcherPackage = launcherPackage(),
            essentialPackages = setOfNotNull(
                getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage,
                android.provider.Telephony.Sms.getDefaultSmsPackage(this),
            ),
        )
        if (!decision.shouldNotify) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastActionAt < 1_200L) return
        lastActionAt = now

        notifications.showDistraction(
            packageLabel = appLabel(packageName),
            remainingMs = sessionManager.remainingMs.value,
        )

        if (decision.shouldReturnHome && isThirdPartyApp(packageName)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() = Unit

    @Suppress("DEPRECATION")
    private fun isThirdPartyApp(packageName: String): Boolean = runCatching {
        val flags = packageManager.getApplicationInfo(packageName, 0).flags
        val systemFlags = android.content.pm.ApplicationInfo.FLAG_SYSTEM or
            android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        flags and systemFlags == 0
    }.getOrDefault(false)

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
}

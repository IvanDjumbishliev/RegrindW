package app.focuszone.blocking

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.focuszone.domain.repository.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Separate, user-enabled service. Only structural identifiers are inspected and kept in memory. */
@AndroidEntryPoint
class SocialAccessibilityService : AccessibilityService() {
    @Inject lateinit var settingsRepository: SettingsRepository

    private data class Window(val packageName: String, val id: Int, val activity: String)

    private val handler = Handler(Looper.getMainLooper())
    private var inspectionPending = false
    private val inspect = Runnable {
        inspectionPending = false
        inspectForeground()
    }
    private var window: Window? = null
    private var lastBlockMs: Long? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val observedPackage = event?.packageName?.toString() ?: return
        if (observedPackage !in TikTokChatPolicy.packages ||
            !settingsRepository.settings.value.tiktokChatOnly
        ) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val name = event.className?.toString().orEmpty()
            if (name.startsWith("com.ss.android.") && name.endsWith("Activity")) {
                window = Window(observedPackage, event.windowId, name)
            }
        }
        // Let the new layout settle; don't restart the timer for every frame of a scrolling feed.
        if (!inspectionPending) inspectionPending = handler.postDelayed(inspect, 180L)
    }

    private fun inspectForeground() {
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            getSystemService(PowerManager::class.java)?.isInteractive != true
        ) return
        if (!settingsRepository.settings.value.tiktokChatOnly) return

        val root = rootInActiveWindow ?: return
        val observedPackage = root.packageName?.toString() ?: return
        if (observedPackage !in TikTokChatPolicy.packages) return
        val activity = window?.takeIf { it.packageName == observedPackage && it.id == root.windowId }?.activity
        val visibleIds = (TikTokChatPolicy.inboxIds + TikTokChatPolicy.videoIds).filterTo(mutableSetOf()) {
            root.hasVisibleId(observedPackage, it)
        }
        if (TikTokChatPolicy.allows(activity, visibleIds)) return

        val now = SystemClock.elapsedRealtime()
        if (lastBlockMs?.let { now - it < 650L } == true) return
        lastBlockMs = now
        try {
            startActivity(
                Intent(this, TikTokBlockedActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(TikTokBlockedActivity.EXTRA_PACKAGE, observedPackage),
            )
        } catch (_: SecurityException) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun AccessibilityNodeInfo.hasVisibleId(packageName: String, id: String): Boolean =
        findAccessibilityNodeInfosByViewId("$packageName:id/$id").any { it.isVisibleToUser }

    override fun onInterrupt() {
        handler.removeCallbacks(inspect)
        inspectionPending = false
    }

    override fun onDestroy() {
        onInterrupt()
        super.onDestroy()
    }
}

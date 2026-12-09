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
import android.widget.Toast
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
    private var openingInboxUntil = 0L
    private var reelBackPending = false
    private val finishClosingReels = Runnable {
        reelBackPending = false
        if (canInspect() && settingsRepository.settings.value.blockInstagramReels) {
            val root = rootInActiveWindow
            if (root?.packageName?.toString() == InstagramReelsPolicy.PACKAGE && isReelsViewer(root)) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val observedPackage = event?.packageName?.toString() ?: return
        val settings = settingsRepository.settings.value
        val monitorTikTok = observedPackage in TikTokChatPolicy.packages && settings.tiktokChatOnly
        val monitorInstagram = observedPackage == InstagramReelsPolicy.PACKAGE && settings.blockInstagramReels
        if (!monitorTikTok && !monitorInstagram) return
        if (monitorTikTok && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val name = event.className?.toString().orEmpty()
            if (name == TikTokChatPolicy.NATIVE_LINK_ACTIVITY) {
                openingInboxUntil = SystemClock.elapsedRealtime() + 1_500L
            }
            if (name.startsWith("com.ss.android.") && name.endsWith("Activity")) {
                window = Window(observedPackage, event.windowId, name)
            }
        }
        // Let the new layout settle; don't restart the timer for every frame of a scrolling feed.
        scheduleInspection(180L)
    }

    private fun scheduleInspection(delayMs: Long) {
        if (!inspectionPending) inspectionPending = handler.postDelayed(inspect, delayMs)
    }

    private fun canInspect(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false &&
            getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun inspectForeground() {
        if (!canInspect()) return
        val root = rootInActiveWindow ?: return
        val observedPackage = root.packageName?.toString() ?: return
        val settings = settingsRepository.settings.value
        when {
            observedPackage == InstagramReelsPolicy.PACKAGE && settings.blockInstagramReels -> closeReels(root)
            observedPackage in TikTokChatPolicy.packages && settings.tiktokChatOnly -> guardTikTok(root, observedPackage)
        }
    }

    private fun guardTikTok(root: AccessibilityNodeInfo, observedPackage: String) {
        val activity = window?.takeIf { it.packageName == observedPackage && it.id == root.windowId }?.activity
        val visibleIds = (TikTokChatPolicy.inboxIds + TikTokChatPolicy.videoIds).filterTo(mutableSetOf()) {
            root.hasVisibleId(observedPackage, it)
        }
        if (TikTokChatPolicy.allows(activity, visibleIds)) {
            openingInboxUntil = 0L
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (activity == TikTokChatPolicy.NATIVE_LINK_ACTIVITY && now < openingInboxUntil) {
            // Let the link router finish. A feed or other destination is still checked normally.
            scheduleInspection(openingInboxUntil - now)
            return
        }
        val inboxNotRecognized = openingInboxUntil > 0L && now - openingInboxUntil < 3_000L
        openingInboxUntil = 0L
        if (lastBlockMs?.let { now - it < 650L } == true) return
        lastBlockMs = now
        try {
            startActivity(
                Intent(this, TikTokBlockedActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(TikTokBlockedActivity.EXTRA_PACKAGE, observedPackage)
                    .putExtra(TikTokBlockedActivity.EXTRA_INBOX_NOT_RECOGNIZED, inboxNotRecognized),
            )
        } catch (_: SecurityException) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun closeReels(root: AccessibilityNodeInfo) {
        if (reelBackPending || !isReelsViewer(root)) return
        Toast.makeText(this, "Instagram Reels blocked", Toast.LENGTH_SHORT).show()
        if (performGlobalAction(GLOBAL_ACTION_BACK)) {
            reelBackPending = handler.postDelayed(finishClosingReels, 600L)
        } else {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun isReelsViewer(root: AccessibilityNodeInfo): Boolean =
        InstagramReelsPolicy.blocks(
            InstagramReelsPolicy.viewerIds.filterTo(mutableSetOf()) {
                root.hasVisibleId(InstagramReelsPolicy.PACKAGE, it)
            },
        )

    private fun AccessibilityNodeInfo.hasVisibleId(packageName: String, id: String): Boolean =
        findAccessibilityNodeInfosByViewId("$packageName:id/$id").any { it.isVisibleToUser }

    override fun onInterrupt() {
        handler.removeCallbacks(inspect)
        inspectionPending = false
        handler.removeCallbacks(finishClosingReels)
        reelBackPending = false
    }

    override fun onDestroy() {
        onInterrupt()
        super.onDestroy()
    }
}

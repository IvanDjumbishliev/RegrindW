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
    private var lastTikTokBlockMs: Long? = null
    private var lastInstagramBlockMs: Long? = null
    private var tiktokStartupAt: Long? = null
    private var openingInbox = false
    private var reelBackPending = false
    private val finishClosingReels = Runnable {
        reelBackPending = false
        if (canInspect() && settingsRepository.settings.value.blockInstagramScrolling) {
            val root = rootInActiveWindow
            if (root?.packageName?.toString() == InstagramScrollingPolicy.PACKAGE && isReelsViewer(root)) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val observedPackage = event?.packageName?.toString() ?: return
        val settings = settingsRepository.settings.value
        val monitorTikTok = observedPackage in TikTokChatPolicy.packages && settings.tiktokChatOnly
        val monitorInstagram = observedPackage == InstagramScrollingPolicy.PACKAGE && settings.blockInstagramScrolling
        if (!monitorTikTok && !monitorInstagram) return
        if (monitorTikTok && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val name = event.className?.toString().orEmpty()
            if (name.startsWith("com.ss.android.") && name.endsWith("Activity")) {
                if (TikTokChatPolicy.isStartupActivity(name) && tiktokStartupAt == null) {
                    tiktokStartupAt = SystemClock.elapsedRealtime()
                }
                if (name == TikTokChatPolicy.NATIVE_LINK_ACTIVITY) openingInbox = true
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
            observedPackage == InstagramScrollingPolicy.PACKAGE && settings.blockInstagramScrolling -> guardInstagram(root)
            observedPackage in TikTokChatPolicy.packages && settings.tiktokChatOnly -> guardTikTok(root, observedPackage)
        }
    }

    private fun guardTikTok(root: AccessibilityNodeInfo, observedPackage: String) {
        val activity = window?.takeIf { it.packageName == observedPackage && it.id == root.windowId }?.activity
        val visibleIds = (TikTokChatPolicy.inboxIds + TikTokChatPolicy.videoIds).filterTo(mutableSetOf()) {
            root.hasVisibleId(observedPackage, it)
        }
        val versionCode = if (TikTokChatPolicy.needsInboxVersionCheck(visibleIds)) {
            runCatching { installedVersionCode(observedPackage) }.getOrNull()
        } else null
        if (TikTokChatPolicy.allows(activity, visibleIds, versionCode)) {
            tiktokStartupAt = null
            openingInbox = false
            return
        }

        val now = SystemClock.elapsedRealtime()
        val startingAt = tiktokStartupAt
        if (startingAt != null && TikTokChatPolicy.waitForStartup(activity, visibleIds, now - startingAt)) {
            // Router and splash are transient. Recheck promptly if the next window is a feed.
            scheduleInspection(180L)
            return
        }
        if (lastTikTokBlockMs?.let { now - it < 650L } == true) {
            scheduleInspection(180L)
            return
        }
        val inboxNotRecognized = openingInbox
        tiktokStartupAt = null
        openingInbox = false
        lastTikTokBlockMs = now
        showBlockedScreen(observedPackage, inboxNotRecognized)
    }

    @Suppress("DEPRECATION")
    private fun installedVersionCode(packageName: String): Long =
        packageManager.getPackageInfo(packageName, 0).longVersionCode

    private fun guardInstagram(root: AccessibilityNodeInfo) {
        if (isReelsViewer(root)) {
            closeReels()
            return
        }
        val packageName = InstagramScrollingPolicy.PACKAGE
        val ids = (InstagramScrollingPolicy.feedIds + InstagramScrollingPolicy.messageIds)
            .filterTo(mutableSetOf()) { root.hasVisibleId(packageName, it) }
        val selected = InstagramScrollingPolicy.feedTabs.filterTo(mutableSetOf()) { id ->
            root.findAccessibilityNodeInfosByViewId("$packageName:id/$id")
                .any { it.isVisibleToUser && it.isSelected }
        }
        if (!InstagramScrollingPolicy.blocksFeed(ids, selected)) return

        val now = SystemClock.elapsedRealtime()
        if (lastInstagramBlockMs?.let { now - it < 650L } == true) return
        lastInstagramBlockMs = now
        showBlockedScreen(packageName)
    }

    private fun showBlockedScreen(observedPackage: String, inboxNotRecognized: Boolean = false) {
        try {
            startActivity(
                Intent(this, SocialBlockedActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(SocialBlockedActivity.EXTRA_PACKAGE, observedPackage)
                    .putExtra(SocialBlockedActivity.EXTRA_INBOX_NOT_RECOGNIZED, inboxNotRecognized),
            )
        } catch (_: SecurityException) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun closeReels() {
        if (reelBackPending) return
        Toast.makeText(this, "Instagram Reels blocked", Toast.LENGTH_SHORT).show()
        if (performGlobalAction(GLOBAL_ACTION_BACK)) {
            reelBackPending = handler.postDelayed(finishClosingReels, 600L)
        } else {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun isReelsViewer(root: AccessibilityNodeInfo): Boolean =
        InstagramScrollingPolicy.blocksReels(
            InstagramScrollingPolicy.viewerIds.filterTo(mutableSetOf()) {
                root.hasVisibleId(InstagramScrollingPolicy.PACKAGE, it)
            },
        )

    private fun AccessibilityNodeInfo.hasVisibleId(packageName: String, id: String): Boolean =
        findAccessibilityNodeInfosByViewId("$packageName:id/$id").any { it.isVisibleToUser }

    override fun onInterrupt() {
        handler.removeCallbacks(inspect)
        inspectionPending = false
        handler.removeCallbacks(finishClosingReels)
        reelBackPending = false
        tiktokStartupAt = null
        openingInbox = false
    }

    override fun onDestroy() {
        onInterrupt()
        super.onDestroy()
    }
}

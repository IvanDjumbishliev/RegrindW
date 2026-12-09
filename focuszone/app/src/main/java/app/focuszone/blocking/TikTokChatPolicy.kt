package app.focuszone.blocking

internal object TikTokChatPolicy {
    private val inboxSchemes = mapOf(
        "com.zhiliaoapp.musically" to "snssdk1233",
        "com.ss.android.ugc.trill" to "snssdk1180",
    )
    val packages = inboxSchemes.keys
    const val CHAT_ACTIVITY = "com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatShellActivity"
    const val NATIVE_LINK_ACTIVITY = "com.ss.android.ugc.aweme.deeplink.DeepLinkActivityV2"
    const val STARTUP_TIMEOUT_MS = 4_000L
    private val startupActivities = setOf(
        NATIVE_LINK_ACTIVITY,
        "com.ss.android.ugc.aweme.splash.SplashActivity",
    )
    // Both the title group and conversation-list host of InboxFragmentV2 in TikTok 48.1.4.
    // These are obfuscated view IDs; don't treat either one or an unrelated Inbox label as proof.
    const val VERIFIED_LAYOUT_VERSION = 2024801040L
    private val verifiedInboxIds = setOf("l9v", "l9t")
    val inboxIds = verifiedInboxIds + "vibe_message_list"
    val videoIds = setOf("top_feed_tabs", "top_feed_ForYou", "top_feed_Following")
    private const val MAIN_ACTIVITY = "com.ss.android.ugc.aweme.main.MainActivity"

    fun inboxLink(packageName: String): String? =
        inboxSchemes[packageName]?.let { "$it://user/notification" }

    fun isStartupActivity(activity: String?): Boolean = activity in startupActivities

    fun waitForStartup(
        activity: String?,
        visibleIds: Set<String>,
        elapsedSinceStartupMs: Long,
    ): Boolean = isStartupActivity(activity) &&
        elapsedSinceStartupMs in 0 until STARTUP_TIMEOUT_MS &&
        visibleIds.none { it in videoIds }

    fun allows(activity: String?, visibleIds: Set<String>, versionCode: Long? = null): Boolean {
        if (visibleIds.any { it in videoIds }) return false
        if (activity == CHAT_ACTIVITY) return true
        if (activity != null && activity != MAIN_ACTIVITY) return false
        return "vibe_message_list" in visibleIds ||
            (versionCode == VERIFIED_LAYOUT_VERSION && visibleIds.containsAll(verifiedInboxIds))
    }

    fun needsInboxVersionCheck(visibleIds: Set<String>): Boolean =
        visibleIds.containsAll(verifiedInboxIds)
}

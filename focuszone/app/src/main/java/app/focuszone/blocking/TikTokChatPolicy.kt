package app.focuszone.blocking

internal object TikTokChatPolicy {
    private val inboxSchemes = mapOf(
        "com.zhiliaoapp.musically" to "snssdk1233",
        "com.ss.android.ugc.trill" to "snssdk1180",
    )
    val packages = inboxSchemes.keys
    const val CHAT_ACTIVITY = "com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatShellActivity"
    const val NATIVE_LINK_ACTIVITY = "com.ss.android.ugc.aweme.deeplink.DeepLinkActivityV2"

    val inboxIds = setOf("tv_inbox", "vibe_message_list")
    val videoIds = setOf("top_feed_tabs", "top_feed_ForYou", "top_feed_Following")
    private const val MAIN_ACTIVITY = "com.ss.android.ugc.aweme.main.MainActivity"

    fun inboxLink(packageName: String): String? =
        inboxSchemes[packageName]?.let { "$it://user/notification" }

    fun allows(activity: String?, visibleIds: Set<String>): Boolean {
        if (visibleIds.any { it in videoIds }) return false
        if (activity == CHAT_ACTIVITY) return true
        return (activity == null || activity == MAIN_ACTIVITY) && visibleIds.any { it in inboxIds }
    }
}

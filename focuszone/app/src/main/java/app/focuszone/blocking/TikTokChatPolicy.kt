package app.focuszone.blocking

internal object TikTokChatPolicy {
    val packages = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
    const val CHAT_ACTIVITY = "com.ss.android.ugc.aweme.im.sdk.chat.ui.singleactivity.ChatShellActivity"
    const val INBOX_LINK = "https://www.tiktok.com/messages/"

    val inboxIds = setOf("tv_inbox", "vibe_message_list")
    val videoIds = setOf("top_feed_tabs", "top_feed_ForYou", "top_feed_Following")
    private const val MAIN_ACTIVITY = "com.ss.android.ugc.aweme.main.MainActivity"

    fun allows(activity: String?, visibleIds: Set<String>): Boolean {
        if (visibleIds.any { it in videoIds }) return false
        if (activity == CHAT_ACTIVITY) return true
        return (activity == null || activity == MAIN_ACTIVITY) && visibleIds.any { it in inboxIds }
    }
}

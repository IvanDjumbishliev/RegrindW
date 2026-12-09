package app.focuszone.blocking

internal object InstagramScrollingPolicy {
    const val PACKAGE = "com.instagram.android"
    const val MESSAGES_LINK = "instagram://direct-inbox"

    // Viewer-specific IDs. Avoid generic video players, previews, and profile tabs.
    val viewerIds = setOf(
        "clips_viewer_action_bar",
        "clips_viewer_video_layout",
        "clips_viewer_view_pager",
    )

    val feedIds = setOf(
        "main_feed_action_bar",
        "main_feed_feed_switcher_view_pager",
        "main_feed_scroll_listenable",
        "explore_action_bar",
    )
    val feedTabs = setOf("feed_tab", "search_tab")
    val messageIds = setOf("direct_inbox_action_bar", "direct_thread_content_below_action_bar")

    fun blocksReels(visibleIds: Set<String>): Boolean = visibleIds.any { it in viewerIds }

    fun blocksFeed(visibleIds: Set<String>, selectedTabs: Set<String>): Boolean =
        visibleIds.none { it in messageIds } &&
            (visibleIds.any { it in feedIds } || selectedTabs.any { it in feedTabs })
}

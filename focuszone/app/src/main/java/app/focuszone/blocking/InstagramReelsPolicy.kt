package app.focuszone.blocking

internal object InstagramReelsPolicy {
    const val PACKAGE = "com.instagram.android"

    // Viewer-specific IDs. Avoid generic video players, previews, and profile tabs.
    val viewerIds = setOf(
        "clips_viewer_action_bar",
        "clips_viewer_video_layout",
        "clips_viewer_view_pager",
    )

    fun blocks(visibleIds: Set<String>): Boolean = visibleIds.any { it in viewerIds }
}

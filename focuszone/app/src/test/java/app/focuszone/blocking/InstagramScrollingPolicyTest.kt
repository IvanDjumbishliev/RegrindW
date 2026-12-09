package app.focuszone.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramScrollingPolicyTest {
    @Test
    fun `visible viewer controls trigger the block`() {
        assertTrue(InstagramScrollingPolicy.blocksReels(setOf("clips_viewer_view_pager")))
        assertTrue(InstagramScrollingPolicy.blocksReels(setOf("clips_viewer_video_layout")))
    }

    @Test
    fun `ordinary tabs and video previews stay available`() {
        assertFalse(InstagramScrollingPolicy.blocksReels(setOf("clips_tab", "clips_video_container", "feed_tab")))
        assertFalse(InstagramScrollingPolicy.blocksReels(emptySet()))
    }

    @Test
    fun `home and explore scrolling are blocked`() {
        assertTrue(InstagramScrollingPolicy.blocksFeed(setOf("main_feed_action_bar"), emptySet()))
        assertTrue(InstagramScrollingPolicy.blocksFeed(setOf("explore_action_bar"), emptySet()))
        assertTrue(InstagramScrollingPolicy.blocksFeed(emptySet(), setOf("feed_tab")))
    }

    @Test
    fun `inbox and chat can be shown over a selected feed tab`() {
        assertFalse(InstagramScrollingPolicy.blocksFeed(setOf("direct_inbox_action_bar"), setOf("feed_tab")))
        assertFalse(InstagramScrollingPolicy.blocksFeed(setOf("direct_thread_content_below_action_bar"), setOf("search_tab")))
        assertFalse(InstagramScrollingPolicy.blocksFeed(setOf("feed_tab", "search_tab"), setOf("profile_tab")))
    }
}

package app.focuszone.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramReelsPolicyTest {
    @Test
    fun `visible viewer controls trigger the block`() {
        assertTrue(InstagramReelsPolicy.blocks(setOf("clips_viewer_view_pager")))
        assertTrue(InstagramReelsPolicy.blocks(setOf("clips_viewer_video_layout")))
    }

    @Test
    fun `ordinary tabs and video previews stay available`() {
        assertFalse(InstagramReelsPolicy.blocks(setOf("clips_tab", "clips_video_container", "feed_tab")))
        assertFalse(InstagramReelsPolicy.blocks(emptySet()))
    }
}

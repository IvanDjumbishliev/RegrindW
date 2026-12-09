package app.focuszone.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokChatPolicyTest {
    @Test
    fun `both variants use a native inbox link and unknown packages have no route`() {
        assertEquals("snssdk1233://user/notification", TikTokChatPolicy.inboxLink("com.zhiliaoapp.musically"))
        assertEquals("snssdk1180://user/notification", TikTokChatPolicy.inboxLink("com.ss.android.ugc.trill"))
        assertNull(TikTokChatPolicy.inboxLink("com.example.app"))
    }

    @Test
    fun `chat and recognized inbox are allowed`() {
        assertTrue(TikTokChatPolicy.allows(TikTokChatPolicy.CHAT_ACTIVITY, emptySet()))
        assertTrue(TikTokChatPolicy.allows("com.ss.android.ugc.aweme.main.MainActivity", setOf("tv_inbox")))
    }

    @Test
    fun `video markers override chat and inbox markers`() {
        assertFalse(TikTokChatPolicy.allows(TikTokChatPolicy.CHAT_ACTIVITY, setOf("top_feed_tabs")))
        assertFalse(TikTokChatPolicy.allows(null, setOf("tv_inbox", "top_feed_ForYou")))
    }

    @Test
    fun `unrecognized windows and unrelated activities are blocked`() {
        assertFalse(TikTokChatPolicy.allows(null, emptySet()))
        assertFalse(TikTokChatPolicy.allows("com.ss.android.ugc.aweme.feed.ui.VideoPlayActivity", setOf("tv_inbox")))
    }
}

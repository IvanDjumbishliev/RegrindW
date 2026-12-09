package app.focuszone.blocking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokChatPolicyTest {
    private val splash = "com.ss.android.ugc.aweme.splash.SplashActivity"
    private val main = "com.ss.android.ugc.aweme.main.MainActivity"
    private val inboxLayout = setOf("l9v", "l9t")

    @Test
    fun `both variants use a native inbox link and unknown packages have no route`() {
        assertEquals("snssdk1233://user/notification", TikTokChatPolicy.inboxLink("com.zhiliaoapp.musically"))
        assertEquals("snssdk1180://user/notification", TikTokChatPolicy.inboxLink("com.ss.android.ugc.trill"))
        assertNull(TikTokChatPolicy.inboxLink("com.example.app"))
    }

    @Test
    fun `chat and recognized inbox are allowed`() {
        assertTrue(TikTokChatPolicy.allows(TikTokChatPolicy.CHAT_ACTIVITY, emptySet()))
        assertTrue(TikTokChatPolicy.allows(main, inboxLayout, TikTokChatPolicy.VERIFIED_LAYOUT_VERSION))
    }

    @Test
    fun `versioned inbox requires both structural identifiers`() {
        assertFalse(TikTokChatPolicy.allows(main, inboxLayout, 0L))
        assertFalse(TikTokChatPolicy.allows(main, setOf("l9v"), TikTokChatPolicy.VERIFIED_LAYOUT_VERSION))
        assertFalse(TikTokChatPolicy.allows(main, setOf("tv_inbox"), TikTokChatPolicy.VERIFIED_LAYOUT_VERSION))
    }

    @Test
    fun `native router and splash have one bounded startup allowance`() {
        assertTrue(TikTokChatPolicy.waitForStartup(TikTokChatPolicy.NATIVE_LINK_ACTIVITY, emptySet(), 120))
        assertTrue(TikTokChatPolicy.waitForStartup(splash, emptySet(), 1800))
        assertFalse(TikTokChatPolicy.waitForStartup(splash, emptySet(), TikTokChatPolicy.STARTUP_TIMEOUT_MS))
        assertFalse(TikTokChatPolicy.waitForStartup(main, emptySet(), 400))
        assertFalse(TikTokChatPolicy.waitForStartup(splash, setOf("top_feed_tabs"), 400))
    }

    @Test
    fun `video markers override chat and inbox markers`() {
        assertFalse(TikTokChatPolicy.allows(TikTokChatPolicy.CHAT_ACTIVITY, setOf("top_feed_tabs")))
        assertFalse(TikTokChatPolicy.allows(main, inboxLayout + "top_feed_ForYou",
            TikTokChatPolicy.VERIFIED_LAYOUT_VERSION))
    }

    @Test
    fun `unrecognized windows and unrelated activities are blocked`() {
        assertFalse(TikTokChatPolicy.allows(null, emptySet()))
        assertFalse(TikTokChatPolicy.allows("com.ss.android.ugc.aweme.feed.ui.VideoPlayActivity", setOf("tv_inbox")))
    }
}

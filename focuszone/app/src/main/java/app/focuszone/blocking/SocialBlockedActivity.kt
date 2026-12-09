package app.focuszone.blocking

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.focuszone.ui.components.FocusBackground
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SecondaryAction
import app.focuszone.ui.theme.FocusZoneTheme

class SocialBlockedActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PACKAGE = "social_package"
        const val EXTRA_INBOX_NOT_RECOGNIZED = "tiktok_inbox_not_recognized"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val target = intent.getStringExtra(EXTRA_PACKAGE)
        val instagram = target == InstagramScrollingPolicy.PACKAGE
        val inboxLink = if (instagram) InstagramScrollingPolicy.MESSAGES_LINK
            else target?.let(TikTokChatPolicy::inboxLink)
        val appName = if (instagram) "Instagram" else "TikTok"
        if (inboxLink == null) {
            finish()
            return
        }
        setContent {
            var linkUnavailable by remember { mutableStateOf(false) }
            BackHandler { goHome() }
            FocusZoneTheme {
                FocusBackground {
                    Column(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
                    ) {
                        Text(if (instagram) "Instagram feed blocked" else "TikTok chat only",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            if (linkUnavailable) "This $appName version can’t open messages from here."
                            else if (instagram) "Home and Explore feeds are blocked. You can still open messages."
                            else if (intent.getBooleanExtra(EXTRA_INBOX_NOT_RECOGNIZED, false))
                                "TikTok didn’t reach a recognized Inbox screen. You can also try opening a direct message from a TikTok notification."
                            else "Videos and scrolling are blocked. You can still open your Inbox.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PrimaryAction(if (instagram) "Open Instagram messages" else "Open TikTok Inbox",
                            enabled = !linkUnavailable) {
                            try {
                                startActivity(
                                    Intent(Intent.ACTION_VIEW, inboxLink.toUri())
                                        .setPackage(target),
                                )
                                finish()
                            } catch (_: ActivityNotFoundException) {
                                linkUnavailable = true
                            }
                        }
                        SecondaryAction("Go to Home", onClick = ::goHome)
                    }
                }
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        finish()
    }
}

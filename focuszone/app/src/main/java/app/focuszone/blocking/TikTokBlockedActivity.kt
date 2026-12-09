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

class TikTokBlockedActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PACKAGE = "tiktok_package"
        const val EXTRA_INBOX_NOT_RECOGNIZED = "tiktok_inbox_not_recognized"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val target = intent.getStringExtra(EXTRA_PACKAGE)
        val inboxLink = target?.let(TikTokChatPolicy::inboxLink)
        if (inboxLink == null) {
            finish()
            return
        }
        setContent {
            var linkUnavailable by remember { mutableStateOf(false) }
            BackHandler { leaveTikTok() }
            FocusZoneTheme {
                FocusBackground {
                    Column(
                        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
                    ) {
                        Text("TikTok chat only", style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            if (linkUnavailable) "This TikTok version can’t open Inbox from here."
                            else if (intent.getBooleanExtra(EXTRA_INBOX_NOT_RECOGNIZED, false))
                                "TikTok didn’t reach a recognized Inbox screen. You can also try opening a direct message from a TikTok notification."
                            else "Videos and scrolling are blocked. You can still open your Inbox.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PrimaryAction("Open TikTok Inbox", enabled = !linkUnavailable) {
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
                        SecondaryAction("Go to Home", onClick = ::leaveTikTok)
                    }
                }
            }
        }
    }

    private fun leaveTikTok() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        finish()
    }
}

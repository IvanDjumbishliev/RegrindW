package app.focuszone.blocking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.focuszone.MainActivity
import app.focuszone.core.FocusSession
import app.focuszone.services.FocusForegroundService
import app.focuszone.services.FocusSessionManager
import app.focuszone.util.formatTimer
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * A calm reminder screen reached from a focus notification. Focus Zone never forces this screen
 * over another app from the background; the notification is the entry point.
 */
@AndroidEntryPoint
class DistractionActivity : ComponentActivity() {
    @Inject lateinit var sessionManager: FocusSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val session by sessionManager.session.collectAsStateWithLifecycle()
            val remaining by sessionManager.remainingMs.collectAsStateWithLifecycle()
            MaterialTheme {
                DistractionScreen(
                    session = session,
                    remainingMs = remaining,
                    onReturnToFocus = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            },
                        )
                        finish()
                    },
                    onEndSession = {
                        FocusForegroundService.end(this)
                        finish()
                    },
                )
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun DistractionScreen(
    session: FocusSession?,
    remainingMs: Long,
    onReturnToFocus: () -> Unit,
    onEndSession: () -> Unit,
) {
    val chances = session?.let { s ->
        when {
            s.mode == app.focuszone.core.FocusMode.GENTLE -> "Gentle mode · unlimited chances"
            s.chancesRemaining == 1 -> "1 chance left"
            else -> "${s.chancesRemaining} chances left"
        }
    }.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0C12), Color(0xFF101423), Color(0xFF07080B)),
                ),
            )
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "NO PHONE\nALLOWED",
            color = Color(0xFFFF5A67),
            fontSize = 34.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "You opened a distracting app while your focus zone is active.",
            color = Color(0xFFC9CEDA),
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        if (session?.phase is app.focuszone.core.SessionPhase.LockedIn) {
            Spacer(Modifier.height(28.dp))
            Text(
                text = formatTimer(remainingMs),
                color = Color(0xFF7EA8FF),
                fontSize = 42.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "remaining",
                color = Color(0xFF7F879A),
                fontSize = 13.sp,
            )
        }
        if (chances.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = chances,
                color = Color(0xFF8E96A8),
                fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(36.dp))
        Button(
            onClick = onReturnToFocus,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF1D5BFF),
                contentColor = Color.White,
            ),
        ) {
            Text("Return to focus", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onEndSession) {
            Text("End session", color = Color(0xFF9AA2B4))
        }
    }
}

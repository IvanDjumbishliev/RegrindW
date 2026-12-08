package app.focuszone.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.ChancePolicy
import app.focuszone.core.FocusSession
import app.focuszone.core.InterruptionReason
import app.focuszone.core.SessionPhase
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SecondaryAction
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusRed
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatFocusTime

@Composable
fun ResultScreen(
    viewModel: FocusViewModel,
    session: FocusSession,
    onStatistics: () -> Unit,
) {
    BackHandler { viewModel.clearResult() }
    val phase = session.phase
    val completed = phase is SessionPhase.Completed
    val interrupted = phase is SessionPhase.Interrupted
    val cancelled = phase is SessionPhase.Cancelled
    val accent = when {
        completed -> FocusGreen
        interrupted -> FocusRed
        else -> FocusTextMuted
    }
    val duration = when (phase) {
        is SessionPhase.Completed -> phase.durationMs
        is SessionPhase.Interrupted -> phase.durationMs
        is SessionPhase.Cancelled -> phase.durationMs
        else -> 0L
    }
    val title = when {
        completed -> "Zone complete."
        interrupted -> "Session interrupted."
        cancelled -> "Session cancelled."
        else -> "Session ended."
    }
    val subtitle = when {
        completed -> "You reached your focus deadline."
        interrupted -> when ((phase as? SessionPhase.Interrupted)?.reason) {
            InterruptionReason.CHANCES_EXHAUSTED -> "You ran out of chances. Pick it back up when you're ready."
            InterruptionReason.SESSION_CLOCK_EXPIRED -> "The session clock expired while the app was away."
            else -> "The session was interrupted by the system."
        }
        else -> "The session ended early. Your focused time was still saved."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(0.7f))
        Box(
            modifier = Modifier
                .size(132.dp)
                .background(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.32f), Color.Transparent),
                    ),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(88.dp)
                    .background(accent.copy(alpha = 0.16f), CircleShape)
                    .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        completed -> Icons.Rounded.Check
                        interrupted -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Cancel
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.displayMedium,
            color = FocusText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = subtitle,
            color = FocusTextMuted,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(30.dp))
        Text(
            text = formatFocusTime(duration),
            color = accent,
            fontSize = 54.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-2).sp,
        )
        Text(
            text = "FOCUSED",
            color = FocusTextFaint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.4.sp,
        )
        Spacer(Modifier.height(28.dp))

        GlassCard(cornerRadius = 22) {
            Column(Modifier.padding(18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ResultStat(
                        label = "Mode",
                        value = session.mode.title,
                        modifier = Modifier.weight(1f),
                    )
                    ResultStat(
                        label = "Interruptions",
                        value = "${session.interruptions}",
                        modifier = Modifier.weight(1f),
                    )
                    ResultStat(
                        label = "Chances",
                        value = if (session.mode == app.focuszone.core.FocusMode.GENTLE) {
                            "∞"
                        } else {
                            "${session.chancesUsed}/${session.chanceLimit}"
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoPill(
                        text = when {
                            session.timerOnly -> "TIMER ONLY"
                            session.zonePlaced -> "AR ZONE"
                            else -> "MOTION ONLY"
                        },
                        tint = if (session.timerOnly) FocusTextMuted else FocusBlueBright,
                    )
                    InfoPill(
                        text = ChancePolicy.displayedChances(session),
                        tint = if (completed) FocusGreen else FocusBlue,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryAction(
            text = if (completed) "Back to dashboard" else "Try another session",
            icon = Icons.Rounded.Bolt,
            container = if (completed) FocusGreen else FocusBlue,
            onClick = viewModel::clearResult,
        )
        Spacer(Modifier.height(10.dp))
        SecondaryAction(
            text = "View statistics",
            onClick = onStatistics,
        )
    }
}

@Composable
private fun ResultStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label.uppercase(),
            color = FocusTextFaint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = FocusText,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

package app.focuszone.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSession
import app.focuszone.core.SessionPhase
import app.focuszone.sensors.MotionStatus
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.ChanceDots
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.TimerRing
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusCyan
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusRed
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatTimer

@Composable
fun ActiveSessionScreen(
    viewModel: FocusViewModel,
    session: FocusSession,
    remainingMs: Long,
    motionStatus: MotionStatus,
) {
    BackHandler { /* Deliberately block back; ending requires the explicit dialog. */ }
    var showEndDialog by remember { mutableStateOf(false) }
    val phase = session.phase
    val warning = phase is SessionPhase.Warning || phase is SessionPhase.MovementDetected
    val resuming = phase is SessionPhase.Resuming
    val accent = when {
        warning -> FocusRed
        resuming -> FocusCyan
        else -> FocusBlueBright
    }
    val progress = if (session.plannedDurationMs > 0) {
        remainingMs.toFloat() / session.plannedDurationMs.toFloat()
    } else {
        0f
    }
    val infinite = rememberInfiniteTransition(label = "active")
    val glow by infinite.animateFloat(
        initialValue = if (warning) 0.18f else 0.30f,
        targetValue = if (warning) 0.55f else 0.55f,
        animationSpec = infiniteRepeatable(tween(if (warning) 700 else 1800), RepeatMode.Reverse),
        label = "glow",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoPill(
                text = when {
                    session.timerOnly -> "TIMER ONLY"
                    session.zonePlaced -> "AR ZONE"
                    else -> "MOTION ONLY"
                },
                tint = if (session.timerOnly) FocusTextMuted else FocusBlueBright,
            )
            Spacer(Modifier.weight(1f))
            InfoPill(text = session.mode.title.uppercase(), tint = accent)
        }
        Spacer(Modifier.height(30.dp))

        Text(
            text = when {
                warning -> "NO PHONE\nALLOWED"
                resuming -> "RESUMING"
                else -> "LOCKED IN"
            },
            style = MaterialTheme.typography.displayMedium,
            color = if (warning) FocusRed else FocusText,
            textAlign = TextAlign.Center,
            lineHeight = 46.sp,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                warning && session.zonePlaced -> "Put your phone back in the box, face-down."
                warning -> "Put your phone back down, screen first."
                resuming -> "Settling back into stillness…"
                session.timerOnly -> "Your focus timer is running."
                else -> "Keep your phone face-down while you focus."
            },
            color = if (warning) FocusRed.copy(alpha = 0.82f) else FocusTextMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(30.dp))

        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(280.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = glow), Color.Transparent),
                        ),
                        CircleShape,
                    ),
            )
            TimerRing(
                progress = if (warning) 1f else progress.coerceIn(0f, 1f),
                primary = accent,
                modifier = Modifier.size(236.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatTimer(remainingMs),
                        color = if (warning) FocusRed else FocusText,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-2).sp,
                    )
                    Text(
                        text = "REMAINING",
                        color = FocusTextFaint,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .background(if (warning) FocusRed else FocusGreen, CircleShape),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = when {
                                warning -> "PICKUP DETECTED"
                                resuming -> "STABILIZING"
                                session.timerOnly -> "TIMER RUNNING"
                                else -> "PHONE FACE-DOWN"
                            },
                            color = if (warning) FocusRed else FocusGreen,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(26.dp))

        GlassCard(cornerRadius = 18) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (session.mode == FocusMode.GENTLE) "CHANCES" else "CHANCES LEFT",
                        color = FocusTextFaint,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    ChanceDots(
                        chanceLimit = session.chanceLimit,
                        chancesUsed = session.chancesUsed,
                        unlimited = session.mode == FocusMode.GENTLE,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${session.interruptions}",
                        color = if (session.interruptions > 0) FocusRed else FocusText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "interruptions",
                        color = FocusTextFaint,
                        fontSize = 9.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(cornerRadius = 18) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (warning) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (warning) FocusRed else FocusGreen,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = when {
                            warning -> "Movement detected"
                            resuming -> "Returning to rest"
                            session.timerOnly -> "Motion detection off"
                            else -> "Motion monitor active"
                        },
                        color = FocusTextMuted,
                        fontSize = 11.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = FocusTextFaint,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.size(5.dp))
                    if (!session.timerOnly) Text(
                        text = if (motionStatus.isResting) "Still" else "Moving",
                        color = FocusTextFaint,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))

        TextButton(onClick = { showEndDialog = true }) {
            Text("End session", color = FocusTextFaint, fontSize = 13.sp)
        }
    }

    if (showEndDialog) {
        AlertDialog(
            onDismissRequest = { showEndDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = FocusText,
            textContentColor = FocusTextMuted,
            title = { Text("End this session early?") },
            text = { Text("It will be saved as cancelled with the time you have focused so far. This does not use a chance.") },
            confirmButton = {
                TextButton(onClick = {
                    showEndDialog = false
                    viewModel.cancelSession()
                }) { Text("End session", color = FocusRed) }
            },
            dismissButton = {
                TextButton(onClick = { showEndDialog = false }) {
                    Text("Keep focusing", color = FocusBlueBright)
                }
            },
        )
    }
}

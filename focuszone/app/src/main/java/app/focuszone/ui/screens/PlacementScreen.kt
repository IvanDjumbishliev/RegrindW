package app.focuszone.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.FocusSession
import app.focuszone.sensors.DeviceOrientation
import app.focuszone.sensors.MotionDetectionEngine
import app.focuszone.sensors.MotionStatus
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SecondaryAction
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusCyan
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatFocusTime

@Composable
fun PlacementScreen(
    viewModel: FocusViewModel,
    session: FocusSession,
    motionStatus: MotionStatus,
) {
    BackHandler { viewModel.cancelSession() }
    val stableMs = motionStatus.stableFaceDownMs.coerceAtLeast(0)
    val progress = (stableMs.toFloat() / MotionDetectionEngine.PLACEMENT_STABLE_MS).coerceIn(0f, 1f)
    val infinite = rememberInfiniteTransition(label = "placement")
    val pulse by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "pulse",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        InfoPill(
            text = "${formatFocusTime(session.plannedDurationMs)} · ${session.mode.title}",
            tint = FocusBlueBright,
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Place your phone\nface-down",
            style = MaterialTheme.typography.displayMedium,
            color = FocusText,
            textAlign = TextAlign.Center,
            lineHeight = 48.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (session.zonePlaced) "Lay it flat inside the zone, screen touching the surface. Two seconds of stillness starts the session."
                else "Lay it flat on a stable surface, screen down. Two seconds of stillness starts the session.",
            color = FocusTextMuted,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(210.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(FocusBlue.copy(alpha = 0.22f * pulse), Color.Transparent),
                        ),
                        CircleShape,
                    ),
            )
            Canvas(Modifier.size(196.dp)) {
                val stroke = 10.dp.toPx()
                val inset = stroke / 2
                drawArc(
                    color = Color(0x1AFFFFFF),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(FocusBlue, FocusCyan, FocusBlueBright, FocusBlue),
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(62.dp, 108.dp)
                        .rotate(180f)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF1B2436), Color(0xFF0B101A)),
                            ),
                            RoundedCornerShape(14.dp),
                        )
                        .border(1.dp, Color(0x55386FFF), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = FocusBlueBright,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = FocusText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "STABLE",
                    color = FocusTextFaint,
                    fontSize = 8.sp,
                    letterSpacing = 1.4.sp,
                )
            }
        }
        Spacer(Modifier.height(24.dp))

        GlassCard(cornerRadius = 18) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusColumn(
                    label = "Orientation",
                    value = when (motionStatus.orientation) {
                        DeviceOrientation.FACE_DOWN -> "Face-down"
                        DeviceOrientation.FACE_UP -> "Face-up"
                        DeviceOrientation.TILTED -> "Tilted"
                        DeviceOrientation.UNKNOWN -> "Waiting"
                    },
                    good = motionStatus.orientation == DeviceOrientation.FACE_DOWN,
                )
                StatusColumn(
                    label = "Stillness",
                    value = if (motionStatus.isResting) "Resting" else "Moving",
                    good = motionStatus.isResting,
                )
                StatusColumn(
                    label = "Sensors",
                    value = if (motionStatus.hasMotionSensors) "Live" else "Missing",
                    good = motionStatus.hasMotionSensors,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = when {
                !motionStatus.hasMotionSensors ->
                    "This device did not report an accelerometer. Face-down detection is unavailable."
                motionStatus.isStableFaceDown -> "Locked in. Keep it right there."
                motionStatus.orientation == DeviceOrientation.FACE_UP ->
                    "The screen is facing up. Turn the phone over."
                motionStatus.orientation == DeviceOrientation.TILTED ->
                    "Lay the phone flat so the screen faces the surface."
                motionStatus.isResting ->
                    "Hold still for two seconds to lock in."
                else -> "Waiting for the phone to come to rest."
            },
            color = if (motionStatus.isStableFaceDown) FocusGreen else FocusTextMuted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.weight(1f))

        SecondaryAction(text = "Start timer without motion detection", onClick = viewModel::startTimerOnly)
        Spacer(Modifier.height(10.dp))
        SecondaryAction(
            text = "Cancel session",
            onClick = viewModel::cancelSession,
        )
    }
}

@Composable
private fun StatusColumn(label: String, value: String, good: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(if (good) FocusGreen else FocusTextFaint, CircleShape),
            )
            Spacer(Modifier.size(5.dp))
            Text(value, color = if (good) FocusGreen else FocusTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Text(label, color = FocusTextFaint, fontSize = 9.sp, letterSpacing = 0.8.sp)
    }
}

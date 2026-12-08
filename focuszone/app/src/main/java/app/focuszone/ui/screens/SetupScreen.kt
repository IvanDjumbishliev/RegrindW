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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.ChancePolicy
import app.focuszone.core.FocusSession
import app.focuszone.core.FocusSettings
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SecondaryAction
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusBorder
import app.focuszone.ui.theme.FocusCyan
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatFocusTime

@Composable
fun SetupScreen(
    viewModel: FocusViewModel,
    session: FocusSession,
    settings: FocusSettings,
) {
    BackHandler { viewModel.cancelSession() }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "STEP 1 OF 2",
                        color = FocusBlueBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                    Text(
                        text = "Set up your zone",
                        style = MaterialTheme.typography.headlineLarge,
                        color = FocusText,
                    )
                }
                IconButton(
                    onClick = viewModel::cancelSession,
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0x14FFFFFF), CircleShape),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = FocusTextMuted)
                }
            }
            Spacer(Modifier.height(22.dp))

            GlassCard(cornerRadius = 28, highlighted = true) {
                Column(Modifier.padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoPill(
                            text = session.mode.title.uppercase(),
                            tint = FocusBlueBright,
                        )
                        Spacer(Modifier.weight(1f))
                        InfoPill(
                            text = formatFocusTime(session.plannedDurationMs),
                            icon = Icons.Rounded.Timer,
                            tint = FocusCyan,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .background(
                                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color(0x1F2F6BFF), Color(0x082F6BFF)),
                                ),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .border(1.dp, Color(0x33386FFF), RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.ViewInAr,
                                contentDescription = null,
                                tint = FocusBlueBright,
                                modifier = Modifier.size(46.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "HOLOGRAPHIC FOCUS ZONE",
                                color = FocusBlueBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp,
                            )
                            Text(
                                text = "A blue zone anchored to your desk",
                                color = FocusTextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    SetupStep(
                        number = "01",
                        title = "Place the zone",
                        body = "Point your camera at a flat surface and tap to anchor the glowing rectangle.",
                    )
                    Spacer(Modifier.height(14.dp))
                    SetupStep(
                        number = "02",
                        title = "Go face-down",
                        body = "Place your phone inside the zone, screen down, and hold still for two seconds.",
                    )
                    Spacer(Modifier.height(14.dp))
                    SetupStep(
                        number = "03",
                        title = "Stay in the zone",
                        body = "${ChancePolicy.displayedChances(session)}. Lifting the phone triggers a warning.",
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            if (settings.arEnabled) {
                PrimaryAction(
                    text = "Scan a surface with AR",
                    icon = Icons.Rounded.CameraAlt,
                    onClick = viewModel::beginScan,
                )
                Spacer(Modifier.height(10.dp))
            }
            SecondaryAction(
                text = "Continue without AR",
                icon = Icons.Rounded.Timer,
                onClick = viewModel::beginWithoutAr,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "ARCore needs a supported device and camera permission. Without AR, the timer and face-down detection still work; the app cannot see exactly where the phone is.",
                color = FocusTextFaint,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SetupStep(number: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(30.dp)
                .background(Color(0x1F2F6BFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number,
                color = FocusBlueBright,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(body, color = FocusTextMuted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

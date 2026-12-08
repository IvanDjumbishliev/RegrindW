package app.focuszone.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.focuszone.core.FocusMode
import app.focuszone.core.FocusStatistics
import app.focuszone.core.SessionStatus
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.ui.FocusViewModel
import app.focuszone.ui.components.DurationChips
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.MetricCard
import app.focuszone.ui.components.ModeCard
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SectionLabel
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusBorder
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusRed
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatFocusTime
import app.focuszone.util.formatSessionDate

@Composable
fun DashboardScreen(
    viewModel: FocusViewModel,
    statistics: FocusStatistics,
    settings: app.focuszone.core.FocusSettings,
    history: List<FocusSessionRecord>,
    onOpenSettings: () -> Unit,
    onOpenStatistics: () -> Unit,
) {
    var minutes by rememberSaveable { mutableIntStateOf(settings.defaultDurationMinutes) }
    var mode by rememberSaveable { mutableStateOf(settings.focusMode) }
    var edited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.defaultDurationMinutes, settings.focusMode) {
        if (!edited) {
            minutes = settings.defaultDurationMinutes
            mode = settings.focusMode
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 18.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "FOCUS ZONE",
                        color = FocusBlueBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.4.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Own your attention.",
                        style = MaterialTheme.typography.headlineLarge,
                        color = FocusText,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color(0x14FFFFFF), CircleShape),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = FocusTextMuted)
                }
            }
        }

        item {
            HeroCard(
                minutes = minutes,
                mode = mode,
                statistics = statistics,
                onSelectMinutes = {
                    minutes = it
                    edited = true
                },
                onSelectMode = {
                    mode = it
                    edited = true
                },
                onStart = { viewModel.startFocus(minutes, mode) },
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    label = "This week",
                    value = formatFocusTime(statistics.weekMs),
                    sub = "${statistics.completedSessions} completed",
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    label = "Streak",
                    value = "${statistics.currentStreakDays} ${if (statistics.currentStreakDays == 1) "day" else "days"}",
                    sub = "Best ${statistics.bestStreakDays}",
                    accent = FocusGreen,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            GlassCard(cornerRadius = 20) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenStatistics)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(Color(0x142F6BFF), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = FocusBlue,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Your focus pattern", color = FocusText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Weekly chart, calendar and session history",
                            color = FocusTextMuted,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = FocusTextFaint)
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Recent sessions", Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    Text(
                        text = "View all",
                        color = FocusBlueBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onOpenStatistics),
                    )
                }
            }
        }

        if (history.isEmpty()) {
            item {
                GlassCard(cornerRadius = 20) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = FocusTextFaint)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "No sessions yet",
                                color = FocusText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Place your phone face-down and let the zone do the rest.",
                                color = FocusTextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        } else {
            items(history.take(4), key = { it.id }) { record ->
                RecentSessionCard(record)
            }
        }
    }
}

@Composable
private fun HeroCard(
    minutes: Int,
    mode: FocusMode,
    statistics: FocusStatistics,
    onSelectMinutes: (Int) -> Unit,
    onSelectMode: (FocusMode) -> Unit,
    onStart: () -> Unit,
) {
    val progress by animateFloatAsState(
        targetValue = if (statistics.todayMs > 0) {
            ((statistics.todayMs % (60 * 60_000L)) / (60f * 60_000f)).coerceIn(0.05f, 1f)
        } else {
            0.04f
        },
        label = "today-progress",
    )
    GlassCard(cornerRadius = 28, highlighted = true) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoPill(
                    text = "TODAY · ${formatFocusTime(statistics.todayMs)}",
                    icon = Icons.Rounded.Bolt,
                    tint = FocusBlueBright,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${statistics.todayMs / 60_000L} min focused",
                    color = FocusTextMuted,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(178.dp)) {
                    val stroke = 13.dp.toPx()
                    val inset = stroke / 2
                    drawArc(
                        color = Color(0x14FFFFFF),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(FocusBlue, FocusBlueBright, Color(0xFF9FC0FF), FocusBlue),
                        ),
                        startAngle = 135f,
                        sweepAngle = 270f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$minutes",
                        color = FocusText,
                        fontSize = 62.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-2).sp,
                    )
                    Text(
                        text = "MINUTES",
                        color = FocusTextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Session length",
                color = FocusTextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(10.dp))
            DurationChips(selectedMinutes = minutes, onSelect = onSelectMinutes)
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Focus mode",
                color = FocusTextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusMode.entries.forEach { entry ->
                    ModeCard(
                        mode = entry,
                        selected = entry == mode,
                        onClick = { onSelectMode(entry) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            PrimaryAction(
                text = "Start focus session",
                icon = Icons.Rounded.Timer,
                onClick = onStart,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = when (mode) {
                    FocusMode.GENTLE -> "Gentle mode: unlimited reminders, never interrupted."
                    FocusMode.STANDARD -> "Standard: 2 chances. Each distinct pickup uses one."
                    FocusMode.STRICT -> "Strict: 1 chance plus the optional app guard."
                },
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
private fun RecentSessionCard(record: FocusSessionRecord) {
    val statusColor = when (record.status) {
        SessionStatus.COMPLETED -> FocusGreen
        SessionStatus.INTERRUPTED -> FocusRed
        else -> FocusTextMuted
    }
    val statusLabel = when (record.status) {
        SessionStatus.COMPLETED -> "Completed"
        SessionStatus.INTERRUPTED -> "Interrupted"
        else -> "Cancelled"
    }
    GlassCard(cornerRadius = 18) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(statusColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = formatFocusTime(record.actualDurationMs),
                    color = FocusText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${formatSessionDate(record.startEpochMs)} · ${record.mode.title}",
                    color = FocusTextMuted,
                    fontSize = 11.sp,
                )
            }
            Text(
                text = statusLabel,
                color = statusColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

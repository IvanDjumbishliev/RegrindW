package app.focuszone.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.focuszone.core.DailyFocus
import app.focuszone.core.FocusRecord
import app.focuszone.core.FocusStatistics
import app.focuszone.core.SessionStatus
import app.focuszone.ui.components.EmptyState
import app.focuszone.ui.components.GlassCard
import app.focuszone.ui.components.MetricCard
import app.focuszone.ui.components.ScreenHeader
import app.focuszone.ui.components.SectionLabel
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusBorder
import app.focuszone.ui.theme.FocusGreen
import app.focuszone.ui.theme.FocusRed
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import app.focuszone.util.formatDayLabel
import app.focuszone.util.formatFocusTime
import app.focuszone.util.formatSessionDate
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun StatisticsScreen(
    statistics: FocusStatistics,
    onOpenSettings: () -> Unit,
) {
    val today = LocalDate.now()
    val month = YearMonth.from(today)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ScreenHeader(
                eyebrow = "Insights",
                title = "Your focus",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    label = "Today",
                    value = formatFocusTime(statistics.todayMs),
                    sub = "${statistics.todayMs / 60_000L} minutes",
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    label = "Average",
                    value = formatFocusTime(statistics.averageSessionMs),
                    sub = "per completed session",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard(
                    label = "Completed",
                    value = "${statistics.completedSessions}",
                    sub = "all time",
                    accent = FocusGreen,
                    modifier = Modifier.weight(1f),
                )
                MetricCard(
                    label = "Interrupted",
                    value = "${statistics.interruptedSessions}",
                    sub = "chances exhausted",
                    accent = FocusRed,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            WeeklyChart(statistics)
        }
        item {
            CalendarCard(month = month, statistics = statistics)
        }
        item {
            SectionLabel("History")
        }
        if (statistics.history.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.History,
                    title = "Your history is empty",
                    body = "Complete a focus session to see daily totals, streaks and a calendar heat map here.",
                )
            }
        } else {
            items(statistics.history, key = { it.startEpochMs.toString() + it.actualDurationMs }) { record ->
                HistoryRow(record)
            }
        }
    }
}

@Composable
private fun WeeklyChart(statistics: FocusStatistics) {
    val max = statistics.weekly.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
    GlassCard(cornerRadius = 22) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Last 7 days", color = FocusText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${formatFocusTime(statistics.weekMs)} focused",
                        color = FocusTextMuted,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = "M T W T F S S",
                    color = FocusTextFaint,
                    fontSize = 9.sp,
                    letterSpacing = 0.5.sp,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(150.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                statistics.weekly.forEach { day ->
                    val ratio = (day.durationMs.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = if (day.durationMs > 0) "${day.minutes}m" else "",
                            color = FocusTextMuted,
                            fontSize = 9.sp,
                            modifier = Modifier.height(16.dp),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((8 + ratio * 112).dp)
                                .background(
                                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(FocusBlue, FocusBlue.copy(alpha = 0.28f)),
                                    ),
                                    shape = RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp),
                                ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = formatDayLabel(day.epochDay),
                            color = FocusTextFaint,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCard(month: YearMonth, statistics: FocusStatistics) {
    val today = LocalDate.now()
    val first = month.atDay(1)
    val days = month.lengthOfMonth()
    val leading = first.dayOfWeek.value - 1
    val cells = buildList<LocalDate?> {
        repeat(leading) { add(null) }
        for (day in 1..days) add(month.atDay(day))
        while (size % 7 != 0) add(null)
    }
    val max = statistics.dailyByEpochDay.values.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L

    GlassCard(cornerRadius = 22) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = month.month.name.lowercase().replaceFirstChar { it.uppercase() },
                        color = FocusText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Monthly consistency",
                        color = FocusTextMuted,
                        fontSize = 12.sp,
                    )
                }
                Text(
                    text = "$days days",
                    color = FocusTextFaint,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                    Text(
                        text = label,
                        color = FocusTextFaint,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(
                                    color = when {
                                        date == null -> Color.Transparent
                                        statistics.dailyByEpochDay[date.toEpochDay()]?.durationMs
                                            ?.let { it > 0 } == true -> {
                                            val duration = statistics.dailyByEpochDay[date.toEpochDay()]!!.durationMs
                                            FocusBlue.copy(alpha = 0.16f + 0.62f * (duration.toFloat() / max))
                                        }
                                        date == today -> Color(0x1A2F6BFF)
                                        else -> Color(0x08FFFFFF)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (date != null) {
                                Text(
                                    text = "${date.dayOfMonth}",
                                    color = if (date == today) FocusBlueBright else FocusTextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = if (date == today) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Less", color = FocusTextFaint, fontSize = 9.sp)
                Spacer(Modifier.width(6.dp))
                repeat(4) { index ->
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(
                                FocusBlue.copy(alpha = 0.12f + index * 0.18f),
                                RoundedCornerShape(3.dp),
                            ),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text("More", color = FocusTextFaint, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun HistoryRow(record: FocusRecord) {
    val color = when (record.status) {
        SessionStatus.COMPLETED -> FocusGreen
        SessionStatus.INTERRUPTED -> FocusRed
        else -> FocusTextMuted
    }
    GlassCard(cornerRadius = 16) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (record.status == SessionStatus.COMPLETED) "✓" else "·",
                    color = color,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${formatFocusTime(record.actualDurationMs)} · ${record.mode.title}",
                    color = FocusText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = formatSessionDate(record.startEpochMs),
                    color = FocusTextMuted,
                    fontSize = 11.sp,
                )
            }
            if (record.interruptions > 0) {
                Text(
                    text = "${record.interruptions} ${if (record.interruptions == 1) "pickup" else "pickups"}",
                    color = FocusTextFaint,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

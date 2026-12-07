package app.focuszone.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatTimer(remainingMs: Long): String {
    val totalSeconds = (remainingMs.coerceAtLeast(0) / 1000L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFocusTime(durationMs: Long): String {
    val minutes = (durationMs.coerceAtLeast(0) / 60_000L)
    return when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0L -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

fun formatMinutesLabel(minutes: Int): String = "$minutes min"

fun formatSessionDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.getDefault())
        .withZone(zone)
        .format(Instant.ofEpochMilli(epochMs))

fun formatDayLabel(epochDay: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
        .withZone(zone)
        .format(Instant.ofEpochMilli(epochDay * 86_400_000L))

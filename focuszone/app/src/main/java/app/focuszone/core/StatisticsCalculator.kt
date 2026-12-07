package app.focuszone.core

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class FocusRecord(
    val startEpochMs: Long,
    val endEpochMs: Long?,
    val plannedDurationMs: Long,
    val actualDurationMs: Long,
    val interruptions: Int,
    val status: SessionStatus,
    val mode: FocusMode,
)

data class DailyFocus(
    val epochDay: Long,
    val durationMs: Long = 0,
    val sessions: Int = 0,
) {
    val minutes: Int get() = (durationMs / 60_000L).toInt()
}

data class FocusStatistics(
    val todayMs: Long = 0,
    val weekMs: Long = 0,
    val monthMs: Long = 0,
    val totalMs: Long = 0,
    val completedSessions: Int = 0,
    val interruptedSessions: Int = 0,
    val averageSessionMs: Long = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val weekly: List<DailyFocus> = emptyList(),
    val dailyByEpochDay: Map<Long, DailyFocus> = emptyMap(),
    val history: List<FocusRecord> = emptyList(),
)

/** Pure statistics so daily/weekly/monthly math is covered by JVM tests. */
object StatisticsCalculator {
    fun compute(
        records: List<FocusRecord>,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): FocusStatistics {
        val countable = records.filter {
            it.status == SessionStatus.COMPLETED || it.status == SessionStatus.INTERRUPTED
        }
        val today = now.atZone(zone).toLocalDate()
        val weekStart = today.minusDays(6)
        val month = YearMonth.from(today)

        val grouped = countable.groupBy { record ->
            Instant.ofEpochMilli(record.startEpochMs).atZone(zone).toLocalDate()
        }

        fun sum(from: LocalDate, to: LocalDate): Long = grouped
            .filterKeys { !it.isBefore(from) && !it.isAfter(to) }
            .values
            .flatten()
            .sumOf { it.actualDurationMs }

        val dailyByEpochDay = grouped.entries.associate { (day, values) ->
            day.toEpochDay() to DailyFocus(
                epochDay = day.toEpochDay(),
                durationMs = values.sumOf { it.actualDurationMs },
                sessions = values.count { it.status == SessionStatus.COMPLETED },
            )
        }

        val completedByDay = countable
            .filter { it.status == SessionStatus.COMPLETED }
            .groupBy {
                Instant.ofEpochMilli(it.startEpochMs).atZone(zone).toLocalDate()
            }
            .keys

        val completed = countable.count { it.status == SessionStatus.COMPLETED }
        val average = if (completed == 0) {
            0L
        } else {
            countable.filter { it.status == SessionStatus.COMPLETED }
                .sumOf { it.actualDurationMs } / completed
        }

        return FocusStatistics(
            todayMs = grouped[today]?.sumOf { it.actualDurationMs } ?: 0,
            weekMs = sum(weekStart, today),
            monthMs = sum(month.atDay(1), month.atEndOfMonth()),
            totalMs = countable.sumOf { it.actualDurationMs },
            completedSessions = completed,
            interruptedSessions = countable.count { it.status == SessionStatus.INTERRUPTED },
            averageSessionMs = average,
            currentStreakDays = currentStreak(completedByDay, today),
            bestStreakDays = bestStreak(completedByDay),
            weekly = (0..6).map { offset ->
                val day = weekStart.plusDays(offset.toLong())
                val values = grouped[day].orEmpty()
                DailyFocus(
                    epochDay = day.toEpochDay(),
                    durationMs = values.sumOf { it.actualDurationMs },
                    sessions = values.count { it.status == SessionStatus.COMPLETED },
                )
            },
            dailyByEpochDay = dailyByEpochDay,
            history = records.sortedByDescending { it.startEpochMs },
        )
    }

    private fun currentStreak(completedDays: Set<LocalDate>, today: LocalDate): Int {
        var cursor = if (today in completedDays) today else today.minusDays(1)
        var streak = 0
        while (cursor in completedDays) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun bestStreak(completedDays: Set<LocalDate>): Int {
        if (completedDays.isEmpty()) return 0
        val sorted = completedDays.sorted()
        var best = 1
        var running = 1
        for (index in 1 until sorted.size) {
            running = if (sorted[index] == sorted[index - 1].plusDays(1)) running + 1 else 1
            if (running > best) best = running
        }
        return best
    }
}

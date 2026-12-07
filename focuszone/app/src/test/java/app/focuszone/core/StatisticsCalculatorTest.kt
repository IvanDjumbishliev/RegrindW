package app.focuszone.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class StatisticsCalculatorTest {
    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-07T12:00:00Z")
    private fun at(dateTime: String): Long =
        ZonedDateTime.parse(dateTime).withZoneSameInstant(zone).toInstant().toEpochMilli()

    private fun record(
        day: String,
        durationMinutes: Long,
        status: SessionStatus = SessionStatus.COMPLETED,
    ) = FocusRecord(
        startEpochMs = at("${day}T09:00:00Z"),
        endEpochMs = at("${day}T09:00:00Z") + durationMinutes * 60_000,
        plannedDurationMs = durationMinutes * 60_000,
        actualDurationMs = durationMinutes * 60_000,
        interruptions = 0,
        status = status,
        mode = FocusMode.STANDARD,
    )

    @Test
    fun `daily weekly and monthly totals use actual focus time`() {
        val stats = StatisticsCalculator.compute(
            records = listOf(
                record("2026-12-07", 25),
                record("2026-12-06", 45),
                record("2026-12-01", 15),
                record("2026-11-30", 60),
                record("2026-12-04", 10, SessionStatus.INTERRUPTED),
                record("2026-12-03", 30, SessionStatus.CANCELLED),
            ),
            now = now,
            zone = zone,
        )

        assertEquals(25 * 60_000L, stats.todayMs)
        assertEquals((25 + 45 + 15 + 10) * 60_000L, stats.weekMs)
        assertEquals((25 + 45 + 15 + 10) * 60_000L, stats.monthMs)
        assertEquals(4, stats.completedSessions)
        assertEquals(1, stats.interruptedSessions)
        assertEquals(7, stats.weekly.size)
        assertEquals(LocalDate.of(2026, 12, 7).toEpochDay(), stats.weekly.last().epochDay)
    }

    @Test
    fun `streak counts consecutive completed days ending today`() {
        val stats = StatisticsCalculator.compute(
            records = listOf(
                record("2026-12-07", 25),
                record("2026-12-06", 25),
                record("2026-12-05", 25),
                record("2026-12-02", 25),
                record("2026-12-01", 25),
            ),
            now = now,
            zone = zone,
        )

        assertEquals(3, stats.currentStreakDays)
        assertEquals(3, stats.bestStreakDays)
    }

    @Test
    fun `streak remains alive when today has not started yet`() {
        val stats = StatisticsCalculator.compute(
            records = listOf(
                record("2026-12-06", 25),
                record("2026-12-05", 25),
            ),
            now = now,
            zone = zone,
        )

        assertEquals(2, stats.currentStreakDays)
    }

    @Test
    fun `interrupted sessions do not extend a completed-day streak`() {
        val stats = StatisticsCalculator.compute(
            records = listOf(
                record("2026-12-07", 25, SessionStatus.INTERRUPTED),
                record("2026-12-06", 25),
            ),
            now = now,
            zone = zone,
        )

        assertEquals(1, stats.currentStreakDays)
        assertEquals(1, stats.completedSessions)
        assertEquals(1, stats.interruptedSessions)
    }
}

package app.focuszone.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "focus_sessions",
    indices = [
        Index(value = ["startEpochMs"]),
        Index(value = ["status"]),
    ],
)
data class FocusSessionEntity(
    @PrimaryKey val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long?,
    val plannedDurationMs: Long,
    val actualDurationMs: Long,
    val interruptionCount: Int,
    val chancesUsed: Int,
    val chanceLimit: Int,
    val mode: String,
    val status: String,
    val phase: String,
    val zonePlaced: Boolean,
    val timerOnly: Boolean,
    val lockStartedAtEpochMs: Long?,
    val deadlineEpochMs: Long?,
    /** Newline-separated package names. Package names cannot contain newlines. */
    val selectedPackages: String,
    val createdAtEpochMs: Long,
)

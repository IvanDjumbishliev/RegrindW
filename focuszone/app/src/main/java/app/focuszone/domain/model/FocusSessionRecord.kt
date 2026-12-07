package app.focuszone.domain.model

import app.focuszone.core.FocusMode
import app.focuszone.core.SessionStatus

/** A finished (or cancelled) session as shown in history and statistics. */
data class FocusSessionRecord(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long?,
    val plannedDurationMs: Long,
    val actualDurationMs: Long,
    val interruptions: Int,
    val chancesUsed: Int,
    val mode: FocusMode,
    val status: SessionStatus,
    val timerOnly: Boolean,
    val selectedPackages: Set<String>,
)

/** The persisted form of an in-flight session. */
data class PersistedSession(
    val id: String,
    val plannedDurationMs: Long,
    val mode: FocusMode,
    val startedAtEpochMs: Long,
    val chanceLimit: Int,
    val chancesUsed: Int,
    val interruptions: Int,
    val zonePlaced: Boolean,
    val timerOnly: Boolean,
    val lockStartedAtEpochMs: Long?,
    val deadlineEpochMs: Long?,
    val phaseName: String,
    val selectedPackages: Set<String>,
)

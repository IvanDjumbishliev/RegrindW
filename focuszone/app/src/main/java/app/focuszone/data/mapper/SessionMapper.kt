package app.focuszone.data.mapper

import app.focuszone.core.FocusMode
import app.focuszone.core.FocusSession
import app.focuszone.core.SessionPhase
import app.focuszone.core.SessionStatus
import app.focuszone.data.db.FocusSessionEntity
import app.focuszone.domain.model.FocusSessionRecord
import app.focuszone.domain.model.PersistedSession

fun FocusSession.toEntity(
    status: SessionStatus = SessionStatus.ACTIVE,
    actualDurationMs: Long = 0L,
    endEpochMs: Long? = null,
): FocusSessionEntity = FocusSessionEntity(
    id = id,
    startEpochMs = startedAtEpochMs,
    endEpochMs = endEpochMs,
    plannedDurationMs = plannedDurationMs,
    actualDurationMs = actualDurationMs,
    interruptionCount = interruptions,
    chancesUsed = chancesUsed,
    chanceLimit = chanceLimit,
    mode = mode.name,
    status = status.name,
    phase = phase::class.simpleName ?: SessionPhase.Idle::class.simpleName ?: "Idle",
    zonePlaced = zonePlaced,
    timerOnly = timerOnly,
    lockStartedAtEpochMs = lockStartedAtEpochMs,
    deadlineEpochMs = deadlineEpochMs,
    selectedPackages = selectedPackages.joinToString("\n"),
    createdAtEpochMs = System.currentTimeMillis(),
)

fun FocusSessionEntity.toRecord(): FocusSessionRecord = FocusSessionRecord(
    id = id,
    startEpochMs = startEpochMs,
    endEpochMs = endEpochMs,
    plannedDurationMs = plannedDurationMs,
    actualDurationMs = actualDurationMs,
    interruptions = interruptionCount,
    chancesUsed = chancesUsed,
    mode = FocusMode.fromStored(mode),
    status = SessionStatus.fromStored(status),
    timerOnly = timerOnly,
    selectedPackages = selectedPackages.toPackageSet(),
)

fun FocusSessionEntity.toPersisted(): PersistedSession = PersistedSession(
    id = id,
    plannedDurationMs = plannedDurationMs,
    mode = FocusMode.fromStored(mode),
    startedAtEpochMs = startEpochMs,
    chanceLimit = chanceLimit,
    chancesUsed = chancesUsed,
    interruptions = interruptionCount,
    zonePlaced = zonePlaced,
    timerOnly = timerOnly,
    lockStartedAtEpochMs = lockStartedAtEpochMs,
    deadlineEpochMs = deadlineEpochMs,
    phaseName = phase,
    selectedPackages = selectedPackages.toPackageSet(),
)

private fun String.toPackageSet(): Set<String> =
    split('\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

package app.focuszone.core

enum class RecoveryAction {
    NONE,
    RESUME_LOCKED_IN,
    COMPLETE_EXPIRED,
    AWAITING_PLACEMENT,
    RESET,
}

data class RecoveryDecision(
    val action: RecoveryAction,
    val remainingMs: Long = 0,
)

/**
 * Decides what an interrupted process should do with a persisted session. Deadline checks use
 * epoch time so a process death (or a reboot that resets elapsedRealtime) cannot resurrect an
 * already expired session.
 */
object RecoveryPolicy {
    fun decide(
        hasActiveSession: Boolean,
        lockStartedAtEpochMs: Long?,
        deadlineEpochMs: Long?,
        nowEpochMs: Long,
        wasWarning: Boolean,
    ): RecoveryDecision {
        if (!hasActiveSession) return RecoveryDecision(RecoveryAction.NONE)
        if (lockStartedAtEpochMs == null || deadlineEpochMs == null) {
            return RecoveryDecision(RecoveryAction.AWAITING_PLACEMENT)
        }
        val remaining = deadlineEpochMs - nowEpochMs
        return when {
            remaining <= 0 -> RecoveryDecision(RecoveryAction.COMPLETE_EXPIRED)
            wasWarning -> RecoveryDecision(RecoveryAction.RESUME_LOCKED_IN, remaining)
            else -> RecoveryDecision(RecoveryAction.RESUME_LOCKED_IN, remaining)
        }
    }
}

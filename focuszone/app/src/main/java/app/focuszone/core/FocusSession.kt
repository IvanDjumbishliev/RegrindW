package app.focuszone.core

/** The three focus personalities described in the product brief. */
enum class FocusMode(val title: String, val summary: String) {
    GENTLE(
        title = "Gentle",
        summary = "Unlimited movement reminders. The session never fails because of a pickup.",
    ),
    STANDARD(
        title = "Standard",
        summary = "Two chances by default. Each distinct pickup uses one chance.",
    ),
    STRICT(
        title = "Strict",
        summary = "Fewer chances and optional app guard when distractions open.",
    );

    val isStrict: Boolean get() = this == STRICT

    companion object {
        fun fromStored(value: String?): FocusMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STANDARD
    }
}

enum class SessionStatus {
    ACTIVE,
    COMPLETED,
    INTERRUPTED,
    CANCELLED;

    companion object {
        fun fromStored(value: String?): SessionStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ACTIVE
    }
}

enum class InterruptionReason {
    CHANCES_EXHAUSTED,
    SESSION_CLOCK_EXPIRED,
    SYSTEM,
}

/**
 * Strongly typed session states. The manager only moves through transitions accepted by
 * [FocusStateMachine]; a pickup can never create a second warning without a return to rest.
 */
sealed interface SessionPhase {
    val isLive: Boolean
        get() = this is ScanningSurface || this is ZonePlaced || this is AwaitingPlacement ||
            this is LockedIn || this is MovementDetected || this is Warning || this is Resuming

    data object Idle : SessionPhase

    data class Configuring(
        val plannedDurationMs: Long,
        val mode: FocusMode,
    ) : SessionPhase

    data object ScanningSurface : SessionPhase

    data object ZonePlaced : SessionPhase

    data class AwaitingPlacement(val sinceElapsedRealtimeMs: Long) : SessionPhase

    data class LockedIn(val deadlineElapsedRealtimeMs: Long) : SessionPhase

    data class MovementDetected(val chancesRemaining: Int) : SessionPhase

    data class Warning(val chancesRemaining: Int) : SessionPhase

    data object Resuming : SessionPhase

    data class Completed(val durationMs: Long) : SessionPhase

    data class Interrupted(
        val durationMs: Long,
        val reason: InterruptionReason,
    ) : SessionPhase

    data class Cancelled(val durationMs: Long) : SessionPhase
}

data class FocusSession(
    val id: String,
    val plannedDurationMs: Long,
    val mode: FocusMode,
    val phase: SessionPhase,
    val startedAtEpochMs: Long,
    val chanceLimit: Int,
    val chancesUsed: Int = 0,
    val interruptions: Int = 0,
    val zonePlaced: Boolean = false,
    val timerOnly: Boolean = false,
    val lockStartedAtEpochMs: Long? = null,
    val lockStartedAtElapsedRealtimeMs: Long? = null,
    val deadlineEpochMs: Long? = null,
    val deadlineElapsedRealtimeMs: Long? = null,
    val selectedPackages: Set<String> = emptySet(),
) {
    val chancesRemaining: Int
        get() = (chanceLimit - chancesUsed).coerceAtLeast(0)

    val isLockedIn: Boolean
        get() = phase is SessionPhase.LockedIn

    val isWarning: Boolean
        get() = phase is SessionPhase.Warning || phase is SessionPhase.MovementDetected

    val isFinished: Boolean
        get() = phase is SessionPhase.Completed ||
            phase is SessionPhase.Interrupted ||
            phase is SessionPhase.Cancelled
}

object FocusStateMachine {
    /**
     * Explicit transition table. Keeping this pure makes duplicate-session and duplicate-warning
     * bugs fail fast in unit tests instead of depending on UI timing.
     */
    fun canTransition(from: SessionPhase, to: SessionPhase): Boolean = when (from) {
        SessionPhase.Idle -> to is SessionPhase.Configuring
        is SessionPhase.Configuring ->
            to is SessionPhase.ScanningSurface ||
                to is SessionPhase.AwaitingPlacement ||
                to is SessionPhase.Cancelled ||
                to is SessionPhase.Idle
        SessionPhase.ScanningSurface ->
            to is SessionPhase.ZonePlaced ||
                to is SessionPhase.AwaitingPlacement ||
                to is SessionPhase.Cancelled ||
                to is SessionPhase.Idle
        SessionPhase.ZonePlaced ->
            to is SessionPhase.AwaitingPlacement ||
                to is SessionPhase.ScanningSurface ||
                to is SessionPhase.Cancelled ||
                to is SessionPhase.Idle
        is SessionPhase.AwaitingPlacement ->
            to is SessionPhase.LockedIn ||
                to is SessionPhase.Cancelled ||
                to is SessionPhase.Idle
        is SessionPhase.LockedIn ->
            to is SessionPhase.MovementDetected ||
                to is SessionPhase.Completed ||
                to is SessionPhase.Interrupted ||
                to is SessionPhase.Cancelled
        is SessionPhase.MovementDetected ->
            to is SessionPhase.Warning ||
                to is SessionPhase.Interrupted ||
                to is SessionPhase.Completed ||
                to is SessionPhase.Cancelled
        is SessionPhase.Warning ->
            to is SessionPhase.Resuming ||
                to is SessionPhase.Interrupted ||
                to is SessionPhase.Completed ||
                to is SessionPhase.Cancelled
        SessionPhase.Resuming ->
            to is SessionPhase.LockedIn ||
                to is SessionPhase.Completed ||
                to is SessionPhase.Interrupted ||
                to is SessionPhase.Cancelled
        is SessionPhase.Completed,
        is SessionPhase.Interrupted,
        is SessionPhase.Cancelled,
        -> to is SessionPhase.Idle || to is SessionPhase.Configuring
    }

    fun requireTransition(from: SessionPhase, to: SessionPhase) {
        check(canTransition(from, to)) {
            "Illegal focus transition: ${from::class.simpleName} -> ${to::class.simpleName}"
        }
    }
}

package app.focuszone.core

sealed interface PickupOutcome {
    data class Warn(
        val chancesRemaining: Int,
        val unlimited: Boolean = false,
    ) : PickupOutcome

    data object Interrupted : PickupOutcome
}

/**
 * Central chance rules. One pickup event is one chance; the motion engine is responsible for
 * coalescing one physical pickup into one event.
 */
object ChancePolicy {
    fun onPickup(
        mode: FocusMode,
        chancesUsed: Int,
        chanceLimit: Int,
    ): PickupOutcome = when (mode) {
        FocusMode.GENTLE -> PickupOutcome.Warn(chancesRemaining = 0, unlimited = true)
        FocusMode.STANDARD,
        FocusMode.STRICT,
        -> {
            val remaining = (chanceLimit - chancesUsed - 1).coerceAtLeast(0)
            if (remaining <= 0) PickupOutcome.Interrupted
            else PickupOutcome.Warn(chancesRemaining = remaining)
        }
    }

    fun displayedChances(session: FocusSession): String = when {
        session.mode == FocusMode.GENTLE -> "Unlimited chances"
        session.chancesRemaining == 1 -> "1 chance left"
        else -> "${session.chancesRemaining} chances left"
    }
}

package app.focuszone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusStateMachineTest {
    @Test
    fun `happy path reaches locked in`() {
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Idle, SessionPhase.Configuring(1_000L, FocusMode.STANDARD)))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Configuring(1_000L, FocusMode.STANDARD), SessionPhase.ScanningSurface))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.ScanningSurface, SessionPhase.ZonePlaced))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.ZonePlaced, SessionPhase.AwaitingPlacement(0)))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.AwaitingPlacement(0), SessionPhase.LockedIn(10_000L)))
    }

    @Test
    fun `invalid jumps are rejected`() {
        assertFalse(FocusStateMachine.canTransition(SessionPhase.Idle, SessionPhase.LockedIn(1_000L)))
        assertFalse(FocusStateMachine.canTransition(SessionPhase.LockedIn(1_000L), SessionPhase.Warning(1)))
        assertFalse(FocusStateMachine.canTransition(SessionPhase.AwaitingPlacement(0), SessionPhase.Completed(1_000L)))
        assertFalse(FocusStateMachine.canTransition(SessionPhase.Warning(1), SessionPhase.Warning(1)))
    }

    @Test
    fun `warning can resume or interrupt but not duplicate`() {
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Warning(1), SessionPhase.Resuming))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Warning(1), SessionPhase.Interrupted(1_000L, InterruptionReason.CHANCES_EXHAUSTED)))
        assertFalse(FocusStateMachine.canTransition(SessionPhase.Warning(1), SessionPhase.Warning(1)))
    }

    @Test
    fun `finished session can start another`() {
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Completed(1_000L), SessionPhase.Configuring(2_000L, FocusMode.GENTLE)))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Interrupted(1_000L, InterruptionReason.SYSTEM), SessionPhase.Configuring(2_000L, FocusMode.STRICT)))
        assertTrue(FocusStateMachine.canTransition(SessionPhase.Cancelled(1_000L), SessionPhase.Idle))
    }

    @Test
    fun `chance policy consumes one chance per pickup`() {
        assertEquals(PickupOutcome.Warn(1), ChancePolicy.onPickup(FocusMode.STANDARD, chancesUsed = 0, chanceLimit = 2))
        assertEquals(PickupOutcome.Interrupted, ChancePolicy.onPickup(FocusMode.STANDARD, chancesUsed = 1, chanceLimit = 2))
        assertEquals(PickupOutcome.Warn(0, unlimited = true), ChancePolicy.onPickup(FocusMode.GENTLE, chancesUsed = 0, chanceLimit = 2))
        assertEquals(PickupOutcome.Interrupted, ChancePolicy.onPickup(FocusMode.STRICT, chancesUsed = 0, chanceLimit = 1))
    }
}

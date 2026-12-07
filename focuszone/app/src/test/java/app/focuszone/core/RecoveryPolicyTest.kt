package app.focuszone.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryPolicyTest {
    @Test
    fun `no active session does nothing`() {
        assertEquals(RecoveryAction.NONE, RecoveryPolicy.decide(false, null, null, 100, false).action)
    }

    @Test
    fun `unlocked session returns to placement`() {
        assertEquals(RecoveryAction.AWAITING_PLACEMENT, RecoveryPolicy.decide(true, null, null, 100, false).action)
    }

    @Test
    fun `expired locked session completes`() {
        assertEquals(
            RecoveryAction.COMPLETE_EXPIRED,
            RecoveryPolicy.decide(true, 0, 500, 1_000, false).action,
        )
    }

    @Test
    fun `live locked session resumes with remaining time`() {
        val decision = RecoveryPolicy.decide(true, 0, 1_000, 400, true)
        assertEquals(RecoveryAction.RESUME_LOCKED_IN, decision.action)
        assertEquals(600, decision.remainingMs)
    }
}

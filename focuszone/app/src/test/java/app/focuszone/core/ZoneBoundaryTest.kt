package app.focuszone.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneBoundaryTest {
    @Test
    fun `smallest box checks its width depth and height`() {
        val scale = ZoneBoundary.MIN_SCALE
        assertTrue(ZoneBoundary.contains(0.039f, 0.049f, 0.059f, scale, false))
        assertFalse(ZoneBoundary.contains(0.041f, 0.049f, 0.059f, scale, false))
        assertFalse(ZoneBoundary.contains(0.039f, 0.051f, 0.059f, scale, false))
        assertFalse(ZoneBoundary.contains(0.039f, 0.049f, 0.061f, scale, false))
    }

    @Test
    fun `exit tolerance suppresses edge jitter without enlarging entry`() {
        val scale = ZoneBoundary.MIN_SCALE
        assertTrue(ZoneBoundary.contains(0.043f, 0.03f, 0f, scale, true))
        assertFalse(ZoneBoundary.contains(0.043f, 0.03f, 0f, scale, false))
        assertFalse(ZoneBoundary.contains(0.05f, 0.03f, 0f, scale, true))
    }
}

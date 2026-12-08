package app.focuszone.core

import kotlin.math.abs

/** Meter dimensions in the rotated anchor's local coordinate system. */
object ZoneBoundary {
    const val WIDTH = 0.24f
    const val DEPTH = 0.36f
    const val HEIGHT = 0.15f
    const val MIN_SCALE = 1f / 3f
    const val MAX_SCALE = 2.4f
    const val MAX_READING_AGE_MS = 600L
    const val EXIT_DEBOUNCE_MS = 350L

    fun contains(x: Float, y: Float, z: Float, scale: Float, wasInside: Boolean): Boolean {
        val margin = if (wasInside) 0.02f * scale.coerceAtMost(1f) else 0f
        return abs(x) <= WIDTH * scale / 2f + margin &&
            abs(z) <= DEPTH * scale / 2f + margin &&
            y >= -0.035f - margin && y <= HEIGHT * scale + margin
    }
}

package app.focuszone.sensors

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionDetectionEngineTest {
    private val faceDown = Vec3(0f, 0f, -9.81f)
    private val faceUp = Vec3(0f, 0f, 9.81f)

    private fun engine(): MotionDetectionEngine = MotionDetectionEngine()

    private fun feed(
        engine: MotionDetectionEngine,
        startMs: Long,
        durationMs: Long,
        gravity: Vec3 = faceDown,
        linear: Vec3 = Vec3(),
        gyro: Vec3 = Vec3(),
        stepMs: Long = 20L,
    ): Long {
        var timestamp = startMs
        val end = startMs + durationMs
        while (timestamp <= end) {
            engine.onSample(
                MotionSample(
                    timestampMs = timestamp,
                    accelerometer = gravity + linear,
                    gravity = gravity,
                    gyroscope = gyro,
                    linearAcceleration = linear,
                ),
            )
            timestamp += stepMs
        }
        return timestamp
    }

    @Test
    fun `two seconds of stable face down accepts placement once`() = runTest {
        val engine = engine()
        val events = mutableListOf<MotionEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            engine.events.collect { events += it }
        }
        runCurrent()

        feed(engine, 0, 3_000)
        runCurrent()

        assertTrue(engine.status.value.isStableFaceDown)
        assertTrue(engine.status.value.stableFaceDownMs >= MotionDetectionEngine.PLACEMENT_STABLE_MS)
        assertEquals(DeviceOrientation.FACE_DOWN, engine.status.value.orientation)
        assertEquals(1, events.count { it is MotionEvent.PlacementAccepted })
    }

    @Test
    fun `short face down window does not accept placement`() {
        val engine = engine()
        feed(engine, 0, 1_500)

        assertFalse(engine.status.value.isStableFaceDown)
    }

    @Test
    fun `vibration while resting does not consume a chance`() = runTest {
        val engine = engine()
        val events = mutableListOf<MotionEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            engine.events.collect { events += it }
        }
        runCurrent()

        var time = feed(engine, 0, 3_000)
        time = feed(engine, time, 600, linear = Vec3(0.25f, 0f, 0f), gyro = Vec3(0f, 0.08f, 0f))
        runCurrent()

        assertTrue(engine.status.value.isStableFaceDown)
        assertEquals(0, events.count { it is MotionEvent.Pickup })
    }

    @Test
    fun `one continuous lift reports exactly one pickup and a return re-arms it`() = runTest {
        val engine = engine()
        val events = mutableListOf<MotionEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            engine.events.collect { events += it }
        }
        runCurrent()

        var time = feed(engine, 0, 3_000)
        time = feed(engine, time, 600, gravity = faceUp, gyro = Vec3(0f, 0.5f, 0f))
        time = feed(engine, time, 2_000, gravity = faceUp)
        runCurrent()
        assertEquals(1, events.count { it is MotionEvent.Pickup })
        assertFalse(engine.status.value.isStableFaceDown)

        // Return the phone and hold it still for the full stabilization window.
        time = feed(engine, time, 3_000)
        runCurrent()
        assertTrue(engine.status.value.isStableFaceDown)

        feed(engine, time, 600, gravity = faceUp, gyro = Vec3(0f, 0.5f, 0f))
        runCurrent()
        assertEquals(2, events.count { it is MotionEvent.Pickup })
    }

    @Test
    fun `rotation vector supplies orientation when other sensors are missing`() {
        val engine = engine()
        val quaternion = floatArrayOf(1f, 0f, 0f, 0f) // 180 degrees around X
        var time = 0L
        while (time <= 2_500) {
            engine.onSample(
                MotionSample(
                    timestampMs = time,
                    rotationVector = quaternion,
                ),
            )
            time += 20
        }

        assertEquals(DeviceOrientation.FACE_DOWN, engine.status.value.orientation)
    }
}

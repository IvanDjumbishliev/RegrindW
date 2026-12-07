package app.focuszone.sensors

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(value: Float) = Vec3(x * value, y * value, z * value)
    fun magnitude(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val length = magnitude()
        return if (length < 0.0001f) Vec3(0f, 0f, 1f) else this * (1f / length)
    }
}

data class MotionSample(
    val timestampMs: Long,
    val accelerometer: Vec3? = null,
    val gravity: Vec3? = null,
    val gyroscope: Vec3? = null,
    val linearAcceleration: Vec3? = null,
    /** Android rotation vector: x, y, z, w. */
    val rotationVector: FloatArray? = null,
)

enum class DeviceOrientation {
    UNKNOWN,
    FACE_UP,
    FACE_DOWN,
    TILTED,
}

data class MotionStatus(
    val orientation: DeviceOrientation = DeviceOrientation.UNKNOWN,
    val isResting: Boolean = false,
    val isStableFaceDown: Boolean = false,
    val stableFaceDownMs: Long = 0,
    val linearAcceleration: Float = 0f,
    val angularSpeed: Float = 0f,
    val hasMotionSensors: Boolean = true,
)

sealed interface MotionEvent {
    data class Pickup(val timestampMs: Long) : MotionEvent
    data class PlacementAccepted(val timestampMs: Long) : MotionEvent
    data class ReturnedToRest(val timestampMs: Long) : MotionEvent
}

/**
 * Fuses accelerometer, gravity, linear acceleration, gyroscope and rotation-vector data.
 *
 * The engine deliberately never claims to know that the phone is physically inside the AR
 * rectangle. It detects a stable face-down resting posture, significant movement, and a pickup
 * transition. AR camera pose is the only source that can relate the phone to the zone, and only
 * while tracking is reliable.
 */
class MotionDetectionEngine(
    sensitivity: Float = DEFAULT_SENSITIVITY,
) {
    companion object {
        const val DEFAULT_SENSITIVITY = 0.5f
        const val PLACEMENT_STABLE_MS = 2_000L
        const val PICKUP_DEBOUNCE_MS = 180L
        const val REST_ENTER_MS = 250L
        const val PICKUP_COOLDOWN_MS = 900L
    }

    private val _status = MutableStateFlow(MotionStatus())
    val status: StateFlow<MotionStatus> = _status.asStateFlow()

    private val eventChannel = Channel<MotionEvent>(Channel.UNLIMITED)
    val events: Flow<MotionEvent> = eventChannel.receiveAsFlow()

    private var thresholdScale = thresholdScaleFor(sensitivity)
    private var filteredGravity: Vec3? = null
    private var filteredLinear = Vec3()
    private var faceDown = false
    private var resting = false
    private var restCandidateSince = 0L
    private var stableFaceDownSince = 0L
    private var placementAnnounced = false
    private var pickupActive = false
    private var pickupCandidateSince = 0L
    private var lastPickupAt = Long.MIN_VALUE

    fun setSensitivity(value: Float) {
        thresholdScale = thresholdScaleFor(value)
    }

    fun setSensorAvailability(available: Boolean) {
        _status.value = _status.value.copy(hasMotionSensors = available)
    }

    fun reset() {
        filteredGravity = null
        filteredLinear = Vec3()
        faceDown = false
        resting = false
        restCandidateSince = 0L
        stableFaceDownSince = 0L
        placementAnnounced = false
        pickupActive = false
        pickupCandidateSince = 0L
        lastPickupAt = Long.MIN_VALUE
        _status.value = MotionStatus()
    }

    fun onSample(sample: MotionSample) {
        val timestamp = sample.timestampMs

        val rawGravity: Vec3 = sample.gravity
            ?: sample.accelerometer
            ?: sample.rotationVector?.let { gravityFromRotationVector(it) }
            ?: return
        val gravity = filteredGravity?.let { ema(it, rawGravity, 0.26f) } ?: rawGravity
        filteredGravity = gravity

        val linear = sample.linearAcceleration ?: run {
            val accel = sample.accelerometer
            if (accel != null && sample.gravity != null) accel - sample.gravity else null
        } ?: Vec3()
        filteredLinear = ema(filteredLinear, linear, 0.35f)

        val linearMagnitude = filteredLinear.magnitude()
        val angularSpeed = sample.gyroscope?.magnitude() ?: 0f
        val orientation = orientationOf(gravity, sample.rotationVector)
        faceDown = when {
            orientation == DeviceOrientation.FACE_DOWN -> true
            orientation == DeviceOrientation.FACE_UP -> false
            else -> faceDown && isStillMostlyFaceDown(gravity)
        }

        val restEnterLinear = 0.35f * thresholdScale
        val restExitLinear = 0.62f * thresholdScale
        val restEnterAngular = 0.20f * thresholdScale
        val restExitAngular = 0.36f * thresholdScale

        if (resting) {
            if (linearMagnitude > restExitLinear || angularSpeed > restExitAngular) {
                resting = false
                restCandidateSince = 0L
            }
        } else {
            val calm = linearMagnitude <= restEnterLinear && angularSpeed <= restEnterAngular
            if (!calm) {
                restCandidateSince = 0L
            } else {
                if (restCandidateSince == 0L) restCandidateSince = timestamp
                if (timestamp - restCandidateSince >= REST_ENTER_MS) resting = true
            }
        }

        val wasPlacementAnnounced = placementAnnounced
        if (faceDown && resting) {
            if (stableFaceDownSince == 0L) stableFaceDownSince = timestamp
            val stableFor = timestamp - stableFaceDownSince
            if (stableFor >= PLACEMENT_STABLE_MS) {
                if (!placementAnnounced) {
                    placementAnnounced = true
                    pickupActive = false
                    eventChannel.trySend(MotionEvent.PlacementAccepted(timestamp))
                    eventChannel.trySend(MotionEvent.ReturnedToRest(timestamp))
                }
            }
        } else {
            stableFaceDownSince = 0L
        }

        val pickupLinear = 1.45f * thresholdScale
        val pickupAngular = 0.90f * thresholdScale
        val significant = linearMagnitude > pickupLinear ||
            angularSpeed > pickupAngular ||
            orientation == DeviceOrientation.FACE_UP
        val leftRest = orientation != DeviceOrientation.FACE_DOWN &&
            (linearMagnitude > restExitLinear || angularSpeed > restExitAngular)

        if (wasPlacementAnnounced && !pickupActive) {
            val candidate = significant || leftRest
            if (candidate) {
                if (pickupCandidateSince == 0L) pickupCandidateSince = timestamp
                val sustained = timestamp - pickupCandidateSince >= PICKUP_DEBOUNCE_MS
                val cooldownElapsed = lastPickupAt == Long.MIN_VALUE ||
                    timestamp - lastPickupAt >= PICKUP_COOLDOWN_MS
                if (sustained && cooldownElapsed) {
                    pickupActive = true
                    placementAnnounced = false
                    stableFaceDownSince = 0L
                    pickupCandidateSince = 0L
                    lastPickupAt = timestamp
                    eventChannel.trySend(MotionEvent.Pickup(timestamp))
                }
            } else {
                pickupCandidateSince = 0L
            }
        } else if (!significant && !leftRest) {
            pickupCandidateSince = 0L
        }

        val stableFor = if (faceDown && resting && stableFaceDownSince > 0L) {
            (timestamp - stableFaceDownSince).coerceAtLeast(0L)
        } else {
            0L
        }
        val isStable = stableFor >= PLACEMENT_STABLE_MS
        if (isStable && pickupActive) {
            pickupActive = false
        }
        val next = MotionStatus(
            orientation = orientation,
            isResting = resting,
            isStableFaceDown = isStable,
            stableFaceDownMs = stableFor,
            linearAcceleration = linearMagnitude,
            angularSpeed = angularSpeed,
            hasMotionSensors = _status.value.hasMotionSensors,
        )
        if (next != _status.value) _status.value = next
    }

    private fun orientationOf(gravity: Vec3, rotationVector: FloatArray?): DeviceOrientation {
        val normalized = gravity.normalized()
        var z = normalized.z
        if (abs(z) < 0.01f && rotationVector != null) {
            z = rotationVectorZ(rotationVector)
        }
        return when {
            z <= -0.72f -> DeviceOrientation.FACE_DOWN
            z >= 0.72f -> DeviceOrientation.FACE_UP
            abs(z) < 0.12f -> DeviceOrientation.TILTED
            else -> DeviceOrientation.TILTED
        }
    }

    private fun isStillMostlyFaceDown(gravity: Vec3): Boolean = gravity.normalized().z <= -0.55f

    private fun gravityFromRotationVector(vector: FloatArray): Vec3 {
        if (vector.size < 4) return Vec3(0f, 0f, 1f)
        val z = rotationVectorZ(vector)
        // Reconstruct enough of the gravity direction to orient the filter. The x/y tilt is not
        // needed for face-down detection.
        val horizontal = sqrt((1f - z * z).coerceAtLeast(0f))
        return Vec3(horizontal, 0f, z)
    }

    private fun rotationVectorZ(vector: FloatArray): Float {
        val x = vector[0]
        val y = vector[1]
        // R[2][2] of the rotation matrix: how the device Z axis maps to world Z.
        return 1f - 2f * (x * x + y * y)
    }

    private fun ema(previous: Vec3, current: Vec3, alpha: Float): Vec3 = Vec3(
        x = previous.x + alpha * (current.x - previous.x),
        y = previous.y + alpha * (current.y - previous.y),
        z = previous.z + alpha * (current.z - previous.z),
    )

    private fun thresholdScaleFor(sensitivity: Float): Float =
        (1.5f - sensitivity.coerceIn(0f, 1f)).coerceIn(0.5f, 1.5f)
}

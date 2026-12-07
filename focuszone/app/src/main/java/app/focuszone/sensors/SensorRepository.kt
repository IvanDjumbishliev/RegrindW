package app.focuszone.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SensorRepository @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravity: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearAcceleration: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val rotationVector: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    val hasMotionSensors: Boolean = accelerometer != null || rotationVector != null

    /**
     * Registers the sensors lazily and unregisters them when collection stops. The service owns
     * the collection lifetime, so the battery cost disappears as soon as the session ends.
     */
    fun samples(): Flow<MotionSample> = callbackFlow {
        if (sensorManager == null) {
            close()
            return@callbackFlow
        }
        val latest = mutableMapOf<Int, FloatArray>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                synchronized(latest) {
                    latest[event.sensor.type] = event.values.copyOf()
                    if (event.sensor.type != Sensor.TYPE_ACCELEROMETER &&
                        event.sensor.type != Sensor.TYPE_GRAVITY
                    ) {
                        return
                    }
                    trySend(
                        MotionSample(
                            timestampMs = event.timestamp / 1_000_000L,
                            accelerometer = latest[Sensor.TYPE_ACCELEROMETER]?.toVec3(),
                            gravity = latest[Sensor.TYPE_GRAVITY]?.toVec3(),
                            gyroscope = latest[Sensor.TYPE_GYROSCOPE]?.toVec3(),
                            linearAcceleration = latest[Sensor.TYPE_LINEAR_ACCELERATION]?.toVec3(),
                            rotationVector = latest[Sensor.TYPE_ROTATION_VECTOR]?.copyOf(),
                        ),
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val registered = listOfNotNull(
            accelerometer,
            gyroscope,
            gravity,
            linearAcceleration,
            rotationVector,
        ).onEach { sensor ->
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        if (registered.isEmpty()) close()
        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }

    private fun FloatArray.toVec3(): Vec3 = Vec3(
        x = getOrElse(0) { 0f },
        y = getOrElse(1) { 0f },
        z = getOrElse(2) { 0f },
    )
}

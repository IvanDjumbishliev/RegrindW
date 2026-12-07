package app.focuswallet;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

final class DeskMotion implements SensorEventListener {
    private static final float ACCELERATION_THRESHOLD = .35f;
    private static final float ROTATION_THRESHOLD = .12f;
    private static final float GRAVITY_WEIGHT = .12f;

    private final SensorManager sensors;
    private long observedAt = -1;
    private long lastMovement = -1;
    private float gravityX;
    private float gravityY;
    private float gravityZ;

    DeskMotion(Context context) {
        sensors = context.getSystemService(SensorManager.class);
    }

    void start() {
        if (sensors == null) return;
        Sensor accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null || !sensors.registerListener(this, accelerometer,
                SensorManager.SENSOR_DELAY_GAME)) return;
        Sensor gyroscope = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if (gyroscope != null) sensors.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
    }

    void stop() {
        if (sensors != null) sensors.unregisterListener(this);
        observedAt = -1;
        lastMovement = -1;
    }

    DeskRest.Motion reading() {
        return new DeskRest.Motion(observedAt, lastMovement, gravityZ >= 7.6f, gravityZ >= 9.3f);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        long time = event.timestamp / 1_000_000L;
        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            if (observedAt < 0) {
                gravityX = x;
                gravityY = y;
                gravityZ = z;
                lastMovement = Math.max(lastMovement, time);
            } else {
                float deltaX = x - gravityX;
                float deltaY = y - gravityY;
                float deltaZ = z - gravityZ;
                if (exceeds(deltaX, deltaY, deltaZ, ACCELERATION_THRESHOLD)) {
                    lastMovement = Math.max(lastMovement, time);
                }
                gravityX += deltaX * GRAVITY_WEIGHT;
                gravityY += deltaY * GRAVITY_WEIGHT;
                gravityZ += deltaZ * GRAVITY_WEIGHT;
            }
            observedAt = time;
        } else if (exceeds(x, y, z, ROTATION_THRESHOLD)) {
            lastMovement = Math.max(lastMovement, time);
        }
    }

    private static boolean exceeds(float x, float y, float z, float threshold) {
        return x * x + y * y + z * z > threshold * threshold;
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}

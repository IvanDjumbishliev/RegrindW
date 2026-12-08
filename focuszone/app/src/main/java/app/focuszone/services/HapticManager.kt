package app.focuszone.services

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HapticManager @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun click(enabled: Boolean = true) = vibrate(enabled, longArrayOf(0, 18))

    fun placement(enabled: Boolean = true) =
        vibrate(enabled, longArrayOf(0, 35, 45, 35))

    @Suppress("DEPRECATION")
    fun movementAlarm() {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        val pattern = VibrationEffect.createWaveform(longArrayOf(0, 200, 80, 200), -1)
        vibrator?.vibrate(pattern, attributes)
    }

    fun stopMovementAlarm() {
        vibrator?.cancel()
    }

    fun success(enabled: Boolean = true) =
        vibrate(enabled, longArrayOf(0, 40, 50, 40, 50, 120))

    private fun vibrate(enabled: Boolean, pattern: LongArray) {
        if (!enabled) return
        val device = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(pattern, -1)
            }
        }
    }
}

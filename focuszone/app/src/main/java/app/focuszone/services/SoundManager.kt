package app.focuszone.services

import android.media.AudioManager
import android.media.ToneGenerator
import javax.inject.Inject
import javax.inject.Singleton

/** Small, offline-only session tones. No audio files or network are used. */
@Singleton
class SoundManager @Inject constructor() {
    private var toneGenerator: ToneGenerator? = null
    private var movementAlarm: ToneGenerator? = null

    fun placement(enabled: Boolean) = play(enabled, ToneGenerator.TONE_PROP_ACK, 140)

    fun playMovementAlarm() {
        runCatching {
            val alarm = movementAlarm ?: ToneGenerator(AudioManager.STREAM_MUSIC, 80)
                .also { movementAlarm = it }
            alarm.startTone(ToneGenerator.TONE_PROP_BEEP2, 430)
        }
    }

    fun stopMovementAlarm() {
        movementAlarm?.release()
        movementAlarm = null
    }

    fun success(enabled: Boolean) = play(enabled, ToneGenerator.TONE_PROP_PROMPT, 260)

    private fun play(enabled: Boolean, tone: Int, durationMs: Int) {
        if (!enabled) return
        runCatching {
            val generator = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
                .also { toneGenerator = it }
            generator.startTone(tone, durationMs)
        }
    }
}

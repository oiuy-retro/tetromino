package com.oiuy.tetromino.ui.fx

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Plays [Pulse]s on the device vibrator. Does nothing on devices without one. */
class Haptics(context: Context) {
    private val vibrator: Vibrator? = run {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        v?.takeIf { it.hasVibrator() }
    }
    private val amplitudeControl = vibrator?.hasAmplitudeControl() == true

    fun play(pulse: Pulse) {
        val v = vibrator ?: return
        val amp = if (amplitudeControl) pulse.amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        // Without amplitude control, keep light ticks very short so they still feel light.
        val ms = if (!amplitudeControl && pulse.amplitude < 100) minOf(pulse.millis, 8L) else pulse.millis
        val effect = VibrationEffect.createOneShot(ms.coerceAtLeast(1L), amp)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
            }
        } catch (_: SecurityException) {
            // VIBRATE is a normal permission, but never let haptics crash the game.
        }
    }
}

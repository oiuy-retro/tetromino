package com.oiuy.tetromino.sound

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Encodes mono float samples as a 16-bit PCM WAV file, which SoundPool can load. */
internal object Wav {
    fun encode(samples: FloatArray, sampleRate: Int = Synth.SR): ByteArray {
        val dataBytes = samples.size * 2
        val out = ByteArrayOutputStream(44 + dataBytes)
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun int32(v: Int) { for (i in 0 until 4) out.write((v ushr (8 * i)) and 0xFF) }
        fun int16(v: Int) { out.write(v and 0xFF); out.write((v ushr 8) and 0xFF) }
        ascii("RIFF"); int32(36 + dataBytes); ascii("WAVE")
        ascii("fmt "); int32(16); int16(1); int16(1); int32(sampleRate); int32(sampleRate * 2); int16(2); int16(16)
        ascii("data"); int32(dataBytes)
        for (s in samples) int16((s.coerceIn(-1f, 1f) * 32767f).roundToInt())
        return out.toByteArray()
    }

    /** Peak (0..1) and length in seconds of a mono 16-bit WAV made by [encode]. */
    data class Info(val peak: Float, val seconds: Double)

    fun measure(wav: ByteArray, sampleRate: Int = Synth.SR): Info {
        var peak = 0
        var i = 44
        while (i + 1 < wav.size) {
            val v = (wav[i].toInt() and 0xFF) or (wav[i + 1].toInt() shl 8)
            val a = if (v < 0) -v else v
            if (a > peak) peak = a
            i += 2
        }
        return Info(peak / 32767f, ((wav.size - 44) / 2).toDouble() / sampleRate)
    }
}

package com.aura.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import kotlin.math.sqrt
import org.json.JSONObject

/**
 * Full-Duplex Live Voice & Barge-In VAD Helper (D22).
 * Adapted from DeepX Jarvis by Dipeshkrydv (BargeInVadEngine.kt & JarvisLoudAudioEngine.kt).
 *
 * - Provides RMS energy barge-in detection on 16 kHz PCM16 frames.
 * - Exposes echo-cancellation / noise-suppressor / AGC capability probes.
 * - Resets AudioManager.mode cleanly back to MODE_NORMAL on stop.
 * - Requires user-supplied API keys for Gemini Live / Cartesia (zero hardcoded keys).
 */
object LiveVoiceSession {
    const val SAMPLE_RATE_HZ = 16_000
    const val DEFAULT_BARGE_IN_RMS = 950.0

    fun rmsPcm16(samples: ShortArray, count: Int = samples.size): Double {
        if (count <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until count.coerceAtMost(samples.size)) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / count.coerceAtMost(samples.size))
    }

    fun isSpeechBargeIn(samples: ShortArray, thresholdRms: Double = DEFAULT_BARGE_IN_RMS): Boolean =
        rmsPcm16(samples) >= thresholdRms

    fun capabilities(context: Context): JSONObject = JSONObject()
        .put("aecAvailable", AcousticEchoCanceler.isAvailable())
        .put("nsAvailable", NoiseSuppressor.isAvailable())
        .put("agcAvailable", AutomaticGainControl.isAvailable())
        .put("sampleRateHz", SAMPLE_RATE_HZ)
        .put("assistantAudioUsage", AudioAttributes.USAGE_ASSISTANT)

    fun resetAudioMode(context: Context) {
        runCatching {
            val am = context.getSystemService(AudioManager::class.java)
            if (am != null && am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }
}

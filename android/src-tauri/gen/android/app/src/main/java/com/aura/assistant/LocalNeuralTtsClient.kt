package com.aura.assistant

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject

/**
 * Custom Local Neural TTS HTTP Client (D24).
 * Adapted from DeepX Jarvis by Dipeshkrydv (LocalNeuralTtsClient.kt).
 *
 * Works with any user-hosted OpenAI-compatible `/v1/audio/speech` server
 * (Kokoro-FastAPI, Piper HTTP, Chatterbox). Short timeouts fall back cleanly
 * to the phone's built-in TTS when offline.
 */
object LocalNeuralTtsClient {
    private const val PREFS = "aura_voice_server_v1"
    private const val KEY_URL = "tts_server_url"
    private const val KEY_VOICE = "tts_server_voice"

    fun getServerUrl(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URL, "").orEmpty()

    fun getVoiceId(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VOICE, "default").orEmpty()

    fun saveConfig(context: Context, url: String, voiceId: String = "default"): Pair<Boolean, String> {
        val clean = url.trim().trimEnd('/')
        if (clean.isEmpty()) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_URL).apply()
            return true to "Custom voice server cleared."
        }
        val parsed = runCatching { URL(clean) }.getOrNull()
        val ok = parsed != null && (parsed.protocol == "http" || parsed.protocol == "https") && !parsed.host.isNullOrBlank()
        if (!ok) return false to "Invalid URL. Use http://127.0.0.1:8880 or https://..."
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URL, clean)
            .putString(KEY_VOICE, voiceId.ifBlank { "default" })
            .apply()
        return true to "Saved voice server: $clean"
    }

    fun isReachable(baseUrl: String): Boolean {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty()) return false
        return runCatching {
            val conn = (URL("$clean/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 250
                readTimeout = 300
            }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }

    fun synthesizeToCache(context: Context, text: String, language: String = "en"): File? {
        val base = getServerUrl(context)
        if (base.isEmpty() || text.isBlank()) return null
        val outFile = File(context.cacheDir, "aura_neural_tts.wav")
        return runCatching {
            val body = JSONObject()
                .put("model", "kokoro")
                .put("input", text.trim())
                .put("voice", getVoiceId(context).ifBlank { "default" })
                .put("language", language)
                .put("response_format", "wav")
                .toString()
            val conn = (URL("$base/v1/audio/speech").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 400
                readTimeout = 5000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/wav, audio/mpeg, */*")
            }
            conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            conn.inputStream.use { inp -> FileOutputStream(outFile).use { inp.copyTo(it) } }
            conn.disconnect()
            outFile.takeIf { it.length() > 100 }
        }.getOrNull()
    }
}

package com.aura.assistant.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Google Gemini native REST streaming provider (`streamGenerateContent?alt=sse`).
 */
class GeminiProvider : AiProvider {
    override val kind: ProviderKind = ProviderKind.GEMINI

    override suspend fun streamChat(
        config: ProviderConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String = withContext(Dispatchers.IO) {
        val model = config.model.ifBlank { ProviderKind.GEMINI.defaultModel }
        val encodedModel = URLEncoder.encode(model, "UTF-8")
        val endpoint = "${config.baseUrl.trimEnd('/')}/models/$encodedModel:streamGenerateContent?alt=sse"
        if (!AiParsing.isAllowedEndpoint(endpoint, allowLocalHttp = false)) {
            throw SecurityException("Gemini endpoint must use HTTPS.")
        }

        val contents = JSONArray().apply {
            for (msg in history.takeLast(20)) {
                val role = if (msg.role == ChatRole.ASSISTANT) "model" else "user"
                put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text))),
                )
            }
        }

        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))),
            )
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.6))

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = config.timeoutMs
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                // Pass API key in header rather than URL query string so it never appears in URL logs
                setRequestProperty("x-goog-api-key", config.apiKey)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText()?.take(240).orEmpty()
                throw IOException("Gemini HTTP $code${if (errBody.isNotBlank()) ": $errBody" else ""}")
            }

            val full = StringBuilder()
            conn.inputStream.bufferedReader().use { reader ->
                while (true) {
                    if (isCancelled()) break
                    val line = reader.readLine() ?: break
                    val delta = AiParsing.parseGeminiDelta(line) ?: continue
                    full.append(delta)
                    onDelta(delta)
                }
            }
            val cleaned = AiParsing.cleanReply(full.toString())
            if (cleaned.isEmpty() && !isCancelled()) {
                throw IOException("Gemini returned an empty response.")
            }
            cleaned
        } finally {
            conn?.disconnect()
        }
    }
}

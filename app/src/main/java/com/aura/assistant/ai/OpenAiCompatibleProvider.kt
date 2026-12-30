package com.aura.assistant.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Supports OpenAI, OpenRouter, NVIDIA NIM, Ollama (/v1/chat/completions), and custom OpenAI-compatible APIs.
 */
class OpenAiCompatibleProvider(override val kind: ProviderKind) : AiProvider {

    override suspend fun streamChat(
        config: ProviderConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String = withContext(Dispatchers.IO) {
        val base = config.baseUrl.trim().trimEnd('/')
        val endpoint = if (base.endsWith("/chat/completions")) {
            base
        } else if (kind == ProviderKind.OLLAMA && !base.endsWith("/v1")) {
            "$base/v1/chat/completions"
        } else {
            "$base/chat/completions"
        }

        val allowHttp = kind == ProviderKind.OLLAMA || kind == ProviderKind.CUSTOM
        if (!AiParsing.isAllowedEndpoint(endpoint, allowLocalHttp = allowHttp)) {
            throw SecurityException("Refused insecure endpoint for ${kind.displayName}. Cloud providers require HTTPS.")
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (msg in history.takeLast(20)) {
                val role = when (msg.role) {
                    ChatRole.USER -> "user"
                    ChatRole.ASSISTANT -> "assistant"
                    ChatRole.SYSTEM -> "system"
                }
                put(JSONObject().put("role", role).put("content", msg.text))
            }
        }

        val payload = JSONObject()
            .put("model", config.model)
            .put("messages", messages)
            .put("stream", true)
            .put("temperature", 0.6)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false // never leak Authorization header across redirects
                connectTimeout = 10_000
                readTimeout = config.timeoutMs
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (config.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                }
                if (kind == ProviderKind.OPENROUTER) {
                    setRequestProperty("X-Title", "Aura")
                }
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText()?.take(240).orEmpty()
                throw IOException("${kind.displayName} HTTP $code${if (errBody.isNotBlank()) ": $errBody" else ""}")
            }

            val full = StringBuilder()
            conn.inputStream.bufferedReader().use { reader ->
                while (true) {
                    if (isCancelled()) break
                    val line = reader.readLine() ?: break
                    val delta = AiParsing.parseOpenAiSseDelta(line) ?: continue
                    full.append(delta)
                    onDelta(delta)
                }
            }

            val cleaned = AiParsing.cleanReply(full.toString())
            if (cleaned.isEmpty() && !isCancelled()) {
                throw IOException("${kind.displayName} returned an empty response.")
            }
            cleaned
        } finally {
            conn?.disconnect()
        }
    }
}

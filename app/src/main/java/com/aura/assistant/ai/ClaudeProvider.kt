package com.aura.assistant.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Anthropic Claude Messages streaming API provider.
 */
class ClaudeProvider : AiProvider {
    override val kind: ProviderKind = ProviderKind.CLAUDE

    override suspend fun streamChat(
        config: ProviderConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = "${config.baseUrl.trimEnd('/')}/messages"
        if (!AiParsing.isAllowedEndpoint(endpoint, allowLocalHttp = false)) {
            throw SecurityException("Claude endpoint must use HTTPS.")
        }

        val messages = JSONArray().apply {
            for (msg in history.takeLast(20)) {
                val role = if (msg.role == ChatRole.ASSISTANT) "assistant" else "user"
                put(JSONObject().put("role", role).put("content", msg.text))
            }
        }

        val payload = JSONObject()
            .put("model", config.model.ifBlank { ProviderKind.CLAUDE.defaultModel })
            .put("max_tokens", 1024)
            .put("system", systemPrompt)
            .put("messages", messages)
            .put("stream", true)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = config.timeoutMs
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-api-key", config.apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText()?.take(240).orEmpty()
                throw IOException("Claude HTTP $code${if (errBody.isNotBlank()) ": $errBody" else ""}")
            }

            val full = StringBuilder()
            conn.inputStream.bufferedReader().use { reader ->
                while (true) {
                    if (isCancelled()) break
                    val line = reader.readLine() ?: break
                    val delta = AiParsing.parseClaudeDelta(line) ?: continue
                    full.append(delta)
                    onDelta(delta)
                }
            }
            val cleaned = AiParsing.cleanReply(full.toString())
            if (cleaned.isEmpty() && !isCancelled()) {
                throw IOException("Claude returned an empty response.")
            }
            cleaned
        } finally {
            conn?.disconnect()
        }
    }
}

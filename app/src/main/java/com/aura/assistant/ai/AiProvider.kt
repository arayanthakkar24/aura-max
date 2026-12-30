package com.aura.assistant.ai

import com.aura.assistant.core.ToolProposal
import org.json.JSONObject
import java.net.URI

interface AiProvider {
    val kind: ProviderKind
    suspend fun streamChat(
        config: ProviderConfig,
        systemPrompt: String,
        history: List<ChatMessage>,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): String
}

object AiParsing {
    private val THINK_BLOCK = Regex("(?s)<think>.*?</think>")
    private val TOOL_BLOCK = Regex("""(?s)```tool\s*(\{.*?\})\s*```""")

    /** Strips hidden reasoning tags so users & TTS hear only clean replies. */
    fun cleanReply(text: String): String =
        text.replace(THINK_BLOCK, "").trim()

    /** Parses an OpenAI-compatible SSE `data:` line and returns the delta text, or null. */
    fun parseOpenAiSseDelta(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return try {
            val json = JSONObject(payload)
            val choices = json.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val first = choices.getJSONObject(0)
            val delta = first.optJSONObject("delta")
            val content = delta?.optString("content", "")?.takeIf { it.isNotEmpty() }
                ?: first.optJSONObject("message")?.optString("content", "")?.takeIf { it.isNotEmpty() }
            if (content == "null") null else content
        } catch (_: Exception) {
            null
        }
    }

    /** Parses a Gemini SSE/JSON chunk. */
    fun parseGeminiDelta(line: String): String? {
        val payload = line.trim().removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return try {
            val json = JSONObject(payload)
            val candidates = json.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text", ""))
                }
            }.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    /** Parses an Anthropic Messages SSE line. */
    fun parseClaudeDelta(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty()) return null
        return try {
            val json = JSONObject(payload)
            if (json.optString("type") == "content_block_delta") {
                json.optJSONObject("delta")?.optString("text", "")?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Extracts optional ```tool {...}``` proposals from a model response. */
    fun extractToolProposals(reply: String): List<ToolProposal> {
        val results = mutableListOf<ToolProposal>()
        for (match in TOOL_BLOCK.findAll(reply)) {
            val raw = match.groupValues[1].trim()
            try {
                val obj = JSONObject(raw)
                val tool = obj.optString("tool").trim()
                if (tool.isNotEmpty()) {
                    val summary = obj.keys().asSequence()
                        .filter { it != "tool" }
                        .joinToString(", ") { "$it=${obj.opt(it)}" }
                        .ifBlank { "no parameters" }
                    results.add(ToolProposal(tool = tool, paramsSummary = summary, paramsJson = raw))
                }
            } catch (_: Exception) {
                // Ignore malformed JSON blocks safely
            }
        }
        return results
    }

    fun stripToolBlocks(reply: String): String =
        reply.replace(TOOL_BLOCK, "").trim()

    /** Validates endpoint URLs: HTTPS required for cloud; HTTP allowed only for local/LAN Ollama or custom loopback. */
    fun isAllowedEndpoint(url: String, allowLocalHttp: Boolean): Boolean {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            when (scheme) {
                "https" -> host.isNotBlank()
                "http" -> allowLocalHttp && isPrivateOrLoopbackHost(host)
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isPrivateOrLoopbackHost(host: String): Boolean {
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2") return true
        val parts = host.split(".")
        if (parts.size != 4) return false
        val nums = parts.mapNotNull { it.toIntOrNull() }
        if (nums.size != 4 || nums.any { it !in 0..255 }) return false
        return nums[0] == 10 ||
            (nums[0] == 172 && nums[1] in 16..31) ||
            (nums[0] == 192 && nums[1] == 168)
    }
}

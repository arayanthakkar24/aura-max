package com.aura.assistant.ai

enum class ProviderKind(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val requiresKey: Boolean,
    val isLocal: Boolean = false,
) {
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", true),
    GEMINI("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", true),
    CLAUDE("claude", "Anthropic Claude", "https://api.anthropic.com/v1", "claude-sonnet-4-20250514", true),
    OPENROUTER("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "google/gemma-3-12b-it:free", true),
    NVIDIA("nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "meta/llama-3.1-8b-instruct", true),
    OLLAMA("ollama", "Ollama (Local)", "http://127.0.0.1:11434", "qwen3:1.7b", false, isLocal = true),
    CUSTOM("custom", "Custom OpenAI-Compatible", "", "gpt-4o-mini", true),
}

data class ProviderConfig(
    val kind: ProviderKind,
    val baseUrl: String,
    val model: String,
    val apiKey: String,
    val timeoutMs: Int = 25_000,
)

enum class ChatRole { USER, ASSISTANT, SYSTEM }

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val providerUsed: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

sealed class StreamEvent {
    data class Delta(val text: String) : StreamEvent()
    data class Completed(val fullText: String, val providerName: String) : StreamEvent()
    data class Failed(val reason: String) : StreamEvent()
}

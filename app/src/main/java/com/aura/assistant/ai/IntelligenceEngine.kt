package com.aura.assistant.ai

import com.aura.assistant.core.AuraIdentity
import com.aura.assistant.core.AuraPreferences
import com.aura.assistant.core.SecretRedactor
import com.aura.assistant.core.SecureKeyVault
import kotlinx.coroutines.CancellationException

/**
 * Multi-provider orchestrator with automatic provider selection, model fallback,
 * cancellation, and secret redaction before leaving the device.
 */
class IntelligenceEngine(
    private val prefs: AuraPreferences,
    private val vault: SecureKeyVault,
) {
    private val providers: Map<ProviderKind, AiProvider> = mapOf(
        ProviderKind.OPENAI to OpenAiCompatibleProvider(ProviderKind.OPENAI),
        ProviderKind.OPENROUTER to OpenAiCompatibleProvider(ProviderKind.OPENROUTER),
        ProviderKind.NVIDIA to OpenAiCompatibleProvider(ProviderKind.NVIDIA),
        ProviderKind.OLLAMA to OpenAiCompatibleProvider(ProviderKind.OLLAMA),
        ProviderKind.CUSTOM to OpenAiCompatibleProvider(ProviderKind.CUSTOM),
        ProviderKind.GEMINI to GeminiProvider(),
        ProviderKind.CLAUDE to ClaudeProvider(),
    )

    fun configuredRoutes(): List<ProviderConfig> {
        val ordered = mutableListOf<ProviderKind>()
        val selected = ProviderKind.entries.firstOrNull { it.id == prefs.selectedProviderId }
        if (selected != null) ordered.add(selected)
        // Fallback priority order when in auto or when primary fails
        listOf(
            ProviderKind.GEMINI,
            ProviderKind.OPENROUTER,
            ProviderKind.NVIDIA,
            ProviderKind.OPENAI,
            ProviderKind.CLAUDE,
            ProviderKind.CUSTOM,
            ProviderKind.OLLAMA,
        ).forEach { if (it !in ordered) ordered.add(it) }

        return ordered.mapNotNull { buildConfig(it) }
    }

    private fun buildConfig(kind: ProviderKind): ProviderConfig? {
        val key = vault.getKey(kind.id).orEmpty()
        val model = prefs.getModelOverride(kind.id).ifBlank {
            if (kind == ProviderKind.CUSTOM) prefs.customModel else kind.defaultModel
        }
        val baseUrl = when (kind) {
            ProviderKind.OLLAMA -> prefs.ollamaBaseUrl
            ProviderKind.CUSTOM -> prefs.customBaseUrl
            else -> kind.defaultBaseUrl
        }
        if (baseUrl.isBlank()) return null
        if (kind.requiresKey && key.isBlank()) return null
        return ProviderConfig(kind = kind, baseUrl = baseUrl, model = model, apiKey = key)
    }

    suspend fun chat(
        history: List<ChatMessage>,
        memoryContext: String,
        voiceMode: Boolean,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): Result<Pair<String, String>> {
        val routes = configuredRoutes()
        if (routes.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "No AI provider configured yet. Add a free API key (Gemini, OpenRouter, or NVIDIA) or set your Ollama server URL in Settings.",
                ),
            )
        }

        // Scrub accidental secrets from outbound messages
        val sanitizedHistory = history.map { it.copy(text = SecretRedactor.redact(it.text)) }
        val systemPrompt = AuraIdentity.buildPrompt(
            memoryContext = SecretRedactor.redact(memoryContext),
            voiceMode = voiceMode,
        )

        val errors = mutableListOf<String>()
        for (route in routes) {
            if (isCancelled()) return Result.failure(CancellationException("Cancelled by user"))
            val provider = providers[route.kind] ?: continue
            var emittedAny = false
            try {
                val reply = provider.streamChat(
                    config = route,
                    systemPrompt = systemPrompt,
                    history = sanitizedHistory,
                    onDelta = { delta ->
                        emittedAny = true
                        onDelta(delta)
                    },
                    isCancelled = isCancelled,
                )
                return Result.success(reply to "${route.kind.displayName} (${route.model})")
            } catch (e: CancellationException) {
                return Result.failure(e)
            } catch (e: Exception) {
                if (isCancelled()) return Result.failure(CancellationException("Cancelled by user"))
                errors.add("${route.kind.displayName}: ${e.message?.take(120) ?: e.javaClass.simpleName}")
                // Do not stitch partial output from two different providers
                if (emittedAny) {
                    return Result.failure(e)
                }
            }
        }
        return Result.failure(IllegalStateException("All configured providers failed.\n${errors.joinToString("\n")}"))
    }
}

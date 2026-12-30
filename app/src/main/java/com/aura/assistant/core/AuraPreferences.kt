package com.aura.assistant.core

import android.content.Context

/**
 * Non-secret user preferences for Aura. API keys are NEVER stored here (see [SecureKeyVault]).
 */
class AuraPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("aura_settings", Context.MODE_PRIVATE)

    var selectedProviderId: String
        get() = prefs.getString("selected_provider", "auto") ?: "auto"
        set(v) = prefs.edit().putString("selected_provider", v).apply()

    var ollamaBaseUrl: String
        get() = prefs.getString("ollama_url", "http://127.0.0.1:11434") ?: "http://127.0.0.1:11434"
        set(v) = prefs.edit().putString("ollama_url", v.trim().trimEnd('/')).apply()

    var customBaseUrl: String
        get() = prefs.getString("custom_url", "") ?: ""
        set(v) = prefs.edit().putString("custom_url", v.trim().trimEnd('/')).apply()

    var customModel: String
        get() = prefs.getString("custom_model", "") ?: ""
        set(v) = prefs.edit().putString("custom_model", v.trim()).apply()

    fun getModelOverride(providerId: String): String =
        prefs.getString("model_$providerId", "") ?: ""

    fun setModelOverride(providerId: String, model: String) {
        prefs.edit().putString("model_$providerId", model.trim()).apply()
    }

    var memoryEnabled: Boolean
        get() = prefs.getBoolean("memory_enabled", true)
        set(v) = prefs.edit().putBoolean("memory_enabled", v).apply()

    var voiceLanguage: String
        get() = prefs.getString("voice_lang", "en-IN") ?: "en-IN"
        set(v) = prefs.edit().putString("voice_lang", v).apply()

    var voiceMale: Boolean
        get() = prefs.getBoolean("voice_male", false)
        set(v) = prefs.edit().putBoolean("voice_male", v).apply()

    var voiceRate: Float
        get() = prefs.getFloat("voice_rate", 1.0f).coerceIn(0.6f, 1.8f)
        set(v) = prefs.edit().putFloat("voice_rate", v.coerceIn(0.6f, 1.8f)).apply()

    var autoSpeakReplies: Boolean
        get() = prefs.getBoolean("auto_speak", true)
        set(v) = prefs.edit().putBoolean("auto_speak", v).apply()

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean("wake_word_enabled", false)
        set(v) = prefs.edit().putBoolean("wake_word_enabled", v).apply()

    var announceNotifications: Boolean
        get() = prefs.getBoolean("announce_notifications", false)
        set(v) = prefs.edit().putBoolean("announce_notifications", v).apply()

    var orbEnabled: Boolean
        get() = prefs.getBoolean("orb_enabled", false)
        set(v) = prefs.edit().putBoolean("orb_enabled", v).apply()

    var githubRepo: String
        get() = prefs.getString("github_repo", "arayanthakkar24/aura-max") ?: "arayanthakkar24/aura-max"
        set(v) = prefs.edit().putString("github_repo", v.trim()).apply()
}

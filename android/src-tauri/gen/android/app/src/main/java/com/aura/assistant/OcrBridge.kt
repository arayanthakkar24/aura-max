package com.aura.assistant

import android.content.Context
import org.json.JSONObject

/**
 * OCR Adapter (D21).
 *
 * Uses live Accessibility tree text extraction immediately with zero extra APK bloat.
 * ML Kit native image OCR models (Latin + Devanagari) are NOT bundled in this build so
 * the APK stays compact and free of extra Play Services dependencies; status() reports
 * that honestly instead of stubbing success.
 */
object OcrBridge {
    fun status(): JSONObject = JSONObject()
        .put("accessibilityTextReady", PilotService.on != null)
        .put("mlKitBundled", false)
        .put("supportedScripts", "English, Hindi (Devanagari), Gujarati via Accessibility tree")
        .put("note", "ML Kit image OCR library is not bundled in this build; live text uses Accessibility.")

    fun readScreenText(context: Context): Pair<Boolean, String> {
        val snap = LiveScreenMemory.captureFromActiveScreen(context)
            ?: return false to "Enable Aura Pilot in Accessibility to read screen text."
        if (snap.labels.isEmpty()) return false to snap.safeContext
        return true to snap.labels.joinToString("\n")
    }
}

package com.aura.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * On-Device Macro & Routine Studio (D12).
 * Adapted from DeepX Jarvis by Dipeshkrydv (MacroHub.kt & AutomationSettings.kt).
 *
 * Only safe allowlisted local actions may execute inside macros (never shell, send, pay, or delete).
 */
object MacroHub {
    private const val PREFS = "aura_macros_v1"
    private const val KEY_CUSTOM = "custom_macros_json"

    data class MacroStep(val action: String, val value: String = "")
    data class AuraMacro(val id: String, val name: String, val description: String, val steps: List<MacroStep>, val builtIn: Boolean = false)

    val BUILT_INS: List<AuraMacro> = listOf(
        AuraMacro(
            "builtin_focus",
            "Focus Mode",
            "Volume 15% · Clean Home screen",
            listOf(MacroStep("volume_set", "15"), MacroStep("window", "home")),
            builtIn = true,
        ),
        AuraMacro(
            "builtin_cinema",
            "Cinema Mode",
            "Auto-Skip Ads ON · Volume 75%",
            listOf(MacroStep("auto_skip_ads", "true"), MacroStep("volume_set", "75")),
            builtIn = true,
        ),
        AuraMacro(
            "builtin_night",
            "Night Wind-Down",
            "Flashlight OFF · Volume 10% · Home",
            listOf(MacroStep("torch", "false"), MacroStep("volume_set", "10"), MacroStep("window", "home")),
            builtIn = true,
        ),
        AuraMacro(
            "builtin_clean",
            "Clean Desk",
            "Stop scroll/reels · Hide cursor · Home",
            listOf(MacroStep("stop_scroll", ""), MacroStep("hide_cursor", ""), MacroStep("window", "home")),
            builtIn = true,
        ),
    )

    fun listAll(context: Context): List<AuraMacro> {
        val out = BUILT_INS.toMutableList()
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CUSTOM, null).orEmpty()
        if (raw.isNotBlank()) runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).map { idx ->
                    val s = stepsArr.getJSONObject(idx)
                    MacroStep(s.optString("action"), s.optString("value"))
                }
                out.add(AuraMacro(o.optString("id"), o.optString("name"), o.optString("desc"), steps, false))
            }
        }
        return out
    }

    fun run(context: Context, idOrName: String): Pair<Boolean, String> {
        val macro = listAll(context).firstOrNull {
            it.id.equals(idOrName, true) || it.name.equals(idOrName, true)
        } ?: return false to "Macro \"$idOrName\" not found."
        var done = 0
        for (step in macro.steps) {
            val ok = when (step.action) {
                "volume_set" -> SystemWindowHub.adjustVolume(context, "set", step.value.toIntOrNull() ?: 50).first
                "torch" -> SystemWindowHub.setTorch(context, step.value.toBooleanStrictOrNull()).first
                "window" -> SystemWindowHub.performWindowAction(step.value).first
                "auto_skip_ads" -> { AdSkipper.setEnabled(context, step.value.toBooleanStrictOrNull() ?: false); true }
                "stop_scroll" -> { AutoScrollController.stop(); ReelsAutoPilot.stop(); true }
                "hide_cursor" -> { PilotService.on?.hideCursor(); true }
                "media" -> MediaBackVoice.dispatchMedia(context, step.value).first
                "panel" -> SystemWindowHub.openPanel(context, step.value).first
                else -> false
            }
            if (ok) done++
        }
        AuraMemoryDb.get(context).logActivity("macro", "Ran ${macro.name} ($done/${macro.steps.size} steps)")
        return true to "Ran ${macro.name} ($done/${macro.steps.size} steps)."
    }
}

package com.aura.assistant

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Live On-Demand Screen Memory Engine (D20).
 * Adapted from DeepX Jarvis by Dipeshkrydv (LiveScreenMemoryEngine.kt).
 * Redacts secrets and wraps screen content as untrusted data via SafetyGuard.
 */
object LiveScreenMemory {
    data class Snapshot(
        val timestampMs: Long,
        val pkg: String,
        val appName: String,
        val labels: List<String>,
        val safeContext: String,
    )

    @Volatile private var latest: Snapshot? = null

    fun captureFromActiveScreen(context: Context): Snapshot? {
        val svc = PilotService.on ?: return null
        val root = svc.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        val app = runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        if (PilotRules.blocked(pkg, app)) {
            return Snapshot(System.currentTimeMillis(), pkg, app, emptyList(), "Blocked: sensitive/banking screen.")
        }
        val labels = ArrayList<String>(40)
        collectLabels(root, labels, 0)
        val distinct = labels.distinct().take(24)
        val wrapped = SafetyGuard.sanitizeAndWrapUntrustedScreenText(
            "APP: $app ($pkg)\nVISIBLE: ${distinct.joinToString(" | ")}",
            pkg,
        )
        return Snapshot(System.currentTimeMillis(), pkg, app, distinct, wrapped).also { latest = it }
    }

    private fun collectLabels(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 14 || out.size >= 40 || !node.isVisibleToUser) return
        if (SafetyGuard.isSecureOrPasswordNode(node)) return
        val txt = (node.contentDescription?.takeIf { it.isNotBlank() } ?: node.text)?.toString()?.trim().orEmpty()
        if (txt.isNotEmpty() && txt.length <= 80) out.add(SafetyGuard.redactSecrets(txt))
        for (i in 0 until node.childCount) collectLabels(node.getChild(i), out, depth + 1)
    }

    fun getLatest(): Snapshot? = latest

    fun toJson(s: Snapshot? = latest): JSONObject {
        if (s == null) return JSONObject().put("available", false)
        return JSONObject()
            .put("available", true)
            .put("timestampMs", s.timestampMs)
            .put("packageName", s.pkg)
            .put("appName", s.appName)
            .put("labels", JSONArray(s.labels))
            .put("safeContext", s.safeContext)
    }
}

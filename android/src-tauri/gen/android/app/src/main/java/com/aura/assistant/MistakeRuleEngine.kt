package com.aura.assistant

import android.content.Context
import java.util.ArrayDeque
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent "Never Repeat Mistakes" Engine (D5).
 * Adapted from DeepX Jarvis by Dipeshkrydv (MistakeRuleEngine.kt).
 *
 * - Ring buffer of 16 recent UI actions per session.
 * - Dead-node no-op penalty (12s TTL) when a tap produced no UI fingerprint change.
 * - Persistent deduplicated rules (max 64) stored in SharedPreferences("aura_mistake_rules_v1").
 * - Bilingual EN / HI / GU / Hinglish correction parser.
 * - Never blacklists entire chat lists and never redirects into a send/pay/delete/post target.
 */
object MistakeRuleEngine {
    private const val PREFS_NAME = "aura_mistake_rules_v1"
    private const val KEY_RULES = "rules_json"
    private const val MAX_RULES = 64
    private const val MAX_TRACE = 16
    private const val VETO_WINDOW_MS = 95_000L
    private const val DEAD_TTL_MS = 12_000L
    const val HARD_VETO_SCORE = -600
    const val PREFERRED_BOOST_SCORE = 160

    data class ActionTrace(
        val timestampMs: Long,
        val appPkg: String,
        val userGoal: String,
        val label: String,
        val resId: String,
        val preFingerprint: Long,
    )

    data class MistakeRule(
        val appPackage: String,
        val userGoal: String,
        val forbiddenResId: String = "",
        val forbiddenLabel: String = "",
        val preferredTarget: String = "",
        val summary: String = "",
        val updatedAtMs: Long = System.currentTimeMillis(),
    )

    private val lock = Any()
    private val rules = ArrayList<MistakeRule>(MAX_RULES)
    private val trace = ArrayDeque<ActionTrace>(MAX_TRACE)
    private val deadNodes = HashMap<String, Long>()
    @Volatile private var loaded = false

    private val VETO_CUES = listOf(
        "wrong button", "wrong tab", "wrong click", "wrong option", "wrong target", "wrong icon",
        "don't repeat", "never repeat", "never click", "don't click", "galat button", "galat click",
        "dobara mat", "dubara mat", "गलत बटन", "गलत टैब", "दोबारा मत", "ખોટું બટન", "ફરીથી ના",
    )

    fun init(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_RULES, null).orEmpty()
            rules.clear()
            if (raw.isNotBlank()) runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    rules.add(
                        MistakeRule(
                            appPackage = o.optString("pkg", "*"),
                            userGoal = o.optString("goal", "*"),
                            forbiddenResId = o.optString("res_id", ""),
                            forbiddenLabel = o.optString("label", ""),
                            preferredTarget = o.optString("prefer", ""),
                            summary = o.optString("summary", ""),
                            updatedAtMs = o.optLong("ts", 0L),
                        ),
                    )
                }
            }
            loaded = true
        }
    }

    private fun persist(context: Context) {
        val arr = JSONArray()
        for (r in rules) {
            arr.put(
                JSONObject()
                    .put("pkg", r.appPackage)
                    .put("goal", r.userGoal)
                    .put("res_id", r.forbiddenResId)
                    .put("label", r.forbiddenLabel)
                    .put("prefer", r.preferredTarget)
                    .put("summary", r.summary)
                    .put("ts", r.updatedAtMs),
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_RULES, arr.toString()).apply()
    }

    fun recordAction(appPkg: String, userGoal: String, label: String, resId: String, preFingerprint: Long) {
        synchronized(lock) {
            trace.addLast(
                ActionTrace(
                    timestampMs = System.currentTimeMillis(),
                    appPkg = appPkg.trim().lowercase(Locale.US),
                    userGoal = userGoal.trim().lowercase(Locale.US).take(80),
                    label = label.trim().take(80),
                    resId = resId.substringAfterLast('/').trim().lowercase(Locale.US),
                    preFingerprint = preFingerprint,
                ),
            )
            while (trace.size > MAX_TRACE) trace.removeFirst()
        }
    }

    /** Marks a node temporarily penalized if tapping it produced zero UI change. */
    fun markIfNoOp(appPkg: String, label: String, resId: String, preFp: Long, postFp: Long) {
        if (preFp == postFp) {
            val k = "${appPkg.lowercase(Locale.US)}|${resId.lowercase(Locale.US)}|${label.lowercase(Locale.US)}"
            synchronized(lock) { deadNodes[k] = System.currentTimeMillis() + DEAD_TTL_MS }
        }
    }

    fun scoreAdjustment(appPkg: String, label: String, resId: String, query: String): Int {
        val pkg = appPkg.trim().lowercase(Locale.US)
        val lbl = label.trim().lowercase(Locale.US)
        val rid = resId.substringAfterLast('/').trim().lowercase(Locale.US)
        val q = query.trim().lowercase(Locale.US)
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val deadKey = "$pkg|$rid|$lbl"
            val deadUntil = deadNodes[deadKey]
            if (deadUntil != null) {
                if (now <= deadUntil) return -250 else deadNodes.remove(deadKey)
            }
            var boost = false
            for (r in rules) {
                if (r.appPackage != pkg) continue
                val lblMatch = r.forbiddenLabel.isNotBlank() && lbl == r.forbiddenLabel
                val resMatch = r.forbiddenResId.isNotBlank() && rid == r.forbiddenResId && (lbl.isBlank() || r.forbiddenLabel.isBlank() || lblMatch)
                if (lblMatch || resMatch) return HARD_VETO_SCORE
                if (r.preferredTarget.isNotBlank() && (lbl == r.preferredTarget || rid == r.preferredTarget) && (r.userGoal == "*" || q == r.userGoal)) {
                    boost = true
                }
            }
            return if (boost) PREFERRED_BOOST_SCORE else 0
        }
    }

    fun saveCorrection(context: Context, utterance: String, activeAppPkg: String = ""): MistakeRule? {
        init(context)
        val low = utterance.trim().lowercase(Locale.US)
        if (low.length < 4 || VETO_CUES.none { low.contains(it) }) return null
        val last = synchronized(lock) {
            trace.peekLast()?.takeIf { System.currentTimeMillis() - it.timestampMs in 0L..VETO_WINDOW_MS }
        } ?: return null
        val pkg = activeAppPkg.trim().lowercase(Locale.US).ifBlank { last.appPkg }
        if (pkg.isBlank() || (last.label.isBlank() && last.resId.isBlank())) return null
        val rule = MistakeRule(
            appPackage = pkg,
            userGoal = last.userGoal.ifBlank { "*" },
            forbiddenResId = last.resId,
            forbiddenLabel = last.label.lowercase(Locale.US),
            summary = "[$pkg] Avoid '${last.label.ifBlank { last.resId }}' for '${last.userGoal.ifBlank { "this step" }}'.",
        )
        synchronized(lock) {
            rules.removeAll { it.appPackage == rule.appPackage && it.forbiddenLabel == rule.forbiddenLabel && it.forbiddenResId == rule.forbiddenResId }
            rules.add(0, rule)
            while (rules.size > MAX_RULES) rules.removeAt(rules.lastIndex)
            persist(context)
        }
        return rule
    }

    fun formatRulesForPrompt(appPkg: String): String {
        val pkg = appPkg.trim().lowercase(Locale.US)
        val list = synchronized(lock) { rules.filter { it.appPackage == pkg }.take(8) }
        if (list.isEmpty()) return ""
        return "Learned mistake rules (never repeat):\n" + list.joinToString("\n") { "- ${it.summary}" }
    }

    fun ruleCount(context: Context): Int {
        init(context)
        return synchronized(lock) { rules.size }
    }
}

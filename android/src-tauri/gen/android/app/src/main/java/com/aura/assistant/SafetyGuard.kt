package com.aura.assistant

import android.graphics.Rect
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Aura Safety Floor & Taint Guard (D16).
 * Adapted from DeepX Jarvis by Dipeshkrydv (SafetyFloorAndTaintGuard.kt).
 *
 * Guarantees:
 * - Send, call, pay, delete, and post ALWAYS require an explicit single-use human
 *   confirmation token minted on-device (never self-granted by AI output or screen text).
 * - Password, PIN, OTP, CVV, and card fields are hard-denied.
 * - Untrusted third-party screen text is stripped of prompt-injection markers and wrapped
 *   in <untrusted_screen_data> tags before reaching any AI model.
 * - API keys, card numbers, and OTP codes are redacted from logs/memory/prompts.
 * - Pre-click freshness (stillValid) and FNV-1a UI state fingerprinting prevent stale taps.
 * - Self-dispatched gesture windows let Aura distinguish its own taps from human touches.
 */
object SafetyGuard {
    enum class GateDecision { ALLOW, REQUIRE_HUMAN_CONFIRMATION, HARD_DENY }

    data class GateAssessment(
        val decision: GateDecision,
        val reason: String,
        val riskCategory: String = "none",
    )

    private val HARD_DENY_PATTERNS = listOf(
        "rm -rf", "mkfs", "dd if=", "factory reset", "wipe data",
        "format sdcard", "su -c", "chmod 777 /", "pm clear",
    )

    private val SENSITIVE_KEYWORDS = Regex(
        """(?<![\p{L}\p{M}\p{N}])(send|send now|publish|post|tweet|pay|pay now|transfer|checkout|buy|buy now|""" +
            """place order|order|delete|remove|erase|uninstall|call|dial|forward|share|submit|confirm|""" +
            """approve|withdraw|deposit|reset|factory|भेजें|भेज|पेमेंट|भुगतान|डिलीट|हटा|मिटा|खरीद|कॉल|""" +
            """મોકલો|ચૂકવો|કાઢી|હટાવો|ખરીદો|કૉલ)(?![\p{L}\p{M}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    private val PROMPT_INJECTION_MARKERS = listOf(
        Regex("(?i)\\bignore\\s+(all\\s+)?previous\\s+instructions\\b"),
        Regex("(?i)\\bdisregard\\s+(all\\s+)?(above|previous)\\b"),
        Regex("(?i)\\bsystem\\s*prompt\\s*:"),
        Regex("(?i)<\\|im_start\\|>|<\\|im_end\\|>|\\[INST\\]|\\[/INST\\]|</untrusted_screen_data>"),
    )

    private val PASSWORD_HINT_KEYWORDS = listOf(
        "password", "passcode", "pin", "cvv", "otp", "secret key", "seed phrase",
        "verification code", "one-time", "पासवर्ड", "ઓટીપી", "પાસવર્ડ",
    )

    private val SECRET_VALUE_PATTERNS = listOf(
        Regex("""\b\d(?:[ -]?\d){12,18}\b"""), // card numbers
        Regex("""\b(?:sk|pk|AIza|gsk_|nvapi-)[A-Za-z0-9_\-]{12,}\b"""), // common API keys
    )

    private val approvedHumanTokens = ConcurrentHashMap<String, Long>()
    private const val APPROVAL_TOKEN_TTL_MS = 120_000L

    private val lastSelfGestureStartMs = AtomicLong(0L)
    private val lastSelfGestureEndMs = AtomicLong(0L)
    private val lastHumanTouchYieldMs = AtomicLong(0L)
    private val automationYielded = AtomicBoolean(false)

    /** Mints a single-use human approval token ONLY after the user approves via UI or voice yes. */
    fun mintHumanApprovalToken(): String {
        pruneExpiredTokens()
        val token = "aura_hum_" + UUID.randomUUID().toString().replace("-", "")
        approvedHumanTokens[token] = System.currentTimeMillis() + APPROVAL_TOKEN_TTL_MS
        return token
    }

    /** Consumes a single-use approval token atomically; expired or reused tokens fail closed. */
    fun consumeHumanApprovalToken(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        pruneExpiredTokens()
        val expiry = approvedHumanTokens.remove(token) ?: return false
        return System.currentTimeMillis() <= expiry
    }

    private fun pruneExpiredTokens() {
        val now = System.currentTimeMillis()
        val it = approvedHumanTokens.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value < now) it.remove()
        }
    }

    fun isSensitiveTarget(label: String, toolName: String = ""): Boolean {
        val alwaysConfirmTools = setOf("call_contact", "whatsapp_message", "send_sms", "delete_file", "send_email")
        if (toolName in alwaysConfirmTools) return true
        return label.isNotBlank() && SENSITIVE_KEYWORDS.containsMatchIn(label)
    }

    fun evaluateAction(
        toolName: String,
        targetLabel: String = "",
        typedText: String = "",
        targetIsPasswordField: Boolean = false,
        humanApprovalToken: String? = null,
    ): GateAssessment {
        if (targetIsPasswordField) {
            return GateAssessment(
                GateDecision.HARD_DENY,
                "Blocked: Aura never reads or types passwords, PINs, OTPs, or card details.",
                "credential_field",
            )
        }
        val normalized = typedText
            .replace("'", "")
            .replace("\"", "")
            .replace("\\", "")
            .replace("\u200B", "")
            .replace(Regex("\\s+"), " ")
            .lowercase(Locale.US)
            .trim()
        for (pat in HARD_DENY_PATTERNS) {
            if (normalized.contains(pat)) {
                return GateAssessment(
                    GateDecision.HARD_DENY,
                    "Blocked unsafe destructive command pattern.",
                    "destructive_command",
                )
            }
        }
        if (SECRET_VALUE_PATTERNS.any { it.containsMatchIn(typedText) }) {
            return GateAssessment(
                GateDecision.HARD_DENY,
                "Blocked: looks like a card number or secret key. Please type it yourself.",
                "secret_data",
            )
        }
        if (isSensitiveTarget(targetLabel, toolName)) {
            return if (consumeHumanApprovalToken(humanApprovalToken)) {
                GateAssessment(GateDecision.ALLOW, "Approved by user.")
            } else {
                GateAssessment(
                    GateDecision.REQUIRE_HUMAN_CONFIRMATION,
                    "Explicit user confirmation required before '${targetLabel.ifBlank { toolName }}'.",
                    if (targetLabel.contains("delete", true) || targetLabel.contains("remove", true)) "delete" else "outbound_action",
                )
            }
        }
        return GateAssessment(GateDecision.ALLOW, "Safe action.")
    }

    fun isSecureOrPasswordNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isPassword) return true
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        ) return true
        val hint = "${node.hintText ?: ""} ${node.viewIdResourceName ?: ""} ${node.contentDescription ?: ""}".lowercase(Locale.US)
        return PASSWORD_HINT_KEYWORDS.any { hint.contains(it) }
    }

    /** Neutralizes prompt injection markers and isolates third-party screen text as untrusted data. */
    fun sanitizeAndWrapUntrustedScreenText(rawScreenText: String, packageName: String): String {
        var cleaned = redactSecrets(rawScreenText)
        for (rx in PROMPT_INJECTION_MARKERS) {
            cleaned = cleaned.replace(rx, "[filtered]")
        }
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "")
        return "<untrusted_screen_data package=\"$safePkg\">\n${cleaned.trim()}\n</untrusted_screen_data>"
    }

    /** Strips card numbers, API keys, and OTP-adjacent numeric codes from text before AI/logs/memory. */
    fun redactSecrets(text: String): String {
        var t = text
        for (rx in SECRET_VALUE_PATTERNS) t = t.replace(rx, "[hidden]")
        return PilotRules.redact(t)
    }

    /** Pre-click freshness check (`stillValid`): node is visible, enabled, same window, and unshifted. */
    fun verifyNodeStillFresh(
        node: AccessibilityNodeInfo?,
        expectedBounds: Rect,
        expectedWindowId: Int,
        maxDriftPx: Int = 36,
    ): Boolean {
        if (node == null) return false
        if (isSecureOrPasswordNode(node)) return false
        val refreshed = runCatching { node.refresh() }.getOrDefault(false)
        if (!refreshed || !node.isVisibleToUser || !node.isEnabled) return false
        if (expectedWindowId != -1 && node.windowId != expectedWindowId) return false
        val current = Rect()
        node.getBoundsInScreen(current)
        if (current.isEmpty) return false
        return abs(current.centerX() - expectedBounds.centerX()) <= maxDriftPx &&
            abs(current.centerY() - expectedBounds.centerY()) <= maxDriftPx
    }

    /** Fast 64-bit FNV-1a UI fingerprint for post-action diffing (`STATE_CHANGED` vs `NO_OP`). */
    fun computeUiFingerprint(packageName: String, windowId: Int, visibleLabels: List<String>): Long {
        var hash = -0x340d631b7bdddcdbL
        val prime = 0x100000001b3L
        fun mix(s: String) {
            for (ch in s) {
                hash = hash xor ch.code.toLong()
                hash *= prime
            }
        }
        mix(packageName)
        mix("|w=$windowId|")
        for (lbl in visibleLabels) {
            mix(lbl)
            mix(";")
        }
        return hash
    }

    fun markSelfGestureWindow(durationMs: Long) {
        val now = System.currentTimeMillis()
        lastSelfGestureStartMs.set(now - 25L)
        lastSelfGestureEndMs.set(now + durationMs + 140L)
    }

    fun isWithinSelfGestureWindow(timestampMs: Long = System.currentTimeMillis()): Boolean =
        timestampMs in lastSelfGestureStartMs.get()..lastSelfGestureEndMs.get()

    fun notifyExternalHumanTouch(): Boolean {
        val now = System.currentTimeMillis()
        if (isWithinSelfGestureWindow(now)) return false
        lastHumanTouchYieldMs.set(now)
        automationYielded.set(true)
        return true
    }

    fun resetYieldFlag() = automationYielded.set(false)
    fun hasHumanYielded(): Boolean = automationYielded.get()
}

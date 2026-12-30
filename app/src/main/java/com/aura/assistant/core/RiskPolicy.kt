package com.aura.assistant.core

import java.security.MessageDigest

/**
 * Risk-based authorization engine adapted from Aura Desktop Prompt 6.
 * AI-generated tool proposals are untrusted and must pass through this policy gate.
 */
enum class RiskTier(val level: Int, val label: String) {
    TIER_0_SAFE(0, "Safe"),
    TIER_1_LOW(1, "Low Risk"),
    TIER_2_SENSITIVE(2, "Requires Approval"),
    TIER_3_BLOCKED(3, "Blocked"),
}

data class ToolProposal(
    val tool: String,
    val paramsSummary: String,
    val paramsJson: String,
) {
    fun actionHash(): String {
        val payload = "$tool|$paramsJson"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }
}

sealed class PolicyDecision {
    data class Allow(val tier: RiskTier) : PolicyDecision()
    data class RequireApproval(val tier: RiskTier, val reason: String, val proposal: ToolProposal) : PolicyDecision()
    data class Block(val reason: String) : PolicyDecision()
}

object RiskPolicy {
    private val BLOCKED_TOOLS = setOf(
        "shell", "exec", "eval", "powershell", "cmd", "sh", "bash",
        "read_password", "steal_token", "delete_all", "factory_reset",
        "transfer_money", "send_payment", "install_arbitrary_apk",
    )

    private val TIER_0_TOOLS = setOf(
        "battery_status", "current_time", "aura_status", "show_numbers", "list_memories",
    )

    private val TIER_1_TOOLS = setOf(
        "open_app", "set_volume", "torch", "media_control",
        "search_files", "set_alarm", "set_timer", "save_memory", "schedule_task",
    )

    private val TIER_2_TOOLS = setOf(
        "dial_number", "draft_sms", "whatsapp_message", "screen_assist",
        "send_notification_reply", "delete_memory", "clear_memories", "install_update",
    )

    private val RISKY_TEXT = Regex(
        """(?i)\b(rm\s+-rf|su\s+-c|chmod\s+777|format\s+|bank\s+transfer|upi\s+pin|card\s+number|cvv)\b""",
    )

    fun evaluate(proposal: ToolProposal): PolicyDecision {
        val tool = proposal.tool.trim().lowercase()
        if (tool in BLOCKED_TOOLS || RISKY_TEXT.containsMatchIn(proposal.paramsJson)) {
            return PolicyDecision.Block("Tool '$tool' is blocked by Aura safety policy.")
        }
        if (SecretRedactor.containsSensitiveData(proposal.paramsJson)) {
            return PolicyDecision.Block("Tool parameters contain sensitive data (secret/OTP/card/key).")
        }
        return when (tool) {
            in TIER_0_TOOLS -> PolicyDecision.Allow(RiskTier.TIER_0_SAFE)
            in TIER_1_TOOLS -> PolicyDecision.Allow(RiskTier.TIER_1_LOW)
            in TIER_2_TOOLS -> PolicyDecision.RequireApproval(
                tier = RiskTier.TIER_2_SENSITIVE,
                reason = "This action interacts with calls, messages, notifications, screen control, or stored data.",
                proposal = proposal,
            )
            else -> PolicyDecision.Block("Unknown tool '$tool' is not on the allowlist.")
        }
    }
}

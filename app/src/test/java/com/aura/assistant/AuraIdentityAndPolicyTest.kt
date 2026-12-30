package com.aura.assistant

import com.aura.assistant.core.AuraIdentity
import com.aura.assistant.core.PolicyDecision
import com.aura.assistant.core.RiskPolicy
import com.aura.assistant.core.SecretRedactor
import com.aura.assistant.core.ToolProposal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraIdentityAndPolicyTest {
    @Test
    fun identityContainsOnlyAura() {
        val lower = AuraIdentity.SYSTEM_PROMPT.lowercase()
        assertTrue(lower.contains("aura"))
        assertFalse(lower.contains("ultron"))
        assertFalse(lower.contains("nimtron"))
    }

    @Test
    fun secretRedactorMasksKeysCardsAndOtps() {
        assertTrue(SecretRedactor.redact("my key sk-1234567890abcdefghijklmnop").contains("[REDACTED_KEY]"))
        assertTrue(SecretRedactor.redact("card 4532 1234 5678 9012").contains("[REDACTED_CARD]"))
        assertTrue(SecretRedactor.redact("your OTP is 482913").contains("[REDACTED_CODE]"))
        assertFalse(SecretRedactor.containsSensitiveData("Please set an alarm for 6 AM"))
    }

    @Test
    fun riskPolicyClassifiesAndBlocksCorrectly() {
        assertTrue(RiskPolicy.evaluate(ToolProposal("battery_status", "", "{}")) is PolicyDecision.Allow)
        assertTrue(RiskPolicy.evaluate(ToolProposal("set_alarm", "6:00", """{"hour":6,"minute":0}""")) is PolicyDecision.Allow)
        assertTrue(RiskPolicy.evaluate(ToolProposal("draft_sms", "hi", """{"number":"12345","body":"hi"}""")) is PolicyDecision.RequireApproval)
        assertTrue(RiskPolicy.evaluate(ToolProposal("shell", "rm", """{"cmd":"rm -rf /"}""")) is PolicyDecision.Block)
        assertTrue(RiskPolicy.evaluate(ToolProposal("unknown_tool", "", "{}")) is PolicyDecision.Block)
        assertTrue(RiskPolicy.evaluate(ToolProposal("save_memory", "", """{"content":"otp is 991122"}""")) is PolicyDecision.Block)
    }
}

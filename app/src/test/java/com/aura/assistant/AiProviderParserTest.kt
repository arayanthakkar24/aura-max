package com.aura.assistant

import com.aura.assistant.ai.AiParsing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderParserTest {
    @Test
    fun parsesOpenAiGeminiAndClaudeDeltas() {
        val openAi = """data: {"choices":[{"delta":{"content":"Hello"}}]}"""
        assertEquals("Hello", AiParsing.parseOpenAiSseDelta(openAi))

        val gemini = """data: {"candidates":[{"content":{"parts":[{"text":"Namaste"}]}}]}"""
        assertEquals("Namaste", AiParsing.parseGeminiDelta(gemini))

        val claude = """data: {"type":"content_block_delta","delta":{"text":"Aura"}}"""
        assertEquals("Aura", AiParsing.parseClaudeDelta(claude))
    }

    @Test
    fun stripsThinkBlocksAndExtractsTools() {
        val raw = "<think>internal reasoning</think>Setting your alarm now.\n```tool\n{\"tool\":\"set_alarm\",\"hour\":6,\"minute\":0}\n```"
        val cleaned = AiParsing.cleanReply(raw)
        assertFalse(cleaned.contains("internal reasoning"))
        val tools = AiParsing.extractToolProposals(cleaned)
        assertEquals(1, tools.size)
        assertEquals("set_alarm", tools[0].tool)
        assertEquals("Setting your alarm now.", AiParsing.stripToolBlocks(cleaned))
    }

    @Test
    fun validatesEndpointsStrictly() {
        assertTrue(AiParsing.isAllowedEndpoint("https://api.openai.com/v1/chat/completions", allowLocalHttp = false))
        assertFalse(AiParsing.isAllowedEndpoint("http://api.openai.com/v1/chat/completions", allowLocalHttp = true))
        assertTrue(AiParsing.isAllowedEndpoint("http://127.0.0.1:11434/v1/chat/completions", allowLocalHttp = true))
        assertTrue(AiParsing.isAllowedEndpoint("http://192.168.1.40:11434/v1/chat/completions", allowLocalHttp = true))
        assertFalse(AiParsing.isAllowedEndpoint("http://8.8.8.8:11434/v1/chat/completions", allowLocalHttp = true))
    }
}

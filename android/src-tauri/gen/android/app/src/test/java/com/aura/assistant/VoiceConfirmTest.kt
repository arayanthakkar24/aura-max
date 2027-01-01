package com.aura.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceConfirmTest {
    @Test
    fun acceptsExplicitYesAcrossEnglishHindiGujarati() {
        for (phrase in listOf("yes", "Yes.", "yeah", "yep", "sure", "ok", "okay", "haan", "ha", "han", "ji", "haan ji", "हाँ", "हां", "जी", "हाँ जी", "હા", "જી", "હા જી", "yes please", "yes aura")) {
            assertEquals("Expected yes for '$phrase'", "yes", PilotRules.parseVoiceConfirm(phrase))
        }
    }

    @Test
    fun rejectsUnclearSilenceAndExplicitNo() {
        for (phrase in listOf("", "   ", "no", "nope", "nahi", "na", "नहीं", "ના", "maybe later", "what is the weather", "yes no", "don't do it")) {
            assertEquals("Expected no for '$phrase'", "no", PilotRules.parseVoiceConfirm(phrase))
        }
    }

    @Test
    fun stopAlwaysWins() {
        assertEquals("stop", PilotRules.parseVoiceConfirm("stop"))
        assertEquals("stop", PilotRules.parseVoiceConfirm("yes stop"))
        assertEquals("stop", PilotRules.parseVoiceConfirm("ruko"))
        assertEquals("stop", PilotRules.parseVoiceConfirm("रोको"))
        assertEquals("stop", PilotRules.parseVoiceConfirm("રોકો"))
    }

    @Test
    fun checksAllHypothesesInList() {
        assertEquals("yes", PilotRules.parseVoiceConfirmList(listOf("umm", "yes")))
        assertEquals("stop", PilotRules.parseVoiceConfirmList(listOf("yes", "stop")))
        assertEquals("no", PilotRules.parseVoiceConfirmList(listOf("maybe", "hello")))
        assertEquals("no", PilotRules.parseVoiceConfirmList(emptyList()))
    }
}

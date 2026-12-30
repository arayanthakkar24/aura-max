package com.aura.assistant

import com.aura.assistant.automation.Act
import com.aura.assistant.automation.Lessons
import com.aura.assistant.automation.PilotRules
import com.aura.assistant.automation.Spot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PilotRulesAndLessonsTest {
    @Test
    fun blocksFinancialAndPasswordApps() {
        assertTrue(PilotRules.blocked("com.phonepe.app", "PhonePe"))
        assertTrue(PilotRules.blocked("com.google.android.apps.walletnfcrel", "Google Pay"))
        assertTrue(PilotRules.blocked("com.x8bit.bitwarden", "Bitwarden"))
        assertFalse(PilotRules.blocked("com.android.settings", "Settings"))
    }

    @Test
    fun detectsRiskyButtonsAndCards() {
        assertTrue(PilotRules.risky("Send", "send_btn"))
        assertTrue(PilotRules.risky("Delete chat", ""))
        assertFalse(PilotRules.risky("Search", "search_btn"))
        assertFalse(PilotRules.typable("4111 1111 1111 1111"))
        assertTrue(PilotRules.typable("Hello Aura"))
    }

    @Test
    fun parsesCommandsAndMatchesFirstAppHindi() {
        assertEquals("WhatsApp", PilotRules.firstApp("WhatsApp kholo aur message dekho", listOf("WhatsApp", "YouTube")))
        val step = PilotRules.parse("""click "Settings"""")
        assertNotNull(step)
        assertEquals("click", step!!.cmd)
        assertEquals("Settings", step.text)
    }

    @Test
    fun lessonsFindExactSpotAndDedupeTyping() {
        val steps = mutableListOf<Act>()
        Lessons.add(steps, Act("type", "pkg", "Search", "q", "h"))
        Lessons.add(steps, Act("type", "pkg", "Search", "q", "hello"))
        assertEquals(1, steps.size)
        assertEquals("hello", steps[0].text)

        val spots = listOf(
            Spot("pkg", "Wi-Fi", "wifi_row", false),
            Spot("pkg", "Bluetooth", "bt_row", false),
        )
        val (idx, err) = Lessons.find(spots, Act("click", "pkg", "Bluetooth", "bt_row"))
        assertEquals(1, idx)
        assertEquals("", err)
        assertNull(Lessons.find(spots, Act("click", "pkg", "NFC", "nfc_row")).first)
    }
}

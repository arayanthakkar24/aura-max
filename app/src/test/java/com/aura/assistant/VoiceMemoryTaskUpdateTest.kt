package com.aura.assistant

import com.aura.assistant.memory.MemoryCategory
import com.aura.assistant.memory.MemoryEntry
import com.aura.assistant.memory.MemoryScoring
import com.aura.assistant.tasks.AuraTask
import com.aura.assistant.tasks.TaskStateRules
import com.aura.assistant.tasks.TaskStatus
import com.aura.assistant.update.UpdateRules
import com.aura.assistant.voice.VoiceInfo
import com.aura.assistant.voice.VoiceRules
import com.aura.assistant.voice.VoiceState
import com.aura.assistant.voice.VoiceStateMachine
import com.aura.assistant.voice.WakeWordService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceMemoryTaskUpdateTest {
    @Test
    fun voiceStateMachineAndWakeWord() {
        assertEquals(VoiceState.LISTENING, VoiceStateMachine.transition(VoiceState.IDLE, VoiceState.LISTENING))
        assertEquals(VoiceState.INTERRUPTED, VoiceStateMachine.transition(VoiceState.SPEAKING, VoiceState.INTERRUPTED))
        assertEquals(VoiceState.RESUMING, VoiceStateMachine.transition(VoiceState.INTERRUPTED, VoiceState.RESUMING))
        val chunks = VoiceStateMachine.splitForSpeech("Hello! How are you? Hello! How are you?")
        assertEquals(1, chunks.size)
        assertTrue(WakeWordService.matchesWakePhrase("Hey Aura set an alarm"))
        assertFalse(WakeWordService.matchesWakePhrase("set an alarm tomorrow"))
    }

    @Test
    fun voiceRulesPrefersOfflineSameCountry() {
        val voices = listOf(
            VoiceInfo("hi-in-x-hia-network", "hin", "IND", 400, network = true),
            VoiceInfo("hi-in-x-hic-local", "hin", "IND", 400, network = false),
            VoiceInfo("en-us-x-sfg-local", "eng", "USA", 500, network = false),
        )
        assertEquals("hi-in-x-hic-local", VoiceRules.pick(voices, "hin", "IND", male = false)?.name)
    }

    @Test
    fun memoryDedupesAndScoresRelevance() {
        assertTrue(MemoryScoring.isDuplicate("User prefers dark electric blue UI", "user prefers dark electric blue ui!"))
        val now = 1_000_000_000L
        val m1 = MemoryEntry(1, MemoryCategory.PREFERENCE, "User prefers Hinglish replies", 4, now, now)
        val m2 = MemoryEntry(2, MemoryCategory.FACT, "Favorite movie is Interstellar", 2, now, now)
        assertTrue(MemoryScoring.score(m1, "Hinglish", now) > MemoryScoring.score(m2, "Hinglish", now))
    }

    @Test
    fun taskRecoveryMarksRunningAsInterrupted() {
        val running = AuraTask("1", "Research", "Find ideas", TaskStatus.RUNNING)
        val done = AuraTask("2", "Done", "Already finished", TaskStatus.COMPLETED)
        val recovered = TaskStateRules.markInterruptedIfActive(listOf(running, done))
        assertEquals(TaskStatus.INTERRUPTED, recovered[0].status)
        assertEquals(TaskStatus.COMPLETED, recovered[1].status)
        assertTrue(TaskStateRules.shouldRetry(running.copy(status = TaskStatus.FAILED, retryCount = 1, maxRetries = 2)))
        assertFalse(TaskStateRules.shouldRetry(running.copy(status = TaskStatus.FAILED, retryCount = 2, maxRetries = 2)))
    }

    @Test
    fun updateRulesValidatesSemverUrlAndSha() {
        assertTrue(UpdateRules.isNewerSemver("1.0.0", "1.0.1"))
        assertTrue(UpdateRules.isNewerSemver("1.0.9", "1.1.0"))
        assertFalse(UpdateRules.isNewerSemver("1.2.0", "1.2.0"))
        assertTrue(
            UpdateRules.isTrustedDownloadUrl(
                "https://github.com/arayanthakkar24/aura-max/releases/download/v1.0.1/aura-release.apk",
                "arayanthakkar24/aura-max",
            ),
        )
        assertFalse(
            UpdateRules.isTrustedDownloadUrl(
                "https://evil.example/aura.apk",
                "arayanthakkar24/aura-max",
            ),
        )
        assertTrue(UpdateRules.isValidSha256("a".repeat(64)))
        assertFalse(UpdateRules.isValidSha256("not-a-hash"))
    }
}

package com.aura.assistant.voice

/**
 * Real-time voice interaction state machine.
 */
enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    INTERRUPTED,
    RESUMING,
    COMPLETED,
}

object VoiceStateMachine {
    private val VALID_TRANSITIONS: Map<VoiceState, Set<VoiceState>> = mapOf(
        VoiceState.IDLE to setOf(VoiceState.LISTENING, VoiceState.PROCESSING, VoiceState.SPEAKING),
        VoiceState.LISTENING to setOf(VoiceState.PROCESSING, VoiceState.IDLE, VoiceState.INTERRUPTED, VoiceState.COMPLETED),
        VoiceState.PROCESSING to setOf(VoiceState.SPEAKING, VoiceState.COMPLETED, VoiceState.IDLE, VoiceState.INTERRUPTED),
        VoiceState.SPEAKING to setOf(VoiceState.INTERRUPTED, VoiceState.COMPLETED, VoiceState.IDLE, VoiceState.LISTENING),
        VoiceState.INTERRUPTED to setOf(VoiceState.LISTENING, VoiceState.RESUMING, VoiceState.IDLE, VoiceState.COMPLETED),
        VoiceState.RESUMING to setOf(VoiceState.LISTENING, VoiceState.SPEAKING, VoiceState.IDLE, VoiceState.INTERRUPTED),
        VoiceState.COMPLETED to setOf(VoiceState.IDLE, VoiceState.LISTENING, VoiceState.SPEAKING),
    )

    fun canTransition(from: VoiceState, to: VoiceState): Boolean =
        from == to || (VALID_TRANSITIONS[from]?.contains(to) == true)

    fun transition(from: VoiceState, to: VoiceState): VoiceState =
        if (canTransition(from, to)) to else VoiceState.IDLE

    /** Splits a reply into natural spoken chunks without duplicating or clipping sentences. */
    fun splitForSpeech(text: String, maxChunkChars: Int = 220): List<String> {
        val cleaned = text
            .replace(Regex("""```[\s\S]*?```"""), "")
            .replace(Regex("""[*_`#>]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return emptyList()
        val rawSentences = cleaned.split(Regex("""(?<=[.!?।])\s+""")).filter { it.isNotBlank() }
        val chunks = mutableListOf<String>()
        var current = StringBuilder()
        for (sentence in rawSentences) {
            if (current.isNotEmpty() && current.length + 1 + sentence.length > maxChunkChars) {
                chunks.add(current.toString().trim())
                current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        }
        if (current.isNotEmpty()) chunks.add(current.toString().trim())
        return chunks.distinct()
    }
}

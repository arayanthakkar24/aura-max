package com.aura.assistant.voice

/**
 * Adapted from OpenUltron (Apache-2.0) VoiceRules.kt — pure Kotlin so JVM unit tests verify selection.
 */
data class VoiceInfo(
    val name: String,
    val lang: String,
    val country: String,
    val quality: Int,
    val network: Boolean,
    val installed: Boolean = true,
)

object VoiceRules {
    private val MALE = setOf("end", "ene", "gbb", "gbd", "rjs", "iol", "iom", "tpd", "hid", "hie", "ptd")
    private val FEMALE = setOf("ena", "enc", "gba", "gbc", "gbg", "fis", "sfg", "iob", "iog", "tpc", "tpf", "hia", "hic", "cfn", "afs", "pte")

    fun isMale(name: String): Boolean? {
        val n = name.lowercase()
        val speaker = Regex("-x-([a-z]{3})").find(n)?.groupValues?.get(1)
        return when {
            speaker in MALE -> true
            speaker in FEMALE -> false
            Regex("female|smtf\\d").containsMatchIn(n) -> false
            Regex("male|smtm\\d").containsMatchIn(n) -> true
            else -> null
        }
    }

    /** Picks best matching voice: same country first, then offline, then highest quality. */
    fun pick(voices: List<VoiceInfo>, lang: String, country: String, male: Boolean): VoiceInfo? =
        voices.filter { it.lang == lang && isMale(it.name) == male && (it.installed || it.network) }
            .sortedBy { it.name }
            .maxWithOrNull(compareBy({ it.country == country }, { !it.network }, { it.quality }))
}

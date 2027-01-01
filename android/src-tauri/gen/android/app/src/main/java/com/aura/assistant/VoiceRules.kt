package com.aura.assistant

/** One voice of the phone's text-to-speech, without Android types, so a plain test can check the choice. */
data class VoiceInfo(val name: String, val lang: String, val country: String, val quality: Int, val network: Boolean, val installed: Boolean = true)

/** Which voice speaks. Android doesn't say whether a voice is male, so its name has to tell. */
object VoiceRules {
    // Google's voices are named like "en-in-x-end-local"; the three letters are the speaker.
    private val MALE = setOf(
        "end", "ene", "gbb", "gbd", "rjs", "iol", "iom", "tpd", "hid", "hie", "ptd", "ahp", "hif", "guj",
    )
    private val FEMALE = setOf(
        "ena", "enc", "gba", "gbc", "gbg", "fis", "sfg", "iob", "iog", "tpc", "tpf",
        "hia", "hic", "cfn", "afs", "pte", "ahb", "ahh", "gub", "guc", "guf",
    )

    /** true = male, false = female, null = the name doesn't say. */
    fun isMale(name: String): Boolean? {
        val n = name.lowercase()
        val who = Regex("-x-([a-z]{3})").find(n)?.groupValues?.get(1)
        return when {
            who in MALE -> true
            who in FEMALE -> false
            Regex("female|woman|smtf\\d|_f\\d").containsMatchIn(n) -> false // Samsung: en-IN-SMTf00
            Regex("\\bmale\\b|smtm\\d|_m\\d").containsMatchIn(n) -> true
            else -> null
        }
    }

    /**
     * The best voice of that language and sex: installed offline first (no stutter/lag),
     * then same country, then highest synthesis quality.
     */
    fun pick(voices: List<VoiceInfo>, lang: String, country: String, male: Boolean): VoiceInfo? {
        val eligible = voices.filter { it.lang == lang && (it.installed || it.network) }
        val sameSex = eligible.filter { isMale(it.name) == male }
        val pool = if (sameSex.isNotEmpty()) sameSex else eligible
        return pool
            .sortedBy { it.name }
            .maxWithOrNull(compareBy({ it.country == country }, { it.installed && !it.network }, { !it.network }, { it.quality }))
    }

    /**
     * Only apply a subtle pitch shift when we POSITIVELY know the selected voice has the
     * opposite gender. Never distort pitch when gender is unknown (was 0.75f/1.2f, causing
     * robotic/warped audio on Google & Samsung voices).
     */
    fun naturalPitch(selectedVoiceSex: Boolean?, wantedMale: Boolean): Float = when {
        selectedVoiceSex == null || selectedVoiceSex == wantedMale -> 1.0f
        wantedMale -> 0.90f
        else -> 1.08f
    }
}

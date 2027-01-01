package com.aura.assistant

/**
 * Spoken Number Normalizer & Voice Numbers Parser (D3).
 * Adapted from DeepX Jarvis by Dipeshkrydv (SpokenNumberNormalizer.kt & VoiceNumbers.kt),
 * extended with Gujarati number words and commands alongside English and Hindi.
 */
object VoiceNumbers {
    sealed class Command {
        data object Show : Command()
        data class Tap(val number: Int) : Command()
    }

    private val SHOW_PHRASES = setOf(
        "show numbers", "number buttons", "number screen", "show badges",
        "numbers dikhao", "number dikhao", "नंबर दिखाओ", "नम्बर दिखाओ",
        "number batavo", "numbers batavo", "નંબર બતાવો", "નંબરો બતાવો",
    )

    private val PREFIX = Regex("""(?:click|tap|press|select|dabao|click on|tap on) (?:on )?(?:number|badge|no\.?) (\S+)""", RegexOption.IGNORE_CASE)
    private val SUFFIX = Regex("""(?:number|नंबर|नम्बर|નંબર) (\S+)(?: (?:pe|par|पर|पे|પર))?(?: (?:click|क्लिक|ક્લિક|tap|टैप|ટેપ|dabao|दबाओ|દબાવો))?(?: (?:karo|kar do|करो|कर दो|કરો))?""", RegexOption.IGNORE_CASE)

    private val SMALL_WORDS = buildMap<String, Int> {
        fun addSeries(start: Int, text: String) = text.split(" ").forEachIndexed { i, w -> put(w, start + i) }
        addSeries(0, "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen")
        addSeries(0, "shunya ek do teen char paanch chhe saat aath nau das gyarah barah terah chaudah pandrah solah satrah atharah unnis bees")
        addSeries(0, "शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस")
        addSeries(0, "શૂન્ય એક બે ત્રણ ચાર પાંચ છ સાત આઠ નવ દસ અગિયાર બાર તેર ચૌદ પંદર સોળ સત્તર અઢાર ઓગણીસ વીસ")
        putAll(mapOf("oh" to 0, "o" to 0, "tin" to 3, "chaar" to 4, "panch" to 5, "पांच" to 5, "chha" to 6, "sat" to 7, "ath" to 8, "be" to 2, "tran" to 3, "chh" to 6, "nav" to 9))
    }

    private val TENS = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun parseNumberToken(raw: String): Int? {
        val clean = normalizeDigits(raw.trim().lowercase())
        if (clean.all(Char::isDigit) && clean.isNotEmpty()) return clean.toIntOrNull()
        return SMALL_WORDS[clean]
    }

    /** Converts Devanagari (०..९) and Gujarati (૦..૯) digits to ASCII 0..9. */
    fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                in '\u0966'..'\u096F' -> append(('0'.code + (ch.code - 0x0966)).toChar())
                in '\u0AE6'..'\u0AEF' -> append(('0'.code + (ch.code - 0x0AE6)).toChar())
                else -> append(ch)
            }
        }
    }

    fun parse(rawInput: String): Command? {
        val s = normalizeDigits(rawInput.lowercase().replace(Regex("""[,।!?.]+"""), " ").replace(Regex("""\s+"""), " ").trim())
        if (s in SHOW_PHRASES) return Command.Show
        val token = (PREFIX.matchEntire(s) ?: SUFFIX.matchEntire(s))?.groupValues?.get(1) ?: return null
        val n = parseNumberToken(token) ?: return null
        return if (n in 1..48) Command.Tap(n) else null
    }

    /** Extracts a phone number from spoken EN/HI/GU words (for safe Dialer intents). */
    fun extractPhoneDigits(rawInput: String): String {
        val normalized = normalizeDigits(rawInput.lowercase()).replace("+", " + ").trim()
        val tokens = normalized.split(Regex("""[\s,().-]+""")).filter { it.isNotBlank() }
        val out = StringBuilder()
        var i = 0
        while (i < tokens.size) {
            val token = tokens[i++]
            if (token in listOf("+", "plus", "प्लस", "પ્લસ") && out.isEmpty()) { out.append('+'); continue }
            val mult = when (token) { "double", "डबल", "ડબલ" -> 2; "triple", "ट्रिपल", "ટ્રિપલ" -> 3; else -> 1 }
            val word = if (mult == 1) token else tokens.getOrNull(i++) ?: return ""
            val ten = TENS.indexOf(word)
            val digits = when {
                ten >= 0 -> {
                    val unit = tokens.getOrNull(i)?.let(SMALL_WORDS::get)?.takeIf { it in 1..9 }
                    if (unit != null) i++
                    ((ten + 2) * 10 + (unit ?: 0)).toString()
                }
                word.all(Char::isDigit) -> word
                else -> SMALL_WORDS[word]?.toString() ?: return ""
            }
            if (mult > 1 && digits.length != 1) return ""
            repeat(mult) { out.append(digits) }
        }
        return out.toString().takeIf { it.count(Char::isDigit) in 1..15 }.orEmpty()
    }
}

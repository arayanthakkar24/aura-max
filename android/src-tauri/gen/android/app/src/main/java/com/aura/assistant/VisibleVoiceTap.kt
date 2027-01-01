package com.aura.assistant

import kotlin.math.abs
import kotlin.math.min

/**
 * Universal zero-hardcoding named voice-tap matcher (D2).
 * Adapted from DeepX Jarvis by Dipeshkrydv (VisibleVoiceTap.kt).
 *
 * Matching cascade:
 * 1. Exact normalized / role-stripped match
 * 2. Word-boundary & space-collapsed containment
 * 3. Devanagari spelled letters
 * 4. Cross-script consonant skeleton (EN / HI / GU / Hinglish / Gujlish)
 * 5. Bounded Damerau-Levenshtein typo tolerance
 *
 * Strict tie rejection: if multiple controls share the top score, returns all tied
 * indices so Pilot asks "show numbers" instead of guessing wrong!
 */
object VisibleVoiceTap {
    private val ROLE = Regex(""" (?:channel|चैनल|ચેનલ|chat|चैट|ચેટ|group|ग्रुप|ગ્રુપ|option|ऑप्शन|button|बटन|બટન|icon|आइकन|tab|टैब|ટેબ)$""")
    private val SEPARATORS = Regex("""[^\p{L}\p{M}\p{N}]+""")
    private val HINDI_ALPHABET = "ए बी सी डी ई एफ जी एच आई जे के एल एम एन ओ पी क्यू आर एस टी यू वी डब्ल्यू एक्स वाई जेड"
        .split(" ").mapIndexed { i, w -> w to ('a' + i) }.sortedByDescending { it.first.length }

    private fun spelledLetters(text: String): String? {
        var rest = text.replace(" ", "")
        if (rest.firstOrNull()?.let { it in '\u0900'..'\u097F' } != true) return null
        val out = StringBuilder()
        while (rest.isNotEmpty() && out.length < 8) {
            val pair = HINDI_ALPHABET.firstOrNull { rest.startsWith(it.first) } ?: return null
            out.append(pair.second)
            rest = rest.drop(pair.first.length)
        }
        return out.toString().takeIf { rest.isEmpty() && it.length >= 2 }
    }

    private fun key(s: String): String {
        val clean = s.lowercase().replace(SEPARATORS, " ").trim()
        spelledLetters(clean)?.let { return it }
        val parts = clean.split(' ')
        return if (parts.size in 2..8 && parts.all { it.length == 1 && it[0] in 'a'..'z' }) parts.joinToString("") else clean
    }

    private fun damerauLevenshtein(a: String, b: String, limit: Int): Int {
        if (a == b) return 0
        val m = a.length; val n = b.length
        if (abs(m - n) > limit) return limit + 1
        val d = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) d[i][0] = i
        for (j in 0..n) d[0][j] = j
        for (i in 1..m) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = min(v, d[i - 2][j - 2] + 1)
                }
                d[i][j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > limit) return limit + 1
        }
        return d[m][n]
    }

    private fun fuzzyTokenMatch(query: String, title: String): Boolean {
        if (query.length < 4) return false
        val maxDist = if (query.length >= 7) 2 else 1
        val qNoSpace = query.replace(" ", "")
        if (title.split(' ').filter { it.length >= 3 }.any { w ->
                (query.length > 5 || w.first() == qNoSpace.first()) && damerauLevenshtein(qNoSpace, w, maxDist) <= maxDist
            }) return true
        val tNoSpace = title.replace(" ", "")
        return tNoSpace.length <= qNoSpace.length + 2 &&
            (query.length > 5 || tNoSpace.firstOrNull() == qNoSpace.firstOrNull()) &&
            damerauLevenshtein(qNoSpace, tNoSpace, maxDist) <= maxDist
    }

    /** Relevance score (higher = stronger match, 0 = no match). */
    fun rank(title: String, name: String, allowFuzzyRow: Boolean = true): Int {
        val wanted = key(name)
        val wantedStripped = wanted.replace(ROLE, "").trim()
        val value = key(title)
        val valueStripped = value.replace(ROLE, "").trim()
        if (wantedStripped.isEmpty() || valueStripped.isEmpty()) return 0

        if (value == wanted) return 100
        if (valueStripped == wantedStripped || value.replace(ROLE, "") == wanted) return 92
        if (allowFuzzyRow && wantedStripped.length >= 3 && valueStripped.split(' ').size <= 7 && " $wantedStripped " in " $valueStripped ") return 85

        val wCompact = wantedStripped.replace(" ", "")
        val vCompact = valueStripped.replace(" ", "")
        if (wCompact.length >= 4 && vCompact == wCompact) return 82
        if (allowFuzzyRow && wCompact.length >= 4 && valueStripped.split(' ').size <= 5 && vCompact.contains(wCompact)) return 79

        val qSkel = CrossScriptMatcher.toConsonantSkeleton(wantedStripped)
        if (qSkel.length >= 3) {
            val vSkel = CrossScriptMatcher.toConsonantSkeleton(valueStripped)
            if (vSkel == qSkel) return 76
            if (allowFuzzyRow && valueStripped.split(' ').size <= 7) {
                val wordSkels = valueStripped.split(' ').filter { it.isNotEmpty() }.map { CrossScriptMatcher.toConsonantSkeleton(it) }
                if (qSkel in wordSkels) return 74
                if (qSkel.length >= 4 && vSkel.length >= 4 && qSkel.first() == vSkel.first() &&
                    damerauLevenshtein(qSkel, vSkel, 1) <= 1
                ) return 73
            }
        }

        val qIndic = wantedStripped.any { it in '\u0900'..'\u097F' || it in '\u0A80'..'\u0AFF' }
        val vIndic = valueStripped.any { it in '\u0900'..'\u097F' || it in '\u0A80'..'\u0AFF' }
        if (allowFuzzyRow && qIndic != vIndic && wantedStripped.length >= 3) {
            val cs = CrossScriptMatcher.scoreCrossScriptMatch(wantedStripped, valueStripped)
            if (cs >= 0.88f) return 70 + (cs * 8f).toInt()
        }

        if (allowFuzzyRow && valueStripped.split(' ').size <= 6 && fuzzyTokenMatch(wantedStripped, valueStripped)) return 68
        return 0
    }

    /** Returns all indices tied at the highest rank (empty = none found, size > 1 = ambiguous!). */
    fun bestIndices(labels: List<String>, name: String, extraAdjust: ((Int, String) -> Int)? = null): List<Int> {
        val scored = labels.mapIndexedNotNull { idx, label ->
            val base = rank(label, name)
            val adj = extraAdjust?.invoke(idx, label) ?: 0
            val total = if (base > 0) base + adj else if (adj > 0) adj else 0
            if (total <= 0) null else idx to total
        }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second == best }.map { it.first }
    }
}

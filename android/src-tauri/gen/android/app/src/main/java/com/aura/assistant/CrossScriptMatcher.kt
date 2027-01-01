package com.aura.assistant

import android.graphics.Rect
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Cross-Script Phonetic Consonant-Skeleton Matcher + Normalized Coordinate Mapper (D2).
 * Adapted from DeepX Jarvis by Dipeshkrydv (CrossScriptMatcher.kt), extended with
 * Gujarati script folding (\u0A80-\u0AFF) alongside Devanagari (\u0900-\u097F) and Latin.
 */
object CrossScriptMatcher {
    const val NORM_GRID_MAX = 1000

    private val FILLER_STOPWORDS = setOf(
        "the", "a", "an", "to", "in", "on", "at", "for", "of", "please", "pls",
        "open", "click", "tap", "press", "button", "icon", "tab",
        "wala", "wali", "wale", "ka", "ki", "ke", "ko", "me", "mein", "par", "pe", "se",
        "karo", "kijiye", "dabao", "kholo", "जाओ", "पर", "को", "का", "की", "के", "में",
        "वाला", "वाली", "वाले", "પર", "ને", "નો", "ની", "નું", "માં", "વાળું", "કરો", "ખોલો",
    )

    private val UI_SYNONYM_GROUPS: List<Set<String>> = listOf(
        setOf("reel", "reels", "clip", "clips", "shorts", "short", "रील", "रील्स", "રીલ", "રીલ્સ"),
        setOf("search", "explore", "find", "खोजें", "खोज", "શોધો"),
        setOf("home", "feed", "होम", "હોમ"),
        setOf("profile", "account", "you", "प्रोफ़ाइल", "પ્રોફાઇલ"),
        setOf("message", "messages", "direct", "inbox", "dm", "chat", "messenger", "मैसेज", "મૅસેજ", "મેસેજ"),
        setOf("settings", "setting", "सेटिंग्स", "सेटिंग", "સેટિંગ્સ", "સેટિંગ"),
        setOf("like", "heart", "love"),
        setOf("comment", "comments", "reply"),
        setOf("share", "forward"),
        setOf("ok", "okay", "confirm", "got it", "accept", "ठीक है", "બરાબર"),
    )

    private val NEGATION_PREFIX_RX = Regex("^(?:don't|dont|do not|never|mat|nahi|nahin|नहीं|मत|નહીં|ના)\\b")
    private val LEADING_UI_VERB_RX = Regex("^(?:(?:the|this|that|my|click|tap|press|open|hit|select|go\\s+to)(?:\\s+on)?\\s+)+")
    private val TRAILING_UI_NOUN_RX = Regex("(?:\\s+(?:button|btn|icon|tab|option|menu|bar|page|screen))+$")
    private val TOKEN_SPLIT_RX = Regex("[^a-z0-9\\u0900-\\u097f\\u0a80-\\u0aff]+")

    data class BoundsCandidate(val id: String, val label: String, val rect: Rect, val clickable: Boolean = true)

    fun norm1000ToPixelX(normX: Int, screenWidthPx: Int): Float {
        val safeW = screenWidthPx.coerceAtLeast(1)
        return ((normX.coerceIn(0, NORM_GRID_MAX) + 0.5f) * safeW / NORM_GRID_MAX.toFloat()).coerceIn(0f, (safeW - 1).toFloat())
    }

    fun norm1000ToPixelY(normY: Int, screenHeightPx: Int): Float {
        val safeH = screenHeightPx.coerceAtLeast(1)
        return ((normY.coerceIn(0, NORM_GRID_MAX) + 0.5f) * safeH / NORM_GRID_MAX.toFloat()).coerceIn(0f, (safeH - 1).toFloat())
    }

    fun computeIoU(a: Rect, b: Rect): Float {
        val iw = min(a.right, b.right) - max(a.left, b.left)
        val ih = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (iw <= 0 || ih <= 0) return 0f
        val inter = iw.toFloat() * ih.toFloat()
        val union = max(1, a.width()).toFloat() * max(1, a.height()) + max(1, b.width()).toFloat() * max(1, b.height()) - inter
        return if (union <= 0f) 0f else (inter / union).coerceIn(0f, 1f)
    }

    fun snapRectToBestCandidate(predictedRect: Rect, candidates: List<BoundsCandidate>, minIou: Float = 0.28f, marginPx: Int = 18): BoundsCandidate? {
        var best: BoundsCandidate? = null
        var bestIou = 0f
        var bestArea = Int.MAX_VALUE
        for (c in candidates) {
            if (c.rect.width() < 4 || c.rect.height() < 4) continue
            val iou = computeIoU(predictedRect, c.rect)
            val area = c.rect.width() * c.rect.height()
            if (iou >= minIou && (iou > bestIou + 0.05f || (iou >= bestIou - 0.05f && area < bestArea))) {
                bestIou = iou; bestArea = area; best = c
            }
        }
        if (best != null) return best
        val cx = predictedRect.centerX()
        val cy = predictedRect.centerY()
        var smallest = Int.MAX_VALUE
        for (c in candidates) {
            val r = c.rect
            if (r.width() < 4 || r.height() < 4) continue
            if (cx in (r.left - marginPx)..(r.right + marginPx) && cy in (r.top - marginPx)..(r.bottom + marginPx)) {
                val eff = if (c.clickable) r.width() * r.height() else r.width() * r.height() * 2
                if (eff < smallest) { smallest = eff; best = c }
            }
        }
        return best
    }

    /** Folds Devanagari, Gujarati, and Latin/Hinglish/Gujlish text to a phonetic consonant skeleton. */
    fun toConsonantSkeleton(input: String): String {
        if (input.isBlank()) return ""
        val folded = foldIndicAndLatin(input)
        if (folded.isEmpty()) return ""
        val out = StringBuilder(folded.length)
        var i = 0
        val n = folded.length
        while (i < n) {
            val c = folded[i]
            val prev = if (i > 0) folded[i - 1] else '\u0000'
            val next = if (i + 1 < n) folded[i + 1] else '\u0000'
            val next2 = if (i + 2 < n) folded[i + 2] else '\u0000'
            val mapped: Char? = when {
                c == 'd' && next == 'g' && next2 == 'e' -> { i += 2; 'j' }
                c == 'g' && next == 'e' && (i + 2 == n || next2 == 's') && prev in "aeiou" -> { i++; 'j' }
                c == 'p' && next == 'h' -> { i++; 'f' }
                c == 'b' && next == 'h' -> { i++; 'b' }
                c == 't' && next == 'h' -> { i++; 't' }
                c == 'd' && next == 'h' -> { i++; 'd' }
                c == 'k' && next == 'h' -> { i++; 'k' }
                c == 'g' && next == 'h' -> { i++; 'g' }
                c == 'j' && next == 'h' -> { i++; 'j' }
                c == 'c' && next == 'h' -> { i++; 'c' }
                c == 's' && next == 'h' -> { i++; 's' }
                c == 'c' && next == 'k' -> { i++; 'k' }
                c == 'q' && next == 'u' -> { i++; 'k' }
                c == 'c' && (next == 'e' || next == 'i' || next == 'y') -> 's'
                c in "aeiou" -> null
                c == 'y' -> if (out.isEmpty() || next in "aeiou") 'y' else null
                c == 'h' -> if (out.isEmpty()) 'h' else null
                c == 'w' -> 'v'
                c == 'z' -> 'j'
                c == 'c' || c == 'q' -> 'k'
                c in 'a'..'z' || c in '0'..'9' -> c
                else -> null
            }
            if (mapped != null && (out.isEmpty() || out[out.length - 1] != mapped)) out.append(mapped)
            i++
        }
        return out.toString()
    }

    private fun foldIndicAndLatin(src: String): String {
        val sb = StringBuilder(src.length * 2)
        for (ch in src) {
            val code = ch.code
            when {
                ch in 'A'..'Z' -> sb.append(ch + 32)
                ch in 'a'..'z' || ch in '0'..'9' -> sb.append(ch)
                ch == 'x' || ch == 'X' -> sb.append("ks")
                // Normalize Gujarati (0x0A80..0x0AFF) onto identical Devanagari offsets (0x0900..0x097F)
                code in 0x0A80..0x0AFF -> appendDevanagari((code - 0x0180).toChar(), sb)
                code in 0x0900..0x097F -> appendDevanagari(ch, sb)
            }
        }
        return sb.toString()
    }

    private fun appendDevanagari(ch: Char, sb: StringBuilder) {
        when (ch) {
            '\u0905', '\u0906', '\u0907', '\u0908', '\u0909', '\u090A',
            '\u090F', '\u0910', '\u0913', '\u0914' -> sb.append('a')
            '\u090B' -> sb.append('r')
            '\u0901', '\u0902' -> sb.append('n')
            '\u0915', '\u0916', '\u0958', '\u0959' -> sb.append('k')
            '\u0917', '\u0918', '\u095A' -> sb.append('g')
            '\u0919', '\u091E', '\u0923', '\u0928', '\u0929' -> sb.append('n')
            '\u091A', '\u091B' -> sb.append("ch")
            '\u091C', '\u091D', '\u095B' -> sb.append('j')
            '\u091F', '\u0920', '\u0924', '\u0925' -> sb.append('t')
            '\u0921', '\u0922', '\u0926', '\u0927', '\u095C', '\u095D' -> sb.append('d')
            '\u092A' -> sb.append('p')
            '\u092B', '\u095E' -> sb.append('f')
            '\u092C', '\u092D' -> sb.append('b')
            '\u092E' -> sb.append('m')
            '\u092F', '\u095F' -> sb.append('y')
            '\u0930', '\u0931' -> sb.append('r')
            '\u0932', '\u0933', '\u0934' -> sb.append('l')
            '\u0935' -> sb.append('v')
            '\u0936', '\u0937', '\u0938' -> sb.append('s')
            '\u0939' -> sb.append('h')
            in '\u0966'..'\u096F' -> sb.append(('0'.code + (ch.code - 0x0966)).toChar())
            else -> Unit // skip vowel matras & halants
        }
    }

    private fun stemSingle(token: String): String =
        if (token.length > 3 && token.endsWith("s") && !token.endsWith("ss") &&
            token != "news" && token != "this" && token != "plus"
        ) token.dropLast(1) else token

    private fun stripNoise(raw: String): String =
        stemSingle(raw.trim().lowercase(Locale.US).replace(LEADING_UI_VERB_RX, "").replace(TRAILING_UI_NOUN_RX, "").trim())

    fun scoreCrossScriptMatch(query: String, candidateLabel: String): Float {
        val qTrim = query.trim()
        val cTrim = candidateLabel.trim()
        if (qTrim.isEmpty() || cTrim.isEmpty()) return 0f
        if (cTrim.equals(qTrim, ignoreCase = true)) return 1.0f
        if (cTrim.contains(qTrim, ignoreCase = true)) return 0.94f

        val qLow = qTrim.lowercase(Locale.US)
        val cLow = cTrim.lowercase(Locale.US)
        if (NEGATION_PREFIX_RX.containsMatchIn(qLow)) return 0f

        val qClean = stripNoise(qLow)
        val cClean = stripNoise(cLow)
        if (qClean.isNotEmpty() && cClean.isNotEmpty()) {
            if (qClean == cClean) return 0.97f
            if (qClean.length >= 3 && cClean.contains(qClean)) return 0.93f
            if (cClean.length >= 3 && qClean.contains(cClean) && qClean.split(' ').size <= 3) return 0.93f
            val cTokens = cLow.split(TOKEN_SPLIT_RX).filter { it.isNotEmpty() }
            for (group in UI_SYNONYM_GROUPS) {
                if ((qClean in group || qLow in group) && (cClean in group || cLow in group || cTokens.any { it in group || stemSingle(it) in group })) {
                    return 0.94f
                }
            }
        }

        val qWhole = toConsonantSkeleton(qTrim)
        val cWhole = toConsonantSkeleton(cTrim)
        if (qWhole.isNotEmpty() && qWhole == cWhole) return 0.96f
        if (qWhole.length >= 3 && cWhole.contains(qWhole)) return 0.88f

        val qTokens = contentSkeletons(qTrim)
        val cTokens = contentSkeletons(cTrim)
        if (qTokens.isEmpty() || cTokens.isEmpty()) return 0f

        var sum = 0f
        var exact = 0
        for (qt in qTokens) {
            var best = 0f
            for (ct in cTokens) best = max(best, compareSkeletons(qt, ct))
            if (best >= 0.95f) exact++
            sum += best
        }
        val avg = sum / qTokens.size.toFloat()
        return if (exact > 0) max(avg, 0.84f).coerceAtMost(0.95f) else avg
    }

    private fun contentSkeletons(text: String): List<String> {
        val out = text.split(' ', '\t', '\n', ',', '.', ':', ';', '-', '_', '/', '|', '(', ')')
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it !in FILLER_STOPWORDS }
            .map { toConsonantSkeleton(it) }
            .filter { it.isNotEmpty() }
        return out.ifEmpty { listOfNotNull(toConsonantSkeleton(text).takeIf { it.isNotEmpty() }) }
    }

    private fun compareSkeletons(q: String, c: String): Float {
        if (q == c) return 1.0f
        if (q.length >= 3 && (c.startsWith(q) || q.startsWith(c))) return 0.87f
        if (q.length >= 4 && c.contains(q)) return 0.83f
        val maxLen = max(q.length, c.length)
        if (maxLen < 3) return 0f
        val d = boundedLevenshtein(q, c, 2)
        val allowed = if (maxLen <= 5) 1 else 2
        return if (d > allowed) 0f else (1f - d.toFloat() / maxLen.toFloat()).coerceIn(0f, 0.85f)
    }

    private fun boundedLevenshtein(a: String, b: String, maxDist: Int): Int {
        val n = a.length; val m = b.length
        if (abs(n - m) > maxDist) return maxDist + 1
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            var rowMin = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                val v = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                curr[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > maxDist) return maxDist + 1
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[m]
    }
}

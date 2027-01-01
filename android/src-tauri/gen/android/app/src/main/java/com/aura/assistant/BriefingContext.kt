package com.aura.assistant

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Live Temporal Context, Headlines & Shared-Text Summary Helper (D18).
 * Adapted from DeepX Jarvis by Dipeshkrydv (LiveTemporalContext.kt, LiveHeadlines.kt, SharedTextSummary.kt).
 */
object BriefingContext {
    fun snapshot(): String {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val dateStr = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH))
        val timeStr = now.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH))
        val phase = when (now.hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Night"
        }
        val day = now.toLocalDate()
        val kind = if (day.dayOfWeek.value >= 6) "Weekend" else "Weekday"
        return "$dateStr · $timeStr ($phase, $kind) · Today ${day} · Tomorrow ${day.plusDays(1)}"
    }

    /** On-demand HTTPS headline fetch (Google News India RSS; zero telemetry or background polling). */
    fun fetchHeadlines(maxItems: Int = 5): JSONArray {
        val out = JSONArray()
        var conn: HttpURLConnection? = null
        runCatching {
            conn = (URL("https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            if (conn!!.responseCode != 200) return out
            conn!!.inputStream.use { stream ->
                val parser = XmlPullParserFactory.newInstance().newPullParser()
                parser.setInput(stream, "UTF-8")
                var insideItem = false
                var evt = parser.eventType
                while (evt != XmlPullParser.END_DOCUMENT && out.length() < maxItems.coerceIn(1, 10)) {
                    when (evt) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "item") insideItem = true
                            else if (insideItem && parser.name == "title") {
                                val title = parser.nextText().trim()
                                if (title.isNotEmpty()) out.put(SafetyGuard.redactSecrets(title))
                            }
                        }
                        XmlPullParser.END_TAG -> if (parser.name == "item") insideItem = false
                    }
                    evt = parser.next()
                }
            }
        }
        conn?.disconnect()
        return out
    }

    /** Quick local extractive summary for shared text (works completely offline). */
    fun summarizeText(raw: String, maxSentences: Int = 3): String {
        val safe = SafetyGuard.redactSecrets(raw.trim())
        if (safe.isEmpty()) return "Nothing to summarize."
        val sentences = safe.split(Regex("""(?<=[.!?।॥])\s+""")).filter { it.isNotBlank() }
        return sentences.take(maxSentences.coerceIn(1, 5)).joinToString(" ").take(420)
    }

    fun todayIso(): String = LocalDate.now(ZoneId.systemDefault()).toString()
}

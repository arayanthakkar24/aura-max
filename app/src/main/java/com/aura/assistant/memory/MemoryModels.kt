package com.aura.assistant.memory

enum class MemoryCategory(val id: String, val label: String) {
    SHORT_TERM("short_term", "Recent Context"),
    PREFERENCE("preference", "Preference"),
    FACT("fact", "Long-Term Fact"),
    CORRECTION("correction", "Learning / Correction"),
}

data class MemoryEntry(
    val id: Long = 0,
    val category: MemoryCategory,
    val content: String,
    val importance: Int = 3, // 1..5
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Pure Kotlin relevance scoring, deduplication, and summarization helper.
 * Note: Local memory injects user-editable context into prompts — it does NOT retrain the base LLM.
 */
object MemoryScoring {
    fun normalize(text: String): String =
        text.lowercase().replace(Regex("""[^\p{L}\p{N}\s]"""), " ").replace(Regex("""\s+"""), " ").trim()

    fun isDuplicate(existing: String, candidate: String): Boolean {
        val a = normalize(existing)
        val b = normalize(candidate)
        if (a == b) return true
        val ta = a.split(" ").filter { it.length > 2 }.toSet()
        val tb = b.split(" ").filter { it.length > 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val overlap = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        return (overlap / union) >= 0.85
    }

    fun score(entry: MemoryEntry, query: String, nowMs: Long = System.currentTimeMillis()): Double {
        val qTokens = normalize(query).split(" ").filter { it.length > 1 }.toSet()
        val eTokens = normalize(entry.content).split(" ").filter { it.length > 1 }.toSet()
        val overlap = if (qTokens.isEmpty()) 0.0 else qTokens.intersect(eTokens).size.toDouble() / qTokens.size
        val ageDays = ((nowMs - entry.updatedAtMs).coerceAtLeast(0L)) / 86_400_000.0
        val recency = 1.0 / (1.0 + ageDays / 14.0)
        val categoryBoost = when (entry.category) {
            MemoryCategory.CORRECTION -> 0.35
            MemoryCategory.PREFERENCE -> 0.25
            MemoryCategory.FACT -> 0.15
            MemoryCategory.SHORT_TERM -> 0.05
        }
        return overlap * 2.5 + (entry.importance / 5.0) * 1.0 + recency * 0.5 + categoryBoost
    }

    fun buildContextSummary(entries: List<MemoryEntry>, maxChars: Int = 1800): String {
        val out = StringBuilder()
        for (entry in entries) {
            val line = "- [${entry.category.label}] ${entry.content.trim()}\n"
            if (out.length + line.length > maxChars) break
            out.append(line)
        }
        return out.toString().trim()
    }
}

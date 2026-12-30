package com.aura.assistant.memory

import com.aura.assistant.core.AuraPreferences

/**
 * High-level memory orchestrator respecting the user's enable/disable toggle.
 */
class MemoryManager(
    private val db: MemoryDatabase,
    private val prefs: AuraPreferences,
) {
    fun remember(category: MemoryCategory, content: String, importance: Int = 3): MemoryEntry? {
        if (!prefs.memoryEnabled) return null
        return db.insert(category, content, importance)
    }

    fun relevantContextFor(query: String, limit: Int = 8): String {
        if (!prefs.memoryEnabled) return ""
        val candidates = if (query.isBlank()) db.list(limit = limit) else db.search(query, limit = 30)
        val combined = (candidates + db.list(MemoryCategory.CORRECTION, limit = 5) + db.list(MemoryCategory.PREFERENCE, limit = 5))
            .distinctBy { it.id }
            .sortedByDescending { MemoryScoring.score(it, query) }
            .take(limit)
        return MemoryScoring.buildContextSummary(combined)
    }

    fun listAll(category: MemoryCategory? = null): List<MemoryEntry> = db.list(category = category)
    fun search(query: String): List<MemoryEntry> = db.search(query)
    fun update(id: Long, content: String, importance: Int? = null): Boolean = db.update(id, content, importance)
    fun delete(id: Long): Boolean = db.delete(id)
    fun clearAll() = db.clearAll()
    fun exportJson(): String = db.exportJson()
}

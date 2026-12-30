package com.aura.assistant.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.aura.assistant.core.SecretRedactor
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local SQLite + FTS4 database for Aura's persistent memory.
 * Uses FTS4 (universally available across Android API 26–36 builds) for fast keyword search.
 */
class MemoryDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE memories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                content TEXT NOT NULL,
                importance INTEGER NOT NULL DEFAULT 3,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE VIRTUAL TABLE memories_fts USING fts4(
                content,
                content='memories'
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_memories_category ON memories(category)")
        db.execSQL("CREATE INDEX idx_memories_updated ON memories(updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations go here; never drop user memories silently.
    }

    @Synchronized
    fun insert(category: MemoryCategory, rawContent: String, importance: Int = 3): MemoryEntry? {
        val clean = SecretRedactor.redact(rawContent.trim()).take(1000)
        if (clean.isBlank()) return null

        // Deduplicate against recent memories in same category
        val existing = list(category = category, limit = 100)
        existing.firstOrNull { MemoryScoring.isDuplicate(it.content, clean) }?.let { dup ->
            val bumped = (dup.importance + 1).coerceAtMost(5)
            update(dup.id, clean, bumped)
            return dup.copy(content = clean, importance = bumped, updatedAtMs = System.currentTimeMillis())
        }

        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("category", category.id)
            put("content", clean)
            put("importance", importance.coerceIn(1, 5))
            put("created_at", now)
            put("updated_at", now)
        }
        val db = writableDatabase
        val id = db.insert("memories", null, values)
        if (id <= 0) return null
        db.execSQL("INSERT INTO memories_fts(docid, content) VALUES (?, ?)", arrayOf<Any>(id, clean))
        return MemoryEntry(id, category, clean, importance.coerceIn(1, 5), now, now)
    }

    @Synchronized
    fun update(id: Long, rawContent: String, importance: Int? = null): Boolean {
        val clean = SecretRedactor.redact(rawContent.trim()).take(1000)
        if (clean.isBlank()) return false
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("content", clean)
            put("updated_at", now)
            if (importance != null) put("importance", importance.coerceIn(1, 5))
        }
        val db = writableDatabase
        val updated = db.update("memories", values, "id = ?", arrayOf(id.toString()))
        if (updated > 0) {
            db.execSQL("DELETE FROM memories_fts WHERE docid = ?", arrayOf(id))
            db.execSQL("INSERT INTO memories_fts(docid, content) VALUES (?, ?)", arrayOf<Any>(id, clean))
        }
        return updated > 0
    }

    @Synchronized
    fun delete(id: Long): Boolean {
        val db = writableDatabase
        val deleted = db.delete("memories", "id = ?", arrayOf(id.toString()))
        if (deleted > 0) {
            db.execSQL("DELETE FROM memories_fts WHERE docid = ?", arrayOf(id))
        }
        return deleted > 0
    }

    @Synchronized
    fun clearAll() {
        val db = writableDatabase
        db.delete("memories", null, null)
        db.execSQL("DELETE FROM memories_fts")
    }

    @Synchronized
    fun list(category: MemoryCategory? = null, limit: Int = 200): List<MemoryEntry> {
        val out = mutableListOf<MemoryEntry>()
        val sql = if (category == null) {
            "SELECT id, category, content, importance, created_at, updated_at FROM memories ORDER BY updated_at DESC LIMIT ?"
        } else {
            "SELECT id, category, content, importance, created_at, updated_at FROM memories WHERE category = ? ORDER BY updated_at DESC LIMIT ?"
        }
        val args = if (category == null) arrayOf(limit.toString()) else arrayOf(category.id, limit.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                val catId = c.getString(1)
                val cat = MemoryCategory.entries.firstOrNull { it.id == catId } ?: MemoryCategory.FACT
                out.add(
                    MemoryEntry(
                        id = c.getLong(0),
                        category = cat,
                        content = c.getString(2),
                        importance = c.getInt(3),
                        createdAtMs = c.getLong(4),
                        updatedAtMs = c.getLong(5),
                    ),
                )
            }
        }
        return out
    }

    @Synchronized
    fun search(query: String, limit: Int = 50): List<MemoryEntry> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return list(limit = limit)
        val tokens = MemoryScoring.normalize(trimmed).split(" ").filter { it.length > 1 }
        if (tokens.isEmpty()) return list(limit = limit)
        val ftsQuery = tokens.joinToString(" OR ") { "$it*" }
        val out = mutableListOf<MemoryEntry>()
        try {
            readableDatabase.rawQuery(
                """
                SELECT m.id, m.category, m.content, m.importance, m.created_at, m.updated_at
                FROM memories m
                JOIN memories_fts f ON m.id = f.docid
                WHERE memories_fts MATCH ?
                LIMIT ?
                """.trimIndent(),
                arrayOf(ftsQuery, limit.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    val cat = MemoryCategory.entries.firstOrNull { it.id == c.getString(1) } ?: MemoryCategory.FACT
                    out.add(MemoryEntry(c.getLong(0), cat, c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5)))
                }
            }
        } catch (_: Exception) {
            // Fallback to simple case-insensitive LIKE scan if FTS syntax is rejected
            val q = "%${trimmed.lowercase()}%"
            readableDatabase.rawQuery(
                "SELECT id, category, content, importance, created_at, updated_at FROM memories WHERE LOWER(content) LIKE ? ORDER BY updated_at DESC LIMIT ?",
                arrayOf(q, limit.toString()),
            ).use { c ->
                while (c.moveToNext()) {
                    val cat = MemoryCategory.entries.firstOrNull { it.id == c.getString(1) } ?: MemoryCategory.FACT
                    out.add(MemoryEntry(c.getLong(0), cat, c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5)))
                }
            }
        }
        return out.sortedByDescending { MemoryScoring.score(it, trimmed) }
    }

    fun exportJson(): String {
        val array = JSONArray()
        for (m in list(limit = 10_000)) {
            array.put(
                JSONObject()
                    .put("id", m.id)
                    .put("category", m.category.id)
                    .put("content", m.content)
                    .put("importance", m.importance)
                    .put("createdAtMs", m.createdAtMs)
                    .put("updatedAtMs", m.updatedAtMs),
            )
        }
        return JSONObject()
            .put("app", "Aura")
            .put("exportedAtMs", System.currentTimeMillis())
            .put("count", array.length())
            .put("memories", array)
            .toString(2)
    }

    companion object {
        private const val DB_NAME = "aura_memory.db"
        private const val DB_VERSION = 1
    }
}

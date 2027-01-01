package com.aura.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * On-Device SQLite WAL Memory & Activity Journal (D17).
 * Adapted from DeepX Jarvis by Dipeshkrydv (JarvisBrainMemoryDb.kt & ActivityJournal.kt).
 *
 * - WAL journaling + busy_timeout=3000 for smooth concurrent reads/writes.
 * - Strict secret-blocking regex: passwords, PINs, OTPs, CVVs, API keys, and card numbers
 *   are NEVER stored in memory or activity logs.
 */
class AuraMemoryDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "aura_brain.db"
        const val DB_VERSION = 1

        private val SECRET_GUARD = Regex(
            """(?<![A-Za-z0-9])(password|passcode|otp|my[_\s-]*otp|pin|cvv|api[_\s-]*key|secret[_\s-]*key|seed[_\s-]*phrase|bearer\s+[a-z0-9._-]+|sk-[a-z0-9]{12,}|aiza[a-z0-9_-]{12,})(?![A-Za-z0-9])|\b\d(?:[ -]?\d){12,18}\b""",
            RegexOption.IGNORE_CASE,
        )

        @Volatile private var instance: AuraMemoryDb? = null

        fun get(context: Context): AuraMemoryDb =
            instance ?: synchronized(this) {
                instance ?: AuraMemoryDb(context).also { instance = it }
            }

        fun containsSecret(text: String): Boolean = SECRET_GUARD.containsMatchIn(text)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
        db.rawQuery("PRAGMA busy_timeout = 3000", null).close()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE memory_facts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                mem_key TEXT NOT NULL UNIQUE,
                mem_value TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE activity_journal (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                detail TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_journal_time ON activity_journal(created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun remember(category: String, key: String, value: String): Pair<Boolean, String> {
        if (containsSecret(key) || containsSecret(value)) {
            return false to "Blocked: Aura never saves passwords, OTPs, PINs, card numbers, or API keys."
        }
        val safeVal = SafetyGuard.redactSecrets(value.trim().take(400))
        val cv = ContentValues().apply {
            put("category", category.trim().ifBlank { "note" }.take(32))
            put("mem_key", key.trim().lowercase().take(80))
            put("mem_value", safeVal)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("memory_facts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return true to "Remembered."
    }

    fun listFacts(limit: Int = 30): JSONArray {
        val arr = JSONArray()
        readableDatabase.rawQuery(
            "SELECT category, mem_key, mem_value, updated_at FROM memory_facts ORDER BY updated_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 100).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                arr.put(
                    JSONObject()
                        .put("category", c.getString(0))
                        .put("key", c.getString(1))
                        .put("value", c.getString(2))
                        .put("updatedAt", c.getLong(3)),
                )
            }
        }
        return arr
    }

    fun forget(key: String): Boolean =
        writableDatabase.delete("memory_facts", "mem_key = ?", arrayOf(key.trim().lowercase())) > 0

    fun logActivity(kind: String, detail: String) {
        if (containsSecret(detail)) return
        val cv = ContentValues().apply {
            put("kind", kind.take(32))
            put("detail", SafetyGuard.redactSecrets(detail.take(240)))
            put("created_at", System.currentTimeMillis())
        }
        runCatching {
            writableDatabase.insert("activity_journal", null, cv)
            writableDatabase.execSQL(
                "DELETE FROM activity_journal WHERE id NOT IN (SELECT id FROM activity_journal ORDER BY created_at DESC LIMIT 200)",
            )
        }
    }

    fun recentActivity(limit: Int = 20): JSONArray {
        val arr = JSONArray()
        readableDatabase.rawQuery(
            "SELECT kind, detail, created_at FROM activity_journal ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 50).toString()),
        ).use { c ->
            while (c.moveToNext()) {
                arr.put(JSONObject().put("kind", c.getString(0)).put("detail", c.getString(1)).put("createdAt", c.getLong(2)))
            }
        }
        return arr
    }
}

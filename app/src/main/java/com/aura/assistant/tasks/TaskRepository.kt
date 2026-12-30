package com.aura.assistant.tasks

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SQLite-persisted background task queue supporting interrupted-task recovery across restarts.
 */
class TaskRepository(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
    private val _tasks = MutableStateFlow<List<AuraTask>>(emptyList())
    val tasks: StateFlow<List<AuraTask>> = _tasks.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE aura_tasks (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                instruction TEXT NOT NULL,
                status TEXT NOT NULL,
                progress INTEGER NOT NULL DEFAULT 0,
                result_summary TEXT NOT NULL DEFAULT '',
                retry_count INTEGER NOT NULL DEFAULT 0,
                max_retries INTEGER NOT NULL DEFAULT 2,
                scheduled_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    fun refresh() {
        _tasks.value = queryAll()
    }

    @Synchronized
    fun upsert(task: AuraTask) {
        val values = ContentValues().apply {
            put("id", task.id)
            put("title", task.title)
            put("instruction", task.instruction)
            put("status", task.status.name)
            put("progress", task.progress.coerceIn(0, 100))
            put("result_summary", task.resultSummary)
            put("retry_count", task.retryCount)
            put("max_retries", task.maxRetries)
            put("scheduled_at", task.scheduledAtMs)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("aura_tasks", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        _tasks.value = queryAll()
    }

    @Synchronized
    fun get(id: String): AuraTask? = queryAll().firstOrNull { it.id == id }

    @Synchronized
    fun delete(id: String) {
        writableDatabase.delete("aura_tasks", "id = ?", arrayOf(id))
        _tasks.value = queryAll()
    }

    /** Preserves interrupted tasks so users can explicitly resume or cancel after a restart. */
    @Synchronized
    fun recoverInterruptedTasks(): Int {
        val current = queryAll()
        val updated = TaskStateRules.markInterruptedIfActive(current)
        var count = 0
        for (i in current.indices) {
            if (current[i].status != updated[i].status) {
                upsert(updated[i])
                count++
            }
        }
        _tasks.value = queryAll()
        return count
    }

    private fun queryAll(): List<AuraTask> {
        val out = mutableListOf<AuraTask>()
        readableDatabase.rawQuery("SELECT * FROM aura_tasks ORDER BY updated_at DESC LIMIT 100", null).use { c ->
            while (c.moveToNext()) {
                val status = runCatching { TaskStatus.valueOf(c.getString(3)) }.getOrDefault(TaskStatus.FAILED)
                out.add(
                    AuraTask(
                        id = c.getString(0),
                        title = c.getString(1),
                        instruction = c.getString(2),
                        status = status,
                        progress = c.getInt(4),
                        resultSummary = c.getString(5),
                        retryCount = c.getInt(6),
                        maxRetries = c.getInt(7),
                        scheduledAtMs = c.getLong(8),
                        updatedAtMs = c.getLong(9),
                    ),
                )
            }
        }
        return out
    }

    companion object {
        private const val DB_NAME = "aura_tasks.db"
        private const val DB_VERSION = 1
    }
}

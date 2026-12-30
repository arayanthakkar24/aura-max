package com.aura.assistant

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class TaskStatus { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED, INTERRUPTED }

data class AuraTask(
    val id: String,
    val title: String,
    val status: TaskStatus,
    val note: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/** SQLite-persisted task queue preserving interrupted tasks across restarts. */
class TaskStore(context: Context) : SQLiteOpenHelper(context, "aura_tasks.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE tasks (id TEXT PRIMARY KEY, title TEXT NOT NULL, status TEXT NOT NULL, note TEXT NOT NULL, updated_at INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized
    fun upsert(task: AuraTask) {
        val cv = ContentValues().apply {
            put("id", task.id)
            put("title", task.title)
            put("status", task.status.name)
            put("note", task.note)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("tasks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun list(): List<AuraTask> {
        val out = mutableListOf<AuraTask>()
        readableDatabase.rawQuery("SELECT id, title, status, note, updated_at FROM tasks ORDER BY updated_at DESC LIMIT 50", null).use { c ->
            while (c.moveToNext()) {
                val st = runCatching { TaskStatus.valueOf(c.getString(2)) }.getOrDefault(TaskStatus.FAILED)
                out.add(AuraTask(c.getString(0), c.getString(1), st, c.getString(3), c.getLong(4)))
            }
        }
        return out
    }

    @Synchronized
    fun recoverInterrupted(): Int {
        var count = 0
        for (t in list()) {
            if (t.status == TaskStatus.RUNNING) {
                upsert(t.copy(status = TaskStatus.INTERRUPTED, note = "Interrupted by restart"))
                count++
            }
        }
        return count
    }
}

class AuraTaskWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val store = TaskStore(applicationContext)
        val task = store.list().firstOrNull { it.id == id } ?: return Result.failure()
        store.upsert(task.copy(status = TaskStatus.COMPLETED, note = "Ready when Aura opens"))
        return Result.success()
    }
}

object TaskScheduler {
    fun schedule(context: Context, title: String, delayMinutes: Long): AuraTask {
        val task = AuraTask(UUID.randomUUID().toString(), title.take(120), TaskStatus.QUEUED, "Scheduled")
        TaskStore(context).upsert(task)
        val req = OneTimeWorkRequestBuilder<AuraTaskWorker>()
            .setInputData(workDataOf("id" to task.id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInitialDelay(delayMinutes.coerceAtLeast(0), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("aura_${task.id}", ExistingWorkPolicy.REPLACE, req)
        return task
    }
}

class TaskBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            TaskStore(context).recoverInterrupted()
        }
    }
}

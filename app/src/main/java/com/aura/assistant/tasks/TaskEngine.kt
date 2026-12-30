package com.aura.assistant.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aura.assistant.R
import com.aura.assistant.ai.ChatMessage
import com.aura.assistant.ai.ChatRole
import com.aura.assistant.core.ServiceLocator
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * WorkManager-backed background task runner with network recovery, bounded retries,
 * progress tracking, and clean cancellation with zero orphaned jobs.
 */
class TaskEngine(
    private val context: Context,
    private val repo: TaskRepository,
) {
    private val wm get() = WorkManager.getInstance(context)

    fun enqueue(title: String, instruction: String, delayMinutes: Long = 0L): AuraTask {
        val id = UUID.randomUUID().toString()
        val task = AuraTask(
            id = id,
            title = title.trim().ifBlank { "Aura Task" },
            instruction = instruction.trim(),
            status = TaskStatus.QUEUED,
            scheduledAtMs = System.currentTimeMillis() + delayMinutes * 60_000L,
        )
        repo.upsert(task)
        scheduleWork(task, delayMinutes)
        return task
    }

    fun resume(taskId: String) {
        val task = repo.get(taskId) ?: return
        val queued = task.copy(status = TaskStatus.QUEUED, resultSummary = "Re-queued by user.")
        repo.upsert(queued)
        scheduleWork(queued, 0L)
    }

    fun cancel(taskId: String) {
        wm.cancelUniqueWork(workName(taskId))
        repo.get(taskId)?.let {
            repo.upsert(it.copy(status = TaskStatus.CANCELLED, resultSummary = "Cancelled by user."))
        }
    }

    private fun scheduleWork(task: AuraTask, delayMinutes: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<TaskWorker>()
            .setInputData(workDataOf(KEY_TASK_ID to task.id))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInitialDelay(delayMinutes.coerceAtLeast(0L), TimeUnit.MINUTES)
            .build()
        wm.enqueueUniqueWork(workName(task.id), ExistingWorkPolicy.REPLACE, request)
    }

    private fun workName(id: String) = "aura_task_$id"

    companion object {
        const val KEY_TASK_ID = "task_id"
    }
}

class TaskWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val taskId = inputData.getString(TaskEngine.KEY_TASK_ID) ?: return Result.failure()
        val locator = ServiceLocator.get(applicationContext)
        val task = locator.taskRepo.get(taskId) ?: return Result.failure()
        if (task.status == TaskStatus.CANCELLED) return Result.success()

        locator.taskRepo.upsert(task.copy(status = TaskStatus.RUNNING, progress = 25, resultSummary = "Running…"))

        val memCtx = locator.memoryManager.relevantContextFor(task.instruction)
        val aiResult = locator.intelligenceEngine.chat(
            history = listOf(ChatMessage(role = ChatRole.USER, text = task.instruction)),
            memoryContext = memCtx,
            voiceMode = false,
            onDelta = {},
            isCancelled = { isStopped },
        )

        return aiResult.fold(
            onSuccess = { (reply, provider) ->
                locator.taskRepo.upsert(
                    task.copy(
                        status = TaskStatus.COMPLETED,
                        progress = 100,
                        resultSummary = "[$provider] ${reply.take(500)}",
                    ),
                )
                Result.success()
            },
            onFailure = { err ->
                if (isStopped) {
                    locator.taskRepo.upsert(
                        task.copy(status = TaskStatus.INTERRUPTED, resultSummary = "Stopped by system."),
                    )
                    return Result.retry()
                }
                val nextRetry = task.retryCount + 1
                val failed = task.copy(
                    status = TaskStatus.FAILED,
                    retryCount = nextRetry,
                    resultSummary = err.message?.take(240) ?: "Execution failed.",
                )
                locator.taskRepo.upsert(failed)
                if (TaskStateRules.shouldRetry(failed)) Result.retry() else Result.failure()
            },
        )
    }
}

/** Optional foreground service notification while user-requested heavy tasks are running. */
class TaskForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_tasks), NotificationManager.IMPORTANCE_LOW),
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aura_tile)
            .setContentTitle("Aura task running")
            .setContentText(intent?.getStringExtra(EXTRA_LABEL) ?: "Processing background task…")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_NOT_STICKY
    }

    companion object {
        const val CHANNEL_ID = "aura_tasks"
        const val NOTIF_ID = 4103
        const val EXTRA_LABEL = "label"
    }
}

class TaskBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            ServiceLocator.get(context).taskRepo.recoverInterruptedTasks()
        }
    }
}

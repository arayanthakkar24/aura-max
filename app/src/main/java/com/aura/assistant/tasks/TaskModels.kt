package com.aura.assistant.tasks

enum class TaskStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,
    INTERRUPTED,
}

data class AuraTask(
    val id: String,
    val title: String,
    val instruction: String,
    val status: TaskStatus,
    val progress: Int = 0,
    val resultSummary: String = "",
    val retryCount: Int = 0,
    val maxRetries: Int = 2,
    val scheduledAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

/** Pure Kotlin task state transition rules (tested directly on JVM). */
object TaskStateRules {
    fun shouldRetry(task: AuraTask): Boolean =
        task.status == TaskStatus.FAILED && task.retryCount < task.maxRetries

    fun markInterruptedIfActive(tasks: List<AuraTask>): List<AuraTask> =
        tasks.map {
            if (it.status == TaskStatus.RUNNING) {
                it.copy(
                    status = TaskStatus.INTERRUPTED,
                    resultSummary = "Interrupted by app or device restart. Resume or cancel.",
                    updatedAtMs = System.currentTimeMillis(),
                )
            } else {
                it
            }
        }
}

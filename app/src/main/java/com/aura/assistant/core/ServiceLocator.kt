package com.aura.assistant.core

import android.content.Context
import com.aura.assistant.ai.IntelligenceEngine
import com.aura.assistant.memory.MemoryDatabase
import com.aura.assistant.memory.MemoryManager
import com.aura.assistant.tasks.TaskEngine
import com.aura.assistant.tasks.TaskRepository
import com.aura.assistant.update.UpdateManager
import com.aura.assistant.voice.VoiceController

/**
 * Lightweight dependency container initialized once per process.
 */
class ServiceLocator private constructor(context: Context) {
    private val appContext = context.applicationContext
    val prefs = AuraPreferences(appContext)
    val vault = SecureKeyVault(appContext)
    val memoryDb = MemoryDatabase(appContext)
    val memoryManager = MemoryManager(memoryDb, prefs)
    val intelligenceEngine = IntelligenceEngine(prefs, vault)
    val voiceController = VoiceController(appContext, prefs)
    val taskRepo = TaskRepository(appContext)
    val taskEngine = TaskEngine(appContext, taskRepo)
    val updateManager = UpdateManager(appContext)

    companion object {
        @Volatile private var instance: ServiceLocator? = null

        fun get(context: Context): ServiceLocator =
            instance ?: synchronized(this) {
                instance ?: ServiceLocator(context).also { instance = it }
            }
    }
}

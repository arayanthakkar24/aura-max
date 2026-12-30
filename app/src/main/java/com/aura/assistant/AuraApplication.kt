package com.aura.assistant

import android.app.Application
import com.aura.assistant.core.ServiceLocator

class AuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val locator = ServiceLocator.get(this)
        locator.taskRepo.recoverInterruptedTasks()
    }
}

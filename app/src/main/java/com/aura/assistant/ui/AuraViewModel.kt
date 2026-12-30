package com.aura.assistant.ui

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.ai.AiParsing
import com.aura.assistant.ai.ChatMessage
import com.aura.assistant.ai.ChatRole
import com.aura.assistant.ai.ProviderKind
import com.aura.assistant.automation.CommandRunner
import com.aura.assistant.automation.IntentTools
import com.aura.assistant.automation.PilotService
import com.aura.assistant.core.PolicyDecision
import com.aura.assistant.core.RiskPolicy
import com.aura.assistant.core.ServiceLocator
import com.aura.assistant.core.ToolProposal
import com.aura.assistant.memory.MemoryCategory
import com.aura.assistant.memory.MemoryEntry
import com.aura.assistant.notifications.AuraNotificationListener
import com.aura.assistant.tasks.AuraTask
import com.aura.assistant.update.UpdateRelease
import com.aura.assistant.voice.VoiceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class PendingApproval(
    val proposal: ToolProposal,
    val reason: String,
)

class AuraViewModel(app: Application) : AndroidViewModel(app) {
    private val locator = ServiceLocator.get(app)
    val prefs = locator.prefs
    val vault = locator.vault

    val voiceState: StateFlow<VoiceState> = locator.voiceController.state
    val partialTranscript: StateFlow<String> = locator.voiceController.partialText
    val rmsLevel: StateFlow<Float> = locator.voiceController.rmsLevel
    val voiceStatus: StateFlow<String> = locator.voiceController.statusMessage
    val tasks: StateFlow<List<AuraTask>> = locator.taskRepo.tasks
    val notifications = AuraNotificationListener.items

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                role = ChatRole.ASSISTANT,
                text = "Hello, I'm Aura. Ask me anything in English, Hindi, or Hinglish — or tap the orb to speak.",
                providerUsed = "Aura System",
            ),
        ),
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _statusBanner = MutableStateFlow("")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    private val _pendingApproval = MutableStateFlow<PendingApproval?>(null)
    val pendingApproval: StateFlow<PendingApproval?> = _pendingApproval.asStateFlow()

    private val _availableUpdate = MutableStateFlow<UpdateRelease?>(null)
    val availableUpdate: StateFlow<UpdateRelease?> = _availableUpdate.asStateFlow()

    private val _updateStatus = MutableStateFlow("")
    val updateStatus: StateFlow<String> = _updateStatus.asStateFlow()

    private var activeJob: Job? = null
    @Volatile private var cancelFlag = false

    init {
        refreshMemories()
        locator.taskRepo.refresh()
    }

    fun startVoiceInput() {
        locator.voiceController.startListening { spoken ->
            sendMessage(spoken, fromVoice = true)
        }
    }

    fun stopAll() {
        cancelFlag = true
        activeJob?.cancel()
        _isGenerating.value = false
        locator.voiceController.stopAll()
        PilotService.on?.halt("Stopped by user.")
    }

    fun sendMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty() || _isGenerating.value) return

        // Handle direct spoken Show Numbers command locally if overlay is active
        val tapNum = Regex("""(?i)\b(?:tap|press|click|number)\s+#?(\d{1,2})\b""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (tapNum != null && PilotService.on != null) {
            appendAssistant(PilotService.on!!.tapNumber(tapNum), "Aura Screen Assist", fromVoice)
            return
        }

        val userMsg = ChatMessage(role = ChatRole.USER, text = text)
        val placeholderId = java.util.UUID.randomUUID().toString()
        _messages.value = _messages.value + userMsg + ChatMessage(id = placeholderId, role = ChatRole.ASSISTANT, text = "")
        _isGenerating.value = true
        cancelFlag = false
        locator.voiceController.setProcessing()

        val historySnapshot = _messages.value.dropLast(1)
        val memCtx = locator.memoryManager.relevantContextFor(text)

        activeJob = viewModelScope.launch {
            val buffer = StringBuilder()
            val result = locator.intelligenceEngine.chat(
                history = historySnapshot,
                memoryContext = memCtx,
                voiceMode = fromVoice,
                onDelta = { delta ->
                    buffer.append(delta)
                    val shown = AiParsing.stripToolBlocks(buffer.toString())
                    updateMessageText(placeholderId, shown)
                },
                isCancelled = { cancelFlag },
            )
            _isGenerating.value = false
            result.fold(
                onSuccess = { (fullReply, providerUsed) ->
                    val display = AiParsing.stripToolBlocks(fullReply)
                        .ifBlank { "Action requested." }
                    updateMessageText(placeholderId, display, providerUsed)
                    handleToolProposals(AiParsing.extractToolProposals(fullReply))
                    if (fromVoice && prefs.autoSpeakReplies) {
                        locator.voiceController.speak(display)
                    } else {
                        locator.voiceController.setCompleted()
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) {
                        updateMessageText(placeholderId, "Generation cancelled.", "Aura System")
                    } else {
                        updateMessageText(
                            placeholderId,
                            err.message ?: "Unable to reach an AI provider.",
                            "Error",
                        )
                    }
                    locator.voiceController.setCompleted()
                },
            )
        }
    }

    private fun handleToolProposals(proposals: List<ToolProposal>) {
        for (proposal in proposals) {
            when (val decision = RiskPolicy.evaluate(proposal)) {
                is PolicyDecision.Allow -> executeTool(proposal)
                is PolicyDecision.RequireApproval -> {
                    _pendingApproval.value = PendingApproval(proposal, decision.reason)
                }
                is PolicyDecision.Block -> {
                    _statusBanner.value = decision.reason
                }
            }
        }
    }

    fun approvePending() {
        val pending = _pendingApproval.value ?: return
        _pendingApproval.value = null
        executeTool(pending.proposal)
    }

    fun rejectPending() {
        _pendingApproval.value = null
        _statusBanner.value = "Action cancelled by user."
    }

    private fun executeTool(proposal: ToolProposal) {
        val ctx = getApplication<Application>()
        val p = runCatching { JSONObject(proposal.paramsJson) }.getOrNull() ?: return
        val outcome = when (proposal.tool.lowercase()) {
            "battery_status" -> CommandRunner.batteryStatus(ctx)
            "current_time" -> java.text.SimpleDateFormat("EEE, MMM d • h:mm a", java.util.Locale.getDefault()).format(java.util.Date())
            "aura_status" -> "Aura is running on Android. Accessibility: ${if (PilotService.on != null) "Ready" else "Off"}."
            "open_app" -> CommandRunner.openApp(ctx, p.optString("name")) ?: "App not found."
            "set_alarm" -> CommandRunner.setAlarm(ctx, p.optInt("hour", -1), p.optInt("minute", -1), p.optString("label"))
            "set_timer" -> CommandRunner.setTimer(ctx, p.optInt("seconds", -1), p.optString("label"))
            "set_volume" -> CommandRunner.setVolume(ctx, p.optInt("percent", 50))
            "torch" -> CommandRunner.setTorch(ctx, p.optBoolean("on", false))
            "media_control" -> CommandRunner.mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "dial_number" -> CommandRunner.dial(ctx, p.optString("number"))
            "draft_sms" -> IntentTools.draftSms(ctx, p.optString("number"), p.optString("body"))
            "whatsapp_message" -> IntentTools.openWhatsAppMessage(ctx, p.optString("phone"), p.optString("text"))
            "search_files" -> {
                val hits = IntentTools.searchMedia(ctx, p.optString("query"))
                if (hits.isEmpty()) "No matching images found." else "Found:\n${hits.joinToString("\n")}"
            }
            "save_memory" -> {
                val cat = MemoryCategory.entries.firstOrNull { it.id == p.optString("category") } ?: MemoryCategory.FACT
                val saved = locator.memoryManager.remember(cat, p.optString("content"))
                refreshMemories()
                if (saved != null) "Saved to local memory." else "Memory disabled or empty."
            }
            "show_numbers" -> {
                val svc = PilotService.on
                if (svc != null) { svc.showNumbers(); "Show Numbers enabled." }
                else "Enable Aura Screen Assist in Accessibility settings first."
            }
            "screen_assist" -> {
                val svc = PilotService.on
                if (svc == null) {
                    "Enable Aura Screen Assist in Accessibility settings first."
                } else {
                    val req = p.optString("request")
                    val routes = locator.intelligenceEngine.configuredRoutes()
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        val res = svc.assist(req, routes)
                        _statusBanner.value = res
                    }
                    "Screen Assist started. Press STOP or double-tap Volume Down to stop."
                }
            }
            "schedule_task" -> {
                val t = locator.taskEngine.enqueue(
                    p.optString("title", "Aura Task"),
                    p.optString("instruction"),
                    p.optLong("delayMinutes", 0L),
                )
                "Scheduled task: ${t.title}"
            }
            else -> "Tool not available."
        }
        _statusBanner.value = outcome
    }

    private fun updateMessageText(id: String, text: String, providerUsed: String? = null) {
        _messages.value = _messages.value.map {
            if (it.id == id) it.copy(text = text, providerUsed = providerUsed ?: it.providerUsed) else it
        }
    }

    private fun appendAssistant(text: String, source: String, speak: Boolean) {
        _messages.value = _messages.value + ChatMessage(role = ChatRole.ASSISTANT, text = text, providerUsed = source)
        if (speak && prefs.autoSpeakReplies) locator.voiceController.speak(text)
    }

    // --------------------------------------------------------- Memory actions
    fun refreshMemories(query: String = "", category: MemoryCategory? = null) {
        _memories.value = if (query.isNotBlank()) locator.memoryManager.search(query)
        else locator.memoryManager.listAll(category)
    }

    fun addMemory(category: MemoryCategory, content: String) {
        locator.memoryManager.remember(category, content)
        refreshMemories()
    }

    fun editMemory(id: Long, content: String) {
        locator.memoryManager.update(id, content)
        refreshMemories()
    }

    fun deleteMemory(id: Long) {
        locator.memoryManager.delete(id)
        refreshMemories()
    }

    fun clearAllMemories() {
        locator.memoryManager.clearAll()
        refreshMemories()
    }

    fun exportMemoriesJson(): String = locator.memoryManager.exportJson()

    // --------------------------------------------------------- Task actions
    fun createTask(title: String, instruction: String, delayMinutes: Long = 0L) {
        locator.taskEngine.enqueue(title, instruction, delayMinutes)
    }

    fun resumeTask(id: String) = locator.taskEngine.resume(id)
    fun cancelTask(id: String) = locator.taskEngine.cancel(id)
    fun deleteTask(id: String) = locator.taskRepo.delete(id)

    fun toggleShowNumbers(): String {
        val svc = PilotService.on ?: return "Enable Aura Screen Assist in Accessibility settings first."
        return if (svc.toggleShowNumbers()) "Show Numbers turned on." else "Show Numbers turned off."
    }

    fun summarizeNotifications(): String = AuraNotificationListener.summarize()

    // --------------------------------------------------------- Provider & Update
    fun saveProviderKey(kind: ProviderKind, key: String, model: String) {
        vault.putKey(kind.id, key)
        prefs.setModelOverride(kind.id, model)
        _statusBanner.value = "${kind.displayName} settings saved securely in Android Keystore."
    }

    fun clearBanner() {
        _statusBanner.value = ""
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateStatus.value = "Checking GitHub Releases…"
            val pkgInfo = getApplication<Application>().packageManager.getPackageInfo(getApplication<Application>().packageName, 0)
            val currentVer = pkgInfo.versionName ?: "1.0.0"
            val res = locator.updateManager.checkLatest(prefs.githubRepo, currentVer)
            res.fold(
                onSuccess = { release ->
                    _availableUpdate.value = release
                    _updateStatus.value = if (release == null) "Aura $currentVer is up to date (or no release published yet)."
                    else "Update ${release.tagName} available!"
                },
                onFailure = { err ->
                    _updateStatus.value = err.message ?: "Unable to check updates."
                },
            )
        }
    }

    fun installAvailableUpdate() {
        val release = _availableUpdate.value ?: return
        viewModelScope.launch {
            _updateStatus.value = "Downloading & verifying ${release.tagName}…"
            val res = locator.updateManager.downloadAndVerify(release, prefs.githubRepo)
            res.fold(
                onSuccess = { file ->
                    _updateStatus.value = "Verified! Launching Android installer…"
                    locator.updateManager.launchInstaller(file)
                },
                onFailure = { err ->
                    _updateStatus.value = "Update rejected: ${err.message}"
                },
            )
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        super.onCleared()
    }
}

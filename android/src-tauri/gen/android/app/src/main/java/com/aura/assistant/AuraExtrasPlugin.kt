package com.aura.assistant

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import java.util.concurrent.Executors

@InvokeArg
class ExtraTaskArgs {
    var title: String = ""
    var delayMinutes: Long = 0
}

@InvokeArg
class ToggleArgs {
    var on: Boolean = false
    var accent: String = ""
    var orbStyle: String = "neural"
}

@InvokeArg
class AccentArgs {
    var accent: String = ""
}

@InvokeArg
class NumberArgs {
    var number: Int = 0
}

@InvokeArg
class NameArgs {
    var name: String = ""
}

@InvokeArg
class MistakeArgs {
    var utterance: String = ""
}

@InvokeArg
class CursorArgs {
    var x: Int = 500
    var y: Int = 500
}

@InvokeArg
class ScrollArgs {
    var direction: String = "down"
    var intervalMs: Long = AutoScrollController.DEFAULT_INTERVAL_MS
}

@InvokeArg
class ActionArgs {
    var action: String = ""
}

@InvokeArg
class ContactArgs {
    var alias: String = ""
    var name: String = ""
    var phone: String = ""
}

@InvokeArg
class DraftArgs {
    var target: String = ""
    var text: String = ""
}

@InvokeArg
class MemoryArgs {
    var category: String = "note"
    var key: String = ""
    var value: String = ""
}

@InvokeArg
class ReelsArgs {
    var on: Boolean = false
    var intervalSec: Int = 15
}

@InvokeArg
class TtsServerArgs {
    var url: String = ""
    var voiceId: String = "default"
}

/** Tauri bridge exposing kept Android features (A1/A2/A3) and Batch 1–4 phone control helpers. */
@TauriPlugin
class AuraExtrasPlugin(private val activity: Activity) : Plugin(activity) {
    private val work = Executors.newSingleThreadExecutor()

    @Command
    fun status(invoke: Invoke) = invoke.resolve(
        JSObject().apply {
            put("defaultAssistant", RoleAssistantHelper.isDefaultAssistant(activity))
            put("overlayAllowed", Settings.canDrawOverlays(activity))
            put("orbRunning", FloatingOrbService.isRunning)
            put("pilotReady", PilotService.on != null)
            put("mistakeRules", MistakeRuleEngine.ruleCount(activity))
            put("autoScrollRunning", AutoScrollController.isRunning())
            put("reelsRunning", ReelsAutoPilot.isRunning())
            put("autoSkipAds", AdSkipper.isEnabled(activity))
            put("adsSkipped", AdSkipper.skippedCount.get())
            put("torchOn", SystemWindowHub.isTorchOn())
            put("contactCount", ImportantContacts.list(activity).size)
        },
    )

    @Command
    fun requestAssistantRole(invoke: Invoke) {
        activity.startActivity(RoleAssistantHelper.requestIntent(activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        invoke.resolve()
    }

    @Command
    fun setOrb(invoke: Invoke) {
        val args = invoke.parseArgs(ToggleArgs::class.java)
        val on = args.on
        if (on && !Settings.canDrawOverlays(activity)) {
            FloatingOrbService.stop(activity)
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
            return invoke.resolve(JSObject().apply { put("running", false); put("needsPermission", true) })
        }
        if (on) FloatingOrbService.start(activity, args.accent.ifBlank { null }, args.orbStyle.ifBlank { "neural" }) else FloatingOrbService.stop(activity)
        invoke.resolve(JSObject().apply { put("running", on) })
    }

    @Command
    fun setAccent(invoke: Invoke) {
        val accent = invoke.parseArgs(AccentArgs::class.java).accent
        FloatingOrbService.updateAccent(activity, accent)
        invoke.resolve()
    }

    @Command
    fun showNumbers(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val on = svc.toggleShowNumbers()
        invoke.resolve(JSObject().apply { put("on", on) })
    }

    @Command
    fun tapNumber(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val num = invoke.parseArgs(NumberArgs::class.java).number
        work.execute {
            invoke.resolve(JSObject().apply { put("said", svc.tapNumber(num)) })
        }
    }

    @Command
    fun tapByName(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val name = invoke.parseArgs(NameArgs::class.java).name.trim()
        if (name.isEmpty()) return invoke.reject("empty")
        work.execute {
            invoke.resolve(JSObject().apply { put("said", svc.tapByName(name)) })
        }
    }

    @Command
    fun saveMistakeCorrection(invoke: Invoke) {
        val utterance = invoke.parseArgs(MistakeArgs::class.java).utterance
        val saved = MistakeRuleEngine.saveCorrection(activity, utterance)
        invoke.resolve(JSObject().apply { put("saved", saved != null); put("summary", saved?.summary ?: "") })
    }

    @Command
    fun moveCursor(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val a = invoke.parseArgs(CursorArgs::class.java)
        svc.moveCursor(a.x, a.y)
        invoke.resolve()
    }

    @Command
    fun tapAtCursor(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        work.execute { invoke.resolve(JSObject().apply { put("said", svc.tapAtCursor()) }) }
    }

    @Command
    fun hideCursor(invoke: Invoke) {
        PilotService.on?.hideCursor()
        invoke.resolve()
    }

    @Command
    fun setAutoScroll(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val a = invoke.parseArgs(ScrollArgs::class.java)
        val ok = svc.startAutoScroll(a.direction, a.intervalMs)
        invoke.resolve(JSObject().apply { put("running", ok) })
    }

    @Command
    fun stopAutoScroll(invoke: Invoke) {
        AutoScrollController.stop()
        invoke.resolve(JSObject().apply { put("running", false) })
    }

    @Command
    fun setAutoSkipAds(invoke: Invoke) {
        val on = invoke.parseArgs(ToggleArgs::class.java).on
        AdSkipper.setEnabled(activity, on)
        invoke.resolve(JSObject().apply { put("enabled", on); put("skipped", AdSkipper.skippedCount.get()) })
    }

    @Command
    fun trySkipAd(invoke: Invoke) {
        val svc = PilotService.on ?: return invoke.reject("off")
        val pkg = svc.rootInActiveWindow?.packageName?.toString().orEmpty()
        val res = AdSkipper.trySkip(svc.rootInActiveWindow, pkg)
        invoke.resolve(JSObject().apply { put("said", res ?: "No skippable ad visible.") })
    }

    @Command
    fun mediaAction(invoke: Invoke) {
        val action = invoke.parseArgs(ActionArgs::class.java).action
        val (ok, said) = MediaBackVoice.dispatchMedia(activity, action)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun windowAction(invoke: Invoke) {
        val action = invoke.parseArgs(ActionArgs::class.java).action
        val (ok, said) = SystemWindowHub.performWindowAction(action)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun setTorch(invoke: Invoke) {
        val (ok, said) = SystemWindowHub.setTorch(activity, null)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said); put("torchOn", SystemWindowHub.isTorchOn()) })
    }

    @Command
    fun openSettingsPanel(invoke: Invoke) {
        val panel = invoke.parseArgs(ActionArgs::class.java).action
        val (ok, said) = SystemWindowHub.openPanel(activity, panel)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun deviceState(invoke: Invoke) {
        val s = SystemWindowHub.deviceState(activity)
        invoke.resolve(
            JSObject().apply {
                put("batteryPercent", s.optInt("batteryPercent"))
                put("charging", s.optBoolean("charging"))
                put("wifi", s.optBoolean("wifi"))
                put("connected", s.optBoolean("connected"))
                put("volumePercent", s.optInt("volumePercent"))
                put("torchOn", s.optBoolean("torchOn"))
                put("freeStorageGb", s.optDouble("freeStorageGb"))
            },
        )
    }

    @Command
    fun openWhatsAppDraft(invoke: Invoke) {
        val a = invoke.parseArgs(DraftArgs::class.java)
        val phone = ImportantContacts.find(activity, a.target)?.phone ?: a.target
        val (ok, said) = SocialChatHelper.openWhatsAppDraft(activity, phone, a.text)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun openSocialDraft(invoke: Invoke) {
        val a = invoke.parseArgs(DraftArgs::class.java)
        val (ok, said) = SocialChatHelper.openShareDraft(activity, a.target, a.text)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun saveContact(invoke: Invoke) {
        val a = invoke.parseArgs(ContactArgs::class.java)
        val (ok, said) = ImportantContacts.save(activity, a.alias, a.name, a.phone)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun listContacts(invoke: Invoke) {
        val arr = JSArray()
        for (c in ImportantContacts.list(activity)) {
            arr.put(JSObject().put("alias", c.alias).put("name", c.name).put("phone", c.phone))
        }
        invoke.resolve(JSObject().apply { put("contacts", arr) })
    }

    @Command
    fun deleteContact(invoke: Invoke) {
        val a = invoke.parseArgs(ContactArgs::class.java)
        invoke.resolve(JSObject().apply { put("ok", ImportantContacts.remove(activity, a.alias)) })
    }

    @Command
    fun openDialer(invoke: Invoke) {
        val a = invoke.parseArgs(DraftArgs::class.java)
        val (ok, said) = ImportantContacts.openDialer(activity, a.target)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun openSmsDraft(invoke: Invoke) {
        val a = invoke.parseArgs(DraftArgs::class.java)
        val (ok, said) = ImportantContacts.openSmsDraft(activity, a.target, a.text)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun setReelsPilot(invoke: Invoke) {
        val a = invoke.parseArgs(ReelsArgs::class.java)
        if (!a.on) {
            ReelsAutoPilot.stop()
            return invoke.resolve(JSObject().apply { put("running", false) })
        }
        val svc = PilotService.on ?: return invoke.reject("off")
        val ok = svc.startReelsPilot(a.intervalSec)
        invoke.resolve(JSObject().apply { put("running", ok) })
    }

    @Command
    fun listMacros(invoke: Invoke) {
        val arr = JSArray()
        for (m in MacroHub.listAll(activity)) {
            arr.put(JSObject().put("id", m.id).put("name", m.name).put("description", m.description).put("builtIn", m.builtIn))
        }
        invoke.resolve(JSObject().apply { put("macros", arr) })
    }

    @Command
    fun runMacro(invoke: Invoke) {
        val id = invoke.parseArgs(ActionArgs::class.java).action
        val (ok, said) = MacroHub.run(activity, id)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun rememberFact(invoke: Invoke) {
        val a = invoke.parseArgs(MemoryArgs::class.java)
        val (ok, said) = AuraMemoryDb.get(activity).remember(a.category, a.key, a.value)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun listFacts(invoke: Invoke) {
        invoke.resolve(JSObject().apply { put("facts", AuraMemoryDb.get(activity).listFacts(30)) })
    }

    @Command
    fun forgetFact(invoke: Invoke) {
        val key = invoke.parseArgs(MemoryArgs::class.java).key
        invoke.resolve(JSObject().apply { put("ok", AuraMemoryDb.get(activity).forget(key)) })
    }

    @Command
    fun recentActivity(invoke: Invoke) {
        invoke.resolve(JSObject().apply { put("items", AuraMemoryDb.get(activity).recentActivity(20)) })
    }

    @Command
    fun briefing(invoke: Invoke) {
        invoke.resolve(JSObject().apply { put("snapshot", BriefingContext.snapshot()) })
    }

    @Command
    fun headlines(invoke: Invoke) {
        work.execute {
            invoke.resolve(JSObject().apply { put("headlines", BriefingContext.fetchHeadlines(5)) })
        }
    }

    @Command
    fun summarizeText(invoke: Invoke) {
        val text = invoke.parseArgs(DraftArgs::class.java).text
        invoke.resolve(JSObject().apply { put("summary", BriefingContext.summarizeText(text)) })
    }

    @Command
    fun openDocumentPicker(invoke: Invoke) {
        val (ok, said) = MediaFileTools.openDocumentPicker(activity, "*/*")
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun openPhotoPicker(invoke: Invoke) {
        val (ok, said) = MediaFileTools.openPhotoPicker(activity)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun openDownloads(invoke: Invoke) {
        val (ok, said) = MediaFileTools.openDownloads(activity)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun copySafe(invoke: Invoke) {
        val text = invoke.parseArgs(DraftArgs::class.java).text
        val (ok, said) = MediaFileTools.copySafe(activity, text)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun createLessonTable(invoke: Invoke) {
        val n = invoke.parseArgs(NumberArgs::class.java).number.coerceIn(1, 100)
        val lesson = VisualLessonCards.createTable(n)
        invoke.resolve(JSObject().apply { put("lesson", VisualLessonCards.toJson(lesson)) })
    }

    @Command
    fun captureScreenMemory(invoke: Invoke) {
        val snap = LiveScreenMemory.captureFromActiveScreen(activity)
        invoke.resolve(JSObject().apply { put("snapshot", LiveScreenMemory.toJson(snap)) })
    }

    @Command
    fun ocrStatus(invoke: Invoke) {
        val s = OcrBridge.status()
        invoke.resolve(
            JSObject().apply {
                put("accessibilityTextReady", s.optBoolean("accessibilityTextReady"))
                put("mlKitBundled", s.optBoolean("mlKitBundled"))
                put("supportedScripts", s.optString("supportedScripts"))
                put("note", s.optString("note"))
            },
        )
    }

    @Command
    fun readScreenText(invoke: Invoke) {
        val (ok, text) = OcrBridge.readScreenText(activity)
        invoke.resolve(JSObject().apply { put("ok", ok); put("text", text) })
    }

    @Command
    fun liveVoiceCapabilities(invoke: Invoke) {
        val c = LiveVoiceSession.capabilities(activity)
        invoke.resolve(
            JSObject().apply {
                put("aecAvailable", c.optBoolean("aecAvailable"))
                put("nsAvailable", c.optBoolean("nsAvailable"))
                put("agcAvailable", c.optBoolean("agcAvailable"))
                put("sampleRateHz", c.optInt("sampleRateHz"))
            },
        )
    }

    @Command
    fun setNeuralTtsServer(invoke: Invoke) {
        val a = invoke.parseArgs(TtsServerArgs::class.java)
        val (ok, said) = LocalNeuralTtsClient.saveConfig(activity, a.url, a.voiceId)
        invoke.resolve(JSObject().apply { put("ok", ok); put("said", said) })
    }

    @Command
    fun checkNeuralTtsServer(invoke: Invoke) {
        val url = LocalNeuralTtsClient.getServerUrl(activity)
        work.execute {
            val ok = LocalNeuralTtsClient.isReachable(url)
            invoke.resolve(JSObject().apply { put("url", url); put("reachable", ok) })
        }
    }

    @Command
    fun scheduleTask(invoke: Invoke) {
        val args = invoke.parseArgs(ExtraTaskArgs::class.java)
        val t = TaskScheduler.schedule(activity, args.title, args.delayMinutes)
        invoke.resolve(JSObject().apply { put("id", t.id); put("status", t.status.name) })
    }

    @Command
    fun listTasks(invoke: Invoke) = invoke.resolve(
        JSObject().apply {
            val arr = JSArray()
            for (t in TaskStore(activity).list()) {
                arr.put(JSObject().put("id", t.id).put("title", t.title).put("status", t.status.name).put("note", t.note))
            }
            put("tasks", arr)
        },
    )
}

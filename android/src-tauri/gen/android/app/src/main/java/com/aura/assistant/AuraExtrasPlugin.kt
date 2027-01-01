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

/** Tauri bridge exposing kept Android features (A1/A2/A3) and Batch 1 phone control helpers. */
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

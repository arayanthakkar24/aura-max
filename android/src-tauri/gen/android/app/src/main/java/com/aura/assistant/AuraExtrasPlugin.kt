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

/** Tauri bridge exposing new native Android capabilities to the unchanged Aura HUD. */
@TauriPlugin
class AuraExtrasPlugin(private val activity: Activity) : Plugin(activity) {
    @Command
    fun status(invoke: Invoke) = invoke.resolve(
        JSObject().apply {
            put("defaultAssistant", RoleAssistantHelper.isDefaultAssistant(activity))
            put("overlayAllowed", Settings.canDrawOverlays(activity))
            put("orbRunning", FloatingOrbService.isRunning)
            put("notificationsConnected", AuraNotificationListener.isConnected)
            put("notificationCount", AuraNotificationListener.recent.size)
            put("pilotReady", PilotService.on != null)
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
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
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
    fun openNotificationSettings(invoke: Invoke) {
        activity.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        invoke.resolve()
    }

    @Command
    fun notificationSummary(invoke: Invoke) =
        invoke.resolve(JSObject().apply { put("summary", AuraNotificationListener.summarize()) })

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

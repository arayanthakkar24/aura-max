package com.aura.assistant

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import org.json.JSONObject

/**
 * System Settings & Window Control Hub (D14).
 * Adapted from DeepX Jarvis by Dipeshkrydv (SystemSettingsHub.kt & WindowControlHub.kt).
 * Uses zero extra dangerous permissions (no WRITE_SETTINGS, no DND policy).
 */
object SystemWindowHub {
    @Volatile private var torchOn = false

    fun isTorchOn(): Boolean = torchOn

    fun setTorch(context: Context, enabled: Boolean? = null): Pair<Boolean, String> {
        val cm = context.getSystemService(CameraManager::class.java) ?: return false to "Flashlight unavailable."
        val camId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull() ?: return false to "No flashlight found on this phone."
        val next = enabled ?: !torchOn
        return runCatching {
            cm.setTorchMode(camId, next)
            torchOn = next
            true to if (next) "Flashlight turned on." else "Flashlight turned off."
        }.getOrElse { false to "Couldn't toggle flashlight (camera may be busy)." }
    }

    fun adjustVolume(context: Context, action: String, percent: Int? = null): Pair<Boolean, String> {
        val am = context.getSystemService(AudioManager::class.java) ?: return false to "Audio service unavailable."
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        when (action.lowercase()) {
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "mute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "unmute" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            "set" -> {
                val p = (percent ?: 50).coerceIn(0, 100)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (p * max / 100f).toInt(), AudioManager.FLAG_SHOW_UI)
            }
            else -> return false to "Unknown volume action."
        }
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
        return true to "Media volume is $cur%."
    }

    fun openPanel(context: Context, panel: String): Pair<Boolean, String> {
        val action = when (panel.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "settings" -> Settings.ACTION_SETTINGS
            else -> return false to "Unknown settings panel: $panel"
        }
        return runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "Opened $panel settings."
        }.getOrElse { false to "Couldn't open $panel settings." }
    }

    fun deviceState(context: Context): JSONObject {
        val batt = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batt?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batt?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val status = batt?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val connected = caps != null
        val am = context.getSystemService(AudioManager::class.java)
        val volMax = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
        val volPct = ((am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) * 100 / volMax)
        val freeGb = runCatching { StatFs(Environment.getDataDirectory().path).availableBytes / (1024.0 * 1024.0 * 1024.0) }.getOrDefault(0.0)
        return JSONObject()
            .put("batteryPercent", if (level >= 0) level * 100 / scale else -1)
            .put("charging", charging)
            .put("wifi", wifi)
            .put("connected", connected)
            .put("volumePercent", volPct)
            .put("torchOn", torchOn)
            .put("freeStorageGb", String.format(java.util.Locale.US, "%.1f", freeGb).toDouble())
    }

    fun performWindowAction(action: String): Pair<Boolean, String> {
        val svc = PilotService.on ?: return false to "Enable Aura Pilot in Accessibility first."
        val global = when (action.lowercase()) {
            "home", "minimize" -> AccessibilityService.GLOBAL_ACTION_HOME
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "recents", "switch" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "split", "split_screen", "maximize" -> AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            "lock" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN else return false to "Lock screen requires Android 9+."
            else -> return false to "Unknown window action: $action"
        }
        val ok = svc.performGlobalAction(global)
        return ok to if (ok) "Done: $action." else "Couldn't perform $action here."
    }
}

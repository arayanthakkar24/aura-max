package com.aura.assistant.automation

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Instant Android actions requiring no Accessibility permission.
 * Adapted from OpenUltron (Apache-2.0) CommandPlugin.kt (originally contributed by Vikas Kashyap, PR #83).
 */
object CommandRunner {
    fun openApp(context: Context, name: String): String? {
        val pm = context.packageManager
        val want = name.trim().lowercase()
        if (want.length < 2) return null
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        val (label, pkg) = apps.firstOrNull { it.first.lowercase() == want }
            ?: apps.filter { it.first.lowercase().startsWith("$want ") }.minByOrNull { it.first.length }
            ?: return null
        val launch = pm.getLaunchIntentForPackage(pkg) ?: return null
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Opening $label."
    }

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): String {
        if (hour !in 0..23 || minute !in 0..59) return "Invalid alarm time."
        return try {
            context.startActivity(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            "Alarm set for ${formatClock(hour, minute)}."
        } catch (_: ActivityNotFoundException) {
            "No clock app available to set an alarm."
        }
    }

    fun setTimer(context: Context, seconds: Int, label: String): String {
        if (seconds !in 1..86_400) return "Timer duration must be between 1 second and 24 hours."
        return try {
            context.startActivity(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label.take(80))
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            "Timer started for ${formatSpan(seconds)}."
        } catch (_: ActivityNotFoundException) {
            val cal = Calendar.getInstance().apply { add(Calendar.SECOND, seconds + 59) }
            setAlarm(context, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), label.ifBlank { "Timer" })
        }
    }

    fun setVolume(context: Context, percent: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val clamped = percent.coerceIn(0, 100)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (clamped * max / 100.0).roundToInt().coerceAtLeast(if (clamped > 0) 1 else 0)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return if (clamped == 0) "Media muted." else "Volume set to $clamped%."
    }

    fun mediaKey(context: Context, keyCode: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return "Media command sent."
    }

    fun setTorch(context: Context, on: Boolean): String {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "This device has no flashlight."
            cm.setTorchMode(id, on)
            if (on) "Flashlight turned on." else "Flashlight turned off."
        } catch (_: Exception) {
            "Camera is busy; cannot toggle flashlight."
        }
    }

    fun batteryStatus(context: Context): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return "Battery is at $pct%${if (bm.isCharging) " and charging" else ""}."
    }

    fun dial(context: Context, number: String): String {
        val clean = number.filter { it.isDigit() || it == '+' }
        if (!Regex("""\+?\d{3,15}""").matches(clean)) return "Invalid phone number."
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", clean, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return "Opened dialer with $clean. Tap Call when ready."
    }

    fun openSettingsPage(context: Context, page: String): String {
        val action = when (page.lowercase()) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "overlay" -> Settings.ACTION_MANAGE_OVERLAY_PERMISSION
            "notifications" -> "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
            else -> Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Opening $page settings."
    }

    fun formatClock(h: Int, m: Int): String =
        "${if (h % 12 == 0) 12 else h % 12}:${"%02d".format(m)} ${if (h < 12) "AM" else "PM"}"

    fun formatSpan(s: Int): String = listOf(s / 3600 to "hour", s / 60 % 60 to "minute", s % 60 to "second")
        .filter { it.first > 0 }
        .joinToString(" ") { "${it.first} ${it.second}${if (it.first == 1) "" else "s"}" }
}

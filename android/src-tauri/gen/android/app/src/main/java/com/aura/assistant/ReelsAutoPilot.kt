package com.aura.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reels / Shorts Auto-Pilot (D8).
 * Adapted from DeepX Jarvis by Dipeshkrydv (PlaybackControl.kt & InstagramVoice.kt).
 *
 * - Default OFF until explicitly started by the user.
 * - Scoped to short-video apps (Instagram, YouTube Shorts, Facebook Reels, TikTok).
 * - Advances smoothly on configured interval and stops instantly on human touch,
 *   Volume Down, "stop", or leaving the video app.
 */
object ReelsAutoPilot {
    private const val PREFS = "aura_automation_v1"
    private const val KEY_INTERVAL = "reels_interval_sec"
    private val REEL_PACKAGES = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.instagram.lite",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
    )

    private val running = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())
    private var tick: Runnable? = null

    fun isRunning(): Boolean = running.get()
    fun isReelApp(pkg: String): Boolean = pkg in REEL_PACKAGES

    fun getIntervalSec(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_INTERVAL, 15).coerceIn(5, 60)

    fun start(
        context: Context,
        intervalSec: Int = getIntervalSec(context),
        swipeNext: () -> Boolean,
        canContinue: () -> Boolean,
    ): Boolean {
        stop()
        val safeSec = intervalSec.coerceIn(5, 60)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_INTERVAL, safeSec).apply()
        running.set(true)
        SafetyGuard.resetYieldFlag()
        val r = object : Runnable {
            override fun run() {
                if (!running.get() || SafetyGuard.hasHumanYielded() || !canContinue()) {
                    stop()
                    return
                }
                swipeNext()
                if (running.get()) handler.postDelayed(this, safeSec * 1000L)
            }
        }
        tick = r
        handler.postDelayed(r, safeSec * 1000L)
        return true
    }

    fun stop() {
        running.set(false)
        tick?.let { handler.removeCallbacks(it) }
        tick = null
    }
}

package com.aura.assistant

import android.content.Context
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hands-Free Continuous Auto-Scroll Controller (D7).
 * Adapted from DeepX Jarvis by Dipeshkrydv (AutomationSettings.kt & PlaybackControl.kt).
 *
 * - Supports down / up / left / right with configurable speed (700ms..12000ms).
 * - Pauses automatically on human touch takeover or blocked/password screens.
 * - Stop phrases work across EN / HI / GU.
 */
object AutoScrollController {
    private const val PREFS = "aura_automation_v1"
    private const val KEY_INTERVAL = "scroll_interval_ms"
    private const val KEY_DIRECTION = "scroll_direction"
    const val DEFAULT_INTERVAL_MS = 2600L
    const val MIN_INTERVAL_MS = 700L
    const val MAX_INTERVAL_MS = 12_000L
    private val VALID_DIRS = setOf("down", "up", "left", "right")

    private val running = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var activeDirection = "down"
    @Volatile private var activeIntervalMs = DEFAULT_INTERVAL_MS
    private var tickRunnable: Runnable? = null

    fun isRunning(): Boolean = running.get()
    fun direction(): String = activeDirection

    fun getIntervalMs(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_INTERVAL, DEFAULT_INTERVAL_MS).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)

    fun setIntervalMs(context: Context, ms: Long) {
        val clamped = ms.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        activeIntervalMs = clamped
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_INTERVAL, clamped).apply()
    }

    fun getDirection(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DIRECTION, "down")?.takeIf { it in VALID_DIRS } ?: "down"

    fun start(
        context: Context,
        direction: String = "down",
        intervalMs: Long = getIntervalMs(context),
        performSwipe: (String) -> Boolean,
        canContinue: () -> Boolean,
    ): Boolean {
        stop()
        val dir = direction.trim().lowercase().takeIf { it in VALID_DIRS } ?: "down"
        activeDirection = dir
        activeIntervalMs = intervalMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DIRECTION, dir).putLong(KEY_INTERVAL, activeIntervalMs).apply()
        running.set(true)
        SafetyGuard.resetYieldFlag()
        val r = object : Runnable {
            override fun run() {
                if (!running.get() || SafetyGuard.hasHumanYielded() || !canContinue()) {
                    stop()
                    return
                }
                performSwipe(activeDirection)
                if (running.get()) handler.postDelayed(this, activeIntervalMs)
            }
        }
        tickRunnable = r
        handler.postDelayed(r, 400L)
        return true
    }

    fun stop() {
        running.set(false)
        tickRunnable?.let { handler.removeCallbacks(it) }
        tickRunnable = null
    }

    fun buildSwipePath(direction: String, width: Float, height: Float): Path = Path().apply {
        val cx = width * 0.5f
        val cy = height * 0.5f
        when (direction) {
            "up" -> { moveTo(cx, height * 0.30f); lineTo(cx, height * 0.72f) }
            "left" -> { moveTo(width * 0.22f, cy); lineTo(width * 0.80f, cy) }
            "right" -> { moveTo(width * 0.80f, cy); lineTo(width * 0.22f, cy) }
            else -> { moveTo(cx, height * 0.72f); lineTo(cx, height * 0.28f) }
        }
    }

    private val STOP_RX = Regex(
        """(?<![\p{L}\p{M}\p{N}])(stop|pause|ruko|roko|band karo|bas karo|रोको|रुको|बंद करो|રોકો|બંધ કરો)(?![\p{L}\p{M}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    fun isStopPhrase(text: String): Boolean = STOP_RX.containsMatchIn(text.trim())
}

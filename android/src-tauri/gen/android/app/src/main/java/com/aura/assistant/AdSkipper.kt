package com.aura.assistant

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Safe Opt-In Auto-Skip Ads Helper (D9).
 * Adapted from DeepX Jarvis by Dipeshkrydv (SkydiveAccessibilityService.kt ad-skip logic).
 *
 * - Default OFF until explicitly enabled by the user.
 * - Scoped strictly to known media/video apps.
 * - Allowlists ONLY exact safe Skip labels/IDs; NEVER taps buy/install/subscribe/open/download.
 */
object AdSkipper {
    private const val PREFS = "aura_automation_v1"
    private const val KEY_ENABLED = "auto_skip_ads_enabled"
    private const val COOLDOWN_MS = 1800L

    private val MEDIA_PACKAGES = setOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.google.android.youtube.tv",
        "com.netflix.mediaclient",
        "com.vimeo.android.videoapp",
        "in.startv.hotstar",
        "com.jio.media.ondemand",
        "com.mxtech.videoplayer.ad",
    )

    private val EXACT_SKIP_LABELS = setOf(
        "skip", "skip ad", "skip ads", "skip video", "skip intro", "skip recap",
        "विज्ञापन छोड़ें", "छोड़ें", "છોડો",
    )

    private val SKIP_RES_HINTS = listOf(
        "skip_ad", "modern_skip_ad", "ad_skip", "skip_button", "player_skip",
    )

    private val FORBIDDEN_WORDS = listOf(
        "install", "buy", "pay", "subscribe", "upgrade", "trial", "download", "open app", "shop", "order",
    )

    val skippedCount = AtomicInteger(0)
    private val lastSkipAt = AtomicLong(0L)

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, on).apply()
    }

    fun isMediaApp(pkg: String): Boolean = pkg in MEDIA_PACKAGES

    fun trySkip(root: AccessibilityNodeInfo?, pkg: String, nowMs: Long = System.currentTimeMillis()): String? {
        if (root == null || !isMediaApp(pkg)) return null
        if (nowMs - lastSkipAt.get() < COOLDOWN_MS) return null
        val match = findSkipNode(root, 0) ?: return null
        val ok = match.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (ok) {
            lastSkipAt.set(nowMs)
            skippedCount.incrementAndGet()
            return "Skipped ad"
        }
        return null
    }

    private fun findSkipNode(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 20 || !node.isVisibleToUser || SafetyGuard.isSecureOrPasswordNode(node)) return null
        val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        val combined = "$text $desc"
        if (node.isClickable && node.isEnabled && FORBIDDEN_WORDS.none { combined.contains(it) }) {
            val resId = node.viewIdResourceName?.substringAfterLast('/')?.lowercase().orEmpty()
            val labelOk = text in EXACT_SKIP_LABELS || desc in EXACT_SKIP_LABELS
            val resOk = SKIP_RES_HINTS.any { resId.contains(it) } && (text.isEmpty() || text.contains("skip"))
            if (labelOk || resOk) return node
        }
        for (i in 0 until node.childCount) {
            findSkipNode(node.getChild(i), depth + 1)?.let { return it }
        }
        return null
    }
}

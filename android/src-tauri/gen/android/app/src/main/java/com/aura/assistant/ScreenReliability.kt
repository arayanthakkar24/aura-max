package com.aura.assistant

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Screen Reliability, Fast Verified Tapping & Stale-Tree Interlock (D4).
 * Adapted from DeepX Jarvis by Dipeshkrydv (ScreenReliability.kt, ActionVerifier.kt,
 * ActiveWindowResolver.kt, ScreenActionRecovery.kt).
 */
object ScreenReliability {
    /** Fast non-degenerate tap stroke duration (matches DeepX v4.7.0 DeviceProbe verification). */
    const val TAP_STROKE_MS = 32L
    const val SHOW_NUMBERS_TTL_MS = 30_000L

    data class TreeEpoch(
        val pkg: String,
        val windowId: Int,
        val fingerprint: Long,
        val createdAtMs: Long,
    )

    data class ActionCheck(
        val changed: Boolean,
        val windowSwitched: Boolean,
        val summary: String,
    )

    fun makeEpoch(pkg: String, windowId: Int, labels: List<String>, nowMs: Long = System.currentTimeMillis()): TreeEpoch =
        TreeEpoch(pkg, windowId, SafetyGuard.computeUiFingerprint(pkg, windowId, labels), nowMs)

    fun isEpochFresh(epoch: TreeEpoch, currentPkg: String, currentWindowId: Int, maxAgeMs: Long = SHOW_NUMBERS_TTL_MS, nowMs: Long = System.currentTimeMillis()): Boolean =
        epoch.pkg == currentPkg &&
            (epoch.windowId == -1 || currentWindowId == -1 || epoch.windowId == currentWindowId) &&
            (nowMs - epoch.createdAtMs) in 0L..maxAgeMs

    fun verifyOutcome(before: TreeEpoch, after: TreeEpoch): ActionCheck {
        val windowSwitched = before.pkg != after.pkg || (before.windowId != -1 && after.windowId != -1 && before.windowId != after.windowId)
        val changed = windowSwitched || before.fingerprint != after.fingerprint
        return ActionCheck(
            changed = changed,
            windowSwitched = windowSwitched,
            summary = when {
                windowSwitched -> "window changed"
                changed -> "screen updated"
                else -> "no change detected"
            },
        )
    }

    /** Rejects stale/shifted/password nodes right before dispatch. */
    fun stillValidForTap(node: AccessibilityNodeInfo?, expectedBounds: Rect, expectedWindowId: Int): Boolean =
        SafetyGuard.verifyNodeStillFresh(node, expectedBounds, expectedWindowId, maxDriftPx = 36)
}

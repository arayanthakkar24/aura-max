package com.aura.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Floating Pointer Cursor & Ripple Marker (D6).
 * Idle rocking phase adapted from DeepX Jarvis by Dipeshkrydv (CursorIdle.kt, originally MIT joyride).
 */
class PointerCursorView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private var cursorX = -1f
    private var cursorY = -1f
    private var accentColor = Color.parseColor("#FF4FA3")
    private var rippleAlpha = 0
    private var rippleRadius = 0f
    private var rippleX = 0f
    private var rippleY = 0f
    private var idleResumeAt = 0L
    private var lastMoveAt = 0L

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f * d; color = accentColor }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; color = accentColor }
    private val arrow = Path().apply {
        moveTo(0f, 0f)
        lineTo(0f, 22f * d)
        lineTo(6.5f * d, 16.5f * d)
        lineTo(11f * d, 25f * d)
        lineTo(14.5f * d, 23.2f * d)
        lineTo(10f * d, 14.8f * d)
        lineTo(17.5f * d, 14.2f * d)
        close()
    }

    fun setAccent(hex: String) {
        accentColor = runCatching { Color.parseColor(hex) }.getOrDefault(Color.parseColor("#FF4FA3"))
        strokePaint.color = accentColor
        ripplePaint.color = accentColor
        invalidate()
    }

    fun moveToPoint(x: Float, y: Float) {
        cursorX = x
        cursorY = y
        val now = SystemClock.uptimeMillis()
        lastMoveAt = now
        idleResumeAt = now + 260L
        invalidate()
    }

    fun showTapRipple(x: Float, y: Float) {
        rippleX = x
        rippleY = y
        rippleRadius = 8f * d
        rippleAlpha = 230
        invalidate()
    }

    fun currentPoint(): Pair<Float, Float>? = if (cursorX >= 0f && cursorY >= 0f) cursorX to cursorY else null

    private fun idleAngle(now: Long): Float {
        if (now < idleResumeAt) return 0f
        val phase = (now % 4800L) * (2.0 * PI / 4800.0)
        return (-3.5 * sin(phase) - 0.75 * sin(2.0 * phase)).toFloat()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        if (rippleAlpha > 0) {
            ripplePaint.alpha = rippleAlpha
            canvas.drawCircle(rippleX, rippleY, rippleRadius, ripplePaint)
            rippleRadius += 2.8f * d
            rippleAlpha = (rippleAlpha - 16).coerceAtLeast(0)
            postInvalidateDelayed(16)
        }
        if (cursorX >= 0f && cursorY >= 0f) {
            canvas.save()
            canvas.translate(cursorX, cursorY)
            canvas.rotate(idleAngle(now))
            canvas.drawPath(arrow, fillPaint)
            canvas.drawPath(arrow, strokePaint)
            canvas.restore()
            if (now - lastMoveAt < 10_000L) postInvalidateDelayed(33)
        }
    }
}

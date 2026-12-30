package com.aura.assistant.automation

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

/**
 * Clean-room electric-blue Show Numbers overlay drawing readable numbered badges
 * over actionable Accessibility nodes without intercepting touches.
 */
data class NumberedTarget(
    val number: Int,
    val label: String,
    val bounds: Rect,
)

class ShowNumbersView(context: Context) : View(context) {
    private var targets: List<NumberedTarget> = emptyList()
    private val targetRect = RectF()
    private val badgeRect = RectF()

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60A1E3A")
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4429A9FF")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F0FBFF")
        textSize = 28f * context.resources.displayMetrics.scaledDensity / 2f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun updateTargets(list: List<NumberedTarget>) {
        targets = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val pad = 6f * density
        val badgeH = 22f * density
        val radius = 6f * density

        for (t in targets) {
            targetRect.set(t.bounds)
            canvas.drawRoundRect(targetRect, radius, radius, highlightPaint)

            val label = t.number.toString()
            val badgeW = maxOf(badgeH, textPaint.measureText(label) + pad * 2f)
            val left = targetRect.left.coerceIn(0f, (width - badgeW).coerceAtLeast(0f))
            val top = (targetRect.top - badgeH * 0.25f).coerceIn(0f, (height - badgeH).coerceAtLeast(0f))
            badgeRect.set(left, top, left + badgeW, top + badgeH)

            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, boxPaint)
            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, strokePaint)
            val textY = badgeRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, badgeRect.centerX(), textY, textPaint)
        }
    }
}

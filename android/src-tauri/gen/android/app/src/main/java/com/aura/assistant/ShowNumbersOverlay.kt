package com.aura.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

data class NumberedTarget(val number: Int, val label: String, val bounds: Rect, val windowId: Int = -1)

/** Readable numbered badges over actionable Accessibility nodes tinted with Aura's active accent color. */
class ShowNumbersView(context: Context) : View(context) {
    private var targets: List<NumberedTarget> = emptyList()
    private val targetRect = RectF()
    private val badgeRect = RectF()

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E60B1220"); style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF4FA3"); style = Paint.Style.STROKE; strokeWidth = 3f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * context.resources.displayMetrics.density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun setAccent(hex: String) {
        strokePaint.color = runCatching { Color.parseColor(hex) }.getOrDefault(Color.parseColor("#FF4FA3"))
        invalidate()
    }

    fun updateTargets(list: List<NumberedTarget>) {
        targets = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val pad = 6f * d
        val badgeH = 22f * d
        for (t in targets) {
            targetRect.set(t.bounds)
            val txt = t.number.toString()
            val badgeW = maxOf(badgeH, textPaint.measureText(txt) + pad * 2f)
            val left = targetRect.left.coerceIn(0f, (width - badgeW).coerceAtLeast(0f))
            val top = (targetRect.top - badgeH * 0.25f).coerceIn(0f, (height - badgeH).coerceAtLeast(0f))
            badgeRect.set(left, top, left + badgeW, top + badgeH)
            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, boxPaint)
            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, strokePaint)
            val y = badgeRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(txt, badgeRect.centerX(), y, textPaint)
        }
    }
}

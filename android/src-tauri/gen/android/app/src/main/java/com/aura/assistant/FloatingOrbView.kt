package com.aura.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight animated floating orb supporting both user choices:
 * - "neural": luminous pulsing core with orbiting energy particles
 * - "classic": rotating geometric filament web orb
 * Uses the user's chosen accent color (never fixed red).
 */
class FloatingOrbView(context: Context) : View(context) {
    private var accentColor = Color.parseColor("#22d3ee")
    private var style = "neural" // "neural" | "classic"
    private var phase = 0f
    private val arcRect = RectF()

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.FILL
        color = Color.argb(228, 8, 12, 22)
    }

    fun configure(accentHex: String, orbStyle: String) {
        accentColor = runCatching { Color.parseColor(accentHex) }.getOrDefault(accentColor)
        style = if (orbStyle == "classic") "classic" else "neural"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f
        if (r <= 2f) return

        val red = Color.red(accentColor)
        val green = Color.green(accentColor)
        val blue = Color.blue(accentColor)

        canvas.drawCircle(cx, cy, r * 0.96f, bgPaint)

        // Ambient radial glow
        haloPaint.shader = RadialGradient(
            cx, cy, r * 0.95f,
            intArrayOf(
                Color.argb(135, red, green, blue),
                Color.argb(45, red, green, blue),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.15f, 0.6f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r * 0.95f, haloPaint)

        val deg = phase * 360f
        if (style == "classic") {
            // Rotating filament web rings
            ringPaint.strokeWidth = r * 0.055f
            for (i in 0 until 4) {
                ringPaint.color = Color.argb(170 - i * 25, red, green, blue)
                val rx = r * (0.76f - i * 0.06f)
                val ry = r * (0.34f + (i % 2) * 0.22f)
                canvas.save()
                canvas.rotate(deg * (if (i % 2 == 0) 1f else -1f) + i * 45f, cx, cy)
                arcRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
                canvas.drawOval(arcRect, ringPaint)
                canvas.restore()
            }
            corePaint.color = Color.argb(230, minOf(255, red + 90), minOf(255, green + 90), minOf(255, blue + 90))
            canvas.drawCircle(cx, cy, r * 0.2f, corePaint)
        } else {
            // Neural particle orb
            ringPaint.strokeWidth = r * 0.07f
            ringPaint.color = Color.argb(210, red, green, blue)
            val ringR = r * 0.78f
            arcRect.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
            canvas.drawArc(arcRect, deg, 115f, false, ringPaint)
            canvas.drawArc(arcRect, deg + 180f, 115f, false, ringPaint)

            // Orbiting energy dots
            val orbitR = r * 0.62f
            for (i in 0 until 8) {
                val a = (phase * 2.0 * PI) + (i * PI / 4.0)
                val px = cx + (cos(a) * orbitR).toFloat()
                val py = cy + (sin(a) * orbitR).toFloat()
                dotPaint.color = Color.argb(if (i % 2 == 0) 220 else 130, minOf(255, red + 60), minOf(255, green + 60), minOf(255, blue + 60))
                canvas.drawCircle(px, py, r * (if (i % 2 == 0) 0.08f else 0.055f), dotPaint)
            }

            // Luminous inner sphere
            val pulse = 0.36f + 0.05f * sin(phase * 4.0 * PI).toFloat()
            corePaint.shader = RadialGradient(
                cx, cy, r * pulse,
                intArrayOf(Color.WHITE, accentColor, Color.argb(120, red, green, blue)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(cx, cy, r * pulse, corePaint)
            corePaint.shader = null
        }

        // Outer crisp accent stroke
        ringPaint.strokeWidth = r * 0.055f
        ringPaint.color = Color.argb(235, red, green, blue)
        canvas.drawCircle(cx, cy, r * 0.92f, ringPaint)

        phase = (phase + 0.012f) % 1f
        postInvalidateDelayed(33L) // ~30 fps, battery-friendly
    }
}

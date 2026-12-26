package com.raizo.standingfromtheedge.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View

/**
 * Modern Blue splash backdrop: deep midnight navy field, luminous electric-blue
 * sweeping halo arcs, and delicate ambient dots echoing the Modern Blue app logo.
 */
class EntryArtView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cx = w / 2f
        val cy = h * 0.44f
        val span = maxOf(w, h).toFloat()

        bgPaint.shader = RadialGradient(
            cx, cy, span * 0.72f,
            intArrayOf(0xFF152A5E.toInt(), 0xFF0A142D.toInt(), 0xFF050A18.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        glowPaint.shader = RadialGradient(
            cx, cy, minOf(w, h) * 0.48f,
            intArrayOf(0x442E86FF, 0x16266BFF, 0x00050A18),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        ringPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(
                0x221E5EFF, 0xFF368BFF.toInt(), 0xFF7BE0FF.toInt(),
                0x22266BFF, 0xFF1E5EFF.toInt(), 0x221E5EFF
            ),
            floatArrayOf(0f, 0.22f, 0.42f, 0.65f, 0.85f, 1f)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.44f
        val density = resources.displayMetrics.density

        canvas.drawRect(0f, 0f, w, h, bgPaint)
        canvas.drawCircle(cx, cy, minOf(w, h) * 0.48f, glowPaint)

        val r1 = minOf(w, h) * 0.28f
        ringPaint.strokeWidth = 2.6f * density
        ringPaint.alpha = 215
        canvas.drawArc(RectF(cx - r1, cy - r1, cx + r1, cy + r1), 130f, 280f, false, ringPaint)

        val r2 = minOf(w, h) * 0.36f
        ringPaint.strokeWidth = 1.2f * density
        ringPaint.alpha = 95
        canvas.drawArc(RectF(cx - r2, cy - r2, cx + r2, cy + r2), -30f, 210f, false, ringPaint)

        // Subtle dot matrix constellation at top-right
        val step = 11f * density
        val startX = w * 0.72f
        val startY = h * 0.14f
        for (row in 0..5) {
            for (col in 0..5) {
                val fade = (1f - (row + col) / 11f).coerceIn(0f, 1f)
                dotPaint.color = Color.argb((120 * fade).toInt(), 120, 200, 255)
                canvas.drawCircle(startX + col * step, startY + row * step, 1.4f * density, dotPaint)
            }
        }
    }
}

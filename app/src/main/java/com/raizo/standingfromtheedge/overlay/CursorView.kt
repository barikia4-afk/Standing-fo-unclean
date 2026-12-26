package com.raizo.standingfromtheedge.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Sleek beveled floating pointer arrow with tapered glowing trail, click ripple
 * feedback, and scroll/drag indicator accents.
 * The arrow TIP sits at the exact view center (width/2, height/2) which maps
 * directly to (cursorX, cursorY) for pixel-accurate tapping and clicking.
 */
class CursorView(
    context: Context,
    private var pointerColor: Int,
    private var trailEnabled: Boolean
) : View(context) {
    private val density = resources.displayMetrics.density
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val arrowPath = Path()
    private val shadowPath = Path()
    private var trail: List<Pair<Float, Float>> = emptyList()
    private var centerX = 0f
    private var centerY = 0f
    private var rippleProgress = 0f
    private var mode = Mode.NORMAL

    enum class Mode { NORMAL, SCROLL, DRAG }

    fun configure(color: Int, trail: Boolean) {
        pointerColor = color
        trailEnabled = trail
        invalidate()
    }

    fun setMode(newMode: Mode) {
        if (mode != newMode) {
            mode = newMode
            invalidate()
        }
    }

    fun update(centerX: Float, centerY: Float, trail: List<Pair<Float, Float>>) {
        this.centerX = centerX
        this.centerY = centerY
        this.trail = trail
        invalidate()
    }

    fun pulseClick() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                rippleProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val tipX = width / 2f
        val tipY = height / 2f
        val activeColor = when (mode) {
            Mode.SCROLL -> 0xFF00D4FF.toInt()
            Mode.DRAG -> 0xFF16C98D.toInt()
            Mode.NORMAL -> pointerColor
        }

        // Smooth fading comet trail
        if (trailEnabled && trail.isNotEmpty()) {
            val count = trail.size
            trail.forEachIndexed { index, point ->
                val ratio = (index + 1f) / count.toFloat()
                val alpha = (ratio * ratio * 155f).toInt().coerceIn(10, 165)
                val r = (1.6f + ratio * 4.4f) * density
                trailPaint.color = withAlpha(activeColor, alpha)
                val dx = point.first - centerX
                val dy = point.second - centerY
                canvas.drawCircle(tipX + dx, tipY + dy, r, trailPaint)
            }
        }

        // Click shockwave ring expanding from the exact arrow tip
        if (rippleProgress > 0f && rippleProgress < 1f) {
            val rr = (4f + rippleProgress * 22f) * density
            val alpha = ((1f - rippleProgress) * 230f).toInt().coerceIn(0, 230)
            ripplePaint.color = withAlpha(activeColor, alpha)
            ripplePaint.strokeWidth = (2.8f * (1f - rippleProgress * 0.5f)) * density
            canvas.drawCircle(tipX, tipY, rr, ripplePaint)
        }

        // Subtle targeting dot at the exact tip
        fillPaint.shader = null
        fillPaint.color = withAlpha(activeColor, 180)
        canvas.drawCircle(tipX, tipY, 2.2f * density, fillPaint)

        // Beveled modern arrow path (tip anchored precisely at tipX, tipY)
        val s = 1.15f * density
        arrowPath.reset()
        arrowPath.moveTo(tipX, tipY)
        arrowPath.lineTo(tipX + 16f * s, tipY + 12f * s)
        arrowPath.lineTo(tipX + 9.2f * s, tipY + 13.4f * s)
        arrowPath.lineTo(tipX + 13.4f * s, tipY + 21.8f * s)
        arrowPath.lineTo(tipX + 9.4f * s, tipY + 23.6f * s)
        arrowPath.lineTo(tipX + 5.2f * s, tipY + 15.2f * s)
        arrowPath.lineTo(tipX + 0.5f * s, tipY + 19.8f * s)
        arrowPath.close()

        // Soft offset shadow for elevation over both light and dark apps
        shadowPath.set(arrowPath)
        shadowPath.offset(1.4f * density, 2.4f * density)
        fillPaint.color = 0x55000000
        canvas.drawPath(shadowPath, fillPaint)

        // Gradient arrow fill
        fillPaint.shader = LinearGradient(
            tipX, tipY, tipX + 16f * s, tipY + 24f * s,
            intArrayOf(lighten(activeColor, 0.45f), activeColor, darken(activeColor, 0.72f)),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(arrowPath, fillPaint)
        fillPaint.shader = null

        // Crisp luminous white edge stroke
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 1.65f * density
        canvas.drawPath(arrowPath, strokePaint)

        // Tiny mode halo beside the arrow when scrolling or dragging
        if (mode != Mode.NORMAL) {
            val badgeX = tipX + 20f * s
            val badgeY = tipY + 8f * s
            fillPaint.color = activeColor
            canvas.drawCircle(badgeX, badgeY, 4.2f * density, fillPaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 1.2f * density
            canvas.drawCircle(badgeX, badgeY, 4.2f * density, strokePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun darken(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    private fun lighten(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255)
    )
}

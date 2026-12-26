package com.raizo.standingfromtheedge.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Elegant compact pointer: a crisp white arrow whose TIP sits at the exact view
 * center (width/2, height/2) mapping directly to (cursorX, cursorY).
 * While the user is actively pressing (tap, hold or drag) the arrow morphs
 * into a grabbing hand for clear tactile feedback.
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
    private val shapePath = Path()
    private val shadowPath = Path()
    private val tmpRect = RectF()
    private var trail: List<Pair<Float, Float>> = emptyList()
    private var centerX = 0f
    private var centerY = 0f
    private var rippleProgress = 0f
    private var handProgress = 0f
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

    /** Pressing feedback: ripple shockwave plus a brief arrow -> hand morph. */
    fun pulseClick() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                rippleProgress = anim.animatedValue as Float
                handProgress = if (rippleProgress < 0.45f) rippleProgress / 0.45f else 1f - (rippleProgress - 0.45f) / 0.55f
                invalidate()
            }
            start()
        }
    }

    fun setHandActive(active: Boolean) {
        val target = if (active) 1f else 0f
        if (handProgress == target) return
        ValueAnimator.ofFloat(handProgress, target).apply {
            duration = 140L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                handProgress = anim.animatedValue as Float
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

        // Smooth fading comet trail behind the pointer
        if (trailEnabled && trail.isNotEmpty()) {
            val count = trail.size
            trail.forEachIndexed { index, point ->
                val ratio = (index + 1f) / count.toFloat()
                val alpha = (ratio * ratio * 150f).toInt().coerceIn(10, 150)
                val r = (1.4f + ratio * 4f) * density
                trailPaint.color = withAlpha(activeColor, alpha)
                val dx = point.first - centerX
                val dy = point.second - centerY
                canvas.drawCircle(tipX + dx, tipY + dy, r, trailPaint)
            }
        }

        // Click shockwave ring expanding from the pointer anchor
        if (rippleProgress > 0f && rippleProgress < 1f) {
            val rr = (4f + rippleProgress * 20f) * density
            val alpha = ((1f - rippleProgress) * 220f).toInt().coerceIn(0, 220)
            ripplePaint.color = withAlpha(activeColor, alpha)
            ripplePaint.strokeWidth = (2.6f * (1f - rippleProgress * 0.5f)) * density
            canvas.drawCircle(tipX, tipY, rr, ripplePaint)
        }

        if (handProgress > 0.02f) {
            drawHand(canvas, tipX, tipY, activeColor, handProgress)
        }
        if (handProgress < 0.98f) {
            drawArrow(canvas, tipX, tipY, activeColor, 1f - handProgress)
        }

        // Mode halo beside the pointer when scrolling or dragging
        if (mode != Mode.NORMAL) {
            fillPaint.shader = null
            fillPaint.color = activeColor
            val badgeX = tipX + 18f * density
            val badgeY = tipY - 14f * density
            canvas.drawCircle(badgeX, badgeY, 4f * density, fillPaint)
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 1.2f * density
            canvas.drawCircle(badgeX, badgeY, 4f * density, strokePaint)
        }
    }

    /** Crisp white arrow with a colored edge; alpha 1 -> 0 as the hand takes over. */
    private fun drawArrow(canvas: Canvas, tipX: Float, tipY: Float, color: Int, alpha: Float) {
        val s = 0.95f * density
        shapePath.reset()
        shapePath.moveTo(tipX, tipY)
        shapePath.lineTo(tipX + 14.5f * s, tipY + 11f * s)
        shapePath.lineTo(tipX + 8.4f * s, tipY + 12.3f * s)
        shapePath.lineTo(tipX + 12.2f * s, tipY + 20f * s)
        shapePath.lineTo(tipX + 8.7f * s, tipY + 21.6f * s)
        shapePath.lineTo(tipX + 4.8f * s, tipY + 14f * s)
        shapePath.lineTo(tipX + 0.5f * s, tipY + 18.2f * s)
        shapePath.close()

        fillPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)

        // Soft offset shadow for elevation over both light and dark apps
        shadowPath.set(shapePath)
        shadowPath.offset(1.2f * density, 2.2f * density)
        fillPaint.shader = null
        fillPaint.color = 0x46000000
        canvas.drawPath(shadowPath, fillPaint)

        // Solid pearl-white body
        fillPaint.shader = LinearGradient(
            tipX, tipY, tipX + 14f * s, tipY + 20f * s,
            intArrayOf(Color.WHITE, withAlpha(Color.WHITE, 235)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(shapePath, fillPaint)
        fillPaint.shader = null

        // Thin luminous colored edge keeps the arrow visible on white pages
        strokePaint.color = withAlpha(color, (alpha * 255).toInt().coerceIn(0, 255))
        strokePaint.strokeWidth = 1.45f * density
        canvas.drawPath(shapePath, strokePaint)

        // Targeting dot exactly on the tip
        fillPaint.shader = null
        fillPaint.color = withAlpha(color, (alpha * 210).toInt().coerceIn(0, 255))
        canvas.drawCircle(tipX, tipY, 2f * density, fillPaint)
        fillPaint.alpha = 255
    }

    /** Grabbing hand: closed fist with knuckles and thumb, morphing in on press. */
    private fun drawHand(canvas: Canvas, cx: Float, cy: Float, color: Int, alpha: Float) {
        val u = 1.05f * density
        val a = (alpha * 255).toInt().coerceIn(0, 255)
        shapePath.reset()

        // Palm
        tmpRect.set(cx - 3.1f * u, cy - 0.8f * u, cx + 3.1f * u, cy + 4.1f * u)
        shapePath.addRoundRect(tmpRect, 1.6f * u, 1.6f * u, Path.Direction.CW)
        // Four folded fingers rising from the top of the palm
        val fingerW = 1.42f * u
        val fingerH = 3.6f * u
        val startX = cx - 3.1f * u + 0.12f * u
        for (i in 0 until 4) {
            val fx = startX + i * 1.55f * u
            tmpRect.set(fx, cy - fingerH, fx + fingerW, cy + 0.4f * u)
            shapePath.addRoundRect(tmpRect, fingerW / 2f, fingerW / 2f, Path.Direction.CW)
        }
        // Thumb wrapped across the lower palm
        tmpRect.set(cx - 4.9f * u, cy + 0.9f * u, cx - 1.7f * u, cy + 3f * u)
        shapePath.addRoundRect(tmpRect, 1.05f * u, 1.05f * u, Path.Direction.CW)

        fillPaint.alpha = a
        fillPaint.shader = null

        // Soft shadow
        shadowPath.set(shapePath)
        shadowPath.offset(1.2f * density, 2.2f * density)
        fillPaint.color = 0x46000000
        canvas.drawPath(shadowPath, fillPaint)

        // Pearl-white fist with colored edge
        fillPaint.color = Color.WHITE
        canvas.drawPath(shapePath, fillPaint)
        strokePaint.color = withAlpha(color, a)
        strokePaint.strokeWidth = 1.45f * density
        canvas.drawPath(shapePath, strokePaint)

        // Knuckle hint lines for depth
        strokePaint.color = withAlpha(color, (a * 0.55f).toInt().coerceIn(0, 255))
        strokePaint.strokeWidth = 0.9f * density
        val lineY = cy + 0.62f * u
        for (i in 0 until 3) {
            val lx = startX + (i + 1) * 1.55f * u
            canvas.drawLine(lx, lineY - 2.2f * u, lx, lineY, strokePaint)
        }
        fillPaint.alpha = 255
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
}

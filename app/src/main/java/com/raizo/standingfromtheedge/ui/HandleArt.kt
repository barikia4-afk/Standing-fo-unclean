package com.raizo.standingfromtheedge.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * Shared renderer for all nine sleek edge handle styles, led by "curve" —
 * a razor-clean edge-hugging curved blade inspired by the infographic tab pullers.
 * Used by both the live overlay handle and the Handle settings grid previews.
 */
object HandleArt {
    val STYLES = listOf(
        "curve", "pill", "glow", "aurora", "tab", "moon", "drop", "beads", "thread"
    )

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()

    /**
     * Draws one style inside [rect]. Set [fromRight] = true when drawing flush
     * against the right edge of the screen so curved styles bulge cleanly inward.
     */
    fun draw(
        canvas: Canvas,
        style: String,
        rect: RectF,
        base: Int,
        accent: Int,
        fromRight: Boolean = false
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val h = rect.height()
        val w = rect.width()
        val stub = (w * 0.34f).coerceAtLeast(3f)

        when (style) {
            "curve" -> drawCurve(canvas, rect, base, accent, fromRight)
            "thread" -> drawThread(canvas, cx, cy, h, stub, base, accent)
            "glow" -> drawGlow(canvas, cx, cy, h, w, base, accent)
            "beads" -> drawBeads(canvas, cx, cy, h, w, base, accent)
            "drop" -> drawDrop(canvas, cx, cy, h, w, base, accent)
            "moon" -> drawMoon(canvas, rect, base, accent, fromRight)
            "tab" -> drawTab(canvas, rect, base, accent, fromRight)
            "aurora" -> drawAurora(canvas, cx, cy, h, w, base, accent)
            else -> drawPill(canvas, cx, cy, h, stub, base, accent)
        }
    }

    /** Sleek curved wing tab flush against the screen edge (like the 01/02/03/04 pullers). */
    private fun drawCurve(
        canvas: Canvas, rect: RectF, base: Int, accent: Int, fromRight: Boolean
    ) {
        val top = rect.top
        val bottom = rect.bottom
        val h = rect.height()
        val edgeX = if (fromRight) rect.right else rect.left
        val dir = if (fromRight) -1f else 1f
        val peak = minOf(rect.width() * 0.72f, h * 0.28f).coerceAtLeast(8f)
        val tipX = edgeX + dir * peak
        val cy = rect.centerY()

        path.reset()
        path.moveTo(edgeX, top)
        path.cubicTo(
            edgeX, top + h * 0.24f,
            tipX, cy - h * 0.2f,
            tipX, cy
        )
        path.cubicTo(
            tipX, cy + h * 0.2f,
            edgeX, bottom - h * 0.24f,
            edgeX, bottom
        )
        path.close()

        // Subtle outer glow
        fillPaint.shader = null
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(accent, 55)
        canvas.save()
        canvas.translate(dir * 1.5f, 0f)
        canvas.drawPath(path, fillPaint)
        canvas.restore()

        fillPaint.shader = LinearGradient(
            edgeX, top, tipX, bottom,
            intArrayOf(lighten(accent, 0.28f), base, darken(base, 0.72f)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, fillPaint)

        // Crisp luminous inner edge rim
        strokePaint.color = withAlpha(lighten(accent, 0.65f), 205)
        strokePaint.strokeWidth = 1.4f
        canvas.drawPath(path, strokePaint)

        // Tiny glowing indicator bar along the bulge
        strokePaint.color = withAlpha(Color.WHITE, 215)
        strokePaint.strokeWidth = 2f
        strokePaint.strokeCap = Paint.Cap.ROUND
        val barX = edgeX + dir * peak * 0.55f
        canvas.drawLine(barX, cy - h * 0.14f, barX, cy + h * 0.14f, strokePaint)
    }

    private fun drawPill(
        canvas: Canvas, cx: Float, cy: Float, h: Float, w: Float, base: Int, accent: Int
    ) {
        val left = cx - w / 2f
        val top = cy - h / 2f
        val r = w / 2f
        fillPaint.shader = LinearGradient(
            left, top, left + w, top + h,
            intArrayOf(lighten(accent, 0.3f), base, darken(base, 0.72f)),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), r, r, fillPaint)
        strokePaint.color = withAlpha(lighten(accent, 0.6f), 160)
        strokePaint.strokeWidth = 1.2f
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), r, r, strokePaint)
    }

    private fun drawThread(
        canvas: Canvas, cx: Float, cy: Float, h: Float, stub: Float, base: Int, accent: Int
    ) {
        strokePaint.color = base
        strokePaint.strokeWidth = stub * 0.5f
        strokePaint.strokeCap = Paint.Cap.ROUND
        val step = stub * 2.1f
        var y = cy - h / 2f + step / 2f
        while (y < cy + h / 2f) {
            canvas.drawLine(cx, y, cx, (y + step * 0.5f).coerceAtMost(cy + h / 2f), strokePaint)
            y += step
        }
        fillPaint.shader = null
        fillPaint.color = lighten(accent, 0.3f)
        fillPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy - h / 2f, stub * 0.5f, fillPaint)
        canvas.drawCircle(cx, cy + h / 2f, stub * 0.5f, fillPaint)
    }

    private fun drawGlow(
        canvas: Canvas, cx: Float, cy: Float, h: Float, w: Float, base: Int, accent: Int
    ) {
        val haloR = maxOf(w * 0.8f, h * 0.22f)
        fillPaint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(withAlpha(accent, 175), withAlpha(base, 70), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, haloR, fillPaint)
        fillPaint.shader = LinearGradient(
            cx, cy - h / 2f, cx, cy + h / 2f,
            intArrayOf(withAlpha(lighten(accent, 0.45f), 255), base, withAlpha(lighten(accent, 0.45f), 255)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        val bw = (w * 0.2f).coerceAtLeast(3f)
        canvas.drawRoundRect(
            RectF(cx - bw / 2f, cy - h * 0.44f, cx + bw / 2f, cy + h * 0.44f),
            bw / 2f, bw / 2f, fillPaint
        )
    }

    private fun drawBeads(
        canvas: Canvas, cx: Float, cy: Float, h: Float, w: Float, base: Int, accent: Int
    ) {
        val count = 5
        val r = (w * 0.28f).coerceAtMost(h / (count * 2.2f)).coerceAtLeast(2.5f)
        val span = h - r * 2f
        for (i in 0 until count) {
            val by = cy - span / 2f + span * i / (count - 1)
            fillPaint.shader = RadialGradient(
                cx - r * 0.3f, by - r * 0.3f, r,
                intArrayOf(lighten(accent, 0.5f), base, darken(base, 0.65f)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            fillPaint.style = Paint.Style.FILL
            canvas.drawCircle(cx, by, r, fillPaint)
            strokePaint.color = withAlpha(lighten(accent, 0.6f), 120)
            strokePaint.strokeWidth = 0.8f
            canvas.drawCircle(cx, by, r, strokePaint)
        }
    }

    private fun drawDrop(
        canvas: Canvas, cx: Float, cy: Float, h: Float, w: Float, base: Int, accent: Int
    ) {
        val r = w * 0.36f
        path.reset()
        path.moveTo(cx, cy + h / 2f)
        path.quadTo(cx - r * 1.4f, cy + h * 0.08f, cx - r, cy - h / 2f + r)
        path.quadTo(cx, cy - h / 2f - r * 0.25f, cx + r, cy - h / 2f + r)
        path.quadTo(cx + r * 1.4f, cy + h * 0.08f, cx, cy + h / 2f)
        path.close()
        fillPaint.shader = LinearGradient(
            cx - r, cy - h / 2f, cx + r, cy + h / 2f,
            intArrayOf(lighten(accent, 0.35f), base, darken(base, 0.6f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawPath(path, fillPaint)
        strokePaint.color = withAlpha(lighten(accent, 0.6f), 160)
        strokePaint.strokeWidth = 1f
        canvas.drawPath(path, strokePaint)
    }

    private fun drawMoon(
        canvas: Canvas, rect: RectF, base: Int, accent: Int, fromRight: Boolean
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = minOf(rect.height() * 0.46f, rect.width() * 0.72f)
        path.reset()
        if (fromRight) {
            path.addArc(RectF(cx - r, cy - r, cx + r, cy + r), 100f, 160f)
            path.addArc(RectF(cx - r * 1.75f, cy - r, cx + r * 0.25f, cy + r), -80f, -160f)
        } else {
            path.addArc(RectF(cx - r, cy - r, cx + r, cy + r), -80f, 160f)
            path.addArc(RectF(cx - r * 0.25f, cy - r, cx + r * 1.75f, cy + r), 100f, -160f)
        }
        path.close()
        fillPaint.shader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            intArrayOf(lighten(accent, 0.35f), base), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawPath(path, fillPaint)
        strokePaint.color = withAlpha(lighten(accent, 0.6f), 180)
        strokePaint.strokeWidth = 1f
        canvas.drawPath(path, strokePaint)
    }

    private fun drawTab(
        canvas: Canvas, rect: RectF, base: Int, accent: Int, fromRight: Boolean
    ) {
        val cy = rect.centerY()
        val h = rect.height() * 0.86f
        val top = cy - h / 2f
        val bottom = cy + h / 2f
        val tabW = (rect.width() * 0.56f).coerceAtLeast(8f)
        val left = if (fromRight) rect.right - tabW else rect.left
        val right = if (fromRight) rect.right else rect.left + tabW
        val rad = tabW * 0.55f
        val radii = if (fromRight) {
            floatArrayOf(rad, rad, 0f, 0f, 0f, 0f, rad, rad)
        } else {
            floatArrayOf(0f, 0f, rad, rad, rad, rad, 0f, 0f)
        }
        path.reset()
        path.addRoundRect(RectF(left, top, right, bottom), radii, Path.Direction.CW)
        fillPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(lighten(accent, 0.2f), base, darken(base, 0.78f)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawPath(path, fillPaint)
        strokePaint.color = withAlpha(lighten(accent, 0.65f), 210)
        strokePaint.strokeWidth = 1.4f
        canvas.drawPath(path, strokePaint)
        fillPaint.shader = null
        fillPaint.color = Color.WHITE
        canvas.drawCircle((left + right) / 2f, cy, minOf(tabW * 0.18f, 3.5f), fillPaint)
    }

    private fun drawAurora(
        canvas: Canvas, cx: Float, cy: Float, h: Float, w: Float, base: Int, accent: Int
    ) {
        val halfW = (w * 0.3f).coerceAtLeast(4f)
        val top = cy - h / 2f
        fillPaint.shader = LinearGradient(
            cx - halfW, top, cx + halfW, top + h,
            intArrayOf(0xFF00E5FF.toInt(), accent, 0xFF7C4DFF.toInt(), base, darken(base, 0.7f)),
            floatArrayOf(0f, 0.25f, 0.55f, 0.8f, 1f), Shader.TileMode.CLAMP
        )
        fillPaint.style = Paint.Style.FILL
        canvas.drawRoundRect(
            RectF(cx - halfW, top, cx + halfW, top + h),
            halfW, halfW, fillPaint
        )
        strokePaint.color = withAlpha(Color.WHITE, 165)
        strokePaint.strokeWidth = 1.2f
        canvas.drawRoundRect(
            RectF(cx - halfW, top, cx + halfW, top + h),
            halfW, halfW, strokePaint
        )
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha shl 24)

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun lighten(color: Int, amount: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

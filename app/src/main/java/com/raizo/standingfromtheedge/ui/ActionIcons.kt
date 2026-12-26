package com.raizo.standingfromtheedge.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.raizo.standingfromtheedge.settings.Actions
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws crisp vector icons on Canvas for every pie slice action so the radial
 * menu and its preview stay sharp at every density without extra bitmap assets.
 */
object ActionIcons {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val path = Path()

    fun draw(canvas: Canvas, actionId: String, cx: Float, cy: Float, size: Float, color: Int) {
        val r = size * 0.5f
        stroke.color = color
        stroke.strokeWidth = (size * 0.115f).coerceAtLeast(1.6f)
        fill.color = color

        when (actionId) {
            Actions.APP_LAUNCHER -> {
                val box = r * 0.46f
                val gap = r * 0.14f
                for (row in 0..1) {
                    for (col in 0..1) {
                        val lx = cx + if (col == 0) -(gap + box) else gap
                        val ty = cy + if (row == 0) -(gap + box) else gap
                        val corner = box * 0.28f
                        canvas.drawRoundRect(RectF(lx, ty, lx + box, ty + box), corner, corner, fill)
                    }
                }
            }
            Actions.AI_ASSISTANT -> {
                // 4-point sparkle star + subtle dot
                path.reset()
                path.moveTo(cx, cy - r * 0.92f)
                path.quadTo(cx + r * 0.12f, cy - r * 0.12f, cx + r * 0.92f, cy)
                path.quadTo(cx + r * 0.12f, cy + r * 0.12f, cx, cy + r * 0.92f)
                path.quadTo(cx - r * 0.12f, cy + r * 0.12f, cx - r * 0.92f, cy)
                path.quadTo(cx - r * 0.12f, cy - r * 0.12f, cx, cy - r * 0.92f)
                path.close()
                canvas.drawPath(path, fill)
                canvas.drawCircle(cx + r * 0.62f, cy - r * 0.62f, r * 0.16f, fill)
            }
            Actions.AI_ASK_PAGE -> {
                val doc = RectF(cx - r * 0.62f, cy - r * 0.78f, cx + r * 0.62f, cy + r * 0.78f)
                canvas.drawRoundRect(doc, r * 0.18f, r * 0.18f, stroke)
                canvas.drawLine(cx - r * 0.3f, cy - r * 0.28f, cx + r * 0.3f, cy - r * 0.28f, stroke)
                canvas.drawLine(cx - r * 0.3f, cy + r * 0.05f, cx + r * 0.3f, cy + r * 0.05f, stroke)
                canvas.drawLine(cx - r * 0.3f, cy + r * 0.38f, cx + r * 0.08f, cy + r * 0.38f, stroke)
            }
            Actions.AI_TRANSLATE -> {
                canvas.drawCircle(cx, cy, r * 0.76f, stroke)
                canvas.drawOval(RectF(cx - r * 0.34f, cy - r * 0.76f, cx + r * 0.34f, cy + r * 0.76f), stroke)
                canvas.drawLine(cx - r * 0.72f, cy, cx + r * 0.72f, cy, stroke)
            }
            Actions.CURSOR_TOGGLE -> {
                path.reset()
                path.moveTo(cx - r * 0.42f, cy - r * 0.74f)
                path.lineTo(cx + r * 0.56f, cy + r * 0.08f)
                path.lineTo(cx + r * 0.06f, cy + r * 0.18f)
                path.lineTo(cx + r * 0.32f, cy + r * 0.68f)
                path.lineTo(cx + r * 0.08f, cy + r * 0.8f)
                path.lineTo(cx - r * 0.18f, cy + r * 0.3f)
                path.lineTo(cx - r * 0.42f, cy + r * 0.6f)
                path.close()
                canvas.drawPath(path, fill)
            }
            Actions.TRACKPAD_TOGGLE -> {
                canvas.drawCircle(cx, cy, r * 0.74f, stroke)
                canvas.drawCircle(cx, cy, r * 0.3f, fill)
            }
            Actions.BACK -> {
                path.reset()
                path.moveTo(cx + r * 0.28f, cy - r * 0.58f)
                path.lineTo(cx - r * 0.34f, cy)
                path.lineTo(cx + r * 0.28f, cy + r * 0.58f)
                canvas.drawPath(path, stroke)
            }
            Actions.HOME -> {
                path.reset()
                path.moveTo(cx - r * 0.74f, cy - r * 0.04f)
                path.lineTo(cx, cy - r * 0.72f)
                path.lineTo(cx + r * 0.74f, cy - r * 0.04f)
                canvas.drawPath(path, stroke)
                path.reset()
                path.moveTo(cx - r * 0.48f, cy - r * 0.04f)
                path.lineTo(cx - r * 0.48f, cy + r * 0.68f)
                path.lineTo(cx + r * 0.48f, cy + r * 0.68f)
                path.lineTo(cx + r * 0.48f, cy - r * 0.04f)
                canvas.drawPath(path, stroke)
            }
            Actions.RECENTS -> {
                canvas.drawRoundRect(
                    RectF(cx - r * 0.58f, cy - r * 0.58f, cx + r * 0.58f, cy + r * 0.58f),
                    r * 0.22f, r * 0.22f, stroke
                )
            }
            Actions.NOTIFICATIONS -> {
                path.reset()
                path.moveTo(cx - r * 0.56f, cy + r * 0.34f)
                path.lineTo(cx - r * 0.46f, cy - r * 0.22f)
                path.quadTo(cx, cy - r * 0.88f, cx + r * 0.46f, cy - r * 0.22f)
                path.lineTo(cx + r * 0.56f, cy + r * 0.34f)
                path.close()
                canvas.drawPath(path, stroke)
                canvas.drawCircle(cx, cy + r * 0.6f, r * 0.16f, fill)
            }
            Actions.QUICK_SETTINGS -> {
                for (i in -1..1) {
                    val y = cy + i * r * 0.48f
                    canvas.drawLine(cx - r * 0.68f, y, cx + r * 0.68f, y, stroke)
                    val knobX = cx + when (i) {
                        -1 -> -r * 0.24f
                        0 -> r * 0.3f
                        else -> -r * 0.1f
                    }
                    canvas.drawCircle(knobX, y, r * 0.18f, fill)
                }
            }
            Actions.LOCK -> {
                canvas.drawRoundRect(
                    RectF(cx - r * 0.56f, cy - r * 0.1f, cx + r * 0.56f, cy + r * 0.72f),
                    r * 0.2f, r * 0.2f, fill
                )
                canvas.drawArc(
                    RectF(cx - r * 0.36f, cy - r * 0.74f, cx + r * 0.36f, cy + r * 0.08f),
                    180f, 180f, false, stroke
                )
            }
            Actions.SCREENSHOT -> {
                val c = r * 0.68f
                val arm = r * 0.34f
                // Four viewfinder corners
                canvas.drawLine(cx - c, cy - c, cx - c + arm, cy - c, stroke)
                canvas.drawLine(cx - c, cy - c, cx - c, cy - c + arm, stroke)
                canvas.drawLine(cx + c, cy - c, cx + c - arm, cy - c, stroke)
                canvas.drawLine(cx + c, cy - c, cx + c, cy - c + arm, stroke)
                canvas.drawLine(cx - c, cy + c, cx - c + arm, cy + c, stroke)
                canvas.drawLine(cx - c, cy + c, cx - c, cy + c - arm, stroke)
                canvas.drawLine(cx + c, cy + c, cx + c - arm, cy + c, stroke)
                canvas.drawLine(cx + c, cy + c, cx + c, cy + c - arm, stroke)
                canvas.drawCircle(cx, cy, r * 0.2f, fill)
            }
            else -> {
                canvas.drawCircle(cx, cy, r * 0.45f, stroke)
                for (i in 0..3) {
                    val a = Math.toRadians((i * 90).toDouble())
                    canvas.drawCircle(
                        cx + cos(a).toFloat() * r * 0.45f,
                        cy + sin(a).toFloat() * r * 0.45f,
                        r * 0.1f, fill
                    )
                }
            }
        }
    }

    /** Draws a regular hexagon centered at (cx, cy), used for infographic badge nodes. */
    fun drawHexagon(canvas: Canvas, cx: Float, cy: Float, radius: Float, paint: Paint) {
        path.reset()
        for (i in 0..5) {
            val angle = Math.toRadians((60 * i - 30).toDouble())
            val px = cx + cos(angle).toFloat() * radius
            val py = cy + sin(angle).toFloat() * radius
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, paint)
    }
}

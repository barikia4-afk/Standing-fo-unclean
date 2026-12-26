package com.raizo.standingfromtheedge.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/** Sleek translucent micro close pill paired with the remote cursor orb (never blocks the arrow tip). */
class CloseButtonView(
    context: Context,
    private val onClose: () -> Unit
) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val density = resources.displayMetrics.density
    private var pressed = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * (if (pressed) 0.5f else 0.42f)
        fill.color = if (pressed) 0xFFFF5C72.toInt() else 0xE6E2384B.toInt()
        canvas.drawCircle(cx, cy, r, fill)
        stroke.color = if (pressed) Color.WHITE else 0x88FFFFFF.toInt()
        stroke.strokeWidth = 1.2f * density
        canvas.drawCircle(cx, cy, r, stroke)
        cross.color = Color.WHITE
        val crossW = if (pressed) 2.1f else 1.8f
        cross.strokeWidth = crossW * density
        val arm = r * 0.36f
        canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, cross)
        canvas.drawLine(cx + arm, cy - arm, cx - arm, cy + arm, cross)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressed = true; invalidate(); return true }
            MotionEvent.ACTION_UP -> {
                pressed = false
                invalidate()
                onClose()
                return true
            }
            MotionEvent.ACTION_CANCEL -> { pressed = false; invalidate(); return true }
        }
        return super.onTouchEvent(event)
    }
}

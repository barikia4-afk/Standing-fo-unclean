package com.raizo.standingfromtheedge.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.raizo.standingfromtheedge.settings.ThemePalette
import kotlin.math.abs
import kotlin.math.pow

/**
 * Minimal frosted glass floating micro-orb that controls the cursor remotely
 * without placing any trackpad platform or box across the screen.
 *
 * Gestures:
 * - Glide/slide from orb -> moves the floating pointer smoothly at a distance
 *   (with velocity acceleration so tiny thumb moves reach every corner).
 * - Single tap -> clicks at the pointer arrow tip.
 * - Double tap -> toggles Scroll mode (vertical slides scroll the page).
 * - Hold (460 ms) -> drag-and-drop mode at the pointer tip.
 */
class CursorOrbView(
    context: Context,
    private var palette: ThemePalette,
    private var subtleGhost: Boolean,
    private val controller: CursorController
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val handler = Handler(Looper.getMainLooper())

    private var lastX = 0f
    private var lastY = 0f
    private var totalMove = 0f
    private var downTime = 0L
    private var lastTapTime = 0L
    private var pressed = false
    private var scrollMode = false
    private var dragActive = false
    private var dragMoved = false
    private var multiTouch = false

    private val longPressRunnable = Runnable {
        if (!scrollMode && totalMove < 10f * density) {
            dragActive = true
            dragMoved = false
            runCatching { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
            controller.setCursorMode(CursorView.Mode.DRAG)
            controller.startLongPress()
            invalidate()
        }
    }

    fun updateStyle(palette: ThemePalette, subtleGhost: Boolean) {
        this.palette = palette
        this.subtleGhost = subtleGhost
        alpha = when {
            pressed || scrollMode || dragActive -> 0.96f
            subtleGhost -> 0.28f
            else -> 0.62f
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * (if (pressed) 0.42f else 0.37f)
        val ringColor = when {
            dragActive -> 0xFF16C98D.toInt()
            scrollMode -> 0xFF00D4FF.toInt()
            else -> palette.accent
        }

        // Translucent pearl glass body (inspired by Wabi Glass)
        fill.shader = RadialGradient(
            cx - r * 0.22f, cy - r * 0.28f, r * 1.15f,
            intArrayOf(
                withAlpha(Color.WHITE, if (palette.isDark) 58 else 210),
                withAlpha(palette.surface, if (palette.isDark) 135 else 165),
                withAlpha(ringColor, if (pressed) 130 else 48)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = null

        // Crisp glowing outer ring
        stroke.color = withAlpha(ringColor, if (pressed || scrollMode || dragActive) 245 else 175)
        stroke.strokeWidth = (if (pressed) 2.2f else 1.5f) * density
        canvas.drawCircle(cx, cy, r, stroke)

        // Subtle inner pearl core
        val coreR = r * 0.34f
        fill.color = withAlpha(if (pressed || scrollMode || dragActive) ringColor else Color.WHITE, 215)
        canvas.drawCircle(cx, cy, coreR, fill)

        // Tiny scroll chevrons inside the orb when Scroll mode is active
        if (scrollMode) {
            stroke.color = Color.WHITE
            stroke.strokeWidth = 1.6f * density
            stroke.strokeCap = Paint.Cap.ROUND
            val arm = r * 0.2f
            val dy = r * 0.58f
            canvas.drawLine(cx - arm, cy - dy + arm * 0.6f, cx, cy - dy, stroke)
            canvas.drawLine(cx, cy - dy, cx + arm, cy - dy + arm * 0.6f, stroke)
            canvas.drawLine(cx - arm, cy + dy - arm * 0.6f, cx, cy + dy, stroke)
            canvas.drawLine(cx, cy + dy, cx + arm, cy + dy - arm * 0.6f, stroke)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                lastX = event.rawX
                lastY = event.rawY
                totalMove = 0f
                multiTouch = false
                dragActive = false
                dragMoved = false
                downTime = System.currentTimeMillis()
                animate().alpha(0.96f).setDuration(90L).start()
                controller.onPointerPressChanged(true)
                invalidate()
                handler.postDelayed(longPressRunnable, 460L)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouch = event.pointerCount >= 2
                handler.removeCallbacks(longPressRunnable)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val x = event.rawX
                val y = event.rawY
                val rawDx = x - lastX
                val rawDy = y - lastY
                val stepMag = abs(rawDx) + abs(rawDy)
                totalMove += stepMag
                if (totalMove > 10f * density) handler.removeCallbacks(longPressRunnable)

                // Smooth non-linear acceleration: fine precision on slow moves,
                // long effortless reach across the whole screen on fast flicks.
                val boost = (1f + (stepMag / (9f * density)).coerceIn(0f, 2.2f).pow(1.15f))
                val dx = rawDx * boost
                val dy = rawDy * boost

                if (scrollMode || multiTouch) {
                    controller.scrollBy(rawDy * 2.4f)
                } else if (dragActive) {
                    dragMoved = true
                    controller.dragBy(dx, dy)
                } else {
                    controller.moveBy(dx, dy)
                }
                lastX = x
                lastY = y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                pressed = false
                controller.onPointerPressChanged(false)
                val now = System.currentTimeMillis()
                val elapsed = now - downTime
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    when {
                        dragActive -> {
                            controller.finishLongPress(dragMoved)
                            dragActive = false
                            controller.setCursorMode(if (scrollMode) CursorView.Mode.SCROLL else CursorView.Mode.NORMAL)
                        }
                        totalMove < 12f * density && elapsed < 360L -> {
                            if (now - lastTapTime < 280L) {
                                scrollMode = !scrollMode
                                controller.setCursorMode(if (scrollMode) CursorView.Mode.SCROLL else CursorView.Mode.NORMAL)
                                runCatching { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                                lastTapTime = 0L
                            } else {
                                controller.tap()
                                lastTapTime = now
                            }
                        }
                    }
                } else {
                    dragActive = false
                    controller.setCursorMode(if (scrollMode) CursorView.Mode.SCROLL else CursorView.Mode.NORMAL)
                }
                multiTouch = false
                val restAlpha = when {
                    scrollMode -> 0.88f
                    subtleGhost -> 0.28f
                    else -> 0.62f
                }
                animate().alpha(restAlpha).setDuration(200L).start()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
}

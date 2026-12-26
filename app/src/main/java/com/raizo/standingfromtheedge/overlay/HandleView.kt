package com.raizo.standingfromtheedge.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager.LayoutParams
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette
import com.raizo.standingfromtheedge.ui.HandleArt
import kotlin.math.abs

/**
 * Slim, stable, flicker-free corner/edge handle window.
 * Supports two natural gestures:
 * - Hold or swipe inward -> opens the radial menu and highlights slices as you glide.
 * - Quick tap or release without hovering a slice -> LATCHES the menu open stably
 *   so the user can comfortably tap any slice without holding their thumb down.
 */
class HandleView(
    context: Context,
    val side: SettingsStore.Side
) : View(context) {
    private val density = resources.displayMetrics.density
    private var baseColor = 0xFF368BFF.toInt()
    private var accentColor = 0xFF6AD4FF.toInt()
    private var style = "curve"
    private var idleAlpha = 0.82f
    private var downX = 0f
    private var downY = 0f
    private var maxDrag = 0f
    private var pieOpenedByThisTouch = false
    private var isHighlighted = false

    private val holdOpenRunnable = Runnable {
        if (!pieOpenedByThisTouch) {
            pieOpenedByThisTouch = OverlayController.openPie(side, downY)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val vInset = 6f * density
        // Visual blade sits flush against the owning screen edge while keeping a
        // slightly larger invisible touch grab area inside the window.
        val drawW = minOf(width.toFloat(), 26f * density)
        val rect = if (side == SettingsStore.Side.LEFT) {
            RectF(0f, vInset, drawW, height - vInset)
        } else {
            RectF(width - drawW, vInset, width.toFloat(), height - vInset)
        }
        HandleArt.draw(canvas, style, rect, baseColor, accentColor, fromRight = side == SettingsStore.Side.RIGHT)
    }

    /** Updates handle visual properties and computes WindowManager layout params in-place. */
    fun configure(
        config: SettingsStore.HandleConfig,
        palette: ThemePalette,
        screenW: Int,
        screenH: Int,
        keyboardInsetPx: Int
    ): LayoutParams {
        this.style = if (HandleArt.STYLES.contains(config.style)) config.style else "curve"
        val (base, accent) = resolveColors(config, palette)
        this.baseColor = base
        this.accentColor = accent
        this.idleAlpha = (config.visibilityPct / 100f).coerceIn(0.18f, 1f)

        // Respect Android's ~200 dp per-edge back-gesture exclusion cap.
        val maxStripPx = (200f * density).toInt()
        val desiredPx = (config.lengthDp * density + 12f * density).toInt()
        val stripH = minOf(desiredPx, maxStripPx).coerceAtLeast((54f * density).toInt())
        val stripW = (config.thicknessDp * 2.0f * density).toInt()
            .coerceIn((28f * density).toInt(), (40f * density).toInt())

        val availableH = (screenH - keyboardInsetPx).coerceAtLeast(stripH)
        val centerY = availableH * config.verticalPosPct / 100f
        val top = (centerY - stripH / 2f).toInt().coerceIn(0, (availableH - stripH).coerceAtLeast(0))
        val left = if (side == SettingsStore.Side.LEFT) 0 else (screenW - stripW).coerceAtLeast(0)

        systemGestureExclusionRects = listOf(Rect(0, 0, stripW, stripH))

        if (!isHighlighted) alpha = idleAlpha
        invalidate()

        return LayoutParams(
            stripW, stripH, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or
                LayoutParams.FLAG_NOT_TOUCH_MODAL or
                LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = left
            y = top
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                maxDrag = 0f
                pieOpenedByThisTouch = false
                animate().alpha(1f).setDuration(90L).start()
                postDelayed(holdOpenRunnable, HOLD_OPEN_MS)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                val dist = maxOf(abs(dx), abs(dy))
                if (dist > maxDrag) maxDrag = dist
                if (!pieOpenedByThisTouch) {
                    downY = event.rawY
                    // Swipe inward immediately opens the radial menu without lag.
                    val inward = if (side == SettingsStore.Side.LEFT) dx > 8f * density else dx < -8f * density
                    if (inward) {
                        removeCallbacks(holdOpenRunnable)
                        pieOpenedByThisTouch = OverlayController.openPie(side, event.rawY)
                    }
                }
                if (pieOpenedByThisTouch) {
                    OverlayController.onPiePointerMove(event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(holdOpenRunnable)
                if (!pieOpenedByThisTouch && maxDrag < 18f * density) {
                    // Quick tap toggles/latches the radial menu stably open.
                    OverlayController.openPie(side, event.rawY, latch = true)
                } else if (pieOpenedByThisTouch) {
                    OverlayController.onPiePointerUp(event.rawX, event.rawY)
                }
                pieOpenedByThisTouch = false
                if (!isHighlighted) animate().alpha(idleAlpha).setDuration(180L).start()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(holdOpenRunnable)
                if (pieOpenedByThisTouch) {
                    OverlayController.onPiePointerCancel(event.rawX, event.rawY)
                }
                pieOpenedByThisTouch = false
                if (!isHighlighted) animate().alpha(idleAlpha).setDuration(160L).start()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun highlight(pressedState: Boolean) {
        isHighlighted = pressedState
        animate().alpha(if (pressedState) 1f else idleAlpha).setDuration(140L).start()
        invalidate()
    }

    companion object {
        private const val HOLD_OPEN_MS = 120L

        fun resolveColors(config: SettingsStore.HandleConfig, palette: ThemePalette): Pair<Int, Int> =
            when (config.colorMode) {
                "accent" -> palette.accent to palette.accentGlow
                "contrast" -> palette.text to contrastAgainst(palette.text)
                "custom" -> config.customColor to contrastAgainst(config.customColor)
                else -> palette.accent to palette.accentGlow
            }

        private fun contrastAgainst(color: Int): Int {
            val luminance = 0.299f * Color.red(color) + 0.587f * Color.green(color) +
                0.114f * Color.blue(color)
            return if (luminance > 140f) 0xFF0A1228.toInt() else 0xFFFFFFFF.toInt()
        }
    }
}

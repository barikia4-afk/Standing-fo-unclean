package com.raizo.standingfromtheedge.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import com.raizo.standingfromtheedge.settings.Actions
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette
import com.raizo.standingfromtheedge.ui.ActionIcons
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Infographic radial half-circle menu combining:
 * - Segmented color-coded wheel wedges with vector icons & crisp labels
 * - 3D pop-out lift & luminous outer glow on the hovered/active slice
 * - Dotted connecting ring with hexagonal accent nodes
 * - Elevated frosted/navy central hub displaying active action name or Close
 * - Smooth spring unfold animation on open
 */
class PieMenuView(
    context: Context,
    val side: SettingsStore.Side,
    private val windowLeft: Int,
    private val windowTop: Int,
    val centerX: Float,
    val centerY: Float,
    val radiusPx: Float,
    val innerColor: Int,
    val slices: List<String>,
    val palette: ThemePalette,
    private val haptics: Boolean,
    private val onSelect: (String) -> Unit,
    private val onDismiss: () -> Unit
) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(3f * density, 5f * density), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val hubSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val innerRadius = radiusPx * 0.34f
    private var selectedIndex = -1
    private var openProgress = 0f
    private var isLatched = false
    private val arcRect = RectF()

    init {
        ValueAnimator.ofFloat(0.2f, 1f).apply {
            duration = 250L
            interpolator = OvershootInterpolator(1.15f)
            addUpdateListener { anim ->
                openProgress = anim.animatedValue as Float
                alpha = (openProgress * 1.15f).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    fun setLatched(latched: Boolean) {
        isLatched = latched
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (slices.isEmpty()) return

        val scale = openProgress.coerceAtLeast(0.05f)
        val rOuter = radiusPx * scale
        val rInner = innerRadius * scale
        val step = 180f / slices.size
        val baseAngle = if (side == SettingsStore.Side.RIGHT) 90f else -90f
        val gap = if (slices.size >= 7) 2.2f else 3.2f

        // Subtle outer soft shadow ring behind the whole wheel
        val bgHaloR = rOuter + 14f * density
        glowPaint.shader = RadialGradient(
            centerX, centerY, bgHaloR,
            intArrayOf(
                withAlpha(if (palette.isDark) 0xFF040816.toInt() else 0xFF1A2945.toInt(), 110),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centerX, centerY, bgHaloR, glowPaint)
        glowPaint.shader = null

        // Dotted infographic track connecting slice nodes
        val nodeRingR = rOuter + 7f * density
        dashPaint.color = withAlpha(palette.accentGlow, 125)
        dashPaint.strokeWidth = 1.4f * density
        canvas.drawArc(
            RectF(centerX - nodeRingR, centerY - nodeRingR, centerX + nodeRingR, centerY + nodeRingR),
            baseAngle, 180f, false, dashPaint
        )

        for (i in slices.indices) {
            val actionId = slices[i]
            val accent = Actions.sliceColor(actionId, i)
            val highlighted = i == selectedIndex
            val start = baseAngle + i * step + gap / 2f
            val sweep = (step - gap).coerceAtLeast(4f)
            val midDeg = start + sweep / 2f
            val midRad = Math.toRadians(midDeg.toDouble())

            // 3D pop-out lift when active (inspired by the extruded slab reference)
            val lift = if (highlighted) 9f * density else 0f
            val ox = cos(midRad).toFloat() * lift
            val oy = sin(midRad).toFloat() * lift
            val sliceOuter = rOuter + if (highlighted) 4f * density else 0f

            canvas.save()
            canvas.translate(ox, oy)

            // Active slice luminous glow halo
            if (highlighted) {
                glowPaint.color = withAlpha(accent, 90)
                arcRect.set(
                    centerX - sliceOuter - 3f * density,
                    centerY - sliceOuter - 3f * density,
                    centerX + sliceOuter + 3f * density,
                    centerY + sliceOuter + 3f * density
                )
                canvas.drawArc(arcRect, start - 1f, sweep + 2f, true, glowPaint)
            }

            // Main frosted/tinted wedge surface
            arcRect.set(
                centerX - sliceOuter, centerY - sliceOuter,
                centerX + sliceOuter, centerY + sliceOuter
            )
            val baseFill = if (highlighted) {
                accent
            } else if (palette.isDark) {
                blend(palette.pieFill, accent, 0.2f)
            } else {
                blend(palette.pieFill, accent, 0.14f)
            }
            fill.shader = LinearGradient(
                centerX, centerY - sliceOuter, centerX, centerY + sliceOuter,
                intArrayOf(
                    withAlpha(lighten(baseFill, if (highlighted) 0.18f else 0.08f), if (highlighted) 250 else palette.glassAlpha),
                    withAlpha(darken(baseFill, if (highlighted) 0.86f else 0.9f), if (highlighted) 250 else palette.glassAlpha)
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawArc(arcRect, start, sweep, true, fill)
            fill.shader = null

            // Crisp color-coded outer arc strip (10-step infographic wheel style)
            stroke.color = if (highlighted) Color.WHITE else withAlpha(accent, 235)
            stroke.strokeWidth = (if (highlighted) 4f else 3.2f) * density
            canvas.drawArc(arcRect, start, sweep, false, stroke)

            // Subtle border separating slices
            stroke.color = if (highlighted) withAlpha(Color.WHITE, 230) else withAlpha(palette.border, 145)
            stroke.strokeWidth = (if (highlighted) 1.8f else 1f) * density
            canvas.drawArc(arcRect, start, sweep, true, stroke)

            // Icon + compact label positioned cleanly along the wedge midline
            val contentR = (rInner + sliceOuter) * 0.53f
            val ix = centerX + cos(midRad).toFloat() * contentR
            val iy = centerY + sin(midRad).toFloat() * contentR
            val iconSize = (if (highlighted) 20f else 17f) * density
            val iconColor = if (highlighted) Color.WHITE else if (palette.isDark) Color.WHITE else palette.text
            ActionIcons.draw(canvas, actionId, ix, iy - 5f * density, iconSize, iconColor)

            label.color = if (highlighted) Color.WHITE else palette.text
            label.textSize = (if (highlighted) 10.5f else 9.5f) * density
            canvas.drawText(Actions.shortLabel(actionId), ix, iy + 13f * density, label)

            canvas.restore()

            // Hexagonal infographic node perched along the outer dotted track
            val nx = centerX + cos(midRad).toFloat() * (nodeRingR + if (highlighted) 6f * density else 0f)
            val ny = centerY + sin(midRad).toFloat() * (nodeRingR + if (highlighted) 6f * density else 0f)
            val hexR = (if (highlighted) 5.8f else 4.2f) * density
            fill.color = if (highlighted) accent else palette.surface
            ActionIcons.drawHexagon(canvas, nx, ny, hexR, fill)
            stroke.color = if (highlighted) Color.WHITE else accent
            stroke.strokeWidth = 1.4f * density
            ActionIcons.drawHexagon(canvas, nx, ny, hexR, stroke)
        }

        // Elevated circular center hub showing hovered action name or Close
        glowPaint.color = withAlpha(if (selectedIndex >= 0) Actions.sliceColor(slices[selectedIndex], selectedIndex) else innerColor, 95)
        canvas.drawCircle(centerX, centerY, rInner + 5f * density, glowPaint)

        val hubColor = if (selectedIndex >= 0) {
            darken(Actions.sliceColor(slices[selectedIndex], selectedIndex), 0.76f)
        } else {
            innerColor
        }
        fill.shader = RadialGradient(
            centerX - rInner * 0.25f, centerY - rInner * 0.3f, rInner * 1.25f,
            intArrayOf(lighten(hubColor, 0.25f), hubColor, darken(hubColor, 0.7f)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(centerX, centerY, rInner, fill)
        fill.shader = null

        stroke.color = withAlpha(Color.WHITE, 195)
        stroke.strokeWidth = 2f * density
        canvas.drawCircle(centerX, centerY, rInner, stroke)

        // Text inside the visible half of the central hub
        val textShiftX = if (side == SettingsStore.Side.RIGHT) -rInner * 0.38f else rInner * 0.38f
        if (selectedIndex in slices.indices) {
            hubSub.color = Color.WHITE
            hubSub.isFakeBoldText = true
            hubSub.textSize = 10f * density
            canvas.drawText(Actions.shortLabel(slices[selectedIndex]), centerX + textShiftX, centerY + 3.5f * density, hubSub)
        } else if (isLatched) {
            hubSub.color = withAlpha(Color.WHITE, 230)
            hubSub.isFakeBoldText = true
            hubSub.textSize = 15f * density
            canvas.drawText("×", centerX + textShiftX, centerY + 5f * density, hubSub)
        }
    }

    /** Returns slice index under raw screen coords, -2 for central hub, or -1 outside. */
    fun hitTest(rawX: Float, rawY: Float): Int {
        val x = rawX - windowLeft
        val y = rawY - windowTop
        val dx = x - centerX
        val dy = y - centerY
        val dist = sqrt(dx * dx + dy * dy)
        if (dist <= innerRadius * 1.05f) return HIT_HUB
        if (dist > radiusPx + 24f * density || slices.isEmpty()) return HIT_OUTSIDE

        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (angle < 0) angle += 360f
        val step = 180f / slices.size
        val relative = if (side == SettingsStore.Side.RIGHT) {
            angle - 90f
        } else {
            (if (angle > 270f) angle - 360f else angle) + 90f
        }
        if (relative < -8f || relative > 188f) return HIT_OUTSIDE
        return (relative.coerceIn(0f, 179.99f) / step).toInt().coerceIn(0, slices.size - 1)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                updateSelection(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                updateSelection(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val hit = hitTest(event.rawX, event.rawY)
                val prevSelected = selectedIndex
                selectedIndex = -1
                invalidate()
                if (hit in slices.indices) {
                    onSelect(slices[hit])
                } else if (hit == HIT_HUB || hit == HIT_OUTSIDE) {
                    // Only dismiss if user tapped hub/outside while already latched.
                    if (isLatched || prevSelected >= 0) {
                        onDismiss()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                selectedIndex = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateSelection(rawX: Float, rawY: Float) {
        val hit = hitTest(rawX, rawY)
        val idx = if (hit in slices.indices) hit else -1
        if (idx != selectedIndex) {
            selectedIndex = idx
            invalidate()
            if (haptics && idx >= 0) {
                runCatching { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun blend(a: Int, b: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.rgb(
            (Color.red(a) * inv + Color.red(b) * ratio).toInt().coerceIn(0, 255),
            (Color.green(a) * inv + Color.green(b) * ratio).toInt().coerceIn(0, 255),
            (Color.blue(a) * inv + Color.blue(b) * ratio).toInt().coerceIn(0, 255)
        )
    }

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

    companion object {
        const val HIT_OUTSIDE = -1
        const val HIT_HUB = -2
    }
}

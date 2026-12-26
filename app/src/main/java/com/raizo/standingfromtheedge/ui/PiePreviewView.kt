package com.raizo.standingfromtheedge.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.raizo.standingfromtheedge.settings.Actions
import com.raizo.standingfromtheedge.settings.ThemePalette
import kotlin.math.cos
import kotlin.math.sin

/** Live preview of the infographic radial wheel, hex nodes, hub, and modern pointer arrow. */
class PiePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrow = Path()

    private var palette: ThemePalette = ThemePalette.PRESETS.first()
    private var innerColor: Int = 0xFF1A5CFF.toInt()
    private var slices: List<String> = listOf(
        Actions.CURSOR_TOGGLE, Actions.BACK, Actions.HOME, Actions.RECENTS, Actions.SCREENSHOT
    )
    private var cursorColor: Int = 0xFF368BFF.toInt()
    private var trail: Boolean = true

    fun render(
        palette: ThemePalette,
        innerColor: Int,
        slices: List<String>,
        cursorColor: Int,
        trail: Boolean
    ) {
        this.palette = palette
        this.innerColor = innerColor
        this.slices = slices
        this.cursorColor = cursorColor
        this.trail = trail
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val density = resources.displayMetrics.density

        // Background gradient matching active theme
        fill.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(palette.background, palette.surface),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(RectF(0f, 0f, w, h), 18f * density, 18f * density, fill)
        fill.shader = null

        // Subtle dot matrix grid on left
        dot.color = withAlpha(palette.accent, 34)
        var y = 14f * density
        while (y < h - 10f * density) {
            var x = 14f * density
            while (x < w * 0.56f) {
                canvas.drawCircle(x, y, 1.1f * density, dot)
                x += 14f * density
            }
            y += 14f * density
        }

        // Infographic radial wheel on right edge
        val radius = (h * 0.42f).coerceAtMost(w * 0.34f)
        val cx = w - 12f * density
        val cy = h / 2f
        val items = slices.ifEmpty { listOf(Actions.BACK, Actions.HOME, Actions.RECENTS, Actions.LOCK) }
        val step = 180f / items.size
        val arcRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        for (i in items.indices) {
            val id = items[i]
            val accent = Actions.sliceColor(id, i)
            val start = 90f + i * step + 1.5f
            val sweep = (step - 3f).coerceAtLeast(6f)
            val isDemoActive = i == 1.coerceAtMost(items.lastIndex)
            val mid = Math.toRadians((start + sweep / 2f).toDouble())
            val lift = if (isDemoActive) 6f * density else 0f

            canvas.save()
            canvas.translate(cos(mid).toFloat() * lift, sin(mid).toFloat() * lift)
            fill.color = if (isDemoActive) accent else withAlpha(accent, if (palette.isDark) 62 else 40)
            canvas.drawArc(arcRect, start, sweep, true, fill)
            stroke.color = if (isDemoActive) Color.WHITE else accent
            stroke.strokeWidth = (if (isDemoActive) 2.2f else 2f) * density
            canvas.drawArc(arcRect, start, sweep, false, stroke)

            val lr = radius * 0.68f
            val ix = cx + cos(mid).toFloat() * lr
            val iy = cy + sin(mid).toFloat() * lr
            ActionIcons.draw(
                canvas, id, ix, iy, 13f * density,
                if (isDemoActive) Color.WHITE else palette.text
            )
            canvas.restore()

            // Hex node marker along outer arc
            val nr = radius + 6f * density + lift
            val nx = cx + cos(mid).toFloat() * nr
            val ny = cy + sin(mid).toFloat() * nr
            fill.color = if (isDemoActive) accent else palette.surface
            ActionIcons.drawHexagon(canvas, nx, ny, 3.6f * density, fill)
            stroke.color = accent
            stroke.strokeWidth = 1f * density
            ActionIcons.drawHexagon(canvas, nx, ny, 3.6f * density, stroke)
        }

        // Center hub
        val hubR = radius * 0.34f
        fill.shader = RadialGradient(
            cx - hubR * 0.25f, cy - hubR * 0.25f, hubR * 1.2f,
            intArrayOf(lighten(innerColor, 0.28f), innerColor),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, hubR, fill)
        fill.shader = null
        stroke.color = withAlpha(Color.WHITE, 210)
        stroke.strokeWidth = 1.6f * density
        canvas.drawCircle(cx, cy, hubR, stroke)

        // Sleek floating cursor arrow preview on left half
        val px = w * 0.27f
        val py = h * 0.42f
        if (trail) {
            for (i in 1..6) {
                val ratio = i / 6f
                dot.color = withAlpha(cursorColor, (ratio * ratio * 145).toInt())
                canvas.drawCircle(
                    px - (7 - i) * 10f * density,
                    py + (7 - i) * 5.2f * density,
                    (1.5f + ratio * 3.8f) * density, dot
                )
            }
        }
        val s = 1.05f * density
        arrow.reset()
        arrow.moveTo(px, py)
        arrow.lineTo(px + 15f * s, py + 11f * s)
        arrow.lineTo(px + 8.6f * s, py + 12.2f * s)
        arrow.lineTo(px + 12.5f * s, py + 20f * s)
        arrow.lineTo(px + 8.8f * s, py + 21.6f * s)
        arrow.lineTo(px + 4.8f * s, py + 13.8f * s)
        arrow.lineTo(px + 0.5f * s, py + 18f * s)
        arrow.close()
        fill.color = cursorColor
        canvas.drawPath(arrow, fill)
        stroke.color = Color.WHITE
        stroke.strokeWidth = 1.4f * density
        canvas.drawPath(arrow, stroke)

        // Label caption under arrow
        text.color = palette.muted
        text.textSize = 10f * density
        canvas.drawText("Remote Cursor", px + 8f * density, h - 18f * density, text)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun lighten(color: Int, amount: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * amount).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * amount).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * amount).toInt().coerceIn(0, 255)
    )
}

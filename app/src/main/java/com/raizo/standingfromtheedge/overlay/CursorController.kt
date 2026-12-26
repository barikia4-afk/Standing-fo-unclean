package com.raizo.standingfromtheedge.overlay

import android.app.Application
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import com.raizo.standingfromtheedge.R
import com.raizo.standingfromtheedge.accessibility.EdgeAccessibilityService
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette
import com.raizo.standingfromtheedge.shizuku.ShizukuBridge
import java.util.ArrayDeque
import java.util.concurrent.Executors

/**
 * Floating pointer controlled remotely via a tiny translucent frosted glass orb
 * — completely eliminating the old bulky bottom trackpad platform.
 *
 * With Shizuku: injects real SOURCE_MOUSE MotionEvents for Termux:X11 / VNC.
 * Without Shizuku: draws the sleek pointer arrow and dispatches Accessibility
 * taps/swipes at the exact arrow tip.
 */
object CursorController {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val injectionExecutor = Executors.newSingleThreadExecutor()
    private var app: Application? = null
    private var wm: WindowManager? = null
    private var cursorView: CursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var orbView: CursorOrbView? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var closeView: CloseButtonView? = null
    private var closeParams: WindowManager.LayoutParams? = null
    private val trail = ArrayDeque<Pair<Float, Float>>()
    private var cursorX = 0f
    private var cursorY = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var warnedNoShizuku = false

    private val hideRunnable = Runnable { hideAll() }

    fun attach(application: Application) {
        app = application
        wm = application.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        CursorControllerHost.hideAll = { hideAll() }
        CursorControllerHost.onSettingsChanged = { onSettingsChanged() }
        FeatureHooks.toggleCursor = { toggleCursor(application) }
        FeatureHooks.toggleTrackpad = { toggleOrb(application) }
    }

    fun isCursorVisible(): Boolean = cursorView != null

    fun isTrackpadVisible(): Boolean = orbView != null

    fun toggleCursor(context: Context) {
        if (cursorView != null) {
            hideAll()
            return
        }
        if (!canShow(context)) {
            Toast.makeText(context, R.string.toast_no_overlay, Toast.LENGTH_SHORT).show()
            return
        }
        val shizukuReady = ShizukuBridge.isReady()
        if (!shizukuReady && !warnedNoShizuku) {
            warnedNoShizuku = true
            Toast.makeText(context, R.string.toast_shizuku_needed, Toast.LENGTH_LONG).show()
        }
        val (w, h) = screenBounds()
        cursorX = w / 2f
        cursorY = h * 0.45f
        trail.clear()
        showCursorWindow()
        showOrbWindows()
        scheduleAutoHide()
        if (SettingsStore.get().settings.cursor.realMouseInjection && shizukuReady) {
            injectAsync { ShizukuBridge.injectMouse(MotionEvent.ACTION_MOVE, cursorX, cursorY, 0) }
        }
    }

    fun toggleOrb(context: Context) {
        if (orbView != null) {
            hideOrbWindows()
            return
        }
        if (!canShow(context)) {
            Toast.makeText(context, R.string.toast_no_overlay, Toast.LENGTH_SHORT).show()
            return
        }
        showOrbWindows()
    }

    fun setCursorMode(mode: CursorView.Mode) {
        cursorView?.setMode(mode)
        scheduleAutoHide()
    }

    /** Shows the grabbing hand on the pointer while the user presses the orb. */
    fun onPointerPressChanged(pressed: Boolean) {
        cursorView?.setHandActive(pressed)
    }

    private fun canShow(context: Context): Boolean {
        val enabled = SettingsStore.get().settings.masterEnabled
        val permitted = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        return enabled && permitted && OverlayController.isRunning()
    }

    private fun showCursorWindow() {
        val application = app ?: return
        val manager = wm ?: return
        val density = application.resources.displayMetrics.density
        val settings = SettingsStore.get().settings.cursor
        val size = (140f * density).toInt()

        val view = CursorView(application, settings.color, settings.trail)
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (cursorX - size / 2f).toInt()
            y = (cursorY - size / 2f).toInt()
            windowAnimations = 0
        }
        runCatching {
            manager.addView(view, lp)
            cursorView = view
            cursorParams = lp
            view.update(cursorX, cursorY, trail.toList())
        }.onFailure {
            runCatching { manager.removeViewImmediate(view) }
        }
    }

    /**
     * Old-style activation dot: a tiny anchor point with a close (X) button
     * above it — touching the dot (or anywhere nearby) wakes the pointer, then
     * sliding the finger anywhere moves the cursor remotely.
     */
    private fun showOrbWindows() {
        if (orbView != null) return
        val application = app ?: return
        val manager = wm ?: return
        val density = application.resources.displayMetrics.density
        val (w, h) = screenBounds()
        val kbd = keyboardInset()
        val palette = ThemePalette.byId(SettingsStore.get().settings.themePreset)
        // trackpadEnabled repurposed as "subtle ghost orb" when false vs standard pearl when true
        val subtleGhost = !SettingsStore.get().settings.cursor.trackpadEnabled

        val orbSize = (64f * density).toInt()
        val orbLeft = (w - orbSize - 18f * density).toInt().coerceAtLeast(0)
        val orbTop = (h - kbd - orbSize - 88f * density).toInt().coerceAtLeast(0)

        val orb = CursorOrbView(application, palette, subtleGhost, this)
        val orbLp = WindowManager.LayoutParams(
            orbSize, orbSize, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = orbLeft
            y = orbTop
            windowAnimations = 0
        }

        val closeSize = (32f * density).toInt()
        val close = CloseButtonView(application) { hideAll() }
        val closeLp = WindowManager.LayoutParams(
            closeSize, closeSize, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (orbLeft + (orbSize - closeSize) / 2f).toInt()
            y = (orbTop - closeSize - 8f * density).toInt().coerceAtLeast(0)
            windowAnimations = 0
        }

        runCatching {
            manager.addView(orb, orbLp)
            manager.addView(close, closeLp)
            orbView = orb
            orbParams = orbLp
            closeView = close
            closeParams = closeLp
            orb.updateStyle(palette, subtleGhost)
        }.onFailure {
            runCatching { manager.removeViewImmediate(orb) }
            runCatching { manager.removeViewImmediate(close) }
        }
    }

    /** Moves the pointer with speed/invert applied, zero flicker. */
    fun moveBy(dx: Float, dy: Float) {
        val settings = SettingsStore.get().settings.cursor
        val fx = (if (settings.invertX) -dx else dx) * settings.speed
        val fy = (if (settings.invertY) -dy else dy) * settings.speed
        val (w, h) = screenBounds()
        cursorX = (cursorX + fx).coerceIn(0f, w.toFloat())
        cursorY = (cursorY + fy).coerceIn(0f, h.toFloat())
        trail.addLast(cursorX to cursorY)
        while (trail.size > 10) trail.removeFirst()
        updateCursorPosition()
        scheduleAutoHide()
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync { ShizukuBridge.injectMouse(MotionEvent.ACTION_MOVE, cursorX, cursorY, 0) }
        }
    }

    fun scrollBy(deltaY: Float) {
        val settings = SettingsStore.get().settings.cursor
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync { ShizukuBridge.injectScroll(cursorX, cursorY, deltaY / 120f) }
        } else {
            val targetY = (cursorY + deltaY).coerceIn(40f, screenBounds().second - 40f)
            EdgeAccessibilityService.instance?.swipeAt(cursorX, cursorY, cursorX, targetY, 180L)
        }
        scheduleAutoHide()
    }

    fun tap() {
        cursorView?.pulseClick()
        val settings = SettingsStore.get().settings.cursor
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync { ShizukuBridge.clickAt(cursorX, cursorY) }
        }
        // Always run the accessibility tap as well — when Shizuku is not bound it
        // is the primary click path; when it is, the two are merged by the system.
        if (!settings.realMouseInjection || !ShizukuBridge.isReady()) {
            EdgeAccessibilityService.instance?.tapAt(cursorX, cursorY, false)
        }
        scheduleAutoHide()
    }

    fun startLongPress() {
        dragStartX = cursorX
        dragStartY = cursorY
        cursorView?.pulseClick()
        val settings = SettingsStore.get().settings.cursor
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync {
                ShizukuBridge.injectMouse(
                    MotionEvent.ACTION_BUTTON_PRESS, cursorX, cursorY, MotionEvent.BUTTON_PRIMARY
                )
            }
        } else {
            EdgeAccessibilityService.instance?.tapAt(cursorX, cursorY, true)
        }
        scheduleAutoHide()
    }

    fun dragBy(dx: Float, dy: Float) {
        moveBy(dx, dy)
        val settings = SettingsStore.get().settings.cursor
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync {
                ShizukuBridge.injectMouse(
                    MotionEvent.ACTION_MOVE, cursorX, cursorY, MotionEvent.BUTTON_PRIMARY
                )
            }
        }
    }

    fun finishLongPress(dragMoved: Boolean) {
        val settings = SettingsStore.get().settings.cursor
        if (settings.realMouseInjection && ShizukuBridge.isReady()) {
            injectAsync {
                ShizukuBridge.injectMouse(MotionEvent.ACTION_BUTTON_RELEASE, cursorX, cursorY, 0)
            }
        } else if (dragMoved) {
            EdgeAccessibilityService.instance?.swipeAt(dragStartX, dragStartY, cursorX, cursorY, 280L)
        }
        scheduleAutoHide()
    }

    private fun updateCursorPosition() {
        val manager = wm ?: return
        val view = cursorView ?: return
        val lp = cursorParams ?: return
        lp.x = (cursorX - view.width / 2f).toInt()
        lp.y = (cursorY - view.height / 2f).toInt()
        runCatching {
            manager.updateViewLayout(view, lp)
            view.update(cursorX, cursorY, trail.toList())
        }
    }

    private fun scheduleAutoHide() {
        mainHandler.removeCallbacks(hideRunnable)
        val seconds = SettingsStore.get().settings.cursor.autoHideSeconds.coerceIn(2, 30)
        mainHandler.postDelayed(hideRunnable, seconds * 1000L)
    }

    private fun hideCursorOnly() {
        val manager = wm ?: return
        cursorView?.let { runCatching { manager.removeViewImmediate(it) } }
        cursorView = null
        cursorParams = null
        trail.clear()
    }

    private fun hideOrbWindows() {
        val manager = wm ?: return
        orbView?.let { runCatching { manager.removeViewImmediate(it) } }
        closeView?.let { runCatching { manager.removeViewImmediate(it) } }
        orbView = null
        orbParams = null
        closeView = null
        closeParams = null
    }

    fun hideAll() {
        mainHandler.removeCallbacks(hideRunnable)
        hideCursorOnly()
        hideOrbWindows()
    }

    /** Updates cursor & orb appearance IN-PLACE with no blinking/teardown. */
    fun onSettingsChanged() {
        val application = app ?: return
        if (!canShow(application) || !OverlayController.isRunning()) {
            hideAll()
            return
        }
        val settings = SettingsStore.get().settings
        val palette = ThemePalette.byId(settings.themePreset)
        cursorView?.configure(settings.cursor.color, settings.cursor.trail)
        orbView?.updateStyle(palette, !settings.cursor.trackpadEnabled)
        if (cursorView != null) scheduleAutoHide()
    }

    private fun injectAsync(block: () -> Boolean) {
        injectionExecutor.execute { runCatching { block() } }
    }

    private fun screenBounds(): Pair<Int, Int> = OverlayController.screenMetrics()

    private fun keyboardInset(): Int {
        val display: Display = wm?.defaultDisplay ?: return 0
        val real = DisplayMetrics()
        val usable = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(real)
        @Suppress("DEPRECATION")
        display.getMetrics(usable)
        return (real.heightPixels - usable.heightPixels).coerceAtLeast(0)
    }
}

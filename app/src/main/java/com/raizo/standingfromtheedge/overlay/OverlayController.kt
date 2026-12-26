package com.raizo.standingfromtheedge.overlay

import android.app.Application
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.raizo.standingfromtheedge.settings.PermissionState
import com.raizo.standingfromtheedge.settings.SettingsStore
import com.raizo.standingfromtheedge.settings.ThemePalette

/**
 * Owns all overlay windows:
 * - Two rock-solid edge handles updated IN-PLACE (zero flicker/teardown on changes).
 * - One active radial pie menu supporting both swipe-to-select and latched sticky mode.
 * - Hooks for the floating cursor & remote orb.
 */
object OverlayController {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val handles = mutableMapOf<SettingsStore.Side, HandleView>()
    private var app: Application? = null
    private var wm: WindowManager? = null
    private var activePie: PieMenuView? = null
    private var activePieSide: SettingsStore.Side? = null
    private var started = false
    private var paused = false
    private var pendingRebuild = false

    private val settingsListener: () -> Unit = { onSettingsChanged() }
    private val contextListener: () -> Unit = { onContextChanged() }
    private val timeoutRunnable = Runnable { closePie() }

    fun attach(application: Application) {
        if (app == application) return
        app = application
        wm = application.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        SettingsStore.get().addListener(settingsListener)
        RuntimeContext.addListener(contextListener)
    }

    fun start() {
        started = true
        paused = false
        syncHandlesInPlace()
    }

    fun pause() {
        paused = true
        removeAllViews()
    }

    fun resume() {
        paused = false
        syncHandlesInPlace()
    }

    fun stop() {
        started = false
        paused = false
        removeAllViews()
    }

    fun currentSettings(): SettingsStore.AppSettings? = app?.let { SettingsStore.get().settings }

    fun isRunning(): Boolean = started && !paused

    private fun canShow(): Boolean {
        val application = app ?: return false
        if (!started || paused) return false
        val settings = SettingsStore.get().settings
        if (!settings.masterEnabled) return false
        return runCatching { Settings.canDrawOverlays(application) }.getOrDefault(false)
    }

    fun screenMetrics(): Pair<Int, Int> {
        val display: Display = wm?.defaultDisplay ?: return (1080 to 1920)
        val real = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(real)
        return real.widthPixels to real.heightPixels
    }

    private fun keyboardInsetPx(): Int {
        val display: Display = wm?.defaultDisplay ?: return 0
        val real = DisplayMetrics()
        val usable = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(real)
        @Suppress("DEPRECATION")
        display.getMetrics(usable)
        return (real.heightPixels - usable.heightPixels).coerceAtLeast(0)
    }

    /**
     * Updates existing HandleView windows in-place with updateViewLayout instead
     * of removing and re-adding them, eliminating handle flicker completely.
     */
    fun syncHandlesInPlace() {
        val application = app ?: return
        val manager = wm ?: return
        if (!canShow()) {
            handles.values.toList().forEach { safeRemove(it) }
            handles.clear()
            closePie()
            return
        }
        val settings = SettingsStore.get().settings
        val palette = ThemePalette.byId(settings.themePreset)
        val (screenW, screenH) = screenMetrics()
        val inset = keyboardInsetPx()

        for (side in SettingsStore.Side.entries) {
            val cfg = SettingsStore.get().handleConfig(side)
            val existing = handles[side]
            if (existing != null) {
                val lp = existing.configure(cfg, palette, screenW, screenH, if (cfg.stayAboveKeyboard) inset else 0)
                val updated = runCatching { manager.updateViewLayout(existing, lp) }.isSuccess
                if (!updated) {
                    safeRemove(existing)
                    handles.remove(side)
                }
            }
            if (!handles.containsKey(side)) {
                val view = HandleView(application, side)
                val lp = view.configure(cfg, palette, screenW, screenH, if (cfg.stayAboveKeyboard) inset else 0)
                try {
                    manager.addView(view, lp)
                    handles[side] = view
                } catch (_: Exception) {
                    removeAllViews()
                    return
                }
            }
        }
    }

    /** Kept for callers that previously invoked rebuildHandles(). */
    fun rebuildHandles() = syncHandlesInPlace()

    /** Opens the radial menu for [side]. When [latch] is true it stays stably pinned open. */
    fun openPie(side: SettingsStore.Side, touchRawY: Float, latch: Boolean = false): Boolean {
        val application = app ?: return false
        val manager = wm ?: return false
        if (!canShow()) return false

        // Tapping the same side while open cleanly dismisses it.
        if (latch && activePie != null && activePieSide == side) {
            closePie()
            return false
        }
        closePie()

        val store = SettingsStore.get()
        val settings = store.settings
        val ctx = RuntimeContext.resolveContextKey(settings)
        val pie = store.pieConfig(side, ctx)
        val palette = ThemePalette.byId(settings.themePreset)
        val density = application.resources.displayMetrics.density
        val (screenW, screenH) = screenMetrics()
        val kbd = keyboardInsetPx()
        val usableH = (screenH - kbd).coerceAtLeast(220)
        val radius = settings.pieSizeDp * density
        val margin = 28f * density
        val handleCfg = store.handleConfig(side)
        val edgeInsetPx = handleCfg.edgeInsetDp * density

        val centerY = touchRawY.coerceIn(radius + margin + 8f * density, usableH - radius - margin - 8f * density)
        val centerX = if (side == SettingsStore.Side.LEFT) edgeInsetPx else screenW - edgeInsetPx
        val windowLeft = if (side == SettingsStore.Side.LEFT) {
            (centerX - margin).toInt().coerceAtLeast(0)
        } else {
            (centerX - radius - margin).toInt().coerceAtLeast(0)
        }
        val windowTop = (centerY - radius - margin).toInt().coerceAtLeast(0)
        val windowW = (radius + margin * 2f).toInt()
        val windowH = (radius * 2f + margin * 2f).toInt()
        val localCx = centerX - windowLeft
        val localCy = centerY - windowTop

        val menu = PieMenuView(
            context = application,
            side = side,
            windowLeft = windowLeft,
            windowTop = windowTop,
            centerX = localCx,
            centerY = localCy,
            radiusPx = radius,
            innerColor = pie.innerColor,
            slices = pie.slices,
            palette = palette,
            haptics = settings.haptics,
            onSelect = { actionId ->
                closePie()
                OverlayActions.execute(application, side, ctx, actionId)
            },
            onDismiss = { closePie() }
        )
        menu.setLatched(latch)

        val lp = WindowManager.LayoutParams(
            windowW, windowH, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = windowLeft
            y = windowTop
            windowAnimations = 0
        }

        // Dismiss cleanly when the user taps outside the latched menu.
        menu.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                closePie()
                true
            } else {
                false
            }
        }

        return try {
            manager.addView(menu, lp)
            activePie = menu
            activePieSide = side
            handles[side]?.highlight(true)
            if (settings.haptics) {
                runCatching { menu.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
            resetTimeout(settings.menuTimeoutSeconds)
            true
        } catch (_: Exception) {
            safeRemove(menu)
            false
        }
    }

    fun onPiePointerMove(rawX: Float, rawY: Float) {
        val pie = activePie ?: return
        resetTimeout(SettingsStore.get().settings.menuTimeoutSeconds)
        val now = SystemClock.uptimeMillis()
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, rawX, rawY, 0)
        runCatching { pie.dispatchTouchEvent(ev) }
        ev.recycle()
    }

    /**
     * When released over a slice, execute it right away.
     * When released on the hub/empty space, LATCH the menu stably open so the user
     * can comfortably tap any slice without holding their finger down!
     */
    fun onPiePointerUp(rawX: Float, rawY: Float) {
        val pie = activePie ?: return
        val hit = pie.hitTest(rawX, rawY)
        if (hit in pie.slices.indices) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, rawX, rawY, 0)
            runCatching { pie.dispatchTouchEvent(ev) }
            ev.recycle()
            closePie()
            applyPendingRebuild()
        } else {
            // Stay pinned open stably for easy tapping.
            pie.setLatched(true)
            resetTimeout(SettingsStore.get().settings.menuTimeoutSeconds)
        }
    }

    fun onPiePointerCancel(rawX: Float, rawY: Float) {
        val pie = activePie ?: return
        val now = SystemClock.uptimeMillis()
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, rawX, rawY, 0)
        runCatching { pie.dispatchTouchEvent(ev) }
        ev.recycle()
        closePie()
        applyPendingRebuild()
    }

    private fun resetTimeout(seconds: Int) {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, seconds.coerceIn(3, 30) * 1000L)
    }

    fun closePie() {
        mainHandler.removeCallbacks(timeoutRunnable)
        activePie?.let { safeRemove(it) }
        activePie = null
        activePieSide?.let { side -> handles[side]?.highlight(false) }
        activePieSide = null
    }

    private fun onSettingsChanged() {
        if (activePie != null) {
            pendingRebuild = true
            return
        }
        syncHandlesInPlace()
        CursorControllerHost.onSettingsChanged()
    }

    private fun onContextChanged() {
        if (activePie != null) {
            pendingRebuild = true
            return
        }
        syncHandlesInPlace()
    }

    private fun applyPendingRebuild() {
        if (!pendingRebuild) return
        pendingRebuild = false
        syncHandlesInPlace()
        CursorControllerHost.onSettingsChanged()
    }

    private fun safeRemove(view: View) {
        runCatching { wm?.removeViewImmediate(view) }
    }

    private fun removeAllViews() {
        mainHandler.removeCallbacks(timeoutRunnable)
        activePie?.let { safeRemove(it) }
        activePie = null
        activePieSide = null
        handles.values.toList().forEach { safeRemove(it) }
        handles.clear()
        CursorControllerHost.hideAll()
    }
}

object CursorControllerHost {
    var hideAll: () -> Unit = {}
    var onSettingsChanged: () -> Unit = {}
}

fun overlayPermissionGranted(context: Context): Boolean =
    PermissionState(context).overlayGranted()

package com.raizo.standingfromtheedge.overlay

import com.raizo.standingfromtheedge.settings.SettingsStore

/**
 * Shared view of the current foreground app, keyboard state and orientation.
 * Only notifies listeners when effective state changes so overlay handles never
 * flicker or rebuild during unrelated window transitions.
 */
object RuntimeContext {
    @Volatile
    var foregroundPackage: String = ""
    @Volatile
    var keyboardOpen: Boolean = false
    @Volatile
    var orientation: Int = android.content.res.Configuration.ORIENTATION_PORTRAIT

    private var lastContextKey: SettingsStore.ContextKey? = null
    private var lastOrientation: Int = orientation
    private var lastKeyboard: Boolean = keyboardOpen
    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        if (!listeners.contains(listener)) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged(force: Boolean = false) {
        val currentKey = runCatching {
            resolveContextKey(SettingsStore.get().settings)
        }.getOrNull()
        val changed = force ||
            currentKey != lastContextKey ||
            orientation != lastOrientation ||
            keyboardOpen != lastKeyboard
        if (!changed) return
        lastContextKey = currentKey
        lastOrientation = orientation
        lastKeyboard = keyboardOpen
        listeners.toList().forEach { runCatching { it() } }
    }

    fun resolveContextKey(settings: SettingsStore.AppSettings): SettingsStore.ContextKey = when {
        foregroundPackage.isNotEmpty() && foregroundPackage in settings.appContextPackages ->
            SettingsStore.ContextKey.APPS
        keyboardOpen -> SettingsStore.ContextKey.KEYBOARD
        orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ->
            SettingsStore.ContextKey.LANDSCAPE
        else -> SettingsStore.ContextKey.DEFAULT
    }
}

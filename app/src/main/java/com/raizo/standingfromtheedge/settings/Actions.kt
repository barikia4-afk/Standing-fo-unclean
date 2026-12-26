package com.raizo.standingfromtheedge.settings

import android.graphics.Color

/**
 * Catalog of every action that can be placed in a pie slice.
 * Action ids are stable strings so saved layouts and backups stay readable.
 */
object Actions {
    const val BACK = "back"
    const val HOME = "home"
    const val RECENTS = "recents"
    const val NOTIFICATIONS = "notifications"
    const val QUICK_SETTINGS = "quick_settings"
    const val LOCK = "lock"
    const val SCREENSHOT = "screenshot"
    const val CURSOR_TOGGLE = "cursor_toggle"
    const val TRACKPAD_TOGGLE = "trackpad_toggle"
    const val APP_LAUNCHER = "app_launcher"
    const val AI_ASSISTANT = "ai_assistant"
    const val AI_ASK_PAGE = "ai_ask_page"
    const val AI_TRANSLATE = "ai_translate"

    data class Def(val id: String, val label: String, val group: String)

    val ALL: List<Def> = listOf(
        Def(APP_LAUNCHER, "App launcher", "Apps and AI"),
        Def(AI_ASSISTANT, "AI assistant", "Apps and AI"),
        Def(AI_ASK_PAGE, "Ask about this page", "Apps and AI"),
        Def(AI_TRANSLATE, "Translate page", "Apps and AI"),
        Def(CURSOR_TOGGLE, "Cursor on/off", "Cursor"),
        Def(TRACKPAD_TOGGLE, "Remote orb on/off", "Cursor"),
        Def(BACK, "Back", "System"),
        Def(HOME, "Home", "System"),
        Def(RECENTS, "Recents", "System"),
        Def(NOTIFICATIONS, "Notifications", "System"),
        Def(QUICK_SETTINGS, "Quick settings", "System"),
        Def(LOCK, "Lock screen", "System"),
        Def(SCREENSHOT, "Screenshot", "System")
    )

    private val byId: Map<String, Def> = ALL.associateBy { it.id }

    fun label(id: String): String = byId[id]?.label ?: id

    fun shortLabel(id: String): String = when (id) {
        APP_LAUNCHER -> "Apps"
        AI_ASSISTANT -> "AI"
        AI_ASK_PAGE -> "Page"
        AI_TRANSLATE -> "Trans"
        CURSOR_TOGGLE -> "Mouse"
        TRACKPAD_TOGGLE -> "Orb"
        BACK -> "Back"
        HOME -> "Home"
        RECENTS -> "Apps"
        NOTIFICATIONS -> "Alerts"
        QUICK_SETTINGS -> "Quick"
        LOCK -> "Lock"
        SCREENSHOT -> "Shot"
        else -> id.take(5)
    }

    /** Infographic wheel palette color for each action id / index. */
    fun sliceColor(id: String, index: Int): Int = when (id) {
        APP_LAUNCHER -> Color.parseColor("#2E86FF")   // Electric blue
        AI_ASSISTANT -> Color.parseColor("#7C4DFF")   // Vivid violet
        AI_ASK_PAGE -> Color.parseColor("#00B8D9")    // Cyan
        AI_TRANSLATE -> Color.parseColor("#EC407A")   // Magenta rose
        CURSOR_TOGGLE -> Color.parseColor("#00C896")  // Emerald teal
        TRACKPAD_TOGGLE -> Color.parseColor("#26A69A")// Sea teal
        BACK -> Color.parseColor("#3B82F6")           // Royal blue
        HOME -> Color.parseColor("#10B981")           // Green
        RECENTS -> Color.parseColor("#8B5CF6")        // Indigo violet
        NOTIFICATIONS -> Color.parseColor("#F59E0B")  // Amber
        QUICK_SETTINGS -> Color.parseColor("#06B6D4") // Sky cyan
        LOCK -> Color.parseColor("#F43F5E")           // Coral red
        SCREENSHOT -> Color.parseColor("#F97316")     // Tangerine
        else -> WHEEL_FALLBACK[index % WHEEL_FALLBACK.size]
    }

    private val WHEEL_FALLBACK = intArrayOf(
        Color.parseColor("#2E86FF"),
        Color.parseColor("#00C896"),
        Color.parseColor("#7C4DFF"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#EC407A"),
        Color.parseColor("#06B6D4"),
        Color.parseColor("#F97316"),
        Color.parseColor("#10B981")
    )

    fun isValid(id: String): Boolean = byId.containsKey(id)

    /** Left holds apps & AI; right holds floating cursor & core system actions. */
    fun defaultSlices(side: SettingsStore.Side): MutableList<String> = when (side) {
        SettingsStore.Side.LEFT -> mutableListOf(APP_LAUNCHER, AI_ASSISTANT, AI_ASK_PAGE, AI_TRANSLATE)
        SettingsStore.Side.RIGHT -> mutableListOf(
            CURSOR_TOGGLE, BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK, SCREENSHOT
        )
    }
}

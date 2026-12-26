package com.raizo.standingfromtheedge.settings

import android.graphics.Color

/**
 * Visual palette for the app themes. Every screen and overlay view reads its
 * colors from here so a preset applies consistently to both UI and radial menus.
 */
data class ThemePalette(
    val id: String,
    val name: String,
    val background: Int,
    val surface: Int,
    val border: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accentGlow: Int,
    val pieFill: Int,
    val pieStroke: Int,
    val glassAlpha: Int,
    val dotted: Boolean,
    val sharp: Boolean,
    val isDark: Boolean,
    val cornerRadiusDp: Float
) {
    companion object {
        const val MODERN_BLUE = "modern_blue"
        const val GLASS = "glass"
        const val NOIR = "noir"
        const val EXPRESSIVE = "expressive"
        const val DOT = "dot"
        const val RETRO = "retro"
        // Legacy alias preserved for old backups.
        const val NAVBARPLUS = "navbarplus"

        val PRESETS: List<ThemePalette> = listOf(
            ThemePalette(
                MODERN_BLUE, "Modern Blue",
                background = Color.parseColor("#0A1228"),
                surface = Color.parseColor("#131F3D"),
                border = Color.parseColor("#294173"),
                text = Color.parseColor("#F1F6FF"),
                muted = Color.parseColor("#8CA5D1"),
                accent = Color.parseColor("#368BFF"),
                accentGlow = Color.parseColor("#6AD4FF"),
                pieFill = Color.parseColor("#121E3A"),
                pieStroke = Color.parseColor("#4DA4FF"),
                glassAlpha = 232, dotted = false, sharp = false, isDark = true, cornerRadiusDp = 20f
            ),
            ThemePalette(
                GLASS, "Wabi Glass",
                background = Color.parseColor("#EDF1F7"),
                surface = Color.parseColor("#FFFFFF"),
                border = Color.parseColor("#C9D5E6"),
                text = Color.parseColor("#16243A"),
                muted = Color.parseColor("#5B6F8C"),
                accent = Color.parseColor("#2678F2"),
                accentGlow = Color.parseColor("#5EA8FF"),
                pieFill = Color.parseColor("#F6F9FD"),
                pieStroke = Color.parseColor("#8FB5E8"),
                glassAlpha = 225, dotted = false, sharp = false, isDark = false, cornerRadiusDp = 24f
            ),
            ThemePalette(
                NOIR, "Noir Neon",
                background = Color.parseColor("#111318"),
                surface = Color.parseColor("#1C2029"),
                border = Color.parseColor("#343C4F"),
                text = Color.parseColor("#F3F5FA"),
                muted = Color.parseColor("#9AA4B8"),
                accent = Color.parseColor("#48C9FF"),
                accentGlow = Color.parseColor("#82E1FF"),
                pieFill = Color.parseColor("#1A1E28"),
                pieStroke = Color.parseColor("#48C9FF"),
                glassAlpha = 235, dotted = false, sharp = false, isDark = true, cornerRadiusDp = 18f
            ),
            ThemePalette(
                EXPRESSIVE, "Coral",
                background = Color.parseColor("#FBF2EE"),
                surface = Color.parseColor("#FFFFFF"),
                border = Color.parseColor("#EDC7BA"),
                text = Color.parseColor("#3A1E15"),
                muted = Color.parseColor("#8A5241"),
                accent = Color.parseColor("#E55934"),
                accentGlow = Color.parseColor("#FF8C61"),
                pieFill = Color.parseColor("#FFF6F2"),
                pieStroke = Color.parseColor("#E55934"),
                glassAlpha = 236, dotted = false, sharp = false, isDark = false, cornerRadiusDp = 22f
            ),
            ThemePalette(
                DOT, "Warm Dot",
                background = Color.parseColor("#EFE6D9"),
                surface = Color.parseColor("#FCF7F0"),
                border = Color.parseColor("#C8B29A"),
                text = Color.parseColor("#4A3227"),
                muted = Color.parseColor("#755B4A"),
                accent = Color.parseColor("#8D5836"),
                accentGlow = Color.parseColor("#C7895A"),
                pieFill = Color.parseColor("#F7EDE0"),
                pieStroke = Color.parseColor("#8D5836"),
                glassAlpha = 238, dotted = true, sharp = false, isDark = false, cornerRadiusDp = 14f
            ),
            ThemePalette(
                RETRO, "Retro",
                background = Color.parseColor("#E8D8B5"),
                surface = Color.parseColor("#F7ECCF"),
                border = Color.parseColor("#4A3B2D"),
                text = Color.parseColor("#30241A"),
                muted = Color.parseColor("#6B5642"),
                accent = Color.parseColor("#BA5628"),
                accentGlow = Color.parseColor("#E0854B"),
                pieFill = Color.parseColor("#F3E5C2"),
                pieStroke = Color.parseColor("#4A3B2D"),
                glassAlpha = 242, dotted = false, sharp = true, isDark = false, cornerRadiusDp = 4f
            )
        )

        fun byId(id: String): ThemePalette =
            if (id == NAVBARPLUS) PRESETS.first()
            else PRESETS.firstOrNull { it.id == id } ?: PRESETS.first()
    }
}

package com.raizo.standingfromtheedge.overlay

import android.content.Context
import android.view.View
import com.raizo.standingfromtheedge.settings.ThemePalette

/**
 * Legacy placeholder kept solely so external references stay valid.
 * The visible bottom trackpad platform has been replaced by [CursorOrbView],
 * a minimal frosted glass remote-control pearl.
 */
@Deprecated("Replaced by CursorOrbView")
class TrackpadView(
    context: Context,
    @Suppress("UNUSED_PARAMETER") windowLeft: Int,
    @Suppress("UNUSED_PARAMETER") windowTop: Int,
    @Suppress("UNUSED_PARAMETER") palette: ThemePalette,
    @Suppress("UNUSED_PARAMETER") controller: CursorController
) : View(context)

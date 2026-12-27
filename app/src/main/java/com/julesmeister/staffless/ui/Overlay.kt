package com.julesmeister.staffless.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState

/**
 * A layer above everything in the window, the floating library included, for dialogs that should be
 * frosted glass. A real Dialog is its own window and this tablet can't blur across windows; drawn
 * here, the dialog blurs the chart through [HazeState] the same way the sidebar does.
 */
class OverlayHost {
    var content by mutableStateOf<(@Composable (HazeState) -> Unit)?>(null)
}

val LocalOverlayHost = staticCompositionLocalOf<OverlayHost?> { null }

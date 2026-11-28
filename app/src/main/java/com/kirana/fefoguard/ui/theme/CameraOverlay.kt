package com.kirana.fefoguard.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Colours for anything drawn over the live camera picture (the Scan screen). The picture is the background,
 * so these stay the same in light and dark themes instead of following [KiranaColors].
 */
object CameraOverlay {
    /** Text, icons and the viewfinder frame on the picture. */
    val Ink = Color.White

    /** Dimming behind the viewfinder cut-out and behind text panels on the picture. */
    val Scrim = Color.Black

    /** The solid bar that holds a message on the picture (kohl at 90%). */
    val Bar = Color(0xE60B0E0E)
}

package com.kirana.fefoguard.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.glass.ContinuousRoundedRectangle

/**
 * Radius scale. Every corner in the app is a continuous (squircle) corner from this scale, so
 * small controls and large sheets feel cut from the same material.
 */
object Radius {
    val Xs: Dp = 6.dp
    val Sm: Dp = 10.dp
    val Md: Dp = 14.dp
    val Lg: Dp = 20.dp
    val Xl: Dp = 28.dp
    val Sheet: Dp = 34.dp

    /** Capsule: large enough to always resolve to half the height. */
    val Pill: Dp = 999.dp
}

object KiranaShapes {
    val Xs = ContinuousRoundedRectangle(Radius.Xs)
    val Sm = ContinuousRoundedRectangle(Radius.Sm)
    val Md = ContinuousRoundedRectangle(Radius.Md)
    val Lg = ContinuousRoundedRectangle(Radius.Lg)
    val Xl = ContinuousRoundedRectangle(Radius.Xl)
    val Sheet = ContinuousRoundedRectangle(Radius.Sheet)
    val Pill = CircleShape
}

/** Material 3 shape roles mapped onto the same scale, so dialogs, menus and fields match. */
val Shapes =
    Shapes(
        extraSmall = KiranaShapes.Xs,
        small = KiranaShapes.Sm,
        medium = KiranaShapes.Md,
        large = KiranaShapes.Lg,
        extraLarge = KiranaShapes.Xl,
    )

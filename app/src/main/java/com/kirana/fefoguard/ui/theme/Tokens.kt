package com.kirana.fefoguard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4dp spacing scale. Layout rhythm alternates dense rows (S3/S4) with airy section breaks (S10+). */
object Space {
    val S1: Dp = 4.dp
    val S2: Dp = 8.dp
    val S3: Dp = 12.dp
    val S4: Dp = 16.dp
    val S5: Dp = 20.dp
    val S6: Dp = 24.dp
    val S8: Dp = 32.dp
    val S10: Dp = 40.dp
    val S12: Dp = 48.dp
    val S16: Dp = 64.dp

    /** Horizontal page margin. */
    val Gutter: Dp = 20.dp

    /** Indent of row content after a tier rail, so hairlines start under the text, not the rail. */
    val RailIndent: Dp = 18.dp
}

/** Shadow depth. Content is flat; only floating glass casts a shadow. */
object Elevation {
    val Flat: Dp = 0.dp
    val Hairline: Dp = 1.dp
    val Floating: Dp = 14.dp
    val Sheet: Dp = 28.dp
}

object Stroke {
    val Hairline: Dp = 0.5.dp
    val Rule: Dp = 1.dp
    val Icon: Dp = 1.75.dp
    val Focus: Dp = 2.dp
}

object Sizes {
    /** WCAG / Material minimum touch target. Nothing interactive is smaller. */
    val MinTouch: Dp = 48.dp
    val IconSm: Dp = 18.dp
    val Icon: Dp = 22.dp
    val IconLg: Dp = 26.dp
    val NavBarHeight: Dp = 64.dp
    val DockAccessoryHeight: Dp = 52.dp
    val AddButton: Dp = 52.dp
}

/** Single entry point for design tokens inside composables: `Kirana.colors.ink`. */
object Kirana {
    val colors: KiranaColors
        @Composable @ReadOnlyComposable
        get() = LocalKiranaColors.current

    val type: KiranaType
        @Composable @ReadOnlyComposable
        get() = LocalKiranaType.current

    val typography: androidx.compose.material3.Typography
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography
}

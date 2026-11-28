package com.kirana.fefoguard.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.kirana.fefoguard.domain.engine.BatchStatusTier

/**
 * Compatibility status roles (critical/warning/safe). New code should read
 * `Kirana.colors.tier(tier)` instead; these are derived from it so the two can never disagree.
 */
@Immutable
data class CustomColors(
    val critical: Color = Color.Unspecified,
    val onCritical: Color = Color.Unspecified,
    val criticalContainer: Color = Color.Unspecified,
    val onCriticalContainer: Color = Color.Unspecified,
    val warning: Color = Color.Unspecified,
    val onWarning: Color = Color.Unspecified,
    val warningContainer: Color = Color.Unspecified,
    val onWarningContainer: Color = Color.Unspecified,
    val safe: Color = Color.Unspecified,
    val onSafe: Color = Color.Unspecified,
    val safeContainer: Color = Color.Unspecified,
    val onSafeContainer: Color = Color.Unspecified,
)

val LocalCustomColors = staticCompositionLocalOf { CustomColors() }

internal fun KiranaColors.toCustomColors(): CustomColors {
    val onFill = if (isDark) canvas else Color.White
    return CustomColors(
        critical = urgent.ink,
        onCritical = onFill,
        criticalContainer = urgent.soft.compositeOver(canvas),
        onCriticalContainer = ink,
        warning = soon.ink,
        onWarning = onFill,
        warningContainer = soon.soft.compositeOver(canvas),
        onWarningContainer = ink,
        safe = fresh.ink,
        onSafe = onFill,
        safeContainer = fresh.soft.compositeOver(canvas),
        onSafeContainer = ink,
    )
}

val lightCustomColors = LightKiranaColors.toCustomColors()
val darkCustomColors = DarkKiranaColors.toCustomColors()

/** Container/content pair for a tier (compat). */
@Composable
fun getStatusColors(tier: BatchStatusTier): Pair<Color, Color> {
    val c = Kirana.colors
    val t = c.tier(tier)
    return t.soft.compositeOver(c.canvas) to c.ink
}

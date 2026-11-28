package com.kirana.fefoguard.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.kirana.fefoguard.ui.motion.ProvideReducedMotion

/**
 * Maps [KiranaColors] into every Material 3 colour role, so stock M3 components (date picker,
 * dialogs, text fields, menus) inherit the Kirana palette instead of template teal/purple.
 */
private fun KiranaColors.toColorScheme(): ColorScheme {
    val accentContainer = accent.copy(alpha = if (isDark) 0.22f else 0.12f).compositeOver(canvas)
    return if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = ink,
            inversePrimary = Palette.Peacock,
            secondary = inkSecondary,
            onSecondary = canvas,
            secondaryContainer = surfaceSunk,
            onSecondaryContainer = ink,
            tertiary = soon.ink,
            onTertiary = canvas,
            tertiaryContainer = soon.soft.compositeOver(canvas),
            onTertiaryContainer = ink,
            background = canvas,
            onBackground = ink,
            surface = canvas,
            onSurface = ink,
            surfaceVariant = surfaceSunk,
            onSurfaceVariant = inkSecondary,
            surfaceTint = Color.Transparent,
            inverseSurface = Palette.Paper,
            inverseOnSurface = Palette.Ink,
            error = danger.ink,
            onError = canvas,
            errorContainer = danger.soft.compositeOver(canvas),
            onErrorContainer = ink,
            outline =
                hairlineStrong.compositeOver(
                    canvas,
                ),
            outlineVariant = hairline.compositeOver(canvas),
            scrim = Color.Black,
            surfaceBright = surfaceDeep,
            surfaceDim = canvas,
            surfaceContainerLowest = canvas,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceSunk,
            surfaceContainerHighest = surfaceDeep,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = Palette.PeacockDeep,
            inversePrimary = Palette.PeacockBright,
            secondary = inkSecondary,
            onSecondary = surface,
            secondaryContainer = surfaceSunk,
            onSecondaryContainer = ink,
            tertiary = soon.ink,
            onTertiary = surface,
            tertiaryContainer = soon.soft.compositeOver(canvas),
            onTertiaryContainer = ink,
            background = canvas,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceSunk,
            onSurfaceVariant = inkSecondary,
            surfaceTint = Color.Transparent,
            inverseSurface = Palette.Kohl,
            inverseOnSurface = Palette.InkOnDark,
            error = danger.ink,
            onError = surface,
            errorContainer = danger.soft.compositeOver(canvas),
            onErrorContainer = ink,
            outline =
                hairlineStrong.compositeOver(
                    canvas,
                ),
            outlineVariant = hairline.compositeOver(canvas),
            scrim = Color.Black,
            surfaceBright = surface,
            surfaceDim = surfaceSunk,
            surfaceContainerLowest = surface,
            surfaceContainerLow = canvas,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceSunk,
            surfaceContainerHighest = surfaceDeep,
        )
    }
}

private val LightScheme = LightKiranaColors.toColorScheme()
private val DarkScheme = DarkKiranaColors.toColorScheme()

/**
 * App theme.
 *
 * [dynamicColor] is accepted for source compatibility but intentionally ignored: Kirana's tier
 * colours carry retail meaning and the accent is part of the brand, so wallpaper colours must
 * not repaint them.
 *
 * [reducedMotion] pins the reduced-motion setting (tests, previews); null follows the system.
 */
@Suppress("DEPRECATION", "UNUSED_PARAMETER") // Transparent system bars also serve API 26-34.
@Composable
fun FefoGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    edgeToEdge: Boolean = true,
    reducedMotion: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkKiranaColors else LightKiranaColors
    val scheme = if (darkTheme) DarkScheme else LightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            if (edgeToEdge) {
                // Content scrolls beneath the glass chrome, so the window draws edge to edge.
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                    window.isStatusBarContrastEnforced = false
                }
            }
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val language =
        androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            .language
    val devanagari = language == "hi" || language == "mr"
    ProvideReducedMotion(override = reducedMotion) {
        CompositionLocalProvider(
            LocalKiranaColors provides colors,
            LocalKiranaType provides if (devanagari) DefaultKiranaType.forDevanagari() else DefaultKiranaType,
            LocalCustomColors provides colors.toCustomColors(),
        ) {
            MaterialTheme(
                colorScheme = scheme,
                typography = if (devanagari) Typography.forDevanagari() else Typography,
                shapes = Shapes,
                content = content,
            )
        }
    }
}

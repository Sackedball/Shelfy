package com.kirana.fefoguard.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.kirana.fefoguard.domain.engine.BatchStatusTier

/**
 * Kirana palette: "the ledger, on glass".
 *
 * Neutrals are warm paper (light) and kohl (dark) rather than grey, so the glass chrome reads
 * as glass over paper instead of plastic over a void. There is exactly one accent, Peacock teal.
 * The four expiry tiers come from the masala dabba (chilli, haldi, mustard, curry leaf); they
 * carry retail meaning and are never used for decoration.
 *
 * Every tier/accent "ink" is tuned for WCAG AA (>= 4.5:1) as body text on [KiranaColors.canvas]
 * and [KiranaColors.surface]. "Fill" variants are for shapes (rails, bars, dots) only.
 */
object Palette {
    // Paper (light neutrals)
    val Paper = Color(0xFFF4F1EA)
    val PaperRaised = Color(0xFFFFFFFF)
    val PaperSunk = Color(0xFFEAE6DD)
    val PaperDeep = Color(0xFFDDD8CD)

    // Kohl (dark neutrals). Not pure black: OLED smear and glass need a little body.
    val Kohl = Color(0xFF0B0E0E)
    val KohlRaised = Color(0xFF151A1A)
    val KohlSunk = Color(0xFF1C2222)
    val KohlDeep = Color(0xFF262D2D)

    // Inks
    val Ink = Color(0xFF15191A)
    val InkSecondary = Color(0xFF555E62)
    val InkTertiary = Color(0xFF646C70)
    val InkOnDark = Color(0xFFF1EEE6)
    val InkSecondaryOnDark = Color(0xFFA3ABAD)
    val InkTertiaryOnDark = Color(0xFF8A9395)

    // The accent: Peacock teal
    val Peacock = Color(0xFF0A6B70)
    val PeacockBright = Color(0xFF3FBFB3)
    val PeacockDeep = Color(0xFF064A4E)
    val OnPeacockDark = Color(0xFF032220)

    // Masala dabba (tier fills, used for shapes)
    val ChilliFill = Color(0xFFE0442F)
    val HaldiFill = Color(0xFFF08A1C)
    val MustardFill = Color(0xFFE6B422)
    val CurryLeafFill = Color(0xFF4A9B4E)

    // Masala dabba (inks: AA on paper)
    val ChilliInk = Color(0xFFC0301D)
    val HaldiInk = Color(0xFFA14F00)
    val MustardInk = Color(0xFF7D5F00)
    val CurryLeafInk = Color(0xFF2F7A34)

    // Masala dabba on kohl (fills and inks coincide; all >= 7:1 on Kohl)
    val ChilliDark = Color(0xFFFF6E5E)
    val HaldiDark = Color(0xFFFFA040)
    val MustardDark = Color(0xFFE9C548)
    val CurryLeafDark = Color(0xFF6FCF73)
}

/** One expiry tier: [fill] for shapes, [ink] for text, [soft] for a tinted ground. */
@Immutable
data class TierColors(
    val fill: Color,
    val ink: Color,
    val soft: Color,
)

/**
 * Semantic colour roles. Screens read these (via [Kirana.colors]) instead of raw hex, and
 * Material 3 components inherit them through the mapped ColorScheme in [FefoGuardTheme].
 */
@Immutable
data class KiranaColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceSunk: Color,
    val surfaceDeep: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val inkDisabled: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val pressFill: Color,
    val scrim: Color,
    val expired: TierColors,
    val urgent: TierColors,
    val soon: TierColors,
    val fresh: TierColors,
) {
    /** Semantic aliases: success/warning/danger belong to the same spice family as the tiers. */
    val success: TierColors get() = fresh
    val warning: TierColors get() = urgent
    val danger: TierColors get() = expired

    fun tier(tier: BatchStatusTier): TierColors =
        when (tier) {
            BatchStatusTier.EXPIRED -> expired
            BatchStatusTier.CRITICAL -> urgent
            BatchStatusTier.WARNING -> soon
            BatchStatusTier.SAFE -> fresh
        }
}

val LightKiranaColors =
    KiranaColors(
        isDark = false,
        canvas = Palette.Paper,
        surface = Palette.PaperRaised,
        surfaceSunk = Palette.PaperSunk,
        surfaceDeep = Palette.PaperDeep,
        ink = Palette.Ink,
        inkSecondary = Palette.InkSecondary,
        inkTertiary = Palette.InkTertiary,
        inkDisabled = Palette.Ink.copy(alpha = 0.32f),
        hairline = Palette.Ink.copy(alpha = 0.09f),
        hairlineStrong = Palette.Ink.copy(alpha = 0.16f),
        accent = Palette.Peacock,
        onAccent = Color.White,
        accentSoft = Palette.Peacock.copy(alpha = 0.10f),
        pressFill = Palette.Ink.copy(alpha = 0.06f),
        scrim = Color(0xFF0B0E0E).copy(alpha = 0.34f),
        expired =
            TierColors(
                Palette.ChilliFill,
                Palette.ChilliInk,
                Palette.ChilliFill.copy(alpha = 0.11f),
            ),
        urgent = TierColors(Palette.HaldiFill, Palette.HaldiInk, Palette.HaldiFill.copy(alpha = 0.13f)),
        soon =
            TierColors(
                Palette.MustardFill,
                Palette.MustardInk,
                Palette.MustardFill.copy(alpha = 0.16f),
            ),
        fresh =
            TierColors(
                Palette.CurryLeafFill,
                Palette.CurryLeafInk,
                Palette.CurryLeafFill.copy(alpha = 0.12f),
            ),
    )

val DarkKiranaColors =
    KiranaColors(
        isDark = true,
        canvas = Palette.Kohl,
        surface = Palette.KohlRaised,
        surfaceSunk = Palette.KohlSunk,
        surfaceDeep = Palette.KohlDeep,
        ink = Palette.InkOnDark,
        inkSecondary = Palette.InkSecondaryOnDark,
        inkTertiary = Palette.InkTertiaryOnDark,
        inkDisabled = Palette.InkOnDark.copy(alpha = 0.30f),
        hairline = Palette.InkOnDark.copy(alpha = 0.09f),
        hairlineStrong = Palette.InkOnDark.copy(alpha = 0.16f),
        accent = Palette.PeacockBright,
        onAccent = Palette.OnPeacockDark,
        accentSoft = Palette.PeacockBright.copy(alpha = 0.16f),
        pressFill = Palette.InkOnDark.copy(alpha = 0.08f),
        scrim = Color.Black.copy(alpha = 0.52f),
        expired =
            TierColors(
                Palette.ChilliDark,
                Palette.ChilliDark,
                Palette.ChilliDark.copy(alpha = 0.16f),
            ),
        urgent =
            TierColors(
                Palette.HaldiDark,
                Palette.HaldiDark,
                Palette.HaldiDark.copy(alpha = 0.16f),
            ),
        soon =
            TierColors(
                Palette.MustardDark,
                Palette.MustardDark,
                Palette.MustardDark.copy(alpha = 0.16f),
            ),
        fresh =
            TierColors(
                Palette.CurryLeafDark,
                Palette.CurryLeafDark,
                Palette.CurryLeafDark.copy(alpha = 0.16f),
            ),
    )

val LocalKiranaColors = staticCompositionLocalOf { LightKiranaColors }

// ---- Legacy names -----------------------------------------------------------------------------
// Kept so any file outside this handoff that still imports them keeps compiling. They now
// resolve to the Kirana palette rather than the old template teal.
val md_theme_light_primary = Palette.Peacock
val md_theme_dark_primary = Palette.PeacockBright

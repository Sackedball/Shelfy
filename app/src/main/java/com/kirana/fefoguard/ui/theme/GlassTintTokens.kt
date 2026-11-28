package com.kirana.fefoguard.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Glass tint and contrast tokens. The glass renderer ([com.kirana.fefoguard.ui.glass]) reads
 * these for its fallback tiers and for luminance-adaptive labels.
 *
 * Public names and helpers are unchanged (LiquidGlassTokensTest covers them); the values now sit
 * on the Kirana paper/kohl neutrals instead of pure white/black.
 */
object GlassTintTokens {
    // 1. Base surfaces
    val SurfaceBaseDark = Palette.KohlRaised
    val SurfaceBaseLight = Color(0xFFF7F5F0)
    val BackgroundDark = Palette.Kohl
    val BackgroundLight = Palette.Paper

    // 2. Base surface opacities (the "white lift")
    const val BaseSurfaceOpacityDark = 0.15f
    const val BaseSurfaceOpacityLight = 0.40f

    // 3. Neutral tints
    val TintNeutralDark = Color(0xFFF1EEE6).copy(alpha = 0.00f)
    val TintNeutralLight = Color(0xFF15191A).copy(alpha = 0.05f)

    // 4. Accent tints
    const val HeroTintOpacityDark = 0.00f
    const val HeroTintOpacityLight = 0.25f

    // 5. Hairline borders
    val BorderDark = Color(0xFFFFFFFF).copy(alpha = 0.12f)
    val BorderLight = Color(0xFF000000).copy(alpha = 0.08f)

    // 6. Specular rim
    val PluckDefault = Color(0xFFFFFFFF)
    const val PluckAlphaNeutralDark = 0.30f
    const val PluckAlphaNeutralLight = 0.40f
    const val PluckAlphaHeroDark = 0.48f
    const val PluckAlphaHeroLight = 0.55f
    val EdgeHighlightWidth: Dp = 0.8.dp

    // 7. Accent and fills
    val SystemRedDark = Palette.ChilliDark
    val SystemRedLight = Palette.ChilliFill
    val SystemBlueDark = Palette.PeacockBright
    val SystemBlueLight = Palette.Peacock
    val SystemGreenDark = Palette.CurryLeafDark
    val SystemGreenLight = Palette.CurryLeafFill
    val SystemFillDark = Color(0xFFFFFFFF).copy(alpha = 0.16f)
    val SystemFillLight = Color(0xFF000000).copy(alpha = 0.08f)

    // 8. Labels on glass
    val TextPrimaryDark = Palette.InkOnDark
    val TextSecondaryDark = Palette.InkSecondaryOnDark
    val TextTertiaryDark = Palette.InkTertiaryOnDark
    val TextPrimaryLight = Palette.Ink
    val TextSecondaryLight = Palette.InkSecondary
    val TextTertiaryLight = Palette.InkTertiary

    // 9. Blur radii
    val NavBarBlur: Dp = 3.dp
    val ControlBlur: Dp = 2.dp
    val SheetBlur: Dp = 14.dp
    val FullScreenPlayerBlur: Dp = 24.dp

    // 10. Saturation multipliers
    const val NavBarSaturationDark = 1.70f
    const val NavBarSaturationLight = 1.50f

    fun glassBaseColor(isDark: Boolean): Color = if (isDark) Color.White else SurfaceBaseLight

    fun baseOpacity(isDark: Boolean): Float = if (isDark) BaseSurfaceOpacityDark else BaseSurfaceOpacityLight

    fun borderColor(isDark: Boolean): Color = if (isDark) BorderDark else BorderLight

    fun systemAccent(isDark: Boolean): Color = if (isDark) SystemBlueDark else SystemBlueLight

    fun systemFill(isDark: Boolean): Color = if (isDark) SystemFillDark else SystemFillLight

    fun textPrimary(isDark: Boolean): Color = if (isDark) TextPrimaryDark else TextPrimaryLight

    fun textSecondary(isDark: Boolean): Color = if (isDark) TextSecondaryDark else TextSecondaryLight

    /**
     * Label colour for content on glass. With a measured [backdropLuminance] (0..1), the label
     * follows what is actually behind the glass, not the app theme.
     */
    fun adaptiveTextColor(
        isDark: Boolean,
        backdropLuminance: Float? = null,
    ): Color {
        if (backdropLuminance != null) {
            return if (backdropLuminance > 0.5f) TextPrimaryLight else TextPrimaryDark
        }
        return if (isDark) TextPrimaryDark else TextPrimaryLight
    }
}

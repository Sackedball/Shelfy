package com.kirana.fefoguard.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Compatibility facade for the previous "Convx" token names.
 *
 * Every value now resolves to the Kirana design system ([KiranaColors], [Space], [Radius]), so a
 * file that still uses these names renders on-palette. New code should use `Kirana.colors`,
 * `Kirana.type`, [Space] and [Radius] directly. Nothing in the rebuilt UI depends on this file.
 */
object ConvxTokens {
    private fun c(isDark: Boolean) = if (isDark) DarkKiranaColors else LightKiranaColors

    val BgDark = DarkKiranaColors.canvas
    val BgLight = LightKiranaColors.canvas
    val CardDark = DarkKiranaColors.surface
    val CardLight = LightKiranaColors.surface
    val CardSecondaryDark = DarkKiranaColors.surfaceSunk
    val CardSecondaryLight = LightKiranaColors.surfaceSunk
    val CardTertiaryDark = DarkKiranaColors.surfaceDeep
    val CardTertiaryLight = LightKiranaColors.surfaceDeep
    val DividerDark = DarkKiranaColors.hairline
    val DividerLight = LightKiranaColors.hairline
    val BorderDark = DarkKiranaColors.hairlineStrong
    val BorderLight = LightKiranaColors.hairlineStrong
    val HairlineWidth: Dp = Stroke.Hairline

    val SystemRedDark = DarkKiranaColors.expired.fill
    val SystemRedLight = LightKiranaColors.expired.fill
    val SystemOrangeDark = DarkKiranaColors.urgent.fill
    val SystemOrangeLight = LightKiranaColors.urgent.fill
    val SystemYellowDark = DarkKiranaColors.soon.fill
    val SystemYellowLight = LightKiranaColors.soon.fill
    val SystemGreenDark = DarkKiranaColors.fresh.fill
    val SystemGreenLight = LightKiranaColors.fresh.fill
    val SystemBlueDark = DarkKiranaColors.accent
    val SystemBlueLight = LightKiranaColors.accent
    val SystemRed = SystemRedLight
    val SystemOrange = SystemOrangeLight
    val SystemYellow = SystemYellowLight
    val SystemGreen = SystemGreenLight
    val SystemBlue = SystemBlueLight
    val GlassCardDark = DarkKiranaColors.surface.copy(alpha = 0.84f)
    val GlassCardLight = LightKiranaColors.surface.copy(alpha = 0.82f)
    val SystemFillDark = DarkKiranaColors.pressFill
    val SystemFillLight = LightKiranaColors.pressFill

    val LabelDark = DarkKiranaColors.ink
    val SecondaryLabelDark = DarkKiranaColors.inkSecondary
    val TertiaryLabelDark = DarkKiranaColors.inkTertiary
    val LabelLight = LightKiranaColors.ink
    val SecondaryLabelLight = LightKiranaColors.inkSecondary
    val TertiaryLabelLight = LightKiranaColors.inkTertiary

    val TitleLarge: TextUnit = 34.sp
    val TitleLargeLineHeight: TextUnit = 38.sp
    val SectionHeader: TextUnit = 20.sp
    val SectionHeaderLineHeight: TextUnit = 25.sp
    val ItemTitle: TextUnit = 17.sp
    val ItemTitleLineHeight: TextUnit = 22.sp
    val ItemSubtitle: TextUnit = 13.sp
    val ItemSubtitleLineHeight: TextUnit = 18.sp
    val Caption: TextUnit = 11.sp
    val CaptionLineHeight: TextUnit = 14.sp

    val Gutter: Dp = Space.Gutter
    val ItemGap: Dp = Space.S3
    val SectionGap: Dp = Space.S5
    val CardCorner: Dp = Radius.Lg
    val CardCornerSmall: Dp = Radius.Sm
    val ButtonCorner: Dp = 24.dp

    fun background(isDark: Boolean): Color = c(isDark).canvas

    fun card(isDark: Boolean): Color = c(isDark).surface

    fun glassCard(isDark: Boolean): Color = if (isDark) GlassCardDark else GlassCardLight

    fun cardSecondary(isDark: Boolean): Color = c(isDark).surfaceSunk

    fun divider(isDark: Boolean): Color = c(isDark).hairline

    fun border(isDark: Boolean): Color = c(isDark).hairlineStrong

    fun separator(isDark: Boolean): Color = border(isDark)

    fun label(isDark: Boolean): Color = c(isDark).ink

    fun secondaryLabel(isDark: Boolean): Color = c(isDark).inkSecondary

    fun tertiaryLabel(isDark: Boolean): Color = c(isDark).inkTertiary

    fun systemRed(isDark: Boolean): Color = c(isDark).expired.ink

    fun systemOrange(isDark: Boolean): Color = c(isDark).urgent.ink

    fun systemYellow(isDark: Boolean): Color = c(isDark).soon.ink

    fun systemGreen(isDark: Boolean): Color = c(isDark).fresh.ink

    fun systemBlue(isDark: Boolean): Color = c(isDark).accent

    fun statusInk(
        color: Color,
        isDark: Boolean,
    ): Color =
        if (isDark) {
            color
        } else {
            androidx.compose.ui.graphics
                .lerp(color, Color.Black, 0.25f)
        }

    fun systemFill(isDark: Boolean): Color = c(isDark).pressFill
}

/** Compatibility type helpers. */
object ConvxType {
    val size12 = 12.sp
    val size13 = 13.sp
    val size14 = 14.sp
    val size15 = 15.sp
    val size16 = 16.sp
    val size17 = 17.sp
    val size18 = 18.sp
    val size22 = 22.sp
    val size24 = 24.sp
    val size28 = 28.sp
    val size30 = 30.sp
    val size32 = 32.sp
    val size34 = 34.sp
    val size40 = 40.sp
    val size52 = 52.sp
    val size58 = 58.sp
    val titleTracking = (-0.9).sp
    val numberTracking = (-1.6).sp
    val sectionTracking = (-0.3).sp
    val numeric = TextStyle(fontFeatureSettings = "tnum")
}

/** "EXPIRED" -> "Expired". Leaves mixed-case strings alone. */
fun String.asSentenceCase(): String {
    val letters = filter { it.isLetter() }
    return if (letters.length > 1 && letters.all { it.isUpperCase() }) {
        lowercase().replaceFirstChar { it.titlecase() }
    } else {
        this
    }
}

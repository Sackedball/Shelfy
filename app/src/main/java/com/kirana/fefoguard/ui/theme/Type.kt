package com.kirana.fefoguard.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.kirana.fefoguard.R

/**
 * Type voice.
 *
 *  - Display: Bricolage Grotesque. Shop-sign warmth for titles and the big rupee figures.
 *    The "numeral" cut is a condensed, heavy optical size reserved for hero amounts.
 *  - Text: Schibsted Grotesk. A sturdy newspaper grotesk; every number uses tabular figures.
 *  - Mono: Geist Mono. Barcodes, lot numbers, bill IDs: things you read character by character.
 *
 * All three are SIL Open Font License 1.1 (see licenses/ in the handoff). Static instances were
 * cut from the variable sources so API 26 renders exactly the same as API 35.
 *
 * Hierarchy is built from weight, size and tracking contrast: display sizes track tight,
 * small labels track open, body stays neutral.
 */
object KiranaFonts {
    val Display =
        FontFamily(
            Font(R.font.kirana_display_semibold, FontWeight.SemiBold),
            Font(R.font.kirana_display_bold, FontWeight.Bold),
        )
    val Numeral = FontFamily(Font(R.font.kirana_display_numeral, FontWeight.ExtraBold))
    val Text =
        FontFamily(
            Font(R.font.kirana_text_regular, FontWeight.Normal),
            Font(R.font.kirana_text_medium, FontWeight.Medium),
            Font(R.font.kirana_text_semibold, FontWeight.SemiBold),
            Font(R.font.kirana_text_bold, FontWeight.Bold),
        )
    val Mono = FontFamily(Font(R.font.kirana_mono_medium, FontWeight.Medium))
}

private const val TNUM = "tnum"
private const val TNUM_ZERO = "tnum, zero"

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun display(
    size: Int,
    line: Int,
    tracking: Float,
    weight: FontWeight = FontWeight.Bold,
) = TextStyle(
    fontFamily = KiranaFonts.Display,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    lineHeightStyle = Trim,
)

private fun text(
    size: Int,
    line: Int,
    weight: FontWeight,
    tracking: Float = 0f,
    tabular: Boolean = false,
) = TextStyle(
    fontFamily = KiranaFonts.Text,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    // Tabular figures space commas and full stops like digits, so prose must not use them.
    fontFeatureSettings = if (tabular) TNUM else null,
    lineHeightStyle = Trim,
)

/** Material 3 roles, so every M3 component (dialogs, date picker, text fields) speaks Kirana. */
val Typography =
    Typography(
        displayLarge =
            TextStyle(
                fontFamily = KiranaFonts.Numeral,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 60.sp,
                lineHeight = 62.sp,
                letterSpacing = (-1.8).sp,
                fontFeatureSettings = TNUM,
                lineHeightStyle = Trim,
            ),
        displayMedium =
            TextStyle(
                fontFamily = KiranaFonts.Numeral,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 44.sp,
                lineHeight = 48.sp,
                letterSpacing = (-1.2).sp,
                fontFeatureSettings = TNUM,
                lineHeightStyle = Trim,
            ),
        displaySmall = display(36, 40, -1.0f),
        headlineLarge = display(32, 36, -0.9f),
        headlineMedium = display(28, 32, -0.7f),
        headlineSmall = display(24, 28, -0.5f, FontWeight.SemiBold),
        titleLarge = display(20, 25, -0.3f, FontWeight.SemiBold),
        titleMedium = text(17, 22, FontWeight.SemiBold, -0.1f),
        titleSmall = text(15, 20, FontWeight.SemiBold),
        bodyLarge = text(17, 24, FontWeight.Normal),
        bodyMedium = text(15, 21, FontWeight.Normal),
        bodySmall = text(13, 18, FontWeight.Normal, 0.05f),
        labelLarge = text(15, 20, FontWeight.SemiBold, 0.05f),
        labelMedium = text(13, 16, FontWeight.Medium, 0.1f),
        labelSmall = text(11, 14, FontWeight.Medium, 0.3f),
    )

/** Styles M3 has no role for. */
@Immutable
data class KiranaType(
    /** The one big number on a screen. Condensed, heavy, tabular. */
    val hero: TextStyle,
    /** A prominent amount inside a section (totals, revenue). */
    val amountLarge: TextStyle,
    /** Row amounts and quantities: aligns in columns. */
    val amount: TextStyle,
    /** Small amounts, secondary figures. */
    val amountSmall: TextStyle,
    /** Mono, uppercase-friendly kicker above sections ("01 · SELL FIRST"). */
    val eyebrow: TextStyle,
    /** Barcodes, lot numbers, bill IDs. */
    val code: TextStyle,
    /** Big row numeral (days left in Sell First). */
    val rowNumeral: TextStyle,
    /** Screen title (large title before it collapses into the toolbar). */
    val screenTitle: TextStyle,
)

val DefaultKiranaType =
    KiranaType(
        hero =
            TextStyle(
                fontFamily = KiranaFonts.Numeral,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 64.sp,
                lineHeight = 64.sp,
                letterSpacing = (-2.2).sp,
                fontFeatureSettings = TNUM,
                lineHeightStyle = Trim,
            ),
        amountLarge =
            TextStyle(
                fontFamily = KiranaFonts.Numeral,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.9).sp,
                fontFeatureSettings = TNUM,
                lineHeightStyle = Trim,
            ),
        amount = text(17, 22, FontWeight.SemiBold, -0.1f, tabular = true),
        amountSmall = text(13, 18, FontWeight.Medium, tabular = true),
        eyebrow =
            TextStyle(
                fontFamily = KiranaFonts.Mono,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 1.1.sp,
                fontFeatureSettings = TNUM_ZERO,
                lineHeightStyle = Trim,
            ),
        code =
            TextStyle(
                fontFamily = KiranaFonts.Mono,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.2.sp,
                fontFeatureSettings = TNUM_ZERO,
                lineHeightStyle = Trim,
            ),
        rowNumeral =
            TextStyle(
                fontFamily = KiranaFonts.Numeral,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 34.sp,
                lineHeight = 34.sp,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = TNUM,
                lineHeightStyle = Trim,
            ),
        screenTitle = display(34, 38, -1.1f),
    )

/**
 * Letter spacing is a Latin effect: tight negative tracking and wide mono kickers both pull Devanagari apart. With Devanagari it splits a short word into
 * clusters on separate lines ("स्कॅन" became "स्कॅ" / "न"), so Hindi and Marathi use zero tracking.
 */
private fun TextStyle.withoutNegativeTracking(): TextStyle = if (letterSpacing.value != 0f) copy(letterSpacing = 0.sp) else this

fun androidx.compose.material3.Typography.forDevanagari(): androidx.compose.material3.Typography =
    copy(
        displayLarge = displayLarge.withoutNegativeTracking(),
        displayMedium = displayMedium.withoutNegativeTracking(),
        displaySmall = displaySmall.withoutNegativeTracking(),
        headlineLarge = headlineLarge.withoutNegativeTracking(),
        headlineMedium = headlineMedium.withoutNegativeTracking(),
        headlineSmall = headlineSmall.withoutNegativeTracking(),
        titleLarge = titleLarge.withoutNegativeTracking(),
        titleMedium = titleMedium.withoutNegativeTracking(),
        titleSmall = titleSmall.withoutNegativeTracking(),
        bodyLarge = bodyLarge.withoutNegativeTracking(),
        bodyMedium = bodyMedium.withoutNegativeTracking(),
        bodySmall = bodySmall.withoutNegativeTracking(),
        labelLarge = labelLarge.withoutNegativeTracking(),
        labelMedium = labelMedium.withoutNegativeTracking(),
        labelSmall = labelSmall.withoutNegativeTracking(),
    )

fun KiranaType.forDevanagari(): KiranaType =
    copy(
        hero = hero.withoutNegativeTracking(),
        amountLarge = amountLarge.withoutNegativeTracking(),
        amount = amount.withoutNegativeTracking(),
        amountSmall = amountSmall.withoutNegativeTracking(),
        eyebrow = eyebrow.withoutNegativeTracking(),
        code = code.withoutNegativeTracking(),
        rowNumeral = rowNumeral.withoutNegativeTracking(),
        screenTitle = screenTitle.withoutNegativeTracking(),
    )

val LocalKiranaType = staticCompositionLocalOf { DefaultKiranaType }

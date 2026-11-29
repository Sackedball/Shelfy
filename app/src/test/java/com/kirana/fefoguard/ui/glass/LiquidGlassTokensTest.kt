package com.kirana.fefoguard.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.theme.GlassTintTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassTokensTest {
    @Test
    fun `test glass base color and white lift opacity`() {
        assertEquals(Color.White, GlassTintTokens.glassBaseColor(isDark = true))
        assertEquals(
            GlassTintTokens.SurfaceBaseLight,
            GlassTintTokens.glassBaseColor(isDark = false),
        )

        assertEquals(
            GlassTintTokens.BaseSurfaceOpacityDark,
            GlassTintTokens.baseOpacity(isDark = true),
            0.001f,
        )
        assertEquals(
            GlassTintTokens.BaseSurfaceOpacityLight,
            GlassTintTokens.baseOpacity(isDark = false),
            0.001f,
        )
    }

    @Test
    fun `test hairline borders and adaptive text`() {
        assertEquals(GlassTintTokens.BorderDark, GlassTintTokens.borderColor(isDark = true))
        assertEquals(GlassTintTokens.BorderLight, GlassTintTokens.borderColor(isDark = false))

        assertEquals(
            GlassTintTokens.TextPrimaryDark,
            GlassTintTokens.adaptiveTextColor(isDark = true),
        )
        assertEquals(
            GlassTintTokens.TextPrimaryLight,
            GlassTintTokens.adaptiveTextColor(isDark = false),
        )

        // High backdrop luminance yields dark text for contrast
        assertEquals(
            GlassTintTokens.TextPrimaryLight,
            GlassTintTokens.adaptiveTextColor(isDark = true, backdropLuminance = 0.8f),
        )
        assertEquals(
            GlassTintTokens.TextPrimaryDark,
            GlassTintTokens.adaptiveTextColor(isDark = false, backdropLuminance = 0.2f),
        )
    }

    @Test
    fun `test glass specs presets`() {
        // Dense sheet text needs more obscuration than floating navigation.
        assertTrue(GlassStyle.Sheet.blur > GlassStyle.Bar.blur)
        assertTrue(GlassStyle.Sheet.darkTint.alpha > GlassStyle.Bar.darkTint.alpha)
        assertTrue(GlassStyle.Sheet.lightTint.alpha > GlassStyle.Bar.lightTint.alpha)
        // Press feedback belongs to controls; a full navigation bar must not jump in size.
        assertTrue(GlassStyle.Control.swell > 0f)
        assertEquals(0f, GlassStyle.Bar.swell, 0.001f)
    }
}

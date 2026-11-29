package com.kirana.fefoguard.ui.glass

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A glass panel for *floating* UI only (popovers, toasts over content). Content lists and cards
 * stay flat: glass is reserved for things that hover above the shop's data.
 */
@Composable
fun IosGlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    style: GlassStyle = GlassStyle.Bar,
    contentPadding: Dp = 16.dp,
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.liquidGlass(radius = radius, style = style, isDark = isDark, clipContent = true)) {
        Box(Modifier.padding(contentPadding), content = content)
    }
}

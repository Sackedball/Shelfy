package com.kirana.fefoguard.ui.glass

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Generic glass capsule button (compatibility wrapper over [glassButton]). 48dp minimum target. */
@Composable
fun IosGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .glassButton(
                radius = 999.dp,
                tint = tint,
                enabled = enabled,
                isDark = isDark,
                onClick = onClick,
            ).defaultMinSize(minHeight = 48.dp, minWidth = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

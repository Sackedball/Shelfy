package com.kirana.fefoguard.ui.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.glass.ContinuousRoundedRectangle
import com.kirana.fefoguard.ui.motion.Motion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Radius
import com.kirana.fefoguard.ui.theme.Stroke

/**
 * A grouped content surface: flat fill, continuous corners, no shadow. Used sparingly (receipts,
 * grouped settings); most data sits directly on the canvas as ledger rows separated by hairlines.
 * Its content is BoxScope, so use a Column for multiple vertical children.
 */
@Composable
fun ConvxCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = Radius.Lg,
    shape: Shape = ContinuousRoundedRectangle(cornerRadius),
    containerColor: Color = Color.Unspecified,
    backgroundColor: Color = containerColor,
    borderColor: Color = Color.Unspecified,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Kirana.colors
    val bg = if (backgroundColor != Color.Unspecified) backgroundColor else colors.surface
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val fill = colors.pressFill

    Box(
        modifier =
            modifier
                .animateContentSize(animationSpec = Motion.spring(Springs.Gentle))
                .clip(shape)
                .background(bg)
                .then(
                    if (borderColor !=
                        Color.Unspecified
                    ) {
                        Modifier.border(Stroke.Hairline, borderColor, shape)
                    } else {
                        Modifier
                    },
                ).then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = source,
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                ).drawWithContent {
                    drawContent()
                    if (pressed) drawRect(fill)
                },
    ) {
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

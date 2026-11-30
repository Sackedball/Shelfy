package com.kirana.fefoguard.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.glassButton
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes

enum class ConvxButtonStyle { Primary, Secondary, Destructive, Tinted, Quiet }
typealias ConvxButtonVariant = ConvxButtonStyle

/**
 * The app's button. Flat and confident inside content (glass is for floating chrome); pass
 * [glass] = true for buttons that float over the camera or other live content.
 *
 *  - Primary: solid Peacock. One per view; it is the next step of the sale.
 *  - Secondary: Peacock on a soft Peacock ground.
 *  - Destructive: chilli; only for actions that remove or reverse.
 *  - Tinted: a semantic tint ([tint]) on its soft ground.
 *  - Quiet: text only, for "Cancel"-like exits ([tint] recolours it).
 *
 * Press: spring scale + a darkening veil that appears instantly. Disabled: 40% and inert.
 * [shape] is kept for source compatibility. Minimum height is always 48dp.
 */
@Composable
fun ConvxButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ConvxButtonStyle = ConvxButtonStyle.Primary,
    style: ConvxButtonStyle = variant,
    tint: Color = Color.Unspecified,
    shape: Shape? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
    isDark: Boolean = isSystemInDarkTheme(),
    loading: Boolean = false,
    glass: Boolean = false,
) {
    ConvxButton(
        onClick = onClick,
        modifier = modifier,
        style = style,
        tint = tint,
        shape = shape,
        enabled = enabled,
        minHeight = minHeight,
        isDark = isDark,
        loading = loading,
        glass = glass,
    ) {
        Text(text = text, maxLines = 1)
    }
}

@Composable
fun ConvxButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ConvxButtonStyle = ConvxButtonStyle.Primary,
    variant: ConvxButtonStyle = style,
    tint: Color = Color.Unspecified,
    shape: Shape? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp,
    isDark: Boolean = isSystemInDarkTheme(),
    loading: Boolean = false,
    glass: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = Kirana.colors
    val s = if (style != ConvxButtonStyle.Primary) style else variant
    val semantic = if (tint != Color.Unspecified) tint else colors.accent
    val (container, contentColor) =
        when (s) {
            ConvxButtonStyle.Primary -> colors.accent to colors.onAccent
            ConvxButtonStyle.Secondary ->
                colors.accentSoft.compositeOver(colors.surface) to
                    colors.accent
            ConvxButtonStyle.Destructive ->
                colors.danger.ink to
                    (if (colors.isDark) colors.canvas else Color.White)
            ConvxButtonStyle.Tinted ->
                semantic.copy(alpha = 0.14f).compositeOver(colors.surface) to
                    semantic
            ConvxButtonStyle.Quiet ->
                Color.Transparent to
                    (if (tint != Color.Unspecified) tint else colors.accent)
        }
    val animatedContainer by animateColorAsState(
        container,
        tween(Durations.Short),
        label = "buttonContainer",
    )
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val veil =
        if (colors.isDark) {
            Color.White.copy(
                alpha = 0.10f,
            )
        } else {
            Color.Black.copy(alpha = 0.10f)
        }
    val btnShape = shape ?: KiranaShapes.Md
    val minH = if (minHeight < 48.dp) 48.dp else minHeight

    val surface =
        if (glass) {
            Modifier.glassButton(
                radius = 999.dp,
                style = GlassStyle.Control,
                tint =
                    if (s ==
                        ConvxButtonStyle.Primary
                    ) {
                        colors.accent.copy(alpha = 0.9f)
                    } else {
                        Color.Unspecified
                    },
                enabled = enabled && !loading,
                isDark = isDark,
                onClick = onClick,
            )
        } else {
            Modifier
                .pressScale(source, 0.97f, enabled)
                .clip(btnShape)
                .background(animatedContainer)
                .drawWithContent {
                    drawContent()
                    if (pressed) drawRect(veil)
                }.clickable(
                    interactionSource = source,
                    indication = null,
                    enabled = enabled && !loading,
                    role = Role.Button,
                    onClick = onClick,
                )
        }

    Row(
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.4f)
                .then(surface)
                .defaultMinSize(minHeight = minH, minWidth = 48.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val textColor =
            if (glass &&
                s == ConvxButtonStyle.Primary
            ) {
                Color.White
            } else if (glass) {
                colors.ink
            } else {
                contentColor
            }
        CompositionLocalProvider(
            LocalContentColor provides textColor,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(color = textColor),
        ) {
            if (loading) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    GlassSpinner(Modifier.size(20.dp), color = textColor)
                }
            } else {
                content()
            }
        }
    }
}

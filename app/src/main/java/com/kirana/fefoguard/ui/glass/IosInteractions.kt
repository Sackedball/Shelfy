package com.kirana.fefoguard.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Motion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.theme.LocalKiranaColors
import kotlinx.coroutines.launch

/** Content-level press feedback (rows, chips). Glass surfaces use [glassButton] instead. */
fun Modifier.iosPressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    interactionSource: MutableInteractionSource? = null,
): Modifier =
    composed {
        val source = interactionSource ?: remember { MutableInteractionSource() }
        pressScale(source, pressedScale, enabled)
    }

/**
 * Flat row highlight: appears instantly on touch-down (the finger needs to see the hit at once),
 * then fades out after release.
 */
fun Modifier.iosRowPress(
    isDark: Boolean? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
): Modifier =
    composed {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val fill = LocalKiranaColors.current.pressFill
        val reduced = LocalReducedMotion.current
        val a =
            animateFloatAsState(
                targetValue = if (pressed && enabled) 1f else 0f,
                animationSpec =
                    Motion.fade(
                        if (pressed) 0 else Durations.Medium,
                        com.kirana.fefoguard.ui.motion.Easings.Standard,
                        reduced,
                    ),
                label = "rowPress",
            )
        this
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = source,
                        indication = null,
                        enabled = enabled,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ).drawBehind { if (a.value > 0.01f) drawRect(fill, alpha = a.value) }
    }

/** Pressed amount + touch point for one glass control (drives swell). */
@Stable
class GlassPress internal constructor() {
    internal val anim = Animatable(0f)
    var touch by mutableStateOf(Offset.Unspecified)
        internal set
    val progress: Float get() = anim.value
}

@Composable
fun rememberGlassPress(source: InteractionSource): GlassPress {
    val press = remember { GlassPress() }
    val reduced = LocalReducedMotion.current
    LaunchedEffect(source, reduced) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    press.touch = interaction.pressPosition
                    launch { press.anim.animateTo(1f, Motion.spring(Springs.Snappy, reduced)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel ->
                    launch { press.anim.animateTo(0f, Motion.spring(Springs.Release, reduced)) }
            }
        }
    }
    return press
}

/**
 * A tappable glass surface: swells under the finger with a gel-like spring, and a burst of
 * light radiates from the exact touch point. Releases loosely, like a drop settling.
 */
@Composable
fun Modifier.glassButton(
    radius: Dp = 22.dp,
    style: GlassStyle = GlassStyle.Control,
    tint: Color = Color.Unspecified,
    enabled: Boolean = true,
    isDark: Boolean = isSystemInDarkTheme(),
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val press = rememberGlassPress(source)
    val state = rememberLiquidGlassState()
    val reduced = LocalReducedMotion.current
    LaunchedEffect(source, reduced) {
        source.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                launch {
                    state.pressAt(interaction.pressPosition, reduced)
                }
            }
        }
    }
    return this
        .alpha(if (enabled) 1f else 0.42f)
        .liquidGlass(
            radius = radius,
            style = style,
            tint = tint,
            isDark = isDark,
            press = { press.progress },
            state = state,
        ).clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

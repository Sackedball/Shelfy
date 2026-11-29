package com.kirana.fefoguard.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.theme.GlassTintTokens

/**
 * Live inputs of one piece of glass (or one cluster of glass, like the dock).
 *
 * Everything the renderer animates lives here and is only *read in the draw phase*, so touches,
 * tilt, bursts and morphs redraw the glass without recomposing anything:
 *
 *  - [backdrop]   what is behind the glass (the recorded screen content)
 *  - [touch]      last finger position in the surface's local px (drives burst + rim pooling)
 *  - [tilt]       device tilt, -1..1 on each axis (moves the specular light)
 *  - [morph]      0..1 shape morph progress for clusters (e.g. Add -> menu)
 *  - [materialize]0..1 how "condensed" the glass is: refraction, specular and blur ramp with it
 *  - [luminance]  measured backdrop luminance (0..1), or -1 when unknown
 */
@Stable
class LiquidGlassState internal constructor(
    backdrop: GlassBackdrop?,
) {
    var backdrop: GlassBackdrop? by mutableStateOf(backdrop)
        internal set

    var touch: Offset by mutableStateOf(Offset.Unspecified)
        private set

    var tilt: Offset by mutableStateOf(Offset.Zero)
        internal set

    var morph: Float by mutableFloatStateOf(0f)

    internal val burst = Animatable(1f)
    internal val materializeAnim = Animatable(1f)

    /** Measured backdrop luminance, smoothed; -1 = not measured (fallback tiers, first frame). */
    var luminance: Float by mutableFloatStateOf(-1f)
        internal set

    val burstProgress: Float get() = burst.value
    val materialize: Float get() = materializeAnim.value

    /**
     * Gel press: light radiates from [at] (local px). The ring's travel is a spring, so a second
     * press mid-burst restarts it from the new point without a visual jump in brightness.
     */
    suspend fun pressAt(
        at: Offset,
        reduced: Boolean,
    ) {
        touch = at
        if (reduced) {
            burst.snapTo(1f)
            return
        }
        burst.snapTo(0f)
        burst.animateTo(
            1f,
            spring(dampingRatio = 1f, stiffness = 38f, visibilityThreshold = 0.002f),
        )
    }

    /** Moves the light pool without a burst (dragging across the glass). */
    fun hover(at: Offset) {
        touch = at
    }

    fun release() {
        touch = Offset.Unspecified
    }

    /** Condense into existence (0 -> 1) or evaporate (1 -> 0). */
    suspend fun materializeTo(
        target: Float,
        reduced: Boolean,
    ) {
        if (reduced) {
            materializeAnim.animateTo(target, tween(Durations.Short))
        } else {
            materializeAnim.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 180f))
        }
    }

    suspend fun snapMaterialize(value: Float) {
        materializeAnim.snapTo(value)
    }

    internal fun publishLuminance(sample: Float) {
        luminance = if (luminance < 0f) sample else luminance + (sample - luminance) * 0.45f
    }
}

@Composable
fun rememberLiquidGlassState(
    backdrop: GlassBackdrop? = LocalGlassBackdrop.current,
): LiquidGlassState {
    val state = remember { LiquidGlassState(backdrop) }
    state.backdrop = backdrop
    return state
}

/**
 * Label/icon colour for content sitting on this glass. Follows the *measured* backdrop when
 * known (with hysteresis so it does not flicker at the threshold), otherwise the theme.
 * Recomposes only when the colour actually flips, then cross-fades.
 */
@Composable
fun LiquidGlassState?.onGlassColor(isDark: Boolean): Color {
    val state = this
    val lightBackdrop by remember(state, isDark) {
        var last = !isDark
        derivedStateOf {
            val l = state?.luminance ?: -1f
            last =
                when {
                    l < 0f -> !isDark
                    last && l < 0.38f -> false
                    !last && l > 0.56f -> true
                    else -> last
                }
            last
        }
    }
    val target = if (lightBackdrop) GlassTintTokens.TextPrimaryLight else GlassTintTokens.TextPrimaryDark
    val reduced = LocalReducedMotion.current
    return animateColorAsState(
        target,
        tween(if (reduced) Durations.Micro else Durations.Short),
        label = "onGlass",
    ).value
}

/** Secondary label colour on glass (unselected tabs, captions). */
@Composable
fun LiquidGlassState?.onGlassSecondary(isDark: Boolean): Color = onGlassColor(isDark).copy(alpha = 0.66f)

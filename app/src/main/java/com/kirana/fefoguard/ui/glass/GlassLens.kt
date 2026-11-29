package com.kirana.fefoguard.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A glass puck that slides between options. It stretches along its travel in proportion to
 * velocity and keeps its area (it thins as it stretches), like a drop being dragged.
 *
 * Deformation happens in layout, not with a layer transform, so the backdrop slice the glass
 * samples stays pixel-exact. [x] is the left edge in px relative to where this is placed.
 * The tab bar uses its own two-edge droplet (see GlassTabBar); this is for smaller controls.
 */
@Composable
fun SlidingLens(
    x: Animatable<Float, AnimationVector1D>,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    press: () -> Float = { 0f },
    style: GlassStyle = GlassStyle.Lens,
    tint: Color = Color.Unspecified,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val density = LocalDensity.current
    val wPx = with(density) { width.roundToPx() }
    val hPx = with(density) { height.roundToPx() }
    Box(
        modifier
            .size(width, height)
            .layout { measurable, _ ->
                val xv = x.value
                val stretch = (abs(x.velocity) / 5000f).coerceIn(0f, 0.28f)
                val pr = press().coerceIn(-0.2f, 1f)
                val sx = 1f + stretch + 0.1f * pr
                val sy = (1f / sqrt(1f + stretch)) * (1f + 0.1f * pr)
                val w = (wPx * sx).roundToInt()
                val h = (hPx * sy).roundToInt()
                val p = measurable.measure(Constraints.fixed(w, h))
                layout(wPx, hPx) { p.place(((wPx - w) / 2f + xv).roundToInt(), (hPx - h) / 2) }
            }.liquidGlass(
                radius = 999.dp,
                style = style,
                tint = tint,
                isDark = isDark,
                castShadow = false,
            ),
    )
}

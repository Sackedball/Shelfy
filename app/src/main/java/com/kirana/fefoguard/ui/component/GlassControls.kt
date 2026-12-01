package com.kirana.fefoguard.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Segmented control for in-content filters (status, discount, payment method).
 *
 * A raised "thumb" slides in a sunk track. Like the tab bar's bead, the thumb has two edges on
 * different springs (the leading edge pulls ahead, the trailing edge follows), so it visibly
 * travels and stretches rather than jumping. Flat, not glass: it lives inside content.
 *
 * Semantics: a selectable group of Role.Tab with selected state; 48dp tall.
 */
@Composable
fun KiranaSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    selectedInk: Color = Color.Unspecified,
) {
    if (options.isEmpty()) return
    val colors = Kirana.colors
    val reduced = LocalReducedMotion.current
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val pad = with(density) { 3.dp.toPx() }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(KiranaShapes.Md)
            .background(colors.surfaceSunk),
    ) {
        val segW = (constraints.maxWidth - pad * 2f) / options.size
        val left = remember { Animatable(pad + selectedIndex * segW) }
        val right = remember { Animatable(pad + (selectedIndex + 1) * segW) }
        LaunchedEffect(selectedIndex, segW, reduced) {
            val tl = pad + selectedIndex * segW
            val tr = tl + segW
            if (reduced) {
                left.snapTo(tl)
                right.snapTo(tr)
                return@LaunchedEffect
            }
            val goingRight = tl > left.value
            val lead = Springs.Liquid.spec<Float>()
            val trail = Springs.LiquidTrail.spec<Float>()
            launch { left.animateTo(tl, if (goingRight) trail else lead) }
            right.animateTo(tr, if (goingRight) lead else trail)
        }
        val thumbColor = if (colors.isDark) colors.surfaceDeep else colors.surface
        Box(
            Modifier
                .layout { measurable, c ->
                    val l = left.value
                    val r = right.value
                    val w = (r - l).roundToInt().coerceAtLeast(1)
                    val h = (c.maxHeight - pad * 2f).roundToInt().coerceAtLeast(1)
                    val p = measurable.measure(Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { p.place(l.roundToInt(), pad.roundToInt()) }
                }.shadow(if (colors.isDark) 0.dp else 2.dp, KiranaShapes.Sm, clip = false)
                .clip(KiranaShapes.Sm)
                .background(thumbColor),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(3.dp)
                .selectableGroup(),
        ) {
            options.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                val ink by animateColorAsState(
                    if (selected) {
                        (
                            if (selectedInk !=
                                Color.Unspecified
                            ) {
                                selectedInk
                            } else {
                                colors.ink
                            }
                        )
                    } else {
                        colors.inkSecondary
                    },
                    tween(Durations.Short),
                    label = "segInk",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (!selected) haptics.tick()
                            onSelect(i)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/** Compatibility name for [KiranaSegmented]. */
@Composable
fun GlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
) = KiranaSegmented(options, selectedIndex, onSelect, modifier)

/**
 * Filter chip. Selected = ink capsule (the strongest contrast in the palette, so the active filter
 * is unmistakable); unselected = hairline outline. 48dp tall.
 */
@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val colors = Kirana.colors
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (selected) colors.ink else colors.canvas.copy(alpha = 0f),
        tween(Durations.Short),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        if (selected) colors.canvas else colors.ink,
        tween(Durations.Short),
        label = "chipFg",
    )
    Box(
        modifier
            .height(48.dp)
            .pressScale(source, 0.95f)
            .padding(vertical = 6.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else colors.hairlineStrong, CircleShape)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style =
                MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Loading indicator: an arc that sweeps and turns. Under reduced motion it is a still arc.
 */
@Composable
fun GlassSpinner(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val reduced = LocalReducedMotion.current
    val track = color.copy(alpha = 0.16f)
    if (reduced) {
        Canvas(modifier.size(28.dp)) {
            val w = 3.dp.toPx()
            drawArc(
                track,
                0f,
                360f,
                false,
                Offset(w / 2, w / 2),
                Size(
                    size.width - w,
                    size.height - w,
                ),
                style = Stroke(w),
            )
            drawArc(
                color,
                -90f,
                100f,
                false,
                Offset(w / 2, w / 2),
                Size(
                    size.width - w,
                    size.height - w,
                ),
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "spinner")
    val turn =
        transition.animateFloat(
            0f,
            360f,
            infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "turn",
        )
    val sweep =
        transition.animateFloat(
            40f,
            250f,
            infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
            label = "sweep",
        )
    Canvas(modifier.size(28.dp).graphicsLayer { rotationZ = turn.value }) {
        val w = 3.dp.toPx()
        drawArc(
            track,
            0f,
            360f,
            false,
            Offset(w / 2, w / 2),
            Size(size.width - w, size.height - w),
            style = Stroke(w),
        )
        drawArc(
            color,
            -90f,
            sweep.value,
            false,
            Offset(w / 2, w / 2),
            Size(
                size.width - w,
                size.height - w,
            ),
            style = Stroke(w, cap = StrokeCap.Round),
        )
    }
}

/** Draws a sunk well behind content (inputs, steppers). */
fun Modifier.sunkWell(
    color: Color,
    radius: Dp = 14.dp,
): Modifier =
    drawBehind {
        drawRoundRect(color, cornerRadius = CornerRadius(radius.toPx(), radius.toPx()))
    }

/** Soft ground of [tint] over [base]. */
fun softGround(
    tint: Color,
    base: Color,
    alpha: Float = 0.12f,
): Color = tint.copy(alpha = alpha).compositeOver(base)

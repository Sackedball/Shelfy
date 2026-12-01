@file:Suppress("ktlint:standard:property-naming")

package com.kirana.fefoguard.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.liquidGlass
import com.kirana.fefoguard.ui.glass.squirclePath
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Immutable
data class ConvxNavItem(
    val label: String,
    val icon: ImageVector,
)

/** Test tags for the nav bar's moving parts (used by GlassTabBarTest). */
object GlassTabBarTags {
    const val Bar = "glass_tab_bar"
    const val Bead = "glass_tab_bead"

    fun item(index: Int) = "glass_tab_item_$index"
}

internal fun smoothStep(
    edge0: Float,
    edge1: Float,
    x: Float,
): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Collapse sub-phases, shared with the dock so bar and accessories move as one choreography. */
internal object CollapsePhases {
    /** Labels shrink and fade first. */
    fun labels(p: Float) = smoothStep(0f, 0.35f, p)

    /** Side tabs fade out. */
    fun sideTabs(p: Float) = smoothStep(0.05f, 0.45f, p)

    /** Accessories sink into the bar's row (and coalesce with it on the way). */
    fun drop(p: Float) = smoothStep(0.15f, 0.75f, p)

    /** The bar contracts to a pill. Starts late, so accessories touch it before it pulls away. */
    fun bar(p: Float) = smoothStep(0.30f, 1f, p)
}

/**
 * The tab bar's content: five destinations and the droplet bead. The glass *body* of the bar is
 * drawn by [GlassDock] (it belongs to the dock's coalescing cluster); this composable draws the
 * items, the bead (its own clearer drop of glass) and handles tap, gel press and drag-to-scrub.
 *
 * Droplet selection: the bead has two edges driven by differently tuned springs. On a tab change
 * the leading edge springs ahead (stiffer) and the trailing edge lags (softer), so the drop
 * stretches toward the destination, thins to keep its volume, overshoots slightly and settles.
 * It never cross-fades or teleports.
 *
 * Drag to scrub: press and slide. The bead follows the finger and swells into a magnifying lens
 * that refracts the icons beneath it (the icon row is recorded once into a layer and redrawn
 * magnified inside the bead). Release snaps to the nearest tab with velocity-aware momentum.
 *
 * Semantics: a selectable group of Role.Tab items with selected state. When the dock is compact
 * the hidden tabs leave the accessibility tree and the visible one becomes "Expand navigation".
 *
 * @param fullWidth the expanded bar width (items are always laid out at this width)
 * @param minimize continuous 0..1 collapse progress (read in layout/draw only)
 */
@Composable
fun GlassTabBar(
    items: List<ConvxNavItem>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    fullWidth: Dp,
    minimize: () -> Float,
    onExpand: () -> Unit,
    compactWidth: Dp,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    accent: Color = MaterialTheme.colorScheme.primary,
    onPress: (Offset) -> Unit = {},
    onRelease: () -> Unit = {},
) {
    if (items.isEmpty()) return
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val latestSelect by rememberUpdatedState(onItemSelected)
    val latestExpand by rememberUpdatedState(onExpand)
    val latestPress by rememberUpdatedState(onPress)
    val latestRelease by rememberUpdatedState(onRelease)

    val inset = with(density) { 4.dp.toPx() }
    val fullW = with(density) { fullWidth.toPx() }
    val compactW = with(density) { compactWidth.toPx() }
    val itemW = (fullW - inset * 2f) / items.size
    val beadInsetX = with(density) { 3.dp.toPx() }
    val beadW0 = itemW - beadInsetX * 2f
    val beadH0 = with(density) { 54.dp.toPx() }
    val compactBeadW = compactW - with(density) { 10.dp.toPx() }
    val labelShift = with(density) { 7.dp.toPx() }

    fun leftFor(index: Int) = inset + index * itemW + beadInsetX

    val left = remember { Animatable(leftFor(selectedIndex)) }
    val right = remember { Animatable(leftFor(selectedIndex) + beadW0) }
    val swell = remember { Animatable(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    var hoverIndex by remember { mutableIntStateOf(selectedIndex) }

    // Droplet travel on selection change (also re-targets after a size change).
    LaunchedEffect(selectedIndex, itemW, reduced) {
        if (scrubbing) return@LaunchedEffect
        val tl = leftFor(selectedIndex)
        val tr = tl + beadW0
        if (reduced) {
            launch { left.animateTo(tl, tween(Durations.Short)) }
            right.animateTo(tr, tween(Durations.Short))
            return@LaunchedEffect
        }
        val movingRight = tl > left.value
        val lead = Springs.Liquid.spec<Float>()
        val trail = Springs.LiquidTrail.spec<Float>()
        launch { left.animateTo(tl, if (movingRight) trail else lead) }
        right.animateTo(tr, if (movingRight) lead else trail)
    }

    val collapsedForA11y by remember { derivedStateOf { minimize() > 0.5f } }
    val expandLabel = stringResource(R.string.expand_navigation)
    val iconsLayer = rememberGraphicsLayer()
    val beadFrame = remember { FloatArray(2) }
    val currentSelected by rememberUpdatedState(selectedIndex)

    Box(
        modifier
            .testTag(GlassTabBarTags.Bar)
            .clipToBounds()
            .pointerInput(items.size, itemW, reduced) {
                awaitEachGesture {
                    val down =
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    latestPress(down.position)
                    if (minimize() > 0.5f) {
                        // Compact: any touch expands; selection is not scrubbable while compact.
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Main)
                        } while (e.changes.any { it.pressed })
                        latestRelease()
                        latestExpand()
                        return@awaitEachGesture
                    }
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var travelled = 0f
                    var x = down.position.x
                    var lastMoveTime = down.uptimeMillis
                    var releaseTime = down.uptimeMillis
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        releaseTime = change.uptimeMillis
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                        if (change.position !=
                            change.previousPosition
                        ) {
                            lastMoveTime = change.uptimeMillis
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        x = change.position.x
                        if (!dragging) {
                            travelled += change.positionChange().x
                            if (abs(travelled) > viewConfiguration.touchSlop) {
                                dragging = true
                                scrubbing = true
                                hoverIndex = currentSelected
                                if (!reduced) {
                                    scope.launch {
                                        swell.animateTo(1f, Springs.Liquid.spec())
                                    }
                                }
                            }
                        }
                        if (dragging) {
                            change.consume()
                            val cx = x.coerceIn(inset + beadW0 / 2f, fullW - inset - beadW0 / 2f)
                            val tl = cx - beadW0 / 2f
                            if (reduced) {
                                scope.launch {
                                    left.snapTo(tl)
                                    right.snapTo(tl + beadW0)
                                }
                            } else {
                                // Leading edge follows tightly, trailing edge lags: a dragged drop.
                                val goingRight = tl > left.value
                                scope.launch {
                                    left.animateTo(
                                        tl,
                                        spring(0.85f, if (goingRight) 380f else 1500f),
                                    )
                                }
                                scope.launch {
                                    right.animateTo(
                                        tl + beadW0,
                                        spring(0.85f, if (goingRight) 1500f else 380f),
                                    )
                                }
                            }
                            val idx = ((x - inset) / itemW).toInt().coerceIn(items.indices)
                            if (idx != hoverIndex) {
                                hoverIndex = idx
                                haptics.tick()
                            }
                        }
                    }
                    latestRelease()
                    if (dragging) {
                        val v =
                            if (releaseTime - lastMoveTime >=
                                80
                            ) {
                                0f
                            } else {
                                tracker.calculateVelocity().x
                            }
                        // Momentum: project where a flick would land, then snap to that tab.
                        val projected = x + v * 0.10f
                        val target = ((projected - inset) / itemW).toInt().coerceIn(items.indices)
                        val tl = leftFor(target)
                        scope.launch {
                            if (!reduced) launch { swell.animateTo(0f, Springs.Liquid.spec()) }
                            launch {
                                left.animateTo(tl, Springs.Liquid.spec(), initialVelocity = v)
                            }
                            right.animateTo(
                                tl + beadW0,
                                Springs.LiquidTrail.spec(),
                                initialVelocity = v,
                            )
                            scrubbing = false
                        }
                        if (target != currentSelected) haptics.tick()
                        latestSelect(target)
                    }
                }
            },
    ) {
        // Row of items, laid out at the expanded width and shifted so the active item glides to
        // the compact pill's centre as the dock collapses.
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val placeable =
                        measurable.measure(
                            Constraints.fixed(fullW.roundToInt(), constraints.maxHeight),
                        )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val pBar = CollapsePhases.bar(minimize())
                        val activeCenter = inset + (selectedIndex + 0.5f) * itemW
                        val shift = pBar * (compactW / 2f - activeCenter)
                        placeable.place(shift.roundToInt(), 0)
                    }
                },
        ) {
            Layout(
                modifier =
                    Modifier
                        .selectableGroup()
                        .drawWithContent {
                            // Record the icons once so the bead can redraw them magnified.
                            iconsLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(iconsLayer)
                        },
                content = {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        TabItem(
                            item = item,
                            selected = selected,
                            tint = if (selected) accent else secondaryColor,
                            minimize = minimize,
                            labelShift = labelShift,
                            modifier =
                                Modifier
                                    .testTag(GlassTabBarTags.item(index))
                                    .then(
                                        if (collapsedForA11y) {
                                            if (selected) {
                                                Modifier.clearAndSetSemantics {
                                                    role = Role.Button
                                                    contentDescription = expandLabel
                                                    onClick {
                                                        latestExpand()
                                                        true
                                                    }
                                                }
                                            } else {
                                                Modifier.clearAndSetSemantics { }
                                            }
                                        } else {
                                            Modifier.selectable(
                                                selected = selected,
                                                interactionSource = null,
                                                indication = null,
                                                role = Role.Tab,
                                                onClick = {
                                                    if (minimize() >
                                                        0.5f
                                                    ) {
                                                        latestExpand()
                                                    } else {
                                                        latestSelect(index)
                                                    }
                                                },
                                            )
                                        },
                                    ),
                        )
                    }
                },
            ) { measurables, constraints ->
                val w = itemW.roundToInt()
                val h = constraints.maxHeight
                val placeables = measurables.map { it.measure(Constraints.fixed(w, h)) }
                layout(fullW.roundToInt(), h) {
                    placeables.forEachIndexed { i, p ->
                        p.place((inset + i * itemW).roundToInt(), 0)
                    }
                }
            }

            // The bead: a clearer drop of glass that magnifies the icons beneath it.
            Box(
                Modifier
                    .testTag(GlassTabBarTags.Bead)
                    .layout { measurable, constraints ->
                        val p = minimize()
                        val pBar = CollapsePhases.bar(p)
                        val l = left.value
                        val r = right.value
                        val travelW = (r - l).coerceAtLeast(beadW0 * 0.5f)
                        val w = travelW + (compactBeadW - travelW) * pBar
                        // Volume is conserved: a stretched drop gets thinner.
                        val volume = sqrt(beadW0 / travelW).coerceIn(0.78f, 1.06f)
                        val h =
                            (beadH0 * volume * (1f + 0.07f * swell.value)).coerceAtMost(
                                constraints.maxHeight.toFloat(),
                            )
                        val cx = (l + r) / 2f
                        val x = cx - w / 2f
                        val y = (constraints.maxHeight - h) / 2f
                        beadFrame[0] = x
                        beadFrame[1] = y
                        val placeable =
                            measurable.measure(
                                Constraints.fixed(
                                    w.roundToInt().coerceAtLeast(1),
                                    h.roundToInt().coerceAtLeast(1),
                                ),
                            )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(x.roundToInt(), y.roundToInt())
                        }
                    }.liquidGlass(
                        radius = 999.dp,
                        style = GlassStyle.Lens,
                        isDark = isDark,
                        castShadow = false,
                    ).drawWithContent {
                        // Redraw the recorded icon row, magnified about the bead centre, inside the bead.
                        val bx = beadFrame[0]
                        val by = beadFrame[1]
                        val mag = 1.06f + 0.30f * swell.value
                        clipPath(squirclePath(size.width, size.height, size.height / 2f, 0.6f)) {
                            translate(-bx, -by) {
                                scale(
                                    mag,
                                    mag,
                                    pivot =
                                        Offset(
                                            bx + size.width / 2f,
                                            by + size.height / 2f,
                                        ),
                                ) {
                                    drawLayer(iconsLayer)
                                }
                            }
                        }
                        drawContent()
                    }.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TabItem(
    item: ConvxNavItem,
    selected: Boolean,
    tint: Color,
    minimize: () -> Float,
    labelShift: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = tint,
            modifier =
                Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        val p = minimize()
                        alpha = if (selected) 1f else 1f - CollapsePhases.sideTabs(p)
                        translationY = CollapsePhases.labels(p) * labelShift
                    },
        )
        // The dock has a fixed height, so its labels stop growing past 1.15x text size.
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, minOf(density.fontScale, 1.15f)),
        ) {
            Text(
                text = if (CollapsePhases.labels(minimize()) < 1f) item.label else "",
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .height(14.dp)
                        .graphicsLayer {
                            val l = CollapsePhases.labels(minimize())
                            alpha =
                                (1f - l) * (if (selected) 1f else 1f - CollapsePhases.sideTabs(minimize()))
                            val s = 1f - 0.25f * l
                            scaleX = s
                            scaleY = s
                        },
            )
        }
    }
}

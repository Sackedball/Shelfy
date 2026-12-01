@file:Suppress("ktlint:standard:property-naming")

package com.kirana.fefoguard.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.liquidGlass
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Radius
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Stable
class GlassSheetState internal constructor() {
    internal val progress = Animatable(0f)
    internal var dragY by mutableFloatStateOf(0f)
    internal var reduced = false

    /** Evaporate back into the origin control. */
    suspend fun hide() {
        coroutineScope {
            launch {
                animate(
                    dragY,
                    0f,
                    0f,
                    if (reduced) tween(Durations.Micro) else Springs.Gentle.spec(),
                ) {
                    v,
                    _,
                    ->
                    dragY =
                        v
                }
            }
            progress.animateTo(
                0f,
                if (reduced) {
                    tween(
                        Durations.Short,
                    )
                } else {
                    androidx.compose.animation.core.spring(
                        dampingRatio = 1f,
                        stiffness = 420f,
                    )
                },
            )
        }
    }
}

@Composable
fun rememberGlassSheetState(): GlassSheetState = remember { GlassSheetState() }

const val GlassSheetTag = "glass_sheet"

/** The widest a sheet gets; wider screens centre it instead of stretching it edge to edge. */
private val MAX_SHEET_WIDTH = 560.dp

/**
 * Liquid Glass sheet.
 *
 * It does not slide in and it does not fade in: it *condenses* out of the control that launched
 * it ([origin], or the dock's cart accessory). Size, position and corner radius morph together
 * while the glass's refraction, specular sharpness and blur ramp from 0 to 1 (materialisation),
 * and the content settles in once the glass has formed.
 *
 * Drag the grabber, or pull down on content that is scrolled to its top, to dismiss with
 * velocity. Pulling *up* meets elastic resistance and springs back.
 */
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    state: GlassSheetState = rememberGlassSheetState(),
    maxHeightFraction: Float = 0.88f,
    isDark: Boolean = isSystemInDarkTheme(),
    origin: Rect? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val chrome = LocalChromeState.current
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val colors = Kirana.colors
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    val imeBottom = WindowInsets.ime.getBottom(density)
    val startRect = remember { origin ?: chrome.accessoryRectInShell() }
    var closing by remember { mutableFloatStateOf(0f) }
    state.reduced = reduced

    DisposableEffect(Unit) {
        chrome.sheetOpen = true
        onDispose { chrome.sheetOpen = false }
    }
    LaunchedEffect(Unit) {
        state.progress.animateTo(1f, if (reduced) tween(Durations.Short) else Springs.Liquid.spec())
    }

    val dismiss: () -> Unit = {
        if (closing == 0f) {
            closing = 1f
            scope.launch {
                state.hide()
                onDismissRequest()
            }
        }
    }
    BackHandler(true) { dismiss() }

    val title = stringResource(R.string.sheet_title)
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .semantics {
                paneTitle = title
                dismiss {
                    dismiss()
                    true
                }
            },
    ) {
        val maxH = constraints.maxHeight
        val dismissDistance = with(density) { 120.dp.toPx() }

        suspend fun settle(velocity: Float) {
            if (state.dragY > dismissDistance || velocity > 1400f) {
                closing = 1f
                animate(state.dragY, maxH.toFloat(), velocity, Springs.Gentle.spec()) { v, _ ->
                    state.dragY =
                        v
                }
                onDismissRequest()
            } else {
                animate(state.dragY, 0f, velocity, Springs.Liquid.spec()) { v, _ ->
                    state.dragY = v
                }
            }
        }

        fun dragBy(delta: Float) {
            val y = state.dragY
            state.dragY =
                if (y + delta < 0f) {
                    // Elastic resistance above the resting position.
                    val over = -(y + delta)
                    -(over / (1f + over / with(density) { 60.dp.toPx() }))
                } else {
                    y + delta
                }
        }

        val connection =
            remember(state) {
                object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (state.dragY > 0f && available.y < 0f) {
                            val used = max(available.y, -state.dragY)
                            state.dragY += used
                            return Offset(0f, used)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (available.y > 0f && source == NestedScrollSource.UserInput) {
                            state.dragY += available.y * 0.9f
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (state.dragY != 0f) {
                            settle(available.y)
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

        // Scrim follows both the condensation and the drag.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = state.progress.value.coerceIn(0f, 1f)
                    val d = (state.dragY / (size.height * 0.5f)).coerceIn(0f, 1f)
                    drawRect(colors.scrim, alpha = p * (1f - d))
                }.pointerInput(Unit) { detectTapGestures { dismiss() } },
        )

        val inset = with(density) { 8.dp.toPx() }

        // On a phone the sheet spans the screen minus the inset. On a tablet or in landscape it stops at
        // MAX_SHEET_WIDTH and sits in the middle instead of stretching across the whole display.
        val finalWidthPx = min(constraints.maxWidth - inset * 2f, with(density) { MAX_SHEET_WIDTH.toPx() })
        val finalLeft = (constraints.maxWidth - finalWidthPx) / 2f
        val cx = constraints.maxWidth / 2f
        val fallback =
            Rect(
                cx - 36f * density.density,
                maxH - navBottom - 44f * density.density,
                cx + 36f * density.density,
                maxH - navBottom - 18f * density.density,
            )
        val o = startRect ?: fallback

        Box(
            Modifier
                .testTag(GlassSheetTag)
                .align(Alignment.BottomStart)
                .offset {
                    val p = state.progress.value
                    val finalBottom = (maxH - max(inset.roundToInt(), max(navBottom, imeBottom))).toFloat()
                    val bottom = lerp(o.bottom, finalBottom, p) + state.dragY
                    IntOffset(lerp(o.left, finalLeft, p).roundToInt(), (bottom - maxH).roundToInt())
                }.liquidGlass(
                    radius = Radius.Sheet,
                    style = GlassStyle.Sheet,
                    isDark = isDark,
                    materialize = { state.progress.value.coerceIn(0f, 1f) },
                    clipContent = true,
                ).layout { measurable, c ->
                    val finalW = finalWidthPx.roundToInt()
                    val limit = ((c.maxHeight - imeBottom) * maxHeightFraction).toInt().coerceAtLeast(0)
                    val body = measurable.measure(Constraints(finalW, finalW, 0, limit))
                    val p = state.progress.value
                    val w = lerp(o.width, finalW.toFloat(), p).roundToInt().coerceAtLeast(1)
                    val h = lerp(o.height, body.height.toFloat(), p).roundToInt().coerceAtLeast(1)
                    layout(w, h) { body.place(0, 0) }
                }.nestedScroll(connection),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = ((state.progress.value - 0.45f) / 0.5f).coerceIn(0f, 1f)
                        alpha = t
                        translationY = (1f - t) * 14.dp.toPx()
                    },
            ) {
                // Grabber: the dedicated drag handle.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { d -> dragBy(d) },
                            onDragStopped = { v -> scope.launch { settle(v) } },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(colors.ink.copy(alpha = 0.22f)),
                    )
                }
                content()
            }
        }
    }
}

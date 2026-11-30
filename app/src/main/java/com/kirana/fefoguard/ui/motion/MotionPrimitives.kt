package com.kirana.fefoguard.ui.motion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---- Haptics ------------------------------------------------------------------------------------

/**
 * Haptics matched to visual events. Uses the platform's semantic constants where available
 * (CONFIRM/REJECT on API 30+, SEGMENT_TICK on 34+) and falls back to the closest older effect.
 * All of them respect the user's system haptics setting; no permission is required.
 */
@Stable
class Haptics internal constructor(
    private val view: View,
) {
    /** Crossing a tab/segment boundary while scrubbing. */
    fun tick() =
        perform(
            if (Build.VERSION.SDK_INT >=
                34
            ) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            },
        )

    /** Finger lands on glass. */
    fun press() = perform(HapticFeedbackConstants.VIRTUAL_KEY)

    /** A drag passed its commit threshold (swipe action armed). */
    fun threshold() =
        perform(
            if (Build.VERSION.SDK_INT >=
                34
            ) {
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            },
        )

    /** Something was saved / scanned / added. */
    fun confirm() =
        perform(
            if (Build.VERSION.SDK_INT >=
                30
            ) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            },
        )

    /** Validation failed / product not found. */
    fun reject() =
        perform(
            if (Build.VERSION.SDK_INT >=
                30
            ) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            },
        )

    private fun perform(constant: Int) {
        view.performHapticFeedback(constant)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

// ---- Press ---------------------------------------------------------------------------------------

/**
 * Spring scale on press for content-level controls (rows, chips, buttons that are not glass).
 * The animated value is only read inside graphicsLayer, so pressing never recomposes.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
): Modifier =
    composed {
        val reduced = LocalReducedMotion.current
        val scale = remember { Animatable(1f) }
        LaunchedEffect(interactionSource, enabled, reduced) {
            interactionSource.interactions.collect { interaction ->
                if (!enabled || reduced) return@collect
                when (interaction) {
                    is PressInteraction.Press ->
                        launch {
                            scale.animateTo(pressedScale, Springs.Snappy.spec())
                        }
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        launch { scale.animateTo(1f, Springs.Release.spec()) }
                }
            }
        }
        graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    }

// ---- Entrance choreography ---------------------------------------------------------------------

/**
 * Remembers which keys already made their entrance, so items revealed once do not replay when a
 * LazyColumn recycles them back into view. Hoist one per screen.
 */
@Stable
class RevealState {
    private val seen = HashSet<Any>()
    private var firstFrameAt = -1L

    internal fun claim(key: Any): Boolean = seen.add(key)

    /** Only items composed in the first moments of the screen stagger; later ones just appear. */
    internal fun isOpening(now: Long): Boolean {
        if (firstFrameAt < 0) firstFrameAt = now
        return now - firstFrameAt < 900
    }
}

@Composable
fun rememberRevealState(): RevealState = remember { RevealState() }

/**
 * Directional staggered reveal: rises [distance] from below while fading in, [Durations.Stagger]
 * ms after the previous item. Communicates reading order: the eye is led top to bottom.
 */
fun Modifier.staggeredReveal(
    state: RevealState,
    key: Any,
    index: Int,
    distance: Dp = 14.dp,
): Modifier =
    composed {
        val reduced = LocalReducedMotion.current
        val shouldAnimate =
            remember(key) {
                state.claim(key) && !reduced && state.isOpening(System.currentTimeMillis())
            }
        val progress = remember(key) { Animatable(if (shouldAnimate) 0f else 1f) }
        if (shouldAnimate) {
            LaunchedEffect(key) {
                delay(Motion.staggerDelay(index, reduced = false))
                progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 260f))
            }
        }
        val dy = with(LocalDensity.current) { distance.toPx() }
        graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * dy
        }
    }

// ---- Error feedback -----------------------------------------------------------------------------

/** A restrained horizontal shake each time [trigger] changes (validation errors). */
fun Modifier.shakeOn(
    trigger: Int,
    amplitude: Dp = 7.dp,
): Modifier =
    composed {
        val reduced = LocalReducedMotion.current
        val x = remember { Animatable(0f) }
        val px = with(LocalDensity.current) { amplitude.toPx() }
        LaunchedEffect(trigger) {
            if (trigger == 0 || reduced) return@LaunchedEffect
            // A struck spring: one sharp displacement released with low damping.
            x.snapTo(px)
            x.animateTo(
                0f,
                spring(dampingRatio = 0.22f, stiffness = 1400f),
                initialVelocity = -px * 40f,
            )
        }
        graphicsLayer { translationX = x.value }
    }

// ---- Rolling numbers ---------------------------------------------------------------------------

/**
 * An odometer. Each digit rolls from its old value to the new one (up when the value grows,
 * down when it shrinks); lower-order digits move first. Tabular figures keep columns stable.
 *
 * Semantics expose only the final [text], so screen readers and tests never see intermediate
 * frames. Under reduced motion the text simply changes.
 */
@Composable
fun RollingNumber(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    var previous by remember { mutableStateOf(text) }
    val direction =
        remember(text) {
            val old = previous.filter { it.isDigit() }.toBigIntegerOrNull()
            val new = text.filter { it.isDigit() }.toBigIntegerOrNull()
            if (old == null || new == null || new >= old) 1f else -1f
        }
    LaunchedEffect(text) { previous = text }

    if (reduced) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            modifier =
                modifier.clearAndSetSemantics {
                    this.text =
                        AnnotatedString(text)
                },
        )
        return
    }
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        val length = text.length
        text.forEachIndexed { i, ch ->
            val fromRight = length - 1 - i
            key(fromRight) {
                RollingChar(
                    ch,
                    direction,
                    delayMillis = fromRight * 28L,
                    style = style,
                    color = color,
                )
            }
        }
    }
}

@Composable
private fun RollingChar(
    char: Char,
    direction: Float,
    delayMillis: Long,
    style: TextStyle,
    color: Color,
) {
    var current by remember { mutableStateOf(char) }
    var old by remember { mutableStateOf<Char?>(null) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(char) {
        if (char == current) return@LaunchedEffect
        val rolls = current.isDigit() && char.isDigit()
        old = current
        current = char
        if (rolls) {
            progress.snapTo(0f)
            delay(delayMillis)
            progress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f))
        } else {
            progress.snapTo(1f)
        }
    }
    Box(Modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        old?.let { o ->
            Text(
                text = o.toString(),
                style = style,
                color = color,
                maxLines = 1,
                modifier =
                    Modifier.graphicsLayer {
                        val p = progress.value
                        translationY = -direction * p * size.height
                        alpha = 1f - p
                    },
            )
        }
        Text(
            text = current.toString(),
            style = style,
            color = color,
            maxLines = 1,
            modifier =
                Modifier.graphicsLayer {
                    val p = progress.value
                    translationY = direction * (1f - p) * size.height
                    alpha = (0.2f + p).coerceAtMost(1f)
                },
        )
    }
}

// ---- Self-drawing checkmark ----------------------------------------------------------------------

/**
 * A check that draws itself: the ring closes, then the tick is written in one stroke.
 * [play] starts it; under reduced motion it is drawn complete immediately.
 */
@Composable
fun DrawnCheckmark(
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 3.dp,
    play: Boolean = true,
    ring: Boolean = true,
) {
    val reduced = LocalReducedMotion.current
    val ringP = remember { Animatable(if (reduced || !ring) 1f else 0f) }
    val tickP = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(play, reduced) {
        if (!play) return@LaunchedEffect
        if (reduced) {
            ringP.snapTo(1f)
            tickP.snapTo(1f)
            return@LaunchedEffect
        }
        if (ring) ringP.animateTo(1f, tween(Durations.Medium, easing = Easings.Draw))
        tickP.animateTo(1f, tween(Durations.Short + 60, easing = Easings.Draw))
    }
    val tick = remember { Path() }
    val segment = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        val w = strokeWidth.toPx()
        val s = size.minDimension
        if (ring) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * ringP.value,
                useCenter = false,
                topLeft = Offset(w / 2f, w / 2f),
                size =
                    androidx.compose.ui.geometry.Size(
                        s - w,
                        s - w,
                    ),
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        tick.reset()
        tick.moveTo(s * 0.29f, s * 0.53f)
        tick.lineTo(s * 0.44f, s * 0.67f)
        tick.lineTo(s * 0.72f, s * 0.37f)
        measure.setPath(tick, false)
        segment.reset()
        measure.getSegment(0f, measure.length * tickP.value, segment, true)
        drawPath(
            segment,
            color,
            style = Stroke(w * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

// ---- Loading skeleton ------------------------------------------------------------------------------

/**
 * A soft sheen that sweeps across placeholder blocks while data loads. Static under reduced motion.
 * This is the only infinite animation in the app, and it only runs while a section is loading.
 */
fun Modifier.skeleton(
    base: Color,
    sheen: Color,
): Modifier =
    composed {
        val reduced = LocalReducedMotion.current
        if (reduced) {
            return@composed drawWithContent { drawRect(base) }
        }
        // State read only in the draw lambda: the sheen redraws without recomposing anything.
        val t =
            rememberInfiniteTransition(label = "skeleton").animateFloat(
                initialValue = -1f,
                targetValue = 2f,
                animationSpec =
                    infiniteRepeatable(
                        tween(1400, easing = Easings.Linear),
                        RepeatMode.Restart,
                    ),
                label = "sheen",
            )
        drawWithContent {
            drawRect(base)
            val x = size.width * t.value
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, sheen, Color.Transparent),
                    start = Offset(x - size.width * 0.4f, 0f),
                    end = Offset(x + size.width * 0.4f, size.height),
                ),
            )
        }
    }

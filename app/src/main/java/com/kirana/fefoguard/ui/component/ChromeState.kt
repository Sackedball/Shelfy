package com.kirana.fefoguard.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.motion.Springs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** A sheet a screen asks the shell to present (so its glass can refract the screen behind it). */
class ScreenSheetRequest(
    val onDismiss: () -> Unit,
    val origin: Rect? = null,
    val content: @Composable ColumnScope.() -> Unit,
)

/** A contextual action a screen offers in the dock's accessory slot (e.g. Home's top promo). */
class DockPromoRequest(
    val label: String,
    val detail: String,
    val onApply: () -> Unit,
)

/**
 * Shared state of the floating glass chrome.
 *
 * [collapse] is the continuous 0..1 reshaping of the dock: 0 = full tab bar with accessories
 * above it, 1 = compact pill with the accessories inline. It follows scroll *distance* while the
 * finger drives the list and settles with a spring on release, using the fling velocity to decide
 * the side, so it can be stopped and reversed at any moment. It is never a binary toggle.
 *
 * Everything here is read in layout/draw lambdas by the chrome, so scrolling does not recompose
 * the bar.
 */
@Stable
class ChromeState(
    private val thresholdPx: Float,
    private val collapseRangePx: Float = thresholdPx * 2.6f,
) {
    /** Scroll offset of the current screen (drives large -> inline title and the edge blur). */
    var scrollPx by mutableFloatStateOf(0f)
        private set

    /** 0 expanded .. 1 compact. */
    var collapse by mutableFloatStateOf(0f)
        private set

    /** Compatibility: true once the dock is more compact than expanded. */
    val minimized: Boolean get() = collapse > 0.5f

    /** Off under reduced motion: the bar then stays fully expanded and legible. */
    var collapseEnabled by mutableStateOf(true)

    var alertDot by mutableStateOf(false)
    var sheetOpen by mutableStateOf(false)
    var screenSheet by mutableStateOf<ScreenSheetRequest?>(null)
    var promo by mutableStateOf<DockPromoRequest?>(null)

    var shellCoordinates: LayoutCoordinates? = null
    var accessoryCoordinates: LayoutCoordinates? = null

    internal var scope: CoroutineScope? = null
    private var settleJob: Job? = null
    private val saved = HashMap<String, Float>()
    private var current = ""

    /** Each top-level screen keeps its own scroll position, matching restored list state. */
    fun switchTo(route: String) {
        saved[current] = scrollPx
        current = route
        scrollPx = saved[route] ?: 0f
        settleTo(0f, 0f)
    }

    /** [delta] > 0 when content moves up (the user scrolls down the list). */
    fun onScrolled(delta: Float) {
        if (delta == 0f) return
        scrollPx = max(0f, scrollPx + delta)
        if (!collapseEnabled) {
            if (collapse != 0f) collapse = 0f
            return
        }
        settleJob?.cancel()
        var next = (collapse + delta / collapseRangePx).coerceIn(0f, 1f)
        // Near the top of a list the bar is always fully available.
        next = next.coerceAtMost((scrollPx / thresholdPx).coerceIn(0f, 1f))
        collapse = next
    }

    /** Called when a drag/fling ends. [velocity] in px/s, positive = scrolling down the list. */
    fun onScrollEnd(velocity: Float) {
        if (!collapseEnabled) return
        val target =
            when {
                scrollPx < thresholdPx -> 0f
                velocity > 900f -> 1f
                velocity < -900f -> 0f
                collapse > 0.5f -> 1f
                else -> 0f
            }
        settleTo(target, velocity / collapseRangePx)
    }

    /** After a fling finished: settle where it stopped, unless a velocity-driven settle is running. */
    fun onFlingFinished() {
        if (settleJob?.isActive == true) return
        onScrollEnd(0f)
    }

    fun expand() = settleTo(0f, 0f)

    private fun settleTo(
        target: Float,
        velocity: Float,
    ) {
        settleJob?.cancel()
        val s = scope
        if (s == null || !collapseEnabled) {
            collapse = target
            return
        }
        if (abs(collapse - target) < 0.001f) {
            collapse = target
            return
        }
        settleJob =
            s.launch {
                animate(collapse, target, velocity, Springs.Gentle.spec()) { value, _ ->
                    collapse =
                        value
                }
            }
    }

    fun accessoryRectInShell(): Rect? = rectInShell(accessoryCoordinates)

    fun rectInShell(coordinates: LayoutCoordinates?): Rect? {
        val shell = shellCoordinates
        if (shell == null || coordinates == null || !shell.isAttached ||
            !coordinates.isAttached
        ) {
            return null
        }
        val tl = shell.localPositionOf(coordinates, Offset.Zero)
        return Rect(tl, Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat()))
    }
}

/** Feeds the screen's scrolling into [ChromeState] (distance while dragging, velocity on release). */
class ChromeScrollConnection(
    private val state: ChromeState,
) : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (abs(consumed.y) > 0f) state.onScrolled(-consumed.y)
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        state.onScrollEnd(-available.y)
        return Velocity.Zero
    }

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        // The fling itself scrolled the list (and the bar with it); settle wherever it stopped.
        state.onFlingFinished()
        return Velocity.Zero
    }
}

val LocalChromeState = compositionLocalOf { ChromeState(100f) }

/** Padding screens apply so content clears the floating chrome but still scrolls beneath it. */
val LocalChromeInsets = compositionLocalOf { PaddingValues(0.dp) }

/**
 * Present a sheet from inside a screen. The shell renders it outside the backdrop source, so the
 * glass can refract the screen behind it. [origin] (shell coordinates) is where it condenses from.
 */
@Composable
fun ScreenSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    origin: Rect? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val chrome = LocalChromeState.current
    val latestDismiss = rememberUpdatedState(onDismiss)
    val latestContent = rememberUpdatedState(content)
    DisposableEffect(visible) {
        if (visible) {
            chrome.screenSheet =
                ScreenSheetRequest(
                    onDismiss = { latestDismiss.value() },
                    origin = origin,
                    content = { latestContent.value(this) },
                )
        }
        onDispose { if (visible) chrome.screenSheet = null }
    }
}

/**
 * Offer a contextual action in the dock's accessory slot while this composable is on screen.
 * Pass null to withdraw it. Callers should `remember` the request (keyed by what it acts on).
 */
@Composable
fun DockPromo(request: DockPromoRequest?) {
    val chrome = LocalChromeState.current
    DisposableEffect(request) {
        chrome.promo = request
        onDispose { if (chrome.promo === request) chrome.promo = null }
    }
}

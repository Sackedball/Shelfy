package com.kirana.fefoguard.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The live picture of "what is behind the glass".
 *
 * Compose cannot sample what lies behind a node, so the shell records the screen content into a
 * [GraphicsLayer] once per frame with [glassBackdropSource] and floating glass draws slices of
 * that layer. Recording costs one display-list capture (no pixel copy); every glass surface then
 * re-draws the same display list through its own RenderEffect.
 *
 * Rule: never apply sampling glass inside the source subtree (it would sample itself).
 * [LocalGlassBackdrop] is only provided to the chrome overlay, so glass used inside content
 * automatically falls back to the flat material.
 */
@Stable
class GlassBackdrop internal constructor(
    internal val layer: GraphicsLayer,
) {
    internal var sourceCoordinates: LayoutCoordinates? = null

    /**
     * Average relative luminance (0..1) of the backdrop inside [region] (source coordinates).
     * Renders the region into a 12x4 px layer and averages it, so it costs one tiny GPU readback.
     * Returns null when the platform cannot read the layer back (very old devices).
     */
    internal suspend fun sampleLuminance(
        probe: GraphicsLayer,
        region: Rect,
        density: Density,
    ): Float? {
        if (region.width <= 1f || region.height <= 1f) return null
        val w = 12
        val h = 4
        return runCatching {
            probe.record(density, LayoutDirection.Ltr, IntSize(w, h)) {
                scale(
                    w / region.width,
                    h / region.height,
                    pivot = androidx.compose.ui.geometry.Offset.Zero,
                ) {
                    translate(-region.left, -region.top) { drawLayer(layer) }
                }
            }
            val pixels = probe.toImageBitmap().toPixelMap()
            var sum = 0f
            for (y in 0 until pixels.height) {
                for (x in 0 until pixels.width) {
                    val c = pixels[x, y]
                    sum += 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
                }
            }
            sum / (pixels.width * pixels.height)
        }.getOrNull()
    }

    private fun lin(c: Float): Float =
        if (c <=
            0.04045f
        ) {
            c / 12.92f
        } else {
            ((c + 0.055f) / 1.055f).pow(2.4f)
        }
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/**
 * Records this subtree as the glass backdrop and draws it normally.
 * Uses the DrawScope `GraphicsLayer.record(size)` extension so `drawContent()` is retargeted into
 * the layer correctly (GlassRenderingTest guards this).
 */
fun Modifier.glassBackdropSource(backdrop: GlassBackdrop): Modifier =
    this
        .onGloballyPositioned { backdrop.sourceCoordinates = it }
        .drawWithContent {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w > 0 && h > 0) {
                backdrop.layer.record(size = IntSize(w, h)) {
                    this@drawWithContent.drawContent()
                }
                drawLayer(backdrop.layer)
            } else {
                drawContent()
            }
        }

package com.kirana.fefoguard.ui.glass

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * iOS 26 "scroll edge effect": content sliding under the status bar / tab bar dissolves into a
 * soft blur instead of being cut by a hard line. [strength] is 0..1 (read in draw phase).
 */
@Composable
fun Modifier.glassScrollEdge(
    top: Boolean,
    canvas: Color,
    strength: () -> Float,
    blur: Dp = 10.dp,
    backdrop: GlassBackdrop? = LocalGlassBackdrop.current,
): Modifier {
    val layer = rememberGraphicsLayer()
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Same rule as the glass itself: no backdrop blur on low-RAM devices, old Android or in battery saver.
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && rememberGlassTier() != GlassTier.Fallback
    return this
        .onGloballyPositioned { holder[0] = it }
        .drawWithContent {
            val a = strength().coerceIn(0f, 1f)
            if (a <= 0.01f) return@drawWithContent
            val src = backdrop?.sourceCoordinates
            val me = holder[0]
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (canBlur && backdrop != null && src != null && me != null && src.isAttached &&
                me.isAttached &&
                w > 0 &&
                h > 0
            ) {
                val rel = me.positionInRoot() - src.positionInRoot()
                val b = blur.toPx()
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.renderEffect =
                    RenderEffect
                        .createBlurEffect(b, b, Shader.TileMode.CLAMP)
                        .asComposeRenderEffect()
                layer.alpha = a
                layer.record(size = IntSize(w, h)) {
                    translate(left = -rel.x, top = -rel.y) { drawLayer(backdrop.layer) }
                    val mask =
                        if (top) {
                            listOf(Color.Black, Color.Black, Color.Transparent)
                        } else {
                            listOf(Color.Transparent, Color.Black, Color.Black)
                        }
                    drawRect(
                        Brush.verticalGradient(mask, startY = 0f, endY = size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                drawLayer(layer)
            }
            // legibility veil in the canvas colour
            val veil =
                listOf(
                    canvas.copy(alpha = 0.62f * a),
                    canvas.copy(alpha = 0.28f * a),
                    Color.Transparent,
                )
            drawRect(
                Brush.verticalGradient(
                    if (top) veil else veil.reversed(),
                    startY = 0f,
                    endY = size.height,
                ),
            )
        }
}

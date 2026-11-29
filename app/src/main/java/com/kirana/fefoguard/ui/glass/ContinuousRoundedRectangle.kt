package com.kirana.fefoguard.ui.glass

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Apple-style continuous corner ("squircle").
 *
 * Unlike a circular fillet, the curvature eases in over [smoothing] * radius along each edge
 * (same construction as Figma's corner smoothing, which matches iOS continuous corners).
 * When the radius reaches half the shorter side the shape degrades to a true capsule/circle.
 */
@Immutable
class ContinuousRoundedRectangle private constructor(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
    val smoothing: Float,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    constructor(cornerRadius: Dp, smoothing: Float = 0.6f) : this(
        CornerSize(cornerRadius),
        CornerSize(cornerRadius),
        CornerSize(cornerRadius),
        CornerSize(cornerRadius),
        smoothing,
    )

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val ltr = layoutDirection == LayoutDirection.Ltr
        return Outline.Generic(
            squirclePath(
                size.width,
                size.height,
                if (ltr) topStart else topEnd,
                smoothing,
                if (ltr) topEnd else topStart,
                if (ltr) bottomEnd else bottomStart,
                if (ltr) bottomStart else bottomEnd,
            ),
        )
    }

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ) = ContinuousRoundedRectangle(topStart, topEnd, bottomEnd, bottomStart, smoothing)

    override fun equals(other: Any?): Boolean =
        other is ContinuousRoundedRectangle &&
            topStart == other.topStart && topEnd == other.topEnd && bottomEnd == other.bottomEnd &&
            bottomStart == other.bottomStart && smoothing == other.smoothing

    override fun hashCode(): Int = listOf(topStart, topEnd, bottomEnd, bottomStart, smoothing).hashCode()
}

val IosCapsuleShape = CircleShape

private fun rad(deg: Float): Float = deg * (PI.toFloat() / 180f)

internal fun squirclePath(
    width: Float,
    height: Float,
    radius: Float,
    smoothing: Float,
    topRight: Float = radius,
    bottomRight: Float = radius,
    bottomLeft: Float = radius,
): Path {
    val path = Path()
    if (width <= 0f || height <= 0f) return path
    val budget = min(width, height) / 2f
    if (radius == topRight && radius == bottomRight && radius == bottomLeft) {
        val r = radius.coerceIn(0f, budget)
        if (r < 0.5f) {
            path.addRect(Rect(0f, 0f, width, height))
            return path
        }
        val s = min(smoothing.coerceIn(0f, 1f), budget / r - 1f).coerceAtLeast(0f)
        if (s <= 0.001f) {
            path.addRoundRect(RoundRect(Rect(0f, 0f, width, height), CornerRadius(r, r)))
            return path
        }
    }

    fun reach(radius: Float): Float {
        val r = radius.coerceIn(0f, budget)
        return min((1f + smoothing.coerceIn(0f, 1f)) * r, budget)
    }

    fun corner(
        corner: Offset,
        dir: Offset,
        norm: Offset,
        radius: Float,
    ) {
        val r = radius.coerceIn(0f, budget)
        if (r < 0.5f) {
            path.lineTo(corner.x, corner.y)
            return
        }
        val s = min(smoothing.coerceIn(0f, 1f), budget / r - 1f).coerceAtLeast(0f)
        val p = reach(radius)
        val arcMeasure = 90f * (1f - s)
        val l = sin(rad(arcMeasure / 2f)) * r * sqrt(2f)
        val alpha = (90f - arcMeasure) / 2f
        val p3p4 = r * tan(rad(alpha / 2f))
        val beta = 45f * s
        val c = p3p4 * cos(rad(beta))
        val d = c * tan(rad(beta))
        val b = (p - l - c - d) / 3f
        val a = 2f * b
        val k = (4f / 3f) * tan(rad(arcMeasure) / 4f) * r
        val h0 = rad(beta)
        val h1 = rad(beta + arcMeasure)
        val p0 = corner - dir * p

        fun pt(
            x: Float,
            y: Float,
        ): Offset = p0 + dir * x + norm * y
        path.lineTo(p0.x, p0.y)
        val e1x = a + b + c
        val e1y = d
        val c1 = pt(a, 0f)
        val c2 = pt(a + b, 0f)
        val e1 = pt(e1x, e1y)
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, e1.x, e1.y)
        val e2x = e1x + l
        val e2y = e1y + l
        val a1 = pt(e1x + k * cos(h0), e1y + k * sin(h0))
        val a2 = pt(e2x - k * cos(h1), e2y - k * sin(h1))
        val e2 = pt(e2x, e2y)
        path.cubicTo(a1.x, a1.y, a2.x, a2.y, e2.x, e2.y)
        val f1 = pt(e2x + d, e2y + c)
        val f2 = pt(e2x + d, e2y + b + c)
        val e3 = pt(e2x + d, e2y + a + b + c)
        path.cubicTo(f1.x, f1.y, f2.x, f2.y, e3.x, e3.y)
    }

    path.moveTo(reach(radius), 0f)
    corner(Offset(width, 0f), Offset(1f, 0f), Offset(0f, 1f), topRight) // top right
    corner(Offset(width, height), Offset(0f, 1f), Offset(-1f, 0f), bottomRight) // bottom right
    corner(Offset(0f, height), Offset(-1f, 0f), Offset(0f, -1f), bottomLeft) // bottom left
    corner(Offset(0f, 0f), Offset(0f, -1f), Offset(1f, 0f), radius) // top left
    path.close()
    return path
}

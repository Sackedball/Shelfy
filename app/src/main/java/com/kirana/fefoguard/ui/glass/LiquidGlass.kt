package com.kirana.fefoguard.ui.glass

import android.app.ActivityManager
import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ================================================================================================
// Tiers
// ================================================================================================

/**
 * What the device can render. Chosen once per composition; tests can force a tier with
 * [LocalGlassTier].
 *
 *  - [Refraction] API 33+: AGSL. Real per-pixel refraction of the backdrop through a lens
 *    profile, chromatic fringing, saturation lift, SDF metaball union, specular rim, touch burst
 *    and contact shadow, all in one shader pass over a blurred backdrop slice.
 *  - [Blur] API 31-32: RenderEffect blur + saturation. Refraction is *approximated* by redrawing
 *    a magnified copy of the backdrop inside a rim band; metaballs are a Path union with curved
 *    bridges; light, burst and inner shadow are drawn with Compose brushes.
 *  - [Fallback] API 26-30 and low-RAM devices: no backdrop sampling. A dense, tinted paper/kohl
 *    surface with the same gradient rim light, inner shadow and contact shadow, so it reads as
 *    an intentional frosted material, not a broken one.
 */
enum class GlassTier { Refraction, Blur, Fallback }

val LocalGlassTier = staticCompositionLocalOf<GlassTier?> { null }

@Composable
fun rememberGlassTier(): GlassTier {
    LocalGlassTier.current?.let { return it }
    val context = LocalContext.current
    return remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = am?.isLowRamDevice ?: false
        when {
            // Battery saver asks apps to do less; the glass is the heaviest thing this app draws.
            lowRam || isPowerSaving(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> GlassTier.Fallback
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> GlassTier.Refraction
            else -> GlassTier.Blur
        }
    }
}

/** True while the phone is in battery saver. Read when a screen is composed, not live. */
internal fun isPowerSaving(context: Context): Boolean = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode ?: false

@Composable
fun isLiquidGlassSupported(): Boolean = rememberGlassTier() != GlassTier.Fallback

// ================================================================================================
// Recipes
// ================================================================================================

/**
 * A recipe for one kind of glass.
 * [lens]: width of the refracting rim band. [refraction]: displacement at the very rim.
 * [rim]/[specular]: rim light. [swell]: growth under the finger (controls only).
 * [merge]: smooth-union radius for clusters (bridges form when blobs are within merge/2).
 */
@Immutable
class GlassStyle(
    val blur: Dp,
    val saturation: Float,
    val lens: Dp,
    val refraction: Dp,
    val dispersion: Float,
    val lightTint: Color,
    val darkTint: Color,
    val rim: Float,
    val shadow: Dp,
    val swell: Float,
    val specular: Float = 1f,
    val merge: Dp = 18.dp,
) {
    companion object {
        /** The dock: tab bar, accessories, Add. Clear enough to read the shop behind it. */
        val Bar =
            GlassStyle(
                8.dp,
                1.7f,
                26.dp,
                20.dp,
                0.12f,
                Color(
                    0x5CFBF9F4,
                ),
                Color(0x8C0B0E0E),
                1.1f,
                18.dp,
                0f,
                merge = 22.dp,
            )

        /** Floating accessory capsules. */
        val Accessory =
            GlassStyle(
                4.dp,
                1.8f,
                22.dp,
                16.dp,
                0.10f,
                Color(
                    0x52FBF9F4,
                ),
                Color(0x660B0E0E),
                1.05f,
                14.dp,
                0.015f,
            )

        /** Round buttons, small capsules. They swell under the finger. */
        val Control =
            GlassStyle(
                3.dp,
                1.6f,
                16.dp,
                12.dp,
                0.08f,
                Color(
                    0x52FBF9F4,
                ),
                Color(0x660B0E0E),
                1.05f,
                10.dp,
                0.07f,
            )

        /** In-content controls: quiet, no swell, no shadow. */
        val Field =
            GlassStyle(
                3.dp,
                1.3f,
                10.dp,
                6.dp,
                0.04f,
                Color(
                    0x4DFFFFFF,
                ),
                Color(0x1AFFFFFF),
                0.8f,
                0.dp,
                0f,
            )

        /** The selection bead: a clearer, more strongly bending drop on top of the bar. */
        val Lens =
            GlassStyle(
                2.dp,
                1.25f,
                20.dp,
                18.dp,
                0.16f,
                Color(
                    0x14FFFFFF,
                ),
                Color(0x22FFFFFF),
                1.45f,
                6.dp,
                0f,
                specular = 1.25f,
            )

        /** Menus launched from the dock. */
        val Menu =
            GlassStyle(
                10.dp,
                1.6f,
                24.dp,
                16.dp,
                0.08f,
                Color(
                    0xA8FBF9F4,
                ),
                Color(0xB30B0E0E),
                1.1f,
                20.dp,
                0f,
            )

        /** Sheets: more blur and denser tint so long text stays legible over anything. */
        val Sheet =
            GlassStyle(
                18.dp,
                1.6f,
                30.dp,
                20.dp,
                0.06f,
                Color(
                    0xC4FBF9F4,
                ),
                Color(0xCC111515),
                1.05f,
                28.dp,
                0f,
            )
    }
}

// ================================================================================================
// Geometry
// ================================================================================================

/** Up to [MAX] rounded rects in the surface's local px. Reused every frame (no allocation). */
class GlassBlobs internal constructor() {
    internal val rect = FloatArray(MAX * 4)
    internal val radius = FloatArray(MAX)
    internal val strength = FloatArray(MAX)

    var count: Int = 0
        private set

    fun clear() {
        count = 0
    }

    fun add(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadius: Float,
        strength: Float = 1f,
    ) {
        if (count >= MAX || right - left <= 0.5f || bottom - top <= 0.5f) return
        val i = count * 4
        rect[i] = left
        rect[i + 1] = top
        rect[i + 2] = right
        rect[i + 3] = bottom
        radius[count] = cornerRadius.coerceAtMost(min(right - left, bottom - top) / 2f)
        this.strength[count] = strength.coerceIn(0f, 1f)
        count++
    }

    fun add(
        r: Rect,
        cornerRadius: Float,
        strength: Float = 1f,
    ) = add(r.left, r.top, r.right, r.bottom, cornerRadius, strength)

    internal fun left(i: Int) = rect[i * 4]

    internal fun top(i: Int) = rect[i * 4 + 1]

    internal fun right(i: Int) = rect[i * 4 + 2]

    internal fun bottom(i: Int) = rect[i * 4 + 3]

    companion object {
        const val MAX = GlassShaders.BLOB_SLOTS
    }
}

/**
 * Describes the shape of a glass surface as blobs, evaluated in the draw phase (so it may read
 * animated state without recomposition). Without a geometry the surface is one rounded rect.
 */
fun interface GlassGeometry {
    fun build(
        out: GlassBlobs,
        size: Size,
        density: Density,
    )
}

// ================================================================================================
// Renderer
// ================================================================================================

private val ZeroFloat: () -> Float = { 0f }
private val OneFloat: () -> Float = { 1f }
private val NoTouch: () -> Offset = { Offset.Unspecified }
private val FlatLight = Color(0xEDF8F6F1)
private val FlatDark = Color(0xEB182020)
private val DefaultLight = Offset(-0.35f, -0.94f)

private class GlassRenderer {
    var coords: LayoutCoordinates? = null
    val blobs = GlassBlobs()
    val outline = Path()
    val scratch = Path()
    val band = Path()
    val inner = Path()

    // Single-blob outline cache: rebuilt only when the size or radius changes.
    var squircle: Path? = null
    var squircleW = -1f
    var squircleH = -1f
    var squircleR = -1f

    var shader: Any? = null
    var shaderBroken = false
    var lastUniforms = FloatArray(UNIFORM_COUNT)
    val uniforms = FloatArray(UNIFORM_COUNT)
    var refractionEffect: androidx.compose.ui.graphics.RenderEffect? = null
    var lastBlurPx = -1f
    var lastSaturation = -1f
    var blurEffect: androidx.compose.ui.graphics.RenderEffect? = null
    var lastShadowBlur = -1f
    var shadowEffect: androidx.compose.ui.graphics.RenderEffect? = null

    companion object {
        const val UNIFORM_COUNT = 64
    }
}

/**
 * Liquid Glass.
 *
 * Draws a refracting glass body behind this node's content. All animated inputs ([press],
 * [touch], [materialize], [state] and [geometry]) are read in the draw phase only.
 *
 * @param radius corner radius when no [geometry] is given (capsules: pass a large value)
 * @param tint accent tint over the body (accent buttons)
 * @param press legacy press amount 0..1 (swell + glow); prefer [state] for bursts
 * @param state live inputs (touch burst, tilt, luminance, materialisation); optional
 * @param geometry blob shape for clusters / morphs; null = one rounded rect filling the bounds
 * @param materialize 0..1 extra condensation factor (sheets/menus); multiplies [state]'s
 * @param clipContent clip this node's content to the glass outline (sheets with scrolling content)
 * @param castShadow draw the soft contact shadow
 * @param adaptive sample the backdrop luminance and adapt tint/specular (needs [state])
 */
@Composable
fun Modifier.liquidGlass(
    radius: Dp = 24.dp,
    style: GlassStyle = GlassStyle.Bar,
    tint: Color = Color.Unspecified,
    isDark: Boolean = isSystemInDarkTheme(),
    press: () -> Float = ZeroFloat,
    touch: () -> Offset = NoTouch,
    backdrop: GlassBackdrop? = LocalGlassBackdrop.current,
    state: LiquidGlassState? = null,
    geometry: GlassGeometry? = null,
    materialize: () -> Float = OneFloat,
    clipContent: Boolean = false,
    castShadow: Boolean = true,
    adaptive: Boolean = false,
): Modifier {
    val tier = rememberGlassTier()
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val glassLayer = rememberGraphicsLayer()
    val shadowLayer = rememberGraphicsLayer()
    val probe = rememberGraphicsLayer()
    val renderer = remember { GlassRenderer() }
    val sampleSource = backdrop ?: state?.backdrop

    if (adaptive && state != null && sampleSource != null && tier != GlassTier.Fallback) {
        LaunchedEffect(state, sampleSource, density) {
            while (isActive) {
                delay(500)
                val src = sampleSource.sourceCoordinates
                val me = renderer.coords
                if (src != null && me != null && src.isAttached && me.isAttached) {
                    val tl = me.positionInRoot() - src.positionInRoot()
                    val region = Rect(tl, Size(me.size.width.toFloat(), me.size.height.toFloat()))
                    sampleSource.sampleLuminance(probe, region, density)?.let {
                        state.publishLuminance(it)
                    }
                }
            }
        }
    }

    return this
        .then(
            if (style.swell != 0f) {
                Modifier.graphicsLayer {
                    val s = 1f + style.swell * press()
                    scaleX = s
                    scaleY = s
                }
            } else {
                Modifier
            },
        ).onGloballyPositioned { renderer.coords = it }
        .drawWithContent {
            val inputs =
                GlassInputs(
                    style = style,
                    isDark = isDark,
                    tint = tint,
                    radiusPx = radius.toPx(),
                    materialize = (materialize() * (state?.materialize ?: 1f)).coerceIn(0f, 1f),
                    pressAmount = press().coerceIn(0f, 1f),
                    legacyTouch = touch(),
                    state = state,
                    castShadow = castShadow,
                    reduced = reduced,
                )
            val blobs = renderer.blobs
            blobs.clear()
            if (geometry !=
                null
            ) {
                geometry.build(blobs, size, this)
            } else {
                blobs.add(0f, 0f, size.width, size.height, inputs.radiusPx)
            }
            if (blobs.count == 0) {
                drawContent()
                return@drawWithContent
            }
            buildOutline(blobs, style.merge.toPx(), renderer)

            val src = sampleSource?.sourceCoordinates
            val me = renderer.coords
            val canSample =
                sampleSource != null && src != null && me != null && src.isAttached && me.isAttached
            var drawn = false
            if (canSample && tier == GlassTier.Refraction && !renderer.shaderBroken &&
                Build.VERSION.SDK_INT >= 33
            ) {
                drawn = drawRefraction(inputs, renderer, glassLayer, sampleSource!!, src!!, me!!)
            }
            if (!drawn && canSample && tier != GlassTier.Fallback && Build.VERSION.SDK_INT >= 31) {
                drawBlurTier(inputs, renderer, glassLayer, shadowLayer, sampleSource!!, src!!, me!!)
                drawn = true
            }
            if (!drawn) drawFallback(inputs, renderer)

            if (clipContent) {
                clipPath(renderer.outline) {
                    this@drawWithContent.drawContent()
                }
            } else {
                drawContent()
            }
        }
}

/** Per-frame inputs, resolved once so the tiers agree. */
private class GlassInputs(
    val style: GlassStyle,
    val isDark: Boolean,
    val tint: Color,
    val radiusPx: Float,
    val materialize: Float,
    val pressAmount: Float,
    val legacyTouch: Offset,
    val state: LiquidGlassState?,
    val castShadow: Boolean,
    val reduced: Boolean,
) {
    /** 0 = dark backdrop, 1 = light backdrop. Measured when available, else the theme. */
    val adapt: Float
        get() {
            val l = state?.luminance ?: -1f
            if (l < 0f) return if (isDark) 0.12f else 0.88f
            return smooth(0.18f, 0.62f, l)
        }

    val bodyTint: Color get() = lerp(style.darkTint, style.lightTint, adapt)

    val light: Offset
        get() {
            val t = if (reduced) Offset.Zero else state?.tilt ?: Offset.Zero
            val x = DefaultLight.x + t.x * 0.9f
            val y = DefaultLight.y + t.y * 0.9f
            val len = sqrt(x * x + y * y).coerceAtLeast(0.001f)
            return Offset(x / len, y / len)
        }

    /** Touch point for light pooling and the burst, plus burst progress (1 = idle). */
    val touchPoint: Offset
        get() =
            state?.touch?.takeIf { it.isSpecified }
                ?: legacyTouch.takeIf { pressAmount > 0.01f && it.isSpecified }
                ?: Offset.Unspecified

    val burst: Float
        get() =
            when {
                state != null && state.touch.isSpecified -> state.burstProgress
                pressAmount > 0.01f -> 1f - pressAmount * 0.85f
                else -> 1f
            }

    val specular: Float get() = style.rim * style.specular * (1.12f - 0.34f * adapt) * materialize

    private fun smooth(
        a: Float,
        b: Float,
        x: Float,
    ): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

// ---- Outline (shared by Blur/Fallback tiers and content clipping) ------------------------------

private fun DrawScope.buildOutline(
    blobs: GlassBlobs,
    mergePx: Float,
    r: GlassRenderer,
) {
    val out = r.outline
    out.reset()
    if (blobs.count == 1) {
        val w = blobs.right(0) - blobs.left(0)
        val h = blobs.bottom(0) - blobs.top(0)
        val radius = blobs.radius[0]
        val sq =
            r.squircle?.takeIf { r.squircleW == w && r.squircleH == h && r.squircleR == radius }
                ?: squirclePath(w, h, radius, 0.6f).also {
                    r.squircle = it
                    r.squircleW = w
                    r.squircleH = h
                    r.squircleR = radius
                }
        out.addPath(sq, Offset(blobs.left(0), blobs.top(0)))
        return
    }
    for (i in 0 until blobs.count) {
        r.scratch.reset()
        r.scratch.addRoundRect(blobRoundRect(blobs, i))
        if (i == 0) out.addPath(r.scratch) else out.op(out, r.scratch, PathOperation.Union)
    }
    // Droplet bridges: curved necks between blobs closer than merge/2 (matches the SDF smooth-min).
    for (i in 0 until blobs.count) {
        for (j in i + 1 until blobs.count) {
            if (bridge(blobs, i, j, mergePx, r.scratch)) out.op(out, r.scratch, PathOperation.Union)
        }
    }
}

private fun blobRoundRect(
    b: GlassBlobs,
    i: Int,
): RoundRect = RoundRect(b.left(i), b.top(i), b.right(i), b.bottom(i), CornerRadius(b.radius[i], b.radius[i]))

/** Builds a pinched neck between blobs [i] and [j] into [out]. Returns false when too far apart. */
private fun bridge(
    b: GlassBlobs,
    i: Int,
    j: Int,
    k: Float,
    out: Path,
): Boolean {
    out.reset()
    val reach = k / 2f
    val ovX = min(b.right(i), b.right(j)) - max(b.left(i), b.left(j))
    val ovY = min(b.bottom(i), b.bottom(j)) - max(b.top(i), b.top(j))
    if (ovX > 1f && ovY < 0f) {
        // stacked vertically
        val upper = if (b.top(i) < b.top(j)) i else j
        val lower = if (upper == i) j else i
        val gap = b.top(lower) - b.bottom(upper)
        if (gap >= reach) return false
        val f = (1f - gap / reach).coerceIn(0f, 1f)
        val cx = (max(b.left(i), b.left(j)) + min(b.right(i), b.right(j))) / 2f
        val hw = min(ovX / 2f, 36f + 24f * f) * (0.28f + 0.5f * f)
        val y0 = b.bottom(upper) - b.radius[upper] * 0.6f
        val y1 = b.top(lower) + b.radius[lower] * 0.6f
        val ym = (y0 + y1) / 2f
        val pinch = hw * (1f - f) * 0.75f
        out.moveTo(cx - hw, y0)
        out.quadraticTo(cx - hw + pinch * 2f, ym, cx - hw, y1)
        out.lineTo(cx + hw, y1)
        out.quadraticTo(cx + hw - pinch * 2f, ym, cx + hw, y0)
        out.close()
        return true
    }
    if (ovY > 1f && ovX < 0f) {
        // side by side
        val leftB = if (b.left(i) < b.left(j)) i else j
        val rightB = if (leftB == i) j else i
        val gap = b.left(rightB) - b.right(leftB)
        if (gap >= reach) return false
        val f = (1f - gap / reach).coerceIn(0f, 1f)
        val cy = (max(b.top(i), b.top(j)) + min(b.bottom(i), b.bottom(j))) / 2f
        val hh = min(ovY / 2f, 36f + 24f * f) * (0.28f + 0.5f * f)
        val x0 = b.right(leftB) - b.radius[leftB] * 0.6f
        val x1 = b.left(rightB) + b.radius[rightB] * 0.6f
        val xm = (x0 + x1) / 2f
        val pinch = hh * (1f - f) * 0.75f
        out.moveTo(x0, cy - hh)
        out.quadraticTo(xm, cy - hh + pinch * 2f, x1, cy - hh)
        out.lineTo(x1, cy + hh)
        out.quadraticTo(xm, cy + hh - pinch * 2f, x0, cy + hh)
        out.close()
        return true
    }
    return false
}

// ---- Tier: Refraction (API 33+) ------------------------------------------------------------------

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawRefraction(
    inputs: GlassInputs,
    r: GlassRenderer,
    layer: GraphicsLayer,
    backdrop: GlassBackdrop,
    src: LayoutCoordinates,
    me: LayoutCoordinates,
): Boolean {
    val wI = size.width.roundToInt()
    val hI = size.height.roundToInt()
    if (wI <= 0 || hI <= 0) return false
    val style = inputs.style
    val m = inputs.materialize
    val blurPx = style.blur.toPx() * m
    val shadowBlur = if (inputs.castShadow) style.shadow.toPx() else 0f
    val shadowY = shadowBlur * 0.35f
    val pad =
        ceil(
            max(max(style.refraction.toPx() + 2f, blurPx * 3f), shadowBlur + shadowY + 2f),
        ).toInt() +
            2

    val scale = 1f + style.swell * inputs.pressAmount
    val rel =
        me.positionInRoot() - src.positionInRoot() +
            Offset((scale - 1f) * size.width / 2f, (scale - 1f) * size.height / 2f)

    layer.clip = true
    layer.record(size = IntSize(wI + pad * 2, hI + pad * 2)) {
        translate(left = pad - rel.x, top = pad - rel.y) { drawLayer(backdrop.layer) }
    }

    // Gather uniforms into a reusable array; only rebuild the effect when something changed.
    val u = r.uniforms
    var n = 0

    fun put(v: Float) {
        u[n++] = v
    }
    val b = r.blobs
    for (i in 0 until GlassShaders.BLOB_SLOTS) {
        if (i < b.count) {
            put(b.left(i))
            put(b.top(i))
            put(b.right(i))
            put(b.bottom(i))
            put(b.radius[i])
            put(b.strength[i] * m)
        } else {
            put(GlassShaders.PARKED)
            put(GlassShaders.PARKED)
            put(GlassShaders.PARKED + 1f)
            put(GlassShaders.PARKED + 1f)
            put(0f)
            put(0f)
        }
    }
    val body = inputs.bodyTint
    val accent = inputs.tint
    val light = inputs.light
    val touchP = inputs.touchPoint
    put(pad.toFloat())
    put(style.merge.toPx())
    put(style.lens.toPx())
    put(style.refraction.toPx())
    put(style.dispersion)
    put(style.saturation)
    put(body.red * body.alpha)
    put(body.green * body.alpha)
    put(body.blue * body.alpha)
    put(body.alpha)
    if (accent.isSpecified) {
        put(accent.red * accent.alpha)
        put(accent.green * accent.alpha)
        put(accent.blue * accent.alpha)
        put(accent.alpha)
    } else {
        put(0f)
        put(0f)
        put(0f)
        put(0f)
    }
    put(light.x)
    put(light.y)
    put(inputs.specular)
    put((1.2f + (1f - m) * 5f) * density)
    if (touchP.isSpecified) {
        put(touchP.x)
        put(touchP.y)
    } else {
        put(-100000f)
        put(-100000f)
    }
    put(inputs.burst)
    put(max(size.width, size.height) * 0.9f)
    put(if (inputs.castShadow) (if (inputs.isDark) 0.42f else 0.16f) * m else 0f)
    put(shadowBlur)
    put(shadowY)
    put(blurPx)

    val changed = r.refractionEffect == null || !u.contentEquals(r.lastUniforms)
    if (changed) {
        val effect =
            try {
                RefractionApi33.build(r, u, blurPx)
            } catch (t: Throwable) {
                r.shaderBroken = true
                return false
            }
        r.refractionEffect = effect
        u.copyInto(r.lastUniforms)
    }
    layer.renderEffect = r.refractionEffect
    translate(left = -pad.toFloat(), top = -pad.toFloat()) { drawLayer(layer) }
    return true
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object RefractionApi33 {
    fun build(
        r: GlassRenderer,
        u: FloatArray,
        blurPx: Float,
    ): androidx.compose.ui.graphics.RenderEffect {
        val sh =
            (r.shader as? RuntimeShader)
                ?: RuntimeShader(GlassShaders.LIQUID_GLASS).also { r.shader = it }
        var i = 0
        val radii = FloatArray(GlassShaders.BLOB_SLOTS)
        val strengths = FloatArray(GlassShaders.BLOB_SLOTS)
        for (slot in 0 until GlassShaders.BLOB_SLOTS) {
            sh.setFloatUniform("uB$slot", u[i], u[i + 1], u[i + 2], u[i + 3])
            radii[slot] = u[i + 4]
            strengths[slot] = u[i + 5]
            i += 6
        }
        sh.setFloatUniform("uRadA", radii[0], radii[1], radii[2], radii[3])
        sh.setFloatUniform("uRadB", radii[4])
        sh.setFloatUniform("uStrA", strengths[0], strengths[1], strengths[2], strengths[3])
        sh.setFloatUniform("uStrB", strengths[4])
        val pad = u[i++]
        sh.setFloatUniform("uOrigin", pad, pad)
        sh.setFloatUniform("uMerge", u[i++])
        sh.setFloatUniform("uLens", u[i++])
        sh.setFloatUniform("uRefract", u[i++])
        sh.setFloatUniform("uDisperse", u[i++])
        sh.setFloatUniform("uSaturation", u[i++])
        sh.setFloatUniform("uTint", u[i], u[i + 1], u[i + 2], u[i + 3])
        i += 4
        sh.setFloatUniform("uAccent", u[i], u[i + 1], u[i + 2], u[i + 3])
        i += 4
        sh.setFloatUniform("uLight", u[i], u[i + 1])
        i += 2
        sh.setFloatUniform("uSpecular", u[i++])
        sh.setFloatUniform("uRimWidth", u[i++])
        sh.setFloatUniform("uTouch", u[i], u[i + 1])
        i += 2
        sh.setFloatUniform("uBurst", u[i++])
        sh.setFloatUniform("uBurstRadius", u[i++])
        sh.setFloatUniform("uShadow", u[i++])
        sh.setFloatUniform("uShadowBlur", u[i++])
        sh.setFloatUniform("uShadowY", u[i++])
        // Uniform values are captured when the effect is created, hence a fresh effect per change.
        val shaderFx = RenderEffect.createRuntimeShaderEffect(sh, "content")
        val fx =
            if (blurPx > 0.5f) {
                RenderEffect.createChainEffect(
                    shaderFx,
                    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
                )
            } else {
                shaderFx
            }
        return fx.asComposeRenderEffect()
    }
}

// ---- Tier: Blur (API 31-32) ------------------------------------------------------------------------

@RequiresApi(Build.VERSION_CODES.S)
private fun DrawScope.drawBlurTier(
    inputs: GlassInputs,
    r: GlassRenderer,
    layer: GraphicsLayer,
    shadowLayer: GraphicsLayer,
    backdrop: GlassBackdrop,
    src: LayoutCoordinates,
    me: LayoutCoordinates,
) {
    val wI = size.width.roundToInt()
    val hI = size.height.roundToInt()
    if (wI <= 0 || hI <= 0) return
    val style = inputs.style
    val m = inputs.materialize
    val blurPx = style.blur.toPx() * m
    val pad = ceil(max(blurPx * 3f, style.shadow.toPx() * 1.5f)).toInt() + 2

    // Soft contact shadow: the outline, blurred on its own layer.
    if (inputs.castShadow && style.shadow.value > 0f && m > 0.01f) {
        val sb = style.shadow.toPx() * 0.6f
        if (sb != r.lastShadowBlur) {
            r.shadowEffect =
                RenderEffect.createBlurEffect(sb, sb, Shader.TileMode.DECAL).asComposeRenderEffect()
            r.lastShadowBlur = sb
        }
        shadowLayer.renderEffect = r.shadowEffect
        shadowLayer.record(size = IntSize(wI + pad * 2, hI + pad * 2)) {
            translate(pad.toFloat(), pad + style.shadow.toPx() * 0.3f) {
                drawPath(
                    r.outline,
                    Color.Black.copy(
                        alpha =
                            (if (inputs.isDark) 0.40f else 0.15f) * m,
                    ),
                )
            }
        }
        translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(shadowLayer) }
    }

    val scale = 1f + style.swell * inputs.pressAmount
    val rel =
        me.positionInRoot() - src.positionInRoot() +
            Offset((scale - 1f) * size.width / 2f, (scale - 1f) * size.height / 2f)
    layer.clip = true
    layer.record(size = IntSize(wI + pad * 2, hI + pad * 2)) {
        translate(left = pad - rel.x, top = pad - rel.y) { drawLayer(backdrop.layer) }
    }
    if (blurPx != r.lastBlurPx || style.saturation != r.lastSaturation) {
        val cm = ColorMatrix().apply { setSaturation(1f + (style.saturation - 1f) * m) }
        val sat = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
        val chained =
            if (blurPx > 0.5f) {
                RenderEffect.createChainEffect(
                    sat,
                    RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP),
                )
            } else {
                sat
            }
        r.blurEffect = chained.asComposeRenderEffect()
        r.lastBlurPx = blurPx
        r.lastSaturation = style.saturation
    }
    layer.renderEffect = r.blurEffect

    clipPath(r.outline) {
        translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }

        // Faux refraction: a magnified copy of the backdrop shows only in a band along the rim, so
        // edges appear to bend the world outward while the middle stays true.
        val lensPx = style.lens.toPx()
        val b = r.blobs
        if (m > 0.05f && style.refraction.value > 0f) {
            for (i in 0 until b.count) {
                val w = b.right(i) - b.left(i)
                val h = b.bottom(i) - b.top(i)
                val half = min(w, h) / 2f
                if (half < 4f) continue
                val inset = min(lensPx, half * 0.9f)
                r.band.reset()
                r.band.addRoundRect(blobRoundRect(b, i))
                r.inner.reset()
                r.inner.addRoundRect(
                    RoundRect(
                        b.left(i) + inset,
                        b.top(i) + inset,
                        b.right(i) - inset,
                        b.bottom(i) - inset,
                        CornerRadius(max(0f, b.radius[i] - inset), max(0f, b.radius[i] - inset)),
                    ),
                )
                r.band.op(r.band, r.inner, PathOperation.Difference)
                val mag = 1f + 0.35f * style.refraction.toPx() * m * b.strength[i] / half
                val c = Offset((b.left(i) + b.right(i)) / 2f, (b.top(i) + b.bottom(i)) / 2f)
                clipPath(r.band) {
                    scale(mag, mag, pivot = c) {
                        translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }
                    }
                }
            }
        }
        drawBody(inputs, r)
    }
    drawRimLight(inputs, r)
}

// ---- Tier: Fallback (API 26-30, low RAM, or no backdrop) -------------------------------------------

private fun DrawScope.drawFallback(
    inputs: GlassInputs,
    r: GlassRenderer,
) {
    val m = inputs.materialize
    if (inputs.castShadow && inputs.style.shadow.value > 0f && m > 0.01f) {
        // Three stacked offsets approximate a soft shadow without RenderEffect.
        val base = if (inputs.isDark) 0.26f else 0.07f
        for (k in 1..3) {
            translate(0f, k * 1.6f * density) {
                drawPath(r.outline, Color.Black.copy(alpha = base * m / k))
            }
        }
    }
    clipPath(r.outline) {
        val flat = if (inputs.isDark) FlatDark else FlatLight
        drawRect(flat.copy(alpha = flat.alpha * m))
        drawBody(inputs, r)
    }
    drawRimLight(inputs, r)
}

// ---- Shared Compose-drawn material (Blur + Fallback tiers) ----------------------------------------

private fun DrawScope.drawBody(
    inputs: GlassInputs,
    r: GlassRenderer,
) {
    val m = inputs.materialize
    val body = inputs.bodyTint
    drawRect(body.copy(alpha = body.alpha * m))
    if (inputs.tint.isSpecified) drawRect(inputs.tint.copy(alpha = inputs.tint.alpha * m))

    // Inner shadow on the side away from the light: depth without a border.
    val l = inputs.light
    val c = center
    val reach = max(size.width, size.height) / 2f
    drawPath(
        r.outline,
        Brush.linearGradient(
            0f to Color.Transparent,
            0.7f to Color.Transparent,
            1f to Color.Black.copy(alpha = (if (inputs.isDark) 0.22f else 0.08f) * m),
            start = c + l * reach,
            end = c - l * reach,
        ),
        style = Stroke(width = 10.dp.toPx()),
    )

    // Burst from the touch point.
    val t = inputs.touchPoint
    val burst = inputs.burst
    if (t.isSpecified && burst < 0.999f) {
        val fade = (1f - burst) * (1f - burst)
        val maxR = max(size.width, size.height) * 0.9f
        val ringR = (burst * maxR).coerceAtLeast(1f)
        val glowR = (36.dp.toPx() + 140f * density * burst).coerceAtLeast(1f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.32f * fade * m), Color.Transparent),
                center = t,
                radius = glowR,
            ),
            radius = glowR,
            center = t,
        )
        val w = 22.dp.toPx()
        val total = ringR + w
        val inner = ((ringR - w) / total).coerceIn(0f, 0.999f)
        drawCircle(
            Brush.radialGradient(
                inner to Color.Transparent,
                (ringR / total).coerceIn(inner, 0.9995f) to
                    Color.White.copy(alpha = 0.26f * fade * m),
                1f to Color.Transparent,
                center = t,
                radius = total,
            ),
            radius = total,
            center = t,
        )
    }
}

private fun DrawScope.drawRimLight(
    inputs: GlassInputs,
    r: GlassRenderer,
) {
    val m = inputs.materialize
    if (m <= 0.01f) return
    val k = inputs.specular
    val dark = inputs.isDark
    val l = inputs.light
    val c = center
    val reach = max(size.width, size.height) / 2f

    // Separation edge against bright content.
    drawPath(
        r.outline,
        Color.Black.copy(alpha = (if (dark) 0.45f else 0.07f) * m),
        style = Stroke(width = 1.4.dp.toPx()),
    )
    // Wide soft bevel lit from the light direction.
    drawPath(
        r.outline,
        Brush.linearGradient(
            0f to Color.White.copy(alpha = ((if (dark) 0.22f else 0.42f) * k).coerceIn(0f, 1f)),
            0.5f to Color.Transparent,
            1f to Color.White.copy(alpha = ((if (dark) 0.10f else 0.20f) * k).coerceIn(0f, 1f)),
            start = c + l * reach,
            end = c - l * reach,
        ),
        style = Stroke(width = 4.dp.toPx()),
    )
    // Crisp specular line.
    drawPath(
        r.outline,
        Brush.linearGradient(
            0f to Color.White.copy(alpha = ((if (dark) 0.78f else 0.92f) * k).coerceIn(0f, 1f)),
            0.55f to Color.White.copy(alpha = ((if (dark) 0.08f else 0.14f) * k).coerceIn(0f, 1f)),
            1f to Color.White.copy(alpha = ((if (dark) 0.34f else 0.55f) * k).coerceIn(0f, 1f)),
            start = c + l * reach,
            end = c - l * reach,
        ),
        style = Stroke(width = (0.9f + (1f - m) * 2.5f).dp.toPx()),
    )
    // Light pooling where the finger is.
    val t = inputs.touchPoint
    if (t.isSpecified) {
        val pool = 70.dp.toPx()
        drawPath(
            r.outline,
            Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = (0.85f * k * (1f - inputs.burst)).coerceIn(0f, 1f)),
                    Color.Transparent,
                ),
                center = t,
                radius = pool,
            ),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

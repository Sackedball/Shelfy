@file:Suppress("ktlint:standard:property-naming")

package com.kirana.fefoguard.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.glass.GlassGeometry
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.LiquidGlassState
import com.kirana.fefoguard.ui.glass.TiltEffect
import com.kirana.fefoguard.ui.glass.glassScrollEdge
import com.kirana.fefoguard.ui.glass.liquidGlass
import com.kirana.fefoguard.ui.glass.onGlassColor
import com.kirana.fefoguard.ui.glass.rememberLiquidGlassState
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Motion
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Palette
import com.kirana.fefoguard.ui.util.Rupees
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A quick action offered by the dock's Add button. */
@Immutable
data class DockAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

object GlassDockTags {
    const val Dock = "glass_dock"
    const val Add = "glass_dock_add"
    const val Menu = "glass_dock_menu"
    const val Accessory = "glass_dock_accessory"
}

private enum class AccessoryKind { None, Promo, Cart }

/** Pixel metrics of the dock (resolved once per density). */
private class DockMetrics(
    val margin: Float,
    val gap: Float,
    val hGap: Float,
    val barH: Float,
    val accH: Float,
    val addS: Float,
    val compactW: Float,
    val menuW: Float,
    val menuItemH: Float,
    val menuPad: Float,
    val maxAccW: Float,
)

/** Current rects of the dock's three blobs (dock-local px). Written by [computeDock]. */
private class DockFrame {
    val bar = FloatArray(4)
    val acc = FloatArray(4)
    val add = FloatArray(4)
    var accStrength = 0f
    var addStrength = 1f
}

/**
 * The single source of truth for where every piece of the dock is. Layout places content with it
 * and the glass draws blobs with it, in the same frame, so content and glass can never drift.
 *
 * Collapse choreography (p = chrome.collapse):
 *   labels fade (0-.35) -> side tabs fade (.05-.45) -> accessories sink into the bar's row
 *   (.15-.75) while the bar is still wide, so they *touch it and coalesce* -> the bar contracts
 *   (.30-1) and they pinch off again, ending inline beside the compact pill.
 * Add -> menu: the Add droplet grows into the menu panel, which rests 4dp above the bar so the
 * smooth union bridges them into one piece of glass while open.
 */
private fun computeDock(
    w: Float,
    h: Float,
    p: Float,
    accVis: Float,
    accW: Float,
    menuP: Float,
    squash: Float,
    m: DockMetrics,
    menuH: Float,
    out: DockFrame,
) {
    val pDrop = CollapsePhases.drop(p)
    val pBar = CollapsePhases.bar(p)
    val barTop = h - m.barH
    val cy = h - m.barH / 2f

    // Bar (with gel squash about its centre).
    var bl = m.margin
    var br = lerp(w - m.margin, m.margin + m.compactW, pBar)
    var bt = barTop
    var bb = h
    if (squash != 0f) {
        val cx = (bl + br) / 2f
        val hw = (br - bl) / 2f * (1f + 0.018f * squash)
        val hh = m.barH / 2f * (1f - 0.05f * squash)
        bl = cx - hw
        br = cx + hw
        bt = cy - hh
        bb = cy + hh
    }
    out.bar[0] = bl
    out.bar[1] = bt
    out.bar[2] = br
    out.bar[3] = bb

    // Add: above the bar's right end when expanded, inline at the right when compact.
    val addR = w - m.margin
    val addL = addR - m.addS
    val addTopExpanded = barTop - m.gap - m.addS
    val addTop = lerp(addTopExpanded, cy - m.addS / 2f, pDrop)
    // Menu morph (only from the expanded layout).
    val panelB = barTop - 4f
    val panelT = panelB - menuH
    val panelL = addR - m.menuW
    val e = menuP.coerceIn(0f, 1.2f)
    out.add[0] = lerp(addL, panelL, e)
    out.add[1] = lerp(addTop, panelT, e)
    out.add[2] = addR
    out.add[3] = lerp(addTop + m.addS, panelB, e)
    // A condensing panel: its glass sharpens as it reaches full size.
    out.addStrength = (1f - 0.9f * e * (1f - e)).coerceIn(0.4f, 1f)

    // Accessory: buds off the Add droplet leftwards; inline between pill and Add when compact.
    val accR = addL - m.hGap
    val availableCompact = accR - (m.margin + m.compactW + m.hGap)
    val width = lerp(accW, min(accW, availableCompact), pBar) * accVis
    val accTop = lerp(addTopExpanded + (m.addS - m.accH) / 2f, cy - m.accH / 2f, pDrop)
    out.acc[0] = accR - width
    out.acc[1] = accTop
    out.acc[2] = accR
    out.acc[3] = accTop + m.accH
    out.accStrength = accVis
}

/**
 * The floating dock: tab bar, contextual accessory (open bill or Home's top promo) and the Add
 * button, rendered as ONE coalescing glass cluster (see [computeDock] for the choreography).
 */
@Composable
fun BoxScope.GlassDock(
    chrome: ChromeState,
    items: List<ConvxNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    cartCount: Int,
    cartTotal: Double,
    currency: String,
    onOpenCart: () -> Unit,
    actions: List<DockAction>,
    canvas: Color,
    navBottom: Dp,
    isDark: Boolean = isSystemInDarkTheme(),
    accessoryHidden: Boolean = false,
) {
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val glass = rememberLiquidGlassState()
    TiltEffect(glass)
    SideEffect { chrome.collapseEnabled = !reduced }

    val metrics =
        remember(density) {
            with(density) {
                DockMetrics(
                    margin = 16.dp.toPx(),
                    gap = 10.dp.toPx(),
                    hGap = 10.dp.toPx(),
                    barH = 64.dp.toPx(),
                    accH = 52.dp.toPx(),
                    addS = 52.dp.toPx(),
                    compactW = 72.dp.toPx(),
                    menuW = 236.dp.toPx(),
                    menuItemH = 52.dp.toPx(),
                    menuPad = 6.dp.toPx(),
                    maxAccW = 248.dp.toPx(),
                )
            }
        }
    val frame = remember { DockFrame() }
    val accWidth = remember { FloatArray(1) }

    // ---- Accessory presence -------------------------------------------------------------------
    val promo = chrome.promo
    // While a sheet is open the capsule has *become* the sheet, so the slot empties (it buds
    // back out of the Add droplet when the sheet condenses back into it).
    val kind =
        when {
            accessoryHidden -> AccessoryKind.None
            cartCount > 0 -> AccessoryKind.Cart
            promo != null -> AccessoryKind.Promo
            else -> AccessoryKind.None
        }
    var shownKind by remember { mutableStateOf(kind) }
    if (kind != AccessoryKind.None) shownKind = kind
    val accVis = remember { Animatable(if (kind == AccessoryKind.None) 0f else 1f) }
    LaunchedEffect(kind, reduced) {
        val target = if (kind == AccessoryKind.None) 0f else 1f
        accVis.animateTo(target, if (reduced) tween(Durations.Short) else Springs.Liquid.spec())
        if (target == 0f) shownKind = AccessoryKind.None
    }

    // ---- Add menu -----------------------------------------------------------------------------
    var menuOpen by remember { mutableStateOf(false) }
    val menuP = remember { Animatable(0f) }
    val menuH = metrics.menuPad * 2f + metrics.menuItemH * actions.size + metrics.addS
    LaunchedEffect(menuOpen, reduced) {
        if (menuOpen) chrome.expand()
        menuP.animateTo(
            if (menuOpen) 1f else 0f,
            if (reduced) tween(Durations.Short) else Springs.Liquid.spec(),
        )
    }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    fun runAction(action: DockAction) {
        menuOpen = false
        action.onClick()
    }

    val squash = remember { Animatable(0f) }
    val onGlass = glass.onGlassColor(isDark)
    val onGlassSecondary = onGlass.copy(alpha = 0.66f)
    val accent = if (onGlass.luminance() < 0.5f) Palette.Peacock else Palette.PeacockBright

    // Scroll-edge fade behind the dock so list rows dissolve instead of being cut.
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(navBottom + 64.dp + 10.dp + 52.dp + 34.dp)
            .glassScrollEdge(top = false, canvas = canvas, strength = { 1f }),
    )

    if (menuOpen) {
        // Tap anywhere outside to close; content beneath stays visible but inert.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { menuOpen = false } },
        )
    }

    BoxWithConstraints(
        Modifier
            .align(Alignment.BottomCenter)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(bottom = navBottom + 8.dp),
    ) {
        val fullBarW = maxWidth - 32.dp
        val geometry =
            remember(metrics, menuH) {
                GlassGeometry { out, size, _ ->
                    computeDock(
                        size.width,
                        size.height,
                        chrome.collapse,
                        accVis.value,
                        accWidth[0],
                        menuP.value,
                        squash.value,
                        metrics,
                        menuH,
                        frame,
                    )
                    out.add(frame.bar[0], frame.bar[1], frame.bar[2], frame.bar[3], metrics.barH / 2f)
                    if (frame.accStrength > 0.01f) {
                        out.add(
                            frame.acc[0],
                            frame.acc[1],
                            frame.acc[2],
                            frame.acc[3],
                            metrics.accH / 2f,
                            frame.accStrength,
                        )
                    }
                    val addW = frame.add[2] - frame.add[0]
                    val addH = frame.add[3] - frame.add[1]
                    val radius =
                        lerp(metrics.addS / 2f, 26f * density.density, menuP.value.coerceIn(0f, 1f))
                    out.add(
                        frame.add[0],
                        frame.add[1],
                        frame.add[2],
                        frame.add[3],
                        min(
                            radius,
                            min(addW, addH) / 2f,
                        ),
                        frame.addStrength,
                    )
                }
            }

        Layout(
            modifier =
                Modifier
                    .testTag(GlassDockTags.Dock)
                    .liquidGlass(
                        style = GlassStyle.Bar,
                        isDark = isDark,
                        state = glass,
                        geometry = geometry,
                        adaptive = true,
                    ),
            content = {
                // 0: tab bar content
                GlassTabBar(
                    items = items,
                    selectedIndex = selectedIndex,
                    onItemSelected = { index ->
                        haptics.tick()
                        onSelect(index)
                    },
                    fullWidth = fullBarW,
                    minimize = { chrome.collapse },
                    onExpand = { chrome.expand() },
                    compactWidth = 72.dp,
                    isDark = isDark,
                    contentColor = onGlass,
                    secondaryColor = onGlassSecondary,
                    accent = accent,
                    onPress = { local ->
                        haptics.press()
                        val at = Offset(frame.bar[0] + local.x, frame.bar[1] + local.y)
                        scope.launch { glass.pressAt(at, reduced) }
                        if (!reduced) scope.launch { squash.animateTo(1f, Springs.Snappy.spec()) }
                    },
                    onRelease = {
                        // The burst keeps travelling after the finger lifts; only the squash releases.
                        scope.launch {
                            squash.animateTo(0f, Motion.spring(Springs.Bouncy, reduced))
                        }
                    },
                )
                // 1: accessory
                Box(
                    Modifier
                        .testTag(GlassDockTags.Accessory)
                        .graphicsLayer {
                            alpha = smoothStep(0.35f, 1f, accVis.value)
                            transformOrigin = TransformOrigin(1f, 0.5f)
                        }.gelPress(glass, frame.acc, reduced, scope),
                ) {
                    AnimatedContent(
                        targetState = shownKind,
                        transitionSpec = {
                            (
                                fadeIn(
                                    Motion.fade(
                                        Durations.Short,
                                        com.kirana.fefoguard.ui.motion.Easings.Standard,
                                        reduced,
                                    ),
                                ) +
                                    scaleIn(initialScale = 0.92f)
                            ) togetherWith
                                (fadeOut(tween(Durations.Micro)) + scaleOut(targetScale = 0.96f))
                        },
                        label = "dockAccessory",
                    ) { k ->
                        when (k) {
                            AccessoryKind.Cart ->
                                CartCapsule(
                                    count = cartCount,
                                    total = cartTotal,
                                    currency = currency,
                                    onClick = onOpenCart,
                                    textColor = onGlass,
                                    secondary = onGlassSecondary,
                                    accent = accent,
                                    modifier =
                                        Modifier.onGloballyPositioned {
                                            chrome.accessoryCoordinates =
                                                it
                                        },
                                )
                            AccessoryKind.Promo ->
                                PromoChip(
                                    request = promo,
                                    textColor = onGlass,
                                    accent = accent,
                                )
                            AccessoryKind.None -> Spacer(Modifier.size(1.dp))
                        }
                    }
                }
                // 2: Add button / menu
                AddDroplet(
                    actions = actions,
                    menuOpen = menuOpen,
                    menuProgress = { menuP.value },
                    onToggle = {
                        haptics.press()
                        menuOpen = !menuOpen
                    },
                    onAction = { runAction(it) },
                    textColor = onGlass,
                    accent = accent,
                    modifier = Modifier.gelPress(glass, frame.add, reduced, scope),
                )
            },
        ) { measurables, constraints ->
            val w = constraints.maxWidth.toFloat()
            val baseH = metrics.barH + metrics.gap + metrics.addS
            val h = baseH + max(0f, menuH - metrics.addS + 4f) * menuP.value.coerceIn(0f, 1f)

            // Accessory natural width (capped), measured before computing the frame.
            val accMeasurable = measurables[1]
            val natural = accMeasurable.maxIntrinsicWidth(metrics.accH.roundToInt()).toFloat()
            accWidth[0] = natural.coerceIn(metrics.accH, metrics.maxAccW)

            computeDock(w, h, chrome.collapse, accVis.value, accWidth[0], menuP.value, squash.value, metrics, menuH, frame)

            val bar =
                measurables[0].measure(
                    Constraints.fixed(
                        (frame.bar[2] - frame.bar[0]).roundToInt().coerceAtLeast(1),
                        (frame.bar[3] - frame.bar[1]).roundToInt().coerceAtLeast(1),
                    ),
                )
            val accW = max(frame.acc[2] - frame.acc[0], 1f)
            val acc =
                accMeasurable.measure(
                    Constraints.fixed(accW.roundToInt(), metrics.accH.roundToInt()),
                )
            val add =
                measurables[2].measure(
                    Constraints.fixed(
                        (frame.add[2] - frame.add[0]).roundToInt().coerceAtLeast(1),
                        (frame.add[3] - frame.add[1]).roundToInt().coerceAtLeast(1),
                    ),
                )
            layout(constraints.maxWidth, h.roundToInt()) {
                bar.place(frame.bar[0].roundToInt(), frame.bar[1].roundToInt())
                acc.place(frame.acc[0].roundToInt(), frame.acc[1].roundToInt())
                add.place(frame.add[0].roundToInt(), frame.add[1].roundToInt())
            }
        }
    }
}

/** Observes touch-downs on a dock element (without consuming) and fires the glass burst there. */
private fun Modifier.gelPress(
    glass: LiquidGlassState,
    rect: FloatArray,
    reduced: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
): Modifier =
    pointerInput(glass, reduced) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val at = Offset(rect[0] + down.position.x, rect[1] + down.position.y)
            scope.launch { glass.pressAt(at, reduced) }
        }
    }

@Composable
private fun CartCapsule(
    count: Int,
    total: Double,
    currency: String,
    onClick: () -> Unit,
    textColor: Color,
    secondary: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.cart_checkout)
    val itemsText = pluralStringResource(R.plurals.bill_items, count, count)
    Row(
        modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ).padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            RollingNumber(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (accent.luminance() > 0.4f) Palette.OnPeacockDark else Color.White,
            )
        }
        Column(Modifier.weight(1f, fill = false)) {
            RollingNumber(
                text = Rupees.format(total, currency),
                style = Kirana.type.amount,
                color = textColor,
            )
            Text(
                text = itemsText,
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            KiranaIcons.ChevronUp,
            contentDescription = null,
            tint = secondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PromoChip(
    request: DockPromoRequest?,
    textColor: Color,
    accent: Color,
) {
    if (request == null) {
        Spacer(Modifier.size(1.dp))
        return
    }
    Row(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = request.onApply,
            )
            // One spoken action ("−15%, Amul Taaza"), not loose text that duplicates list rows.
            .clearAndSetSemantics {
                contentDescription = request.label + ", " + request.detail
                role = Role.Button
                onClick {
                    request.onApply()
                    true
                }
            }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            KiranaIcons.Tag,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = request.label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
        Text(
            text = request.detail,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}

/**
 * The Add droplet. Closed: a "+" that tilts into "x" as the menu condenses. Open: the same glass
 * has grown into a panel whose rows appear in a quick stagger once the shape has mostly formed.
 */
@Composable
private fun AddDroplet(
    actions: List<DockAction>,
    menuOpen: Boolean,
    menuProgress: () -> Float,
    onToggle: () -> Unit,
    onAction: (DockAction) -> Unit,
    textColor: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val openLabel = stringResource(R.string.dock_quick_actions)
    val closeLabel = stringResource(R.string.dock_close_quick_actions)
    val expanded = stringResource(R.string.state_expanded)
    val collapsed = stringResource(R.string.state_collapsed)
    Box(modifier.fillMaxSize().clipToBounds()) {
        if (actions.isNotEmpty()) {
            Column(
                Modifier
                    .testTag(GlassDockTags.Menu)
                    .align(Alignment.TopStart)
                    .requiredWidth(236.dp)
                    .padding(6.dp),
            ) {
                actions.forEachIndexed { i, action ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .graphicsLayer {
                                val start = 0.45f + i * 0.08f
                                val t = smoothStep(start, start + 0.35f, menuProgress())
                                alpha = t
                                translationY = (1f - t) * 10.dp.toPx()
                            }.clip(com.kirana.fefoguard.ui.theme.KiranaShapes.Md)
                            .then(
                                if (menuOpen) {
                                    Modifier.clickable(role = Role.Button) {
                                        onAction(action)
                                    }
                                } else {
                                    Modifier
                                },
                            ).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            action.icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .testTag(GlassDockTags.Add)
                .align(Alignment.BottomEnd)
                .size(52.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onToggle,
                ).semantics {
                    contentDescription = if (menuOpen) closeLabel else openLabel
                    stateDescription = if (menuOpen) expanded else collapsed
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KiranaIcons.Plus,
                contentDescription = null,
                tint = textColor,
                modifier =
                    Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = 45f * menuProgress().coerceIn(0f, 1.15f) },
            )
        }
    }
}

/**
 * Compatibility entry point with the previous signature (no quick actions). The shell now calls
 * [GlassDock] directly.
 */
@Composable
fun BoxScope.BottomChrome(
    chrome: ChromeState,
    items: List<ConvxNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    cartCount: Int,
    cartTotal: Double,
    currency: String,
    onOpenCart: () -> Unit,
    canvas: Color,
    navBottom: Dp,
    isDark: Boolean = isSystemInDarkTheme(),
) = GlassDock(
    chrome = chrome,
    items = items,
    selectedIndex = selectedIndex,
    onSelect = onSelect,
    cartCount = cartCount,
    cartTotal = cartTotal,
    currency = currency,
    onOpenCart = onOpenCart,
    actions = emptyList(),
    canvas = canvas,
    navBottom = navBottom,
    isDark = isDark,
)

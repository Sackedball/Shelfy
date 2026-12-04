package com.kirana.fefoguard.ui.inventory

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.domain.engine.BatchAnalysis
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.ui.component.ConvxStatusBadge
import com.kirana.fefoguard.ui.component.EmptyState
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.GlassChip
import com.kirana.fefoguard.ui.component.KiranaSegmented
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.LocalChromeState
import com.kirana.fefoguard.ui.component.ScreenSheet
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SkeletonLedger
import com.kirana.fefoguard.ui.component.tierLabel
import com.kirana.fefoguard.ui.glass.iosRowPress
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.rememberRevealState
import com.kirana.fefoguard.ui.motion.staggeredReveal
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.theme.asSentenceCase
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.unitLabel
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
private fun expiryText(days: Int): String =
    when {
        days >= 1 -> pluralStringResource(R.plurals.expires_in_days, days, days)
        days == 0 -> stringResource(R.string.expired_today)
        else -> pluralStringResource(R.plurals.expired_days_ago, abs(days), abs(days))
    }

/**
 * Inventory: a ledger of lots, soonest expiry first. Search and the status filter stick under the
 * status bar while the list scrolls beneath them; categories scroll away with the content.
 *
 * Rows: a tier rail (scan the colour, then read the words), name, expiry and quantity, and two
 * actions. Swipe a row right to add one unit to the bill (elastic, with a threshold you can feel);
 * expired lots resist the swipe and say why. Tap a row to see every lot of that product in a
 * sheet that condenses out of the row itself.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InventoryScreen(
    viewModel: InventoryViewModel = hiltViewModel(),
    onCheckoutClick: () -> Unit,
    onEdit: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val data = uiState.listData
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val chrome = LocalChromeState.current
    val reduced = LocalReducedMotion.current
    val reveal = rememberRevealState()
    val actionError by viewModel.error.collectAsStateWithLifecycle()
    actionError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            icon = { Icon(KiranaIcons.Alert, contentDescription = null, tint = colors.danger.ink) },
            title = { Text(stringResource(R.string.error_title)) },
            text = {
                Text(
                    com.kirana.fefoguard.ui.util
                        .localizedMessage(message),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError) {
                    Text(stringResource(R.string.close_action))
                }
            },
        )
    }
    val tiers = remember { BatchStatusTier.values().toList() }
    val statusOptions =
        listOf(stringResource(R.string.all_status_short)) + tiers.map { tierLabel(it) }
    val statusIndex = data?.selectedStatus?.let { tiers.indexOf(it) + 1 } ?: 0
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var compact by androidx.compose.runtime.saveable
        .rememberSaveable { mutableStateOf(false) }
    var sheetOrigin by remember { mutableStateOf<Rect?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (data == null) {
            Column(Modifier.fillMaxSize().padding(insets)) {
                ScreenTitle(stringResource(R.string.nav_inventory))
                SkeletonLedger(rows = 7)
            }
        } else {
            val productCount =
                remember(data.batches) {
                    data.batches
                        .map { it.first.product.id }
                        .distinct()
                        .size
                }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        top = statusTop + Space.S3,
                        bottom = insets.calculateBottomPadding(),
                    ),
            ) {
                item(key = "title") {
                    ScreenTitle(
                        text = stringResource(R.string.nav_inventory),
                        eyebrow =
                            if (data.batches.isEmpty()) {
                                null
                            } else {
                                stringResource(
                                    R.string.inv_eyebrow,
                                    data.batches.size,
                                    productCount,
                                ).uppercase()
                            },
                        modifier = Modifier.staggeredReveal(reveal, "title", 0),
                    )
                }

                if (data.expiredLots > 0) {
                    item(key = "expired_banner") {
                        ExpiredBanner(
                            lots = data.expiredLots,
                            costRupees = data.expiredCostRupees,
                            onWriteOff = viewModel::writeOffExpired,
                        )
                    }
                }

                stickyHeader(key = "controls") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.canvas)
                            .padding(top = statusTop)
                            .padding(horizontal = Space.Gutter)
                            .padding(bottom = Space.S3),
                        verticalArrangement = Arrangement.spacedBy(Space.S2 + 2.dp),
                    ) {
                        SearchField(value = data.searchQuery, onChange = {
                            viewModel.onSearchQueryChanged(it)
                        })
                        KiranaSegmented(
                            options = statusOptions,
                            selectedIndex = statusIndex,
                            onSelect = { i ->
                                viewModel.onStatusSelected(
                                    if (i ==
                                        0
                                    ) {
                                        null
                                    } else {
                                        tiers[i - 1]
                                    },
                                )
                            },
                        )
                    }
                }

                item(key = "counter_view") {
                    GlassChip(stringResource(R.string.compact_counter), compact, { compact = !compact }, Modifier.padding(horizontal = Space.Gutter))
                }
                if (data.availableCategories.isNotEmpty()) {
                    item(key = "categories") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Space.Gutter),
                            horizontalArrangement = Arrangement.spacedBy(Space.S2),
                            modifier = Modifier.padding(bottom = Space.S2),
                        ) {
                            item {
                                GlassChip(
                                    label = stringResource(R.string.inv_all_categories),
                                    selected = data.selectedCategory == null,
                                    onClick = { viewModel.onCategorySelected(null) },
                                )
                            }
                            items(data.availableCategories) { category ->
                                GlassChip(
                                    label = category,
                                    selected = data.selectedCategory == category,
                                    onClick = { viewModel.onCategorySelected(category) },
                                )
                            }
                        }
                    }
                }

                if (uiState is InventoryUiState.Empty || data.batches.isEmpty()) {
                    item(key = "empty") {
                        if (uiState is InventoryUiState.Empty) {
                            EmptyState(
                                title = stringResource(R.string.inv_no_inventory),
                                body = stringResource(R.string.inv_empty_body),
                            )
                        } else {
                            EmptyState(
                                title = stringResource(R.string.inv_no_matches),
                                body = stringResource(R.string.inv_no_matches_body),
                                art = { SearchArt() },
                            ) {
                                GlassChip(
                                    label =
                                        stringResource(
                                            R.string.inv_clear_filters,
                                        ).asSentenceCase(),
                                    selected = false,
                                    onClick = { viewModel.clearFilters() },
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(data.batches, key = { _, it -> it.first.batch.id }) { index, item ->
                        // Rows glide to their new places when a filter or sale reorders the list.
                        InventoryRow(
                            item = item,
                            compact = compact,
                            onClick = { origin ->
                                sheetOrigin = origin
                                viewModel.onProductSelected(item.first.product.id)
                            },
                            onSellClick = {
                                viewModel.addToCart(item.first.product, onAdded = onCheckoutClick)
                            },
                            onAddToCartClick = { viewModel.addToCart(item.first.product) },
                            rectInShell = { chrome.rectInShell(it) },
                            modifier =
                                (if (reduced) Modifier else Modifier.animateItem())
                                    .staggeredReveal(
                                        reveal,
                                        item.first.batch.id,
                                        1 + index.coerceAtMost(8),
                                    ),
                        )
                    }
                }
            }
        }
    }

    val lots = data?.selectedProductBatches
    ScreenSheet(visible = lots != null, onDismiss = {
        viewModel.onProductSelected(null)
    }, origin = sheetOrigin) {
        LotsSheetContent(lots.orEmpty()) { barcode ->
            viewModel.onProductSelected(null)
            onEdit(barcode)
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onChange: (String) -> Unit,
) {
    val colors = Kirana.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(KiranaShapes.Md)
            .background(colors.surfaceSunk)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KiranaIcons.Search, null, tint = colors.inkSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(R.string.inv_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                    ) { onChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    KiranaIcons.Close,
                    stringResource(R.string.clear_search),
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** One lot. */
@Composable
private fun InventoryRow(
    item: Pair<BatchWithProduct, BatchAnalysis>,
    compact: Boolean = false,
    onClick: (Rect?) -> Unit,
    onSellClick: () -> Unit,
    onAddToCartClick: () -> Unit,
    rectInShell: (LayoutCoordinates?) -> Rect?,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val tier = item.second.status
    val t = colors.tier(tier)
    val saleable = tier != BatchStatusTier.EXPIRED
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Elastic swipe-to-add.
    val threshold = with(density) { 96.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var raw by remember { mutableStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val addLabel = stringResource(R.string.home_add_cart)

    Column(modifier) {
        Box(Modifier.fillMaxWidth().onGloballyPositioned { coords = it }) {
            // Underlay revealed by the swipe.
            Row(
                Modifier
                    .matchParentSize()
                    .background(if (saleable) colors.accentSoft else colors.danger.soft)
                    .padding(start = Space.Gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (saleable) KiranaIcons.BasketAdd else KiranaIcons.Alert,
                    contentDescription = null,
                    tint = if (saleable) colors.accent else colors.danger.ink,
                    modifier =
                        Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                val p = (offset.value / threshold).coerceIn(0f, 1.2f)
                                scaleX = 0.7f + 0.3f * p
                                scaleY = 0.7f + 0.3f * p
                                alpha = p.coerceAtMost(1f)
                            },
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text =
                        stringResource(
                            if (saleable) R.string.inv_swipe_add else R.string.inv_swipe_expired,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (saleable) colors.accent else colors.danger.ink,
                    modifier =
                        Modifier.graphicsLayer {
                            alpha =
                                (offset.value / threshold).coerceIn(0f, 1f)
                        },
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = offset.value }
                    .background(colors.canvas)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state =
                            rememberDraggableState { delta ->
                                raw = (raw + delta).coerceAtLeast(0f)
                                // Rubber band: easy at first, stiffer past the threshold; expired lots resist hard.
                                val k = if (saleable) threshold * 1.4f else threshold * 0.35f
                                val v = raw / (1f + raw / k)
                                scope.launch { offset.snapTo(v) }
                                val nowArmed = saleable && v >= threshold * 0.8f
                                if (nowArmed != armed) {
                                    armed = nowArmed
                                    if (nowArmed) haptics.threshold()
                                }
                            },
                        onDragStopped = { velocity ->
                            if (armed) {
                                haptics.confirm()
                                onAddToCartClick()
                            } else if (!saleable && raw > 8f) {
                                haptics.reject()
                            }
                            armed = false
                            raw = 0f
                            offset.animateTo(0f, Springs.Bouncy.spec(), initialVelocity = velocity)
                        },
                    ).iosRowPress(onClick = { onClick(rectInShell(coords)) })
                    .semantics {
                        if (saleable) {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction(addLabel) {
                                        onAddToCartClick()
                                        true
                                    },
                                )
                        }
                    }.padding(horizontal = Space.Gutter, vertical = if (compact) Space.S2 else Space.S4 - 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(t.fill),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.first.product.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            item.first.product.category + " · " +
                                Rupees.format(
                                    item.first.product.sellingPrice,
                                    LocalCurrency.current,
                                ) +
                                "/" +
                                unitLabel(item.first.product.unit),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text =
                                if (item.first.product.expiryTracked) {
                                    expiryText(
                                        item.second.daysLeft,
                                    )
                                } else {
                                    stringResource(R.string.no_expiry)
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = t.ink,
                        )
                        Text(
                            text =
                                stringResource(
                                    R.string.quantity_unit,
                                    com.kirana.fefoguard.domain.engine.Quantities.format(
                                        item.first.batch.quantity,
                                        item.first.product.unitScale,
                                    ),
                                    unitLabel(item.first.product.unit),
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                        )
                    }
                }
                Spacer(Modifier.width(Space.S2))
                RowAction(
                    icon = {
                        Icon(
                            KiranaIcons.BasketAdd,
                            stringResource(R.string.home_add_cart),
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    enabled = saleable,
                    filled = false,
                    onClick = {
                        haptics.confirm()
                        onAddToCartClick()
                    },
                )
                Spacer(Modifier.width(6.dp))
                RowAction(
                    icon = {
                        Icon(
                            KiranaIcons.Bill,
                            stringResource(R.string.inv_sell_button),
                            tint = colors.onAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    enabled = saleable,
                    filled = true,
                    onClick = {
                        haptics.confirm()
                        onSellClick()
                    },
                )
            }
        }
        LedgerDivider(start = Space.Gutter + Space.RailIndent)
    }
}

@Composable
private fun RowAction(
    icon: @Composable () -> Unit,
    enabled: Boolean,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val colors = Kirana.colors
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .pressScale(source, 0.9f, enabled)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clip(CircleShape)
            .background(if (filled) colors.accent else colors.accentSoft)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/**
 * Every lot of one product, in FEFO order. The first saleable lot is marked "Sells next", which is
 * exactly what the Sell button will take from.
 */
@Composable
private fun LotsSheetContent(
    lots: List<Pair<BatchWithProduct, BatchAnalysis>>,
    onEdit: (String) -> Unit,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    val name =
        lots
            .firstOrNull()
            ?.first
            ?.product
            ?.name
            .orEmpty()
    val nextId =
        lots
            .firstOrNull {
                it.second.status != BatchStatusTier.EXPIRED &&
                    it.first.batch.quantity > 0
            }?.first
            ?.batch
            ?.id
    val total = lots.sumOf { it.first.batch.quantity }
    Column(
        Modifier
            .verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = Space.S6)
            .padding(bottom = Space.S6),
    ) {
        Eyebrow(
            stringResource(
                R.string.inv_sheet_eyebrow,
                lots.size,
                com.kirana.fefoguard.domain.engine.Quantities.format(
                    total,
                    lots
                        .first()
                        .first.product.unitScale,
                ) +
                    " " +
                    unitLabel(
                        lots
                            .first()
                            .first.product.unit,
                    ),
            ).uppercase(),
        )
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.headlineSmall, color = colors.ink)
        com.kirana.fefoguard.ui.component.ConvxButton(
            text =
                stringResource(
                    R.string.edit_product,
                ),
            onClick = {
                lots
                    .firstOrNull()
                    ?.first
                    ?.product
                    ?.barcode
                    ?.let(onEdit)
            },
        )
        Text(
            stringResource(R.string.fefo_lot_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
        Spacer(Modifier.height(Space.S3))
        lots.forEachIndexed { index, lot ->
            val margin =
                lot.first.product.sellingPrice -
                    (lot.first.batch.unitCost ?: lot.first.product.purchasePrice)
            val isNext = lot.first.batch.id == nextId
            Row(
                Modifier.fillMaxWidth().padding(vertical = Space.S3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    if (isNext) {
                        Eyebrow(
                            stringResource(R.string.inv_sells_next).uppercase(),
                            color = colors.accent,
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        stringResource(
                            R.string.quantity_unit,
                            com.kirana.fefoguard.domain.engine.Quantities.format(
                                lot.first.batch.quantity,
                                lot.first.product.unitScale,
                            ),
                            unitLabel(lot.first.product.unit),
                        ),
                        style = Kirana.type.amount,
                        color = colors.ink,
                    )
                    Text(
                        if (lot.first.product.expiryTracked) {
                            expiryText(lot.second.daysLeft) + "  ·  " +
                                lot.first.batch.expiryDate
                                    .toString()
                        } else {
                            stringResource(R.string.no_expiry)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        stringResource(
                            R.string.unit_margin_display,
                            Rupees.format(margin, currency),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (margin < 0) colors.danger.ink else colors.ink,
                    )
                    Spacer(Modifier.height(6.dp))
                    ConvxStatusBadge(lot.second.status)
                }
            }
            if (index < lots.lastIndex) LedgerDivider(start = 0.dp)
        }
    }
}

/** Magnifier over an empty shelf board: "nothing matched", drawn in the icon language. */
@Composable
private fun SearchArt() {
    val colors = Kirana.colors
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Icon(
            KiranaIcons.Search,
            contentDescription = null,
            tint = colors.inkTertiary,
            modifier = Modifier.size(64.dp),
        )
    }
}

/** Expired lots stay counted as stock until written off; this clears them all at once after a confirmation. */
@Composable
private fun ExpiredBanner(
    lots: Int,
    costRupees: Double,
    onWriteOff: () -> Unit,
) {
    val currency = LocalCurrency.current
    var confirming by remember { mutableStateOf(false) }
    val cost = Rupees.format(costRupees, currency)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.S2),
    ) {
        Text(
            stringResource(R.string.inv_expired_banner, lots, cost),
            style = MaterialTheme.typography.bodyMedium,
            color = Kirana.colors.danger.ink,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.inv_write_off_all)) }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.inv_write_off_title)) },
            text = { Text(pluralStringResource(R.plurals.inv_write_off_body, lots, lots, cost)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onWriteOff()
                }) { Text(stringResource(R.string.inv_write_off_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
}

package com.kirana.fefoguard.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.engine.BatchAnalysis
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.TodaySummary
import com.kirana.fefoguard.domain.repository.RestockItem
import com.kirana.fefoguard.ui.component.ConvxBadge
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.DockPromo
import com.kirana.fefoguard.ui.component.DockPromoRequest
import com.kirana.fefoguard.ui.component.EmptyState
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.LocalChromeState
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SectionHeader
import com.kirana.fefoguard.ui.component.SkeletonBlock
import com.kirana.fefoguard.ui.component.SkeletonLedger
import com.kirana.fefoguard.ui.component.tierLabel
import com.kirana.fefoguard.ui.glass.iosRowPress
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.RevealState
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.rememberRevealState
import com.kirana.fefoguard.ui.motion.staggeredReveal
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.navigation.SharedKeys
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.theme.asSentenceCase
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.unitLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * Home: "Today". One focal point (the rupee figure at risk of expiring unsold), then the shelf
 * instrument (how stock splits across the four expiry tiers; tap a tier to open it in
 * Inventory), the single most valuable action, and two ledgers: Sell first and Restock.
 *
 * Dense ledger rows alternate with airy section breaks, so the eye lands on the number, then the
 * shelf, then the work.
 */
@Composable
fun HomeScreen(
    onNavigateToInventory: (String) -> Unit = {},
    onNavigateToScan: () -> Unit = {},
    onRestock: (String) -> Unit = {},
    onCheckout: () -> Unit = {},
    onAddToCart: (ProductEntity, Double) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val insets = LocalChromeInsets.current
    val chrome = LocalChromeState.current
    val colors = Kirana.colors
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    actionError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissActionError,
            icon = { Icon(KiranaIcons.Alert, contentDescription = null, tint = colors.danger.ink) },
            title = { Text(stringResource(R.string.error_title)) },
            text = {
                Text(
                    com.kirana.fefoguard.ui.util
                        .localizedMessage(message),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissActionError()
                }) { Text(stringResource(R.string.close_action)) }
            },
        )
    }

    LaunchedEffect(uiState) {
        chrome.alertDot = (uiState as? HomeUiState.Success)?.data?.hasAlerts == true
    }

    // The single best action also lives in the dock, so it stays one tap away while scrolling.
    val rec = (uiState as? HomeUiState.Success)?.data?.smartRecommendation
    val promoTiers = viewModel.discountTiers.collectAsStateWithLifecycle().value
    // The label shows the percent that tapping it will apply, taken from the same tiers.
    val promoLabel = stringResource(R.string.dock_promo_label, rec?.let { promoPercent(promoTiers, it.second.daysLeft) } ?: 0)
    val promo =
        remember(rec?.first?.batch?.id, rec?.second?.daysLeft, promoTiers, promoLabel) {
            rec?.let { r ->
                // Same percent the Sell First row shows, from the owner's discount tiers.
                val percent = promoPercent(promoTiers, r.second.daysLeft).toDouble()
                DockPromoRequest(
                    label = promoLabel,
                    detail = r.first.product.name,
                    onApply = { viewModel.applyPromo(r.first.batch.id, percent, onCheckout) },
                )
            }
        }
    DockPromo(promo)

    when (val state = uiState) {
        is HomeUiState.Loading -> HomeSkeleton(insets)

        is HomeUiState.Empty ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                ScreenTitle(stringResource(R.string.today_title), eyebrow = ShopDates.todayShort())
                Spacer(Modifier.height(Space.S8))
                EmptyState(
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_state),
                ) {
                    var confirmSample by remember { androidx.compose.runtime.mutableStateOf(false) }
                    ConvxButton(text = stringResource(R.string.home_load_sample), onClick = { confirmSample = true })
                    if (confirmSample) {
                        AlertDialog(
                            onDismissRequest = { confirmSample = false },
                            title = { Text(stringResource(R.string.home_load_sample)) },
                            text = { Text(stringResource(R.string.home_sample_confirm)) },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmSample = false
                                    viewModel.seedDemoData()
                                }) { Text(stringResource(R.string.home_sample_confirm_yes)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmSample = false }) {
                                    Text(stringResource(R.string.cancel_action))
                                }
                            },
                        )
                    }
                    ConvxButton(
                        text = stringResource(R.string.home_scan_first),
                        onClick = onNavigateToScan,
                        style = ConvxButtonStyle.Quiet,
                    )
                }
            }

        is HomeUiState.Error ->
            Column(Modifier.fillMaxSize().padding(insets)) {
                ScreenTitle(stringResource(R.string.today_title), eyebrow = ShopDates.todayShort())
                ErrorState(
                    title = stringResource(R.string.home_error_title),
                    message = stringResource(R.string.home_error_format, state.message),
                )
            }

        is HomeUiState.Success ->
            androidx.compose.runtime.CompositionLocalProvider(
                LocalDiscountTiers provides viewModel.discountTiers.collectAsStateWithLifecycle().value,
            ) {
                HomeContent(
                    data = state.data,
                    onNavigateToInventory = onNavigateToInventory,
                    onApplyPromo = { batchId, discount ->
                        viewModel.applyPromo(batchId, discount, onCheckout)
                    },
                    onAddToCart = { product, discount ->
                        viewModel.addToCart(product, discount)
                        onAddToCart(product, discount)
                    },
                    onRestock = onRestock,
                    today = viewModel.todaySummary.collectAsStateWithLifecycle().value,
                    contentPadding = insets,
                )
            }
    }
}

@Composable
fun HomeContent(
    data: HomeDashboardData,
    onNavigateToInventory: (String) -> Unit,
    onApplyPromo: (Long, Double) -> Unit,
    modifier: Modifier = Modifier,
    onRestock: (String) -> Unit = {},
    onAddToCart: (ProductEntity, Double) -> Unit = { _, _ -> },
    today: TodaySummary? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    isDark: Boolean = Kirana.colors.isDark,
) {
    val reveal = rememberRevealState()
    val reduced = LocalReducedMotion.current
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "header") {
            val store = data.storeProfile?.storeName.orEmpty()
            val eyebrow =
                if (store.isNotBlank()) {
                    ShopDates.todayShort() + "  ·  " +
                        store.uppercase()
                } else {
                    ShopDates.todayShort()
                }
            ScreenTitle(
                text = stringResource(R.string.today_title),
                eyebrow = eyebrow,
                modifier = Modifier.staggeredReveal(reveal, "header", 0),
            )
        }
        item(key = "hero") {
            LossHero(
                data.totalRealizedLoss,
                data.totalPredictedLoss,
                Modifier.staggeredReveal(reveal, "hero", 1),
            )
        }
        today?.let { summary ->
            item(key = "today") { TodayStrip(summary, Modifier.staggeredReveal(reveal, "today", 1)) }
        }
        item(key = "tiers") {
            ShelfInstrument(
                counts = data.statusCounts,
                riskScore = data.riskScore.score,
                riskLabel = data.riskScore.label,
                onTier = { onNavigateToInventory(it.name) },
                modifier = Modifier.staggeredReveal(reveal, "tiers", 2),
            )
        }

        data.smartRecommendation?.let { rec ->
            item(key = "recommendation") {
                Recommendation(
                    rec,
                    onApplyPromo,
                    Modifier.staggeredReveal(reveal, "recommendation", 3),
                )
            }
        }

        if (data.sellFirstList.isNotEmpty()) {
            item(key = "sellFirstTitle") {
                SectionHeader(
                    title = stringResource(R.string.home_sell_first),
                    index = "01",
                    caption = stringResource(R.string.home_sell_first_caption),
                    modifier = Modifier.staggeredReveal(reveal, "sellFirstTitle", 4),
                )
            }
            itemsIndexed(data.sellFirstList, key = { _, it -> "sell-${it.first.batch.id}" }) { index, item ->
                SellRow(
                    item,
                    onApplyPromo,
                    onAddToCart,
                    modifier =
                        (if (reduced) Modifier else Modifier.animateItem())
                            .staggeredReveal(
                                reveal,
                                "sell-${item.first.batch.id}",
                                5 + index,
                            ),
                )
            }
        }

        if (data.restockList.isNotEmpty()) {
            item(key = "restockTitle") {
                SectionHeader(
                    title = stringResource(R.string.home_restock_needed),
                    index = if (data.sellFirstList.isNotEmpty()) "02" else "01",
                    caption = stringResource(R.string.home_restock_caption),
                )
            }
            items(data.restockList, key = { "restock-${it.product.id}" }) { item ->
                RestockRow(item, onRestock, if (reduced) Modifier else Modifier.animateItem())
            }
        }

        if (data.sellFirstList.isEmpty() && data.restockList.isEmpty()) {
            item(key = "allClear") { AllClear() }
        }
    }
}

// ---- Today's takings -------------------------------------------------------------------------------

/** What has been sold today, net of refunds, with the cash and UPI split. */
@Composable
private fun TodayStrip(
    summary: TodaySummary,
    modifier: Modifier = Modifier,
) {
    val currency = LocalCurrency.current

    fun money(paise: Long) = Rupees.format(Money.rupees(paise), currency)
    Column(modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S3)) {
        Eyebrow(stringResource(R.string.home_today_eyebrow).uppercase())
        Text(money(summary.totalPaise), style = MaterialTheme.typography.headlineSmall, color = Kirana.colors.ink)
        Text(
            stringResource(R.string.home_today_detail, summary.billCount, money(summary.cashPaise), money(summary.upiPaise)),
            style = MaterialTheme.typography.bodyMedium,
            color = Kirana.colors.inkSecondary,
        )
    }
}

// ---- Hero ------------------------------------------------------------------------------------------

/** The number the owner cares about, set as type on the canvas. Rolls to its value once. */
@Composable
private fun LossHero(
    realized: Double,
    predicted: Double,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    Column(modifier.padding(horizontal = Space.Gutter)) {
        Text(
            text = stringResource(R.string.home_estimated_expiry_loss).asSentenceCase(),
            style = MaterialTheme.typography.labelLarge,
            color = colors.inkSecondary,
        )
        Spacer(Modifier.height(6.dp))
        RollingNumber(
            text = Rupees.format(predicted, currency),
            style = Kirana.type.hero,
            color = if (predicted > 0.0) colors.ink else colors.fresh.ink,
        )
        Spacer(Modifier.height(Space.S3))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.expired.fill))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_realized_loss_format, currency, realized),
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.home_predicted_label),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
    }
}

// ---- Shelf instrument -------------------------------------------------------------------------------

/**
 * One instrument instead of a risk card plus four tiles: the strip is the shelf, each segment a
 * tier sized by how many batches sit in it. Segments grow in left to right (expired first: the
 * order money is lost in). Below, each tier's count and name open Inventory filtered to it.
 */
@Composable
private fun ShelfInstrument(
    counts: Map<BatchStatusTier, Int>,
    riskScore: Int,
    riskLabel: String,
    onTier: (BatchStatusTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val haptics = rememberHaptics()
    val reduced = LocalReducedMotion.current
    val tiers = remember { BatchStatusTier.values().toList() }
    val total = tiers.sumOf { counts[it] ?: 0 }
    val grow = remember { tiers.map { Animatable(0f) } }
    LaunchedEffect(counts, reduced) {
        tiers.forEachIndexed { i, tier ->
            val c = counts[tier] ?: 0
            val frac = if (total == 0 || c == 0) 0f else max(c / total.toFloat(), 0.04f)
            launch {
                if (reduced) {
                    grow[i].snapTo(frac)
                } else {
                    delay(i * 60L + 120L)
                    grow[i].animateTo(frac, spring(dampingRatio = 0.9f, stiffness = 120f))
                }
            }
        }
    }
    val riskTier =
        when {
            riskScore >= 75 -> colors.expired
            riskScore >= 40 -> colors.urgent
            else -> colors.fresh
        }
    val fills = tiers.map { colors.tier(it).fill }
    val track = colors.surfaceSunk

    Column(modifier.padding(horizontal = Space.Gutter).padding(top = Space.S10)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.home_risk_score_title),
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkSecondary,
                modifier = Modifier.weight(1f),
            )
            ConvxBadge(
                text =
                    com.kirana.fefoguard.ui.util
                        .riskLevelLabel(riskLabel),
                color = riskTier.fill,
                ink = riskTier.ink,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_risk_score_format, riskScore),
                style = Kirana.type.amountSmall,
                color = colors.ink,
            )
        }
        Spacer(Modifier.height(Space.S3))
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val gap = 3.dp.toPx()
            val r = CornerRadius(size.height / 2f)
            drawRoundRect(track, cornerRadius = r)
            val sum = grow.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(1f)
            val visible = grow.count { it.value > 0.002f }
            val usable = size.width - gap * (visible - 1).coerceAtLeast(0)
            var x = 0f
            grow.forEachIndexed { i, a ->
                val v = a.value
                if (v > 0.002f) {
                    val w = usable * v / sum
                    drawRoundRect(fills[i], Offset(x, 0f), Size(w, size.height), r)
                    x += w + gap
                }
            }
        }
        Spacer(Modifier.height(Space.S2))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            tiers.forEach { tier ->
                val t = colors.tier(tier)
                val count = counts[tier] ?: 0
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(com.kirana.fefoguard.ui.theme.KiranaShapes.Sm)
                        .iosRowPress(onClick = {
                            haptics.tick()
                            onTier(tier)
                        })
                        .padding(vertical = Space.S2, horizontal = 4.dp),
                ) {
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(t.fill),
                    )
                    Spacer(Modifier.height(8.dp))
                    RollingNumber(
                        text = count.toString(),
                        style =
                            Kirana.type.amountLarge.copy(
                                fontSize =
                                    Kirana.type.amountLarge.fontSize * 0.82f,
                            ),
                        color = if (count == 0) colors.inkTertiary else t.ink,
                    )
                    Text(
                        text = tierLabel(tier),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---- Recommendation ------------------------------------------------------------------------------

/** A suggestion, not a card: a haldi rule, one sentence, one action. */
@Composable
private fun Recommendation(
    rec: Pair<BatchWithProduct, BatchAnalysis>,
    onApplyPromo: (Long, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val haptics = rememberHaptics()
    val recPromo = promoPercent(LocalDiscountTiers.current, rec.second.daysLeft)
    Row(
        modifier
            .padding(horizontal = Space.Gutter)
            .padding(top = Space.S10)
            .height(IntrinsicSize.Min),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(colors.urgent.fill),
        )
        Spacer(Modifier.width(Space.S4))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_recommendation_kicker),
                style = Kirana.type.eyebrow,
                color = colors.urgent.ink,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text =
                    com.kirana.fefoguard.ui.util
                        .recommendationLabel(rec.second.recommendation),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text =
                    stringResource(
                        R.string.home_batch_label,
                        rec.first.product.name,
                        rec.first.batch.id,
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            Spacer(Modifier.height(Space.S4))
            ConvxButton(
                onClick = {
                    haptics.confirm()
                    onApplyPromo(rec.first.batch.id, recPromo.toDouble())
                },
                style = ConvxButtonStyle.Primary,
            ) {
                Icon(KiranaIcons.Tag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.home_apply_promo, recPromo))
            }
        }
    }
}

/** Discount tiers the owner set; read by the promo buttons so they suggest the right percent. */
private val LocalDiscountTiers =
    androidx.compose.runtime.compositionLocalOf<List<com.kirana.fefoguard.data.repository.DiscountTier>> {
        com.kirana.fefoguard.data.repository.DiscountTiers.Default
    }

private fun promoPercent(
    tiers: List<com.kirana.fefoguard.data.repository.DiscountTier>,
    daysLeft: Int,
): Int =
    com.kirana.fefoguard.data.repository.DiscountTiers
        .percentFor(tiers, daysLeft)
        .takeIf { it > 0 } ?: (tiers.minOfOrNull { it.percent } ?: 15)

// ---- Sell first ledger ----------------------------------------------------------------------------

/**
 * Ledger row. The numeral on the left is days left, the thing you scan for, so it is the
 * largest type in the row and carries the tier colour.
 */
@Composable
private fun SellRow(
    item: Pair<BatchWithProduct, BatchAnalysis>,
    onApplyPromo: (Long, Double) -> Unit,
    onAddToCart: (ProductEntity, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    val haptics = rememberHaptics()
    val days = item.second.daysLeft
    val promo = promoPercent(LocalDiscountTiers.current, days)
    val t = colors.tier(item.second.status)
    val unit =
        when {
            days > 1 -> stringResource(R.string.days_left)
            days == 1 -> stringResource(R.string.day_left)
            days == 0 -> stringResource(R.string.today_title)
            days == -1 -> stringResource(R.string.day_over)
            else -> stringResource(R.string.days_over)
        }

    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S4),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.width(64.dp)) {
                Text(
                    text = abs(days).toString(),
                    style = Kirana.type.rowNumeral,
                    color = t.ink,
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                )
            }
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
                        stringResource(
                            R.string.home_potential_loss,
                            currency,
                            item.second.potentialLoss,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Spacer(Modifier.height(Space.S3))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.S2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ConvxButton(
                        onClick = {
                            haptics.confirm()
                            onApplyPromo(item.first.batch.id, promo.toDouble())
                        },
                        style = ConvxButtonStyle.Tinted,
                        tint = colors.urgent.ink,
                    ) { Text(stringResource(R.string.home_promo_percent, promo)) }
                    ConvxButton(
                        onClick = {
                            haptics.confirm()
                            onAddToCart(item.first.product, promo.toDouble())
                        },
                        style = ConvxButtonStyle.Secondary,
                    ) {
                        Icon(
                            KiranaIcons.BasketAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_action))
                    }
                }
            }
        }
        LedgerDivider(start = Space.Gutter + 64.dp)
    }
}

// ---- Restock ledger ------------------------------------------------------------------------------

@Composable
private fun RestockRow(
    item: RestockItem,
    onRestock: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val min = item.product.minStockLevel.coerceAtLeast(1)
    val frac = (item.usableQuantity / min.toFloat()).coerceIn(0f, 1f)
    val gauge =
        if (item.usableQuantity ==
            0
        ) {
            colors.expired.fill
        } else if (frac < 0.5f) {
            colors.urgent.fill
        } else {
            colors.soon.fill
        }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.product.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        stringResource(
                            R.string.home_stock_info,
                            com.kirana.fefoguard.domain.engine.Quantities.format(
                                item.usableQuantity,
                                item.product.unitScale,
                            ) +
                                " " +
                                unitLabel(item.product.unit),
                            com.kirana.fefoguard.domain.engine.Quantities.format(
                                item.product.minStockLevel,
                                item.product.unitScale,
                            ),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Spacer(Modifier.height(8.dp))
                // Stock gauge: usable units against the minimum the owner set.
                Canvas(Modifier.widthIn(max = 180.dp).fillMaxWidth().height(4.dp)) {
                    val r = CornerRadius(size.height / 2f)
                    drawRoundRect(colors.surfaceSunk, cornerRadius = r)
                    if (frac >
                        0f
                    ) {
                        drawRoundRect(
                            gauge,
                            size = Size(size.width * frac, size.height),
                            cornerRadius = r,
                        )
                    }
                }
            }
            Spacer(Modifier.width(Space.S3))
            ConvxButton(
                onClick = { onRestock(item.product.barcode) },
                style = ConvxButtonStyle.Secondary,
                modifier = Modifier.sharedBoundsKey(SharedKeys.productForm(item.product.barcode)),
            ) {
                Icon(
                    KiranaIcons.Receive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.home_restock_button))
            }
        }
        LedgerDivider()
    }
}

@Composable
private fun AllClear() {
    val colors = Kirana.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S10),
        horizontalAlignment = Alignment.Start,
    ) {
        com.kirana.fefoguard.ui.motion.DrawnCheckmark(
            color = colors.fresh.fill,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(Space.S3))
        Text(
            stringResource(R.string.home_all_clear_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
        )
        Text(
            stringResource(R.string.home_all_clear_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
    }
}

@Composable
private fun HomeSkeleton(insets: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(insets)) {
        Column(
            Modifier.padding(horizontal = Space.Gutter),
            verticalArrangement = Arrangement.spacedBy(Space.S3),
        ) {
            SkeletonBlock(120.dp, 12.dp)
            SkeletonBlock(140.dp, 34.dp)
            Spacer(Modifier.height(Space.S4))
            SkeletonBlock(110.dp, 14.dp)
            SkeletonBlock(230.dp, 56.dp)
            Spacer(Modifier.height(Space.S6))
            SkeletonBlock(320.dp, 18.dp)
        }
        Spacer(Modifier.height(Space.S10))
        SkeletonLedger(rows = 4)
    }
}

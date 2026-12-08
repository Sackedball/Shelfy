package com.kirana.fefoguard.ui.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.repository.CategoryLoss
import com.kirana.fefoguard.domain.repository.FefoImpact
import com.kirana.fefoguard.domain.repository.MonthlyLoss
import com.kirana.fefoguard.domain.repository.RevenueProfitSummary
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SectionHeader
import com.kirana.fefoguard.ui.component.SkeletonBlock
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.Easings
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.rememberRevealState
import com.kirana.fefoguard.ui.motion.staggeredReveal
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.localizedMessage
import com.kirana.fefoguard.ui.util.localizedQuantitySummary
import kotlinx.coroutines.delay

/**
 * Analytics: measured numbers only. Revenue and gross margin lead (the shop's health), then where
 * potential expiry loss sits by category, the monthly trend of recorded loss, and the recorded
 * loss for the last 30 days with an honest note that FEFO savings cannot be measured without a
 * baseline. Each section has its own loading, empty and error state.
 *
 * Charts are drawn on Canvas and draw themselves once (bars grow, columns rise) so the eye reads
 * magnitude before reading digits; the exact digits are always present as text.
 */
@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val insets = LocalChromeInsets.current
    val reveal = rememberRevealState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            text = stringResource(R.string.nav_analytics),
            eyebrow = stringResource(R.string.analytics_eyebrow).uppercase(),
            modifier = Modifier.staggeredReveal(reveal, "title", 0),
        )
        RevenueSection(uiState.revenueProfit, viewModel::retry, Modifier.staggeredReveal(reveal, "revenue", 1))
        CategorySection(uiState.categoryLoss, viewModel::retry, Modifier.staggeredReveal(reveal, "category", 2))
        TrendSection(uiState.monthlyTrend, viewModel::retry, Modifier.staggeredReveal(reveal, "trend", 3))
        RecordedLossSection(uiState.fefoImpact, viewModel::retry, Modifier.staggeredReveal(reveal, "loss", 4))
    }
}

/** Shared section frame: header, then the right body for loading / empty / error / success. */
@Composable
private fun <T> Section(
    title: String,
    caption: String?,
    index: String,
    state: SectionState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    skeletonHeight: Int = 120,
    content: @Composable (T) -> Unit,
) {
    val colors = Kirana.colors
    Column(modifier) {
        SectionHeader(title = title, index = index, caption = caption)
        Spacer(Modifier.height(Space.S3))
        when (state) {
            is SectionState.Loading ->
                Column(
                    Modifier.padding(horizontal = Space.Gutter),
                    verticalArrangement = Arrangement.spacedBy(Space.S2),
                ) {
                    SkeletonBlock(160.dp, 30.dp)
                    SkeletonBlock(320.dp, skeletonHeight.dp)
                }
            is SectionState.Empty ->
                Row(
                    Modifier.padding(horizontal = Space.Gutter).padding(vertical = Space.S2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A dashed baseline: "the axis is ready, nothing has happened on it yet".
                    Canvas(Modifier.width(36.dp).height(18.dp)) {
                        drawLine(
                            colors.inkTertiary,
                            Offset(0f, size.height),
                            Offset(size.width, size.height),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }
                    Spacer(Modifier.width(Space.S3))
                    Text(
                        text = stringResource(R.string.analytics_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                }
            is SectionState.Error ->
                ErrorState(
                    title = stringResource(R.string.analytics_error_title),
                    message = localizedMessage(state.message),
                    action = {
                        ConvxButton(
                            text = stringResource(R.string.action_retry),
                            onClick = onRetry,
                            style = ConvxButtonStyle.Secondary,
                        )
                    },
                )
            is SectionState.Success -> content(state.data)
        }
    }
}

/** A 0..1 progress that runs once when [key] first has data (charts drawing in). */
@Composable
private fun rememberDrawIn(
    key: Any?,
    delayMillis: Long = 0,
): Animatable<Float, *> {
    val reduced = LocalReducedMotion.current
    val p = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(key, reduced) {
        if (reduced) {
            p.snapTo(1f)
        } else {
            delay(delayMillis)
            p.animateTo(1f, tween(Durations.Long + 250, easing = Easings.Draw))
        }
    }
    return p
}

// ---- Revenue & margin ------------------------------------------------------------------------------

@Composable
private fun RevenueSection(
    state: SectionState<RevenueProfitSummary>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    Section(
        title = stringResource(R.string.analytics_revenue_title),
        caption = stringResource(R.string.analytics_revenue_caption),
        index = "01",
        state = state,
        onRetry = onRetry,
        modifier = modifier,
    ) { data ->
        val margin = if (data.totalRevenue > 0.0) (data.totalProfit / data.totalRevenue) else 0.0
        val draw = rememberDrawIn(data)
        Column(Modifier.padding(horizontal = Space.Gutter)) {
            RollingNumber(
                text = Rupees.format(data.totalRevenue, currency),
                style = Kirana.type.hero,
                color = colors.ink,
            )
            Spacer(Modifier.height(Space.S3))
            // Split bar: the whole is revenue; the Peacock share is gross margin, the rest is cost.
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val r = CornerRadius(size.height / 2f)
                drawRoundRect(colors.surfaceSunk, cornerRadius = r)
                val share = (margin.coerceIn(0.0, 1.0).toFloat() * draw.value)
                if (share >
                    0f
                ) {
                    drawRoundRect(
                        colors.accent,
                        size = Size(size.width * share, size.height),
                        cornerRadius = r,
                    )
                }
            }
            Spacer(Modifier.height(Space.S3))
            Row(Modifier.fillMaxWidth()) {
                Legend(
                    dot = colors.accent,
                    label = stringResource(R.string.analytics_gross_margin),
                    value = Rupees.format(data.totalProfit, currency),
                    detail =
                        if (data.totalRevenue >
                            0.0
                        ) {
                            String.format(java.util.Locale.US, "%.1f%%", margin * 100.0)
                        } else {
                            stringResource(R.string.margin_unavailable)
                        },
                    modifier = Modifier.weight(1f),
                )
                Legend(
                    dot = colors.surfaceDeep,
                    label = stringResource(R.string.analytics_cost_of_goods),
                    value = Rupees.format(data.totalRevenue - data.totalProfit, currency),
                    detail = stringResource(R.string.analytics_units_sold, localizedQuantitySummary(data.quantitySummary)),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Legend(
    dot: androidx.compose.ui.graphics.Color,
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
        }
        Text(value, style = Kirana.type.amount, color = colors.ink)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = colors.inkSecondary)
    }
}

// ---- Category loss -----------------------------------------------------------------------------------

@Composable
private fun CategorySection(
    state: SectionState<List<CategoryLoss>>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    Section(
        title = stringResource(R.string.analytics_category_title),
        caption = stringResource(R.string.analytics_category_caption),
        index = "02",
        state = state,
        onRetry = onRetry,
        modifier = modifier,
    ) { data ->
        val sorted = remember(data) { data.sortedByDescending { it.potentialLoss } }
        val maxLoss = sorted.maxOfOrNull { it.potentialLoss }?.takeIf { it > 0.0 } ?: 1.0
        Column(
            Modifier.padding(horizontal = Space.Gutter),
            verticalArrangement = Arrangement.spacedBy(Space.S4),
        ) {
            sorted.forEachIndexed { i, item ->
                androidx.compose.runtime.key(item.category) { CategoryBar(i, item, maxLoss) }
            }
        }
    }
}

@Composable
private fun CategoryBar(
    i: Int,
    item: CategoryLoss,
    maxLoss: Double,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    val draw = rememberDrawIn(item, delayMillis = i * Durations.Stagger.toLong())
    val frac = (item.potentialLoss / maxLoss).toFloat().coerceIn(0f, 1f)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.category,
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                Rupees.format(item.potentialLoss, currency),
                style = Kirana.type.amountSmall,
                color = colors.danger.ink,
            )
        }
        Spacer(Modifier.height(6.dp))
        // The largest category is solid chilli; the rest step back so the eye goes to the worst first.
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val r = CornerRadius(size.height / 2f)
            drawRoundRect(colors.surfaceSunk, cornerRadius = r)
            val w = size.width * frac * draw.value
            if (w > 0f) {
                drawRoundRect(
                    if (i == 0) colors.expired.fill else colors.expired.fill.copy(alpha = 0.55f),
                    size = Size(w, size.height),
                    cornerRadius = r,
                )
            }
        }
    }
}

// ---- Monthly trend ---------------------------------------------------------------------------------

@Composable
private fun TrendSection(
    state: SectionState<List<MonthlyLoss>>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    Section(
        title = stringResource(R.string.analytics_trend_title),
        caption = stringResource(R.string.analytics_trend_caption),
        index = "03",
        state = state,
        onRetry = onRetry,
        modifier = modifier,
        skeletonHeight = 160,
    ) { data ->
        val draw = rememberDrawIn(data)
        val maxLoss = data.maxOfOrNull { it.lossAmount }?.takeIf { it > 0.0 } ?: 1.0
        val peak = data.indexOfFirst { it.lossAmount == maxLoss }
        Column(Modifier.padding(horizontal = Space.Gutter)) {
            // Columns rise in sequence; the peak month is chilli, the rest a quieter tone.
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val n = data.size.coerceAtLeast(1)
                val gap = 8.dp.toPx()
                val colW = ((size.width - gap * (n - 1)) / n).coerceAtMost(44.dp.toPx())
                val total = colW * n + gap * (n - 1)
                val startX = (size.width - total) / 2f
                // Baseline and a faint mid rule.
                drawLine(
                    colors.hairlineStrong,
                    Offset(0f, size.height),
                    Offset(size.width, size.height),
                    1.dp.toPx(),
                )
                drawLine(
                    colors.hairline,
                    Offset(0f, size.height / 2f),
                    Offset(
                        size.width,
                        size.height / 2f,
                    ),
                    1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                data.forEachIndexed { i, m ->
                    val local = ((draw.value * (n + 2) - i) / 3f).coerceIn(0f, 1f)
                    val h = (m.lossAmount / maxLoss).toFloat() * (size.height - 6.dp.toPx()) * local
                    if (h > 0.5f) {
                        drawRoundRect(
                            color =
                                if (i ==
                                    peak
                                ) {
                                    colors.expired.fill
                                } else {
                                    colors.expired.fill.copy(alpha = 0.38f)
                                },
                            topLeft = Offset(startX + i * (colW + gap), size.height - h),
                            size = Size(colW, h),
                            cornerRadius = CornerRadius(minOf(colW / 2f, 8.dp.toPx())),
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.S3))
            // Exact numbers as a small ledger under the chart.
            data.forEachIndexed { i, m ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Space.S2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        ShopDates.monthShort(m.monthYear),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.ink,
                        modifier = Modifier.width(56.dp),
                    )
                    Text(
                        m.monthYear,
                        style = Kirana.type.code,
                        color = colors.inkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        Rupees.format(m.lossAmount, currency),
                        style = Kirana.type.amountSmall,
                        color = if (i == peak) colors.danger.ink else colors.ink,
                    )
                }
                if (i < data.lastIndex) LedgerDivider(start = 0.dp)
            }
        }
    }
}

// ---- Recorded loss -----------------------------------------------------------------------------------

@Composable
private fun RecordedLossSection(
    state: SectionState<FefoImpact>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    Section(
        title = stringResource(R.string.recorded_loss_title),
        caption = null,
        index = "04",
        state = state,
        onRetry = onRetry,
        modifier = modifier,
    ) { data ->
        Column(Modifier.padding(horizontal = Space.Gutter)) {
            RollingNumber(
                text = Rupees.format(data.withFefoLoss, currency),
                style = Kirana.type.amountLarge,
                color = if (data.withFefoLoss > 0.0) colors.danger.ink else colors.ink,
            )
            Spacer(Modifier.height(Space.S2))
            Text(
                text = stringResource(R.string.savings_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            Spacer(Modifier.height(Space.S8))
        }
    }
}

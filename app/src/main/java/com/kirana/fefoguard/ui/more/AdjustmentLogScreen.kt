package com.kirana.fefoguard.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.StockAdjustmentEntity
import com.kirana.fefoguard.domain.repository.AdjustmentRepository
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.ui.component.ConvxBadge
import com.kirana.fefoguard.ui.component.EmptyState
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.scan.adjustmentTypeLabel
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.unitLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class AdjustmentUiItem(
    val adjustment: StockAdjustmentEntity,
    val productName: String,
)

@HiltViewModel
class AdjustmentLogViewModel
    @Inject
    constructor(
        adjustmentRepository: AdjustmentRepository,
        productRepository: ProductRepository,
    ) : ViewModel() {
        val uiState: StateFlow<List<AdjustmentUiItem>> =
            combine(
                adjustmentRepository.getRecentAdjustments(50),
                productRepository.searchProducts(""),
            ) { adjustments, products ->
                val productMap = products.associateBy { it.id }
                adjustments.map { adj ->
                    AdjustmentUiItem(
                        adjustment = adj,
                        productName = productMap[adj.productId]?.name ?: "Unknown Product",
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )
    }

/** Read-only audit trail of stock corrections, newest first, with the unit cost at the time. */
@Composable
fun AdjustmentLogScreen(viewModel: AdjustmentLogViewModel = hiltViewModel()) {
    val adjustments by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val currency = LocalCurrency.current

    LazyColumn(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(screenKey(Destinations.AdjustmentLog.route))
            .background(colors.canvas),
        contentPadding = insets,
    ) {
        item {
            ScreenTitle(
                stringResource(R.string.adjustment_log_title),
                eyebrow = stringResource(R.string.adjustment_log_eyebrow).uppercase(),
            )
        }
        if (adjustments.isEmpty()) {
            item {
                EmptyState(
                    title = stringResource(R.string.adjustment_log_empty_title),
                    body = stringResource(R.string.adjustment_log_empty_body),
                )
            }
        }
        items(adjustments, key = { it.adjustment.id }) { item ->
            val adj = item.adjustment
            val tone =
                when (adj.adjustmentType) {
                    AdjustmentType.SPOILED, AdjustmentType.DAMAGED -> colors.expired
                    AdjustmentType.MISSING -> colors.urgent
                    AdjustmentType.RETURNED -> colors.fresh
                }
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S4),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text =
                            "−" +
                                com.kirana.fefoguard.domain.engine.Quantities
                                    .format(adj.quantity, adj.unitScale) + " " + unitLabel(adj.unit),
                        style = Kirana.type.rowNumeral,
                        color = tone.ink,
                        modifier = Modifier.width(64.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                item.productName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(8.dp))
                            ConvxBadge(
                                text = adjustmentTypeLabel(adj.adjustmentType),
                                color = tone.fill,
                                ink = tone.ink,
                            )
                        }
                        adj.unitCost?.let {
                            Text(
                                stringResource(
                                    R.string.adjustment_log_cost,
                                    Rupees.format(it, currency),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                        adj.notes?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                "“$it”",
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontStyle = FontStyle.Italic,
                                    ),
                                color = colors.inkSecondary,
                            )
                        }
                        Text(
                            ShopDates.stamp(adj.adjustedAt.toEpochMilliseconds()),
                            style =
                                Kirana.type.code.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                ),
                            color = colors.inkTertiary,
                        )
                    }
                }
                LedgerDivider(start = Space.Gutter + 64.dp)
            }
        }
    }
}

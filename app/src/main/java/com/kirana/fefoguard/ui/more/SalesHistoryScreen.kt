package com.kirana.fefoguard.ui.more

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import com.kirana.fefoguard.data.repository.BillRepository
import com.kirana.fefoguard.data.repository.SettingsRepository
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.domain.repository.SalesRepository
import com.kirana.fefoguard.ui.component.ConvxBadge
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.ConvxStepperPill
import com.kirana.fefoguard.ui.component.EmptyState
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SectionHeader
import com.kirana.fefoguard.ui.component.TornReceiptShape
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.unitLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SalesHistoryUiItem(
    val sale: SalesHistoryEntity,
    val productName: String,
    val refundable: Int,
)

@HiltViewModel
class SalesHistoryViewModel
    @Inject
    constructor(
        private val salesRepository: SalesRepository,
        productRepository: ProductRepository,
        billRepository: BillRepository,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        val error = MutableStateFlow<String?>(null)
        val voidWindowMillis = MutableStateFlow(SettingsRepository.DEFAULT_VOID_MINUTES * 60_000L)

        init {
            viewModelScope.launch { voidWindowMillis.value = settings.voidWindowMinutes() * 60_000L }
        }

        fun voidBill(
            billId: String,
            reason: String,
        ) {
            if (busy.value) return
            busy.value = true
            viewModelScope.launch {
                try {
                    salesRepository.voidBill(billId, reason)
                } catch (e: Exception) {
                    error.value = e.message
                } finally {
                    busy.value = false
                }
            }
        }

        val busy = MutableStateFlow(false)
        val bills =
            billRepository.observeBills().stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                emptyList(),
            )
        val uiState =
            combine(
                salesRepository.getRecentSales(HISTORY_ROWS),
                productRepository.searchProducts(""),
            ) {
                sales,
                products,
                ->
                val names = products.associate { it.id to it.name }
                val refunds =
                    sales
                        .filter {
                            it.originalSaleId != null
                        }.groupBy { it.originalSaleId }
                        .mapValues { -it.value.sumOf { row -> row.quantity } }
                sales.map { sale ->
                    val returned = refunds[sale.id] ?: 0
                    SalesHistoryUiItem(
                        sale,
                        names[sale.productId].orEmpty(),
                        (sale.quantity - returned).coerceAtLeast(0),
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        fun refund(
            id: Long,
            quantity: Int,
            disposition: com.kirana.fefoguard.domain.repository.ReturnDisposition,
            method: String,
            operationId: String,
        ) {
            if (busy.value) return
            busy.value = true
            viewModelScope.launch {
                try {
                    salesRepository.refund(
                        com.kirana.fefoguard.domain.repository.RefundRequest(
                            operationId,
                            id,
                            quantity,
                            disposition,
                            method,
                        ),
                    )
                } catch (
                    e: Exception,
                ) {
                    error.value = e.message
                } finally {
                    busy.value = false
                }
            }
        }
    }

/**
 * Bills and payments. Saved bills read like paper receipts (mono type, torn bottom edge) with a
 * share action; below, every sale and refund line as a ledger. Refunds are bounded by what is
 * still unreturned and the dialog says plainly that the money must be handed back first.
 */
@Composable
fun SalesHistoryScreen(viewModel: SalesHistoryViewModel = hiltViewModel()) {
    val sales by viewModel.uiState.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    var selected by remember { mutableStateOf<SalesHistoryUiItem?>(null) }
    var quantity by remember { mutableIntStateOf(1) }
    var disposition by remember {
        mutableStateOf(com.kirana.fefoguard.domain.repository.ReturnDisposition.MONEY_ONLY)
    }
    var method by remember { mutableStateOf("CASH") }
    var operationId by remember {
        mutableStateOf(
            java.util.UUID
                .randomUUID()
                .toString(),
        )
    }
    var voidTarget by remember { mutableStateOf<String?>(null) }
    var voidReason by remember { mutableStateOf("") }
    val voidWindow by viewModel.voidWindowMillis.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(50) }
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_receipt)

    error?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.error.value = null },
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
                    viewModel.error.value = null
                }) { Text(stringResource(R.string.close_action)) }
            },
        )
    }
    voidTarget?.let { billId ->
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            title = { Text(stringResource(R.string.void_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.S3)) {
                    Text(stringResource(R.string.void_dialog_body))
                    com.kirana.fefoguard.ui.component
                        .KiranaTextField(voidReason, { voidReason = it }, stringResource(R.string.void_reason_label))
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && voidReason.isNotBlank(), onClick = {
                    viewModel.voidBill(billId, voidReason)
                    voidTarget = null
                }) { Text(stringResource(R.string.void_confirm)) }
            },
            dismissButton = { TextButton(onClick = { voidTarget = null }) { Text(stringResource(R.string.void_keep)) } },
        )
    }
    selected?.let { item ->
        AlertDialog(
            onDismissRequest = { selected = null },
            icon = { Icon(KiranaIcons.Refund, contentDescription = null, tint = colors.accent) },
            title = { Text(stringResource(R.string.refund_sale)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.S3)) {
                    Text(
                        item.productName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                    Text(
                        stringResource(R.string.refund_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.refund_quantity),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        com.kirana.fefoguard.ui.component.QuantityControl(quantity, item.refundable, item.sale.unitScale, item.sale.unit, 1, {
                            quantity =
                                it
                        })
                    }
                    val returned = item.sale.quantity - item.refundable
                    val totalPaise =
                        com.kirana.fefoguard.domain.engine.Money.paise(
                            item.sale.revenue,
                        )
                    val refundPaise =
                        com.kirana.fefoguard.domain.engine.Quantities.proportional(
                            totalPaise,
                            returned + quantity,
                            item.sale.quantity,
                        ) -
                            com.kirana.fefoguard.domain.engine.Quantities.proportional(
                                totalPaise,
                                returned,
                                item.sale.quantity,
                            )
                    Text(
                        stringResource(
                            R.string.refund_amount,
                            com.kirana.fefoguard.ui.util.Rupees.format(
                                com.kirana.fefoguard.domain.engine.Money
                                    .rupees(refundPaise),
                                "₹",
                            ),
                        ),
                    )
                    listOf(
                        com.kirana.fefoguard.domain.repository.ReturnDisposition.RESTOCK to
                            R.string.return_stock,
                        com.kirana.fefoguard.domain.repository.ReturnDisposition.DISCARD to
                            R.string.discard_return,
                        com.kirana.fefoguard.domain.repository.ReturnDisposition.MONEY_ONLY to
                            R.string.money_only,
                    ).forEach { (value, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(selected = disposition == value, onClick = {
                                disposition =
                                    value
                            })
                            Text(stringResource(label))
                        }
                    }
                    com.kirana.fefoguard.ui.component.KiranaSegmented(
                        listOf(stringResource(R.string.pay_cash), stringResource(R.string.pay_upi)),
                        if (method ==
                            "CASH"
                        ) {
                            0
                        } else {
                            1
                        },
                        { method = if (it == 0) "CASH" else "UPI_QR" },
                    )
                    Text(
                        stringResource(
                            R.string.refund_bound,
                            com.kirana.fefoguard.domain.engine.Quantities.format(
                                item.refundable,
                                item.sale.unitScale,
                            ) +
                                " " +
                                unitLabel(item.sale.unit),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && quantity in 1..item.refundable,
                    onClick = {
                        viewModel.refund(item.sale.id, quantity, disposition, method, operationId)
                        selected = null
                    },
                ) { Text(stringResource(R.string.confirm_refund)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    selected = null
                }) { Text(stringResource(R.string.cancel_action)) }
            },
        )
    }

    // Computed once per data/query change, not on every recomposition (dialogs, busy flag).
    // Refunds are grouped by bill in one pass instead of scanning every sale for every bill.
    val refundedByBill =
        remember(sales) {
            val totals = HashMap<String, Double>()
            sales.forEach {
                val bill = it.sale.checkoutId
                if (bill != null && it.sale.originalSaleId != null) {
                    totals[bill] = (totals[bill] ?: 0.0) + it.sale.revenue
                }
            }
            totals
        }
    val visibleBills =
        remember(bills, query, limit) {
            bills
                .asSequence()
                .filter {
                    query.isEmpty() ||
                        it.receiptText.contains(query, true) ||
                        ShopDates.stamp(it.createdAt).contains(query, true)
                }.take(limit)
                .toList()
        }
    val visibleSales =
        remember(sales, query, limit) {
            sales
                .asSequence()
                .filter {
                    query.isEmpty() ||
                        it.productName.contains(query, true) ||
                        it.sale.checkoutId
                            .orEmpty()
                            .contains(query, true) ||
                        ShopDates.stamp(it.sale.soldAt.toEpochMilliseconds()).contains(query, true)
                }.take(limit)
                .toList()
        }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(screenKey(Destinations.SalesHistory.route))
            .background(colors.canvas),
        contentPadding = insets,
    ) {
        item {
            ScreenTitle(
                stringResource(R.string.bill_history),
                eyebrow = stringResource(R.string.sales_eyebrow).uppercase(),
            )
        }

        item {
            com.kirana.fefoguard.ui.component.KiranaTextField(
                query,
                {
                    query = it
                    limit = 50
                },
                stringResource(
                    R.string.search_bill,
                ),
                modifier = Modifier.padding(horizontal = Space.Gutter),
            )
        }
        item { SectionHeader(title = stringResource(R.string.sales_bills_title), index = "01") }
        if (bills.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.sales_no_bills),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = Space.Gutter, vertical = Space.S2),
                )
            }
        }
        items(
            visibleBills,
            key = {
                "bill:" +
                    it.id
            },
        ) { bill ->
            Column(
                Modifier
                    .padding(horizontal = Space.Gutter, vertical = Space.S2)
                    .fillMaxWidth()
                    .clip(TornReceiptShape)
                    .background(colors.surface)
                    .padding(start = Space.S4, end = Space.S4, top = Space.S4, bottom = Space.S6),
                verticalArrangement = Arrangement.spacedBy(Space.S2),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ShopDates.stamp(bill.createdAt),
                        style = Kirana.type.eyebrow,
                        color = colors.inkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (bill.voidedAt != null) {
                        ConvxBadge(text = stringResource(R.string.void_label), color = colors.danger.fill, ink = colors.danger.ink)
                        Spacer(Modifier.width(8.dp))
                    }
                    ConvxBadge(text = bill.paymentMethod.replace('_', ' '), color = colors.accent)
                }
                Text(bill.receiptText, style = Kirana.type.code, color = colors.ink)
                val refunded = refundedByBill[bill.id] ?: 0.0
                Text(
                    stringResource(
                        R.string.receipt_net,
                        com.kirana.fefoguard.ui.util.Rupees.format(
                            com.kirana.fefoguard.domain.engine.Money.rupees(
                                bill.totalPaise,
                            ) + refunded,
                            "₹",
                        ),
                    ),
                )
                val hasRefunds = refundedByBill.containsKey(bill.id)
                if (bill.voidedAt == null && !hasRefunds && System.currentTimeMillis() - bill.createdAt <= voidWindow) {
                    ConvxButton(stringResource(R.string.void_cancel_bill), {
                        voidReason = ""
                        voidTarget = bill.id
                    }, style = ConvxButtonStyle.Quiet, enabled = !busy)
                }
                ConvxButton(stringResource(R.string.print_receipt), {
                    com.kirana.fefoguard.ui.util.ReceiptPrinter.print(
                        context,
                        bill.id,
                        bill.receiptText,
                    )
                }, style = ConvxButtonStyle.Secondary)
                ConvxButton(
                    onClick = {
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, bill.receiptText)
                                },
                                shareTitle,
                            ),
                        )
                    },
                    style = ConvxButtonStyle.Secondary,
                ) {
                    Icon(
                        KiranaIcons.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(shareTitle)
                }
            }
        }

        item { SectionHeader(title = stringResource(R.string.sales_and_refunds), index = "02") }
        if (sales.isEmpty()) {
            item {
                EmptyState(
                    title = stringResource(R.string.sales_empty_title),
                    body = stringResource(R.string.sales_empty_body),
                )
            }
        }
        items(
            visibleSales,
            key = {
                "sale:" +
                    it.sale.id
            },
        ) { item ->
            SaleRow(item, busy) {
                quantity = 1
                disposition = com.kirana.fefoguard.domain.repository.ReturnDisposition.MONEY_ONLY
                operationId =
                    java.util.UUID
                        .randomUUID()
                        .toString()
                selected = item
            }
        }
        if (sales.size > limit ||
            bills.size > limit
        ) {
            item { ConvxButton(stringResource(R.string.load_more), { limit += 50 }) }
        }
    }
}

@Composable
private fun SaleRow(
    item: SalesHistoryUiItem,
    busy: Boolean,
    onRefund: () -> Unit,
) {
    val colors = Kirana.colors
    val isRefund = item.sale.quantity < 0
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.Gutter, vertical = Space.S4),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.productName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isRefund) {
                        Spacer(Modifier.width(8.dp))
                        ConvxBadge(
                            text = stringResource(R.string.sales_refund_badge),
                            color = colors.danger.fill,
                            ink = colors.danger.ink,
                        )
                    }
                }
                Text(
                    stringResource(
                        R.string.sale_record_summary,
                        com.kirana.fefoguard.domain.engine.Quantities.format(
                            item.sale.quantity,
                            item.sale.unitScale,
                        ) +
                            " " +
                            unitLabel(item.sale.unit),
                        item.sale.revenue,
                        item.sale.profit,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Text(
                    ShopDates.stamp(item.sale.soldAt.toEpochMilliseconds()),
                    style =
                        Kirana.type.code.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        ),
                    color = colors.inkTertiary,
                )
            }
            if (item.sale.quantity > 0 && item.refundable > 0) {
                ConvxButton(
                    text = stringResource(R.string.refund_sale),
                    onClick = onRefund,
                    style = ConvxButtonStyle.Quiet,
                    enabled = !busy,
                )
            }
        }
        LedgerDivider()
    }
}

/** The history list shows the latest rows only; every older sale is still in the database and in backups. */
private const val HISTORY_ROWS = 1000

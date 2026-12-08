package com.kirana.fefoguard.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.repository.CashRepository
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.unitLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShopToolsViewModel
    @Inject
    constructor(
        private val cashRepository: CashRepository,
        productRepository: ProductRepository,
    ) : ViewModel() {
        val cash =
            cashRepository.observe().stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                null,
            )
        val stock =
            productRepository.getHomeDashboardData().stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                null,
            )
        val error = MutableStateFlow<String?>(null)
        val busy = MutableStateFlow(false)

        fun action(
            amount: String,
            note: String,
            kind: String,
        ) {
            if (busy.value) return
            busy.value = true
            viewModelScope.launch {
                try {
                    val value = Money.paise(amount.toDouble())
                    when (kind) {
                        "open" -> cashRepository.open(value)
                        "close" -> cashRepository.close(value)
                        "add" -> cashRepository.move(value, note)
                        "remove" -> cashRepository.move(-value, note)
                    }
                    error.value = null
                } catch (e: Exception) {
                    error.value = e.message
                } finally {
                    busy.value = false
                }
            }
        }
    }

@Composable
fun ShopToolsScreen(
    mode: String,
    onReceive: (String) -> Unit,
    onEdit: (String) -> Unit,
    viewModel: ShopToolsViewModel = hiltViewModel(),
) {
    val cash by viewModel.cash.collectAsStateWithLifecycle()
    val stock by viewModel.stock.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var amount by remember { mutableStateOf("") }
    var movementAmount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(
                rememberScrollState(),
            ).padding(LocalChromeInsets.current)
            .padding(horizontal = Space.Gutter),
        verticalArrangement = Arrangement.spacedBy(Space.S3),
    ) {
        ScreenTitle(
            stringResource(
                when (mode) {
                    "restock" -> R.string.restock_title
                    "language" -> R.string.language
                    else -> R.string.cash_close
                },
            ),
        )
        if (mode == "language") {
            listOf(
                "" to stringResource(R.string.language_system),
                "en" to "English",
                "hi" to "हिन्दी",
                "mr" to "मराठी",
            ).forEach { (code, label) ->
                ConvxButton(label, onClick = {
                    com.kirana.fefoguard.ui.util.AppLanguage
                        .set(context, code)
                }, style = ConvxButtonStyle.Secondary)
            }
        } else if (mode == "restock") {
            stock?.restock?.forEach { item ->
                Text(item.product.name)
                Text(
                    stringResource(
                        R.string.restock_stock,
                        Quantities.format(item.usableQuantity, item.product.unitScale) + " " +
                            unitLabel(item.product.unit),
                    ),
                )
                ConvxButton(stringResource(R.string.restock_receive), {
                    onReceive(item.product.barcode)
                })
                ConvxButton(stringResource(R.string.edit_product), {
                    onEdit(item.product.barcode)
                }, style = ConvxButtonStyle.Quiet)
                LedgerDivider()
            }
        } else {
            val session = cash?.sessions?.firstOrNull { it.closedAt == null }
            if (session != null) {
                Text(
                    stringResource(
                        R.string.cash_totals,
                        Rupees.format(Money.rupees(cash!!.cashSales), "₹"),
                        Rupees.format(Money.rupees(cash!!.upiSales), "₹"),
                        Rupees.format(Money.rupees(cash!!.cashRefunds), "₹"),
                    ),
                )
                Text(
                    stringResource(
                        R.string.expected_cash,
                        Rupees.format(Money.rupees(cash!!.expected), "₹"),
                    ),
                )
                KiranaTextField(amount, {
                    amount = it
                }, stringResource(R.string.counted_cash), keyboardType = KeyboardType.Decimal)
                ConvxButton(stringResource(R.string.close_till), {
                    viewModel.action(amount, "", "close")
                }, enabled = !busy)
                KiranaTextField(movementAmount, {
                    movementAmount = it
                }, stringResource(R.string.cash_move), keyboardType = KeyboardType.Decimal)
                KiranaTextField(note, { note = it }, stringResource(R.string.cash_note))
                ConvxButton(stringResource(R.string.cash_add), {
                    viewModel.action(movementAmount, note, "add")
                }, enabled = !busy, style = ConvxButtonStyle.Secondary)
                ConvxButton(stringResource(R.string.cash_remove), {
                    viewModel.action(movementAmount, note, "remove")
                }, enabled = !busy, style = ConvxButtonStyle.Secondary)
            } else {
                KiranaTextField(amount, {
                    amount = it
                }, stringResource(R.string.opening_cash), keyboardType = KeyboardType.Decimal)
                ConvxButton(stringResource(R.string.open_till), {
                    viewModel.action(amount, "", "open")
                }, enabled = !busy)
            }
            error?.let {
                Text(
                    com.kirana.fefoguard.ui.util
                        .localizedMessage(it),
                )
            }
            cash?.sessions?.filter { it.closedAt != null }?.forEach { closed ->
                LedgerDivider()
                Text(ShopDates.stamp(closed.closedAt!!))
                Text(
                    stringResource(
                        R.string.cash_difference,
                        Rupees.format(
                            Money.rupees(closed.countedPaise!! - closed.expectedPaise!!),
                            "₹",
                        ),
                    ),
                )
            }
        }
    }
}

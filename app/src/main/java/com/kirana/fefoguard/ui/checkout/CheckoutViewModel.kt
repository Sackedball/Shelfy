package com.kirana.fefoguard.ui.checkout

import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.CheckoutEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.BillMath
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.RoundOffMode
import com.kirana.fefoguard.domain.repository.SalesRepository
import com.kirana.fefoguard.domain.repository.StoreProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

enum class PaymentMethod { UPI_QR, CASH, SPLIT }

private const val PAYMENT_PREFS = "checkout_preferences"
private const val LAST_METHOD = "last_payment_method"
private const val UNDO_WINDOW_MILLIS = 6000L

data class CheckoutReceipt(
    val checkoutId: String,
    val items: List<CartLineItem>,
    val subtotal: Double,
    val totalDiscount: Double,
    val grandTotal: Double,
    val paymentMethod: PaymentMethod,
    val storeName: String,
    val gstNumber: String?,
    val timestamp: Long = System.currentTimeMillis(),
    val text: String = "",
    val billDiscount: Double = 0.0,
    val roundOff: Double = 0.0,
)

data class CheckoutUiState(
    val cartItems: List<CartLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val storeProfile: StoreProfileEntity? = null,
    val selectedPaymentMethod: PaymentMethod = PaymentMethod.UPI_QR,
    val checkoutComplete: Boolean = false,
    val isCheckingOut: Boolean = false,
    val receipt: CheckoutReceipt? = null,
    val error: String? = null,
    val cashInput: String = "",
    val cashReceived: String = "",
    val cashPaise: Long = 0,
    val upiPaise: Long = 0,
    val changePaise: Long = 0,
    val clearanceLossPaise: Long? = null,
    /** Whole-bill discount in paise. */
    val billDiscountPaise: Long = 0,
    /** Round-off in paise; positive means the customer pays a little more. */
    val roundOffPaise: Long = 0,
)

private data class PaymentInputs(
    val method: PaymentMethod = PaymentMethod.UPI_QR,
    val cash: String = "",
    val received: String = "",
)

@HiltViewModel
class CheckoutViewModel
    @Inject
    constructor(
        private val cartManager: CartManager,
        private val salesRepository: SalesRepository,
        private val storeProfileRepository: StoreProfileRepository,
        @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context? = null,
        private val paymentDrafts: com.kirana.fefoguard.data.repository.FormDraftRepository? = null,
        private val settings: com.kirana.fefoguard.data.repository.SettingsRepository? = null,
    ) : ViewModel() {
        private val paymentGate = kotlinx.coroutines.sync.Mutex()
        private var inputWrite: kotlinx.coroutines.Job? = null
        private var restoringPayment = paymentDrafts != null
        private var acceptedLoss: Long? = null
        private var pendingPayment: (() -> Unit)? = null
        private val inputs = MutableStateFlow(PaymentInputs(lastMethod()))
        private val working = MutableStateFlow(false)
        private val receipt = MutableStateFlow<CheckoutReceipt?>(null)
        private val error = MutableStateFlow<String?>(null)
        private val clearance = MutableStateFlow<Long?>(null)
        val heldBills = cartManager.heldBills

        private fun amount(
            value: String,
            fallback: Long,
        ): Long = if (value.isBlank()) fallback else Money.paise(value.toDouble())

        val uiState: StateFlow<CheckoutUiState> =
            combine(
                cartManager.cart,
                storeProfileRepository.getStoreProfile(),
                inputs,
                working,
                receipt,
                error,
                clearance,
                cartManager.error,
                cartManager.billDiscountPaise,
                settings?.roundOffMode() ?: kotlinx.coroutines.flow.flowOf(RoundOffMode.OFF),
            ) { values: Array<Any?> ->
                @Suppress("UNCHECKED_CAST")
                val lines = values[0] as List<CartLineItem>
                val profile = values[1] as StoreProfileEntity?
                val payment = values[2] as PaymentInputs
                val amounts =
                    BillMath.amounts(
                        lines.map { it.totalPaise },
                        (values[8] as Long).coerceAtMost(lines.sumOf { it.totalPaise }),
                        values[9] as RoundOffMode,
                    )
                val total = amounts.payablePaise
                val subtotal = lines.sumOf { it.subtotalPaise }
                val method = if (profile?.upiId.isNullOrBlank()) PaymentMethod.CASH else payment.method
                val cash =
                    runCatching {
                        when (method) {
                            PaymentMethod.CASH -> total
                            PaymentMethod.UPI_QR -> 0L
                            PaymentMethod.SPLIT -> amount(payment.cash, 0)
                        }
                    }.getOrDefault(-1)
                val received = runCatching { amount(payment.received, cash) }.getOrDefault(-1)
                CheckoutUiState(
                    lines,
                    Money.rupees(
                        subtotal,
                    ),
                    Money.rupees(subtotal - total),
                    Money.rupees(total),
                    profile,
                    method,
                    values[4] != null,
                    values[3] as Boolean,
                    values[4] as CheckoutReceipt?,
                    (
                        values[5]
                            ?: values[7]
                    ) as String?,
                    payment.cash,
                    payment.received,
                    cash,
                    total - cash,
                    (received - cash).coerceAtLeast(
                        0,
                    ),
                    values[6] as Long?,
                    amounts.billDiscountPaise,
                    amounts.roundOffPaise,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CheckoutUiState())

        init {
            if (paymentDrafts != null) {
                viewModelScope.launch {
                    cartManager.awaitReady()
                    cartManager.draftIds.collect { id ->
                        restoringPayment = true
                        try {
                            paymentGate.withLock {
                                val payload = paymentDrafts.load("payment:" + id)
                                inputs.value =
                                    if (payload == null) {
                                        PaymentInputs(lastMethod())
                                    } else {
                                        val json = org.json.JSONObject(payload)
                                        PaymentInputs(PaymentMethod.valueOf(json.getString("method")), json.getString("cash"), json.getString("received"))
                                    }
                            }
                        } catch (e: Exception) {
                            error.value = e.message
                        } finally {
                            restoringPayment = false
                        }
                    }
                }
            }

            viewModelScope.launch {
                cartManager.recoveredReceipt.collect { bill ->
                    if (bill != null) {
                        val lines =
                            com.kirana.fefoguard.data.repository.CartCodec.decode(
                                bill.linesJson,
                            )
                        val subtotal = Money.rupees(lines.sumOf { it.subtotalPaise })
                        receipt.value =
                            CheckoutReceipt(
                                bill.id,
                                lines,
                                subtotal,
                                subtotal - Money.rupees(bill.totalPaise),
                                Money.rupees(
                                    bill.totalPaise,
                                ),
                                PaymentMethod.valueOf(
                                    bill.paymentMethod,
                                ),
                                bill.receiptText.lineSequence().first(),
                                null,
                                bill.createdAt,
                                bill.receiptText,
                            )
                    }
                }
            }
        }

        /** Cash dominates at most counters, so a new bill starts on whatever the last bill was paid with. */
        private fun lastMethod(): PaymentMethod =
            runCatching { PaymentMethod.valueOf(appContext?.getSharedPreferences(PAYMENT_PREFS, 0)?.getString(LAST_METHOD, null).orEmpty()) }
                .getOrDefault(PaymentMethod.UPI_QR)
                .takeIf { it != PaymentMethod.SPLIT } ?: PaymentMethod.UPI_QR

        private fun rememberMethod(method: PaymentMethod) {
            val prefs = appContext?.getSharedPreferences(PAYMENT_PREFS, 0)
            if (method != PaymentMethod.SPLIT && prefs != null) prefs.edit { putString(LAST_METHOD, method.name) }
        }

        private fun setInputs(value: PaymentInputs) {
            if (working.value || restoringPayment) return
            inputs.value = value
            acceptedLoss = null
            clearance.value = null
            val id = cartManager.draftId
            inputWrite =
                viewModelScope.launch {
                    try {
                        paymentGate.withLock {
                            paymentDrafts?.save(
                                "payment:" + id,
                                org.json
                                    .JSONObject()
                                    .put("method", value.method.name)
                                    .put("cash", value.cash)
                                    .put("received", value.received)
                                    .toString(),
                                "PAYMENT",
                            )
                        }
                    } catch (e: Exception) {
                        error.value = e.message
                    }
                }
        }

        fun setPaymentMethod(method: PaymentMethod) = setInputs(inputs.value.copy(method = method))

        fun setCash(value: String) = setInputs(inputs.value.copy(cash = value))

        fun setReceived(value: String) = setInputs(inputs.value.copy(received = value))

        fun preparePayment(onReady: () -> Unit) {
            if (working.value || restoringPayment) return
            working.value = true
            error.value = null
            viewModelScope.launch {
                try {
                    inputWrite?.join()
                    val quote = salesRepository.quote(cartManager.cart.value, cartManager.billDiscountPaise.value)
                    val state = uiState.value
                    require(state.cashPaise in 0..quote.totalPaise) { "Cash portion must be between zero and the bill total" }
                    require(amount(inputs.value.received, state.cashPaise) >= state.cashPaise) { "Cash received is less than the cash portion" }
                    if (quote.lossPaise > 0 && acceptedLoss != quote.lossPaise) {
                        pendingPayment = onReady
                        clearance.value = quote.lossPaise
                    } else {
                        working.value = false
                        onReady()
                    }
                } catch (e: Exception) {
                    error.value = e.message
                } finally {
                    working.value = false
                }
            }
        }

        fun acceptClearance() {
            val action = pendingPayment
            if (action == null) {
                confirmCheckout(true)
                return
            }
            acceptedLoss = clearance.value
            clearance.value = null
            pendingPayment = null
            action()
        }

        fun updateQuantity(
            productId: Long,
            qty: Int,
        ) {
            if (!working.value) {
                viewModelScope.launch {
                    runCatching { cartManager.updateQuantity(productId, qty) }.onFailure {
                        error.value =
                            it.message
                    }
                }
            }
        }

        fun updateDiscount(
            productId: Long,
            percent: Double,
        ) {
            if (!working.value) cartManager.updateDiscount(productId, percent)
        }

        /** How many lines the last bill had, shown on an empty cart so the same basket is one tap away. */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val repeatableLines: StateFlow<Int> =
            cartManager.cart
                .mapLatest { cart -> if (cart.isEmpty()) runCatching { salesRepository.lastBillLines().size }.getOrDefault(0) else 0 }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

        fun repeatLastBill() {
            if (working.value) return
            viewModelScope.launch {
                runCatching {
                    val added = cartManager.repeat(salesRepository.lastBillLines())
                    check(added > 0) { "None of those items are in stock" }
                }.onFailure { error.value = it.message }
            }
        }

        private val _removedItem = MutableStateFlow<CartLineItem?>(null)

        /** The line just taken off the bill, offered for a few seconds so a wrong tap can be undone. */
        val removedItem: StateFlow<CartLineItem?> = _removedItem
        private var removedDraftId: String? = null
        private var removedExpiry: kotlinx.coroutines.Job? = null

        fun removeItem(productId: Long) {
            if (working.value) return
            val line = cartManager.cart.value.firstOrNull { it.product.id == productId }
            cartManager.removeItem(productId)
            if (line != null) {
                _removedItem.value = line
                removedDraftId = cartManager.draftId
                removedExpiry?.cancel()
                removedExpiry =
                    viewModelScope.launch {
                        kotlinx.coroutines.delay(UNDO_WINDOW_MILLIS)
                        _removedItem.value = null
                    }
            }
        }

        fun undoRemove() {
            val line = _removedItem.value ?: return
            _removedItem.value = null
            removedExpiry?.cancel()
            // Only put it back on the same bill; a held or switched bill is a different customer.
            if (!working.value && removedDraftId == cartManager.draftId) cartManager.restoreLine(line)
        }

        fun setBillDiscount(paise: Long) {
            if (!working.value) runCatching { cartManager.setBillDiscount(paise) }.onFailure { error.value = it.message }
        }

        fun adjustLine(
            productId: Long,
            lineOffPaise: Long,
            priceOverridePaise: Long?,
            reason: String,
        ) {
            if (!working.value) {
                runCatching { cartManager.adjustLine(productId, lineOffPaise, priceOverridePaise, reason) }.onFailure { error.value = it.message }
            }
        }

        fun hold() {
            if (!working.value) {
                viewModelScope.launch {
                    runCatching { cartManager.hold() }.onFailure {
                        error.value =
                            it.message
                    }
                }
            }
        }

        fun resume(id: String) {
            if (!working.value) {
                viewModelScope.launch {
                    runCatching { cartManager.resume(id) }.onFailure {
                        error.value =
                            it.message
                    }
                }
            }
        }

        fun discard(id: String) {
            if (!working.value) {
                viewModelScope.launch {
                    runCatching { cartManager.discard(id) }.onFailure {
                        error.value =
                            it.message
                    }
                }
            }
        }

        fun cancelClearance() {
            clearance.value = null
            pendingPayment = null
        }

        fun confirmCheckout(acceptLoss: Boolean = false) {
            if (working.value || restoringPayment || receipt.value != null) return
            working.value = true
            error.value = null
            viewModelScope.launch {
                try {
                    inputWrite?.join()
                    cartManager.commit { id, lines ->
                        val profile = storeProfileRepository.getStoreProfile().firstOrNull()
                        val payment = inputs.value
                        val method = if (profile?.upiId.isNullOrBlank()) PaymentMethod.CASH else payment.method
                        val quote = salesRepository.quote(lines, cartManager.billDiscountPaise.value)
                        if (quote.lossPaise > 0 &&
                            (acceptedLoss != quote.lossPaise && (!acceptLoss || clearance.value != quote.lossPaise))
                        ) {
                            clearance.value = quote.lossPaise
                            throw ClearanceRequired()
                        }
                        val cash =
                            when (method) {
                                PaymentMethod.CASH -> quote.totalPaise
                                PaymentMethod.UPI_QR -> 0L
                                PaymentMethod.SPLIT -> amount(payment.cash, 0)
                            }
                        require(cash in 0..quote.totalPaise) {
                            "Cash portion must be between zero and the bill total"
                        }
                        val received = amount(payment.received, cash)
                        require(received >= cash) { "Cash received is less than the cash portion" }
                        val upi = quote.totalPaise - cash
                        val subtotal = Money.rupees(lines.sumOf { it.subtotalPaise })
                        val total = Money.rupees(quote.totalPaise)
                        val timestamp = System.currentTimeMillis()
                        val localizedContext =
                            appContext?.let {
                                com.kirana.fefoguard.ui.util.AppLanguage
                                    .wrap(it)
                            }
                        val labels =
                            localizedContext?.let {
                                com.kirana.fefoguard.ui.util
                                    .receiptLabels(it)
                            } ?: com.kirana.fefoguard.domain.engine
                                .ReceiptLabels()
                        val store = profile?.storeName?.takeIf { it.isNotBlank() } ?: "Kirana Store"
                        val text =
                            com.kirana.fefoguard.domain.engine.ReceiptFormatter.format(
                                store,
                                id,
                                timestamp,
                                lines,
                                cash,
                                upi,
                                received - cash,
                                labels,
                                profile?.phone,
                                quote.billDiscountPaise,
                                quote.roundOffPaise,
                            )
                        salesRepository.checkout(
                            lines,
                            CheckoutEntity(
                                id,
                                "",
                                method.name,
                                quote.totalPaise,
                                text,
                                timestamp,
                                cashPaise = cash,
                                upiPaise = upi,
                                acceptedLossPaise = if (acceptLoss || acceptedLoss == quote.lossPaise) quote.lossPaise else 0,
                                billDiscountPaise = quote.billDiscountPaise,
                                roundOffPaise = quote.roundOffPaise,
                            ),
                        )
                        rememberMethod(method)
                        receipt.value =
                            CheckoutReceipt(id, lines.toList(), subtotal, subtotal - total, total, method, store, profile?.gstNumber, timestamp, text, Money.rupees(quote.billDiscountPaise), Money.rupees(quote.roundOffPaise))
                        clearance.value = null
                    }
                } catch (_: ClearanceRequired) {
                    // The preserved draft is shown again after the operator acknowledges the loss.
                } catch (
                    e: Exception,
                ) {
                    error.value = e.message ?: "Failed to checkout"
                } finally {
                    working.value = false
                }
            }
        }

        private class ClearanceRequired : Exception()

        fun dismissError() {
            error.value = null
            cartManager.error.value = null
        }

        fun clearCart() {
            if (!working.value) cartManager.clear()
        }

        fun dismissCheckout() {
            receipt.value = null
            error.value = null
            clearance.value = null
            cartManager.recoveredReceipt.value =
                null
            inputs.value = PaymentInputs(lastMethod())
        }
    }

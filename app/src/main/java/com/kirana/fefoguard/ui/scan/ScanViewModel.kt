package com.kirana.fefoguard.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.BillMath
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.domain.repository.SalesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ScanMode {
    NONE,
    ADD,
    SELL,
    ADJUST,

    /** Scan to see a price and what is in stock, without touching the bill. */
    PRICE,
}

data class PriceCheck(
    val product: ProductEntity,
    val stock: Int,
)

data class ScanUiState(
    // Selling is what the counter does all day, so Scan opens ready to bill.
    val scanMode: ScanMode = ScanMode.SELL,
    val confirmSaleBatch: BatchWithProduct? = null,
    val notFoundMessage: String? = null,
    /** Set with "Product not found." so the screen can offer to add that barcode as a product. */
    val notFoundBarcode: String? = null,
    /** Bumped on every message so the screen reacts again when the same text repeats. */
    val messageSeq: Int = 0,
    /** True when [notFoundMessage] reports an item added to the bill; the screen reads this, not the text. */
    val messageIsSuccess: Boolean = false,
    val priceCheck: PriceCheck? = null,
    val cart: List<CartLineItem> = emptyList(),
)

@HiltViewModel
class ScanViewModel
    @Inject
    constructor(
        private val productRepository: ProductRepository,
        private val salesRepository: SalesRepository,
        private val cartManager: CartManager,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ScanUiState())
        val uiState: StateFlow<ScanUiState> =
            combine(_uiState, cartManager.cart) { state, cart ->
                state.copy(cart = cart)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanUiState())

        /** Pinned items first, then what sold most recently, so the counter never needs a barcode for them. */
        val quickItems: StateFlow<List<ProductEntity>> =
            combine(productRepository.searchProducts(""), salesRepository.getRecentSales(500)) { products, sales ->
                val soldCounts =
                    sales
                        .filter { it.quantity > 0 }
                        .groupingBy { it.productId }
                        .eachCount()
                val favourites = products.filter { it.favourite }
                val frequent =
                    products
                        .filter { !it.favourite && soldCounts.containsKey(it.id) }
                        .sortedByDescending { soldCounts[it.id] }
                (favourites + frequent).take(12)
            }.catch { emit(emptyList()) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        private fun post(
            message: String?,
            barcode: String? = null,
            success: Boolean = false,
        ) {
            _uiState.value =
                _uiState.value.copy(
                    notFoundMessage = message,
                    notFoundBarcode = barcode,
                    messageIsSuccess = success,
                    messageSeq = _uiState.value.messageSeq + 1,
                )
        }

        private fun added(
            product: ProductEntity,
            quantity: Int,
        ) = "Added " + Quantities.format(quantity, product.unitScale) + " " + product.unit + " " + product.name + " to Cart"

        /** Adds [quantity] base units of a no-barcode item straight to the bill. */
        fun addQuick(
            product: ProductEntity,
            quantity: Int,
        ) {
            viewModelScope.launch {
                runCatching { cartManager.addItem(product, quantity) }
                    .onSuccess { post(added(product, quantity), success = true) }
                    .onFailure { post(it.message) }
            }
        }

        /** "Give me Rs20 of sugar": the most the amount buys, as base units, added to the bill. */
        fun addByAmount(
            product: ProductEntity,
            amountText: String,
        ) {
            viewModelScope.launch {
                runCatching {
                    val amount = Money.paise(amountText.trim().toDouble())
                    val (quantity, _) = BillMath.quantityForAmount(amount, Money.paise(product.sellingPrice), product.unitScale)
                    cartManager.addItem(product, quantity)
                    post(added(product, quantity), success = true)
                }.onFailure { post(it.message) }
            }
        }

        private var lastScannedBarcode: String? = null
        private var isProcessingScan = false

        fun setScanMode(mode: ScanMode) {
            _uiState.value =
                _uiState.value.copy(
                    scanMode = mode,
                    confirmSaleBatch = null,
                    notFoundMessage = null,
                    notFoundBarcode = null,
                    priceCheck = null,
                )
            lastScannedBarcode = null
        }

        fun clearMessages() {
            _uiState.value = _uiState.value.copy(notFoundMessage = null, notFoundBarcode = null, messageIsSuccess = false)
        }

        fun onBarcodeDetected(
            barcode: String,
            navigateToAdd: (String) -> Unit,
            navigateToAdjust: (String) -> Unit,
        ) {
            if (barcode.isBlank()) {
                if (!isProcessingScan) lastScannedBarcode = null
                return
            }
            if (isProcessingScan || barcode == lastScannedBarcode) return

            val currentMode = _uiState.value.scanMode

            if (currentMode != ScanMode.SELL && currentMode != ScanMode.PRICE) {
                _uiState.value = _uiState.value.copy(scanMode = ScanMode.NONE) // turn off scanner for non-continuous modes
            }

            when (currentMode) {
                ScanMode.ADD -> {
                    navigateToAdd(barcode)
                }
                ScanMode.ADJUST -> {
                    navigateToAdjust(barcode)
                }
                ScanMode.SELL -> {
                    isProcessingScan = true
                    lastScannedBarcode = barcode
                    viewModelScope.launch {
                        try {
                            val product = productRepository.getProductByBarcode(barcode)
                            if (product == null) {
                                post("Product not found.", barcode)
                            } else {
                                // Check if there's enough active stock
                                val activeBatches =
                                    productRepository.getActiveBatchesForProduct(
                                        product.id,
                                    )
                                val availableStock = cartManager.getAvailableStock(product.id)

                                // Check how many we already have in cart
                                val cartQty =
                                    cartManager.cart.value
                                        .find {
                                            it.product.id == product.id
                                        }?.quantity
                                        ?: 0

                                if (availableStock > cartQty) {
                                    cartManager.addItem(product, product.packSize)
                                    post(added(product, minOf(product.packSize, availableStock - cartQty)), success = true)
                                } else {
                                    post("Not enough stock for ${product.name}")
                                }
                            }
                        } catch (e: Exception) {
                            post(e.message)
                        } finally {
                            isProcessingScan = false
                        }
                    }
                }
                ScanMode.PRICE -> {
                    isProcessingScan = true
                    lastScannedBarcode = barcode
                    viewModelScope.launch {
                        try {
                            val product = productRepository.getProductByBarcode(barcode)
                            if (product == null) {
                                post("Product not found.", barcode)
                            } else {
                                _uiState.value = _uiState.value.copy(priceCheck = PriceCheck(product, cartManager.getAvailableStock(product.id)))
                            }
                        } catch (e: Exception) {
                            post(e.message)
                        } finally {
                            isProcessingScan = false
                        }
                    }
                }
                ScanMode.NONE -> {}
            }
        }
    }

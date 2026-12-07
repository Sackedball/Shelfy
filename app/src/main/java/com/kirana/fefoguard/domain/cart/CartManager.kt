package com.kirana.fefoguard.domain.cart

import com.kirana.fefoguard.data.local.entity.CheckoutEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.repository.CartCodec
import com.kirana.fefoguard.data.repository.DraftRepository
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.repository.ProductRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class CartLineItem(
    val product: ProductEntity,
    val quantity: Int,
    val discountPercent: Double = 0.0,
    val maxStock: Int = Int.MAX_VALUE,
    /** Rupees knocked off this whole line, in paise. */
    val lineOffPaise: Long = 0,
    /** A different selling price for this bill only (paise per unit). Null means the shelf price. */
    val priceOverridePaise: Long? = null,
    val overrideReason: String = "",
) {
    /** Selling price per unit after any override or percent discount. */
    val unitPrice: Double get() =
        priceOverridePaise?.let { Money.rupees(it) }
            ?: Money.discountedUnit(product.sellingPrice, discountPercent)
    val totalPaise: Long get() =
        (Money.linePaise(unitPrice, quantity, product.unitScale) - lineOffPaise).coerceAtLeast(0)
    val subtotalPaise: Long get() =
        Money.linePaise(
            product.sellingPrice,
            quantity,
            product.unitScale,
        )
}

@Singleton
class CartManager
    @Inject
    constructor(
        private val productRepository: ProductRepository,
        private val drafts: DraftRepository? = null,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val gate = Mutex()
        private val ready = CompletableDeferred<Unit>()
        private val _cart = MutableStateFlow<List<CartLineItem>>(emptyList())
        val cart = _cart.asStateFlow()
        private val mutableBillDiscountPaise = MutableStateFlow(0L)

        /** Whole-bill discount in paise, kept with the draft so it survives hold, resume and a restart. */
        val billDiscountPaise = mutableBillDiscountPaise.asStateFlow()
        val heldBills = drafts?.observe() ?: flowOf(emptyList())
        val error = MutableStateFlow<String?>(null)
        val busy = MutableStateFlow(false)
        val recoveredReceipt = MutableStateFlow<CheckoutEntity?>(null)
        private val currentDraftId = MutableStateFlow(UUID.randomUUID().toString())
        val draftIds = currentDraftId.asStateFlow()
        var draftId: String
            get() = currentDraftId.value
            private set(value) {
                currentDraftId.value = value
            }

        suspend fun awaitReady() {
            ready.await()
        }

        init {
            if (drafts == null) {
                ready.complete(Unit)
            } else {
                scope.launch {
                    try {
                        drafts.active()?.let { draft ->
                            val paid = drafts.bill(draft.id)
                            if (paid != null) {
                                recoveredReceipt.value = paid
                                drafts.delete(draft.id)
                            } else {
                                val decoded = runCatching { CartCodec.decode(draft.payload) }
                                if (decoded.isSuccess) {
                                    draftId = draft.id
                                    _cart.value = refreshed(decoded.getOrThrow())
                                    mutableBillDiscountPaise.value = draft.billDiscountPaise
                                } else {
                                    // Unreadable draft: set it aside (kept, not deleted) so billing can continue.
                                    drafts.quarantine(draft)
                                    error.value = "Unfinished bill could not be recovered"
                                }
                            }
                        }
                        ready.complete(Unit)
                    } catch (e: Exception) {
                        error.value = e.message
                        ready.completeExceptionally(e)
                    }
                }
            }
        }

        private suspend fun edit(transform: suspend (List<CartLineItem>) -> List<CartLineItem>) {
            ready.await()
            gate.withLock {
                check(!busy.value) { "Checkout is in progress" }
                val next = transform(_cart.value)
                val discount = mutableBillDiscountPaise.value.coerceAtMost(next.sumOf { it.totalPaise })
                drafts?.save(draftId, next, "ACTIVE", discount)
                _cart.value = next
                mutableBillDiscountPaise.value = discount
            }
        }

        suspend fun addItem(
            product: ProductEntity,
            quantity: Int,
            discountPercent: Double = 0.0,
        ) = edit { items ->
            require(quantity > 0)
            Money.discountedUnit(product.sellingPrice, discountPercent)
            val stock = getAvailableStock(product.id)
            require(stock > 0) { "No unexpired stock available" }
            val existing = items.firstOrNull { it.product.id == product.id }
            val count = minOf((existing?.quantity ?: 0).toLong() + quantity, stock.toLong()).toInt()
            val percent = if (discountPercent == 0.0 && existing != null) existing.discountPercent else discountPercent
            // Keep the cashier's line-off, price override and reason when the same item is scanned again.
            val line =
                existing?.copy(product = product, quantity = count, discountPercent = percent, maxStock = stock)
                    ?: CartLineItem(product, count, percent, stock)
            items.filterNot { it.product.id == product.id } + line
        }

        suspend fun updateQuantity(
            productId: Long,
            newQuantity: Int,
        ) = edit { items ->
            val stock = getAvailableStock(productId)
            items.mapNotNull {
                if (it.product.id !=
                    productId
                ) {
                    it
                } else if (stock == 0 || newQuantity <= 0) {
                    null
                } else {
                    it.copy(quantity = newQuantity.coerceAtMost(stock), maxStock = stock)
                }
            }
        }

        private fun editAsync(transform: (List<CartLineItem>) -> List<CartLineItem>) {
            if (drafts == null) {
                check(!busy.value)
                _cart.value = transform(_cart.value)
                return
            }
            scope.launch {
                runCatching { edit { transform(it) } }.onFailure { error.value = it.message }
            }
        }

        fun updateDiscount(
            productId: Long,
            percent: Double,
        ) {
            require(percent.isFinite() && percent in 0.0..100.0)
            editAsync { rows ->
                rows.map {
                    if (it.product.id ==
                        productId
                    ) {
                        it.copy(discountPercent = percent)
                    } else {
                        it
                    }
                }
            }
        }

        /** Sets the rupees taken off the whole bill. It can never exceed what the lines add up to. */
        fun setBillDiscount(paise: Long) {
            require(paise >= 0) { "Discount cannot be negative" }
            editAsync { rows ->
                require(paise <= rows.sumOf { it.totalPaise }) { "Discount cannot exceed the bill" }
                mutableBillDiscountPaise.value = paise
                rows
            }
        }

        /** Replaces this line's price (with a reason) or takes rupees off the line. A null price clears the override. */
        fun adjustLine(
            productId: Long,
            lineOffPaise: Long,
            priceOverridePaise: Long?,
            reason: String,
        ) {
            require(lineOffPaise >= 0 && (priceOverridePaise ?: 0) >= 0) { "Amounts cannot be negative" }
            require(priceOverridePaise == null || reason.isNotBlank()) { "Enter a reason for the new price" }
            editAsync { rows ->
                rows.map {
                    if (it.product.id != productId) {
                        it
                    } else {
                        val next =
                            it.copy(
                                lineOffPaise = lineOffPaise,
                                priceOverridePaise = priceOverridePaise,
                                overrideReason = if (priceOverridePaise == null) "" else reason.trim(),
                            )
                        require(lineOffPaise <= Money.linePaise(next.unitPrice, next.quantity, next.product.unitScale)) {
                            "Discount cannot exceed the line"
                        }
                        next
                    }
                }
            }
        }

        fun removeItem(productId: Long) =
            editAsync { rows ->
                rows.filterNot {
                    it.product.id ==
                        productId
                }
            }

        /**
         * Adds each of [lines] to the bill at the current shelf price, as many as are in stock. Discounts and
         * overrides from the earlier bill are not carried over. Returns how many lines went in; one that is
         * out of stock or gone is skipped so the rest still go through.
         */
        suspend fun repeat(lines: List<CartLineItem>): Int {
            var added = 0
            lines.forEach { line ->
                val product = productRepository.getProductById(line.product.id) ?: return@forEach
                val stock = getAvailableStock(product.id)
                if (stock > 0) {
                    runCatching { addItem(product, minOf(line.quantity.toLong(), stock.toLong()).toInt()) }.onSuccess { added++ }
                }
            }
            return added
        }

        /** Puts a line back exactly as it was (discount, override and all), unless the product was re-added since. */
        fun restoreLine(line: CartLineItem) = editAsync { rows -> if (rows.any { it.product.id == line.product.id }) rows else rows + line }

        fun clear() = editAsync { emptyList() }

        suspend fun hold() {
            ready.await()
            gate.withLock {
                check(!busy.value)
                drafts?.save(draftId, _cart.value, "HELD", mutableBillDiscountPaise.value)
                draftId = UUID.randomUUID().toString()
                _cart.value = emptyList()
                mutableBillDiscountPaise.value = 0
            }
        }

        suspend fun resume(id: String) {
            ready.await()
            gate.withLock {
                check(!busy.value)
                val target = requireNotNull(drafts?.get(id))
                val lines = refreshed(CartCodec.decode(target.payload))
                drafts.switch(draftId, _cart.value, target, mutableBillDiscountPaise.value)
                draftId = id
                _cart.value = lines
                mutableBillDiscountPaise.value = target.billDiscountPaise
            }
        }

        suspend fun discard(id: String) {
            ready.await()
            gate.withLock {
                check(!busy.value)
                drafts?.delete(id)
                if (id ==
                    draftId
                ) {
                    draftId = UUID.randomUUID().toString()
                    _cart.value = emptyList()
                    mutableBillDiscountPaise.value = 0
                }
            }
        }

        suspend fun commit(block: suspend (String, List<CartLineItem>) -> Unit) {
            ready.await()
            gate.withLock {
                check(!busy.value)
                busy.value = true
                try {
                    val lines = _cart.value
                    require(lines.isNotEmpty()) { "Cart is empty" }
                    block(draftId, lines)
                    drafts?.delete(draftId)
                    draftId = UUID.randomUUID().toString()
                    _cart.value = emptyList()
                    mutableBillDiscountPaise.value = 0
                } finally {
                    busy.value = false
                }
            }
        }

        /**
         * A held or recovered bill stores the product as it was when saved. Reload each product so the line
         * carries today's shelf price and stock; otherwise billing fails with "Product price changed". The
         * cashier's discount, line-off and price override are kept, and quantity is capped at what is in stock.
         * A product that no longer exists, or has no sellable stock, is left as it was so checkout reports it.
         */
        private suspend fun refreshed(lines: List<CartLineItem>): List<CartLineItem> =
            lines.map { line ->
                val product = productRepository.getProductById(line.product.id) ?: return@map line
                val stock = getAvailableStock(product.id)
                if (stock <= 0) {
                    line.copy(product = product)
                } else {
                    line.copy(
                        product = product,
                        quantity = minOf(line.quantity.toLong(), stock.toLong()).toInt(),
                        maxStock = stock,
                    )
                }
            }

        suspend fun getAvailableStock(productId: Long): Int {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            return productRepository
                .getActiveBatchesForProduct(productId)
                .filter {
                    it.expiryDate >
                        today &&
                        it.quantity > 0
                }.sumOf { it.quantity.toLong() }
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        }
    }

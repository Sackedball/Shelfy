package com.kirana.fefoguard.ui.inventory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.BatchAnalysis
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.domain.engine.FefoEngine
import com.kirana.fefoguard.domain.repository.AdjustmentRepository
import com.kirana.fefoguard.domain.repository.ProductRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import javax.inject.Inject

/** Everything the Inventory list shows once the first read has finished. */
data class InventoryListData(
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val selectedStatus: BatchStatusTier? = null,
    val batches: List<Pair<BatchWithProduct, BatchAnalysis>> = emptyList(),
    val availableCategories: List<String> = emptyList(),
    val selectedProductBatches: List<Pair<BatchWithProduct, BatchAnalysis>>? = null,
    val cart: List<CartLineItem> = emptyList(),
    /** Expired lots still counted as stock, and what they cost; offered for a one-tap write-off. */
    val expiredLots: Int = 0,
    val expiredCostRupees: Double = 0.0,
)

/**
 * What the Inventory screen is showing. [Loading] is before the first read; [Empty] is a store with no stock
 * at all; [Success] has stock, and its list can still be empty when the search or a filter matches nothing.
 */
sealed interface InventoryUiState {
    data object Loading : InventoryUiState

    data class Empty(
        val data: InventoryListData,
    ) : InventoryUiState

    data class Success(
        val data: InventoryListData,
    ) : InventoryUiState
}

/** The list contents of a loaded state, or null while loading. */
val InventoryUiState.listData: InventoryListData?
    get() =
        when (this) {
            InventoryUiState.Loading -> null
            is InventoryUiState.Empty -> data
            is InventoryUiState.Success -> data
        }

private data class Listing(
    val data: InventoryListData,
    val storeIsEmpty: Boolean,
)

private data class FilterState(
    val query: String,
    val category: String?,
    val status: BatchStatusTier?,
    val selectedProductId: Long?,
)

@HiltViewModel
class InventoryViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val productRepository: ProductRepository,
        private val cartManager: CartManager,
        private val adjustmentRepository: AdjustmentRepository,
    ) : ViewModel() {
        private val _error = MutableStateFlow<String?>(null)
        val error = _error.asStateFlow()

        fun dismissError() {
            _error.value = null
        }

        private val searchQueryState = MutableStateFlow("")
        private val selectedCategoryState = MutableStateFlow<String?>(null)

        // Read the filter from navigation argument
        private val initialFilter = savedStateHandle.get<String>("filter")
        private val selectedStatusState =
            MutableStateFlow<BatchStatusTier?>(
                initialFilter?.let { filterString ->
                    try {
                        BatchStatusTier.valueOf(filterString)
                    } catch (e: Exception) {
                        null
                    }
                },
            )

        private val selectedProductIdState = MutableStateFlow<Long?>(null)

        private val activeBatches = productRepository.getHomeDashboardData()
        private val categories = productRepository.getDistinctCategories()

        private val filterStateFlow =
            combine(
                searchQueryState,
                selectedCategoryState,
                selectedStatusState,
                selectedProductIdState,
            ) { q, c, s, p ->
                FilterState(q, c, s, p)
            }

        // The filtering and sorting is the costly part, so the cart is merged in afterwards: adding an item to the
        // bill no longer re-filters and re-sorts every lot.
        private val listState: Flow<Listing> =
            combine(
                filterStateFlow,
                activeBatches,
                categories,
            ) { filterState, rawBatches, allCategories ->

                val analyzedBatches = rawBatches.batchesWithAnalysis
                val expired = analyzedBatches.filter { it.second.status == BatchStatusTier.EXPIRED && it.first.batch.quantity > 0 }

                // Apply filters
                val filtered =
                    analyzedBatches.filter { (bwp, analysis) ->
                        val matchesQuery =
                            filterState.query.isBlank() ||
                                bwp.product.name.contains(filterState.query, ignoreCase = true) ||
                                bwp.product.alias.contains(filterState.query, ignoreCase = true) ||
                                bwp.product.barcode.contains(filterState.query, ignoreCase = true)

                        val matchesCategory =
                            filterState.category == null || bwp.product.category == filterState.category
                        val matchesStatus = filterState.status == null || analysis.status == filterState.status

                        matchesQuery && matchesCategory && matchesStatus
                    }

                val selectedBatches =
                    if (filterState.selectedProductId != null) {
                        analyzedBatches
                            .filter { it.first.product.id == filterState.selectedProductId }
                            .sortedBy { it.second.daysLeft }
                    } else {
                        null
                    }

                val data =
                    InventoryListData(
                        searchQuery = filterState.query,
                        selectedCategory = filterState.category,
                        selectedStatus = filterState.status,
                        batches = filtered.sortedBy { it.second.daysLeft },
                        availableCategories = allCategories,
                        selectedProductBatches = selectedBatches,
                        expiredLots = expired.size,
                        expiredCostRupees =
                            expired.sumOf {
                                it.first.batch.quantity * (it.first.batch.unitCost ?: it.first.product.purchasePrice) / it.first.product.unitScale
                            },
                    )
                Listing(data, storeIsEmpty = rawBatches.productCount == 0 && analyzedBatches.isEmpty())
            }

        val uiState: StateFlow<InventoryUiState> =
            combine(listState, cartManager.cart) { listing, cartList ->
                val data = listing.data.copy(cart = cartList)
                if (listing.storeIsEmpty) InventoryUiState.Empty(data) else InventoryUiState.Success(data)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = InventoryUiState.Loading,
            )

        fun onSearchQueryChanged(query: String) {
            searchQueryState.value = query
        }

        fun onCategorySelected(category: String?) {
            selectedCategoryState.value = category
        }

        fun onStatusSelected(status: BatchStatusTier?) {
            selectedStatusState.value = status
        }

        private var writingOff = false

        /** Clears every expired lot as spoiled. A second tap while it runs does nothing. */
        fun writeOffExpired() {
            if (writingOff) return
            writingOff = true
            viewModelScope.launch {
                try {
                    adjustmentRepository.writeOffExpired()
                } catch (e: Exception) {
                    _error.value = e.message
                } finally {
                    writingOff = false
                }
            }
        }

        fun clearFilters() {
            searchQueryState.value = ""
            selectedCategoryState.value = null
            selectedStatusState.value = null
        }

        fun onProductSelected(productId: Long?) {
            selectedProductIdState.value = productId
        }

        fun addToCart(
            product: ProductEntity,
            quantity: Int = product.packSize,
            onAdded: () -> Unit = {
            },
        ) {
            viewModelScope.launch {
                runCatching {
                    cartManager.addItem(product, quantity)
                    onAdded()
                }.onFailure {
                    _error.value =
                        it.message
                }
            }
        }
    }

package com.kirana.fefoguard.ui.scan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.repository.AdjustmentRepository
import com.kirana.fefoguard.domain.repository.ProductRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdjustmentFormState(
    val barcode: String = "",
    val product: ProductEntity? = null,
    val batches: List<InventoryBatchEntity> = emptyList(),
    val selectedBatchId: Long? = null,
    val type: AdjustmentType = AdjustmentType.DAMAGED,
    val quantity: String = "",
    val notes: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val success: Boolean = false,
    val isSaving: Boolean = false,
)

@HiltViewModel
class AdjustmentFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val productRepository: ProductRepository,
        private val adjustmentRepository: AdjustmentRepository,
    ) : ViewModel() {
        private val barcodeArg = savedStateHandle.get<String>("barcode")

        private val _uiState = MutableStateFlow(AdjustmentFormState(barcode = barcodeArg ?: ""))
        val uiState: StateFlow<AdjustmentFormState> = _uiState.asStateFlow()

        init {
            if (!barcodeArg.isNullOrBlank()) {
                loadProduct(barcodeArg)
            }
        }

        fun updateBarcode(barcode: String) {
            _uiState.value = _uiState.value.copy(barcode = barcode)
        }

        fun searchBarcode() {
            val bc = _uiState.value.barcode
            if (bc.isNotBlank()) {
                loadProduct(bc)
            }
        }

        private fun loadProduct(barcode: String) {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            viewModelScope.launch {
                val product = productRepository.getProductByBarcode(barcode)
                if (product != null) {
                    val activeBatches = productRepository.getActiveBatchesForProduct(product.id)
                    _uiState.value =
                        _uiState.value.copy(
                            product = product,
                            batches = activeBatches,
                            selectedBatchId = activeBatches.firstOrNull()?.id,
                            isLoading = false,
                        )
                } else {
                    _uiState.value =
                        _uiState.value.copy(
                            product = null,
                            batches = emptyList(),
                            selectedBatchId = null,
                            error = "Product not found",
                            isLoading = false,
                        )
                }
            }
        }

        fun updateForm(
            selectedBatchId: Long? = _uiState.value.selectedBatchId,
            type: AdjustmentType = _uiState.value.type,
            quantity: String = _uiState.value.quantity,
            notes: String = _uiState.value.notes,
        ) {
            _uiState.value =
                _uiState.value.copy(
                    selectedBatchId = selectedBatchId,
                    type = type,
                    quantity = quantity,
                    notes = notes,
                    error = null,
                )
        }

        fun save() {
            val state = _uiState.value
            if (state.isSaving || state.success) return
            if (state.product == null) {
                _uiState.value =
                    state.copy(error = "Please scan or enter a valid product barcode first.")
                return
            }
            if (state.selectedBatchId == null) {
                _uiState.value = state.copy(error = "Please select a batch.")
                return
            }

            val qty =
                runCatching {
                    com.kirana.fefoguard.domain.engine.Quantities.parse(
                        state.quantity,
                        state.product.unitScale,
                    )
                }.getOrNull()
            if (qty == null || qty <= 0) {
                _uiState.value = state.copy(error = "Quantity must be a positive integer.")
                return
            }

            _uiState.value = state.copy(isSaving = true)
            viewModelScope.launch {
                try {
                    adjustmentRepository.recordAdjustment(
                        productId = state.product.id,
                        batchId = state.selectedBatchId,
                        type = state.type,
                        quantity = qty,
                        notes = state.notes.ifBlank { null },
                    )
                    _uiState.value = state.copy(success = true)
                } catch (e: Exception) {
                    _uiState.value = state.copy(error = e.message ?: "Failed to record adjustment.")
                }
            }
        }
    }

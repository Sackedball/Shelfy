package com.kirana.fefoguard.ui.scan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.repository.FormDraftRepository
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.domain.repository.ProductRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject

data class ProductFormState(
    val barcode: String = "",
    val name: String = "",
    val category: String = "",
    val purchasePrice: String = "",
    val sellingPrice: String = "",
    val minStockLevel: String = "5",
    val quantity: String = "",
    val expiryDate: String = "",
    val isRestockMode: Boolean = false,
    val isBarcodeReadOnly: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
    val success: Boolean = false,
    val isSaving: Boolean = false,
    val editMode: Boolean = false,
    val unit: String = "PCS",
    val packSize: String = "1",
    val expiryTracked: Boolean = true,
    val alias: String = "",
    val mrp: String = "",
    val favourite: Boolean = false,
)

@HiltViewModel
class ProductFormViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val productRepository: ProductRepository,
        private val drafts: FormDraftRepository? = null,
    ) : ViewModel() {
        private val barcodeArg = savedStateHandle.get<String>("barcode")
        private val editMode = savedStateHandle.get<String>("edit") == "true"
        private val draftKey = "receive:" + barcodeArg.orEmpty()
        private val gate = Mutex()
        private var operationId = UUID.randomUUID().toString()
        private var existing: ProductEntity? = null
        private val _uiState =
            MutableStateFlow(ProductFormState(barcode = barcodeArg.orEmpty(), editMode = editMode))
        val uiState = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                try {
                    existing =
                        barcodeArg
                            ?.takeIf {
                                it.isNotBlank()
                            }?.let { productRepository.getProductByBarcode(it) }
                    existing?.let { p ->
                        _uiState.value =
                            _uiState.value.copy(
                                name = p.name,
                                category = p.category,
                                purchasePrice = p.purchasePrice.toString(),
                                sellingPrice = p.sellingPrice.toString(),
                                minStockLevel =
                                    Quantities.format(
                                        p.minStockLevel,
                                        p.unitScale,
                                    ),
                                unit = p.unit,
                                packSize =
                                    Quantities.format(
                                        p.packSize,
                                        p.unitScale,
                                    ),
                                expiryTracked = p.expiryTracked,
                                alias = p.alias,
                                mrp = p.mrp?.toString().orEmpty(),
                                favourite = p.favourite,
                                isRestockMode = !editMode,
                                isBarcodeReadOnly = !editMode,
                            )
                    }
                    if (existing == null &&
                        !barcodeArg.isNullOrBlank()
                    ) {
                        _uiState.value =
                            _uiState.value.copy(isBarcodeReadOnly = true)
                    }
                    if (!editMode) {
                        drafts?.load(draftKey)?.let { raw ->
                            val r = JSONObject(raw)
                            operationId = r.getString("operationId")
                            _uiState.value =
                                _uiState.value.copy(
                                    barcode =
                                        r.getString(
                                            "barcode",
                                        ),
                                    name = r.getString("name"),
                                    category = r.getString("category"),
                                    purchasePrice =
                                        r.getString(
                                            "cost",
                                        ),
                                    sellingPrice =
                                        r.getString(
                                            "price",
                                        ),
                                    minStockLevel = r.getString("minimum"),
                                    quantity =
                                        r.getString(
                                            "quantity",
                                        ),
                                    expiryDate = r.getString("expiry"),
                                    unit = r.getString("unit"),
                                    packSize =
                                        r.getString(
                                            "pack",
                                        ),
                                    expiryTracked = r.getBoolean("tracked"),
                                    alias = r.optString("alias", ""),
                                    mrp = r.optString("mrp", ""),
                                )
                        }
                    }
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(error = e.message)
                }
                _uiState.value = _uiState.value.copy(isLoading = false)
            }
        }

        fun updateField(
            barcode: String = _uiState.value.barcode,
            name: String = _uiState.value.name,
            category: String = _uiState.value.category,
            purchasePrice: String = _uiState.value.purchasePrice,
            sellingPrice: String = _uiState.value.sellingPrice,
            minStockLevel: String = _uiState.value.minStockLevel,
            quantity: String = _uiState.value.quantity,
            expiryDate: String = _uiState.value.expiryDate,
            unit: String = _uiState.value.unit,
            packSize: String = _uiState.value.packSize,
            expiryTracked: Boolean = _uiState.value.expiryTracked,
            alias: String = _uiState.value.alias,
            mrp: String = _uiState.value.mrp,
            favourite: Boolean = _uiState.value.favourite,
        ) {
            if (_uiState.value.isSaving) return
            val state =
                _uiState.value.copy(
                    barcode = barcode,
                    name = name,
                    category = category,
                    purchasePrice = purchasePrice,
                    sellingPrice = sellingPrice,
                    minStockLevel = minStockLevel,
                    quantity = quantity,
                    expiryDate = expiryDate,
                    unit = unit,
                    packSize = packSize,
                    expiryTracked = expiryTracked,
                    alias = alias,
                    mrp = mrp,
                    favourite = favourite,
                    error = null,
                )
            _uiState.value = state
            if (!editMode &&
                drafts != null
            ) {
                viewModelScope.launch {
                    gate.withLock {
                        runCatching { persist(state) }.onFailure {
                            _uiState.value =
                                _uiState.value.copy(error = it.message)
                        }
                    }
                }
            }
        }

        private suspend fun persist(s: ProductFormState) {
            drafts?.save(
                draftKey,
                JSONObject()
                    .put(
                        "operationId",
                        operationId,
                    ).put("barcode", s.barcode)
                    .put("name", s.name)
                    .put(
                        "category",
                        s.category,
                    ).put(
                        "cost",
                        s.purchasePrice,
                    ).put("price", s.sellingPrice)
                    .put("minimum", s.minStockLevel)
                    .put(
                        "quantity",
                        s.quantity,
                    ).put(
                        "expiry",
                        s.expiryDate,
                    ).put(
                        "unit",
                        s.unit,
                    ).put("pack", s.packSize)
                    .put("tracked", s.expiryTracked)
                    .put("alias", s.alias)
                    .put("mrp", s.mrp)
                    .toString(),
            )
        }

        fun save() {
            val s = _uiState.value
            if (s.isSaving || s.success || s.isLoading) return
            _uiState.value = s.copy(isSaving = true, error = null)
            viewModelScope.launch {
                gate.withLock {
                    try {
                        require(s.name.isNotBlank()) { "Enter a product name" }
                        val scale = if (s.unit == "PCS") 1 else 1000
                        val cost = s.purchasePrice.toDouble()
                        val price = s.sellingPrice.toDouble()
                        require(cost.isFinite() && price.isFinite() && cost >= 0 && price >= 0)
                        val minimum =
                            if (s.minStockLevel.toBigDecimal().signum() ==
                                0
                            ) {
                                0
                            } else {
                                Quantities.parse(s.minStockLevel, scale)
                            }
                        val pack = Quantities.parse(s.packSize, scale)
                        val mrp =
                            s.mrp
                                .trim()
                                .takeIf { it.isNotEmpty() }
                                ?.toDouble()
                        require(mrp == null || (mrp.isFinite() && mrp > 0)) { "Enter a valid MRP or leave it empty" }
                        val alias = s.alias.trim()
                        val barcode = s.barcode.trim().ifBlank { "LOCAL-" + operationId }
                        val product =
                            existing?.copy(
                                barcode = barcode,
                                name = s.name.trim(),
                                category = s.category.trim(),
                                sellingPrice = price,
                                minStockLevel = minimum,
                                packSize = pack,
                                alias = alias,
                                mrp = mrp,
                                favourite = s.favourite,
                            )
                                ?: ProductEntity(
                                    barcode = barcode,
                                    name = s.name.trim(),
                                    category = s.category.trim(),
                                    purchasePrice = cost,
                                    sellingPrice = price,
                                    minStockLevel = minimum,
                                    unit = s.unit,
                                    packSize = pack,
                                    expiryTracked = s.expiryTracked,
                                    alias = alias,
                                    mrp = mrp,
                                )
                        if (editMode) {
                            productRepository.updateProduct(product)
                        } else {
                            val quantity = Quantities.parse(s.quantity, scale)
                            val expiry =
                                if (s.expiryTracked) {
                                    LocalDate.parse(
                                        s.expiryDate,
                                    )
                                } else {
                                    LocalDate(9999, 12, 31)
                                }
                            require(expiry > Clock.System.todayIn(TimeZone.currentSystemDefault())) {
                                "Choose an expiry date after today"
                            }
                            if (drafts != null) persist(s)
                            productRepository.receive(
                                operationId,
                                if (s.isRestockMode) requireNotNull(existing) else product,
                                quantity,
                                cost,
                                expiry,
                            )
                            drafts?.clear(draftKey)
                        }
                        _uiState.value = s.copy(isSaving = false, success = true)
                    } catch (e: Exception) {
                        _uiState.value =
                            s.copy(isSaving = false, error = e.message ?: "Check the entered values")
                    }
                }
            }
        }
    }

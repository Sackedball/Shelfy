package com.kirana.fefoguard.ui.scan

import androidx.lifecycle.SavedStateHandle
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.repository.DashboardData
import com.kirana.fefoguard.domain.repository.ProductRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProductFormViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    class FakeProductRepo(
        private val products: Map<String, ProductEntity>,
    ) : ProductRepository {
        override suspend fun getProductByBarcode(barcode: String): ProductEntity? = products[barcode]

        override suspend fun addProductManual(
            product: ProductEntity,
            quantity: Int,
            purchasePrice: Double,
            expiryDate: LocalDate,
        ) {
        }

        override suspend fun getProductById(id: Long): ProductEntity? = null

        override fun getDistinctCategories(): Flow<List<String>> = emptyFlow()

        override fun getHomeDashboardData(): Flow<DashboardData> = emptyFlow()

        override fun searchProducts(query: String): Flow<List<ProductEntity>> = emptyFlow()

        override fun getActiveBatchesWithProduct(): Flow<List<BatchWithProduct>> = emptyFlow()

        override suspend fun getActiveBatchesForProduct(
            productId: Long,
        ): List<InventoryBatchEntity> = emptyList()
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_withExistingBarcode_setsRestockMode() =
        runTest {
            val savedStateHandle = SavedStateHandle(mapOf("barcode" to "123"))
            val existingProduct =
                ProductEntity(
                    barcode = "123",
                    name = "Test",
                    category = "Cat",
                    purchasePrice = 1.0,
                    sellingPrice = 2.0,
                    minStockLevel = 5,
                )
            val productRepository = FakeProductRepo(mapOf("123" to existingProduct))

            val viewModel = ProductFormViewModel(savedStateHandle, productRepository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isRestockMode)
            assertTrue(state.isBarcodeReadOnly)
            assertEquals("Test", state.name)
            assertEquals("1.0", state.purchasePrice)
        }

    @Test
    fun init_withNewBarcode_setsNewProductMode() =
        runTest {
            val savedStateHandle = SavedStateHandle(mapOf("barcode" to "999"))
            val productRepository = FakeProductRepo(emptyMap())

            val viewModel = ProductFormViewModel(savedStateHandle, productRepository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isRestockMode)
            assertTrue(state.isBarcodeReadOnly) // Still read only because it came from scanner!
            assertEquals("", state.name)
        }

    @Test
    fun init_withNoBarcode_allowsManualEntry() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val productRepository = FakeProductRepo(emptyMap())

            val viewModel = ProductFormViewModel(savedStateHandle, productRepository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isRestockMode)
            assertFalse(state.isBarcodeReadOnly) // Manual entry allowed!
        }
}

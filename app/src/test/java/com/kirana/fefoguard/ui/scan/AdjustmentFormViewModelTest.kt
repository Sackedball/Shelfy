package com.kirana.fefoguard.ui.scan

import androidx.lifecycle.SavedStateHandle
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.repository.AdjustmentRepository
import com.kirana.fefoguard.domain.repository.DashboardData
import com.kirana.fefoguard.domain.repository.ProductRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdjustmentFormViewModelTest {
    class FakeProductRepo(
        private val products: Map<String, ProductEntity>,
        private val batches: Map<Long, List<InventoryBatchEntity>>,
    ) : ProductRepository {
        override suspend fun addProductManual(
            product: ProductEntity,
            quantity: Int,
            purchasePrice: Double,
            expiryDate: LocalDate,
        ) {}

        override suspend fun getProductByBarcode(barcode: String) = products[barcode]

        override suspend fun getProductById(id: Long) = products.values.firstOrNull { it.id == id }

        override fun searchProducts(query: String) = throw NotImplementedError()

        override fun getDistinctCategories() = throw NotImplementedError()

        override fun getHomeDashboardData() = throw NotImplementedError()

        override fun getActiveBatchesWithProduct() = throw NotImplementedError()

        override suspend fun getActiveBatchesForProduct(productId: Long) = batches[productId] ?: emptyList()
    }

    class FakeAdjustmentRepo : AdjustmentRepository {
        var recordedAdjustment: Triple<Long, Long?, Int>? = null

        override suspend fun recordAdjustment(
            productId: Long,
            batchId: Long?,
            type: AdjustmentType,
            quantity: Int,
            notes: String?,
        ) {
            recordedAdjustment = Triple(productId, batchId, quantity)
        }

        override suspend fun writeOffExpired() = 0

        override fun getRecentAdjustments(limit: Int) = throw NotImplementedError()
    }

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadProduct_found_populatesState() =
        runTest {
            val p = ProductEntity(1L, "123", "Test", "Cat", 10.0, 15.0, 5)
            val b = InventoryBatchEntity(1L, 1L, 10, LocalDate(2025, 1, 1), BatchStatus.ACTIVE)
            val repo = FakeProductRepo(mapOf("123" to p), mapOf(1L to listOf(b)))
            val adjRepo = FakeAdjustmentRepo()
            val vm = AdjustmentFormViewModel(SavedStateHandle(mapOf("barcode" to "123")), repo, adjRepo)

            advanceUntilIdle()
            val state = vm.uiState.value
            assertNotNull(state.product)
            assertEquals("Test", state.product?.name)
            assertEquals(1, state.batches.size)
            assertEquals(1L, state.selectedBatchId)
            assertNull(state.error)
        }

    @Test
    fun save_validForm_recordsAdjustment() =
        runTest {
            val p = ProductEntity(1L, "123", "Test", "Cat", 10.0, 15.0, 5)
            val b = InventoryBatchEntity(1L, 1L, 10, LocalDate(2025, 1, 1), BatchStatus.ACTIVE)
            val repo = FakeProductRepo(mapOf("123" to p), mapOf(1L to listOf(b)))
            val adjRepo = FakeAdjustmentRepo()
            val vm = AdjustmentFormViewModel(SavedStateHandle(mapOf("barcode" to "123")), repo, adjRepo)

            advanceUntilIdle()
            vm.updateForm(quantity = "5", type = AdjustmentType.DAMAGED, notes = "broken")
            vm.save()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.success)
            assertNotNull(adjRepo.recordedAdjustment)
            assertEquals(5, adjRepo.recordedAdjustment?.third)
        }
}

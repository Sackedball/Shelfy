package com.kirana.fefoguard.ui.inventory

import androidx.lifecycle.SavedStateHandle
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.StockAdjustmentEntity
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.BatchAnalysis
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.domain.engine.Movement
import com.kirana.fefoguard.domain.engine.StockStatus
import com.kirana.fefoguard.domain.repository.AdjustmentRepository
import com.kirana.fefoguard.domain.repository.DashboardData
import com.kirana.fefoguard.domain.repository.ProductRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InventoryViewModelTest {
    private class FakeProducts(
        batches: List<Pair<BatchWithProduct, BatchAnalysis>>,
        productCount: Int = batches.map { it.first.product.id }.distinct().size,
    ) : ProductRepository {
        val dashboard = MutableStateFlow(DashboardData(batches, productCount = productCount))

        override suspend fun addProductManual(
            product: ProductEntity,
            quantity: Int,
            purchasePrice: Double,
            expiryDate: LocalDate,
        ) {}

        override suspend fun getProductByBarcode(barcode: String): ProductEntity? = null

        override suspend fun getProductById(id: Long): ProductEntity? = null

        override fun getDistinctCategories(): Flow<List<String>> = flowOf(listOf("Bakery", "Dairy"))

        override fun getHomeDashboardData(): Flow<DashboardData> = dashboard

        override fun searchProducts(query: String): Flow<List<ProductEntity>> = flowOf(emptyList())

        override fun getActiveBatchesWithProduct(): Flow<List<BatchWithProduct>> = flowOf(emptyList())

        override suspend fun getActiveBatchesForProduct(productId: Long): List<InventoryBatchEntity> = emptyList()
    }

    private class FakeAdjustments : AdjustmentRepository {
        var writeOffs = 0

        override suspend fun recordAdjustment(
            productId: Long,
            batchId: Long?,
            type: AdjustmentType,
            quantity: Int,
            notes: String?,
        ) {}

        override suspend fun writeOffExpired(): Int {
            writeOffs++
            return 1
        }

        override fun getRecentAdjustments(limit: Int): Flow<List<StockAdjustmentEntity>> = flowOf(emptyList())
    }

    private fun product(
        id: Long,
        name: String,
        category: String,
        alias: String = "",
        barcode: String = "890000$id",
    ) = ProductEntity(
        id = id,
        barcode = barcode,
        name = name,
        category = category,
        purchasePrice = 20.0,
        sellingPrice = 27.0,
        alias = alias,
    )

    private fun lot(
        id: Long,
        product: ProductEntity,
        daysLeft: Int,
        tier: BatchStatusTier,
        quantity: Int = 10,
    ): Pair<BatchWithProduct, BatchAnalysis> =
        BatchWithProduct(
            InventoryBatchEntity(id = id, productId = product.id, quantity = quantity, expiryDate = LocalDate(2030, 1, 1)),
            product,
        ) to
            BatchAnalysis(
                status = tier,
                daysLeft = daysLeft,
                recommendation = "",
                riskScore = 0,
                stockStatus = StockStatus.OK,
                potentialLoss = 0.0,
                dailyRate = 0.0,
                movement = Movement.SLOW_MOVING,
                expectedLeftover = 0.0,
                expectedLoss = 0.0,
            )

    private val bread = product(1, "Britannia White Bread", "Bakery", alias = "double roti")
    private val milk = product(2, "Amul Taaza Milk", "Dairy")
    private val stock =
        listOf(
            lot(11, milk, daysLeft = 5, tier = BatchStatusTier.WARNING),
            lot(12, bread, daysLeft = -1, tier = BatchStatusTier.EXPIRED, quantity = 4),
            lot(13, bread, daysLeft = 2, tier = BatchStatusTier.CRITICAL),
        )

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        products: FakeProducts,
        adjustments: FakeAdjustments = FakeAdjustments(),
        handle: SavedStateHandle = SavedStateHandle(),
    ): InventoryViewModel {
        val viewModel = InventoryViewModel(handle, products, CartManager(products), adjustments)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun InventoryViewModel.data() = (uiState.value as InventoryUiState.Success).data

    @Test fun beforeTheFirstReadItIsLoadingNotEmpty() =
        runTest {
            val products = FakeProducts(stock)
            val viewModel = InventoryViewModel(SavedStateHandle(), products, CartManager(products), FakeAdjustments())
            assertEquals(InventoryUiState.Loading, viewModel.uiState.value)
        }

    @Test fun lotsAreListedSoonestExpiryFirst() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))
            assertEquals(listOf(12L, 13L, 11L), viewModel.data().batches.map { it.first.batch.id })
        }

    @Test fun aStoreWithNoStockAtAllIsEmptyNotSuccess() =
        runTest {
            val viewModel = viewModel(FakeProducts(emptyList(), productCount = 0))
            assertTrue(viewModel.uiState.value is InventoryUiState.Empty)
        }

    @Test fun searchMatchesNameAliasAndBarcode() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))

            viewModel.onSearchQueryChanged("double roti")
            assertEquals(
                setOf(12L, 13L),
                viewModel
                    .data()
                    .batches
                    .map { it.first.batch.id }
                    .toSet(),
            )

            viewModel.onSearchQueryChanged("milk")
            assertEquals(listOf(11L), viewModel.data().batches.map { it.first.batch.id })

            viewModel.onSearchQueryChanged("8900002")
            assertEquals(listOf(11L), viewModel.data().batches.map { it.first.batch.id })
        }

    @Test fun aSearchThatMatchesNothingStaysSuccessWithAnEmptyList() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))

            viewModel.onSearchQueryChanged("no such product")

            // Not Empty: the store has stock, the filter just matches none of it.
            assertTrue(viewModel.uiState.value is InventoryUiState.Success)
            assertTrue(viewModel.data().batches.isEmpty())
        }

    @Test fun categoryAndStatusFiltersCombineAndClearFiltersResetsThem() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))

            viewModel.onCategorySelected("Bakery")
            viewModel.onStatusSelected(BatchStatusTier.CRITICAL)
            assertEquals(listOf(13L), viewModel.data().batches.map { it.first.batch.id })

            viewModel.clearFilters()
            assertEquals(3, viewModel.data().batches.size)
            assertEquals(null, viewModel.data().selectedCategory)
            assertEquals(null, viewModel.data().selectedStatus)
        }

    @Test fun theFilterNavigationArgumentSelectsAStatusAndABadOneIsIgnored() =
        runTest {
            val withFilter = viewModel(FakeProducts(stock), handle = SavedStateHandle(mapOf("filter" to "EXPIRED")))
            assertEquals(listOf(12L), withFilter.data().batches.map { it.first.batch.id })

            val badFilter = viewModel(FakeProducts(stock), handle = SavedStateHandle(mapOf("filter" to "NOT_A_TIER")))
            assertEquals(3, badFilter.data().batches.size)
        }

    @Test fun expiredStockIsCountedAtCostForTheWriteOffBanner() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))
            // One expired lot of 4 pcs at 20.00 a piece.
            assertEquals(1, viewModel.data().expiredLots)
            assertEquals(80.0, viewModel.data().expiredCostRupees, 0.001)
        }

    @Test fun selectingAProductShowsOnlyItsLotsAndClearingHidesThem() =
        runTest {
            val viewModel = viewModel(FakeProducts(stock))

            viewModel.onProductSelected(bread.id)
            assertEquals(listOf(12L, 13L), viewModel.data().selectedProductBatches?.map { it.first.batch.id })

            viewModel.onProductSelected(null)
            assertEquals(null, viewModel.data().selectedProductBatches)
        }

    @Test fun writeOffExpiredRunsOnce() =
        runTest {
            val adjustments = FakeAdjustments()
            val viewModel = viewModel(FakeProducts(stock), adjustments)

            viewModel.writeOffExpired()

            assertEquals(1, adjustments.writeOffs)
        }
}

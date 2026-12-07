package com.kirana.fefoguard.ui.checkout

import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.repository.CheckoutQuote
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.domain.repository.RefundRequest
import com.kirana.fefoguard.domain.repository.SalesRepository
import com.kirana.fefoguard.domain.repository.StoreProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    class FakeProductRepo : ProductRepository {
        var availableStock = 10

        override suspend fun addProductManual(
            product: ProductEntity,
            quantity: Int,
            purchasePrice: Double,
            expiryDate: LocalDate,
        ) {}

        override suspend fun getProductByBarcode(barcode: String): ProductEntity? = null

        override suspend fun getProductById(id: Long): ProductEntity? = null

        override fun getDistinctCategories() = flowOf(emptyList<String>())

        override fun getHomeDashboardData() =
            flowOf(
                com.kirana.fefoguard.domain.repository
                    .DashboardData(emptyList()),
            )

        override fun searchProducts(query: String) = flowOf(emptyList<ProductEntity>())

        override fun getActiveBatchesWithProduct() = flowOf(emptyList<com.kirana.fefoguard.data.local.entity.BatchWithProduct>())

        override suspend fun getActiveBatchesForProduct(
            productId: Long,
        ): List<InventoryBatchEntity> =
            listOf(
                InventoryBatchEntity(
                    id = productId * 10,
                    productId = productId,
                    quantity = availableStock,
                    expiryDate = LocalDate(2030, 1, 1),
                    status = BatchStatus.ACTIVE,
                ),
            )
    }

    class FakeStoreProfileRepo : StoreProfileRepository {
        override fun getStoreProfile(): Flow<StoreProfileEntity?> =
            flowOf(
                StoreProfileEntity(
                    id = 1,
                    storeName = "Test Store",
                    address = "",
                    phone = "",
                    gstNumber = null,
                    currencySymbol = "INR",
                    upiId = "test@upi",
                ),
            )

        override suspend fun upsertStoreProfile(
            storeName: String,
            address: String,
            phone: String,
            gstNumber: String?,
            currencySymbol: String,
            upiId: String?,
        ) {}
    }

    class FakeSalesRepo : SalesRepository {
        val sales = mutableListOf<SalesHistoryEntity>()

        override suspend fun checkout(
            items: List<com.kirana.fefoguard.domain.cart.CartLineItem>,
            bill: com.kirana.fefoguard.data.local.entity.CheckoutEntity,
        ) {
            items.forEach {
                recordSaleFefo(
                    it.product.id,
                    it.quantity,
                    SaleSource.MANUAL_LIST_SELL,
                    bill.id,
                    com.kirana.fefoguard.domain.engine.Money.discountedUnit(
                        it.product.sellingPrice,
                        it.discountPercent,
                    ),
                )
            }
        }

        override suspend fun refund(
            saleId: Long,
            quantity: Int,
        ) {}

        override suspend fun refund(request: RefundRequest) {
            refund(request.saleId, request.quantity)
        }

        override suspend fun lastBillLines(): List<com.kirana.fefoguard.domain.cart.CartLineItem> = emptyList()

        override suspend fun voidBill(
            billId: String,
            reason: String,
        ) {
            error("Voiding bills is unavailable")
        }

        override suspend fun quote(
            items: List<com.kirana.fefoguard.domain.cart.CartLineItem>,
            billDiscountPaise: Long,
        ) = CheckoutQuote(
            items.sumOf { it.totalPaise },
            items.sumOf {
                com.kirana.fefoguard.domain.engine.Money
                    .linePaise(it.product.purchasePrice, it.quantity, it.product.unitScale)
            },
        )

        override suspend fun recordSale(
            productId: Long,
            batchId: Long?,
            quantity: Int,
            sellingPrice: Double,
            purchasePrice: Double,
            source: SaleSource,
        ) {
        }

        override suspend fun recordSaleFefo(
            productId: Long,
            quantity: Int,
            source: SaleSource,
            checkoutId: String?,
            priceOverride: Double?,
            lineRevenuePaise: Long?,
        ) {
            sales.add(
                SalesHistoryEntity(
                    productId = productId,
                    batchId = 1L,
                    quantity = quantity,
                    sellingPrice = priceOverride ?: 0.0,
                    purchasePrice = 0.0,
                    revenue = (priceOverride ?: 0.0) * quantity,
                    profit = 0.0,
                    soldAt =
                        kotlinx.datetime.Clock.System
                            .now(),
                    source = source,
                    checkoutId = checkoutId,
                ),
            )
        }

        override fun getRecentSales(limit: Int) = flowOf(sales)
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `checkout seeds cart with discount and non-discount, records correctly`() =
        runTest(testDispatcher) {
            val prodRepo = FakeProductRepo()
            val salesRepo = FakeSalesRepo()
            val profileRepo = FakeStoreProfileRepo()
            val cartManager = CartManager(prodRepo)

            val vm = CheckoutViewModel(cartManager, salesRepo, profileRepo)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    vm.uiState.collect {}
                }

            val product1 =
                ProductEntity(
                    id = 1,
                    barcode = "111",
                    name = "Test1",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 100.0,
                    minStockLevel = 5,
                )
            val product2 =
                ProductEntity(
                    id = 2,
                    barcode = "222",
                    name = "Test2",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 200.0,
                    minStockLevel = 5,
                )

            cartManager.addItem(product1, 1, 10.0) // 10% discount -> 90.0
            cartManager.addItem(product2, 1, 0.0) // 0% discount -> 200.0

            vm.confirmCheckout()
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(2, salesRepo.sales.size)

            val sale1 = salesRepo.sales.find { it.productId == 1L }!!
            val sale2 = salesRepo.sales.find { it.productId == 2L }!!

            assertEquals(90.0, sale1.sellingPrice, 0.01) // Discounted price
            assertEquals(200.0, sale2.sellingPrice, 0.01) // Normal price

            // Assert they share a checkout ID
            assertEquals(sale1.checkoutId, sale2.checkoutId)
            assertTrue(sale1.checkoutId != null)

            // Ensure product1 price wasn't mutated in the original entity
            assertEquals(100.0, product1.sellingPrice, 0.01)

            // Verify receipt was generated
            val receipt = vm.uiState.value.receipt
            assertTrue(receipt != null)
            assertEquals(290.0, receipt!!.grandTotal, 0.01)
            assertEquals(300.0, receipt.subtotal, 0.01)
            assertEquals(10.0, receipt.totalDiscount, 0.01)
            assertEquals(PaymentMethod.UPI_QR, receipt.paymentMethod)
            assertEquals("Test Store", receipt.storeName)

            // Verify dismissCheckout resets completion and receipt
            vm.dismissCheckout()
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(false, vm.uiState.value.checkoutComplete)
            assertEquals(null, vm.uiState.value.receipt)
        }

    @Test
    fun `cash payment method selection produces receipt with CASH`() =
        runTest(testDispatcher) {
            val prodRepo = FakeProductRepo()
            val salesRepo = FakeSalesRepo()
            val profileRepo = FakeStoreProfileRepo()
            val cartManager = CartManager(prodRepo)

            val vm = CheckoutViewModel(cartManager, salesRepo, profileRepo)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    vm.uiState.collect {}
                }
            val product =
                ProductEntity(
                    id = 10,
                    barcode = "cash1",
                    name = "Soap",
                    category = "Hygiene",
                    purchasePrice = 10.0,
                    sellingPrice = 50.0,
                    minStockLevel = 2,
                )

            cartManager.addItem(product, 2, 0.0)
            vm.setPaymentMethod(PaymentMethod.CASH)

            vm.confirmCheckout()
            testDispatcher.scheduler.advanceUntilIdle()

            val receipt = vm.uiState.value.receipt
            assertTrue(receipt != null)
            assertEquals(PaymentMethod.CASH, receipt!!.paymentMethod)
            assertEquals(100.0, receipt.grandTotal, 0.01)
        }

    @Test
    fun `quantity and discount updates propagate to uiState totals`() =
        runTest(testDispatcher) {
            val prodRepo = FakeProductRepo()
            val salesRepo = FakeSalesRepo()
            val profileRepo = FakeStoreProfileRepo()
            val cartManager = CartManager(prodRepo)

            val vm = CheckoutViewModel(cartManager, salesRepo, profileRepo)
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    vm.uiState.collect {}
                }
            val product =
                ProductEntity(
                    id = 5,
                    barcode = "555",
                    name = "Rice",
                    category = "Grains",
                    purchasePrice = 40.0,
                    sellingPrice = 60.0,
                    minStockLevel = 10,
                )

            cartManager.addItem(product, 1, 0.0)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(60.0, vm.uiState.value.grandTotal, 0.01)

            // Update quantity to 3
            vm.updateQuantity(5L, 3)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(180.0, vm.uiState.value.grandTotal, 0.01)

            // Apply 10% discount
            vm.updateDiscount(5L, 10.0)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(162.0, vm.uiState.value.grandTotal, 0.01)
            assertEquals(18.0, vm.uiState.value.totalDiscount, 0.01)
        }
}

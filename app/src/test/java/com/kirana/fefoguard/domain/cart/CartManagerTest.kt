package com.kirana.fefoguard.domain.cart

import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.repository.ProductRepository
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CartManagerTest {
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

        override fun getDistinctCategories() = kotlinx.coroutines.flow.flowOf(emptyList<String>())

        override fun getHomeDashboardData() =
            kotlinx.coroutines.flow.flowOf(
                com.kirana.fefoguard.domain.repository
                    .DashboardData(emptyList()),
            )

        override fun searchProducts(query: String) = kotlinx.coroutines.flow.flowOf(emptyList<ProductEntity>())

        override fun getActiveBatchesWithProduct() =
            kotlinx.coroutines.flow.flowOf(
                emptyList<com.kirana.fefoguard.data.local.entity.BatchWithProduct>(),
            )

        override suspend fun getActiveBatchesForProduct(
            productId: Long,
        ): List<InventoryBatchEntity> =
            listOf(
                InventoryBatchEntity(
                    id = 1,
                    productId = productId,
                    quantity = availableStock,
                    expiryDate = LocalDate(2030, 1, 1),
                    status = BatchStatus.ACTIVE,
                ),
            )
    }

    private lateinit var cartManager: CartManager
    private lateinit var fakeRepo: FakeProductRepo

    @Before
    fun setup() {
        fakeRepo = FakeProductRepo()
        cartManager = CartManager(fakeRepo)
    }

    @Test
    fun `adding same product twice merges into one line and sums quantities`() =
        runBlocking {
            val product =
                ProductEntity(
                    id = 1,
                    barcode = "111",
                    name = "Test",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 2.0,
                    minStockLevel = 5,
                )

            cartManager.addItem(product, 2)
            cartManager.addItem(product, 3)

            val cart = cartManager.cart.value
            assertEquals(1, cart.size)
            assertEquals(5, cart[0].quantity)
        }

    @Test
    fun `updateQuantity caps at available stock`() =
        runBlocking {
            val product =
                ProductEntity(
                    id = 1,
                    barcode = "111",
                    name = "Test",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 2.0,
                    minStockLevel = 5,
                )
            fakeRepo.availableStock = 10

            cartManager.addItem(product, 5)
            cartManager.updateQuantity(product.id, 15) // exceeding stock

            val cart = cartManager.cart.value
            assertEquals(10, cart[0].quantity) // Should be capped at 10
        }

    private fun overridePaise(): Long? {
        val lines = cartManager.cart.value
        return lines.firstOrNull()?.priceOverridePaise
    }

    @Test
    fun `scanning an item again keeps its price override line off and reason`() =
        runBlocking {
            val product =
                ProductEntity(
                    id = 1,
                    barcode = "111",
                    name = "Test",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 20.0,
                    minStockLevel = 5,
                )
            cartManager.addItem(product, 2)
            // Cashier sells at Rs 18 a unit (reason required) and takes Rs 1 off the line.
            cartManager.adjustLine(product.id, lineOffPaise = 100, priceOverridePaise = 1800, reason = "Regular customer")
            kotlinx.coroutines.withTimeout(5_000) {
                while (overridePaise() != 1800L) {
                    kotlinx.coroutines.delay(10)
                }
            }

            cartManager.addItem(product, 1) // same item scanned again

            val line = cartManager.cart.value.single()
            assertEquals(3, line.quantity)
            assertEquals(1800L, line.priceOverridePaise)
            assertEquals(100L, line.lineOffPaise)
            assertEquals("Regular customer", line.overrideReason)
            // 3 x Rs 18.00 = Rs 54.00 less Rs 1.00 = 5300 paise: the earlier price still applies.
            assertEquals(5300L, line.totalPaise)
        }

    @Test
    fun `a removed line comes back with its override and is not duplicated if the item was re-added`() =
        runBlocking {
            val product =
                ProductEntity(
                    id = 1,
                    barcode = "111",
                    name = "Test",
                    category = "T",
                    purchasePrice = 1.0,
                    sellingPrice = 20.0,
                    minStockLevel = 5,
                )
            cartManager.addItem(product, 2)
            cartManager.adjustLine(product.id, lineOffPaise = 100, priceOverridePaise = 1800, reason = "Regular customer")
            kotlinx.coroutines.withTimeout(5_000) {
                while (overridePaise() != 1800L) {
                    kotlinx.coroutines.delay(10)
                }
            }
            val removed = cartManager.cart.value.single()

            cartManager.removeItem(product.id)
            assertEquals(0, cartManager.cart.value.size)
            cartManager.restoreLine(removed)
            val restored = cartManager.cart.value.single()
            assertEquals(removed, restored)
            assertEquals(3500L, restored.totalPaise)

            // The cashier re-scanned it after the wrong tap: undo must not create a second line.
            cartManager.removeItem(product.id)
            cartManager.addItem(product, 1)
            cartManager.restoreLine(removed)
            val lines = cartManager.cart.value
            assertEquals(1, lines.size)
            assertEquals(1, lines.single().quantity)
        }
}

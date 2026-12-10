package com.kirana.fefoguard.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var db: FefoGuardDatabase
    private lateinit var productRepository: ProductRepositoryImpl
    private lateinit var salesRepository: SalesRepositoryImpl
    private lateinit var adjustmentRepository: AdjustmentRepositoryImpl

    @Before
    fun createDb() {
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    FefoGuardDatabase::class.java,
                ).build()
        productRepository = ProductRepositoryImpl(db)
        salesRepository = SalesRepositoryImpl(db)
        adjustmentRepository = AdjustmentRepositoryImpl(db)
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun restockList_skipsEmptyProductsThatHaveNotSoldForAQuarter() =
        runBlocking {
            val dormant = db.productDao().insertProduct(ProductEntity(barcode = "old", name = "Old Soap", category = "Home", purchasePrice = 10.0, sellingPrice = 15.0))
            val active = db.productDao().insertProduct(ProductEntity(barcode = "act", name = "Active Soap", category = "Home", purchasePrice = 10.0, sellingPrice = 15.0))
            val tenDaysAgo = Clock.System.now().minus(10, kotlinx.datetime.DateTimeUnit.DAY, TimeZone.currentSystemDefault())
            val longAgo = Clock.System.now().minus(200, kotlinx.datetime.DateTimeUnit.DAY, TimeZone.currentSystemDefault())
            db.salesHistoryDao().insertSale(SalesHistoryEntity(productId = dormant, batchId = null, quantity = 1, sellingPrice = 15.0, purchasePrice = 10.0, revenue = 15.0, profit = 5.0, soldAt = longAgo, source = SaleSource.MANUAL_LIST_SELL))
            db.salesHistoryDao().insertSale(SalesHistoryEntity(productId = active, batchId = null, quantity = 1, sellingPrice = 15.0, purchasePrice = 10.0, revenue = 15.0, profit = 5.0, soldAt = tenDaysAgo, source = SaleSource.MANUAL_LIST_SELL))

            val restock = productRepository.getHomeDashboardData().first().restock
            val names = restock.map { it.product.name }

            assertEquals(listOf("Active Soap"), names)
        }

    @Test
    fun writeOffExpired_clearsOnlyExpiredLotsAsSpoiledAndIsRepeatable() =
        runBlocking {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val productId =
                db.productDao().insertProduct(
                    ProductEntity(barcode = "exp", name = "Curd", category = "Dairy", purchasePrice = 10.0, sellingPrice = 15.0),
                )
            val expiredId =
                db.inventoryBatchDao().insertBatch(
                    InventoryBatchEntity(productId = productId, quantity = 4, expiryDate = today.plus(kotlinx.datetime.DatePeriod(days = -1)), status = BatchStatus.ACTIVE),
                )
            val liveId =
                db.inventoryBatchDao().insertBatch(
                    InventoryBatchEntity(productId = productId, quantity = 6, expiryDate = today.plus(kotlinx.datetime.DatePeriod(days = 10)), status = BatchStatus.ACTIVE),
                )

            assertEquals(1, adjustmentRepository.writeOffExpired())

            assertEquals(0, db.inventoryBatchDao().getBatchById(expiredId)!!.quantity)
            assertEquals(6, db.inventoryBatchDao().getBatchById(liveId)!!.quantity)
            val log = adjustmentRepository.getRecentAdjustments(10).first().single()
            assertEquals(AdjustmentType.SPOILED, log.adjustmentType)
            assertEquals(4, log.quantity)
            assertEquals(expiredId, log.batchId)
            // Nothing left to clear, so a second tap changes nothing.
            assertEquals(0, adjustmentRepository.writeOffExpired())
            assertEquals(1, adjustmentRepository.getRecentAdjustments(10).first().size)
        }

    @Test
    fun atomicSale_decrementsBatch_andLogsSale() =
        runBlocking {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val product =
                ProductEntity(
                    barcode = "123",
                    name = "Test Product",
                    category = "Test",
                    purchasePrice = 10.0,
                    sellingPrice = 15.0,
                )
            // Add product and initial batch of 10
            productRepository.addProductManual(
                product,
                10,
                10.0,
                today.plus(kotlinx.datetime.DatePeriod(days = 10)),
            )

            val savedProduct = productRepository.getProductByBarcode("123")!!
            val batches = db.inventoryBatchDao().getActiveBatchesForProduct(savedProduct.id)
            val batch = batches.first()

            assertEquals(10, batch.quantity)

            // Perform sale of 3 units
            salesRepository.recordSale(
                productId = savedProduct.id,
                batchId = batch.id,
                quantity = 3,
                sellingPrice = 15.0,
                purchasePrice = 10.0,
                source = SaleSource.MANUAL_LIST_SELL,
            )

            // Verify batch was decremented
            val updatedBatch = db.inventoryBatchDao().getBatchById(batch.id)!!
            assertEquals(7, updatedBatch.quantity)

            // Verify sale was logged
            val sales = salesRepository.getRecentSales(10).first()
            assertEquals(1, sales.size)
            assertEquals(3, sales[0].quantity)
            assertEquals(15.0, sales[0].sellingPrice, 0.0)
        }

    @Test
    fun returnedAdjustment_withoutBatch_failsLoudly() =
        runBlocking {
            val product =
                ProductEntity(
                    barcode = "456",
                    name = "Test Return",
                    category = "Test",
                    purchasePrice = 10.0,
                    sellingPrice = 15.0,
                )
            // Add product without inventory batch
            val productId = db.productDao().insertProduct(product)

            val exception =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking {
                        adjustmentRepository.recordAdjustment(
                            productId = productId,
                            batchId = null,
                            type = AdjustmentType.RETURNED,
                            quantity = 2,
                            notes = "Customer returned",
                        )
                    }
                }

            assertTrue(exception.message!!.contains("Use Sales History"))

            // Verify no adjustment was logged (atomicity)
            val adjustments = adjustmentRepository.getRecentAdjustments(10).first()
            assertEquals(0, adjustments.size)
        }
}

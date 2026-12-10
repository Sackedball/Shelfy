package com.kirana.fefoguard.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.CheckoutEntity
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.domain.cart.CartLineItem
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerRegressionTest {
    private lateinit var db: FefoGuardDatabase
    private lateinit var products: ProductRepositoryImpl
    private lateinit var sales: SalesRepositoryImpl
    private val today get() = Clock.System.todayIn(TimeZone.currentSystemDefault())

    private fun date(offset: Int) = LocalDate.fromEpochDays(today.toEpochDays() + offset)

    @Before fun setup() {
        db =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    FefoGuardDatabase::class.java,
                ).build()
        products = ProductRepositoryImpl(db)
        sales = SalesRepositoryImpl(db)
    }

    @After fun close() = db.close()

    private suspend fun product(
        barcode: String = "1",
        quantity: Int = 10,
    ): ProductEntity {
        products.addProductManual(
            ProductEntity(
                barcode = barcode,
                name = "Milk",
                category = "Dairy",
                purchasePrice = 20.0,
                sellingPrice = 100.0,
            ),
            quantity,
            20.0,
            date(5),
        )
        return requireNotNull(products.getProductByBarcode(barcode))
    }

    private fun bill(
        id: String,
        total: Long,
    ) = CheckoutEntity(id, id, "CASH", total, "Receipt", 1)

    @Test fun expiredLotsCannotSellAndValidLotIsChosen() =
        runBlocking {
            val product = product()
            val expired =
                db.inventoryBatchDao().insertBatch(
                    InventoryBatchEntity(
                        productId = product.id,
                        quantity = 9,
                        expiryDate = date(-1),
                        unitCost = 20.0,
                    ),
                )
            sales.recordSaleFefo(product.id, 2, SaleSource.SCAN, null, null)
            assertEquals(9, db.inventoryBatchDao().getBatchById(expired)!!.quantity)
            assertTrue(
                runCatching {
                    sales.recordSale(product.id, expired, 1, 100.0, 20.0, SaleSource.SCAN)
                }.isFailure,
            )
            assertEquals(
                1,
                db
                    .salesHistoryDao()
                    .getRecentSales(100)
                    .first()
                    .size,
            )
        }

    @Test fun basketFailureRollsBackAndRepeatedIdentityDoesNotResell() =
        runBlocking {
            val first = product("1")
            val second = product("2", 1)
            val bad = listOf(CartLineItem(first, 2), CartLineItem(second, 2))
            assertTrue(runCatching { sales.checkout(bad, bill("failed", 40000)) }.isFailure)
            assertTrue(
                db
                    .salesHistoryDao()
                    .getRecentSales(100)
                    .first()
                    .isEmpty(),
            )
            assertEquals(
                10,
                db
                    .inventoryBatchDao()
                    .getActiveBatchesForProduct(first.id)
                    .single()
                    .quantity,
            )
            val good = listOf(CartLineItem(first, 2, 15.0), CartLineItem(second, 1))
            val receipt = bill("paid", 27000)
            sales.checkout(good, receipt)
            sales.checkout(good, receipt)
            assertEquals(
                2,
                db
                    .salesHistoryDao()
                    .getRecentSales(100)
                    .first()
                    .size,
            )
            assertEquals(
                8,
                db
                    .inventoryBatchDao()
                    .getActiveBatchesForProduct(first.id)
                    .single()
                    .quantity,
            )
            assertEquals(100.0, products.getProductById(first.id)!!.sellingPrice, 0.0)
            assertEquals(27000L, db.checkoutDao().get("paid")!!.totalPaise)
        }

    @Test fun restockKeepsLotHistoryAndUsesDeliveryCost() =
        runBlocking {
            val product = product(quantity = 1)
            sales.recordSaleFefo(product.id, 1, SaleSource.SCAN, null, null)
            val oldSale =
                db
                    .salesHistoryDao()
                    .getRecentSales(100)
                    .first()
                    .single()
            products.addProductManual(product, 2, 30.0, date(10))
            sales.recordSaleFefo(product.id, 1, SaleSource.SCAN, null, null)
            val recent = db.salesHistoryDao().getRecentSales(100).first()
            assertEquals(30.0, recent.first().purchasePrice, 0.0)
            sales.refund(oldSale.id, 1)
            assertNotNull(db.salesHistoryDao().getById(oldSale.id)!!.batchId)
            assertEquals(1, db.inventoryBatchDao().getBatchById(oldSale.batchId!!)!!.quantity)
            assertTrue(runCatching { sales.refund(oldSale.id, 1) }.isFailure)
            assertEquals(
                100.0,
                db.salesHistoryDao().getRecentSales(100).first().sumOf {
                    it.revenue
                },
                0.0,
            )
        }

    @Test fun newLossAppearsInExistingFlowAndBackupRoundTrips() =
        runBlocking {
            val product = product()
            val analytics = AnalyticsRepositoryImpl(db)
            val initial = analytics.getBeforeVsFefoImpact().first()
            assertEquals(0.0, initial.withFefoLoss, 0.0)
            val updated =
                async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                    withTimeout(5000) {
                        analytics.getBeforeVsFefoImpact().first {
                            it.withFefoLoss >
                                0
                        }
                    }
                }
            AdjustmentRepositoryImpl(
                db,
            ).recordAdjustment(
                product.id,
                db
                    .inventoryBatchDao()
                    .getActiveBatchesForProduct(product.id)
                    .first()
                    .id,
                AdjustmentType.MISSING,
                2,
                "Stocktake",
            )
            assertEquals(40.0, updated.await().withFefoLoss, 0.0)
            sales.checkout(listOf(CartLineItem(product, 1)), bill("backup", 10000))
            sales.refund(
                db
                    .salesHistoryDao()
                    .getRecentSales(100)
                    .first()
                    .single()
                    .id,
                1,
            )
            val contents = BackupRepository(db).export()
            val other =
                Room
                    .inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(),
                        FefoGuardDatabase::class.java,
                    ).build()
            try {
                BackupRepository(other).restore(contents)
                assertEquals(contents, BackupRepository(other).export())
                assertTrue(runCatching { BackupRepository(other).restore(contents) }.isFailure)
            } finally {
                other.close()
            }
        }

    @Test fun dashboardSharesDemandAndRetainsSoldOutProducts() =
        runBlocking {
            val product = product(quantity = 1)
            sales.recordSaleFefo(product.id, 1, SaleSource.SCAN, null, null)
            val emptyStock = products.getHomeDashboardData().first()
            assertEquals(1, emptyStock.restock.size)
            assertEquals(0, emptyStock.restock.single().usableQuantity)
            products.addProductManual(product, 6, 20.0, date(2))
            products.addProductManual(product, 6, 20.0, date(2))
            assertTrue(
                products
                    .getHomeDashboardData()
                    .first()
                    .restock
                    .isEmpty(),
            )
        }
}

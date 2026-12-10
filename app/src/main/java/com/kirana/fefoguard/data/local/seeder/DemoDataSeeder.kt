package com.kirana.fefoguard.data.local.seeder

import androidx.room.withTransaction
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import com.kirana.fefoguard.data.local.entity.StockAdjustmentEntity
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

object DemoDataSeeder {
    suspend fun seed(db: FefoGuardDatabase) =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                require(
                    db
                        .productDao()
                        .searchProducts("")
                        .first()
                        .isEmpty() &&
                        db.storeProfileDao().getStoreProfile().first() == null,
                ) {
                    "Sample data is only available in an empty demo store"
                }
                val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
                val now = Clock.System.now()

                // 1. Store Profile
                db.storeProfileDao().upsertStoreProfile(
                    StoreProfileEntity(
                        id = 1,
                        storeName = "Demo Kirana Store (sample data)",
                        address = "Shop 12, Main Market, Mumbai",
                        phone = "+91 98765 43210",
                        gstNumber = "27ABCDE1234F1Z5",
                        upiId = null,
                    ),
                )

                // 2. Products
                val p1 =
                    ProductEntity(
                        barcode = "8901262010011",
                        name = "Amul Taaza Milk 500ml",
                        category = "Dairy",
                        purchasePrice = 24.0,
                        sellingPrice = 27.0,
                        minStockLevel = 10,
                    )
                val p2 =
                    ProductEntity(
                        barcode = "8901063142201",
                        name = "Britannia White Bread 400g",
                        category = "Bakery",
                        purchasePrice = 32.0,
                        sellingPrice = 40.0,
                        minStockLevel = 8,
                    )
                val p3 =
                    ProductEntity(
                        barcode = "8901030383415",
                        name = "Aashirvaad Atta 5kg",
                        category = "Staples",
                        purchasePrice = 210.0,
                        sellingPrice = 260.0,
                        minStockLevel = 5,
                    )
                val p4 =
                    ProductEntity(
                        barcode = "8901058852206",
                        name = "Maggi 2-Min Noodles 70g",
                        category = "Snacks",
                        purchasePrice = 11.0,
                        sellingPrice = 14.0,
                        minStockLevel = 20,
                    )
                val p5 =
                    ProductEntity(
                        barcode = "8901030022413",
                        name = "Tata Salt 1kg",
                        category = "Staples",
                        purchasePrice = 22.0,
                        sellingPrice = 28.0,
                        minStockLevel = 15,
                    )
                val p6 =
                    ProductEntity(
                        barcode = "8901491101832",
                        name = "Lay's Classic Salted 50g",
                        category = "Snacks",
                        purchasePrice = 16.0,
                        sellingPrice = 20.0,
                        minStockLevel = 12,
                    )
                val p7 =
                    ProductEntity(
                        barcode = "7622201732644",
                        name = "Cadbury Dairy Milk 60g",
                        category = "Snacks",
                        purchasePrice = 65.0,
                        sellingPrice = 80.0,
                        minStockLevel = 10,
                    )

                val id1 = db.productDao().insertProduct(p1)
                val id2 = db.productDao().insertProduct(p2)
                val id3 = db.productDao().insertProduct(p3)
                val id4 = db.productDao().insertProduct(p4)
                val id5 = db.productDao().insertProduct(p5)
                val id6 = db.productDao().insertProduct(p6)
                val id7 = db.productDao().insertProduct(p7)

                // 3. Batches
                // Amul Milk: Critical (1 day left) and Low Stock (8 < 10) -> Shows in Sell First & Restock Needed
                val b1 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id1,
                            quantity = 8,
                            expiryDate = today.plus(1, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Britannia Bread: Expired (yesterday, qty 4) and Critical (2 days left, qty 12) -> Shows in Sell First & Restock Needed
                val b2 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id2,
                            quantity = 4,
                            expiryDate = today.minus(1, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                val b3 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id2,
                            quantity = 12,
                            expiryDate = today.plus(2, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Atta: Warning (5 days left)
                val b4 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id3,
                            quantity = 6,
                            expiryDate = today.plus(5, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Maggi: Safe (90 days left)
                val b5 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id4,
                            quantity = 50,
                            expiryDate = today.plus(90, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Tata Salt: Safe (180 days left)
                val b6 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id5,
                            quantity = 30,
                            expiryDate = today.plus(180, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Lay's: Warning (6 days left) and Low Stock (5 < 12) -> Shows in Restock Needed
                val b7 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id6,
                            quantity = 5,
                            expiryDate = today.plus(6, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )
                // Cadbury: Safe (45 days left)
                val b8 =
                    db.inventoryBatchDao().insertBatch(
                        InventoryBatchEntity(
                            productId = id7,
                            quantity = 18,
                            expiryDate = today.plus(45, DateTimeUnit.DAY),
                            status = BatchStatus.ACTIVE,
                        ),
                    )

                // 4. Sales History
                db.salesHistoryDao().insertSale(
                    SalesHistoryEntity(
                        productId = id1,
                        batchId = b1,
                        quantity = 12,
                        sellingPrice = 27.0,
                        purchasePrice = 24.0,
                        revenue = 324.0,
                        profit = 36.0,
                        soldAt =
                            now.minus(
                                1,
                                DateTimeUnit.HOUR,
                            ),
                        source = SaleSource.SCAN,
                    ),
                )
                db.salesHistoryDao().insertSale(
                    SalesHistoryEntity(
                        productId = id2,
                        batchId = b3,
                        quantity = 5,
                        sellingPrice = 40.0,
                        purchasePrice = 32.0,
                        revenue = 200.0,
                        profit = 40.0,
                        soldAt =
                            now.minus(
                                3,
                                DateTimeUnit.HOUR,
                            ),
                        source = SaleSource.MANUAL_LIST_SELL,
                    ),
                )
                db.salesHistoryDao().insertSale(
                    SalesHistoryEntity(
                        productId = id4,
                        batchId = b5,
                        quantity = 10,
                        sellingPrice = 14.0,
                        purchasePrice = 11.0,
                        revenue = 140.0,
                        profit = 30.0,
                        soldAt =
                            now.minus(
                                24,
                                DateTimeUnit.HOUR,
                            ),
                        source = SaleSource.SCAN,
                    ),
                )
                db.salesHistoryDao().insertSale(
                    SalesHistoryEntity(
                        productId = id6,
                        batchId = b7,
                        quantity = 8,
                        sellingPrice = 20.0,
                        purchasePrice = 16.0,
                        revenue = 160.0,
                        profit = 32.0,
                        soldAt =
                            now.minus(
                                48,
                                DateTimeUnit.HOUR,
                            ),
                        source = SaleSource.MANUAL_LIST_SELL,
                    ),
                )

                // 5. Stock Adjustments
                db.stockAdjustmentDao().insertAdjustment(
                    StockAdjustmentEntity(
                        productId = id2,
                        batchId = b2,
                        adjustmentType = AdjustmentType.SPOILED,
                        quantity = 2,
                        notes = "Expired lot removed from front shelf",
                        adjustedAt = now.minus(2, DateTimeUnit.HOUR),
                    ),
                )
                db.stockAdjustmentDao().insertAdjustment(
                    StockAdjustmentEntity(
                        productId = id6,
                        batchId = b7,
                        adjustmentType = AdjustmentType.DAMAGED,
                        quantity = 1,
                        notes = "Packet torn during delivery",
                        adjustedAt = now.minus(5, DateTimeUnit.HOUR),
                    ),
                )
            }
        }
}

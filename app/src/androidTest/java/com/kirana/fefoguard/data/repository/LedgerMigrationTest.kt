package com.kirana.fefoguard.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.LedgerMigration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerMigrationTest {
    @Test fun migrationPreservesExistingRowsAndBackfillsCost() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "ledger-migration-test.db"
            context.deleteDatabase(name)
            val file = context.getDatabasePath(name)
            file.parentFile!!.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                createVersion4Schema(old)
                old.execSQL("INSERT INTO products VALUES(1, 'milk', 'Milk', 'Dairy', 20.0, 30.0, 5)")
                old.execSQL(
                    "INSERT INTO inventory_batches(id, productId, quantity, expiryDate, status) VALUES(1, 1, 10, '2030-01-01', 'ACTIVE')",
                )
                old.version = 4
            }
            val migrated =
                Room
                    .databaseBuilder(
                        context,
                        FefoGuardDatabase::class.java,
                        name,
                    ).addMigrations(LedgerMigration, com.kirana.fefoguard.data.local.RetailMigration, com.kirana.fefoguard.data.local.ShopToolsMigration, com.kirana.fefoguard.data.local.IndexMigration)
                    .build()
            try {
                assertEquals("PCS", migrated.productDao().getProductById(1)!!.unit)
                assertEquals(1, migrated.productDao().getProductById(1)!!.packSize)
                assertEquals("Milk", migrated.productDao().getProductById(1)!!.name)
                assertEquals(10, migrated.inventoryBatchDao().getBatchById(1)!!.quantity)
                assertEquals(20.0, migrated.inventoryBatchDao().getBatchById(1)!!.unitCost!!, 0.0)
            } finally {
                migrated.close()
                context.deleteDatabase(name)
            }
        }

    private fun createVersion4Schema(old: SQLiteDatabase) {
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `barcode` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `purchasePrice` REAL NOT NULL, `sellingPrice` REAL NOT NULL, `minStockLevel` INTEGER NOT NULL)",
        )
        old.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_products_barcode` ON `products` (`barcode`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_products_category` ON `products` (`category`)",
        )
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `inventory_batches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, `expiryDate` TEXT NOT NULL, `status` TEXT NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_productId` ON `inventory_batches` (`productId`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_status_expiryDate` ON `inventory_batches` (`status`, `expiryDate`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_productId_status_expiryDate` ON `inventory_batches` (`productId`, `status`, `expiryDate`)",
        )
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `sales_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `batchId` INTEGER, `quantity` INTEGER NOT NULL, `sellingPrice` REAL NOT NULL, `purchasePrice` REAL NOT NULL, `revenue` REAL NOT NULL, `profit` REAL NOT NULL, `soldAt` TEXT NOT NULL, `source` TEXT NOT NULL, `checkoutId` TEXT, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`batchId`) REFERENCES `inventory_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_productId` ON `sales_history` (`productId`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_batchId` ON `sales_history` (`batchId`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_soldAt` ON `sales_history` (`soldAt`)",
        )
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `stock_adjustments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `batchId` INTEGER, `adjustmentType` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `notes` TEXT, `adjustedAt` TEXT NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`batchId`) REFERENCES `inventory_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_productId` ON `stock_adjustments` (`productId`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_batchId` ON `stock_adjustments` (`batchId`)",
        )
        old.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_adjustedAt` ON `stock_adjustments` (`adjustedAt`)",
        )
        old.execSQL(
            "CREATE TABLE IF NOT EXISTS `store_profile` (`id` INTEGER NOT NULL, `storeName` TEXT NOT NULL, `address` TEXT NOT NULL, `phone` TEXT NOT NULL, `gstNumber` TEXT, `currencySymbol` TEXT NOT NULL DEFAULT '${'$'}', `upiId` TEXT, PRIMARY KEY(`id`))",
        )
    }

    /** A store frozen at schema version 5 with real bills, then upgraded to the current schema. */
    @Test fun versionFiveStoreWithBillsMigratesToSixWithoutLosingMoney() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "retail-migration-test.db"
            context.deleteDatabase(name)
            val file = context.getDatabasePath(name)
            file.parentFile!!.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                createVersion4Schema(old)
                // Version 4 to 5 changes, written out so this fixture stays frozen if the migration code changes.
                old.execSQL("ALTER TABLE inventory_batches ADD COLUMN unitCost REAL")
                old.execSQL("ALTER TABLE stock_adjustments ADD COLUMN unitCost REAL")
                old.execSQL("ALTER TABLE sales_history ADD COLUMN originalSaleId INTEGER")
                old.execSQL(
                    "CREATE TABLE IF NOT EXISTS checkouts (id TEXT NOT NULL PRIMARY KEY, requestKey TEXT NOT NULL, paymentMethod TEXT NOT NULL, totalPaise INTEGER NOT NULL, receiptText TEXT NOT NULL, createdAt INTEGER NOT NULL)",
                )
                old.execSQL("INSERT INTO products VALUES(1, 'milk', 'Milk', 'Dairy', 20.0, 30.0, 5)")
                old.execSQL(
                    "INSERT INTO inventory_batches(id, productId, quantity, expiryDate, status, unitCost) VALUES(1, 1, 8, '2030-01-01', 'ACTIVE', 20.0)",
                )
                old.execSQL(
                    "INSERT INTO sales_history(id, productId, batchId, quantity, sellingPrice, purchasePrice, revenue, profit, soldAt, source, checkoutId) " +
                        "VALUES(1, 1, 1, 2, 30.0, 20.0, 60.0, 20.0, '2026-11-01T10:00:00Z', 'SCAN', 'cash-bill')",
                )
                old.execSQL("INSERT INTO checkouts VALUES('cash-bill', 'k1', 'CASH', 6000, 'receipt one', 1000)")
                old.execSQL("INSERT INTO checkouts VALUES('upi-bill', 'k2', 'UPI_QR', 4590, 'receipt two', 2000)")
                old.version = 5
            }
            val migrated =
                Room
                    .databaseBuilder(context, FefoGuardDatabase::class.java, name)
                    .addMigrations(com.kirana.fefoguard.data.local.RetailMigration, com.kirana.fefoguard.data.local.ShopToolsMigration, com.kirana.fefoguard.data.local.IndexMigration)
                    .build()
            try {
                // Money is carried into the new payment split columns.
                val cash = migrated.checkoutDao().get("cash-bill")!!
                assertEquals(6000L, cash.totalPaise)
                assertEquals(6000L, cash.cashPaise)
                assertEquals(0L, cash.upiPaise)
                val upi = migrated.checkoutDao().get("upi-bill")!!
                assertEquals(4590L, upi.totalPaise)
                assertEquals(0L, upi.cashPaise)
                assertEquals(4590L, upi.upiPaise)
                assertEquals("receipt two", upi.receiptText)
                // Old sales keep their values and gain piece units.
                val sale =
                    migrated
                        .salesHistoryDao()
                        .getRecentSales(10)
                        .first()
                        .single()
                assertEquals(60.0, sale.revenue, 0.0)
                assertEquals(1, sale.unitScale)
                assertEquals("PCS", sale.unit)
                // Stock is untouched, and the new tables exist and start empty.
                assertEquals(8, migrated.inventoryBatchDao().getBatchById(1)!!.quantity)
                assertEquals(0, migrated.shopStateDao().allDrafts().size)
                assertEquals(0, migrated.shopStateDao().operations().size)
                assertEquals(0, migrated.shopStateDao().allSessions().size)
                assertEquals(0, migrated.shopStateDao().allMovements().size)
            } finally {
                migrated.close()
                context.deleteDatabase(name)
            }
        }
}

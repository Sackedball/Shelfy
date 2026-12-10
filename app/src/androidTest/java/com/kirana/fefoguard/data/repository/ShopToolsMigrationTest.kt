package com.kirana.fefoguard.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.IndexMigration
import com.kirana.fefoguard.data.local.ShopToolsMigration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Version 6 is frozen here as raw SQL (copied from the exported 6.json) so the fixture never drifts. */
@RunWith(AndroidJUnit4::class)
class ShopToolsMigrationTest {
    private fun createVersion6Schema(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `barcode` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `purchasePrice` REAL NOT NULL, `sellingPrice` REAL NOT NULL, `minStockLevel` INTEGER NOT NULL, `unit` TEXT NOT NULL, `packSize` INTEGER NOT NULL, `expiryTracked` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_products_barcode` ON `products` (`barcode`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_products_category` ON `products` (`category`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `inventory_batches` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, `expiryDate` TEXT NOT NULL, `status` TEXT NOT NULL, `unitCost` REAL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_productId` ON `inventory_batches` (`productId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_status_expiryDate` ON `inventory_batches` (`status`, `expiryDate`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_inventory_batches_productId_status_expiryDate` ON `inventory_batches` (`productId`, `status`, `expiryDate`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sales_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `batchId` INTEGER, `quantity` INTEGER NOT NULL, `sellingPrice` REAL NOT NULL, `purchasePrice` REAL NOT NULL, `revenue` REAL NOT NULL, `profit` REAL NOT NULL, `soldAt` TEXT NOT NULL, `source` TEXT NOT NULL, `checkoutId` TEXT, `originalSaleId` INTEGER, `unitScale` INTEGER NOT NULL, `unit` TEXT NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`batchId`) REFERENCES `inventory_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_productId` ON `sales_history` (`productId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_batchId` ON `sales_history` (`batchId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_history_soldAt` ON `sales_history` (`soldAt`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `stock_adjustments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `batchId` INTEGER, `adjustmentType` TEXT NOT NULL, `quantity` INTEGER NOT NULL, `notes` TEXT, `adjustedAt` TEXT NOT NULL, `unitCost` REAL, `unitScale` INTEGER NOT NULL, `unit` TEXT NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`batchId`) REFERENCES `inventory_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_productId` ON `stock_adjustments` (`productId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_batchId` ON `stock_adjustments` (`batchId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_adjustments_adjustedAt` ON `stock_adjustments` (`adjustedAt`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `store_profile` (`id` INTEGER NOT NULL, `storeName` TEXT NOT NULL, `address` TEXT NOT NULL, `phone` TEXT NOT NULL, `gstNumber` TEXT, `currencySymbol` TEXT NOT NULL DEFAULT '${'$'}', `upiId` TEXT, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `checkouts` (`id` TEXT NOT NULL, `requestKey` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `totalPaise` INTEGER NOT NULL, `receiptText` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `cashPaise` INTEGER NOT NULL, `upiPaise` INTEGER NOT NULL, `linesJson` TEXT NOT NULL, `acceptedLossPaise` INTEGER NOT NULL, `cashSessionId` TEXT, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `draft_bills` (`id` TEXT NOT NULL, `state` TEXT NOT NULL, `payload` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `shop_operations` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `request` TEXT NOT NULL, `payload` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cash_sessions` (`id` TEXT NOT NULL, `openedAt` INTEGER NOT NULL, `openingPaise` INTEGER NOT NULL, `closedAt` INTEGER, `countedPaise` INTEGER, `expectedPaise` INTEGER, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `cash_movements` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }

    @Test fun versionSixStoreMigratesToSevenKeepingBillsDraftsAndRefunds() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "shop-tools-migration-test.db"
            context.deleteDatabase(name)
            val file = context.getDatabasePath(name)
            file.parentFile!!.mkdirs()
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                createVersion6Schema(old)
                old.execSQL("INSERT INTO products(id, barcode, name, category, purchasePrice, sellingPrice, minStockLevel, unit, packSize, expiryTracked) VALUES(1, 'milk', 'Milk', 'Dairy', 20.0, 27.0, 5, 'PCS', 1, 1)")
                old.execSQL("INSERT INTO inventory_batches(id, productId, quantity, expiryDate, status, unitCost) VALUES(1, 1, 8, '2030-01-01', 'ACTIVE', 20.0)")
                old.execSQL("INSERT INTO sales_history(id, productId, batchId, quantity, sellingPrice, purchasePrice, revenue, profit, soldAt, source, checkoutId, originalSaleId, unitScale, unit) VALUES(1, 1, 1, 2, 27.0, 20.0, 54.0, 14.0, '2026-11-01T10:00:00Z', 'MANUAL_LIST_SELL', 'split-bill', NULL, 1, 'PCS')")
                old.execSQL("INSERT INTO sales_history(id, productId, batchId, quantity, sellingPrice, purchasePrice, revenue, profit, soldAt, source, checkoutId, originalSaleId, unitScale, unit) VALUES(2, 1, 1, -1, 27.0, 20.0, -27.0, -7.0, '2026-11-01T11:00:00Z', 'MANUAL_LIST_SELL', 'split-bill', 1, 1, 'PCS')")
                old.execSQL("INSERT INTO checkouts(id, requestKey, paymentMethod, totalPaise, receiptText, createdAt, cashPaise, upiPaise, linesJson, acceptedLossPaise, cashSessionId) VALUES('split-bill', 'k', 'SPLIT', 5400, 'receipt', 1000, 2000, 3400, '[]', 0, NULL)")
                old.execSQL("INSERT INTO draft_bills(id, state, payload, updatedAt) VALUES('held-1', 'HELD', '[]', 5)")
                old.version = 6
            }
            val migrated =
                Room
                    .databaseBuilder(context, FefoGuardDatabase::class.java, name)
                    .addMigrations(ShopToolsMigration, IndexMigration)
                    .build()
            try {
                val product = migrated.productDao().getProductById(1)!!
                assertEquals("", product.alias)
                assertNull(product.mrp)
                assertEquals(false, product.favourite)
                val bill = migrated.checkoutDao().get("split-bill")!!
                assertEquals(5400L, bill.totalPaise)
                assertEquals(2000L, bill.cashPaise)
                assertEquals(3400L, bill.upiPaise)
                assertEquals(0L, bill.billDiscountPaise)
                assertEquals(0L, bill.roundOffPaise)
                assertNull(bill.voidedAt)
                assertEquals(
                    0L,
                    migrated
                        .shopStateDao()
                        .allDrafts()
                        .single()
                        .billDiscountPaise,
                )
                assertEquals(1, migrated.salesHistoryDao().returnedQuantity(1))
                assertEquals(8, migrated.inventoryBatchDao().getBatchById(1)!!.quantity)
                assertEquals(0, migrated.settingsDao().all().size)
                assertEquals(0, migrated.settingsDao().priceChanges().size)
            } finally {
                migrated.close()
                context.deleteDatabase(name)
            }
        }
}

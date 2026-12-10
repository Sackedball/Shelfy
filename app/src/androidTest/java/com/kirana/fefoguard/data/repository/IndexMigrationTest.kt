package com.kirana.fefoguard.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.IndexMigration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

private val NEW_INDICES =
    listOf("index_sales_history_checkoutId", "index_sales_history_originalSaleId", "index_checkouts_createdAt")

/**
 * A version 7 store is built by creating the current schema and then taking the three new indices away and
 * marking it version 7, so the fixture cannot drift from the real tables.
 */
@RunWith(AndroidJUnit4::class)
class IndexMigrationTest {
    @Test fun versionSevenStoreGainsTheIndicesAndKeepsEveryRow() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "index-migration-test.db"
            context.deleteDatabase(name)
            Room.databaseBuilder(context, FefoGuardDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            val file = context.getDatabasePath(name)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
                NEW_INDICES.forEach { old.execSQL("DROP INDEX `$it`") }
                old.execSQL("INSERT INTO products(id, barcode, name, category, purchasePrice, sellingPrice, minStockLevel, unit, packSize, expiryTracked, alias, favourite) VALUES(1, 'milk', 'Milk', 'Dairy', 20.0, 27.0, 5, 'PCS', 1, 1, '', 0)")
                old.execSQL("INSERT INTO sales_history(id, productId, batchId, quantity, sellingPrice, purchasePrice, revenue, profit, soldAt, source, checkoutId, originalSaleId, unitScale, unit) VALUES(1, 1, NULL, 2, 27.0, 20.0, 54.0, 14.0, '2026-11-01T10:00:00Z', 'MANUAL_LIST_SELL', 'bill-1', NULL, 1, 'PCS')")
                old.execSQL("INSERT INTO sales_history(id, productId, batchId, quantity, sellingPrice, purchasePrice, revenue, profit, soldAt, source, checkoutId, originalSaleId, unitScale, unit) VALUES(2, 1, NULL, -1, 27.0, 20.0, -27.0, -7.0, '2026-11-01T11:00:00Z', 'MANUAL_LIST_SELL', 'bill-1', 1, 1, 'PCS')")
                old.execSQL("INSERT INTO checkouts(id, requestKey, paymentMethod, totalPaise, receiptText, createdAt, cashPaise, upiPaise, linesJson, acceptedLossPaise, cashSessionId, billDiscountPaise, roundOffPaise) VALUES('bill-1', 'k', 'CASH', 5400, 'receipt', 1000, 5400, 0, '[]', 0, NULL, 0, 0)")
                old.version = 7
            }
            val migrated =
                Room
                    .databaseBuilder(context, FefoGuardDatabase::class.java, name)
                    .addMigrations(IndexMigration)
                    .build()
            try {
                // Room validates the migrated schema (including indices) as it opens; the data must be untouched.
                assertEquals(2, migrated.salesHistoryDao().forBill("bill-1").size)
                assertEquals(1, migrated.salesHistoryDao().returnedQuantity(1))
                assertEquals(5400L, migrated.checkoutDao().get("bill-1")!!.totalPaise)
                val present =
                    migrated.openHelper.readableDatabase
                        .query("SELECT name FROM sqlite_master WHERE type = 'index'")
                        .use { cursor -> generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList() }
                assertTrue(present.containsAll(NEW_INDICES))
            } finally {
                migrated.close()
                context.deleteDatabase(name)
            }
        }
}

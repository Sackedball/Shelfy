package com.kirana.fefoguard.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.CheckoutEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.repository.RefundRequest
import com.kirana.fefoguard.domain.repository.ReturnDisposition
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RetailWorkflowTest {
    private lateinit var db: FefoGuardDatabase
    private lateinit var products: ProductRepositoryImpl
    private lateinit var sales: SalesRepositoryImpl

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FefoGuardDatabase::class.java).build()
        products = ProductRepositoryImpl(db)
        sales = SalesRepositoryImpl(db)
    }

    @After fun close() {
        db.close()
    }

    private suspend fun rice(): ProductEntity {
        val product =
            ProductEntity(
                barcode = "rice",
                name = "Rice",
                category = "Grocery",
                purchasePrice = 60.0,
                sellingPrice = 100.01,
                unit = "KG",
                packSize = 250,
                expiryTracked = false,
            )
        products.receive("delivery-one", product, 1000, 60.0, LocalDate(9999, 12, 31))
        products.receive("delivery-one", product, 1000, 60.0, LocalDate(9999, 12, 31))
        return products.getProductByBarcode("rice")!!
    }

    private suspend fun pay(
        product: ProductEntity,
        quantity: Int,
        id: String = "bill",
        cash: Long? = null,
    ): CheckoutEntity {
        val line = CartLineItem(product, quantity)
        val total = line.totalPaise
        sales.checkout(
            listOf(line),
            CheckoutEntity(
                id,
                "",
                if (cash == null) "CASH" else "SPLIT",
                total,
                "receipt",
                System.currentTimeMillis(),
                cashPaise = cash ?: total,
                upiPaise = if (cash == null) 0 else total - cash,
            ),
        )
        return db.checkoutDao().get(id)!!
    }

    @Test fun receivingIsIdempotentAndNonExpiringForecastIsZero() =
        runBlocking {
            val product = rice()
            assertEquals(1000, products.getActiveBatchesForProduct(product.id).single().quantity)
            val dashboard = products.getHomeDashboardData().first()
            assertTrue(dashboard.batchesWithAnalysis.all { it.second.expectedLoss == 0.0 })
        }

    @Test fun splitPaymentAndCashSessionStayCorrectAcrossClockDifferences() =
        runBlocking {
            val product = rice()
            val cash = CashRepository(db)
            cash.open(50000)
            val bill = pay(product, 500, cash = 2000)
            assertEquals(5001L, bill.totalPaise)
            assertEquals(3001L, bill.upiPaise)
            assertEquals(db.shopStateDao().openSession()!!.id, bill.cashSessionId)
            val sale =
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .single()
            sales.refund(RefundRequest("refund", sale.id, 100, ReturnDisposition.MONEY_ONLY))
            cash.move(-500, "Float removed")
            val snapshot = cash.observe().first()
            assertEquals(50500L, snapshot.expected)
            cash.close(50400)
            val closed = db.shopStateDao().allSessions().single()
            assertEquals(-100L, closed.countedPaise!! - closed.expectedPaise!!)
            cash.open(10000)
            assertEquals(10000L, cash.observe().first().expected)
        }

    @Test fun repeatedPartialRefundsHaveNoPennyDriftOrDoubleRestock() =
        runBlocking {
            val product = rice()
            pay(product, 3)
            val sale =
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .single()
            for (index in 1..3) {
                val request = RefundRequest("return-$index", sale.id, 1, ReturnDisposition.RESTOCK)
                sales.refund(request)
                sales.refund(request)
            }
            val rows = db.salesHistoryDao().getRecentSales(10).first()
            assertEquals(0.0, rows.sumOf { it.revenue }, 0.000001)
            assertEquals(0.0, rows.sumOf { it.profit }, 0.000001)
            assertEquals(1000, products.getActiveBatchesForProduct(product.id).single().quantity)
            assertTrue(runCatching { sales.refund(RefundRequest("too-many", sale.id, 1, ReturnDisposition.RESTOCK)) }.isFailure)
        }

    @Test fun discardedReturnNeverReentersSaleableStock() =
        runBlocking {
            val product = rice()
            pay(product, 250)
            val sale =
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .single()
            sales.refund(RefundRequest("discard", sale.id, 250, ReturnDisposition.DISCARD))
            assertEquals(750, products.getActiveBatchesForProduct(product.id).single().quantity)
            assertEquals(15.0, AnalyticsRepositoryImpl(db).getBeforeVsFefoImpact().first().withFefoLoss, 0.000001)
            assertEquals(
                0.0,
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .sumOf { it.profit },
                0.000001,
            )
        }

    @Test fun cartSurvivesRecreationAndHoldResume() =
        runBlocking {
            val product = rice()
            val drafts = DraftRepository(db)
            val first = CartManager(products, drafts)
            first.addItem(product, 250)
            val id = first.draftId
            val recovered = CartManager(products, drafts)
            withTimeout(5000) { recovered.cart.first { it.isNotEmpty() } }
            assertEquals(id, recovered.draftId)
            assertEquals(
                250,
                recovered.cart.value
                    .single()
                    .quantity,
            )
            recovered.hold()
            assertTrue(recovered.cart.value.isEmpty())
            assertEquals("HELD", drafts.get(id)!!.state)
            recovered.resume(id)
            assertEquals(
                250,
                recovered.cart.value
                    .single()
                    .quantity,
            )
        }

    @Test fun resumedHeldBillUsesTheCurrentShelfPriceAndCanBeBilled() =
        runBlocking {
            val product = rice()
            val drafts = DraftRepository(db)
            val cart = CartManager(products, drafts)
            cart.addItem(product, 250)
            val id = cart.draftId
            cart.hold()
            // The shelf price goes up while the customer's bill is on hold.
            db.productDao().updateProduct(product.copy(sellingPrice = 110.0))

            cart.resume(id)

            val line = cart.cart.value.single()
            assertEquals(110.0, line.product.sellingPrice, 0.0)
            assertEquals(1000, line.maxStock)
            // Without a refresh this threw "Product price changed; remove and add the product again".
            val quote = sales.quote(cart.cart.value, 0)
            assertEquals(line.totalPaise, quote.totalPaise)
        }

    @Test fun todaysReportTakesACashRefundOutOfCashAndTotal() =
        runBlocking {
            val product = rice()
            pay(product, 500, cash = 2000)
            val recent = db.salesHistoryDao().getRecentSales(10).first()
            sales.refund(RefundRequest("report-refund", recent.single().id, 100, ReturnDisposition.MONEY_ONLY))
            val operations = db.shopStateDao().operations()
            val refunded = JSONObject(operations.single { it.kind == "REFUND" }.payload).getLong("amountPaise")
            assertTrue(refunded > 0)
            val reports = ReportsRepository(db)

            val summary = reports.today()

            assertEquals(refunded, summary.refundsPaise)
            assertEquals(2000L - refunded, summary.cashPaise)
            assertEquals(3001L, summary.upiPaise)
            assertEquals(5001L - refunded, summary.totalPaise)
            val csvRow = reports.salesCsv(0).lines()[1]
            assertTrue(csvRow, csvRow.contains(",%.2f,".format(java.util.Locale.US, refunded / 100.0)))
        }

    @Test fun repeatLastBillAddsTheSameItemsAtTodaysPriceAndSkipsVoidedBills() =
        runBlocking {
            val product = rice()
            pay(product, 500, "first")
            val lines = sales.lastBillLines()
            assertEquals(500, lines.single().quantity)

            // The shelf price rises; repeating the bill uses the new price, not the old receipt's.
            db.productDao().updateProduct(product.copy(sellingPrice = 110.0))
            val cart = CartManager(products, DraftRepository(db))
            assertEquals(1, cart.repeat(lines))
            val line = cart.cart.value.single()
            assertEquals(500, line.quantity)
            assertEquals(110.0, line.product.sellingPrice, 0.0)

            // A voided bill is not "the last bill".
            sales.voidBill("first", "wrong customer")
            assertTrue(sales.lastBillLines().isEmpty())
        }

    @Test fun billInProgressSurvivesProcessDeathOnDisk() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val name = "kill-recovery-test.db"
            context.deleteDatabase(name)

            fun open() = Room.databaseBuilder(context, FefoGuardDatabase::class.java, name).build()
            val before = open()
            val beforeProducts = ProductRepositoryImpl(before)
            val product =
                ProductEntity(barcode = "milk", name = "Milk", category = "Dairy", purchasePrice = 20.0, sellingPrice = 27.0)
            beforeProducts.receive("kill-delivery", product, 8, 20.0, LocalDate(2030, 1, 1))
            val saved = beforeProducts.getProductByBarcode("milk")!!
            val cart = CartManager(beforeProducts, DraftRepository(before))
            cart.addItem(saved, 2)
            val id = cart.draftId
            FormDraftRepository(before).save("payment:pending", "{\"method\":\"CASH\",\"received\":\"100\"}", "PAYMENT")
            // The process dies here: no hold, no commit, and the database is never closed properly.
            val after = open()
            try {
                val recovered = CartManager(ProductRepositoryImpl(after), DraftRepository(after))
                withTimeout(5000) { recovered.cart.first { it.isNotEmpty() } }
                assertEquals(id, recovered.draftId)
                assertEquals(
                    2,
                    recovered.cart.value
                        .single()
                        .quantity,
                )
                assertTrue(FormDraftRepository(after).load("payment:pending")!!.contains("100"))
                assertEquals(8L, after.inventoryBatchDao().getAllForProduct(saved.id).sumOf { it.quantity.toLong() })
            } finally {
                after.close()
                before.close()
                context.deleteDatabase(name)
            }
        }

    @Test fun v6BackupRestoresDraftsPaymentsRefundsAndCashSessions() =
        runBlocking {
            val product = rice()
            CashRepository(db).open(10000)
            pay(product, 250)
            val sale =
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .single()
            sales.refund(RefundRequest("return", sale.id, 50, ReturnDisposition.MONEY_ONLY))
            DraftRepository(db).save("held", listOf(CartLineItem(product, 100)), "HELD")
            val snapshot = BackupRepository(db).export()
            val destination = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FefoGuardDatabase::class.java).build()
            try {
                BackupRepository(destination).restore(snapshot)
                assertEquals(JSONObject(snapshot).toString(), JSONObject(BackupRepository(destination).export()).toString())
                assertEquals(CashRepository(db).observe().first().expected, CashRepository(destination).observe().first().expected)
            } finally {
                destination.close()
            }
        }

    @Test fun lockedBackupRestoresTheSameStoreAndAWrongPassphraseWritesNothing() =
        runBlocking {
            val product = rice()
            pay(product, 250)
            val locked = BackupRepository(db).exportEncrypted("correct horse")
            assertFalse(locked.contains("Rice"))
            val destination = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FefoGuardDatabase::class.java).build()
            try {
                assertTrue(runCatching { BackupRepository(destination).restoreFrom(locked, "wrong horse!") }.isFailure)
                assertTrue(
                    destination
                        .productDao()
                        .searchProducts("")
                        .first()
                        .isEmpty(),
                )
                BackupRepository(destination).restoreFrom(locked, "correct horse")
                assertEquals(JSONObject(BackupRepository(db).export()).toString(), JSONObject(BackupRepository(destination).export()).toString())
            } finally {
                destination.close()
            }
        }

    @Test fun anUnlockedBackupStillRestoresThroughTheSameEntryPoint() =
        runBlocking {
            rice()
            val plain = BackupRepository(db).export()
            val destination = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FefoGuardDatabase::class.java).build()
            try {
                BackupRepository(destination).restoreFrom(plain, null)
                assertEquals(
                    1,
                    destination
                        .productDao()
                        .searchProducts("")
                        .first()
                        .size,
                )
            } finally {
                destination.close()
            }
        }

    @Test fun changedProductPriceRequiresReviewAndCannotDeductStock() =
        runBlocking {
            val product = rice()
            products.updateProduct(product.copy(sellingPrice = 110.0))
            assertTrue(runCatching { pay(product, 250) }.isFailure)
            assertEquals(1000, products.getActiveBatchesForProduct(product.id).single().quantity)
        }

    @Test fun malformedBackupRollsBackEveryRecord() =
        runBlocking {
            rice()
            val backup = JSONObject(BackupRepository(db).export())
            backup.getJSONArray("products").getJSONObject(0).put("unit", "INVALID")
            val target = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FefoGuardDatabase::class.java).build()
            try {
                assertTrue(runCatching { BackupRepository(target).restore(backup.toString()) }.isFailure)
                assertTrue(
                    target
                        .productDao()
                        .searchProducts("")
                        .first()
                        .isEmpty(),
                )
            } finally {
                target.close()
            }
        }

    @Test fun paymentInputDraftIsDurableAndDeletedWithBill() =
        runBlocking {
            val product = rice()
            val draft = DraftRepository(db)
            draft.save("pending", listOf(CartLineItem(product, 250)))
            FormDraftRepository(db).save("payment:pending", "{\"method\":\"SPLIT\",\"cash\":\"10\",\"received\":\"20\"}", "PAYMENT")
            assertTrue(FormDraftRepository(db).load("payment:pending")!!.contains("SPLIT"))
            draft.delete("pending")
            assertEquals(null, FormDraftRepository(db).load("payment:pending"))
        }

    @Test fun reference_basket_totals_8590_and_partial_refund_is_2295() =
        runBlocking {
            val expiry = LocalDate(2099, 1, 1)
            val milkProduct = ProductEntity(barcode = "milk", name = "Milk", category = "Dairy", purchasePrice = 20.0, sellingPrice = 27.0)
            val breadProduct = ProductEntity(barcode = "bread", name = "Bread", category = "Bakery", purchasePrice = 30.0, sellingPrice = 40.0)
            products.receive("milk-delivery", milkProduct, 10, 20.0, expiry)
            products.receive("bread-delivery", breadProduct, 10, 30.0, expiry)
            val milk = products.getProductByBarcode("milk")!!
            val bread = products.getProductByBarcode("bread")!!

            // Two Rs27 milk packets at 15% off plus one Rs40 bread: 2 x 22.95 + 40.00 = 85.90.
            val lines = listOf(CartLineItem(milk, 2, 15.0), CartLineItem(bread, 1))
            val total = lines.sumOf { it.totalPaise }
            assertEquals(8590L, total)
            sales.checkout(
                lines,
                CheckoutEntity("reference-bill", "", "CASH", total, "receipt", System.currentTimeMillis(), cashPaise = total, upiPaise = 0),
            )
            assertEquals(8590L, db.checkoutDao().get("reference-bill")!!.totalPaise)
            assertEquals(8, products.getActiveBatchesForProduct(milk.id).single().quantity)
            assertEquals(9, products.getActiveBatchesForProduct(bread.id).single().quantity)

            val milkSale =
                db
                    .salesHistoryDao()
                    .getRecentSales(10)
                    .first()
                    .single { it.productId == milk.id }
            sales.refund(RefundRequest("reference-refund", milkSale.id, 1, ReturnDisposition.RESTOCK))

            val rows = db.salesHistoryDao().getRecentSales(10).first()
            val refundRow = rows.single { it.originalSaleId == milkSale.id }
            assertEquals(-1, refundRow.quantity)
            assertEquals(-22.95, refundRow.revenue, 0.000001)
            assertEquals(62.95, rows.sumOf { it.revenue }, 0.000001)
            assertEquals(9, products.getActiveBatchesForProduct(milk.id).single().quantity)
        }

    @Test fun lineDiscountBillDiscountAndRoundOffRefundBackToExactlyTheBillTotal() =
        runBlocking {
            val expiry = LocalDate(2099, 1, 1)
            val milkProduct = ProductEntity(barcode = "milk", name = "Milk", category = "Dairy", purchasePrice = 20.0, sellingPrice = 27.0)
            val sugarProduct =
                ProductEntity(barcode = "sugar", name = "Sugar", category = "Staples", purchasePrice = 30.0, sellingPrice = 45.55, unit = "KG", packSize = 250, expiryTracked = false)
            products.receive("m1", milkProduct, 4, 20.0, expiry)
            val milk = products.getProductByBarcode("milk")!!
            products.receive("m2", milk, 6, 20.0, LocalDate(2099, 6, 1))
            products.receive("s1", sugarProduct, 5000, 30.0, LocalDate(9999, 12, 31))
            val sugar = products.getProductByBarcode("sugar")!!
            db.settingsDao().put(
                com.kirana.fefoguard.data.local.entity
                    .AppSettingEntity("round_off_mode", "DOWN"),
            )

            // Milk 7 packs at 15% off (spans both batches), sugar 1.337 kg with Rs2 off the line, and Rs3.33 off the bill.
            val lines = listOf(CartLineItem(milk, 7, 15.0), CartLineItem(sugar, 1337, lineOffPaise = 200))
            val quote = sales.quote(lines, 333)
            assertEquals(0L, quote.totalPaise % 100)
            assertTrue(quote.roundOffPaise < 0)
            sales.checkout(
                lines,
                CheckoutEntity("combo", "", "SPLIT", quote.totalPaise, "receipt", 1, cashPaise = 1000, upiPaise = quote.totalPaise - 1000, billDiscountPaise = 333, roundOffPaise = quote.roundOffPaise),
            )
            val bill = db.checkoutDao().get("combo")!!
            val sold = db.salesHistoryDao().getRecentSales(50).first()
            // The ledger invariant: every rupee of revenue adds up to what the customer paid.
            assertEquals(bill.totalPaise, sold.sumOf { Math.round(it.revenue * 100) })
            assertEquals(bill.cashPaise + bill.upiPaise, bill.totalPaise)
            // Refund every unit one at a time (grams one by one would be slow, so use the loose line in 3 steps).
            sold.filter { it.productId == milk.id }.forEach { row ->
                repeat(row.quantity) { index -> sales.refund(RefundRequest("r-" + row.id + "-" + index, row.id, 1, ReturnDisposition.RESTOCK)) }
            }
            sold.filter { it.productId == sugar.id }.forEach { row ->
                var left = row.quantity
                var step = 0
                while (left > 0) {
                    val part = minOf(left, 450)
                    sales.refund(RefundRequest("rs-" + row.id + "-" + step++, row.id, part, ReturnDisposition.RESTOCK))
                    left -= part
                }
            }
            val after = db.salesHistoryDao().getRecentSales(500).first()
            assertEquals(0L, after.sumOf { Math.round(it.revenue * 100) })
            assertEquals(-bill.totalPaise, after.filter { it.originalSaleId != null }.sumOf { Math.round(it.revenue * 100) })
        }

    @Test fun voidingASplitBillRestoresStockAndRemovesExactlyItsCashFromTheTill() =
        runBlocking {
            val rice = rice()
            val cashRepo = CashRepository(db)
            cashRepo.open(10_000)
            val bill = pay(rice, 500, "split-void", cash = 3000)
            val before = cashRepo.observe().first()
            assertEquals(10_000 + 3000L, before.expected)
            sales.voidBill("split-void", "Wrong item")
            val after = cashRepo.observe().first()
            assertEquals(10_000L, after.expected)
            assertEquals(0L, after.upiSales)
            assertEquals(1000, products.getActiveBatchesForProduct(rice.id).sumOf { it.quantity })
            val rows = db.salesHistoryDao().forBill("split-void")
            assertEquals(0L, rows.sumOf { Math.round(it.revenue * 100) })
            assertTrue(db.checkoutDao().get("split-void")!!.voidedAt != null)
            assertTrue(runCatching { sales.voidBill("split-void", "again") }.isFailure)
            assertTrue(runCatching { sales.refund(RefundRequest("late", rows.first { it.originalSaleId == null }.id, 1, ReturnDisposition.RESTOCK)) }.isFailure)
            assertEquals(bill.totalPaise, db.checkoutDao().get("split-void")!!.totalPaise)
        }

    @Test fun billWithARefundCannotBeVoidedAndOldBillsAreRefused() =
        runBlocking {
            val rice = rice()
            pay(rice, 500, "refunded-bill")
            val sale = db.salesHistoryDao().forBill("refunded-bill").first()
            sales.refund(RefundRequest("r1", sale.id, 100, ReturnDisposition.RESTOCK))
            assertTrue(runCatching { sales.voidBill("refunded-bill", "x") }.isFailure)
            pay(rice, 100, "old-bill")
            db.settingsDao().put(
                com.kirana.fefoguard.data.local.entity
                    .AppSettingEntity("void_window_minutes", "1"),
            )
            db.openHelper.writableDatabase.execSQL("UPDATE checkouts SET createdAt = createdAt - 3600000 WHERE id = 'old-bill'")
            assertTrue(runCatching { sales.voidBill("old-bill", "x") }.isFailure)
        }
}

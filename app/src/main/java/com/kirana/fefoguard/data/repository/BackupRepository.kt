package com.kirana.fefoguard.data.repository

import androidx.room.withTransaction
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.CheckoutEntity
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import com.kirana.fefoguard.data.local.entity.StockAdjustmentEntity
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import com.kirana.fefoguard.domain.engine.BackupCipher
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

/** Versioned offline backup. Restore is atomic and only allowed into an empty installation. */
class BackupRepository
    @Inject
    constructor(
        private val db: FefoGuardDatabase,
    ) {
        private fun row(vararg values: Pair<String, Any?>) =
            JSONObject().apply {
                values.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
            }

        suspend fun export(): String {
            val text = buildExport()
            // A backup this restore would reject is worse than an error: the owner would believe it is safe.
            check(text.length <= MAX_BACKUP_CHARS) { "Backup is too large to restore" }
            return text
        }

        /**
         * The same backup, locked with [passphrase]. It is opened again before it is returned, so a file that could
         * not be restored is an error now and not a surprise later.
         */
        suspend fun exportEncrypted(passphrase: String): String {
            val plain = export()
            val sealed = BackupCipher.encrypt(plain, passphrase)
            check(BackupCipher.decrypt(sealed, passphrase) == plain) { "Backup file was not written completely" }
            return sealed
        }

        /** Restores a plain or an encrypted backup; [passphrase] is only used for an encrypted one. */
        suspend fun restoreFrom(
            contents: String,
            passphrase: String?,
        ) {
            if (BackupCipher.isEncrypted(contents)) restore(BackupCipher.decrypt(contents, passphrase.orEmpty())) else restore(contents)
        }

        private suspend fun buildExport(): String =
            db.withTransaction {
                val products = db.productDao().searchProducts("").first()
                val batches = products.flatMap { db.inventoryBatchDao().getAllForProduct(it.id) }
                val profile = db.storeProfileDao().getStoreProfile().first()
                row(
                    "format" to "kirana-backup",
                    "version" to 7,
                    "products" to JSONArray(products.map { row("id" to it.id, "barcode" to it.barcode, "name" to it.name, "category" to it.category, "purchasePrice" to it.purchasePrice, "sellingPrice" to it.sellingPrice, "minStockLevel" to it.minStockLevel, "unit" to it.unit, "packSize" to it.packSize, "expiryTracked" to it.expiryTracked, "alias" to it.alias, "mrp" to it.mrp, "favourite" to it.favourite) }),
                    "batches" to JSONArray(batches.map { row("id" to it.id, "productId" to it.productId, "quantity" to it.quantity, "expiryDate" to it.expiryDate.toString(), "status" to it.status.name, "unitCost" to it.unitCost) }),
                    "sales" to
                        JSONArray(
                            db
                                .salesHistoryDao()
                                .getRecentSales(Int.MAX_VALUE)
                                .first()
                                .map { row("id" to it.id, "productId" to it.productId, "batchId" to it.batchId, "quantity" to it.quantity, "sellingPrice" to it.sellingPrice, "purchasePrice" to it.purchasePrice, "revenue" to it.revenue, "profit" to it.profit, "soldAt" to it.soldAt.toString(), "source" to it.source.name, "checkoutId" to it.checkoutId, "originalSaleId" to it.originalSaleId, "unitScale" to it.unitScale, "unit" to it.unit) },
                        ),
                    "adjustments" to
                        JSONArray(
                            db
                                .stockAdjustmentDao()
                                .getRecentAdjustments(Int.MAX_VALUE)
                                .first()
                                .map { row("id" to it.id, "productId" to it.productId, "batchId" to it.batchId, "adjustmentType" to it.adjustmentType.name, "quantity" to it.quantity, "notes" to it.notes, "adjustedAt" to it.adjustedAt.toString(), "unitCost" to it.unitCost, "unitScale" to it.unitScale, "unit" to it.unit) },
                        ),
                    "bills" to
                        JSONArray(
                            db
                                .checkoutDao()
                                .observeAll()
                                .first()
                                .map { row("id" to it.id, "requestKey" to it.requestKey, "paymentMethod" to it.paymentMethod, "totalPaise" to it.totalPaise, "receiptText" to it.receiptText, "createdAt" to it.createdAt, "cashPaise" to it.cashPaise, "upiPaise" to it.upiPaise, "linesJson" to it.linesJson, "acceptedLossPaise" to it.acceptedLossPaise, "cashSessionId" to it.cashSessionId, "billDiscountPaise" to it.billDiscountPaise, "roundOffPaise" to it.roundOffPaise, "voidedAt" to it.voidedAt, "voidReason" to it.voidReason) },
                        ),
                    "drafts" to JSONArray(db.shopStateDao().allDrafts().map { row("id" to it.id, "state" to it.state, "payload" to it.payload, "updatedAt" to it.updatedAt, "billDiscountPaise" to it.billDiscountPaise) }),
                    "priceChanges" to JSONArray(db.settingsDao().priceChanges().map { row("id" to it.id, "productId" to it.productId, "oldPrice" to it.oldPrice, "newPrice" to it.newPrice, "changedAt" to it.changedAt, "reason" to it.reason) }),
                    "settings" to JSONArray(db.settingsDao().all().map { row("id" to it.key, "value" to it.value) }),
                    "operations" to JSONArray(db.shopStateDao().operations().map { row("id" to it.id, "kind" to it.kind, "request" to it.request, "payload" to it.payload, "createdAt" to it.createdAt) }),
                    "sessions" to JSONArray(db.shopStateDao().allSessions().map { row("id" to it.id, "openedAt" to it.openedAt, "openingPaise" to it.openingPaise, "closedAt" to it.closedAt, "countedPaise" to it.countedPaise, "expectedPaise" to it.expectedPaise) }),
                    "movements" to JSONArray(db.shopStateDao().allMovements().map { row("id" to it.id, "sessionId" to it.sessionId, "amountPaise" to it.amountPaise, "note" to it.note, "createdAt" to it.createdAt) }),
                    "profile" to profile?.let { row("storeName" to it.storeName, "address" to it.address, "phone" to it.phone, "gstNumber" to it.gstNumber, "currencySymbol" to it.currencySymbol, "upiId" to it.upiId) },
                ).toString()
            }

        suspend fun restore(contents: String) {
            require(contents.length <= MAX_BACKUP_CHARS) { "Backup exceeds 20 MB" }
            val root = JSONObject(contents)
            require(root.getString("format") == "kirana-backup" && root.getInt("version") in 5..7) { "Unsupported backup format" }
            // Parse required collections before touching the database. Any later failure rolls back all inserts.
            val products = root.getJSONArray("products")
            val batches = root.getJSONArray("batches")
            val sales = root.getJSONArray("sales")
            val adjustments = root.getJSONArray("adjustments")
            val bills = root.getJSONArray("bills")
            val names =
                listOf("products", "batches", "sales", "adjustments", "bills") +
                    (if (root.getInt("version") >= 6) listOf("drafts", "operations", "sessions", "movements") else emptyList()) +
                    (if (root.getInt("version") >= 7) listOf("priceChanges", "settings") else emptyList())
            names.forEach { name ->
                val seen = mutableSetOf<String>()
                root.getJSONArray(name).each { row -> require(seen.add(row.get("id").toString())) { "Duplicate record in backup" } }
            }
            db.withTransaction {
                require(
                    db
                        .productDao()
                        .searchProducts("")
                        .first()
                        .isEmpty() &&
                        db
                            .checkoutDao()
                            .observeAll()
                            .first()
                            .isEmpty() && db.storeProfileDao().getStoreProfile().first() == null && db.shopStateDao().allDrafts().isEmpty() && db.shopStateDao().operations().isEmpty() && db.shopStateDao().allSessions().isEmpty() && db.shopStateDao().allMovements().isEmpty(),
                ) {
                    "Restore requires an empty installation. Existing store data will not be overwritten."
                }
                products.each { r ->
                    val product = ProductEntity(r.getLong("id"), r.getString("barcode"), r.getString("name"), r.getString("category"), r.getDouble("purchasePrice"), r.getDouble("sellingPrice"), r.getInt("minStockLevel"), r.optString("unit", "PCS"), r.optInt("packSize", 1), r.optBoolean("expiryTracked", true), r.optString("alias", ""), r.numberOrNull("mrp"), r.optBoolean("favourite", false))
                    require(product.unit in listOf("PCS", "KG", "L") && product.packSize > 0)
                    require(product.id > 0 && product.barcode.isNotBlank() && product.name.isNotBlank() && product.minStockLevel >= 0)
                    com.kirana.fefoguard.domain.engine.Money
                        .paise(product.purchasePrice)
                    com.kirana.fefoguard.domain.engine.Money
                        .paise(product.sellingPrice)
                    db.productDao().insertProduct(product)
                }
                batches.each { r ->
                    require(r.getInt("quantity") >= 0)
                    val cost = r.numberOrNull("unitCost")
                    cost?.let {
                        com.kirana.fefoguard.domain.engine.Money
                            .paise(it)
                    }
                    db.inventoryBatchDao().insertBatch(InventoryBatchEntity(r.getLong("id"), r.getLong("productId"), r.getInt("quantity"), LocalDate.parse(r.getString("expiryDate")), BatchStatus.valueOf(r.getString("status")), cost))
                }
                sales.each { r ->
                    db.salesHistoryDao().insertSale(
                        SalesHistoryEntity(
                            r.getLong("id"),
                            r.getLong("productId"),
                            r.longOrNull("batchId"),
                            r.getInt("quantity"),
                            r.getDouble("sellingPrice"),
                            r.getDouble("purchasePrice"),
                            r.getDouble("revenue"),
                            r.getDouble("profit"),
                            Instant.parse(r.getString("soldAt")),
                            SaleSource.valueOf(r.getString("source")),
                            r.textOrNull("checkoutId"),
                            r.longOrNull("originalSaleId"),
                            r.optInt("unitScale", 1),
                            r.optString("unit", "PCS"),
                        ),
                    )
                }
                adjustments.each { r -> db.stockAdjustmentDao().insertAdjustment(StockAdjustmentEntity(r.getLong("id"), r.getLong("productId"), r.longOrNull("batchId"), AdjustmentType.valueOf(r.getString("adjustmentType")), r.getInt("quantity"), r.textOrNull("notes"), Instant.parse(r.getString("adjustedAt")), r.numberOrNull("unitCost"), r.optInt("unitScale", 1), r.optString("unit", "PCS"))) }
                bills.each { r -> db.checkoutDao().insert(CheckoutEntity(r.getString("id"), r.getString("requestKey"), r.getString("paymentMethod"), r.getLong("totalPaise"), r.getString("receiptText"), r.getLong("createdAt"), r.optLong("cashPaise", if (r.getString("paymentMethod") == "CASH") r.getLong("totalPaise") else 0), r.optLong("upiPaise", if (r.getString("paymentMethod") == "UPI_QR") r.getLong("totalPaise") else 0), r.optString("linesJson", "[]"), r.optLong("acceptedLossPaise", 0), r.optString("cashSessionId").takeIf { r.has("cashSessionId") && !r.isNull("cashSessionId") }, r.optLong("billDiscountPaise", 0), r.optLong("roundOffPaise", 0), r.longOrNull("voidedAt"), r.textOrNull("voidReason"))) }
                if (root.getInt("version") >= 6) {
                    root.getJSONArray("drafts").each { r ->
                        require(r.getString("state") in listOf("ACTIVE", "HELD", "RECEIVING", "PAYMENT", "CORRUPT"))
                        if (r.getString("state") in listOf("ACTIVE", "HELD")) {
                            CartCodec.decode(r.getString("payload")).forEach { line ->
                                require(line.quantity > 0 && line.discountPercent in 0.0..100.0)
                                requireNotNull(db.productDao().getProductById(line.product.id))
                            }
                        }
                        db.shopStateDao().saveDraft(
                            com.kirana.fefoguard.data.local.entity
                                .DraftBillEntity(r.getString("id"), r.getString("state"), r.getString("payload"), r.getLong("updatedAt"), r.optLong("billDiscountPaise", 0)),
                        )
                    }
                    root.getJSONArray("operations").each { r ->
                        require(r.getString("kind") in listOf("RECEIVE", "REFUND"))
                        if (r.getString("kind") == "REFUND") {
                            val payload = JSONObject(r.getString("payload"))
                            require(payload.getLong("amountPaise") >= 0)
                            require(payload.getString("paymentMethod") in listOf("CASH", "UPI_QR"))
                            requireNotNull(db.salesHistoryDao().getById(payload.getLong("saleId")))
                        }
                        db.shopStateDao().insertOperation(
                            com.kirana.fefoguard.data.local.entity
                                .ShopOperationEntity(r.getString("id"), r.getString("kind"), r.getString("request"), r.getString("payload"), r.getLong("createdAt")),
                        )
                    }
                    root.getJSONArray("sessions").each { r ->
                        require(r.getLong("openingPaise") >= 0 && (r.longOrNull("countedPaise") ?: 0) >= 0)
                        db.shopStateDao().saveSession(
                            com.kirana.fefoguard.data.local.entity
                                .CashSessionEntity(r.getString("id"), r.getLong("openedAt"), r.getLong("openingPaise"), r.longOrNull("closedAt"), r.longOrNull("countedPaise"), r.longOrNull("expectedPaise")),
                        )
                    }
                    val sessions = db.shopStateDao().allSessions()
                    require(sessions.count { it.closedAt == null } <= 1)
                    root.getJSONArray("movements").each { r ->
                        require(sessions.any { it.id == r.getString("sessionId") })
                        db.shopStateDao().insertMovement(
                            com.kirana.fefoguard.data.local.entity
                                .CashMovementEntity(r.getString("id"), r.getString("sessionId"), r.getLong("amountPaise"), r.getString("note"), r.getLong("createdAt")),
                        )
                    }
                    require(db.shopStateDao().allDrafts().count { it.state == "ACTIVE" } <= 1)
                }
                if (root.getInt("version") >= 7) {
                    root.getJSONArray("priceChanges").each { r ->
                        db.settingsDao().insertPriceChange(
                            com.kirana.fefoguard.data.local.entity
                                .PriceChangeEntity(r.getLong("id"), r.getLong("productId"), r.getDouble("oldPrice"), r.getDouble("newPrice"), r.getLong("changedAt"), r.getString("reason")),
                        )
                    }
                    root.getJSONArray("settings").each { r ->
                        db.settingsDao().put(
                            com.kirana.fefoguard.data.local.entity
                                .AppSettingEntity(r.getString("id"), r.getString("value")),
                        )
                    }
                }
                val restoredSales = db.salesHistoryDao().getRecentSales(Int.MAX_VALUE).first()
                // Index once. These checks run per sale, so searching the list inside them would be quadratic.
                val salesById = restoredSales.associateBy { it.id }
                val refundsByOriginal = restoredSales.filter { it.originalSaleId != null }.groupBy { it.originalSaleId }
                restoredSales.forEach { sale ->
                    require(sale.quantity != 0 && sale.unitScale in listOf(1, 1000))
                    require(sale.revenue.isFinite() && sale.profit.isFinite())
                    com.kirana.fefoguard.domain.engine.Money
                        .paise(sale.sellingPrice)
                    com.kirana.fefoguard.domain.engine.Money
                        .paise(sale.purchasePrice)
                    if (sale.originalSaleId != null) {
                        val original = requireNotNull(salesById[sale.originalSaleId])
                        require(sale.quantity < 0 && sale.revenue <= 0 && original.quantity > 0 && original.productId == sale.productId)
                        require(-refundsByOriginal[original.id].orEmpty().sumOf { it.quantity } <= original.quantity)
                    } else {
                        require(sale.quantity > 0 && sale.revenue >= 0)
                    }
                }
                db.checkoutDao().observeAll().first().forEach { bill ->
                    require(bill.totalPaise >= 0 && bill.cashPaise >= 0 && bill.upiPaise >= 0)
                    require(Math.addExact(bill.cashPaise, bill.upiPaise) == bill.totalPaise)
                }
                val restoredProducts =
                    db
                        .productDao()
                        .searchProducts("")
                        .first()
                        .associateBy { it.id }
                val restoredBills =
                    db
                        .checkoutDao()
                        .observeAll()
                        .first()
                        .associateBy { it.id }
                val sessionsById = db.shopStateDao().allSessions().associateBy { it.id }
                val restoredBatches = mutableMapOf<Long, InventoryBatchEntity>()
                restoredProducts.values.forEach { product ->
                    db.inventoryBatchDao().getAllForProduct(product.id).forEach { lot ->
                        require(lot.id > 0)
                        require(product.expiryTracked || lot.expiryDate == LocalDate(9999, 12, 31))
                        restoredBatches[lot.id] = lot
                    }
                }
                restoredSales.forEach { sale ->
                    val product = requireNotNull(restoredProducts[sale.productId])
                    require(sale.unit == product.unit && sale.unitScale == product.unitScale)
                    sale.batchId?.let { require(restoredBatches[it]?.productId == product.id) }
                    sale.checkoutId?.let { require(restoredBills.containsKey(it)) }
                    if (sale.originalSaleId != null) {
                        val original = requireNotNull(salesById[sale.originalSaleId])
                        require(original.originalSaleId == null && sale.batchId == original.batchId && sale.checkoutId == original.checkoutId)
                    }
                }
                restoredSales.filter { it.originalSaleId == null }.forEach { original ->
                    val refunds = refundsByOriginal[original.id].orEmpty()
                    require(-refunds.sumOf { it.revenue } <= original.revenue + 0.000001)
                }
                db.stockAdjustmentDao().getRecentAdjustments(Int.MAX_VALUE).first().forEach { adjustment ->
                    val product = requireNotNull(restoredProducts[adjustment.productId])
                    require(adjustment.quantity > 0 && adjustment.unit == product.unit && adjustment.unitScale == product.unitScale)
                    adjustment.unitCost?.let {
                        com.kirana.fefoguard.domain.engine.Money
                            .paise(it)
                    }
                    adjustment.batchId?.let { require(restoredBatches[it]?.productId == product.id) }
                }
                restoredBills.values.forEach { bill ->
                    require(bill.paymentMethod in listOf("CASH", "UPI_QR", "SPLIT") && bill.acceptedLossPaise >= 0)
                    bill.cashSessionId?.let { require(sessionsById.containsKey(it)) }
                    if (bill.linesJson != "[]") {
                        val lines = CartCodec.decode(bill.linesJson)
                        require(lines.all { it.quantity > 0 && it.discountPercent in 0.0..100.0 })
                        require(lines.sumOf { it.totalPaise } - bill.billDiscountPaise + bill.roundOffPaise == bill.totalPaise)
                    }
                }
                sessionsById.values.forEach { session ->
                    require((session.closedAt == null) == (session.countedPaise == null))
                    require((session.closedAt == null) == (session.expectedPaise == null))
                }
                db.shopStateDao().operations().filter { it.kind == "REFUND" }.forEach { operation ->
                    val payload = JSONObject(operation.payload)
                    if (!payload.isNull("sessionId")) require(sessionsById.containsKey(payload.getString("sessionId")))
                    com.kirana.fefoguard.domain.repository.ReturnDisposition
                        .valueOf(payload.getString("disposition"))
                }
                db.shopStateDao().allDrafts().filter { it.state == "PAYMENT" || it.state == "RECEIVING" }.forEach {
                    val payload = JSONObject(it.payload)
                    if (it.state == "PAYMENT") {
                        require(payload.getString("method") in listOf("CASH", "UPI_QR", "SPLIT"))
                        payload.getString("cash")
                        payload.getString("received")
                    }
                }
                if (!root.isNull("profile")) {
                    val r = root.getJSONObject("profile")
                    db.storeProfileDao().upsertStoreProfile(StoreProfileEntity(1, r.getString("storeName"), r.getString("address"), r.getString("phone"), r.textOrNull("gstNumber"), r.getString("currencySymbol"), r.textOrNull("upiId")))
                }
            }
        }

        private companion object {
            const val MAX_BACKUP_CHARS = 20_000_000
        }

        private suspend fun JSONArray.each(block: suspend (JSONObject) -> Unit) {
            for (index in 0 until length()) block(getJSONObject(index))
        }

        private fun JSONObject.textOrNull(key: String) = if (isNull(key)) null else getString(key)

        private fun JSONObject.longOrNull(key: String) = if (isNull(key)) null else getLong(key)

        private fun JSONObject.numberOrNull(key: String) = if (isNull(key)) null else getDouble(key)
    }

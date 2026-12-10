package com.kirana.fefoguard.ui.inventory

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kirana.fefoguard.MainActivity
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class InventoryScreenTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: FefoGuardDatabase

    @Before
    fun setup() {
        hiltRule.inject()
        runBlocking {
            database.clearAllTables()
        }
    }

    @Test
    fun sellFromRowOpensCheckoutWithoutDeductingStock() =
        runBlocking {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())

            val productId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "111",
                        name = "Apple",
                        category = "Fruit",
                        purchasePrice = 1.0,
                        sellingPrice = 2.0,
                        minStockLevel = 10,
                    ),
                )

            // Earliest expiring batch
            val earlyBatchId =
                database.inventoryBatchDao().insertBatch(
                    InventoryBatchEntity(
                        productId = productId,
                        quantity = 5,
                        expiryDate = today.plus(DatePeriod(days = 2)),
                        status = BatchStatus.ACTIVE,
                    ),
                )

            // Later expiring batch
            val lateBatchId =
                database.inventoryBatchDao().insertBatch(
                    InventoryBatchEntity(
                        productId = productId,
                        quantity = 5,
                        expiryDate = today.plus(DatePeriod(days = 10)),
                        status = BatchStatus.ACTIVE,
                    ),
                )

            // Navigate to Inventory screen
            composeTestRule.onNodeWithText("Inventory").performClick()

            // Wait for list to load
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule.onAllNodes(hasText("Apple")).fetchSemanticsNodes().size >= 2
            }

            // We have two rows for "Apple". Let's click the second one's Sell button.
            composeTestRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasContentDescription("Sell"),
                )[1]
                .performClick()

            // Let DB transaction complete
            Thread.sleep(500)

            // Quick Sell only opens checkout. Stock must not change until payment is confirmed.
            val earlyBatch = database.inventoryBatchDao().getBatchById(earlyBatchId)
            val lateBatch = database.inventoryBatchDao().getBatchById(lateBatchId)

            assertEquals("Quick Sell must not deduct stock before payment", 5, earlyBatch?.quantity)
            assertEquals("Later batch should remain unchanged", 5, lateBatch?.quantity)
        }
}

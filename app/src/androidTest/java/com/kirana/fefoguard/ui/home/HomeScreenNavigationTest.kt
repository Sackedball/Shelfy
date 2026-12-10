package com.kirana.fefoguard.ui.home

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class HomeScreenNavigationTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: FefoGuardDatabase

    @Before
    fun setup() {
        hiltRule.inject()
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        runBlocking {
            // Seed products with batches of different expiry tiers
            val milkId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "12345",
                        name = "Test Milk",
                        category = "Dairy",
                        purchasePrice = 2.0,
                        sellingPrice = 3.0,
                        minStockLevel = 5,
                    ),
                )
            // Critical: expires in 2 days
            database.inventoryBatchDao().insertBatch(
                InventoryBatchEntity(
                    productId = milkId,
                    quantity = 10,
                    expiryDate = today.plus(DatePeriod(days = 2)),
                    status = BatchStatus.ACTIVE,
                ),
            )

            val breadId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "12346",
                        name = "Test Bread",
                        category = "Bakery",
                        purchasePrice = 1.5,
                        sellingPrice = 2.5,
                        minStockLevel = 3,
                    ),
                )
            // Warning: expires in 5 days
            database.inventoryBatchDao().insertBatch(
                InventoryBatchEntity(
                    productId = breadId,
                    quantity = 8,
                    expiryDate = today.plus(DatePeriod(days = 5)),
                    status = BatchStatus.ACTIVE,
                ),
            )

            val riceId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "12347",
                        name = "Test Rice",
                        category = "Grains",
                        purchasePrice = 3.0,
                        sellingPrice = 5.0,
                        minStockLevel = 2,
                    ),
                )
            // Safe: expires in 30 days
            database.inventoryBatchDao().insertBatch(
                InventoryBatchEntity(
                    productId = riceId,
                    quantity = 20,
                    expiryDate = today.plus(DatePeriod(days = 30)),
                    status = BatchStatus.ACTIVE,
                ),
            )

            val juiceId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "12348",
                        name = "Test Juice",
                        category = "Beverages",
                        purchasePrice = 1.0,
                        sellingPrice = 2.0,
                        minStockLevel = 5,
                    ),
                )
            // Expired: expired yesterday
            database.inventoryBatchDao().insertBatch(
                InventoryBatchEntity(
                    productId = juiceId,
                    quantity = 5,
                    expiryDate = today.plus(DatePeriod(days = -1)),
                    status = BatchStatus.ACTIVE,
                ),
            )
        }
    }

    private fun navigateBackToHome() {
        composeTestRule.onNodeWithText("Home").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Urgent")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun tappingExpiredNavigatesToInventory() {
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Expired")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Expired").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("All")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Test Juice")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Juice").assertExists()
        composeTestRule.onNodeWithText("Test Rice").assertDoesNotExist()
    }

    @Test
    fun tappingCriticalNavigatesToInventory() {
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Urgent")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Urgent").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("All")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Test Milk")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Milk").assertExists()
        composeTestRule.onNodeWithText("Test Rice").assertDoesNotExist()
    }

    @Test
    fun tappingWarningNavigatesToInventory() {
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Soon")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Soon").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("All")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Test Bread")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Bread").assertExists()
        composeTestRule.onNodeWithText("Test Rice").assertDoesNotExist()
    }

    @Test
    fun tappingSafeNavigatesToInventory() {
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("In date")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("In date").performScrollTo()
        composeTestRule.onNodeWithText("In date").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("All")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Test Rice")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Test Rice").assertExists()
        composeTestRule.onNodeWithText("Test Milk").assertDoesNotExist()
    }

    @Test
    fun promoPricingActionWorksPerItem() {
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule
                .onAllNodes(
                    hasText("Apply 30% Promo"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        // Tap the promo button — verifies it doesn't crash from a zero-arg function mismatch
        // (the exact bug from the prototype documented in ROUND1_AUDIT.md).
        composeTestRule.onNodeWithText("Apply 30% Promo").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasText("Active Cart")).fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule
                    .onAllNodes(
                        hasText("2.10", substring = true),
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
        }
    }

    @Test
    fun emptyStateShowsWhenNoProducts() {
        // Clear the database
        runBlocking {
            database.clearAllTables()
        }
        // Navigate to Home (it should already be there but force a re-render)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule
                .onAllNodes(hasText("No inventory found. Scan a product to start."))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule
            .onNodeWithText(
                "No inventory found. Scan a product to start.",
            ).assertExists()
    }
}

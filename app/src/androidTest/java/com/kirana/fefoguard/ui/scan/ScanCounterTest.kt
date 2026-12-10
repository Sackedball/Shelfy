package com.kirana.fefoguard.ui.scan

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.kirana.fefoguard.MainActivity
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.cart.CartManager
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

/** The barcode-entry field on Scan: what a USB/Bluetooth scanner's Enter key (or the Done key) triggers. */
@HiltAndroidTest
class ScanCounterTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: FefoGuardDatabase

    @Inject
    lateinit var cartManager: CartManager

    @Before
    fun setup() {
        hiltRule.inject()
        runBlocking {
            database.clearAllTables()
            val productId =
                database.productDao().insertProduct(
                    ProductEntity(
                        barcode = "8901234",
                        name = "Counter Milk",
                        category = "Dairy",
                        purchasePrice = 15.0,
                        sellingPrice = 20.0,
                        minStockLevel = 2,
                    ),
                )
            database.inventoryBatchDao().insertBatch(
                InventoryBatchEntity(
                    productId = productId,
                    quantity = 5,
                    expiryDate = Clock.System.todayIn(TimeZone.currentSystemDefault()).plus(DatePeriod(days = 10)),
                    status = BatchStatus.ACTIVE,
                ),
            )
        }
    }

    @Test
    fun enterKeyOnTypedBarcodeAddsTheItemToTheBill() {
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.onNodeWithText("Barcode").performTextInput("8901234")

        composeTestRule.onNodeWithText("Barcode").performImeAction()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            cartManager.cart.value.any { it.product.barcode == "8901234" }
        }
    }

    @Test
    fun tappingAQuickItemAddsOnePackToTheBillInOneTap() {
        runBlocking {
            val milk = database.productDao().getProductByBarcode("8901234")!!
            database.productDao().updateProduct(milk.copy(favourite = true))
        }
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Counter Milk").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("Counter Milk").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            cartManager.cart.value.any { it.product.barcode == "8901234" }
        }
    }

    @Test
    fun unknownBarcodeOffersToAddItAsAProductWithTheBarcodeFilledIn() {
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.onNodeWithText("Barcode").performTextInput("000111")

        composeTestRule.onNodeWithText("Barcode").performImeAction()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Add this product").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Add this product").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Add New Product").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("000111").assertExists()
    }
}

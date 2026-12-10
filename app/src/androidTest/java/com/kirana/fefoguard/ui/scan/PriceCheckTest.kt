package com.kirana.fefoguard.ui.scan

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import javax.inject.Inject

/** Price-check mode: scan (or type) a code to see price and stock without touching the bill. Needs the camera panel. */
@HiltAndroidTest
class PriceCheckTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val cameraPermission =
        object : ExternalResource() {
            override fun before() {
                val packageName = ApplicationProvider.getApplicationContext<android.content.Context>().packageName
                InstrumentationRegistry
                    .getInstrumentation()
                    .uiAutomation
                    .grantRuntimePermission(packageName, Manifest.permission.CAMERA)
            }
        }

    @get:Rule(order = 2)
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
    fun priceCheckShowsPriceAndStockWithoutAddingToTheBill() {
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.onNodeWithText("Price").performClick()
        composeTestRule.onNodeWithText("Barcode").performTextInput("8901234")

        composeTestRule.onNodeWithText("Barcode").performImeAction()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("In stock: 5", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(cartManager.cart.value.isEmpty())
    }
}

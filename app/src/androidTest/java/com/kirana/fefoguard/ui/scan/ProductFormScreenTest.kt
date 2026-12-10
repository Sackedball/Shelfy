package com.kirana.fefoguard.ui.scan

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.kirana.fefoguard.MainActivity
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.ProductEntity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class ProductFormScreenTest {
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
            database.productDao().insertProduct(
                ProductEntity(
                    barcode = "12345",
                    name = "Existing Product",
                    category = "Snacks",
                    purchasePrice = 1.0,
                    sellingPrice = 2.0,
                    minStockLevel = 10,
                ),
            )
        }
    }

    @Test
    fun newProductMode_showsEmptyFields() {
        // Navigate to manual add
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.onNodeWithText("Add Product Manually").performClick()

        // Wait for screen
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasText("Add New Product"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }

        // The Scan screen also has a "Barcode" field. Wait until the transition has left only the form's field.
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodesWithText("Barcode").fetchSemanticsNodes().size == 1
        }

        // Verify barcode is empty and editable
        composeTestRule.onNodeWithText("Barcode").performTextInput("999")
        composeTestRule.onNodeWithText("999").assertExists()
    }

    @Test
    fun expiryPickerOpensFromManualEntry() {
        composeTestRule.onNodeWithText("Scan").performClick()
        composeTestRule.onNodeWithText("Add Product Manually").performClick()
        composeTestRule.onNodeWithText("Expiry (Select Date)").performScrollTo().performClick()
        composeTestRule.onNodeWithText("OK").assertExists()
    }
}

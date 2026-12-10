package com.kirana.fefoguard.ui.more

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.kirana.fefoguard.MainActivity
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.repository.ProductRepositoryImpl
import com.kirana.fefoguard.data.repository.SalesRepositoryImpl
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class SalesHistoryScreenTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var db: FefoGuardDatabase

    @Before fun seed() =
        runBlocking {
            hilt.inject()
            val products = ProductRepositoryImpl(db)
            products.addProductManual(
                ProductEntity(
                    barcode = "refund",
                    name = "Refund Product",
                    category = "Test",
                    purchasePrice = 10.0,
                    sellingPrice = 20.0,
                ),
                10,
                10.0,
                LocalDate(2030, 1, 1),
            )
            SalesRepositoryImpl(
                db,
            ).recordSaleFefo(
                products.getProductByBarcode("refund")!!.id,
                2,
                SaleSource.SCAN,
                null,
                null,
            )
        }

    @Test fun historyRowsDoNotOverlapAndRefundCreatesReversal() {
        compose.onNodeWithText("More").performClick()
        // The row can sit under the floating dock after scrolling, so invoke its click action directly.
        compose
            .onNodeWithText("Sales History")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Refund Product")).fetchSemanticsNodes().isNotEmpty()
        }
        val name = compose.onNodeWithText("Refund Product").fetchSemanticsNode().boundsInRoot
        val summary =
            compose
                .onNode(
                    hasText("Quantity: 2", substring = true),
                ).fetchSemanticsNode()
                .boundsInRoot
        assertTrue("Product and financial text must not overlap", name.bottom <= summary.top)
        compose.onNodeWithText("Refund / return").performClick()
        compose.onNodeWithText("Confirm refund").performClick()
        compose.waitUntil(5000) {
            compose
                .onAllNodes(
                    hasText("Quantity: -1", substring = true),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
    }
}

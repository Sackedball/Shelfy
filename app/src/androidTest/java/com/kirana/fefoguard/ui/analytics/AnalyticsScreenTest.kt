package com.kirana.fefoguard.ui.analytics

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kirana.fefoguard.MainActivity
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.BatchStatus
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.SaleSource
import com.kirana.fefoguard.data.local.entity.SalesHistoryEntity
import com.kirana.fefoguard.data.local.entity.StockAdjustmentEntity
import com.kirana.fefoguard.domain.repository.AnalyticsRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

@HiltAndroidTest
class AnalyticsScreenTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: FefoGuardDatabase

    @Inject
    lateinit var analyticsRepository: AnalyticsRepository

    @Before
    fun setup() {
        hiltRule.inject()
        runBlocking {
            database.clearAllTables()
        }
    }

    @Test
    fun analyticsScreen_withZeroData_showsEmptyStates() {
        composeTestRule.onNodeWithText("Analytics").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasText("No data available yet."),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }

        val emptyNodes =
            composeTestRule
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasText("No data available yet."),
                ).fetchSemanticsNodes()
        assert(emptyNodes.size == 4) { "Expected 4 empty state messages, got ${emptyNodes.size}" }
    }

    @Test
    fun analyticsScreen_withRealData_showsValuesFromRepository() =
        runBlocking<Unit> {
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
            val now = Clock.System.now()
            val product =
                ProductEntity(
                    id = 1L,
                    barcode = "123",
                    name = "Test Pdt",
                    category = "Cat",
                    purchasePrice = 10.0,
                    sellingPrice = 20.0,
                    minStockLevel = 5,
                )
            database.productDao().insertProduct(product)

            val batch =
                InventoryBatchEntity(
                    id = 1L,
                    productId = 1L,
                    quantity = 50,
                    expiryDate = today,
                    status = BatchStatus.ACTIVE,
                )
            database.inventoryBatchDao().insertBatch(batch)

            val sale =
                SalesHistoryEntity(
                    productId = 1L,
                    batchId = 1L,
                    quantity = 5,
                    sellingPrice = 20.0,
                    purchasePrice = 10.0,
                    revenue = 100.0,
                    profit = 50.0,
                    soldAt = now,
                    source = SaleSource.MANUAL_LIST_SELL,
                )
            database.salesHistoryDao().insertSale(sale)

            val adj =
                StockAdjustmentEntity(
                    productId = 1L,
                    batchId = 1L,
                    adjustmentType = AdjustmentType.DAMAGED,
                    quantity = 2,
                    notes = null,
                    adjustedAt = now,
                )
            database.stockAdjustmentDao().insertAdjustment(adj)

            val revProf = analyticsRepository.getRevenueProfitSummary(30).first()
            val catLoss = analyticsRepository.getCategoryLossBreakdown().first()
            val trend = analyticsRepository.getMonthlyLossTrend().first()
            val impact = analyticsRepository.getBeforeVsFefoImpact().first()

            composeTestRule.onNodeWithText("Analytics").performClick()

            val revStr = "₹${"%.2f".format(revProf.totalRevenue)}"
            composeTestRule.waitUntil(timeoutMillis = 5000) {
                composeTestRule
                    .onAllNodes(
                        androidx.compose.ui.test
                            .hasText(revStr),
                    ).fetchSemanticsNodes()
                    .isNotEmpty()
            }

            val catLossStr = "₹${"%.2f".format(catLoss.first().potentialLoss)}"
            assert(
                composeTestRule
                    .onAllNodes(
                        androidx.compose.ui.test
                            .hasText(catLossStr),
                    ).fetchSemanticsNodes()
                    .isNotEmpty(),
            )

            val trendStr = "₹${"%.2f".format(trend.first().lossAmount)}"
            assert(
                composeTestRule
                    .onAllNodes(
                        androidx.compose.ui.test
                            .hasText(trendStr),
                    ).fetchSemanticsNodes()
                    .isNotEmpty(),
            )

            composeTestRule.onNodeWithText("Recorded stock loss - last 30 days").assertExists()
            composeTestRule.onNodeWithText("Estimated Savings:").assertDoesNotExist()
        }
}

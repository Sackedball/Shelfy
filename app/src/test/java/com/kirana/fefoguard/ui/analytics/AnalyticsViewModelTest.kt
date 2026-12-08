package com.kirana.fefoguard.ui.analytics

import com.kirana.fefoguard.domain.repository.AnalyticsRepository
import com.kirana.fefoguard.domain.repository.CategoryLoss
import com.kirana.fefoguard.domain.repository.FefoImpact
import com.kirana.fefoguard.domain.repository.MonthlyLoss
import com.kirana.fefoguard.domain.repository.RevenueProfitSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModelTest {
    private class FakeAnalytics : AnalyticsRepository {
        var revenue: RevenueProfitSummary = RevenueProfitSummary(totalRevenue = 824.0, totalProfit = 138.0, unitsSold = 35)
        var categories: List<CategoryLoss> = listOf(CategoryLoss("Bakery", 512.0))
        var failRevenueTimes = 0
        var revenueQueries = 0

        override fun getRevenueProfitSummary(days: Int): Flow<RevenueProfitSummary> =
            flow {
                revenueQueries++
                if (failRevenueTimes > 0) {
                    failRevenueTimes--
                    error("database is busy")
                }
                emit(revenue)
            }

        override fun getCategoryLossBreakdown(): Flow<List<CategoryLoss>> = flowOf(categories)

        override fun getMonthlyLossTrend(): Flow<List<MonthlyLoss>> = flowOf(emptyList())

        override fun getBeforeVsFefoImpact(): Flow<FefoImpact> = flowOf(FefoImpact(0.0, 0.0, 0.0, isEstimate = false))
    }

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    /** A subscriber, so the state flow runs (it only collects its sources while someone is watching). */
    private fun TestScope.watch(viewModel: AnalyticsViewModel) = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    @Test fun everySectionStartsLoadingBeforeAnyResult() {
        val state = AnalyticsUiState()
        assertEquals(SectionState.Loading, state.revenueProfit)
        assertEquals(SectionState.Loading, state.categoryLoss)
        assertEquals(SectionState.Loading, state.monthlyTrend)
        assertEquals(SectionState.Loading, state.fefoImpact)
    }

    @Test fun dataShowsAsSuccessAndNothingRecordedShowsAsEmpty() =
        runTest {
            val viewModel = AnalyticsViewModel(FakeAnalytics())
            watch(viewModel)

            val state = viewModel.uiState.value
            assertEquals(SectionState.Success(RevenueProfitSummary(824.0, 138.0, 35)), state.revenueProfit)
            assertEquals(SectionState.Success(listOf(CategoryLoss("Bakery", 512.0))), state.categoryLoss)
            // "ran and found nothing" is Empty, not Loading: the Round 2 Analytics bug.
            assertEquals(SectionState.Empty, state.monthlyTrend)
            assertEquals(SectionState.Empty, state.fefoImpact)
        }

    @Test fun aSaleFreeRevenueSectionIsEmpty() =
        runTest {
            val repository = FakeAnalytics().apply { revenue = RevenueProfitSummary(0.0, 0.0, 0) }
            val viewModel = AnalyticsViewModel(repository)
            watch(viewModel)

            assertEquals(SectionState.Empty, viewModel.uiState.value.revenueProfit)
        }

    @Test fun aFailingSectionShowsItsOwnErrorAndLeavesTheOthersAlone() =
        runTest {
            val repository = FakeAnalytics().apply { failRevenueTimes = 1 }
            val viewModel = AnalyticsViewModel(repository)
            watch(viewModel)

            val state = viewModel.uiState.value
            assertEquals(SectionState.Error("database is busy"), state.revenueProfit)
            assertTrue(state.categoryLoss is SectionState.Success)
        }

    @Test fun retryRunsTheFailedQueryAgainAndRecovers() =
        runTest {
            val repository = FakeAnalytics().apply { failRevenueTimes = 1 }
            val viewModel = AnalyticsViewModel(repository)
            watch(viewModel)
            assertTrue(viewModel.uiState.value.revenueProfit is SectionState.Error)

            viewModel.retry()

            assertTrue(viewModel.uiState.value.revenueProfit is SectionState.Success)
            assertEquals(2, repository.revenueQueries)
        }

    @Test fun retryThatFailsAgainStaysOnTheErrorWithoutCrashing() =
        runTest {
            val repository = FakeAnalytics().apply { failRevenueTimes = 2 }
            val viewModel = AnalyticsViewModel(repository)
            watch(viewModel)

            viewModel.retry()
            assertTrue(viewModel.uiState.value.revenueProfit is SectionState.Error)

            viewModel.retry()
            assertTrue(viewModel.uiState.value.revenueProfit is SectionState.Success)
        }
}

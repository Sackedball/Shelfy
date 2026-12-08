package com.kirana.fefoguard.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.domain.repository.AnalyticsRepository
import com.kirana.fefoguard.domain.repository.CategoryLoss
import com.kirana.fefoguard.domain.repository.FefoImpact
import com.kirana.fefoguard.domain.repository.MonthlyLoss
import com.kirana.fefoguard.domain.repository.RevenueProfitSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

sealed interface SectionState<out T> {
    object Loading : SectionState<Nothing>

    object Empty : SectionState<Nothing>

    data class Success<T>(
        val data: T,
    ) : SectionState<T>

    data class Error(
        val message: String,
    ) : SectionState<Nothing>
}

data class AnalyticsUiState(
    val revenueProfit: SectionState<RevenueProfitSummary> = SectionState.Loading,
    val categoryLoss: SectionState<List<CategoryLoss>> = SectionState.Loading,
    val monthlyTrend: SectionState<List<MonthlyLoss>> = SectionState.Loading,
    val fefoImpact: SectionState<FefoImpact> = SectionState.Loading,
)

@HiltViewModel
class AnalyticsViewModel
    @Inject
    constructor(
        private val analyticsRepository: AnalyticsRepository,
    ) : ViewModel() {
        /** Bumped by [retry]. A failed flow has ended, so each section starts its query again when this changes. */
        private val attempt = MutableStateFlow(0)

        fun retry() = attempt.update { it + 1 }

        /** One section: run [query], turn each result into a state with [toState], and show a failure in that section only. */
        private fun <T, R> section(
            query: () -> Flow<T>,
            toState: (T) -> SectionState<R>,
        ): Flow<SectionState<R>> =
            attempt.flatMapLatest {
                query()
                    .map(toState)
                    .catch { emit(SectionState.Error(it.message ?: "Unknown Error")) }
            }

        private val revenueProfitFlow =
            section({ analyticsRepository.getRevenueProfitSummary(30) }) { summary ->
                if (summary.unitsSold == 0 && summary.totalRevenue == 0.0) {
                    SectionState.Empty
                } else {
                    SectionState.Success(summary)
                }
            }

        private val categoryLossFlow =
            section({ analyticsRepository.getCategoryLossBreakdown() }) { list ->
                if (list.isEmpty() || list.all { it.potentialLoss == 0.0 }) {
                    SectionState.Empty
                } else {
                    SectionState.Success(list)
                }
            }

        private val monthlyTrendFlow =
            section({ analyticsRepository.getMonthlyLossTrend() }) { list ->
                if (list.isEmpty() || list.all { it.lossAmount == 0.0 }) {
                    SectionState.Empty
                } else {
                    SectionState.Success(list)
                }
            }

        private val fefoImpactFlow =
            section({ analyticsRepository.getBeforeVsFefoImpact() }) { impact ->
                if (impact.beforeFefoLoss == 0.0 && impact.withFefoLoss == 0.0) {
                    SectionState.Empty
                } else {
                    SectionState.Success(impact)
                }
            }

        val uiState: StateFlow<AnalyticsUiState> =
            combine(
                revenueProfitFlow,
                categoryLossFlow,
                monthlyTrendFlow,
                fefoImpactFlow,
            ) { rev, cat, month, fefo ->
                AnalyticsUiState(
                    revenueProfit = rev,
                    categoryLoss = cat,
                    monthlyTrend = month,
                    fefoImpact = fefo,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = AnalyticsUiState(),
            )
    }

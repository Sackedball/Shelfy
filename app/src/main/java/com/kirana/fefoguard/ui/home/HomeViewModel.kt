package com.kirana.fefoguard.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kirana.fefoguard.data.local.entity.BatchWithProduct
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.data.local.entity.StoreProfileEntity
import com.kirana.fefoguard.domain.cart.CartManager
import com.kirana.fefoguard.domain.engine.BatchAnalysis
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.domain.engine.FefoEngine
import com.kirana.fefoguard.domain.engine.GlobalRisk
import com.kirana.fefoguard.domain.engine.StockStatus
import com.kirana.fefoguard.domain.repository.AnalyticsRepository
import com.kirana.fefoguard.domain.repository.ProductRepository
import com.kirana.fefoguard.domain.repository.StoreProfileRepository
import com.kirana.fefoguard.domain.usecase.GetNotificationsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeDashboardData(
    val totalRealizedLoss: Double = 0.0,
    val totalPredictedLoss: Double = 0.0,
    val statusCounts: Map<BatchStatusTier, Int> = emptyMap(),
    val sellFirstList: List<Pair<BatchWithProduct, BatchAnalysis>> = emptyList(),
    val restockList: List<com.kirana.fefoguard.domain.repository.RestockItem> = emptyList(),
    val riskScore: GlobalRisk = GlobalRisk(0, "Safe"),
    val smartRecommendation: Pair<BatchWithProduct, BatchAnalysis>? = null,
    val storeProfile: StoreProfileEntity? = null,
    val hasAlerts: Boolean = false,
)

sealed interface HomeUiState {
    object Loading : HomeUiState

    data class Success(
        val data: HomeDashboardData,
    ) : HomeUiState

    data class Error(
        val message: String,
    ) : HomeUiState

    object Empty : HomeUiState
}

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val productRepository: ProductRepository,
        private val analyticsRepository: AnalyticsRepository,
        private val getNotificationsUseCase: GetNotificationsUseCase,
        private val storeProfileRepository: StoreProfileRepository,
        private val database: com.kirana.fefoguard.data.local.FefoGuardDatabase,
        private val cartManager: CartManager,
        settings: com.kirana.fefoguard.data.repository.SettingsRepository,
        private val reports: com.kirana.fefoguard.data.repository.ReportsRepository,
    ) : ViewModel() {
        val discountTiers: kotlinx.coroutines.flow.StateFlow<List<com.kirana.fefoguard.data.repository.DiscountTier>> =
            settings.discountTiers().stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                com.kirana.fefoguard.data.repository.DiscountTiers.Default,
            )

        private val mutableActionError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

        /** The reason the last add-to-bill or demo-data action failed, until the screen dismisses it. */
        val actionError: StateFlow<String?> = mutableActionError

        fun dismissActionError() {
            mutableActionError.value = null
        }

        fun addToCart(
            product: ProductEntity,
            discountPercent: Double = 0.0,
        ) {
            viewModelScope.launch {
                runCatching { cartManager.addItem(product, product.packSize, discountPercent) }.onFailure {
                    mutableActionError.value =
                        it.message
                }
            }
        }

        fun seedDemoData() {
            viewModelScope.launch {
                runCatching {
                    com.kirana.fefoguard.data.local.seeder.DemoDataSeeder
                        .seed(database)
                }.onFailure {
                    mutableActionError.value =
                        it.message
                }
            }
        }

        val uiState: StateFlow<HomeUiState> =
            combine(
                productRepository.getHomeDashboardData(),
                analyticsRepository.getBeforeVsFefoImpact(),
                getNotificationsUseCase(),
                storeProfileRepository.getStoreProfile(),
            ) { dashboardData, fefoImpact, notificationSummary, profile ->
                if (dashboardData.productCount == 0 && dashboardData.batchesWithAnalysis.isEmpty()) {
                    HomeUiState.Empty
                } else {
                    val data = dashboardData.batchesWithAnalysis

                    // Replaced manual count logic with data from NotificationSummary
                    val statusCounts = data.groupingBy { it.second.status }.eachCount()
                    val sellFirstList = data.filter { it.second.status == BatchStatusTier.CRITICAL }
                    val restockList = dashboardData.restock
                    // Stock without an expiry date cannot expire, so it must not dilute the expiry risk score.
                    val expiring = data.filter { it.first.product.expiryTracked }
                    val exposure =
                        expiring.sumOf {
                            it.first.batch.quantity *
                                (
                                    (it.first.batch.unitCost ?: it.first.product.purchasePrice) /
                                        it.first.product.unitScale
                                )
                        }
                    val score =
                        if (exposure == 0.0) {
                            0
                        } else {
                            (
                                expiring.sumOf {
                                    val risk =
                                        FefoEngine
                                            .analyzeBatch(
                                                it.first.batch.expiryDate,
                                                it.first.batch.quantity,
                                                it.first.batch.unitCost ?: it.first.product.purchasePrice,
                                                0,
                                                it.second.dailyRate,
                                                unitScale = it.first.product.unitScale,
                                            ).riskScore
                                    risk * it.first.batch.quantity *
                                        (
                                            (it.first.batch.unitCost ?: it.first.product.purchasePrice) /
                                                it.first.product.unitScale
                                        )
                                } / exposure
                            ).toInt()
                        }
                    val riskScore =
                        GlobalRisk(
                            score,
                            if (score >=
                                75
                            ) {
                                "High"
                            } else if (score >= 40) {
                                "Moderate"
                            } else {
                                "Safe"
                            },
                        )
                    val smartRecommendation = sellFirstList.maxByOrNull { it.second.riskScore }

                    val totalPredictedLoss = data.sumOf { it.second.expectedLoss }

                    HomeUiState.Success(
                        HomeDashboardData(
                            totalRealizedLoss = fefoImpact.withFefoLoss,
                            totalPredictedLoss = totalPredictedLoss,
                            statusCounts = statusCounts,
                            sellFirstList = sellFirstList.sortedBy { it.second.daysLeft },
                            restockList = restockList,
                            riskScore = riskScore,
                            smartRecommendation = smartRecommendation,
                            storeProfile = profile,
                            hasAlerts = notificationSummary.hasAlerts,
                        ),
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = HomeUiState.Loading,
            )

        /** Today's takings, refreshed whenever the dashboard changes (a sale, a refund and a void all change stock). */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val todaySummary: StateFlow<com.kirana.fefoguard.domain.engine.TodaySummary?> =
            uiState
                .mapLatest { runCatching { reports.today() }.getOrNull() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

        fun applyPromo(
            batchId: Long,
            discountPercentage: Double,
            onReady: () -> Unit = {},
        ) {
            viewModelScope.launch {
                val state = uiState.value as? HomeUiState.Success ?: return@launch
                val item =
                    state.data.sellFirstList.firstOrNull { it.first.batch.id == batchId }
                        ?: return@launch
                runCatching {
                    cartManager.addItem(item.first.product, item.first.product.packSize, discountPercentage)
                }.onSuccess { onReady() }.onFailure {
                    mutableActionError.value =
                        it.message
                }
            }
        }
    }

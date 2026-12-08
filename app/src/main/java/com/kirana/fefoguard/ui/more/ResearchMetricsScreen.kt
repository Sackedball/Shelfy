package com.kirana.fefoguard.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.analytics.AnalyticsViewModel
import com.kirana.fefoguard.ui.analytics.SectionState
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.component.SectionHeader
import com.kirana.fefoguard.ui.component.SkeletonLedger
import com.kirana.fefoguard.ui.navigation.Destinations
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.localizedMessage

/**
 * Research metrics: the same measured data as Analytics, as plain mono tables for anyone
 * evaluating the app. No charts, no rounding beyond paise, no fabricated savings.
 */
@Composable
fun ResearchMetricsScreen(viewModel: AnalyticsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val currency = LocalCurrency.current

    Column(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(screenKey(Destinations.ResearchMetrics.route))
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            stringResource(R.string.research_title),
            eyebrow = stringResource(R.string.research_eyebrow).uppercase(),
        )

        SectionHeader(title = stringResource(R.string.analytics_category_title), index = "01")
        Table(uiState.categoryLoss) { rows ->
            rows.map {
                it.category to
                    Rupees.format(it.potentialLoss, currency)
            }
        }

        SectionHeader(title = stringResource(R.string.analytics_trend_title), index = "02")
        Table(uiState.monthlyTrend) { rows ->
            rows.map {
                it.monthYear to
                    Rupees.format(it.lossAmount, currency)
            }
        }

        SectionHeader(title = stringResource(R.string.recorded_loss_title), index = "03")
        when (val s = uiState.fefoImpact) {
            is SectionState.Success ->
                Column(Modifier.padding(horizontal = Space.Gutter)) {
                    Text(
                        Rupees.format(s.data.withFefoLoss, currency),
                        style = Kirana.type.amountLarge,
                        color = colors.ink,
                    )
                    if (s.data.isEstimate) {
                        Text(
                            stringResource(R.string.research_estimate_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.urgent.ink,
                        )
                    }
                    Text(
                        stringResource(R.string.savings_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                }
            else -> Table(s) { emptyList() }
        }
    }
}

@Composable
private fun <T> Table(
    state: SectionState<T>,
    rows: (T) -> List<Pair<String, String>>,
) {
    val colors = Kirana.colors
    when (state) {
        is SectionState.Loading -> SkeletonLedger(rows = 3)
        is SectionState.Empty ->
            Text(
                stringResource(R.string.research_nothing),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = Space.Gutter),
            )
        is SectionState.Error ->
            ErrorState(
                title = stringResource(R.string.analytics_error_title),
                message = localizedMessage(state.message),
            )
        is SectionState.Success ->
            Column(Modifier.padding(horizontal = Space.Gutter)) {
                val data = rows(state.data)
                data.forEachIndexed { i, (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text(
                            k,
                            style = Kirana.type.code,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        Text(v, style = Kirana.type.code, color = colors.ink)
                    }
                    if (i < data.lastIndex) LedgerDivider(start = 0.dp)
                }
            }
    }
}

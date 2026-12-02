package com.kirana.fefoguard.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kirana.fefoguard.R

/**
 * The FEFO engine returns fixed English phrases (its tests and reference values depend on them).
 * These helpers show the shopkeeper the same meaning in the chosen language.
 */
@Composable
fun recommendationLabel(engineText: String): String =
    when (engineText) {
        "REMOVE FROM SHELF" -> stringResource(R.string.rec_remove)
        "SELL FIRST" -> stringResource(R.string.rec_sell_first)
        "MONITOR (Move to front)" -> stringResource(R.string.rec_monitor)
        "SAFE STOCK" -> stringResource(R.string.rec_safe)
        else -> engineText
    }

@Composable
fun riskLevelLabel(engineText: String): String =
    when (engineText) {
        "High" -> stringResource(R.string.risk_high)
        "Moderate" -> stringResource(R.string.risk_moderate)
        "Safe" -> stringResource(R.string.risk_safe)
        else -> engineText
    }

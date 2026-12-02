package com.kirana.fefoguard.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kirana.fefoguard.R

/**
 * Stored unit codes (PCS, KG, L) are data and never change. This turns a code into the short word the
 * shopkeeper reads in the current language. Plain-text receipts and CSV files keep the codes.
 */
@Composable
fun unitLabel(code: String): String =
    when (code) {
        "PCS" -> stringResource(R.string.unit_pcs)
        "KG" -> stringResource(R.string.unit_kg)
        "L" -> stringResource(R.string.unit_l)
        else -> code
    }

/** Localizes the "5 PCS · 2.5 KG" summary built by the analytics repository. */
@Composable
fun localizedQuantitySummary(summary: String): String {
    val pcs = unitLabel("PCS")
    val kg = unitLabel("KG")
    val litre = unitLabel("L")
    return summary
        .split(" · ")
        .joinToString(" · ") { part ->
            val separator = part.lastIndexOf(' ')
            if (separator < 0) {
                part
            } else {
                part.substring(0, separator + 1) +
                    when (part.substring(separator + 1)) {
                        "PCS" -> pcs
                        "KG" -> kg
                        "L" -> litre
                        else -> part.substring(separator + 1)
                    }
            }
        }
}

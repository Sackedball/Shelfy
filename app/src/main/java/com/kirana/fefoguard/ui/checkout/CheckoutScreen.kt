package com.kirana.fefoguard.ui.checkout

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Retained older entry point. It used to render a separate full-screen checkout that could commit
 * a sale before the UPI QR was shown; it now presents the active cart sheet, which always shows
 * the QR before the operator confirms payment. Signature unchanged; [onCheckoutSuccess] is no
 * longer called because the sheet owns the receipt step.
 */
@Deprecated(
    "Use CartBottomSheet; this route opens it.",
    ReplaceWith("CartBottomSheet(onDismissRequest = onBack)"),
)
@Suppress("UNUSED_PARAMETER")
@Composable
fun CheckoutScreen(
    onBack: () -> Unit,
    onCheckoutSuccess: (hasUpi: Boolean) -> Unit,
    viewModel: CheckoutViewModel = hiltViewModel(),
) {
    CartBottomSheet(onDismissRequest = onBack, viewModel = viewModel)
}

package com.kirana.fefoguard.ui.checkout

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Retained older entry point for the standalone QR screen. It now presents the active cart
 * sheet, whose QR step is shown before the sale commits. Signature unchanged.
 */
@Deprecated(
    "Use CartBottomSheet; this route opens it.",
    ReplaceWith("CartBottomSheet(onDismissRequest = onDone)"),
)
@Composable
fun QrPaymentScreen(
    onDone: () -> Unit,
    viewModel: CheckoutViewModel = hiltViewModel(),
) {
    CartBottomSheet(onDismissRequest = onDone, viewModel = viewModel)
}

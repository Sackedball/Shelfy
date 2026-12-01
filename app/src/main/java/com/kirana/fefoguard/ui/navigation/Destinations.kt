@file:Suppress("ktlint:standard:property-naming")

package com.kirana.fefoguard.ui.navigation

sealed class Destinations(
    val route: String,
) {
    data object Checkout : Destinations("checkout")

    data object QrPayment : Destinations("qr_payment")

    object Home : Destinations("home")

    object Inventory : Destinations("inventory") {
        const val routeWithArgs = "inventory?filter={filter}"

        fun withFilter(filter: String?): String = if (filter != null) "inventory?filter=$filter" else "inventory"
    }

    object Scan : Destinations("scan")

    object Analytics : Destinations("analytics")

    object More : Destinations("more")

    // More screen sub-destinations
    object SalesHistory : Destinations("sales_history")

    object AdjustmentLog : Destinations("adjustment_log")

    object Notifications : Destinations("notifications")

    object StoreProfile : Destinations("store_profile")

    object ResearchMetrics : Destinations("research_metrics")

    object ProductForm : Destinations("product_form?barcode={barcode}&edit={edit}") {
        fun createRoute(
            barcode: String?,
            edit: Boolean = false,
        ) = "product_form?barcode=${android.net.Uri.encode(barcode.orEmpty())}&edit=$edit"
    }

    object StockAdjustmentForm : Destinations("adjustment_form?barcode={barcode}") {
        fun createRoute(barcode: String?) =
            if (barcode !=
                null
            ) {
                "adjustment_form?barcode=$barcode"
            } else {
                "adjustment_form"
            }
    }
}

package com.kirana.fefoguard.ui.checkout

import java.net.URLEncoder

object QrUriGenerator {
    fun generateUpiUri(
        upiId: String,
        storeName: String,
        amount: Double,
        note: String = "FefoGuard Checkout",
    ): String {
        val pa = upiId // Do not URL encode pa, Google Pay expects literal @
        val pn = URLEncoder.encode(storeName, "UTF-8").replace("+", "%20")
        val am = String.format(java.util.Locale.US, "%.2f", amount)
        val cu = "INR"
        val tn = URLEncoder.encode(note, "UTF-8").replace("+", "%20")
        return "upi://pay?pa=$pa&pn=$pn&am=$am&cu=$cu&tn=$tn"
    }
}

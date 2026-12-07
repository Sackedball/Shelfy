package com.kirana.fefoguard.ui.checkout

import org.junit.Assert.assertEquals
import org.junit.Test

class QrUriGeneratorTest {
    @Test
    fun `generateUpiUri correctly encodes spaces and formats string`() {
        val result =
            QrUriGenerator.generateUpiUri(
                upiId = "test@upi",
                storeName = "My Super Store",
                amount = 150.50,
            )
        // URLEncoder uses + for spaces by default, but we replace with %20. pa keeps literal @ for UPI apps.
        assertEquals(
            "upi://pay?pa=test@upi&pn=My%20Super%20Store&am=150.50&cu=INR&tn=FefoGuard%20Checkout",
            result,
        )
    }
}

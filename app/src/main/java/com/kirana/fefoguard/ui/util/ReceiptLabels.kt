package com.kirana.fefoguard.ui.util

import android.content.Context
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.engine.ReceiptLabels

fun receiptLabels(context: Context) =
    ReceiptLabels(
        bill = context.getString(R.string.receipt_bill_label),
        subtotal = context.getString(R.string.cart_subtotal),
        discount = context.getString(R.string.receipt_discount_label),
        total = context.getString(R.string.cart_grand_total),
        cash = context.getString(R.string.pay_cash),
        change = context.getString(R.string.receipt_change_label),
        confirmed = context.getString(R.string.receipt_manual_confirmation),
        thanks = context.getString(R.string.receipt_thanks),
        roundOff = context.getString(R.string.cart_round_off),
    )

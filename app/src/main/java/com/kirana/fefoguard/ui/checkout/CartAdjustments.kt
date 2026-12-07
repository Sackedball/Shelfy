package com.kirana.fefoguard.ui.checkout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.util.Rupees

private fun rupeesToPaise(text: String): Long? =
    text
        .trim()
        .takeIf { it.isNotEmpty() }
        ?.toDoubleOrNull()
        ?.let { runCatching { Money.paise(it) }.getOrNull() }

/** Takes rupees off the whole bill. Leave the amount empty or zero to remove it. */
@Composable
fun BillDiscountDialog(
    currentPaise: Long,
    maxPaise: Long,
    currency: String,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(if (currentPaise > 0) Money.rupees(currentPaise).toString() else "") }
    val paise = if (text.isBlank()) 0L else rupeesToPaise(text)
    val valid = paise != null && paise in 0..maxPaise
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cart_bill_discount)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KiranaTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = stringResource(R.string.cart_discount_amount),
                    keyboardType = KeyboardType.Decimal,
                    prefix = currency,
                    isError = !valid,
                    supporting = stringResource(R.string.cart_discount_max, Rupees.format(Money.rupees(maxPaise), currency)),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onApply(paise ?: 0L) }) { Text(stringResource(R.string.cart_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_action)) } },
    )
}

/**
 * Adjust one line: rupees off the line, or a different price per unit for this bill only
 * (which needs a reason). Both are checked again at payment, and the below-cost warning still applies.
 */
@Composable
fun LineAdjustDialog(
    item: CartLineItem,
    currency: String,
    onApply: (lineOffPaise: Long, priceOverridePaise: Long?, reason: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var off by remember { mutableStateOf(if (item.lineOffPaise > 0) Money.rupees(item.lineOffPaise).toString() else "") }
    var price by remember { mutableStateOf(item.priceOverridePaise?.let { Money.rupees(it).toString() } ?: "") }
    var reason by remember { mutableStateOf(item.overrideReason) }
    val offPaise = if (off.isBlank()) 0L else rupeesToPaise(off)
    val pricePaise = if (price.isBlank()) null else rupeesToPaise(price)
    val priceBad = price.isNotBlank() && (pricePaise == null || pricePaise <= 0)
    val unitPrice = pricePaise?.let { Money.rupees(it) } ?: item.product.sellingPrice
    val lineMax = Money.linePaise(unitPrice, item.quantity, item.product.unitScale)
    val offBad = offPaise == null || offPaise !in 0..lineMax
    val reasonMissing = pricePaise != null && reason.isBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.product.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KiranaTextField(
                    value = off,
                    onValueChange = { off = it },
                    label = stringResource(R.string.cart_line_off),
                    keyboardType = KeyboardType.Decimal,
                    prefix = currency,
                    isError = offBad,
                )
                KiranaTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = stringResource(R.string.cart_new_price),
                    keyboardType = KeyboardType.Decimal,
                    prefix = currency,
                    isError = priceBad,
                    supporting = stringResource(R.string.cart_shelf_price, Rupees.format(item.product.sellingPrice, currency)),
                )
                if (price.isNotBlank()) {
                    KiranaTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = stringResource(R.string.cart_price_reason),
                        isError = reasonMissing,
                    )
                }
                val mrp = item.product.mrp
                if (mrp != null && unitPrice > mrp) {
                    Text(
                        stringResource(R.string.cart_above_mrp, Rupees.format(mrp, currency)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !offBad && !priceBad && !reasonMissing,
                onClick = { onApply(offPaise ?: 0L, pricePaise, reason) },
            ) { Text(stringResource(R.string.cart_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_action)) } },
    )
}

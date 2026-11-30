package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.ui.util.unitLabel

@Composable
fun QuantityControl(
    quantity: Int,
    maxStock: Int,
    scale: Int,
    unit: String,
    step: Int,
    onChange: (Int) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var text by remember(quantity) { mutableStateOf(Quantities.format(quantity, scale)) }
    Column {
        ConvxStepperPill(
            quantity,
            maxStock,
            onChange,
            step = step,
            quantityLabel = Quantities.format(quantity, scale) + if (scale == 1) "" else " " + unitLabel(unit),
        )
        TextButton(onClick = { editing = true }) { Text(stringResource(R.string.edit_qty)) }
    }
    if (editing) {
        val parsed = runCatching { Quantities.parse(text, scale) }.getOrNull()
        AlertDialog(
            onDismissRequest = {
                editing = false
            },
            title = { Text(stringResource(R.string.unit_quantity, unitLabel(unit))) },
            text = {
                Column {
                    KiranaTextField(text, {
                        text = it
                    }, stringResource(R.string.field_quantity), keyboardType = KeyboardType.Decimal)
                    Text(
                        stringResource(R.string.stock_available, Quantities.format(maxStock, scale)),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = parsed != null && parsed <= maxStock, onClick = {
                    parsed?.let(onChange)
                    editing =
                        false
                }) { Text(stringResource(R.string.ok_action)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    editing = false
                }) { Text(stringResource(R.string.cancel_action)) }
            },
        )
    }
}

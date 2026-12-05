package com.kirana.fefoguard.ui.scan

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.ProductEntity
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.engine.BillMath
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.unitLabel

/**
 * Pinned and most-sold items as tap targets. One tap adds one pack to the bill; holding opens a small
 * sheet to give a rupee amount instead ("Rs20 of sugar").
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickItemsRow(
    items: List<ProductEntity>,
    onAdd: (ProductEntity, Int) -> Unit,
    onAddAmount: (ProductEntity, String) -> Unit,
) {
    if (items.isEmpty()) return
    val currency = LocalCurrency.current
    var selected by remember { mutableStateOf<ProductEntity?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.quick_items_title), style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.quick_items_hint), style = MaterialTheme.typography.labelSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { product ->
                val packPrice = Rupees.format(Money.rupees(CartLineItem(product, product.packSize).totalPaise), currency)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier =
                        Modifier
                            .heightIn(min = 48.dp)
                            .combinedClickable(
                                onClick = { onAdd(product, product.packSize) },
                                onLongClick = { selected = product },
                                onLongClickLabel = stringResource(R.string.quick_hold_label),
                                role = Role.Button,
                            ),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
                        Text(product.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(packPrice, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
    selected?.let { product ->
        QuickItemDialog(
            product = product,
            onAdd = {
                onAdd(product, it)
                selected = null
            },
            onAddAmount = {
                onAddAmount(product, it)
                selected = null
            },
            onDismiss = { selected = null },
        )
    }
}

@Composable
private fun QuickItemDialog(
    product: ProductEntity,
    onAdd: (Int) -> Unit,
    onAddAmount: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currency = LocalCurrency.current
    var amount by remember { mutableStateOf("") }
    val preview =
        runCatching {
            val (quantity, cost) = BillMath.quantityForAmount(Money.paise(amount.trim().toDouble()), Money.paise(product.sellingPrice), product.unitScale)
            Quantities.format(quantity, product.unitScale) + " " + unitLabel(product.unit) to cost
        }.getOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.cart_shelf_price, Rupees.format(product.sellingPrice, currency)))
                TextButton(onClick = { onAdd(product.packSize) }) {
                    Text(stringResource(R.string.quick_add_pack, Quantities.format(product.packSize, product.unitScale) + " " + unitLabel(product.unit)))
                }
                KiranaTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = stringResource(R.string.quick_amount_label),
                    keyboardType = KeyboardType.Decimal,
                    prefix = currency,
                    supporting = preview?.let { stringResource(R.string.quick_amount_preview, it.first, Rupees.format(Money.rupees(it.second), currency)) },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = preview != null, onClick = { onAddAmount(amount) }) { Text(stringResource(R.string.cart_apply)) }
        },
        dismissButton = {
            Row { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_action)) } }
        },
    )
}

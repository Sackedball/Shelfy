package com.kirana.fefoguard.ui.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.GlassSpinner
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.shakeOn
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.navigation.SharedKeys
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.localizedMessage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Receiving form. New product: identity, pricing, minimum stock and the first lot. Restock: the
 * product's identity is shown read-only (restocking never replaces the product), and only this
 * delivery's cost, quantity and expiry are asked for.
 *
 * The margin preview is display-only arithmetic on what is typed; the ViewModel validates and
 * saves exactly as before.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductFormScreen(
    viewModel: ProductFormViewModel = hiltViewModel(),
    onNavigateUp: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val haptics = rememberHaptics()
    var shake by remember { mutableIntStateOf(0) }
    val sharedKey = remember { SharedKeys.productForm(uiState.barcode.ifBlank { "" }) }

    LaunchedEffect(uiState.success) {
        if (uiState.success) {
            haptics.confirm()
            onNavigateUp()
        }
    }
    LaunchedEffect(uiState.error) {
        if (uiState.error != null) {
            haptics.reject()
            shake++
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState =
        rememberDatePickerState(
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                        // Expiry must be after today (today counts as expired for sale eligibility).
                        return Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneId.of("UTC")).toLocalDate() >
                            LocalDate.now()
                    }
                },
        )
    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let {
                        val dateStr =
                            Instant
                                .ofEpochMilli(
                                    it,
                                ).atZone(ZoneId.of("UTC"))
                                .toLocalDate()
                                .toString()
                        viewModel.updateField(expiryDate = dateStr)
                    }
                }) { Text(stringResource(R.string.ok_action)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDatePicker = false
                }) { Text(stringResource(R.string.cancel_action)) }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (uiState.isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlassSpinner() }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(sharedKey)
            .background(colors.canvas)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            text =
                stringResource(
                    if (uiState.editMode) {
                        R.string.edit_product
                    } else if (uiState.isRestockMode) {
                        R.string.product_form_restock_title
                    } else {
                        R.string.product_form_new_title
                    },
                ),
            eyebrow =
                stringResource(
                    if (uiState.isRestockMode) R.string.product_form_restock_eyebrow else R.string.product_form_new_eyebrow,
                ).uppercase(),
        )

        AnimatedVisibility(
            visible = uiState.error != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            ErrorState(
                title = stringResource(R.string.form_check_title),
                message = localizedMessage(uiState.error.orEmpty()),
            )
        }

        Column(
            Modifier.padding(horizontal = Space.Gutter),
            verticalArrangement = Arrangement.spacedBy(Space.S3),
        ) {
            FormSection(index = "01", title = stringResource(R.string.form_section_product))
            if (uiState.isRestockMode) {
                IdentityCard(
                    name = uiState.name,
                    category = uiState.category,
                    barcode = uiState.barcode,
                    price = uiState.sellingPrice.toDoubleOrNull(),
                )
            } else {
                var scanning by remember { mutableStateOf(false) }
                KiranaTextField(
                    value = uiState.barcode,
                    onValueChange = { viewModel.updateField(barcode = it) },
                    label = stringResource(R.string.field_barcode),
                    readOnly = uiState.isBarcodeReadOnly,
                    mono = true,
                    keyboardType = KeyboardType.Number,
                    trailing =
                        if (uiState.isBarcodeReadOnly) {
                            null
                        } else {
                            {
                                IconButton(onClick = { scanning = true }) {
                                    Icon(KiranaIcons.Camera, contentDescription = stringResource(R.string.form_scan_barcode))
                                }
                            }
                        },
                )
                if (scanning) {
                    BarcodeScanDialog(
                        onScanned = {
                            viewModel.updateField(barcode = it)
                            scanning = false
                        },
                        onDismiss = { scanning = false },
                    )
                }
                KiranaTextField(
                    value = uiState.name,
                    onValueChange = { viewModel.updateField(name = it) },
                    label = stringResource(R.string.field_product_name),
                )
                KiranaTextField(
                    value = uiState.category,
                    onValueChange = { viewModel.updateField(category = it) },
                    label = stringResource(R.string.field_category),
                )
                KiranaTextField(
                    value = uiState.alias,
                    onValueChange = { viewModel.updateField(alias = it) },
                    label = stringResource(R.string.field_alias),
                )
            }

            FormSection(
                index = "02",
                title =
                    stringResource(
                        if (uiState.isRestockMode) R.string.form_section_delivery_cost else R.string.form_section_pricing,
                    ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S3)) {
                KiranaTextField(
                    value = uiState.purchasePrice,
                    onValueChange = { viewModel.updateField(purchasePrice = it) },
                    label = stringResource(R.string.field_purchase_price),
                    keyboardType = KeyboardType.Decimal,
                    prefix = LocalCurrency.current,
                    modifier = Modifier.weight(1f),
                )
                if (!uiState.isRestockMode) {
                    KiranaTextField(
                        value = uiState.sellingPrice,
                        onValueChange = { viewModel.updateField(sellingPrice = it) },
                        label = stringResource(R.string.field_selling_price),
                        keyboardType = KeyboardType.Decimal,
                        prefix = LocalCurrency.current,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (!uiState.isRestockMode) {
                KiranaTextField(
                    value = uiState.mrp,
                    onValueChange = { viewModel.updateField(mrp = it) },
                    label = stringResource(R.string.field_mrp),
                    keyboardType = KeyboardType.Decimal,
                    prefix = LocalCurrency.current,
                )
                val mrpValue = uiState.mrp.toDoubleOrNull()
                val sellingValue = uiState.sellingPrice.toDoubleOrNull()
                if (mrpValue != null && sellingValue != null && sellingValue > mrpValue) {
                    Text(
                        stringResource(R.string.above_mrp_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            MarginPreview(
                cost = uiState.purchasePrice.toDoubleOrNull(),
                price = uiState.sellingPrice.toDoubleOrNull(),
            )

            if (!uiState.isRestockMode) {
                KiranaTextField(
                    value = uiState.minStockLevel,
                    onValueChange = { viewModel.updateField(minStockLevel = it) },
                    label = stringResource(R.string.field_min_stock),
                    keyboardType = KeyboardType.Number,
                    supporting = stringResource(R.string.field_min_stock_help),
                )
            }

            if (!uiState.isRestockMode && !uiState.editMode) {
                com.kirana.fefoguard.ui.component.KiranaSegmented(
                    options =
                        listOf("PCS", "KG", "L").map {
                            com.kirana.fefoguard.ui.util
                                .unitLabel(it)
                        },
                    selectedIndex = listOf("PCS", "KG", "L").indexOf(uiState.unit),
                    onSelect = {
                        viewModel.updateField(unit = listOf("PCS", "KG", "L")[it])
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.track_expiry), modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = uiState.expiryTracked, onCheckedChange = {
                        viewModel.updateField(expiryTracked = it)
                    })
                }
            }
            if (uiState.editMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.show_in_quick_items), modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = uiState.favourite, onCheckedChange = {
                        viewModel.updateField(favourite = it)
                    })
                }
            }
            if (!uiState.isRestockMode) {
                KiranaTextField(
                    value = uiState.packSize,
                    onValueChange = {
                        viewModel.updateField(packSize = it)
                    },
                    label = stringResource(R.string.pack_size),
                    keyboardType = KeyboardType.Decimal,
                )
            }
            if (!uiState.editMode) {
                FormSection(index = "03", title = stringResource(R.string.form_section_lot))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.S3),
                    verticalAlignment = Alignment.Top,
                ) {
                    KiranaTextField(
                        value = uiState.quantity,
                        onValueChange = { viewModel.updateField(quantity = it) },
                        label = stringResource(R.string.field_quantity),
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                        modifier = Modifier.weight(1f),
                    )
                    if (uiState.expiryTracked) {
                        ExpiryButton(
                            expiry = uiState.expiryDate,
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1.2f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.S4))
            ConvxButton(
                text =
                    stringResource(
                        if (uiState.isRestockMode) R.string.form_save_restock else R.string.form_save_new,
                    ),
                onClick = { viewModel.save() },
                loading = uiState.isSaving,
                modifier = Modifier.fillMaxWidth().height(56.dp).shakeOn(shake),
            )
            ConvxButton(
                text = stringResource(R.string.cancel_action),
                onClick = onNavigateUp,
                style = ConvxButtonStyle.Quiet,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun FormSection(
    index: String,
    title: String,
) {
    val colors = Kirana.colors
    Row(
        Modifier.padding(top = Space.S5, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Eyebrow(index, color = colors.accent)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
    }
}

@Composable
private fun IdentityCard(
    name: String,
    category: String,
    barcode: String,
    price: Double?,
) {
    val colors = Kirana.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KiranaShapes.Lg)
            .background(colors.surface)
            .padding(Space.S4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Text(category, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
            Spacer(Modifier.height(6.dp))
            Text(barcode, style = Kirana.type.code, color = colors.inkSecondary)
        }
        if (price != null) {
            Column(horizontalAlignment = Alignment.End) {
                Eyebrow(stringResource(R.string.form_sells_at).uppercase())
                Text(
                    Rupees.format(price, LocalCurrency.current),
                    style = Kirana.type.amount,
                    color = colors.ink,
                )
            }
        }
    }
}

/** Live margin as you type: green when healthy, haldi when thin, chilli when below cost. */
@Composable
private fun MarginPreview(
    cost: Double?,
    price: Double?,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    AnimatedVisibility(
        visible = cost != null && price != null && price > 0.0,
        enter =
            fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        if (cost == null || price == null || price <= 0.0) return@AnimatedVisibility
        val margin = price - cost
        val pct = margin / price * 100.0
        val t =
            when {
                margin < 0 -> colors.danger
                pct < 8.0 -> colors.warning
                else -> colors.success
            }
        Row(
            Modifier
                .clip(
                    KiranaShapes.Sm,
                ).background(t.soft)
                .padding(horizontal = Space.S3, vertical = Space.S2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).clip(KiranaShapes.Pill).background(t.fill))
            Spacer(Modifier.width(8.dp))
            Text(
                text =
                    if (margin <
                        0
                    ) {
                        stringResource(R.string.form_below_cost, Rupees.format(-margin, currency))
                    } else {
                        stringResource(
                            R.string.form_margin_preview,
                            Rupees.format(margin, currency),
                            String.format(java.util.Locale.US, "%.1f", pct),
                        )
                    },
                style = MaterialTheme.typography.labelMedium,
                color = t.ink,
            )
        }
    }
}

/** Expiry field. Shows the chosen date and how far away it is, so a typo'd year is obvious. */
@Composable
private fun ExpiryButton(
    expiry: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    val source = remember { MutableInteractionSource() }
    val date = remember(expiry) { runCatching { LocalDate.parse(expiry) }.getOrNull() }
    val days = date?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) }
    Row(
        modifier
            .height(56.dp)
            .pressScale(source, 0.98f)
            .clip(KiranaShapes.Md)
            .background(colors.surface)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ).padding(horizontal = Space.S3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            KiranaIcons.Clock,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        if (date == null) {
            Text(
                stringResource(R.string.expiry_field),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
                maxLines = 2,
            )
        } else {
            Column {
                Text(
                    date.format(DateTimeFormatter.ofPattern("d MMM yyyy")),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                )
                Text(
                    stringResource(R.string.form_expiry_in_days, days ?: 0L),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

/** A small camera window to fill the barcode field from the pack in hand, instead of typing 13 digits. */
@Composable
private fun BarcodeScanDialog(
    onScanned: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var done by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.form_scan_barcode), style = MaterialTheme.typography.titleMedium)
                BarcodeScannerView(
                    onBarcodeDetected = {
                        if (it.isNotBlank() && !done) {
                            done = true
                            onScanned(it)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(280.dp).clip(MaterialTheme.shapes.medium),
                )
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_action)) }
            }
        }
    }
}

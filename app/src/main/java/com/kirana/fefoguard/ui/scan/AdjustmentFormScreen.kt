package com.kirana.fefoguard.ui.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.data.local.entity.AdjustmentType
import com.kirana.fefoguard.data.local.entity.InventoryBatchEntity
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.GlassSpinner
import com.kirana.fefoguard.ui.component.KiranaSegmented
import com.kirana.fefoguard.ui.component.KiranaTextField
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.component.ScreenTitle
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.shakeOn
import com.kirana.fefoguard.ui.navigation.SharedKeys
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.localizedMessage
import com.kirana.fefoguard.ui.util.unitLabel

/**
 * Stock adjustment: find the product, pick what happened (damaged / missing / spoiled), pick the
 * exact lot, and the quantity. Returns are deliberately absent: they go through the linked sale's
 * refund so revenue and the original lot are restored correctly.
 */
@Composable
fun AdjustmentFormScreen(
    viewModel: AdjustmentFormViewModel = hiltViewModel(),
    onNavigateUp: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = Kirana.colors
    val insets = LocalChromeInsets.current
    val haptics = rememberHaptics()
    var shake by remember { mutableIntStateOf(0) }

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

    val types = remember { AdjustmentType.values().filter { it != AdjustmentType.RETURNED } }
    val typeLabels = types.map { adjustmentTypeLabel(it) }

    Column(
        Modifier
            .fillMaxSize()
            .sharedBoundsKey(SharedKeys.AdjustmentForm)
            .background(colors.canvas)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = insets.calculateTopPadding(), bottom = insets.calculateBottomPadding()),
    ) {
        ScreenTitle(
            text = stringResource(R.string.adjustment_title),
            eyebrow = stringResource(R.string.adjustment_eyebrow).uppercase(),
        )
        AnimatedVisibility(
            visible = uiState.error != null,
            enter = fadeIn() + expandVertically(),
            exit =
                fadeOut() + shrinkVertically(),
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.S2),
            ) {
                KiranaTextField(
                    value = uiState.barcode,
                    onValueChange = { viewModel.updateBarcode(it) },
                    label = stringResource(R.string.field_barcode),
                    mono = true,
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Search,
                    modifier = Modifier.weight(1f),
                )
                ConvxButton(
                    onClick = { viewModel.searchBarcode() },
                    style = ConvxButtonStyle.Secondary,
                    modifier = Modifier.height(56.dp),
                ) {
                    Icon(
                        KiranaIcons.Search,
                        contentDescription = stringResource(R.string.adjustment_find),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (uiState.isLoading) {
                Box(
                    Modifier.fillMaxWidth().padding(Space.S4),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassSpinner()
                }
            }

            val product = uiState.product
            AnimatedVisibility(
                visible = product != null,
                enter = fadeIn() + expandVertically(),
                exit =
                    fadeOut() + shrinkVertically(),
            ) {
                if (product == null) return@AnimatedVisibility
                Column(verticalArrangement = Arrangement.spacedBy(Space.S3)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(
                                KiranaShapes.Lg,
                            ).background(colors.surface)
                            .padding(Space.S4),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                product.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.ink,
                            )
                            Text(
                                product.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                        Text(product.barcode, style = Kirana.type.code, color = colors.inkSecondary)
                    }

                    FormSection(
                        index = "02",
                        title = stringResource(R.string.adjustment_what_happened),
                    )
                    KiranaSegmented(
                        options = typeLabels,
                        selectedIndex = types.indexOf(uiState.type).coerceAtLeast(0),
                        onSelect = { viewModel.updateForm(type = types[it]) },
                        selectedInk = colors.danger.ink,
                    )

                    FormSection(index = "03", title = stringResource(R.string.adjustment_which_lot))
                    if (uiState.batches.isEmpty()) {
                        Text(
                            stringResource(R.string.adjustment_no_lots),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    } else {
                        Column(
                            Modifier.selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(Space.S2),
                        ) {
                            uiState.batches.forEach { batch ->
                                LotOption(
                                    batch = batch,
                                    product = uiState.product!!,
                                    selected = batch.id == uiState.selectedBatchId,
                                    onSelect = {
                                        haptics.tick()
                                        viewModel.updateForm(selectedBatchId = batch.id)
                                    },
                                )
                            }
                        }
                    }

                    FormSection(index = "04", title = stringResource(R.string.adjustment_how_many))
                    KiranaTextField(
                        value = uiState.quantity,
                        onValueChange = { viewModel.updateForm(quantity = it) },
                        label = stringResource(R.string.field_quantity),
                        keyboardType = KeyboardType.Decimal,
                    )
                    KiranaTextField(
                        value = uiState.notes,
                        onValueChange = { viewModel.updateForm(notes = it) },
                        label = stringResource(R.string.field_notes),
                        singleLine = false,
                        imeAction = ImeAction.Done,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(
                                KiranaShapes.Md,
                            ).background(colors.surfaceSunk)
                            .padding(Space.S3),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            KiranaIcons.Refund,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(Space.S2))
                        Text(
                            stringResource(R.string.adjustment_returns_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                    Spacer(Modifier.height(Space.S2))
                    ConvxButton(
                        text = stringResource(R.string.adjustment_save),
                        enabled = !uiState.isSaving,
                        onClick = { viewModel.save() },
                        style = ConvxButtonStyle.Destructive,
                        modifier = Modifier.fillMaxWidth().height(56.dp).shakeOn(shake),
                    )
                }
            }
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
private fun LotOption(
    batch: InventoryBatchEntity,
    product: com.kirana.fefoguard.data.local.entity.ProductEntity,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = Kirana.colors
    val border by animateColorAsState(
        if (selected) colors.accent else colors.hairlineStrong,
        tween(Durations.Short),
        label = "lotBorder",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KiranaShapes.Md)
            .background(colors.surface)
            .border(if (selected) 2.dp else 1.dp, border, KiranaShapes.Md)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = Space.S4, vertical = Space.S3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(
                    22.dp,
                ).clip(
                    CircleShape,
                ).border(2.dp, if (selected) colors.accent else colors.hairlineStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(colors.accent))
        }
        Spacer(Modifier.width(Space.S3))
        Column(Modifier.weight(1f)) {
            Text(
                if (product.expiryTracked) {
                    stringResource(
                        R.string.adjustment_lot_expires,
                        batch.expiryDate.toString(),
                    )
                } else {
                    stringResource(R.string.no_expiry)
                },
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
            Text(
                stringResource(
                    R.string.inv_qty_label,
                    com.kirana.fefoguard.domain.engine.Quantities.format(
                        batch.quantity,
                        product.unitScale,
                    ) +
                        " " +
                        unitLabel(product.unit),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
        }
    }
}

@Composable
internal fun adjustmentTypeLabel(type: AdjustmentType): String =
    when (type) {
        AdjustmentType.DAMAGED -> stringResource(R.string.adj_type_damaged)
        AdjustmentType.MISSING -> stringResource(R.string.adj_type_missing)
        AdjustmentType.SPOILED -> stringResource(R.string.adj_type_spoiled)
        AdjustmentType.RETURNED -> stringResource(R.string.adj_type_returned)
    }

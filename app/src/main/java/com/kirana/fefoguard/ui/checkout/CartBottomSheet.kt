package com.kirana.fefoguard.ui.checkout

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.cart.CartLineItem
import com.kirana.fefoguard.domain.engine.Money
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.ConvxDiscountChips
import com.kirana.fefoguard.ui.component.ConvxStepperPill
import com.kirana.fefoguard.ui.component.EmptyState
import com.kirana.fefoguard.ui.component.ErrorState
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.GlassSheet
import com.kirana.fefoguard.ui.component.GlassSheetState
import com.kirana.fefoguard.ui.component.GlassSpinner
import com.kirana.fefoguard.ui.component.KiranaSegmented
import com.kirana.fefoguard.ui.component.LedgerDivider
import com.kirana.fefoguard.ui.component.TornReceiptShape
import com.kirana.fefoguard.ui.component.rememberGlassSheetState
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.DrawnCheckmark
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.Easings
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.Motion
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.shakeOn
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.ShopDates
import com.kirana.fefoguard.ui.util.unitLabel
import kotlinx.coroutines.launch
import kotlin.math.hypot

enum class CartSheetStep {
    REVIEW,
    UPI_QR,
    RECEIPT,
}

/**
 * The open bill, as a Liquid Glass sheet that condenses out of the dock's bill capsule.
 *
 * Review -> (UPI QR) -> Receipt. The QR is always shown *before* the operator confirms payment,
 * and the sale only commits on that confirmation (or on "cash instead"). All amounts come from
 * CheckoutViewModel / Money; the sheet only formats them.
 */
@Composable
fun CartBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: GlassSheetState = rememberGlassSheetState(),
    viewModel: CheckoutViewModel = hiltViewModel(),
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val removedItem by viewModel.removedItem.collectAsStateWithLifecycle()
    val repeatCount by viewModel.repeatableLines.collectAsStateWithLifecycle()
    val heldBills by viewModel.heldBills.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    var currentStep by remember { mutableStateOf(CartSheetStep.REVIEW) }
    val shareChooser = stringResource(R.string.share_bill_via)

    LaunchedEffect(uiState.checkoutComplete, uiState.receipt) {
        if (uiState.checkoutComplete && uiState.receipt != null) {
            haptics.confirm()
            currentStep = CartSheetStep.RECEIPT
        }
    }

    uiState.clearanceLossPaise?.let { loss ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::cancelClearance,
            title = { Text(stringResource(R.string.accept_loss)) },
            text = {
                Text(
                    stringResource(
                        R.string.below_cost,
                        Rupees.format(Money.rupees(loss), LocalCurrency.current),
                    ),
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.acceptClearance()
                }) { Text(stringResource(R.string.accept_loss)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::cancelClearance) {
                    Text(stringResource(R.string.cancel_action))
                }
            },
        )
    }
    GlassSheet(
        onDismissRequest = {
            if (currentStep == CartSheetStep.RECEIPT) viewModel.dismissCheckout()
            onDismissRequest()
        },
        state = sheetState,
        isDark = isDark,
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                if (reduced) {
                    fadeIn(tween(Durations.Short)) togetherWith fadeOut(tween(Durations.Micro))
                } else {
                    (
                        slideInHorizontally(Springs.Gentle.spec()) {
                            if (forward) it / 5 else -it / 5
                        } +
                            fadeIn(tween(Durations.Short))
                    ) togetherWith
                        (
                            slideOutHorizontally(Springs.Gentle.spec()) {
                                if (forward) -it / 6 else it / 6
                            } + fadeOut(tween(Durations.Micro))
                        ) using
                        SizeTransform(clip = false) { _, _ -> Springs.Liquid.spec() }
                }
            },
            label = "cartSheetStep",
        ) { step ->
            when (step) {
                CartSheetStep.REVIEW ->
                    CartReviewContent(
                        uiState = uiState,
                        heldBills = heldBills.filter { it.state == "HELD" },
                        onHold = viewModel::hold,
                        onResume = viewModel::resume,
                        onDiscard = viewModel::discard,
                        onCash = viewModel::setCash,
                        onReceived = viewModel::setReceived,
                        onUpdateQuantity = { id, qty -> viewModel.updateQuantity(id, qty) },
                        onUpdateDiscount = { id, pct -> viewModel.updateDiscount(id, pct) },
                        onRemoveItem = { id -> viewModel.removeItem(id) },
                        removedItemName = removedItem?.product?.name,
                        onUndoRemove = viewModel::undoRemove,
                        repeatCount = repeatCount,
                        onRepeatLastBill = viewModel::repeatLastBill,
                        onSetBillDiscount = { paise -> viewModel.setBillDiscount(paise) },
                        onAdjustLine = { id, off, price, reason -> viewModel.adjustLine(id, off, price, reason) },
                        onClearCart = { viewModel.clearCart() },
                        onSelectPaymentMethod = { method -> viewModel.setPaymentMethod(method) },
                        onCheckout = {
                            viewModel.preparePayment {
                                haptics.press()
                                if (uiState.upiPaise > 0 && !uiState.storeProfile?.upiId.isNullOrBlank()) {
                                    currentStep = CartSheetStep.UPI_QR
                                } else {
                                    viewModel.confirmCheckout()
                                }
                            }
                        },
                        onDismissError = { viewModel.dismissError() },
                        onClose = {
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() }
                        },
                    )
                CartSheetStep.UPI_QR ->
                    CartUpiQrContent(
                        uiState = uiState,
                        onBackToReview = { currentStep = CartSheetStep.REVIEW },
                        onSwitchToCash = {
                            viewModel.setPaymentMethod(PaymentMethod.CASH)
                            viewModel.confirmCheckout()
                        },
                        onPaymentReceived = {
                            haptics.press()
                            viewModel.confirmCheckout()
                        },
                    )
                CartSheetStep.RECEIPT ->
                    CartReceiptContent(
                        receipt = uiState.receipt,
                        onShare = { receiptText ->
                            val intent =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, uiState.receipt?.storeName.orEmpty())
                                    putExtra(Intent.EXTRA_TEXT, receiptText)
                                }
                            context.startActivity(Intent.createChooser(intent, shareChooser))
                        },
                        onDone = {
                            haptics.tick()
                            viewModel.dismissCheckout()
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismissRequest() }
                        },
                    )
            }
        }
    }
}

// ================================================================================================
// 1. Review
// ================================================================================================

@Composable
private fun CartReviewContent(
    uiState: CheckoutUiState,
    heldBills: List<com.kirana.fefoguard.data.local.entity.DraftBillEntity>,
    onHold: () -> Unit,
    onResume: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onCash: (String) -> Unit,
    onReceived: (String) -> Unit,
    onUpdateQuantity: (Long, Int) -> Unit,
    onUpdateDiscount: (Long, Double) -> Unit,
    onRemoveItem: (Long) -> Unit,
    removedItemName: String?,
    onUndoRemove: () -> Unit,
    repeatCount: Int,
    onRepeatLastBill: () -> Unit,
    onSetBillDiscount: (Long) -> Unit,
    onAdjustLine: (Long, Long, Long?, String) -> Unit,
    onClearCart: () -> Unit,
    onSelectPaymentMethod: (PaymentMethod) -> Unit,
    onCheckout: () -> Unit,
    onDismissError: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    val totalQty = uiState.cartItems.size
    val hasUpi = !uiState.storeProfile?.upiId.isNullOrBlank()
    var shake by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiState.error) { if (uiState.error != null) shake++ }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.S5)
            .padding(bottom = Space.S5),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(
                    if (totalQty >
                        0
                    ) {
                        pluralStringResource(
                            R.plurals.checkout_items,
                            totalQty,
                            totalQty,
                        ).uppercase()
                    } else {
                        stringResource(R.string.cart_empty_eyebrow).uppercase()
                    },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.cart_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.ink,
                )
            }
            if (uiState.cartItems.isNotEmpty()) {
                var confirmClear by remember { mutableStateOf(false) }
                ConvxButton(
                    text = stringResource(R.string.cart_clear),
                    onClick = { confirmClear = true },
                    style = ConvxButtonStyle.Quiet,
                    tint = colors.danger.ink,
                )
                if (confirmClear) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmClear = false },
                        text = { Text(stringResource(R.string.cart_clear_confirm)) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                confirmClear = false
                                onClearCart()
                            }) { Text(stringResource(R.string.cart_clear)) }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { confirmClear = false }) {
                                Text(stringResource(R.string.cancel_action))
                            }
                        },
                    )
                }
            }
            SheetIconButton(KiranaIcons.Close, stringResource(R.string.cart_close), onClose)
        }
        Spacer(Modifier.height(Space.S3))

        if (heldBills.isNotEmpty()) {
            Eyebrow(stringResource(R.string.held_bills))
            heldBills.forEach { draft ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ShopDates.stamp(draft.updatedAt), modifier = Modifier.weight(1f))
                    ConvxButton(text = stringResource(R.string.resume_bill), onClick = {
                        onResume(draft.id)
                    }, style = ConvxButtonStyle.Quiet)
                    var confirmDiscard by remember(draft.id) { mutableStateOf(false) }
                    ConvxButton(text = stringResource(R.string.discard_bill), onClick = {
                        confirmDiscard =
                            true
                    }, style = ConvxButtonStyle.Quiet)
                    if (confirmDiscard) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = {
                                confirmDiscard =
                                    false
                            },
                            text = { Text(stringResource(R.string.discard_confirm)) },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    onDiscard(draft.id)
                                    confirmDiscard =
                                        false
                                }) { Text(stringResource(R.string.discard_bill)) }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    confirmDiscard =
                                        false
                                }) { Text(stringResource(R.string.cancel_action)) }
                            },
                        )
                    }
                }
            }
        }
        if (uiState.cartItems.isNotEmpty()) {
            ConvxButton(
                text = stringResource(R.string.hold_bill),
                onClick = onHold,
                enabled = !uiState.isCheckingOut,
                style = ConvxButtonStyle.Quiet,
            )
        }
        if (removedItemName != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.cart_item_removed, removedItemName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onUndoRemove) { Text(stringResource(R.string.cart_undo)) }
            }
        }
        if (uiState.cartItems.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.cart_empty_title),
                body = stringResource(R.string.cart_empty_body),
                art = { BasketArt() },
                actions = {
                    if (repeatCount > 0) {
                        ConvxButton(
                            text = pluralStringResource(R.plurals.cart_repeat_last, repeatCount, repeatCount),
                            onClick = onRepeatLastBill,
                            style = ConvxButtonStyle.Secondary,
                        )
                    }
                },
            )
            return@Column
        }

        Column(Modifier.animateContentSize(Motion.spring(Springs.Gentle))) {
            uiState.cartItems.forEachIndexed { index, item ->
                key(item.product.id) {
                    CartItemRow(
                        item = item,
                        currency = currency,
                        onQuantityChange = { qty -> onUpdateQuantity(item.product.id, qty) },
                        onDiscountChange = { pct -> onUpdateDiscount(item.product.id, pct) },
                        onRemove = { onRemoveItem(item.product.id) },
                        onAdjust = { off, price, reason -> onAdjustLine(item.product.id, off, price, reason) },
                    )
                    if (index < uiState.cartItems.lastIndex) LedgerDivider(start = 0.dp)
                }
            }
        }

        // Totals, as a ledger foot.
        Spacer(Modifier.height(Space.S4))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(
                    KiranaShapes.Lg,
                ).background(colors.surfaceSunk)
                .padding(Space.S4),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TotalLine(
                stringResource(R.string.cart_subtotal),
                Rupees.format(uiState.subtotal, currency),
                colors.inkSecondary,
            )
            AnimatedVisibility(
                visible = uiState.totalDiscount > 0.0,
                enter =
                    fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                TotalLine(
                    stringResource(R.string.cart_discount),
                    "-" + Rupees.format(uiState.totalDiscount, currency),
                    colors.urgent.ink,
                )
            }
            var billDiscountDialog by remember { mutableStateOf(false) }
            val linesTotalPaise = uiState.cartItems.sumOf { it.totalPaise }
            TextButton(onClick = { billDiscountDialog = true }) {
                Text(
                    if (uiState.billDiscountPaise > 0) {
                        stringResource(R.string.cart_bill_discount_value, Rupees.format(Money.rupees(uiState.billDiscountPaise), currency))
                    } else {
                        stringResource(R.string.cart_bill_discount_add)
                    },
                )
            }
            if (billDiscountDialog) {
                BillDiscountDialog(
                    currentPaise = uiState.billDiscountPaise,
                    maxPaise = linesTotalPaise,
                    currency = currency,
                    onApply = {
                        onSetBillDiscount(it)
                        billDiscountDialog = false
                    },
                    onDismiss = { billDiscountDialog = false },
                )
            }
            if (uiState.roundOffPaise != 0L) {
                TotalLine(
                    stringResource(R.string.cart_round_off),
                    (if (uiState.roundOffPaise < 0) "-" else "+") + Rupees.format(Money.rupees(Math.abs(uiState.roundOffPaise)), currency),
                    colors.inkSecondary,
                )
            }
            LedgerDivider(start = 0.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.cart_grand_total),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                RollingNumber(
                    text = Rupees.format(uiState.grandTotal, currency),
                    style = Kirana.type.amountLarge,
                    color = colors.ink,
                )
            }
        }

        Spacer(Modifier.height(Space.S5))
        Eyebrow(stringResource(R.string.cart_payment_method).uppercase())
        Spacer(Modifier.height(Space.S2))
        KiranaSegmented(
            options =
                listOf(
                    stringResource(R.string.pay_upi),
                    stringResource(R.string.pay_cash),
                    stringResource(R.string.split_payment),
                ),
            selectedIndex =
                listOf(
                    PaymentMethod.UPI_QR,
                    PaymentMethod.CASH,
                    PaymentMethod.SPLIT,
                ).indexOf(uiState.selectedPaymentMethod),
            onSelect = {
                onSelectPaymentMethod(
                    listOf(PaymentMethod.UPI_QR, PaymentMethod.CASH, PaymentMethod.SPLIT)[it],
                )
            },
        )
        if (uiState.selectedPaymentMethod == PaymentMethod.SPLIT) {
            com.kirana.fefoguard.ui.component.KiranaTextField(
                uiState.cashInput,
                onCash,
                stringResource(R.string.cash_part),
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
            )
            Text(
                stringResource(
                    R.string.upi_part,
                    Rupees.format(Money.rupees(uiState.upiPaise), currency),
                ),
            )
        }
        if (uiState.cashPaise > 0) {
            com.kirana.fefoguard.ui.component.KiranaTextField(
                uiState.cashReceived,
                onReceived,
                stringResource(R.string.cash_received),
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
            )
            CashQuickAmounts(uiState.cashPaise, currency, onReceived)
            Text(
                stringResource(
                    R.string.change_due,
                    Rupees.format(Money.rupees(uiState.changePaise), currency),
                ),
            )
        }
        if (!hasUpi) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.cart_no_upi),
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
            )
        }

        uiState.error?.let { message ->
            Spacer(Modifier.height(Space.S3))
            ErrorState(
                title = stringResource(R.string.error_title),
                message = message,
                modifier = Modifier.padding(horizontal = 0.dp),
                action = {
                    ConvxButton(
                        text = stringResource(R.string.close_action),
                        onClick = onDismissError,
                        style = ConvxButtonStyle.Quiet,
                    )
                },
            )
        }

        Spacer(Modifier.height(Space.S4))
        val total = Rupees.format(uiState.grandTotal, currency)
        ConvxButton(
            onClick = onCheckout,
            modifier = Modifier.fillMaxWidth().height(56.dp).shakeOn(shake),
            loading = uiState.isCheckingOut,
        ) {
            Icon(
                if (uiState.upiPaise > 0 && hasUpi) KiranaIcons.Qr else KiranaIcons.Cash,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (uiState.upiPaise > 0 && hasUpi) {
                    stringResource(R.string.cart_show_qr, total)
                } else {
                    stringResource(R.string.cart_complete_sale, total)
                },
            )
        }
    }
}

@Composable
private fun TotalLine(
    label: String,
    value: String,
    color: Color,
) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = Kirana.type.amountSmall, color = color)
    }
}

@Composable
private fun CartItemRow(
    item: CartLineItem,
    currency: String,
    onQuantityChange: (Int) -> Unit,
    onDiscountChange: (Double) -> Unit,
    onRemove: () -> Unit,
    onAdjust: (Long, Long?, String) -> Unit,
) {
    val colors = Kirana.colors
    var adjusting by remember { mutableStateOf(false) }
    val originalTotal =
        Money.total(
            item.product.sellingPrice,
            item.quantity,
            item.product.unitScale,
        )
    val discountedTotal = Money.rupees(item.totalPaise)
    val discounted = Money.paise(originalTotal) > item.totalPaise
    Column(
        Modifier.padding(vertical = Space.S4),
        verticalArrangement = Arrangement.spacedBy(Space.S3),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.product.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.cart_each,
                        Rupees.format(item.product.sellingPrice, currency),
                        item.product.category,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                AnimatedVisibility(visible = discounted) {
                    Text(
                        Rupees.format(originalTotal, currency),
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                textDecoration = TextDecoration.LineThrough,
                            ),
                        color = colors.inkTertiary,
                    )
                }
                RollingNumber(
                    text = Rupees.format(discountedTotal, currency),
                    style = Kirana.type.amount,
                    color = if (discounted) colors.urgent.ink else colors.ink,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.kirana.fefoguard.ui.component.QuantityControl(
                item.quantity,
                item.maxStock,
                item.product.unitScale,
                item.product.unit,
                item.product.packSize,
                onQuantityChange,
            )
            Spacer(Modifier.weight(1f))
            SheetIconButton(
                KiranaIcons.Trash,
                stringResource(R.string.cart_remove_item),
                onRemove,
                tint = colors.danger.ink,
            )
        }
        ConvxDiscountChips(
            selectedDiscountPercent = item.discountPercent,
            onSelectDiscount = onDiscountChange,
        )
        TextButton(onClick = { adjusting = true }) { Text(stringResource(R.string.cart_adjust_line)) }
        if (item.priceOverridePaise != null) {
            Text(
                stringResource(R.string.cart_price_changed, item.overrideReason),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
        }
        val mrp = item.product.mrp
        if (mrp != null && item.unitPrice > mrp) {
            Text(
                stringResource(R.string.cart_above_mrp, Rupees.format(mrp, currency)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger.ink,
            )
        }
        if (adjusting) {
            LineAdjustDialog(
                item = item,
                currency = currency,
                onApply = { off, price, reason ->
                    onAdjust(off, price, reason)
                    adjusting = false
                },
                onDismiss = { adjusting = false },
            )
        }
    }
}

@Composable
private fun SheetIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = Kirana.colors.ink,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .pressScale(source, 0.9f)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BasketArt() {
    val colors = Kirana.colors
    Box(
        Modifier.size(88.dp).clip(CircleShape).background(colors.surfaceSunk),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            KiranaIcons.BasketAdd,
            contentDescription = null,
            tint = colors.inkSecondary,
            modifier = Modifier.size(40.dp),
        )
    }
}

// ================================================================================================
// 2. UPI QR
// ================================================================================================

@Composable
private fun CartUpiQrContent(
    uiState: CheckoutUiState,
    onBackToReview: () -> Unit,
    onSwitchToCash: () -> Unit,
    onPaymentReceived: () -> Unit,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    val storeProfile = uiState.storeProfile
    val upiId = storeProfile?.upiId.orEmpty()
    val storeName =
        storeProfile?.storeName?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.default_store_name)
    val uriString =
        remember(Money.rupees(uiState.upiPaise), upiId, storeName) {
            QrUriGenerator.generateUpiUri(
                upiId = upiId,
                storeName = storeName,
                amount = Money.rupees(uiState.upiPaise),
            )
        }
    val matrix =
        remember(uriString) {
            runCatching {
                QRCodeWriter().encode(
                    uriString,
                    BarcodeFormat.QR_CODE,
                    0,
                    0,
                    mapOf(EncodeHintType.MARGIN to 0),
                )
            }.getOrNull()
        }
    val qrLabel =
        stringResource(
            R.string.qr_content_description,
            Rupees.format(Money.rupees(uiState.upiPaise), currency),
        )

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = Space.S6)
            .padding(bottom = Space.S5),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(stringResource(R.string.qr_eyebrow).uppercase())
                Text(
                    stringResource(R.string.qr_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.ink,
                )
            }
            SheetIconButton(
                KiranaIcons.ChevronLeft,
                stringResource(R.string.qr_back),
                onBackToReview,
            )
        }
        Spacer(Modifier.height(Space.S4))
        Box(
            Modifier
                .size(244.dp)
                .clip(KiranaShapes.Xl)
                .background(Color.White)
                .padding(18.dp)
                .semantics { contentDescription = qrLabel },
            contentAlignment = Alignment.Center,
        ) {
            if (matrix != null) QrModules(matrix) else GlassSpinner(color = Color.Black)
        }
        Spacer(Modifier.height(Space.S4))
        Text(storeName, style = MaterialTheme.typography.titleMedium, color = colors.ink)
        Text(upiId, style = Kirana.type.code, color = colors.inkSecondary)
        Spacer(Modifier.height(Space.S2))
        RollingNumber(
            text = Rupees.format(Money.rupees(uiState.upiPaise), currency),
            style = Kirana.type.amountLarge,
            color = colors.ink,
        )
        Spacer(Modifier.height(Space.S3))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(
                    KiranaShapes.Md,
                ).background(colors.accentSoft)
                .padding(Space.S3),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                KiranaIcons.Alert,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Space.S2))
            Text(
                stringResource(R.string.qr_verify_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
            )
        }
        Spacer(Modifier.height(Space.S4))
        ConvxButton(
            onClick = onPaymentReceived,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            loading = uiState.isCheckingOut,
        ) {
            Icon(KiranaIcons.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.payment_confirm))
        }
        ConvxButton(
            text = stringResource(R.string.qr_paid_cash),
            onClick = onSwitchToCash,
            style = ConvxButtonStyle.Quiet,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The QR, drawn module by module. It appears from the centre outward (a short radial reveal: the
 * code is being made for this exact amount), always black on white for scanners.
 */
@Composable
private fun QrModules(matrix: BitMatrix) {
    val reduced = LocalReducedMotion.current
    val reveal = remember(matrix) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(matrix, reduced) {
        if (!reduced) reveal.animateTo(1f, tween(Durations.Long + 150, easing = Easings.Standard))
    }
    Canvas(Modifier.size(208.dp)) {
        val n = matrix.width
        val cell = size.minDimension / n
        val c = (n - 1) / 2f
        val maxD = hypot(c, c)
        val p = reveal.value * 1.15f
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (!matrix.get(x, y)) continue
                val d = hypot(x - c, y - c) / maxD
                if (d > p) continue
                drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.6f, cell + 0.6f))
            }
        }
    }
}

// ================================================================================================
// 3. Receipt
// ================================================================================================

@Composable
private fun CartReceiptContent(
    receipt: CheckoutReceipt?,
    onShare: (String) -> Unit,
    onDone: () -> Unit,
) {
    val colors = Kirana.colors
    val currency = LocalCurrency.current
    if (receipt == null) {
        Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
            GlassSpinner()
        }
        return
    }
    val formattedDate = remember(receipt.timestamp) { ShopDates.stamp(receipt.timestamp) }
    val paidVia =
        stringResource(
            when (receipt.paymentMethod) {
                PaymentMethod.UPI_QR -> R.string.receipt_paid_upi
                PaymentMethod.CASH -> R.string.receipt_paid_cash
                PaymentMethod.SPLIT -> R.string.split_payment
            },
        )
    val thanks = stringResource(R.string.receipt_thanks)

    // Plain-text bill for WhatsApp/SMS.
    val billText = receipt.text

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(
                rememberScrollState(),
            ).padding(horizontal = Space.S6)
            .padding(bottom = Space.S5),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DrawnCheckmark(
            color = colors.fresh.fill,
            modifier = Modifier.size(64.dp),
            strokeWidth = 3.5.dp,
        )
        Spacer(Modifier.height(Space.S3))
        Text(
            stringResource(R.string.receipt_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.ink,
        )
        Text(
            "$formattedDate  ·  #${receipt.checkoutId.take(8)}",
            style = Kirana.type.code,
            color = colors.inkSecondary,
        )
        Spacer(Modifier.height(Space.S4))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(TornReceiptShape)
                .background(colors.surface)
                .padding(start = Space.S4, end = Space.S4, top = Space.S4, bottom = Space.S6),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row {
                Text(
                    receipt.storeName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                Text(paidVia, style = MaterialTheme.typography.labelMedium, color = colors.accent)
            }
            LedgerDivider(start = 0.dp)
            receipt.items.forEach { item ->
                val line =
                    Money.total(
                        Money.discountedUnit(item.product.sellingPrice, item.discountPercent),
                        item.quantity,
                        item.product.unitScale,
                    )
                Row {
                    Text(
                        item.product.name + " × " +
                            com.kirana.fefoguard.domain.engine.Quantities
                                .format(item.quantity, item.product.unitScale) + " " + unitLabel(item.product.unit),
                        style = Kirana.type.code,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    Text(
                        Rupees.format(line, currency),
                        style = Kirana.type.code,
                        color = colors.ink,
                    )
                }
            }
            if (receipt.totalDiscount > 0.0) {
                Row {
                    Text(
                        stringResource(R.string.cart_discount),
                        style = Kirana.type.code,
                        color = colors.urgent.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "-" + Rupees.format(receipt.totalDiscount, currency),
                        style = Kirana.type.code,
                        color = colors.urgent.ink,
                    )
                }
            }
            LedgerDivider(start = 0.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.receipt_total_paid),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    Rupees.format(receipt.grandTotal, currency),
                    style = Kirana.type.amountLarge,
                    color = colors.ink,
                )
            }
        }
        Spacer(Modifier.height(Space.S5))
        val printContext = LocalContext.current
        ConvxButton(text = stringResource(R.string.print_receipt), onClick = {
            com.kirana.fefoguard.ui.util.ReceiptPrinter.print(
                printContext,
                receipt.checkoutId,
                billText,
            )
        }, style = ConvxButtonStyle.Secondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.S2)) {
            ConvxButton(onClick = {
                onShare(billText)
            }, style = ConvxButtonStyle.Secondary, modifier = Modifier.weight(1f).height(52.dp)) {
                Icon(KiranaIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.receipt_share))
            }
            ConvxButton(
                text = stringResource(R.string.receipt_done),
                onClick = onDone,
                modifier = Modifier.weight(1f).height(52.dp),
            )
        }
    }
}

/** One-tap cash notes: "Exact" clears the field (blank means exact), the rest are notes that cover the bill. */
@Composable
private fun CashQuickAmounts(
    cashPaise: Long,
    currency: String,
    onPick: (String) -> Unit,
) {
    val notes = listOf(50L, 100L, 200L, 500L, 2000L).filter { it * 100 >= cashPaise }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.S2),
    ) {
        androidx.compose.material3.AssistChip(
            onClick = { onPick("") },
            label = { Text(stringResource(R.string.cash_exact)) },
        )
        notes.forEach { rupees ->
            androidx.compose.material3.AssistChip(
                onClick = { onPick(rupees.toString()) },
                label = { Text(Rupees.format(Money.rupees(rupees * 100), currency)) },
            )
        }
    }
}

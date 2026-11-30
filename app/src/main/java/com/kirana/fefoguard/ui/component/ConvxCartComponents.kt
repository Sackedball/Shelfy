package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.motion.pressScale
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.shakeOn
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes

/**
 * Quantity stepper ( - qty + ). The count rolls like an odometer; reaching the stock limit is
 * felt (reject haptic) and seen (a small shake), because the limit comes from usable stock and
 * the owner should know why "+" stopped working. Every target is 48dp.
 */
@Composable
fun ConvxStepperPill(
    quantity: Int,
    maxStock: Int,
    onQuantityChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
    step: Int = 1,
    quantityLabel: String = quantity.toString(),
) {
    val colors = Kirana.colors
    val haptics = rememberHaptics()
    var bump by remember { mutableIntStateOf(0) }
    val canDecrement = quantity > step
    val canIncrement = quantity < maxStock
    val atLimit = stringResource(R.string.stepper_at_stock_limit)
    Row(
        modifier =
            modifier
                .height(48.dp)
                .shakeOn(bump)
                .clip(KiranaShapes.Md)
                .background(colors.surfaceSunk)
                .semantics { if (!canIncrement) stateDescription = atLimit },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(
            icon = {
                Icon(
                    KiranaIcons.Minus,
                    stringResource(R.string.decrease_quantity),
                    tint = if (canDecrement) colors.ink else colors.inkDisabled,
                    modifier = Modifier.size(18.dp),
                )
            },
            enabled = canDecrement,
            onClick = {
                haptics.tick()
                onQuantityChange((quantity - step).coerceAtLeast(1))
            },
        )
        Box(Modifier.widthIn(min = 28.dp), contentAlignment = Alignment.Center) {
            RollingNumber(
                text = quantityLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.ink,
            )
        }
        StepButton(
            icon = {
                Icon(
                    KiranaIcons.Plus,
                    stringResource(R.string.increase_quantity),
                    tint = if (canIncrement) colors.ink else colors.inkDisabled,
                    modifier = Modifier.size(18.dp),
                )
            },
            enabled = true,
            onClick = {
                if (canIncrement) {
                    haptics.tick()
                    onQuantityChange(
                        (quantity.toLong() + step).coerceAtMost(maxStock.toLong()).toInt(),
                    )
                } else {
                    haptics.reject()
                    bump++
                }
            },
        )
    }
}

@Composable
private fun StepButton(
    icon: @Composable () -> Unit,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .pressScale(source, 0.86f, enabled)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

/**
 * The FEFO discount presets (Regular, -5%, -10%, -15%) as a segmented control. Values are
 * percentages (15.0 = 15%), passed through unchanged to the cart.
 */
@Composable
fun ConvxDiscountChips(
    selectedDiscountPercent: Double,
    onSelectDiscount: (Double) -> Unit,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val presets = listOf(0.0, 5.0, 10.0, 15.0)
    val labels =
        presets.map {
            if (it ==
                0.0
            ) {
                stringResource(R.string.regular_price)
            } else {
                stringResource(R.string.discount_percent, it.toInt())
            }
        }
    val index =
        presets
            .indexOfFirst {
                kotlin.math.abs(selectedDiscountPercent - it) < 0.1
            }.coerceAtLeast(0)
    KiranaSegmented(
        options = labels,
        selectedIndex = index,
        onSelect = { onSelectDiscount(presets[it]) },
        modifier = modifier,
        height = 48.dp,
        selectedInk = if (index > 0) Kirana.colors.urgent.ink else Color.Unspecified,
    )
}

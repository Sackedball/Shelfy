package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.glassButton
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.RollingNumber
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.util.Rupees

/**
 * Standalone open-bill capsule (compatibility). The shell's dock renders its own capsule as part
 * of the coalescing glass cluster; this remains for any screen that wants a floating bill
 * outside the dock. It registers itself as the cart sheet's origin.
 */
@Composable
fun ConvxFloatingMiniCard(
    cartItemCount: Int,
    cartTotal: Double,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    currency: String = "₹",
    isDark: Boolean = isSystemInDarkTheme(),
    onActionClick: () -> Unit = onCardClick,
) {
    val chrome = LocalChromeState.current
    val colors = Kirana.colors
    Row(
        modifier =
            modifier
                .onGloballyPositioned { chrome.accessoryCoordinates = it }
                .glassButton(
                    radius = 999.dp,
                    style = GlassStyle.Accessory,
                    isDark = isDark,
                    onClick = onCardClick,
                ).padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            RollingNumber(
                text = cartItemCount.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.onAccent,
            )
        }
        Column(Modifier.weight(1f)) {
            RollingNumber(
                text = Rupees.format(cartTotal, currency),
                style = Kirana.type.amount,
                color = colors.ink,
            )
            Text(
                text = pluralStringResource(R.plurals.bill_items, cartItemCount, cartItemCount),
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
                maxLines = 1,
            )
        }
        Icon(
            KiranaIcons.ChevronUp,
            stringResource(R.string.cart_checkout),
            tint = colors.inkSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

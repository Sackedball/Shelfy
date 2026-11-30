package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.engine.BatchStatusTier
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.TierColors
import com.kirana.fefoguard.ui.theme.asSentenceCase

/**
 * Quiet status capsule: soft ground, a dot of the fill colour, sentence-case label in ink.
 * The dot carries the colour so the text can stay at full AA contrast in both themes.
 */
@Composable
fun ConvxBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
    ink: Color = Color.Unspecified,
) {
    val colors = Kirana.colors
    val label = remember(text) { text.asSentenceCase() }
    val textColor = if (ink != Color.Unspecified) ink else colors.ink
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                .background(
                    color.copy(alpha = if (isDark) 0.18f else 0.13f).compositeOver(colors.canvas),
                ).padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}

@Composable
fun ConvxStatusBadge(
    tier: BatchStatusTier,
    modifier: Modifier = Modifier,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val t: TierColors = Kirana.colors.tier(tier)
    ConvxBadge(
        text = tierLabel(tier),
        color = t.fill,
        modifier = modifier,
        isDark = isDark,
        ink = t.ink,
    )
}

/** Localized tier name, sentence case. */
@Composable
fun tierLabel(tier: BatchStatusTier): String =
    when (tier) {
        BatchStatusTier.EXPIRED -> stringResource(R.string.status_expired)
        BatchStatusTier.CRITICAL -> stringResource(R.string.status_critical)
        BatchStatusTier.WARNING -> stringResource(R.string.status_warning)
        BatchStatusTier.SAFE -> stringResource(R.string.status_safe)
    }.asSentenceCase()

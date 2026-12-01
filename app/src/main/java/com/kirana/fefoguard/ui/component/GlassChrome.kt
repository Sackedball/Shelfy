package com.kirana.fefoguard.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.R
import com.kirana.fefoguard.ui.glass.GlassStyle
import com.kirana.fefoguard.ui.glass.glassButton
import com.kirana.fefoguard.ui.glass.glassScrollEdge
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.Motion
import com.kirana.fefoguard.ui.motion.Springs
import com.kirana.fefoguard.ui.theme.Kirana

/** Round glass button for the top chrome (48dp target). Optional alert dot. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val colors = Kirana.colors
    Box(
        modifier
            .size(48.dp)
            .glassButton(
                radius = 999.dp,
                style = GlassStyle.Control,
                isDark = isDark,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = colors.ink, modifier = Modifier.size(22.dp))
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 11.dp, end = 12.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.expired.fill),
            )
        }
    }
}

/**
 * Top chrome: a scroll-edge blur under the status bar, an inline title that arrives as the
 * screen's large title scrolls away (driven continuously by scroll offset), and round glass
 * buttons (back on pushed screens, the alert bell on Home).
 */
@Composable
fun BoxScope.TopChrome(
    chrome: ChromeState,
    title: String,
    canvas: Color,
    statusTop: Dp,
    showBack: Boolean,
    onBack: () -> Unit,
    showBell: Boolean,
    onBell: () -> Unit,
    isDark: Boolean = isSystemInDarkTheme(),
) {
    val density = LocalDensity.current
    val edgeStart = with(density) { 6.dp.toPx() }
    val edgeSpan = with(density) { 36.dp.toPx() }
    val titleStart = with(density) { 40.dp.toPx() }
    val titleSpan = with(density) { 32.dp.toPx() }
    val rise = with(density) { 8.dp.toPx() }

    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(statusTop + 68.dp)
            .glassScrollEdge(top = true, canvas = canvas, strength = {
                (
                    (chrome.scrollPx - edgeStart) /
                        edgeSpan
                ).coerceIn(0f, 1f)
            }),
    )

    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(top = statusTop + 6.dp)
            .height(48.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Kirana.colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 72.dp)
                    // Duplicate of the screen's large title: hidden from accessibility and tests.
                    .clearAndSetSemantics { }
                    .graphicsLayer {
                        val t = ((chrome.scrollPx - titleStart) / titleSpan).coerceIn(0f, 1f)
                        alpha = t
                        translationY = (1f - t) * rise
                    },
        )
        val backAlpha by animateFloatAsState(
            if (showBack) 1f else 0f,
            Motion.spring(Springs.Snappy),
            label = "back",
        )
        if (backAlpha > 0.01f) {
            GlassIconButton(
                icon = KiranaIcons.ChevronLeft,
                contentDescription = stringResource(R.string.back_action),
                onClick = onBack,
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp)
                        .graphicsLayer {
                            alpha = backAlpha
                            scaleX = 0.8f + 0.2f * backAlpha
                            scaleY = 0.8f + 0.2f * backAlpha
                        },
                isDark = isDark,
            )
        }
        val bellAlpha by animateFloatAsState(
            if (showBell) 1f else 0f,
            Motion.spring(Springs.Snappy),
            label = "bell",
        )
        if (bellAlpha > 0.01f) {
            GlassIconButton(
                icon = KiranaIcons.Bell,
                contentDescription = stringResource(R.string.notifications_title),
                onClick = onBell,
                badge = chrome.alertDot,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .graphicsLayer {
                            alpha = bellAlpha
                            scaleX = 0.8f + 0.2f * bellAlpha
                            scaleY = 0.8f + 0.2f * bellAlpha
                        },
                isDark = isDark,
            )
        }
    }
}

package com.kirana.fefoguard.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.skeleton
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.theme.Stroke as StrokeTokens

/**
 * Screen building blocks shared by every screen, so titles, sections, hairlines, empty/error
 * states and fields look like one hand made them.

 * Large screen title with an optional mono eyebrow ("FRI 13 NOV · SHARMA STORES"). */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    titleModifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    Column(modifier.padding(horizontal = Space.Gutter).padding(top = Space.S1, bottom = Space.S5)) {
        if (eyebrow != null) {
            Text(
                text = eyebrow,
                style = Kirana.type.eyebrow,
                color = colors.inkSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = text,
            style = Kirana.type.screenTitle,
            color = colors.ink,
            modifier = titleModifier.semantics { heading() },
        )
    }
}

/**
 * Section header: a mono index ("01") and a display title, with optional trailing content.
 * The index gives sections an order the eye can follow down a long screen.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    index: String? = null,
    caption: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Kirana.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = Space.Gutter, end = Space.Gutter, top = Space.S10, bottom = Space.S2),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (index != null) {
                Text(index, style = Kirana.type.eyebrow, color = colors.accent)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.ink,
                modifier = Modifier.semantics { heading() },
            )
            if (caption != null) {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Hairline between ledger rows, indented to start under the row's text. */
@Composable
fun LedgerDivider(
    start: Dp = Space.Gutter,
    end: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start, end = end),
        thickness = StrokeTokens.Hairline,
        color = Kirana.colors.hairline,
    )
}

/** Mono kicker text. */
@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Kirana.colors.inkSecondary,
) {
    Text(text = text, style = Kirana.type.eyebrow, color = color, modifier = modifier, maxLines = 1)
}

/**
 * Empty state: drawn art, a sentence that says what happened and what to do, and the action.
 * Never a bare "No data".
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit = { ShelfArt() },
    actions: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = Kirana.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.S8, vertical = Space.S8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        art()
        Spacer(Modifier.height(Space.S5))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.S5))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.S2),
            content = actions,
        )
    }
}

/** Error: restrained, chilli-tinted, says what failed in plain words. */
@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = Kirana.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.Gutter, vertical = Space.S3)
            .clip(KiranaShapes.Md)
            .background(colors.danger.soft)
            .padding(Space.S4),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            KiranaIcons.Alert,
            contentDescription = null,
            tint = colors.danger.ink,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(Space.S3))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.ink)
            Text(
                com.kirana.fefoguard.ui.util
                    .localizedMessage(message),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
            if (action != null) {
                Spacer(Modifier.height(Space.S2))
                action()
            }
        }
    }
}

/** A loading placeholder block with a sheen (static under reduced motion). */
@Composable
fun SkeletonBlock(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    Box(
        modifier
            .size(width, height)
            .clip(KiranaShapes.Sm)
            .skeleton(colors.surfaceSunk, colors.surface.copy(alpha = 0.7f)),
    )
}

/** Skeleton rows that mirror the real ledger rows' rhythm. */
@Composable
fun SkeletonLedger(
    rows: Int = 5,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.Gutter),
        verticalArrangement = Arrangement.spacedBy(Space.S5),
    ) {
        repeat(rows) { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(36.dp, 36.dp)
                Spacer(Modifier.width(Space.S4))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBlock((150 + (i * 37) % 90).dp, 14.dp)
                    SkeletonBlock((90 + (i * 23) % 60).dp, 10.dp)
                }
            }
        }
    }
}

/**
 * Text field in the Kirana voice: M3 OutlinedTextField (so semantics, IME and tests behave as
 * stock) with continuous corners, paper container and Peacock focus. [mono] for barcodes.
 */
@Composable
fun KiranaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    isError: Boolean = false,
    supporting: String? = null,
    mono: Boolean = false,
    prefix: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val colors = Kirana.colors
    val style =
        if (mono) {
            Kirana.type.code.copy(
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            )
        } else {
            MaterialTheme.typography.bodyLarge
        }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        readOnly = readOnly,
        enabled = enabled,
        singleLine = singleLine,
        textStyle = style.copy(color = if (readOnly) colors.inkSecondary else colors.ink),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        isError = isError,
        supportingText = supporting?.let { { Text(it) } },
        prefix = prefix?.let { { Text(it, style = style, color = colors.inkSecondary) } },
        trailingIcon = trailing,
        shape = KiranaShapes.Md,
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                disabledContainerColor = colors.surfaceSunk,
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = colors.hairlineStrong,
                focusedLabelColor = colors.accent,
                unfocusedLabelColor = colors.inkSecondary,
                cursorColor = colors.accent,
                errorBorderColor = colors.danger.ink,
                errorLabelColor = colors.danger.ink,
                errorSupportingTextColor = colors.danger.ink,
            ),
    )
}

/**
 * Empty-shelf illustration: three shelf boards, a few outlined goods, and one dashed slot in
 * Peacock where the first product will go. Drawn, not clip-art; follows the theme.
 */
@Composable
fun ShelfArt(
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
) {
    val colors = Kirana.colors
    Canvas(modifier.size(size, size * 0.78f)) {
        val w = this.size.width
        val h = this.size.height
        val sw = 1.6.dp.toPx()
        val ink = colors.inkTertiary
        val boards = listOf(h * 0.32f, h * 0.64f, h * 0.96f)
        boards.forEach { y ->
            drawLine(ink, Offset(0f, y), Offset(w, y), strokeWidth = sw, cap = StrokeCap.Round)
        }

        fun box(
            x: Float,
            yBottom: Float,
            bw: Float,
            bh: Float,
            color: Color,
            dashed: Boolean = false,
        ) {
            drawRoundRect(
                color = color,
                topLeft = Offset(x, yBottom - bh - sw * 1.5f),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style =
                    Stroke(
                        sw,
                        pathEffect =
                            if (dashed) {
                                PathEffect.dashPathEffect(
                                    floatArrayOf(6f, 6f),
                                )
                            } else {
                                null
                            },
                    ),
            )
        }
        box(w * 0.06f, boards[0], w * 0.16f, h * 0.20f, ink)
        box(w * 0.26f, boards[0], w * 0.12f, h * 0.14f, ink)
        box(w * 0.58f, boards[1], w * 0.30f, h * 0.18f, colors.accent, dashed = true)
        box(w * 0.10f, boards[1], w * 0.20f, h * 0.12f, ink)
        box(w * 0.70f, boards[2], w * 0.14f, h * 0.22f, ink)
        box(w * 0.48f, boards[2], w * 0.16f, h * 0.10f, ink)
    }
}

/** A paper receipt: rounded top, torn (zigzag) bottom edge. Used for bills and the checkout receipt. */
object TornReceiptShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { 14.dp.toPx() }
        val tooth = with(density) { 7.dp.toPx() }
        val p = Path()
        p.moveTo(0f, r)
        p.quadraticTo(0f, 0f, r, 0f)
        p.lineTo(size.width - r, 0f)
        p.quadraticTo(size.width, 0f, size.width, r)
        p.lineTo(size.width, size.height - tooth)
        val teeth = (size.width / (tooth * 2f)).toInt().coerceAtLeast(1)
        val step = size.width / teeth
        var x = size.width
        for (i in 0 until teeth) {
            p.lineTo(x - step / 2f, size.height)
            x -= step
            p.lineTo(x, size.height - tooth)
        }
        p.close()
        return Outline.Generic(p)
    }
}

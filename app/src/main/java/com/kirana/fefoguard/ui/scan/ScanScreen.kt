package com.kirana.fefoguard.ui.scan

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.engine.Quantities
import com.kirana.fefoguard.ui.component.ConvxButton
import com.kirana.fefoguard.ui.component.ConvxButtonStyle
import com.kirana.fefoguard.ui.component.Eyebrow
import com.kirana.fefoguard.ui.component.LocalChromeInsets
import com.kirana.fefoguard.ui.icons.KiranaIcons
import com.kirana.fefoguard.ui.motion.Durations
import com.kirana.fefoguard.ui.motion.Easings
import com.kirana.fefoguard.ui.motion.LocalReducedMotion
import com.kirana.fefoguard.ui.motion.rememberHaptics
import com.kirana.fefoguard.ui.motion.shakeOn
import com.kirana.fefoguard.ui.navigation.LocalCurrency
import com.kirana.fefoguard.ui.navigation.SharedKeys
import com.kirana.fefoguard.ui.navigation.sharedBoundsKey
import com.kirana.fefoguard.ui.theme.CameraOverlay
import com.kirana.fefoguard.ui.theme.Kirana
import com.kirana.fefoguard.ui.theme.KiranaShapes
import com.kirana.fefoguard.ui.theme.Palette
import com.kirana.fefoguard.ui.theme.Space
import com.kirana.fefoguard.ui.util.Rupees
import com.kirana.fefoguard.ui.util.unitLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the reticle is reacting to. */
private enum class ScanFeedback { Idle, Success, Failure }

/**
 * Scan: the camera is the screen. A reticle frames the target area; when a code is read it
 * *locks on* (corners spring inward, turn curry-leaf, a pulse ring expands, confirm haptic).
 * When the code is unknown or out of stock the corners turn chilli and shake (reject haptic) and
 * a message says what happened. Manual entry is always available, with or without the camera.
 */
@Composable
fun ScanScreen(
    onNavigateToAddProduct: (String) -> Unit,
    onNavigateToLogAdjustment: (String) -> Unit,
    onCheckoutClick: () -> Unit,
    viewModel: ScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val colors = Kirana.colors
    val haptics = rememberHaptics()
    val insets = LocalChromeInsets.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var deniedOnce by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasCameraPermission = granted
            if (!granted) deniedOnce = true
        }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var torchOn by remember { mutableStateOf(false) }
    var hasTorch by remember { mutableStateOf(false) }
    var cameraFailed by remember { mutableStateOf(false) }
    val beep = rememberScanBeep()

    // Feedback: success (pulse, buzz, beep) when an item is added; failure when a message arrives without it.
    var feedback by remember { mutableStateOf(ScanFeedback.Idle) }
    var pulse by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    val message = uiState.notFoundMessage
    val imeBottom = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    LaunchedEffect(message, uiState.messageSeq) {
        if (message == null) return@LaunchedEffect
        val isSuccess = uiState.messageIsSuccess
        if (isSuccess) {
            feedback = ScanFeedback.Success
            pulse++
            haptics.confirm()
            beep()
        } else {
            feedback = ScanFeedback.Failure
            shake++
            haptics.reject()
        }
        if (uiState.scanMode == ScanMode.SELL || uiState.scanMode == ScanMode.PRICE) {
            // Longer when the message carries an "Add this product" action, so there is time to tap it.
            delay(if (uiState.notFoundBarcode != null) 6000 else 2000)
            viewModel.clearMessages()
        }
    }
    LaunchedEffect(feedback, pulse, shake) {
        if (feedback != ScanFeedback.Idle) {
            delay(900)
            feedback = ScanFeedback.Idle
        }
    }

    Box(
        Modifier.fillMaxSize().background(if (hasCameraPermission) CameraOverlay.Scrim else colors.canvas),
    ) {
        if (hasCameraPermission) {
            BarcodeScannerView(
                onBarcodeDetected = { barcode ->
                    viewModel.onBarcodeDetected(
                        barcode,
                        onNavigateToAddProduct,
                        onNavigateToLogAdjustment,
                    )
                },
                modifier = Modifier.fillMaxSize(),
                active = uiState.scanMode != ScanMode.NONE,
                torchOn = torchOn,
                onTorchAvailable = { hasTorch = it },
                onCameraError = { cameraFailed = true },
            )
            Reticle(
                active = uiState.scanMode != ScanMode.NONE,
                feedback = feedback,
                pulse = pulse,
                shake = shake,
            )
        } else {
            PermissionPanel(
                deniedOnce = deniedOnce,
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent =
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    context.startActivity(intent)
                },
                showSettings =
                    deniedOnce && (context as? Activity)?.let {
                        !ActivityCompat.shouldShowRequestPermissionRationale(
                            it,
                            Manifest.permission.CAMERA,
                        )
                    } == true,
                modifier = Modifier.padding(top = statusTop + Space.S12),
            )
        }

        // Header
        Column(
            Modifier
                .align(Alignment.TopStart)
                .padding(top = statusTop + Space.S3, start = Space.Gutter, end = Space.Gutter),
        ) {
            val onCamera = hasCameraPermission
            Eyebrow(
                text =
                    stringResource(
                        when (uiState.scanMode) {
                            ScanMode.SELL -> R.string.scan_eyebrow_sell
                            ScanMode.ADD -> R.string.scan_eyebrow_receive
                            ScanMode.ADJUST -> R.string.scan_eyebrow_adjust
                            ScanMode.PRICE -> R.string.scan_eyebrow_price
                            ScanMode.NONE -> R.string.scan_eyebrow_idle
                        },
                    ).uppercase(),
                color = if (onCamera) CameraOverlay.Ink.copy(alpha = 0.75f) else colors.inkSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.nav_scan),
                style = Kirana.type.screenTitle,
                color = if (onCamera) CameraOverlay.Ink else colors.ink,
            )
            if (cameraFailed) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.scan_camera_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CameraOverlay.Ink,
                )
            }
        }

        if (hasCameraPermission && hasTorch) {
            IconButton(
                onClick = { torchOn = !torchOn },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = statusTop + Space.S3, end = Space.S3),
            ) {
                Icon(
                    KiranaIcons.Torch,
                    contentDescription = stringResource(if (torchOn) R.string.scan_torch_off else R.string.scan_torch_on),
                    tint = if (torchOn) colors.accent else CameraOverlay.Ink,
                )
            }
        }

        // Bottom panel
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = Space.S4)
                // Rest above the dock normally; rise above the keyboard when it is open.
                .padding(bottom = maxOf(insets.calculateBottomPadding() - Space.S3, imeBottom)),
            verticalArrangement = Arrangement.spacedBy(Space.S2),
        ) {
            AnimatedVisibility(
                visible = message != null,
                enter =
                    fadeIn(tween(Durations.Short)) +
                        slideInVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { it / 2 },
                exit =
                    fadeOut(tween(Durations.Micro)) +
                        slideOutVertically(tween(Durations.Short)) { it / 3 },
            ) {
                ScanMessage(
                    text =
                        com.kirana.fefoguard.ui.util
                            .localizedMessage(message.orEmpty()),
                    success = uiState.messageIsSuccess,
                    onDismiss = { viewModel.clearMessages() },
                    actionLabel =
                        uiState.notFoundBarcode
                            ?.takeIf { message == "Product not found." }
                            ?.let { stringResource(R.string.scan_add_this_product) },
                    onAction = {
                        uiState.notFoundBarcode?.let { unknown ->
                            viewModel.clearMessages()
                            onNavigateToAddProduct(unknown)
                        }
                    },
                )
            }
            uiState.priceCheck?.let { PriceCard(it) }
            val quickItems by viewModel.quickItems.collectAsStateWithLifecycle()
            QuickItemsRow(quickItems, onAdd = viewModel::addQuick, onAddAmount = viewModel::addByAmount)
            var manualCode by remember { mutableStateOf("") }
            val sellManualCode = {
                if (manualCode.isNotBlank()) {
                    if (uiState.scanMode != ScanMode.PRICE) viewModel.setScanMode(ScanMode.SELL)
                    viewModel.onBarcodeDetected(
                        manualCode.trim(),
                        onNavigateToAddProduct,
                        onNavigateToLogAdjustment,
                    )
                    manualCode = ""
                }
            }
            // A USB or Bluetooth barcode scanner types the code and presses Enter. Focus the field when a
            // hardware keyboard is attached so each scan sells without a tap; Enter/Done sells.
            val codeFocus = remember { FocusRequester() }
            val hardwareKeyboard = LocalConfiguration.current.keyboard != Configuration.KEYBOARD_NOKEYS
            LaunchedEffect(hardwareKeyboard) {
                if (hardwareKeyboard) runCatching { codeFocus.requestFocus() }
            }
            com.kirana.fefoguard.ui.component.KiranaTextField(
                manualCode,
                { manualCode = it },
                stringResource(R.string.sell_barcode),
                modifier = Modifier.focusRequester(codeFocus),
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(onDone = { sellManualCode() }),
            )
            com.kirana.fefoguard.ui.component.ConvxButton(
                text = stringResource(if (uiState.scanMode == ScanMode.PRICE) R.string.scan_check_price else R.string.manual_sell),
                onClick = { sellManualCode() },
                enabled = manualCode.isNotBlank(),
            )
            ModePanel(
                mode = uiState.scanMode,
                cameraAvailable = hasCameraPermission,
                onMode = { viewModel.setScanMode(it) },
                onManualAdd = { onNavigateToAddProduct("") },
                onManualAdjust = { onNavigateToLogAdjustment("") },
                onDark = hasCameraPermission,
            )
        }
    }
}

/**
 * The reticle: a scrim with a soft rectangular window, four corner brackets, and while waiting a
 * slow breathing scale plus a sweep line (both off under reduced motion). On success the window
 * contracts onto the code and a ring pulses outward; on failure the corners shake in chilli.
 */
@Composable
private fun Reticle(
    active: Boolean,
    feedback: ScanFeedback,
    pulse: Int,
    shake: Int,
) {
    val reduced = LocalReducedMotion.current
    val lock = remember { Animatable(0f) }
    val ring = remember { Animatable(1f) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(active, reduced) {
        appear.animateTo(
            if (active) 1f else 0.35f,
            if (reduced) tween(Durations.Short) else spring(dampingRatio = 0.8f, stiffness = 260f),
        )
    }
    LaunchedEffect(pulse) {
        if (pulse == 0) return@LaunchedEffect
        if (reduced) return@LaunchedEffect
        launch {
            lock.snapTo(0f)
            lock.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 700f))
            lock.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 260f))
        }
        ring.snapTo(0f)
        ring.animateTo(1f, tween(Durations.Long + 200, easing = Easings.Standard))
    }
    val breathe =
        if (!reduced && active && feedback == ScanFeedback.Idle) {
            rememberInfiniteTransition(label = "reticle").animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(1800, easing = Easings.Standard), RepeatMode.Reverse),
                label = "breathe",
            )
        } else {
            null
        }
    val sweep =
        if (!reduced && active && feedback == ScanFeedback.Idle) {
            rememberInfiniteTransition(label = "sweep").animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(2200, easing = Easings.Linear), RepeatMode.Restart),
                label = "sweepY",
            )
        } else {
            null
        }
    val bracket by animateColorAsState(
        when (feedback) {
            ScanFeedback.Success -> Palette.CurryLeafDark
            ScanFeedback.Failure -> Palette.ChilliDark
            ScanFeedback.Idle -> CameraOverlay.Ink
        },
        tween(Durations.Micro),
        label = "bracket",
    )
    val path = remember { Path() }
    Canvas(
        Modifier
            .fillMaxSize()
            .shakeOn(shake)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val a = appear.value
        val bw = size.width * 0.72f
        val bh = bw * 0.62f
        val breath = 1f + 0.025f * (breathe?.value ?: 0f)
        val contract = 1f - 0.12f * lock.value
        val w = bw * breath * contract
        val h = bh * breath * contract
        val cx = size.width / 2f
        val cy = size.height * 0.42f
        val left = cx - w / 2f
        val top = cy - h / 2f
        val r = 22.dp.toPx()
        // Scrim with a clear window.
        drawRect(CameraOverlay.Scrim.copy(alpha = 0.52f * a))
        drawRoundRect(
            CameraOverlay.Scrim,
            Offset(left, top),
            Size(w, h),
            CornerRadius(r),
            blendMode = BlendMode.Clear,
        )
        // Corner brackets.
        val len = 28.dp.toPx()
        val sw = 3.5.dp.toPx()
        path.reset()
        // top-left
        path.moveTo(left, top + len)
        path.lineTo(left, top + r * 0.6f)
        path.quadraticTo(
            left,
            top,
            left + r * 0.6f,
            top,
        )
        path.lineTo(left + len, top)
        // top-right
        path.moveTo(left + w - len, top)
        path.lineTo(left + w - r * 0.6f, top)
        path.quadraticTo(left + w, top, left + w, top + r * 0.6f)
        path.lineTo(left + w, top + len)
        // bottom-right
        path.moveTo(left + w, top + h - len)
        path.lineTo(left + w, top + h - r * 0.6f)
        path.quadraticTo(left + w, top + h, left + w - r * 0.6f, top + h)
        path.lineTo(left + w - len, top + h)
        // bottom-left
        path.moveTo(left + len, top + h)
        path.lineTo(left + r * 0.6f, top + h)
        path.quadraticTo(
            left,
            top + h,
            left,
            top + h - r * 0.6f,
        )
        path.lineTo(left, top + h - len)
        drawPath(
            path,
            bracket.copy(alpha = (0.5f + 0.5f * a)),
            style = Stroke(sw, cap = StrokeCap.Round),
        )
        // Sweep line.
        sweep?.let {
            val y = top + 10.dp.toPx() + (h - 20.dp.toPx()) * it.value
            drawLine(
                Palette.PeacockBright.copy(alpha = 0.55f * a),
                Offset(left + 16.dp.toPx(), y),
                Offset(left + w - 16.dp.toPx(), y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // Success pulse ring.
        val ringP = ring.value
        if (ringP < 1f) {
            drawRoundRect(
                Palette.CurryLeafDark.copy(alpha = (1f - ringP) * 0.8f),
                Offset(left - 24.dp.toPx() * ringP, top - 24.dp.toPx() * ringP),
                Size(w + 48.dp.toPx() * ringP, h + 48.dp.toPx() * ringP),
                CornerRadius(r + 24.dp.toPx() * ringP),
                style = Stroke(3.dp.toPx() * (1f - ringP) + 0.5f),
            )
        }
    }
}

@Composable
private fun ModePanel(
    mode: ScanMode,
    cameraAvailable: Boolean,
    onMode: (ScanMode) -> Unit,
    onManualAdd: () -> Unit,
    onManualAdjust: () -> Unit,
    onDark: Boolean,
) {
    val colors = Kirana.colors
    val panelBg = if (onDark) CameraOverlay.Scrim.copy(alpha = 0.55f) else colors.surface
    val stroke = if (onDark) CameraOverlay.Ink.copy(alpha = 0.12f) else colors.hairline
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KiranaShapes.Xl)
            .background(panelBg)
            .border(1.dp, stroke, KiranaShapes.Xl)
            .padding(Space.S3),
        verticalArrangement = Arrangement.spacedBy(Space.S2),
    ) {
        // The status row only makes sense with a camera; typed codes sell with or without it.
        if (mode != ScanMode.NONE && cameraAvailable) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Palette.CurryLeafDark))
                Spacer(Modifier.width(8.dp))
                Text(
                    text =
                        stringResource(
                            when (mode) {
                                ScanMode.SELL -> R.string.scan_live_sell
                                ScanMode.ADD -> R.string.scan_live_receive
                                ScanMode.PRICE -> R.string.scan_live_price
                                else -> R.string.scan_live_adjust
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (onDark) CameraOverlay.Ink else colors.ink,
                    modifier = Modifier.weight(1f),
                )
                ConvxButton(
                    text = stringResource(R.string.scan_stop),
                    onClick = { onMode(ScanMode.NONE) },
                    style = ConvxButtonStyle.Secondary,
                )
            }
        }
        // Selling is the default, so the other jobs stay one tap away while the camera is reading.
        if (mode == ScanMode.NONE || mode == ScanMode.SELL || mode == ScanMode.PRICE || !cameraAvailable) {
            if (cameraAvailable) {
                if (mode == ScanMode.NONE) {
                    ConvxButton(
                        onClick = { onMode(ScanMode.SELL) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(
                            KiranaIcons.Scan,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.scan_mode_sell))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.S2)) {
                    ConvxButton(
                        onClick = { onMode(ScanMode.ADD) },
                        style = ConvxButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            KiranaIcons.Receive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.scan_mode_receive_short))
                    }
                    ConvxButton(
                        onClick = { onMode(ScanMode.ADJUST) },
                        style = ConvxButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            KiranaIcons.Adjust,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.scan_mode_adjust_short))
                    }
                    ConvxButton(
                        onClick = { onMode(if (mode == ScanMode.PRICE) ScanMode.SELL else ScanMode.PRICE) },
                        style = ConvxButtonStyle.Secondary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            KiranaIcons.Tag,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (mode == ScanMode.PRICE) R.string.scan_mode_sell_short else R.string.scan_mode_price_short))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S2)) {
                ConvxButton(
                    onClick = onManualAdd,
                    style = ConvxButtonStyle.Quiet,
                    modifier = Modifier.weight(1f).sharedBoundsKey(SharedKeys.productForm("")),
                ) {
                    Icon(
                        KiranaIcons.Keyboard,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_product_manually))
                }
                if (!cameraAvailable) {
                    ConvxButton(
                        onClick = onManualAdjust,
                        style = ConvxButtonStyle.Quiet,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            KiranaIcons.Adjust,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.scan_manual_adjust))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanMessage(
    text: String,
    success: Boolean,
    onDismiss: () -> Unit,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val ink = if (success) Palette.CurryLeafDark else Palette.ChilliDark
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KiranaShapes.Lg)
            .background(CameraOverlay.Bar)
            .padding(start = Space.S4, end = Space.S1)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (success) KiranaIcons.Check else KiranaIcons.Alert,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = CameraOverlay.Ink,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
        )
        if (actionLabel != null) {
            ConvxButton(
                text = actionLabel,
                onClick = onAction,
                style = ConvxButtonStyle.Quiet,
                tint = CameraOverlay.Ink,
            )
        }
        ConvxButton(
            text = stringResource(R.string.dismiss_action),
            onClick = onDismiss,
            style = ConvxButtonStyle.Quiet,
            tint = CameraOverlay.Ink,
        )
    }
}

@Composable
private fun PermissionPanel(
    deniedOnce: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    showSettings: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = Kirana.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = Space.S8, vertical = Space.S12),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(colors.surfaceSunk),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KiranaIcons.Camera,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(Space.S5))
        Text(
            text =
                stringResource(
                    if (deniedOnce) R.string.scan_camera_permission_denied else R.string.scan_camera_title,
                ),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.scan_camera_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.S5))
        if (showSettings) {
            ConvxButton(text = stringResource(R.string.open_settings), onClick = onOpenSettings)
        } else {
            ConvxButton(
                text = stringResource(R.string.scan_request_permission),
                onClick = onRequest,
            )
        }
    }
}

/** A short beep when an item is added, so the cashier hears it without looking. Follows the phone's volume. */
@Composable
private fun rememberScanBeep(): () -> Unit {
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70) }.getOrNull() }
    DisposableEffect(tone) { onDispose { tone?.release() } }
    return { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 90) }
}

/** What a price-check scan found: the shelf price and what is left, with nothing added to the bill. */
@Composable
private fun PriceCard(check: PriceCheck) {
    val currency = LocalCurrency.current
    val unit = unitLabel(check.product.unit)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KiranaShapes.Xl)
            .background(CameraOverlay.Scrim.copy(alpha = 0.55f))
            .padding(Space.S3),
    ) {
        Text(check.product.name, style = MaterialTheme.typography.titleMedium, color = CameraOverlay.Ink)
        Text(
            stringResource(R.string.scan_price_line, Rupees.format(check.product.sellingPrice, currency), unit),
            style = MaterialTheme.typography.headlineSmall,
            color = CameraOverlay.Ink,
        )
        Text(
            if (check.stock > 0) {
                stringResource(R.string.scan_stock_line, Quantities.format(check.stock, check.product.unitScale), unit)
            } else {
                stringResource(R.string.scan_out_of_stock)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = CameraOverlay.Ink.copy(alpha = 0.85f),
        )
    }
}

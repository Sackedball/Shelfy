package com.kirana.fefoguard.ui.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.kirana.fefoguard.R
import java.util.concurrent.Executors

@Composable
fun BarcodeScannerView(
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    torchOn: Boolean = false,
    onTorchAvailable: (Boolean) -> Unit = {},
    onCameraError: () -> Unit = {},
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var permissionRequested by remember { mutableStateOf(false) }

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { granted ->
                hasCameraPermission = granted
                permissionRequested = true
            },
        )

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {
        CameraPreview(
            onBarcodeDetected = onBarcodeDetected,
            modifier = modifier,
            active = active,
            torchOn = torchOn,
            onTorchAvailable = onTorchAvailable,
            onCameraError = onCameraError,
        )
    } else if (permissionRequested) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.scan_camera_body),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = com.kirana.fefoguard.ui.theme.Kirana.colors.ink,
            )
            Spacer(modifier = Modifier.height(16.dp))
            com.kirana.fefoguard.ui.component.ConvxButton(
                text = stringResource(R.string.open_settings),
                onClick = {
                    val intent =
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                    context.startActivity(intent)
                },
            )
        }
    }
}

@Composable
private fun CameraPreview(
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    torchOn: Boolean = false,
    onTorchAvailable: (Boolean) -> Unit = {},
    onCameraError: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestTorchAvailable by rememberUpdatedState(onTorchAvailable)
    val latestCameraError by rememberUpdatedState(onCameraError)
    var camera by remember { mutableStateOf<Camera?>(null) }
    LaunchedEffect(camera, torchOn) { camera?.cameraControl?.enableTorch(torchOn) }
    // Read from the analysis thread: frames are dropped without running ML Kit while no scan
    // mode is on, so an idle Scan tab does not burn CPU and battery decoding barcodes.
    val isActive by rememberUpdatedState(active)
    val latestOnDetected by rememberUpdatedState(onBarcodeDetected)
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var imageAnalysisUseCase by remember { mutableStateOf<ImageAnalysis?>(null) }

    val scanner =
        remember {
            val options =
                BarcodeScannerOptions
                    .Builder()
                    // The codes printed on grocery packs. Reading fewer formats is faster and avoids false reads.
                    .setBarcodeFormats(
                        Barcode.FORMAT_EAN_13,
                        Barcode.FORMAT_EAN_8,
                        Barcode.FORMAT_UPC_A,
                        Barcode.FORMAT_UPC_E,
                        Barcode.FORMAT_CODE_128,
                        Barcode.FORMAT_CODE_39,
                        Barcode.FORMAT_ITF,
                        Barcode.FORMAT_QR_CODE,
                    ).build()
            BarcodeScanning.getClient(options)
        }

    DisposableEffect(scanner) {
        onDispose {
            imageAnalysisUseCase?.clearAnalyzer()
            scanner.close()
            analysisExecutor.shutdown()
            val future = ProcessCameraProvider.getInstance(context)
            if (future.isDone) {
                future.get().unbind(
                    *listOfNotNull(previewUseCase, imageAnalysisUseCase).toTypedArray(),
                )
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView =
                PreviewView(ctx).apply {
                    implementationMode =
                        PreviewView.ImplementationMode.COMPATIBLE
                }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()

                previewUseCase =
                    Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                imageAnalysisUseCase =
                    ImageAnalysis
                        .Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                if (isActive) {
                                    // ML Kit delivers results on the main thread.
                                    processImageProxy(scanner, imageProxy) { latestOnDetected(it) }
                                } else {
                                    imageProxy.close()
                                }
                            }
                        }

                try {
                    cameraProvider.unbindAll()
                    val bound =
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            previewUseCase,
                            imageAnalysisUseCase,
                        )
                    camera = bound
                    latestTorchAvailable(bound.cameraInfo.hasFlashUnit())
                } catch (exc: Exception) {
                    // No back camera, or another app holds it: tell the screen so it can say so.
                    latestCameraError()
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        // The screen must not sleep between scans while the camera is working.
        update = { it.keepScreenOn = isActive },
    )
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun processImageProxy(
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    imageProxy: ImageProxy,
    onBarcodeDetected: (String) -> Unit,
) {
    val mediaImage = imageProxy.image
    if (mediaImage != null) {
        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner
            .process(image)
            .addOnSuccessListener { barcodes ->
                onBarcodeDetected(barcodes.firstOrNull()?.rawValue.orEmpty())
            }.addOnCompleteListener {
                imageProxy.close()
            }
    } else {
        imageProxy.close()
    }
}

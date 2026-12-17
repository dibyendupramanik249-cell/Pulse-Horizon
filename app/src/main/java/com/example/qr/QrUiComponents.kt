package com.example.qr

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.HotspotStatus
import com.example.ui.theme.MonoFontFamily
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrShareDialog(
    status: HotspotStatus.Active,
    requirePin: Boolean,
    onDismiss: () -> Unit,
    onCopyValue: (label: String, value: String) -> Unit,
    onOpenScanner: () -> Unit
) {
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = Wi-Fi QR, 1 = Portal QR

    val wifiPayload = remember(status.ssid, status.passphrase) {
        QrPayloadHelper.buildWifiQrString(status.ssid, status.passphrase)
    }
    val portalPayload = remember(status.portalUrl, status.quickLinkUrl, requirePin) {
        if (requirePin) status.quickLinkUrl else status.portalUrl
    }

    val activePayload = if (selectedMode == 0) wifiPayload else portalPayload
    val qrBitmap: Bitmap = remember(activePayload) {
        QrPayloadHelper.generateQrBitmap(activePayload, sizePx = 560)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Instant QR Connect",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_qr_share_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close QR dialog")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMode == 0,
                        onClick = { selectedMode = 0 },
                        leadingIcon = {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("1. Wi-Fi Join") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_tab_wifi")
                    )
                    FilterChip(
                        selected = selectedMode == 1,
                        onClick = { selectedMode = 1 },
                        leadingIcon = {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("2. Portal URL") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_tab_portal")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(230.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = if (selectedMode == 0) "Hotspot Wi-Fi QR Code" else "Portal URL QR Code",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Text(
                    text = if (selectedMode == 0) {
                        "Scan with another phone or Windows Camera to join \"${status.ssid}\" without typing the password."
                    } else {
                        "Open ${status.portalUrl} in your Windows browser, or scan this QR to jump straight in."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (selectedMode == 0) "SSID: ${status.ssid}" else activePayload,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onCopyValue(
                                if (selectedMode == 0) "Wi-Fi QR Credentials" else "Portal Link",
                                if (selectedMode == 0) "${status.ssid} / ${status.passphrase}" else activePayload
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_copy_payload_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenScanner()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_switch_to_scanner_button")
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan PC QR")
                    }
                }
            }
        }
    }
}

@Composable
fun QrScannerDialog(
    onDismiss: () -> Unit,
    onQrDecoded: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activePreview by remember { mutableStateOf<Preview?>(null) }
    var activeAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }
    val isDisposed = remember { AtomicBoolean(false) }
    val decodedOnce = remember { AtomicBoolean(false) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

    val releaseCamera: () -> Unit = remember {
        {
            isDisposed.set(true)
            runCatching {
                if (torchEnabled) {
                    boundCamera?.cameraControl?.enableTorch(false)
                }
            }
            torchEnabled = false
            runCatching { activeAnalysis?.clearAnalyzer() }
            runCatching { activePreview?.surfaceProvider = null }
            runCatching { cameraProviderRef?.unbindAll() }
            boundCamera = null
            activeAnalysis = null
            activePreview = null
            cameraProviderRef = null
            runCatching { analyzerExecutor.shutdownNow() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseCamera()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val scanAnim = rememberInfiniteTransition(label = "qr_scan_line")
    val scanProgress by scanAnim.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_progress"
    )

    Dialog(
        onDismissRequest = {
            releaseCamera()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Scan Browser or Wi-Fi QR",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Unlocks portal with X25519 + ChaCha20 E2EE",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasCameraPermission && boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                            IconButton(
                                onClick = {
                                    val next = !torchEnabled
                                    torchEnabled = next
                                    boundCamera?.cameraControl?.enableTorch(next)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("qr_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn,
                                    contentDescription = "Toggle flashlight"
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                releaseCamera()
                                onDismiss()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_qr_scanner_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close scanner")
                        }
                    }
                }

                if (!hasCameraPermission) {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Camera Permission Required",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Grant camera access to scan the E2EE login QR code displayed in your Windows browser.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("grant_camera_permission_button")
                            ) {
                                Text("Allow Camera")
                            }
                        }
                    }
                } else {
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val secondaryColor = MaterialTheme.colorScheme.secondary

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                }
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    val cameraProvider = runCatching { providerFuture.get() }.getOrNull()
                                        ?: return@addListener
                                    if (isDisposed.get()) {
                                        runCatching { cameraProvider.unbindAll() }
                                        return@addListener
                                    }
                                    cameraProviderRef = cameraProvider
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    val analyzer = ZxingQrAnalyzer { raw ->
                                        if (decodedOnce.compareAndSet(false, true)) {
                                            previewView.post {
                                                releaseCamera()
                                                onQrDecoded(raw)
                                            }
                                        }
                                    }
                                    analysis.setAnalyzer(analyzerExecutor, analyzer)
                                    activePreview = preview
                                    activeAnalysis = analysis
                                    runCatching {
                                        cameraProvider.unbindAll()
                                        boundCamera = cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            onRelease = {
                                releaseCamera()
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Reticle overlay
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .aspectRatio(1f)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val corner = 34.dp.toPx()
                                val stroke = 4.dp.toPx()
                                // Top-left
                                drawLine(primaryColor, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Round)
                                drawLine(primaryColor, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Round)
                                // Top-right
                                drawLine(primaryColor, Offset(size.width - corner, 0f), Offset(size.width, 0f), stroke, StrokeCap.Round)
                                drawLine(primaryColor, Offset(size.width, 0f), Offset(size.width, corner), stroke, StrokeCap.Round)
                                // Bottom-left
                                drawLine(primaryColor, Offset(0f, size.height), Offset(corner, size.height), stroke, StrokeCap.Round)
                                drawLine(primaryColor, Offset(0f, size.height - corner), Offset(0f, size.height), stroke, StrokeCap.Round)
                                // Bottom-right
                                drawLine(primaryColor, Offset(size.width - corner, size.height), Offset(size.width, size.height), stroke, StrokeCap.Round)
                                drawLine(primaryColor, Offset(size.width, size.height - corner), Offset(size.width, size.height), stroke, StrokeCap.Round)

                                // Animated scan beam
                                val beamY = size.height * scanProgress
                                drawLine(
                                    color = secondaryColor.copy(alpha = 0.85f),
                                    start = Offset(12.dp.toPx(), beamY),
                                    end = Offset(size.width - 12.dp.toPx(), beamY),
                                    strokeWidth = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Point at the QR code on the Windows login screen to authenticate instantly with end-to-end encryption.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        releaseCamera()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cancel_qr_scanner_button")
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

private class ZxingQrAnalyzer(
    private val onDecoded: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val reader = QRCodeReader()
    private val hints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true
    )
    private var frameCounter = 0

    override fun analyze(image: ImageProxy) {
        try {
            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)

            val source = PlanarYUVLuminanceSource(
                data,
                yPlane.rowStride,
                image.height,
                0,
                0,
                image.width,
                image.height,
                false
            )
            frameCounter++

            val result = runCatching {
                reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
            }.getOrNull()
                ?: runCatching {
                    reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hints)
                }.getOrNull()
                ?: if (frameCounter % 2 == 0) {
                    runCatching {
                        reader.decode(BinaryBitmap(HybridBinarizer(source.invert())), hints)
                    }.getOrNull()
                } else {
                    null
                }

            val text = result?.text
            if (!text.isNullOrBlank()) {
                onDecoded(text)
            }
        } finally {
            reader.reset()
            image.close()
        }
    }
}

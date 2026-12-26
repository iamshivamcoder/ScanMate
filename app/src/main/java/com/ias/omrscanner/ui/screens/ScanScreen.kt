package com.ias.omrscanner.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ias.omrscanner.omr.OmrEngine
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BrandAccent
import com.ias.omrscanner.ui.theme.BrandTeal
import java.util.concurrent.Executors

@Composable
fun ScanScreen(
    viewModel: OmrViewModel,
    onResultReady: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val answerKeys by viewModel.answerKeys.collectAsState()
    val selectedKeyId by viewModel.selectedKeyId.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeExamMode by viewModel.activeExamMode.collectAsState()
    val activeKey = answerKeys.firstOrNull { it.id == selectedKeyId } ?: answerKeys.firstOrNull()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.processGalleryUriForPreview(uri, onResultReady)
        }
    }

    var torchEnabled by remember { mutableStateOf(settings.defaultTorchEnabled) }
    var sheetDetected by remember { mutableStateOf(false) }
    var showKeyMenu by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var lastCheckMs by remember { mutableLongStateOf(0L) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A1419))
    ) {
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val captureRes = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                androidx.camera.core.resolutionselector.ResolutionStrategy(
                                    Size(1920, 2560),
                                    androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            ).build()
                        val analysisRes = androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                androidx.camera.core.resolutionselector.ResolutionStrategy(
                                    Size(720, 960),
                                    androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                                )
                            ).build()
                        val imageCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setResolutionSelector(captureRes)
                            .build()
                        val analysis = ImageAnalysis.Builder()
                            .setResolutionSelector(analysisRes)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        val mainExec = ContextCompat.getMainExecutor(ctx)

                        analysis.setAnalyzer(analysisExecutor) { proxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastCheckMs > 450 && !isScanning) {
                                lastCheckMs = now
                                val bmp = proxy.toRotatedBitmapSafe()
                                if (bmp != null) {
                                    val found = OmrEngine.detectGridPresence(bmp)
                                    bmp.recycle()
                                    mainExec.execute { sheetDetected = found }
                                }
                            }
                            proxy.close()
                        }

                        try {
                            provider.unbindAll()
                            val cam = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageCapture,
                                analysis
                            )
                            cameraRef = cam
                            imageCaptureRef = imageCapture
                            if (torchEnabled) {
                                cam.cameraControl.enableTorch(true)
                            }
                        } catch (_: Exception) {
                            // Handled gracefully if device has no back camera
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Alignment overlay matching the exact 0.879 aspect ratio of the 160Q answer grid
            AlignmentFrameOverlay(
                detected = sheetDetected,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Permission not granted fallback
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Camera permission needed",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Grant camera access to scan OMR sheets live, or pick an existing photo from your gallery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Allow Camera")
                }
            }
        }

        // Top controls: Active answer key selector + Torch toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                        .clickable { showKeyMenu = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeKey?.let { k ->
                                val codeTag = if (k.bookletCode.isNotBlank()) " [${k.bookletCode}]" else ""
                                "${k.name}$codeTag"
                            } ?: "No Answer Key",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Select answer key",
                            tint = Color.White
                        )
                    }
                }
                DropdownMenu(
                    expanded = showKeyMenu,
                    onDismissRequest = { showKeyMenu = false }
                ) {
                    answerKeys.forEach { key ->
                        DropdownMenuItem(
                            text = {
                                val tag = if (key.bookletCode.isNotBlank()) " (Set ${key.bookletCode})" else ""
                                Text("${key.name}$tag")
                            },
                            onClick = {
                                viewModel.selectActiveKey(key.id)
                                showKeyMenu = false
                            }
                        )
                    }
                }
            }

            if (hasCameraPermission) {
                IconButton(
                    onClick = {
                        torchEnabled = !torchEnabled
                        cameraRef?.cameraControl?.enableTorch(torchEnabled)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = if (torchEnabled) Color(0xFFFDE047) else Color.White
                    )
                }
            }
        }

        // Bottom controls: Detection status pill + Gallery + Shutter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (hasCameraPermission) {
                val pillColor by animateColorAsState(
                    if (sheetDetected) Color(0xFF15803D) else Color.Black.copy(alpha = 0.62f),
                    label = "pillColor"
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = pillColor,
                    modifier = Modifier.padding(bottom = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (sheetDetected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = if (sheetDetected) {
                                "${activeExamMode.shortName} Detected — Tap to Scan"
                            } else {
                                "Align ${activeExamMode.shortName} sheet · ${if (settings.autoAlignEnabled) "Auto-Align On" else "Template"}"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery picker
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .size(54.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .clickable(enabled = !isScanning) {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Import from gallery",
                            tint = Color.White
                        )
                    }
                }

                // Shutter button
                val ringColor = if (sheetDetected) Color(0xFF4ADE80) else Color.White
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(4.dp, ringColor, CircleShape)
                        .clickable(enabled = !isScanning && hasCameraPermission) {
                            val capture = imageCaptureRef ?: return@clickable
                            capture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = image.toRotatedBitmapSafe()
                                        image.close()
                                        if (bmp != null) {
                                            viewModel.processBitmapForPreview(bmp, recycleSourceAfter = true, onPreviewReady = onResultReady)
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        viewModel.showMessage("Capture failed: ${exception.message ?: "please try again"}")
                                    }
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(if (sheetDetected) Color(0xFF22C55E) else Color.White)
                    )
                }

                // Balance spacer mirroring gallery button
                Spacer(Modifier.size(54.dp))
            }
        }

        // Scanning progress overlay
        if (isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BrandTeal
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Analyzing 160 questions…",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlignmentFrameOverlay(
    detected: Boolean,
    modifier: Modifier = Modifier
) {
    val frameColor by animateColorAsState(
        if (detected) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.85f),
        label = "frameColor"
    )
    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val horizontalMargin = size.width * 0.08f
        val maxFrameW = size.width - horizontalMargin * 2f
        val maxFrameH = size.height * 0.62f
        val ar = OmrTemplate.ASPECT_RATIO

        var frameW = maxFrameW
        var frameH = frameW / ar
        if (frameH > maxFrameH) {
            frameH = maxFrameH
            frameW = frameH * ar
        }
        val left = (size.width - frameW) / 2f
        val top = (size.height - frameH) / 2f - size.height * 0.02f

        // Dim outside area
        drawRect(color = Color.Black.copy(alpha = 0.42f))
        // Punch transparent window for the OMR answer grid
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = ComposeSize(frameW, frameH),
            cornerRadius = CornerRadius(12f, 12f),
            blendMode = BlendMode.Clear
        )

        // Subtle outer dashed-like border
        drawRect(
            color = frameColor.copy(alpha = 0.45f),
            topLeft = Offset(left, top),
            size = ComposeSize(frameW, frameH),
            style = Stroke(width = 2.5f)
        )

        // Bold corner brackets
        val cornerLen = frameW * 0.09f
        val stroke = Stroke(width = 8f, cap = StrokeCap.Round)
        val right = left + frameW
        val bottom = top + frameH
        // TL
        drawLine(frameColor, Offset(left, top), Offset(left + cornerLen, top), stroke.width, StrokeCap.Round)
        drawLine(frameColor, Offset(left, top), Offset(left, top + cornerLen), stroke.width, StrokeCap.Round)
        // TR
        drawLine(frameColor, Offset(right, top), Offset(right - cornerLen, top), stroke.width, StrokeCap.Round)
        drawLine(frameColor, Offset(right, top), Offset(right, top + cornerLen), stroke.width, StrokeCap.Round)
        // BL
        drawLine(frameColor, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke.width, StrokeCap.Round)
        drawLine(frameColor, Offset(left, bottom), Offset(left, bottom - cornerLen), stroke.width, StrokeCap.Round)
        // BR
        drawLine(frameColor, Offset(right, bottom), Offset(right - cornerLen, bottom), stroke.width, StrokeCap.Round)
        drawLine(frameColor, Offset(right, bottom), Offset(right, bottom - cornerLen), stroke.width, StrokeCap.Round)
    }
}

private fun ImageProxy.toRotatedBitmapSafe(): Bitmap? {
    return runCatching {
        val raw = toBitmap()
        val rot = imageInfo.rotationDegrees.toFloat()
        if (rot == 0f) {
            raw
        } else {
            val matrix = Matrix().apply { postRotate(rot) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated != raw) raw.recycle()
            rotated
        }
    }.getOrNull()
}

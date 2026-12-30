package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ias.omrscanner.data.BubbleSensitivity
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.data.PaperType
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BrandAccent
import com.ias.omrscanner.ui.theme.BrandTeal
import com.ias.omrscanner.ui.theme.OutcomeCorrect
import com.ias.omrscanner.ui.theme.OutcomeMulti
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Shown immediately after capturing or importing an OMR sheet so the user can:
 * 1. Rotate sideways scans, visually verify alignment, OR drag 4 corners with a 3x magnifying loupe & pinch-zoom.
 * 2. Set the Test Date, optional Test Name, and Exam Mode / Marking Scheme (PYQ or Mock).
 * 3. Select a saved Answer Key (with completeness check) OR paste/enter one manually right here.
 * 4. Tap "Evaluate" to run grading and open the full Result screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PreviewScreen(
    viewModel: OmrViewModel,
    onBack: () -> Unit,
    onEvaluated: () -> Unit
) {
    val preview by viewModel.pendingPreview.collectAsState()
    val answerKeys by viewModel.answerKeys.collectAsState()
    val selectedKeyId by viewModel.selectedKeyId.collectAsState()
    val activeExamMode by viewModel.activeExamMode.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    val current = preview
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No scanned sheet ready for preview.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    var keyTab by remember { mutableIntStateOf(0) } // 0 = Saved Keys, 1 = Manual Paste
    var chosenKeyId by remember(selectedKeyId, answerKeys) {
        mutableStateOf(
            if (answerKeys.any { it.id == selectedKeyId }) selectedKeyId
            else answerKeys.firstOrNull { it.examMode == activeExamMode }?.id
                ?: answerKeys.firstOrNull()?.id ?: 0L
        )
    }
    var showAdjustPanel by remember(current.borderDetected) { mutableStateOf(!current.borderDetected) }
    var showCornerEditor by remember(current.borderDetected) {
        mutableStateOf(!current.borderDetected && current.sourceBitmap != null)
    }
    var isCanvasInteracting by remember { mutableStateOf(false) }
    var coarseNudge by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    // Manual corners state (TL, TR, BR, BL normalized 0..1)
    val corners = remember(current.quadCornersNorm) {
        mutableStateListOf(
            current.quadCornersNorm.getOrElse(0) { 0.05f to 0.05f },
            current.quadCornersNorm.getOrElse(1) { 0.95f to 0.05f },
            current.quadCornersNorm.getOrElse(2) { 0.95f to 0.95f },
            current.quadCornersNorm.getOrElse(3) { 0.05f to 0.95f }
        )
    }

    // Manual paste & exam mode state
    val activePaperType by viewModel.activePaperType.collectAsState()
    var manualExamMode by remember { mutableStateOf(activeExamMode) }
    var manualPaperType by remember { mutableStateOf(activePaperType) }
    var manualName by remember { mutableStateOf("") }
    var manualPaste by remember { mutableStateOf("") }
    var saveManualToLibrary by remember { mutableStateOf(true) }
    val parsedManual = remember(manualPaste) { OmrViewModel.parseBulkAnswerKey(manualPaste) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    val physicalQ = if (current.alignmentMode == "AUTO" && current.autoBlocksFound > 0) {
        minOf(OmrTemplate.QUESTION_COUNT, current.autoBlocksFound * current.physicalRowsPerBlock)
    } else {
        OmrTemplate.QUESTION_COUNT
    }
    val modeQ = manualExamMode.questionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
    val modeAttempted = current.detectedAnswers.take(modeQ).count { it.isNotEmpty() }
    val modeMulti = current.detectedAnswers.take(modeQ).count { it.size > 1 }
    val selectedSavedKey = answerKeys.firstOrNull { it.id == chosenKeyId }
    val missingKeyCount = if (keyTab == 0 && selectedSavedKey != null) {
        (0 until modeQ).count { i -> selectedSavedKey.answers.getOrNull(i)?.uppercase()?.trim() !in OmrTemplate.OPTION_LABELS }
    } else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Preview & Setup", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when {
                                showCornerEditor -> "Manual 4-Corner Crop (Loupe)"
                                !current.borderDetected -> "Full Image · Manual Adjust"
                                current.alignmentMode == "AUTO" -> "Auto-Aligned: ${current.autoBlocksFound}×${current.physicalRowsPerBlock} (${physicalQ}Q)"
                                else -> "Template Mode (${if (current.isPinkSheet) "Pink" else "B&W"})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!current.borderDetected) OutcomeMulti else BrandAccent
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (current.sourceBitmap != null) {
                        IconButton(
                            onClick = { viewModel.rotatePendingSource90(clockwise = true) },
                            enabled = !isScanning
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.RotateRight,
                                contentDescription = "Rotate sheet 90 degrees",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { showCornerEditor = !showCornerEditor }) {
                            Icon(
                                Icons.Rounded.Crop,
                                contentDescription = "Manual 4-corner crop",
                                tint = if (showCornerEditor) BrandAccent else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = {
                        showCornerEditor = false
                        showAdjustPanel = !showAdjustPanel
                    }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Fine-tune alignment",
                            tint = if (showAdjustPanel && !showCornerEditor) BrandAccent else MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Button(
                    onClick = {
                        if (keyTab == 0) {
                            if (selectedSavedKey != null) {
                                viewModel.evaluatePendingWithSavedKey(
                                    key = selectedSavedKey,
                                    examMode = manualExamMode,
                                    paperType = manualPaperType,
                                    applyModeScheme = true,
                                    onResultReady = onEvaluated
                                )
                            } else {
                                viewModel.showMessage("Please select an answer key or switch to Paste Manually.")
                            }
                        } else {
                            viewModel.evaluatePendingWithManualKey(
                                name = manualName,
                                examMode = manualExamMode,
                                paperType = manualPaperType,
                                rawPaste = manualPaste,
                                saveToLibrary = saveManualToLibrary,
                                onResultReady = onEvaluated
                            )
                        }
                    },
                    enabled = !isScanning && (if (keyTab == 0) selectedSavedKey != null else parsedManual.isNotEmpty()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (keyTab == 0) "Evaluate (${manualExamMode.shortName})" else "Evaluate (${parsedManual.size} Qs · ${manualExamMode.shortName})",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState(), enabled = !isCanvasInteracting)
        ) {
            if (!current.borderDetected) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OutcomeMulti.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                        .border(1.dp, OutcomeMulti.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = "4 borders couldn't be auto-detected, so the full sheet was loaded. Pinch to zoom, drag each corner handle (with magnifying loupe), and tap Apply Corners — or use Fine-Tune Alignment.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (showCornerEditor && current.sourceBitmap != null) {
                ManualCornerEditor(
                    sourceBitmap = current.sourceBitmap,
                    corners = corners,
                    isApplying = isScanning,
                    onInteractingChange = { isCanvasInteracting = it },
                    onReset = {
                        corners[0] = 0.05f to 0.05f
                        corners[1] = 0.95f to 0.05f
                        corners[2] = 0.95f to 0.95f
                        corners[3] = 0.05f to 0.95f
                    },
                    onSkipToGrid = {
                        isCanvasInteracting = false
                        showCornerEditor = false
                    },
                    onApply = {
                        isCanvasInteracting = false
                        viewModel.applyManualCorners(corners.toList()) {
                            showCornerEditor = false
                        }
                    }
                )
            } else {
                // Zoomable Preview Overlay showing detected bubble circles (+, -, double-tap, pinch-zoom)
                var scale by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(Offset.Zero) }
                val bmp = current.previewOverlayBitmap
                val bmpAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 1.8f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.6f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var lockedScroll = false
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (pointerCount >= 2 || scale > 1.05f) {
                                        if (!lockedScroll) {
                                            lockedScroll = true
                                            isCanvasInteracting = true
                                        }
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val next = (scale * zoomChange).coerceIn(1f, 5f)
                                        scale = next
                                        offset = if (next <= 1.01f) Offset.Zero else offset + panChange
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                                isCanvasInteracting = false
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Detected bubble alignment preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .aspectRatio(bmpAspect)
                            .fillMaxSize()
                            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
                    )
                    // Status pill showing Active Exam Mode attempted count vs total sheet Qs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "Attempted Q1–Q$modeQ: $modeAttempted" +
                                (if (modeMulti > 0) " ($modeMulti multi)" else "") +
                                " · Sheet: ${physicalQ}Q" +
                                (if (current.detectedBookletCode.isNotBlank()) " · Set ${current.detectedBookletCode}" else ""),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    // On-screen zoom buttons (+, -, Reset)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    val next = (scale - 0.6f).coerceAtLeast(1f)
                                    scale = next
                                    if (next <= 1.01f) offset = Offset.Zero
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier
                                .size(30.dp)
                                .clickable { scale = (scale + 0.6f).coerceAtMost(5f) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (scale > 1.05f) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.68f),
                                modifier = Modifier.clickable { scale = 1f; offset = Offset.Zero }
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1fx · Reset", scale),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Expandable Manual Alignment Fine-Tune Bar (Offset + Grid Scale + Sensitivity)
            if (showAdjustPanel && !showCornerEditor) {
                val nudgeStep = if (coarseNudge) 0.014f else 0.004f
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Fine-Tune Alignment", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = {
                                viewModel.adjustPendingPreview(
                                    newNudgeU = 0f,
                                    newNudgeV = 0f,
                                    newScaleU = 1f,
                                    newScaleV = 1f
                                )
                            }) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = current.alignmentMode == "AUTO",
                                enabled = current.autoBubbleCoords != null,
                                onClick = { viewModel.adjustPendingPreview(newMode = "AUTO") },
                                label = { Text("Auto") }
                            )
                            FilterChip(
                                selected = current.alignmentMode == "TEMPLATE",
                                onClick = { viewModel.adjustPendingPreview(newMode = "TEMPLATE") },
                                label = { Text("Template") }
                            )
                            FilterChip(
                                selected = coarseNudge,
                                onClick = { coarseNudge = !coarseNudge },
                                label = { Text(if (coarseNudge) "Fast" else "Fine") }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "Offset X: %+.3f  Y: %+.3f", current.nudgeU, current.nudgeV),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.adjustPendingPreview(newNudgeU = current.nudgeU - nudgeStep) }) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Nudge left")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { viewModel.adjustPendingPreview(newNudgeV = current.nudgeV - nudgeStep) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Nudge up")
                                    }
                                    IconButton(
                                        onClick = { viewModel.adjustPendingPreview(newNudgeV = current.nudgeV + nudgeStep) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Nudge down")
                                    }
                                }
                                IconButton(onClick = { viewModel.adjustPendingPreview(newNudgeU = current.nudgeU + nudgeStep) }) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Nudge right")
                                }
                            }
                        }
                        Text(
                            text = String.format(Locale.US, "Grid Width Scale: %.2fx", current.scaleU),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = current.scaleU,
                            onValueChange = { viewModel.adjustPendingPreview(newScaleU = it) },
                            valueRange = 0.60f..1.30f
                        )
                        Text(
                            text = String.format(Locale.US, "Grid Height Scale: %.2fx", current.scaleV),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = current.scaleV,
                            onValueChange = { viewModel.adjustPendingPreview(newScaleV = it) },
                            valueRange = 0.60f..1.30f
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sensitivity:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            BubbleSensitivity.entries.forEach { sens ->
                                FilterChip(
                                    selected = current.sensitivity == sens,
                                    onClick = { viewModel.adjustPendingPreview(newSensitivity = sens) },
                                    label = { Text(sens.label) }
                                )
                            }
                        }
                        if (current.sourceBitmap != null) {
                            OutlinedButton(
                                onClick = { showCornerEditor = true },
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Adjust 4 Sheet Corners Manually")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Test Name & Date Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = current.testName,
                        onValueChange = { viewModel.updatePendingTestName(it) },
                        label = { Text("Test Name (optional)") },
                        placeholder = { Text("e.g. Vision IAS Mock 5") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Test Date: ${dateFmt.format(Date(current.testDateMillis))}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Active Exam Mode & Marking Scheme Selector (only shown after image is loaded/captured!)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = "Exam Mode: ${manualExamMode.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%dQ · Correct +%.2f · Wrong %.2f · Blank %.2f · %s",
                            manualExamMode.questionCount,
                            manualExamMode.correctMarks,
                            manualExamMode.wrongMarks,
                            manualExamMode.blankMarks,
                            manualPaperType.shortLabel
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (manualExamMode.officialNote.isNotBlank()) {
                        Text(
                            text = manualExamMode.officialNote,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExamMode.entries.forEach { mode ->
                            FilterChip(
                                selected = manualExamMode == mode,
                                onClick = { manualExamMode = mode },
                                label = { Text(mode.shortName) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaperType.entries.forEach { pt ->
                            FilterChip(
                                selected = manualPaperType == pt,
                                onClick = { manualPaperType = pt },
                                label = { Text(pt.label) }
                            )
                        }
                    }
                }
            }

            if (missingKeyCount > 0 && selectedSavedKey != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OutcomeMulti.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                        .border(1.dp, OutcomeMulti.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = "Key \"${selectedSavedKey.name}\" is missing $missingKeyCount answer(s) in Q1–Q$modeQ. Those questions will be marked No Key and excluded from max marks.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Mode Picker: Saved Answer Key vs Paste / Enter Manually
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                SegmentedButton(
                    selected = keyTab == 0,
                    onClick = { keyTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Select Saved Key")
                }
                SegmentedButton(
                    selected = keyTab == 1,
                    onClick = { keyTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Paste / Enter Manually")
                }
            }

            Spacer(Modifier.height(10.dp))

            if (keyTab == 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (answerKeys.isEmpty()) {
                        Text(
                            "No saved answer keys yet. Switch to \"Paste / Enter Manually\" to enter one now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        answerKeys.forEach { key ->
                            val selected = key.id == chosenKeyId
                            val filled = key.answers.take(key.questionCount).count { it in OmrTemplate.OPTION_LABELS }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { chosenKeyId = key.id }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = key.name,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                            ) {
                                                Text(
                                                    text = "${key.examMode.shortName} · ${key.paperType.shortLabel}",
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (key.bookletCode.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = "Set ${key.bookletCode}",
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = "$filled/${key.questionCount} set · +${String.format(Locale.US, "%.2f", key.correctMarks)} / ${String.format(Locale.US, "%.2f", key.wrongMarks)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (selected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        OutlinedTextField(
                            value = manualName,
                            onValueChange = { manualName = it },
                            label = { Text("Answer Key Name (optional)") },
                            placeholder = { Text("e.g. GS Mock Test 5") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualPaste,
                            onValueChange = { manualPaste = it },
                            label = { Text("Paste or type answers") },
                            placeholder = { Text("ABCD... or 1:A, 2:B or 1 A 2 B") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${parsedManual.size} answers detected",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (parsedManual.isNotEmpty()) OutcomeCorrect else OutcomeMulti,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = saveManualToLibrary,
                                    onCheckedChange = { saveManualToLibrary = it }
                                )
                                Text("Save to Keys", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = OmrViewModel.localMillisToUtcPickerMillis(current.testDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { pickedUtc ->
                            viewModel.updatePendingTestDate(
                                OmrViewModel.mergePickerDateWithTime(pickedUtc, current.testDateMillis)
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private val CORNER_LABELS = arrayOf("TL", "TR", "BR", "BL")

/**
 * High-precision 4-corner border editor with:
 * - Pinch-to-zoom (1x to 5x) + panning + on-screen +/-/Reset zoom buttons
 * - Dynamic parent-scroll locking so gestures never fight vertical scrolling
 * - Live 3x circular magnifying loupe with precision crosshair while dragging any corner
 */
@Composable
private fun ManualCornerEditor(
    sourceBitmap: android.graphics.Bitmap,
    corners: androidx.compose.runtime.snapshots.SnapshotStateList<Pair<Float, Float>>,
    isApplying: Boolean,
    onInteractingChange: (Boolean) -> Unit,
    onReset: () -> Unit,
    onSkipToGrid: () -> Unit,
    onApply: () -> Unit
) {
    val density = LocalDensity.current
    val handleRadiusPx = with(density) { 12.dp.toPx() }
    val touchSlopPx = with(density) { 40.dp.toPx() }
    val loupeRadiusPx = with(density) { 52.dp.toPx() }
    val loupeOffsetPx = with(density) { 82.dp.toPx() }

    val imageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
    var activeCornerIdx by remember { mutableIntStateOf(-1) }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val cx = boxW / 2f
            val cy = boxH / 2f

            val imgAspect = sourceBitmap.width.toFloat() / sourceBitmap.height.coerceAtLeast(1).toFloat()
            val boxAspect = boxW / boxH
            val drawW: Float
            val drawH: Float
            val offX: Float
            val offY: Float
            if (imgAspect > boxAspect) {
                drawW = boxW
                drawH = boxW / imgAspect
                offX = 0f
                offY = (boxH - drawH) / 2f
            } else {
                drawH = boxH
                drawW = boxH * imgAspect
                offX = (boxW - drawW) / 2f
                offY = 0f
            }

            fun normToScreen(u: Float, v: Float, s: Float, p: Offset): Offset {
                val baseX = offX + u * drawW
                val baseY = offY + v * drawH
                return Offset(cx + (baseX - cx) * s + p.x, cy + (baseY - cy) * s + p.y)
            }

            fun screenToNorm(sx: Float, sy: Float, s: Float, p: Offset): Pair<Float, Float> {
                val baseX = (sx - p.x - cx) / s + cx
                val baseY = (sy - p.y - cy) / s + cy
                val u = ((baseX - offX) / drawW).coerceIn(0f, 1f)
                val v = ((baseY - offY) / drawH).coerceIn(0f, 1f)
                return u to v
            }

            fun clampPan(p: Offset, s: Float): Offset {
                if (s <= 1.01f) return Offset.Zero
                val maxX = (drawW * s) / 2f
                val maxY = (drawH * s) / 2f
                return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offX, offY) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onInteractingChange(true)
                            var draggingIdx = -1
                            var bestDist = touchSlopPx
                            for (i in 0 until 4) {
                                val pt = normToScreen(corners[i].first, corners[i].second, scale, pan)
                                val d = hypot(down.position.x - pt.x, down.position.y - pt.y)
                                if (d < bestDist) {
                                    bestDist = d
                                    draggingIdx = i
                                }
                            }
                            activeCornerIdx = draggingIdx

                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size >= 2) {
                                    // Two-finger pinch zoom & pan takes priority cleanly
                                    activeCornerIdx = -1
                                    draggingIdx = -1
                                    val z = event.calculateZoom()
                                    val p = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val oldScale = scale
                                    val newScale = (oldScale * z).coerceIn(1f, 5f)
                                    val ratio = newScale / oldScale
                                    val newPan = if (newScale <= 1.01f) {
                                        Offset.Zero
                                    } else {
                                        val dxC = centroid.x - cx
                                        val dyC = centroid.y - cy
                                        Offset(
                                            pan.x * ratio + dxC * (1f - ratio) + p.x,
                                            pan.y * ratio + dyC * (1f - ratio) + p.y
                                        )
                                    }
                                    scale = newScale
                                    pan = clampPan(newPan, newScale)
                                    event.changes.forEach { it.consume() }
                                } else if (pressed.size == 1) {
                                    val ch = pressed[0]
                                    if (draggingIdx in 0..3) {
                                        val (nu, nv) = screenToNorm(ch.position.x, ch.position.y, scale, pan)
                                        corners[draggingIdx] = nu to nv
                                        ch.consume()
                                    } else if (scale > 1.05f) {
                                        val delta = ch.position - ch.previousPosition
                                        pan = clampPan(pan + delta, scale)
                                        ch.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            activeCornerIdx = -1
                            onInteractingChange(false)
                        }
                    }
            ) {
                // 1. Draw the zoomed/panned source image directly inside clipped box
                clipRect {
                    val topLeft = normToScreen(0f, 0f, scale, pan)
                    val bottomRight = normToScreen(1f, 1f, scale, pan)
                    drawImage(
                        image = imageBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(sourceBitmap.width, sourceBitmap.height),
                        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                        dstSize = IntSize(
                            (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                            (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
                        )
                    )
                }

                // 2. Draw quad polygon
                val pts = corners.map { (u, v) -> normToScreen(u, v, scale, pan) }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path, color = Color(0xFF14B8A6).copy(alpha = 0.14f))
                drawPath(path, color = Color(0xFF2DD4BF), style = Stroke(width = 3.2f))

                // 3. Draw corner handles (fixed screen size so they stay easy to grab at any zoom)
                pts.forEachIndexed { idx, p ->
                    val active = idx == activeCornerIdx
                    val r = if (active) handleRadiusPx * 1.15f else handleRadiusPx
                    drawCircle(
                        color = if (active) Color(0xFFF59E0B) else Color(0xFF0F4C5C),
                        radius = r,
                        center = p
                    )
                    drawCircle(
                        color = Color.White,
                        radius = r,
                        center = p,
                        style = Stroke(width = 3f)
                    )
                }

                // 4. Precision Magnifying Loupe while actively dragging a corner handle!
                val dIdx = activeCornerIdx
                if (dIdx in 0..3) {
                    val (u, v) = corners[dIdx]
                    val fingerPt = pts[dIdx]
                    val loupeY = if (fingerPt.y - loupeOffsetPx - loupeRadiusPx < 10f) {
                        (fingerPt.y + loupeOffsetPx).coerceAtMost(size.height - loupeRadiusPx - 8f)
                    } else {
                        (fingerPt.y - loupeOffsetPx).coerceAtLeast(loupeRadiusPx + 8f)
                    }
                    val loupeX = fingerPt.x.coerceIn(loupeRadiusPx + 8f, size.width - loupeRadiusPx - 8f)
                    val loupeCenter = Offset(loupeX, loupeY)

                    // Sample patch from sourceBitmap (~3x relative zoom!)
                    val sampleRadiusSrc = (minOf(sourceBitmap.width, sourceBitmap.height) / 13f / scale.coerceIn(1f, 3f)).coerceAtLeast(24f)
                    val targetX = u * sourceBitmap.width
                    val targetY = v * sourceBitmap.height
                    val srcX1 = (targetX - sampleRadiusSrc).roundToInt().coerceIn(0, sourceBitmap.width - 1)
                    val srcY1 = (targetY - sampleRadiusSrc).roundToInt().coerceIn(0, sourceBitmap.height - 1)
                    val srcX2 = (targetX + sampleRadiusSrc).roundToInt().coerceIn(srcX1 + 1, sourceBitmap.width)
                    val srcY2 = (targetY + sampleRadiusSrc).roundToInt().coerceIn(srcY1 + 1, sourceBitmap.height)

                    // Map target pixel precisely onto loupe center even near image edges
                    val patchW = (sampleRadiusSrc * 2f).coerceAtLeast(2f)
                    val pxPerSrc = (loupeRadiusPx * 2f) / patchW
                    val dstLeft = loupeCenter.x + (srcX1 - targetX) * pxPerSrc
                    val dstTop = loupeCenter.y + (srcY1 - targetY) * pxPerSrc
                    val dstW = (srcX2 - srcX1) * pxPerSrc
                    val dstH = (srcY2 - srcY1) * pxPerSrc

                    // Drop shadow
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.55f),
                        radius = loupeRadiusPx + 4f,
                        center = loupeCenter + Offset(0f, 3f)
                    )

                    val circlePath = Path().apply {
                        addOval(
                            Rect(
                                loupeCenter.x - loupeRadiusPx,
                                loupeCenter.y - loupeRadiusPx,
                                loupeCenter.x + loupeRadiusPx,
                                loupeCenter.y + loupeRadiusPx
                            )
                        )
                    }
                    clipPath(circlePath) {
                        drawRect(color = Color(0xFF0F172A), topLeft = Offset(loupeX - loupeRadiusPx, loupeY - loupeRadiusPx), size = androidx.compose.ui.geometry.Size(loupeRadiusPx * 2f, loupeRadiusPx * 2f))
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset(srcX1, srcY1),
                            srcSize = IntSize(srcX2 - srcX1, srcY2 - srcY1),
                            dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                            dstSize = IntSize(dstW.roundToInt().coerceAtLeast(1), dstH.roundToInt().coerceAtLeast(1))
                        )
                        // Precision crosshair
                        val chHalf = loupeRadiusPx * 0.42f
                        drawLine(Color.Black.copy(alpha = 0.65f), Offset(loupeX - chHalf, loupeY), Offset(loupeX + chHalf, loupeY), strokeWidth = 4.5f)
                        drawLine(Color.Black.copy(alpha = 0.65f), Offset(loupeX, loupeY - chHalf), Offset(loupeX, loupeY + chHalf), strokeWidth = 4.5f)
                        drawLine(Color(0xFF2DD4BF), Offset(loupeX - chHalf, loupeY), Offset(loupeX + chHalf, loupeY), strokeWidth = 2.2f)
                        drawLine(Color(0xFF2DD4BF), Offset(loupeX, loupeY - chHalf), Offset(loupeX, loupeY + chHalf), strokeWidth = 2.2f)
                        drawCircle(Color(0xFFF59E0B), radius = 3.5f, center = loupeCenter)
                    }
                    drawCircle(Color.White, radius = loupeRadiusPx, center = loupeCenter, style = Stroke(width = 3.5f))
                    drawCircle(Color(0xFF0F4C5C), radius = loupeRadiusPx + 2.5f, center = loupeCenter, style = Stroke(width = 2f))

                    // Label pill inside bottom of loupe
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = 24f
                        textAlign = android.graphics.Paint.Align.CENTER
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        CORNER_LABELS[dIdx],
                        loupeX,
                        loupeY + loupeRadiusPx - 12f,
                        paint
                    )
                }
            }

            // Zoom buttons overlay (+, -, Reset)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(30.dp)
                        .clickable {
                            val next = (scale - 0.6f).coerceAtLeast(1f)
                            scale = next
                            pan = clampPan(pan, next)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(30.dp)
                        .clickable {
                            val next = (scale + 0.6f).coerceAtMost(5f)
                            scale = next
                            pan = clampPan(pan, next)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                if (scale > 1.05f) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier.clickable {
                            scale = 1f
                            pan = Offset.Zero
                        }
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1fx · Reset", scale),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "Pinch or +/− to zoom · Drag handle for loupe",
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                scale = 1f
                pan = Offset.Zero
                onReset()
            }) {
                Text("Reset")
            }
            OutlinedButton(
                onClick = onSkipToGrid,
                modifier = Modifier.weight(1f)
            ) {
                Text("Use Full Image")
            }
            Button(
                onClick = onApply,
                enabled = !isApplying,
                colors = ButtonDefaults.buttonColors(containerColor = BrandTeal),
                modifier = Modifier.weight(1.2f)
            ) {
                if (isApplying) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("Apply Corners", color = Color.White)
                }
            }
        }
    }
}

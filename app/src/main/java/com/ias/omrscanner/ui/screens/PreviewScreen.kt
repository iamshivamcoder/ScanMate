package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * Shown immediately after capturing or importing an OMR sheet so the user can:
 * 1. Visually verify bubble alignment (or drag 4 corners manually if borders weren't detected).
 * 2. Set the Test Date, optional Test Name, and Exam Mode / Marking Scheme (PYQ or Mock).
 * 3. Select a saved Answer Key OR paste/enter one manually right here.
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
    val markedSingle = current.detectedAnswers.take(physicalQ).count { it.size == 1 }
    val markedMulti = current.detectedAnswers.take(physicalQ).count { it.size > 1 }
    val blankCnt = physicalQ - markedSingle - markedMulti

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Preview & Setup", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when {
                                showCornerEditor -> "Manual 4-Corner Crop"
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
                            val selected = answerKeys.firstOrNull { it.id == chosenKeyId }
                            if (selected != null) {
                                viewModel.evaluatePendingWithSavedKey(
                                    key = selected,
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
                    enabled = !isScanning && (if (keyTab == 0) answerKeys.any { it.id == chosenKeyId } else parsedManual.isNotEmpty()),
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
                .verticalScroll(rememberScrollState())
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
                        text = "4 borders couldn't be auto-detected, so the full sheet was loaded. Drag the 4 corner handles onto the grid/sheet corners and tap Apply Corners — or use Fine-Tune Alignment below.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (showCornerEditor && current.sourceBitmap != null) {
                // Interactive 4-corner manual border selector
                ManualCornerEditor(
                    sourceBitmap = current.sourceBitmap,
                    corners = corners,
                    isApplying = isScanning,
                    onReset = {
                        corners[0] = 0.05f to 0.05f
                        corners[1] = 0.95f to 0.05f
                        corners[2] = 0.95f to 0.95f
                        corners[3] = 0.05f to 0.95f
                    },
                    onSkipToGrid = { showCornerEditor = false },
                    onApply = {
                        viewModel.applyManualCorners(corners.toList()) {
                            showCornerEditor = false
                        }
                    }
                )
            } else {
                // Zoomable Preview Overlay showing detected bubble circles
                var scale by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(Offset.Zero) }
                val bmp = current.previewOverlayBitmap
                val bmpAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 1.8f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 4.5f)
                                scale = next
                                offset = if (next == 1f) Offset.Zero else offset + pan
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
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "$markedSingle marked · $blankCnt blank" +
                                (if (markedMulti > 0) " · $markedMulti multi" else "") +
                                (if (current.detectedBookletCode.isNotBlank()) " · Set ${current.detectedBookletCode}" else ""),
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (scale > 1.05f) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clickable { scale = 1f; offset = Offset.Zero }
                        ) {
                            Text("Reset Zoom", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Mode switch Auto vs Template + Fine/Coarse
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                // Saved Answer Key Selector (full-width readable names)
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
                // Inline Manual Paste / Entry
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
                            placeholder = { Text("ABCDACBD...  or  1:A, 2:B, 3-C ...") },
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

@Composable
private fun ManualCornerEditor(
    sourceBitmap: android.graphics.Bitmap,
    corners: androidx.compose.runtime.snapshots.SnapshotStateList<Pair<Float, Float>>,
    isApplying: Boolean,
    onReset: () -> Unit,
    onSkipToGrid: () -> Unit,
    onApply: () -> Unit
) {
    val density = LocalDensity.current
    val handleRadiusPx = with(density) { 14.dp.toPx() }
    val touchSlopPx = with(density) { 42.dp.toPx() }
    var activeCornerIdx by remember { mutableIntStateOf(-1) }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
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

            Image(
                bitmap = sourceBitmap.asImageBitmap(),
                contentDescription = "Original sheet for 4-corner placement",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offX, offY) {
                        detectDragGestures(
                            onDragStart = { start ->
                                var bestIdx = -1
                                var bestDist = touchSlopPx
                                for (i in 0 until 4) {
                                    val px = offX + corners[i].first * drawW
                                    val py = offY + corners[i].second * drawH
                                    val d = hypot(start.x - px, start.y - py)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = i
                                    }
                                }
                                activeCornerIdx = bestIdx
                            },
                            onDragEnd = { activeCornerIdx = -1 },
                            onDragCancel = { activeCornerIdx = -1 },
                            onDrag = { change, _ ->
                                val idx = activeCornerIdx
                                if (idx in 0..3) {
                                    change.consume()
                                    val nx = ((change.position.x - offX) / drawW).coerceIn(0.0f, 1.0f)
                                    val ny = ((change.position.y - offY) / drawH).coerceIn(0.0f, 1.0f)
                                    corners[idx] = nx to ny
                                }
                            }
                        )
                    }
            ) {
                val pts = corners.map { (u, v) ->
                    Offset(offX + u * drawW, offY + v * drawH)
                }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path, color = Color(0xFF14B8A6).copy(alpha = 0.14f))
                drawPath(path, color = Color(0xFF2DD4BF), style = Stroke(width = 3.5f))

                pts.forEachIndexed { idx, p ->
                    val active = idx == activeCornerIdx
                    drawCircle(
                        color = if (active) Color(0xFFF59E0B) else Color(0xFF0F4C5C),
                        radius = if (active) handleRadiusPx * 1.2f else handleRadiusPx,
                        center = p
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (active) handleRadiusPx * 1.2f else handleRadiusPx,
                        center = p,
                        style = Stroke(width = 3f)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onReset) {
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

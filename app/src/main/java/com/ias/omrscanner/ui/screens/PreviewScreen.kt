package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ias.omrscanner.data.BubbleSensitivity
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BorderLight
import com.ias.omrscanner.ui.theme.BrandAccent
import com.ias.omrscanner.ui.theme.BrandTeal
import com.ias.omrscanner.ui.theme.OutcomeCorrect
import com.ias.omrscanner.ui.theme.OutcomeMulti
import com.ias.omrscanner.ui.theme.SlateMuted

/**
 * Shown immediately after capturing or importing an OMR sheet so the user can:
 * 1. Visually verify bubble alignment (and nudge X/Y or switch Auto/Template if needed).
 * 2. Select an existing saved Answer Key OR paste/enter one manually right here.
 * 3. Tap "Evaluate Sheet" to run grading and view the full Result screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    var showAdjustPanel by remember { mutableStateOf(false) }

    // Manual paste state
    val activePaperType by viewModel.activePaperType.collectAsState()
    var manualExamMode by remember { mutableStateOf(activeExamMode) }
    var manualPaperType by remember { mutableStateOf(activePaperType) }
    var manualName by remember { mutableStateOf("") }
    var manualPaste by remember { mutableStateOf("") }
    var saveManualToLibrary by remember { mutableStateOf(true) }
    val parsedManual = remember(manualPaste) { OmrViewModel.parseBulkAnswerKey(manualPaste) }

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
                        Text("Preview & Select Key", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (current.alignmentMode == "AUTO") {
                                "Auto-Aligned: ${current.autoBlocksFound}×${current.physicalRowsPerBlock} (${physicalQ}Q)"
                            } else {
                                "Template Mode (${if (current.isPinkSheet) "Pink" else "B&W"})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandAccent
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showAdjustPanel = !showAdjustPanel }) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Fine-tune alignment",
                            tint = if (showAdjustPanel) BrandAccent else MaterialTheme.colorScheme.primary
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
                    enabled = if (keyTab == 0) answerKeys.any { it.id == chosenKeyId } else parsedManual.isNotEmpty(),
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

            // Expandable Manual Alignment Fine-Tune Bar
            if (showAdjustPanel) {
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
                            TextButton(onClick = { viewModel.adjustPendingPreview(0f, 0f) }) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset Offset")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Mode switch Auto vs Template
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
                            }
                            // Micro nudge directional pad
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.adjustPendingPreview(newNudgeU = current.nudgeU - 0.004f) }) {
                                    Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Nudge left")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { viewModel.adjustPendingPreview(newNudgeV = current.nudgeV - 0.004f) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Nudge up")
                                    }
                                    IconButton(
                                        onClick = { viewModel.adjustPendingPreview(newNudgeV = current.nudgeV + 0.004f) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Nudge down")
                                    }
                                }
                                IconButton(onClick = { viewModel.adjustPendingPreview(newNudgeU = current.nudgeU + 0.004f) }) {
                                    Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Nudge right")
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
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
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Active Marking Scheme Selector (applied directly during evaluation!)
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
                        text = "Marking Scheme: ${manualExamMode.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = String.format(
                            java.util.Locale.US,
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
                        com.ias.omrscanner.data.PaperType.entries.forEach { pt ->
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
                // Saved Answer Key Selector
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(key.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.White.copy(alpha = 0.8f)
                                            ) {
                                                Text(
                                                    text = key.examMode.shortName,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (key.bookletCode.isNotBlank()) {
                                                Spacer(Modifier.width(4.dp))
                                                Text("Set ${key.bookletCode}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        Text(
                                            text = "$filled/${key.questionCount} set · +${key.correctMarks} / ${key.wrongMarks}",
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
                        Text("Exam Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            com.ias.omrscanner.data.PaperType.entries.forEach { pt ->
                                FilterChip(
                                    selected = manualPaperType == pt,
                                    onClick = { manualPaperType = pt },
                                    label = { Text(pt.label) }
                                )
                            }
                        }
                        if (manualExamMode.officialNote.isNotBlank()) {
                            Text(manualExamMode.officialNote, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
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
}

package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.data.PaperType
import com.ias.omrscanner.data.QuestionOutcome
import com.ias.omrscanner.data.QuestionResult
import com.ias.omrscanner.omr.OmrGrader
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BorderLight
import com.ias.omrscanner.ui.theme.BrandTeal
import com.ias.omrscanner.ui.theme.OutcomeBlank
import com.ias.omrscanner.ui.theme.OutcomeBlankBg
import com.ias.omrscanner.ui.theme.OutcomeCorrect
import com.ias.omrscanner.ui.theme.OutcomeCorrectBg
import com.ias.omrscanner.ui.theme.OutcomeMulti
import com.ias.omrscanner.ui.theme.OutcomeMultiBg
import com.ias.omrscanner.ui.theme.OutcomeWrong
import com.ias.omrscanner.ui.theme.OutcomeWrongBg
import com.ias.omrscanner.ui.theme.SlateMuted
import java.util.Locale

private enum class ResultFilter(val label: String) {
    ALL("All"),
    CORRECT("Correct"),
    WRONG("Wrong"),
    BLANK("Blank"),
    MULTI("Multi"),
    NO_KEY("No Key")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    viewModel: OmrViewModel,
    onBack: () -> Unit,
    onSavedNavigateHistory: () -> Unit
) {
    val session by viewModel.activeResult.collectAsState()
    val answerKeys by viewModel.answerKeys.collectAsState()
    val clipboard = LocalClipboardManager.current

    val current = session
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No scan loaded.")
        }
        return
    }

    var viewMode by remember { mutableIntStateOf(0) } // 0 = Overlay, 1 = Breakdown
    var showAnnotated by remember { mutableStateOf(true) }
    var filter by remember { mutableStateOf(ResultFilter.ALL) }
    var showKeyMenu by remember { mutableStateOf(false) }

    var rollInput by remember(current.scannedAt, current.savedRecordId) {
        mutableStateOf(current.rollNumber)
    }
    var bookletInput by remember(current.scannedAt, current.savedRecordId) {
        mutableStateOf(current.bookletCode)
    }
    var subjectInput by remember(current.scannedAt, current.savedRecordId) {
        mutableStateOf(current.subjectCode)
    }

    val g = current.grading

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = current.scanName.ifBlank {
                                if (current.savedRecordId != null) "Saved Scan Result" else "Scan Result"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${g.examMode.shortName} · ${if (current.alignmentMode == "AUTO") "Auto-Aligned" else "Template"} · ${if (current.isPinkSheet) "Pink" else "B&W"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.downloadOrSharePdf(shareAfter = false, rollInput, bookletInput, subjectInput) }
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Download PDF report", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = { viewModel.downloadOrSharePdf(shareAfter = true, rollInput, bookletInput, subjectInput) }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share PDF report", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (current.savedRecordId != null) "Close" else "Rescan")
                    }
                    if (current.savedRecordId == null) {
                        Button(
                            onClick = {
                                viewModel.updateActiveMetadata(rollInput, subjectInput, bookletInput)
                                viewModel.saveActiveResult(onSavedNavigateHistory)
                            },
                            modifier = Modifier.weight(1.3f),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save to History")
                        }
                    } else {
                        Button(
                            onClick = onSavedNavigateHistory,
                            enabled = false,
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Saved")
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Score summary hero card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BrandTeal)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = String.format(Locale.US, "%.2f", g.totalMarks),
                                    color = Color.White,
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                g.isQualified?.let { passed ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (passed) OutcomeCorrect else OutcomeWrong
                                    ) {
                                        Text(
                                            text = if (passed) "QUALIFIED" else "BELOW 33%",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%s · Attempted %d/%d · %.1f max · %.1f%% acc",
                                    g.paperType.shortLabel,
                                    g.attemptedCount,
                                    g.questionCount,
                                    g.maxMarks,
                                    g.accuracyPercent
                                ),
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "+%.2f / −%.2f pen",
                                    g.positiveMarks,
                                    g.negativeMarksDeducted
                                ) + (if (g.noKeyCount > 0) " · ${g.noKeyCount} No Key" else ""),
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp
                            )
                            g.marksToQualify?.takeIf { it > 0.0 }?.let { gap ->
                                Text(
                                    text = String.format(Locale.US, "%.2f marks needed to reach %.0f qualifying cutoff", gap, g.examMode.qualifyingMarks ?: 0.0),
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Answer key live switcher
                        Box(modifier = Modifier.padding(start = 8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.clickable { showKeyMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = current.selectedKey.name,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 145.dp)
                                    )
                                    Icon(
                                        Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Switch answer key",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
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
                                            showKeyMenu = false
                                            viewModel.regradeActiveSession(key)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadge("Correct", g.correctCount, OutcomeCorrect, Color.White, Modifier.weight(1f))
                        StatBadge("Wrong", g.wrongCount, OutcomeWrong, Color.White, Modifier.weight(1f))
                        StatBadge("Blank", g.blankCount, OutcomeBlank, Color.White, Modifier.weight(1f))
                        StatBadge("Multi", g.multiMarkedCount, OutcomeMulti, Color.White, Modifier.weight(1f))
                    }
                }
            }

            // Live Exam Mode + PYQ/Mock switcher (re-grades instantly!)
            if (current.savedRecordId == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PaperType.entries.forEach { pt ->
                        FilterChip(
                            selected = g.paperType == pt,
                            onClick = { viewModel.regradeActiveWithPaperType(pt) },
                            label = { Text(pt.shortLabel, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                    ExamMode.entries.forEach { mode ->
                        FilterChip(
                            selected = g.examMode == mode,
                            onClick = { viewModel.regradeActiveWithExamMode(mode) },
                            label = { Text(mode.shortName) }
                        )
                    }
                }
            }

            // Metadata row (editable only for unsaved scan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = rollInput,
                    onValueChange = { if (current.savedRecordId == null) rollInput = it },
                    label = { Text("Roll No.") },
                    placeholder = { Text(if (current.topBoxVisible) "—" else "Optional") },
                    singleLine = true,
                    readOnly = current.savedRecordId != null,
                    modifier = Modifier.weight(1.5f),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = bookletInput,
                    onValueChange = {
                        if (current.savedRecordId == null && it.length <= 1) bookletInput = it.uppercase()
                    },
                    label = { Text("Set") },
                    singleLine = true,
                    readOnly = current.savedRecordId != null,
                    modifier = Modifier.weight(0.7f),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = subjectInput,
                    onValueChange = { if (current.savedRecordId == null) subjectInput = it },
                    label = { Text("Subj.") },
                    singleLine = true,
                    readOnly = current.savedRecordId != null,
                    modifier = Modifier.weight(0.8f),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(10.dp))

            // Mode toggle: Annotated Overlay vs Question Breakdown
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                SegmentedButton(
                    selected = viewMode == 0,
                    onClick = { viewMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Annotated Sheet")
                }
                SegmentedButton(
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Q1–Q${g.questionCount} Breakdown")
                }
            }

            Spacer(Modifier.height(8.dp))

            if (viewMode == 0) {
                // Legend + Toggle Annotated vs Original
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(OutcomeCorrect, "Correct")
                        LegendDot(OutcomeWrong, "Wrong")
                        LegendDot(OutcomeMulti, "Multi")
                    }
                    FilterChip(
                        selected = showAnnotated,
                        onClick = { showAnnotated = !showAnnotated },
                        label = { Text(if (showAnnotated) "Overlay On" else "Original") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }

                val bmp = if (showAnnotated) current.annotatedBitmap ?: current.warpedBitmap else current.warpedBitmap
                if (bmp != null) {
                    ZoomableSheetViewer(
                        bitmap = bmp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                } else {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Preview image unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                // Filter chips + Q1..Q160 list
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultFilter.entries.forEach { f ->
                        val count = when (f) {
                            ResultFilter.ALL -> g.results.size
                            ResultFilter.CORRECT -> g.correctCount
                            ResultFilter.WRONG -> g.wrongCount
                            ResultFilter.BLANK -> g.blankCount
                            ResultFilter.MULTI -> g.multiMarkedCount
                            ResultFilter.NO_KEY -> g.noKeyCount
                        }
                        if (f != ResultFilter.NO_KEY || count > 0) {
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text("${f.label} ($count)") }
                            )
                        }
                    }
                }

                val filtered = g.results.filter { qr ->
                    when (filter) {
                        ResultFilter.ALL -> true
                        ResultFilter.CORRECT -> qr.outcome == QuestionOutcome.CORRECT
                        ResultFilter.WRONG -> qr.outcome == QuestionOutcome.WRONG
                        ResultFilter.BLANK -> qr.outcome == QuestionOutcome.BLANK
                        ResultFilter.MULTI -> qr.outcome == QuestionOutcome.MULTI_MARKED
                        ResultFilter.NO_KEY -> qr.outcome == QuestionOutcome.NO_KEY
                    }
                }

                // Copy filtered questions (with Marked + Key!) + optional Reset Overrides
                if (filtered.isNotEmpty() || current.overrideCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${filter.label}: ${filtered.size} Q",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (current.savedRecordId == null && current.overrideCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.clickable { viewModel.resetOverrides() }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Undo,
                                            contentDescription = "Reset overrides",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Reset (${current.overrideCount})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            if (filtered.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.clickable {
                                        val formatted = OmrGrader.formatFilteredQuestionsForCopy(
                                            filterLabel = filter.label,
                                            examShortName = g.examMode.shortName,
                                            testTitle = current.scanName.ifBlank { current.selectedKey.name },
                                            items = filtered
                                        )
                                        clipboard.setText(AnnotatedString(formatted))
                                        viewModel.showMessage("Copied ${filtered.size} ${filter.label} questions with marked & key.")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy filtered questions with marked and key",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Copy w/ Key",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                var editingQuestion by remember { mutableStateOf<QuestionResult?>(null) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.questionNumber }) { qr ->
                        QuestionBreakdownRow(
                            qr = qr,
                            editable = current.savedRecordId == null,
                            onEdit = { editingQuestion = qr }
                        )
                    }
                }

                editingQuestion?.let { qr ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { editingQuestion = null },
                        title = { Text("Override Q${qr.questionNumber}") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "Tap the actual marked option on your sheet to recalculate score immediately.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    OmrTemplate.OPTION_LABELS.forEachIndexed { idx, label ->
                                        val isPicked = qr.detectedOptions == listOf(idx)
                                        FilterChip(
                                            selected = isPicked,
                                            onClick = {
                                                viewModel.overrideDetectedAnswer(qr.questionNumber, listOf(idx))
                                                editingQuestion = null
                                            },
                                            label = { Text(label, fontWeight = FontWeight.Bold) }
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    viewModel.overrideDetectedAnswer(qr.questionNumber, emptyList())
                                    editingQuestion = null
                                }
                            ) {
                                Text("Set Blank")
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { editingQuestion = null }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    count: Int,
    accent: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = count.toString(),
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Text(
                text = label,
                color = textColor.copy(alpha = 0.78f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ZoomableSheetViewer(
    bitmap: android.graphics.Bitmap,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E293B))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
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
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale <= 1.01f) Offset.Zero else offset + pan
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val bmpAspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 1.8f)
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Scanned OMR sheet overlay",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .aspectRatio(bmpAspect)
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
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
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.clickable {
                        scale = 1f
                        offset = Offset.Zero
                    }
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx · Reset", scale),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionBreakdownRow(
    qr: QuestionResult,
    editable: Boolean = false,
    onEdit: () -> Unit = {}
) {
    val (bg, fg, tag) = when (qr.outcome) {
        QuestionOutcome.CORRECT -> Triple(OutcomeCorrectBg, OutcomeCorrect, "Correct")
        QuestionOutcome.WRONG -> Triple(OutcomeWrongBg, OutcomeWrong, "Wrong")
        QuestionOutcome.MULTI_MARKED -> Triple(OutcomeMultiBg, OutcomeMulti, "Multi")
        QuestionOutcome.BLANK -> Triple(OutcomeBlankBg, OutcomeBlank, "Blank")
        QuestionOutcome.NO_KEY -> Triple(OutcomeBlankBg, OutcomeBlank, "No Key")
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
            .clickable(enabled = editable) { onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Q${qr.questionNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.width(48.dp)
                )
                Column {
                    Text(
                        text = "Marked: ${OmrGrader.formatOptionLabels(qr.detectedOptions)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Key: ${qr.expectedOption.ifBlank { "—" }}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%+.2f", qr.marksAwarded),
                    style = MaterialTheme.typography.labelMedium,
                    color = fg,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(shape = RoundedCornerShape(8.dp), color = bg) {
                    Text(
                        text = tag,
                        color = fg,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ias.omrscanner.data.AnswerKey
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BorderLight
import com.ias.omrscanner.ui.theme.BrandTeal
import com.ias.omrscanner.ui.theme.OutcomeCorrect
import com.ias.omrscanner.ui.theme.OutcomeWrong
import com.ias.omrscanner.ui.theme.SlateMuted

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KeysScreen(viewModel: OmrViewModel) {
    val keys by viewModel.answerKeys.collectAsState()
    val selectedKeyId by viewModel.selectedKeyId.collectAsState()

    var editingKey by remember { mutableStateOf<AnswerKey?>(null) }
    var deleteConfirm by remember { mutableStateOf<AnswerKey?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Answer Keys", style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingKey = AnswerKey(name = "") },
                containerColor = BrandTeal,
                contentColor = Color.White
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New answer key")
            }
        }
    ) { padding ->
        if (keys.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Tap + to create your first answer key.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(keys, key = { it.id }) { key ->
                    val isSelected = key.id == selectedKeyId
                    val filledCount = key.answers.take(key.questionCount).count { it in OmrTemplate.OPTION_LABELS }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { viewModel.selectActiveKey(key.id) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            // Line 1: Full-width readable key name + active indicator
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = key.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                if (isSelected) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = OutcomeCorrect.copy(alpha = 0.14f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = "Active key",
                                                tint = OutcomeCorrect,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = OutcomeCorrect,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Line 2: Exam mode, paper type, and booklet set chips in FlowRow
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = "${key.examMode.shortName} · ${key.paperType.shortLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (key.bookletCode.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "Set ${key.bookletCode}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Line 3: Completion & marking scheme + compact action row
                            Text(
                                text = String.format(
                                    java.util.Locale.US,
                                    "%d/%d set · +%.2f / %.2f / %.2f",
                                    filledCount,
                                    key.questionCount,
                                    key.correctMarks,
                                    key.wrongMarks,
                                    key.blankMarks
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { viewModel.duplicateAnswerKey(key) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = "Duplicate key",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { viewModel.shareAnswerKeyAsText(key) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = "Share key text",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { editingKey = key },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit key",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { deleteConfirm = key },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete key",
                                        tint = OutcomeWrong,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingKey?.let { key ->
        AnswerKeyEditorDialog(
            initial = key,
            onDismiss = { editingKey = null },
            onSave = { updated ->
                viewModel.saveAnswerKey(updated)
                editingKey = null
            }
        )
    }

    deleteConfirm?.let { key ->
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text("Delete answer key?") },
            text = { Text("Remove \"${key.name}\"? Saved scans will keep their recorded scores.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAnswerKey(key)
                        deleteConfirm = null
                    }
                ) {
                    Text("Delete", color = OutcomeWrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AnswerKeyEditorDialog(
    initial: AnswerKey,
    onDismiss: () -> Unit,
    onSave: (AnswerKey) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var bookletCode by remember { mutableStateOf(initial.bookletCode) }
    var examMode by remember { mutableStateOf(initial.examMode) }
    var paperType by remember { mutableStateOf(initial.paperType) }
    var qCountText by remember { mutableStateOf(initial.questionCount.toString()) }
    var correctText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.4f", initial.correctMarks).trimEnd('0').trimEnd('.')) }
    var wrongText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.4f", initial.wrongMarks).trimEnd('0').trimEnd('.')) }
    var blankText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.4f", initial.blankMarks).trimEnd('0').trimEnd('.')) }
    var showBulkPaste by remember { mutableStateOf(false) }

    val answers = remember {
        mutableStateListOf<String>().apply {
            for (i in 0 until OmrTemplate.QUESTION_COUNT) {
                add(initial.answers.getOrNull(i).orEmpty())
            }
        }
    }

    val activeCount = qCountText.toIntOrNull()?.coerceIn(1, OmrTemplate.QUESTION_COUNT) ?: 160

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onSave(
                                    initial.copy(
                                        name = name.trim().ifEmpty { "${examMode.shortName} ${paperType.shortLabel}" },
                                        bookletCode = bookletCode,
                                        examMode = examMode,
                                        paperType = paperType,
                                        questionCount = activeCount,
                                        correctMarks = correctText.toDoubleOrNull() ?: examMode.correctMarks,
                                        wrongMarks = wrongText.toDoubleOrNull() ?: examMode.wrongMarks,
                                        blankMarks = blankText.toDoubleOrNull() ?: examMode.defaultBlankMarksFor(paperType),
                                        answers = answers.toList()
                                    )
                                )
                            },
                            modifier = Modifier.weight(1.3f),
                            colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
                        ) {
                            Text("Save Key")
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
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (initial.id == 0L) "New Answer Key" else "Edit Answer Key",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            TextButton(onClick = { showBulkPaste = true }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Bulk Paste")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Key Name") },
                                placeholder = { Text("e.g. GS Mock #4") },
                                singleLine = true,
                                modifier = Modifier.weight(1.8f)
                            )
                            OutlinedTextField(
                                value = qCountText,
                                onValueChange = { qCountText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("Q# (max 160)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // Optional Booklet Code selector
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Set:", style = MaterialTheme.typography.labelMedium)
                            listOf("", "A", "B", "C", "D").forEach { code ->
                                FilterChip(
                                    selected = bookletCode == code,
                                    onClick = { bookletCode = code },
                                    label = { Text(if (code.isEmpty()) "Any" else code) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        // Marking scheme inputs
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = correctText,
                                onValueChange = { correctText = it },
                                label = { Text("Correct") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wrongText,
                                onValueChange = { wrongText = it },
                                label = { Text("Wrong") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = blankText,
                                onValueChange = { blankText = it },
                                label = { Text("Blank") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        // Exam Mode preset chips
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExamMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = examMode == mode,
                                    onClick = {
                                        examMode = mode
                                        qCountText = mode.questionCount.toString()
                                        correctText = String.format(java.util.Locale.US, "%.4f", mode.correctMarks).trimEnd('0').trimEnd('.')
                                        wrongText = String.format(java.util.Locale.US, "%.4f", mode.wrongMarks).trimEnd('0').trimEnd('.')
                                        blankText = String.format(java.util.Locale.US, "%.4f", mode.defaultBlankMarksFor(paperType)).trimEnd('0').trimEnd('.')
                                    },
                                    label = { Text(mode.shortName) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Type:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            com.ias.omrscanner.data.PaperType.entries.forEach { pt ->
                                FilterChip(
                                    selected = paperType == pt,
                                    onClick = {
                                        paperType = pt
                                        blankText = String.format(java.util.Locale.US, "%.4f", examMode.defaultBlankMarksFor(pt)).trimEnd('0').trimEnd('.')
                                    },
                                    label = { Text(pt.label) }
                                )
                            }
                        }
                    }
                }

                // Tap-to-pick bubble grid for Q1..activeCount
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items((0 until activeCount).toList(), key = { it }) { idx ->
                        val currentOpt = answers[idx]
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Q${idx + 1}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(46.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OmrTemplate.OPTION_LABELS.forEach { opt ->
                                        val selected = currentOpt == opt
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    answers[idx] = if (selected) "" else opt
                                                }
                                        ) {
                                            Text(
                                                text = opt,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBulkPaste) {
        var rawPaste by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkPaste = false },
            title = { Text("Bulk Paste Answer Key") },
            text = {
                Column {
                    Text(
                        text = "Paste sequential letters (e.g. ABCDACBD...) or numbered pairs (e.g. 1:A, 2:B, 3-C).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rawPaste,
                        onValueChange = { rawPaste = it },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = parseBulkAnswerKey(rawPaste)
                        parsed.forEach { (idx, opt) ->
                            if (idx in 0 until OmrTemplate.QUESTION_COUNT) {
                                answers[idx] = opt
                            }
                        }
                        showBulkPaste = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkPaste = false }) { Text("Cancel") }
            }
        )
    }
}

private fun parseBulkAnswerKey(input: String): List<Pair<Int, String>> {
    val pairRegex = Regex("(\\d{1,3})\\s*[:.\\-)]\\s*([A-Da-d])")
    val pairMatches = pairRegex.findAll(input).toList()
    if (pairMatches.isNotEmpty()) {
        return pairMatches.mapNotNull { m ->
            val q = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val opt = m.groupValues[2].uppercase()
            if (q in 1..OmrTemplate.QUESTION_COUNT) (q - 1) to opt else null
        }
    }
    // Fallback: sequential letters A-D
    val letters = input.uppercase().filter { it in "ABCD" }
    return letters.take(OmrTemplate.QUESTION_COUNT).mapIndexed { idx, ch ->
        idx to ch.toString()
    }
}

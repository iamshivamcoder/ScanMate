package com.ias.omrscanner.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.data.QuestionOutcome
import com.ias.omrscanner.omr.OmrGrader
import com.ias.omrscanner.ui.OmrViewModel
import com.ias.omrscanner.ui.theme.BorderLight
import com.ias.omrscanner.ui.theme.BrandTeal
import com.ias.omrscanner.ui.theme.OutcomeBlank
import com.ias.omrscanner.ui.theme.OutcomeCorrect
import com.ias.omrscanner.ui.theme.OutcomeMulti
import com.ias.omrscanner.ui.theme.OutcomeWrong
import com.ias.omrscanner.ui.theme.SlateMuted
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(viewModel: OmrViewModel) {
    val scans by viewModel.scans.collectAsState()
    val keys by viewModel.answerKeys.collectAsState()
    var modeFilter by remember { mutableStateOf<ExamMode?>(null) }

    val filtered = remember(scans, modeFilter) {
        if (modeFilter == null) scans else scans.filter { it.examMode == modeFilter }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics", style = MaterialTheme.typography.headlineSmall) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Exam Mode filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = modeFilter == null,
                    onClick = { modeFilter = null },
                    label = { Text("All (${scans.size})") }
                )
                ExamMode.entries.forEach { mode ->
                    val count = scans.count { it.examMode == mode }
                    FilterChip(
                        selected = modeFilter == mode,
                        onClick = { modeFilter = mode },
                        label = { Text("${mode.shortName} ($count)") }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Not enough scan data yet", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Save scans in History to see score trends, accuracy breakdowns, and weak sections.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val totalC = filtered.sumOf { it.correctCount }
                val totalW = filtered.sumOf { it.wrongCount }
                val totalB = filtered.sumOf { it.blankCount }
                val totalM = filtered.sumOf { it.multiMarkedCount }
                val avgScore = filtered.map { it.totalMarks }.average()
                val bestScore = filtered.maxOf { it.totalMarks }
                val avgAcc = filtered.map { it.accuracyPercent }.average()

                // Chronological score percentages for trend line
                val chrono = filtered.sortedBy { it.scannedAt }
                val scorePcts = chrono.map { if (it.maxMarks > 0) (it.totalMarks / it.maxMarks * 100.0).coerceIn(0.0, 100.0).toFloat() else 0f }

                // Compute section-wise accuracy & most-missed questions across filtered scans
                val blockCorrect = mutableMapOf<Int, Int>()
                val blockAttempted = mutableMapOf<Int, Int>()
                val missedCountByQ = mutableMapOf<Int, Int>()

                filtered.forEach { rec ->
                    val rawKey = keys.firstOrNull { it.id == rec.answerKeyId } ?: return@forEach
                    val key = OmrGrader.effectiveKeyForRecord(rawKey, rec) ?: return@forEach
                    val decoded = OmrGrader.decodeDetectedAnswers(rec.detectedAnswersJson)
                    val g = OmrGrader.grade(decoded, key)
                    g.results.forEach { qr ->
                        val blockIdx = (qr.questionNumber - 1) / 25
                        when (qr.outcome) {
                            QuestionOutcome.CORRECT -> {
                                blockCorrect[blockIdx] = (blockCorrect[blockIdx] ?: 0) + 1
                                blockAttempted[blockIdx] = (blockAttempted[blockIdx] ?: 0) + 1
                            }
                            QuestionOutcome.WRONG, QuestionOutcome.MULTI_MARKED -> {
                                blockAttempted[blockIdx] = (blockAttempted[blockIdx] ?: 0) + 1
                                missedCountByQ[qr.questionNumber] = (missedCountByQ[qr.questionNumber] ?: 0) + 1
                            }
                            QuestionOutcome.BLANK -> {
                                missedCountByQ[qr.questionNumber] = (missedCountByQ[qr.questionNumber] ?: 0) + 1
                            }
                            QuestionOutcome.NO_KEY -> Unit
                        }
                    }
                }

                val topMissed = missedCountByQ.entries.sortedByDescending { it.value }.take(8)

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // KPI Row
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AnalyticsKpi("Scans", filtered.size.toString(), Modifier.weight(1f))
                            AnalyticsKpi("Avg Marks", String.format(Locale.US, "%.1f", avgScore), Modifier.weight(1f))
                            AnalyticsKpi("Best", String.format(Locale.US, "%.1f", bestScore), Modifier.weight(1f))
                            AnalyticsKpi("Accuracy", String.format(Locale.US, "%.0f%%", avgAcc), Modifier.weight(1f))
                        }
                    }

                    // PYQ vs Mock Performance Comparison
                    item {
                        val pyqs = filtered.filter { it.paperType == com.ias.omrscanner.data.PaperType.PYQ }
                        val mocks = filtered.filter { it.paperType == com.ias.omrscanner.data.PaperType.MOCK }
                        val pyqPct = if (pyqs.isNotEmpty()) pyqs.map { if (it.maxMarks > 0) it.totalMarks / it.maxMarks * 100.0 else 0.0 }.average() else null
                        val mockPct = if (mocks.isNotEmpty()) mocks.map { if (it.maxMarks > 0) it.totalMarks / it.maxMarks * 100.0 else 0.0 }.average() else null
                        ChartCard(title = "PYQ vs Mock Comparison") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("PYQ (${pyqs.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = pyqPct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (pyqs.isNotEmpty()) {
                                        Text(
                                            text = String.format(Locale.US, "%.0f%% acc", pyqs.map { it.accuracyPercent }.average()),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Mock (${mocks.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                    Text(
                                        text = mockPct?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    if (mocks.isNotEmpty()) {
                                        Text(
                                            text = String.format(Locale.US, "%.0f%% acc", mocks.map { it.accuracyPercent }.average()),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Score Trend Line Chart
                    item {
                        val cutoffPct = if (modeFilter == ExamMode.UPSC_CSAT) 33f else 50f
                        val delta = if (scorePcts.size >= 2) scorePcts.last() - scorePcts[scorePcts.size - 2] else null
                        ChartCard(
                            title = "Score Trend (% of Max · ${cutoffPct.toInt()}% line)" +
                                (delta?.let { String.format(Locale.US, "  [%+.1f%%]", it) } ?: "")
                        ) {
                            ScoreTrendChart(
                                points = scorePcts,
                                cutoffPct = cutoffPct,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                            )
                        }
                    }

                    // Outcome Donut Chart
                    item {
                        ChartCard(title = "Answer Outcome Breakdown") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                OutcomeDonutChart(
                                    correct = totalC,
                                    wrong = totalW,
                                    blank = totalB,
                                    multi = totalM,
                                    modifier = Modifier.size(130.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DonutLegend("Correct", totalC, OutcomeCorrect)
                                    DonutLegend("Wrong", totalW, OutcomeWrong)
                                    DonutLegend("Blank", totalB, OutcomeBlank)
                                    DonutLegend("Multi", totalM, OutcomeMulti)
                                }
                            }
                        }
                    }

                    // Section Accuracy Bars
                    if (blockAttempted.isNotEmpty()) {
                        item {
                            ChartCard(title = "Section Accuracy (25-Q Blocks)") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    blockAttempted.keys.sorted().forEach { bIdx ->
                                        val att = blockAttempted[bIdx] ?: 0
                                        val cor = blockCorrect[bIdx] ?: 0
                                        val pct = if (att > 0) cor.toFloat() / att else 0f
                                        val startQ = bIdx * 25 + 1
                                        val endQ = startQ + 24
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("Q$startQ–Q$endQ", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                                Text("${(pct * 100).toInt()}% ($cor/$att)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFE2E8F0))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(pct.coerceIn(0f, 1f))
                                                        .height(10.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            when {
                                                                pct >= 0.7f -> OutcomeCorrect
                                                                pct >= 0.45f -> OutcomeMulti
                                                                else -> OutcomeWrong
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Most Missed Questions
                    if (topMissed.isNotEmpty()) {
                        item {
                            ChartCard(title = "Most Missed / Blank Questions") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    topMissed.forEach { (qNum, missCnt) ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFFFEE2E2)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text("Q$qNum", fontWeight = FontWeight.Bold, color = OutcomeWrong)
                                                Text("${missCnt}×", fontSize = 11.sp, color = OutcomeWrong)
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
    }
}

@Composable
private fun AnalyticsKpi(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ScoreTrendChart(
    points: List<Float>,
    cutoffPct: Float = 50f,
    modifier: Modifier = Modifier
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outline
    val accentColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val padL = 28f
        val padR = 16f
        val padT = 16f
        val padB = 22f
        val w = size.width - padL - padR
        val h = size.height - padT - padB

        // Horizontal guide lines (0%, 50%, 100%)
        listOf(0f, 0.5f, 1f).forEach { frac ->
            val y = padT + h * (1f - frac)
            drawLine(
                color = gridColor,
                start = Offset(padL, y),
                end = Offset(size.width - padR, y),
                strokeWidth = 2f
            )
        }
        // Dashed target cutoff line
        val cutY = padT + h * (1f - cutoffPct.coerceIn(0f, 100f) / 100f)
        drawLine(
            color = OutcomeMulti,
            start = Offset(padL, cutY),
            end = Offset(size.width - padR, cutY),
            strokeWidth = 2.5f,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )

        if (points.isEmpty()) return@Canvas
        val stepX = if (points.size > 1) w / (points.size - 1) else 0f

        val coords = points.mapIndexed { idx, pct ->
            val x = if (points.size > 1) padL + idx * stepX else padL + w / 2f
            val y = padT + h * (1f - pct / 100f)
            Offset(x, y)
        }

        if (coords.size >= 2) {
            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(path = path, color = accentColor, style = Stroke(width = 6f, cap = StrokeCap.Round))
        }
        coords.forEach { pt ->
            drawCircle(color = surfaceColor, radius = 9f, center = pt)
            drawCircle(color = accentColor, radius = 6f, center = pt)
        }
    }
}

@Composable
private fun OutcomeDonutChart(
    correct: Int,
    wrong: Int,
    blank: Int,
    multi: Int,
    modifier: Modifier = Modifier
) {
    val total = (correct + wrong + blank + multi).coerceAtLeast(1).toFloat()
    val slices = listOf(
        correct to OutcomeCorrect,
        wrong to OutcomeWrong,
        blank to OutcomeBlank,
        multi to OutcomeMulti
    )
    Canvas(modifier = modifier) {
        val stroke = 26f
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        var startAngle = -90f
        slices.forEach { (count, color) ->
            if (count > 0) {
                val sweep = (count / total) * 360f
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt)
                )
                startAngle += sweep
            }
        }
    }
}

@Composable
private fun DonutLegend(label: String, count: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(8.dp))
        Text("$label: $count", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

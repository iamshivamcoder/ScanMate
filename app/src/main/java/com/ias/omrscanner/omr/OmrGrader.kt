package com.ias.omrscanner.omr

import com.ias.omrscanner.data.AnswerKey
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.data.GradingSummary
import com.ias.omrscanner.data.QuestionOutcome
import com.ias.omrscanner.data.QuestionResult
import com.ias.omrscanner.data.ScanRecord

object OmrGrader {

    fun grade(detectedAnswers: List<List<Int>>, key: AnswerKey): GradingSummary {
        val activeCount = key.questionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
        var correct = 0
        var wrong = 0
        var blank = 0
        var multi = 0
        var noKey = 0
        var totalMarks = 0.0
        var positiveMarks = 0.0
        var negativeDeducted = 0.0
        var keyConfiguredCount = 0

        val results = ArrayList<QuestionResult>(activeCount)

        for (i in 0 until activeCount) {
            val expected = key.answers.getOrNull(i)?.uppercase()?.trim().orEmpty()
            // Deduplicate indices so duplicate readings never falsely trigger MULTI_MARKED
            val detected = detectedAnswers.getOrNull(i).orEmpty()
                .filter { it in 0 until OmrTemplate.OPTIONS_PER_QUESTION }
                .distinct()
                .sorted()

            if (expected !in OmrTemplate.OPTION_LABELS) {
                noKey++
                results.add(
                    QuestionResult(
                        questionNumber = i + 1,
                        detectedOptions = detected,
                        expectedOption = "",
                        outcome = QuestionOutcome.NO_KEY,
                        marksAwarded = 0.0
                    )
                )
                continue
            }

            keyConfiguredCount++
            val expectedIdx = OmrTemplate.OPTION_LABELS.indexOf(expected)
            val outcome: QuestionOutcome
            val marks: Double

            when {
                detected.isEmpty() -> {
                    outcome = QuestionOutcome.BLANK
                    marks = key.blankMarks
                    blank++
                }
                detected.size > 1 -> {
                    outcome = QuestionOutcome.MULTI_MARKED
                    marks = key.wrongMarks
                    multi++
                }
                detected[0] == expectedIdx -> {
                    outcome = QuestionOutcome.CORRECT
                    marks = key.correctMarks
                    correct++
                }
                else -> {
                    outcome = QuestionOutcome.WRONG
                    marks = key.wrongMarks
                    wrong++
                }
            }

            totalMarks += marks
            if (marks > 0.0) positiveMarks += marks
            else if (marks < 0.0) negativeDeducted += -marks
            results.add(
                QuestionResult(
                    questionNumber = i + 1,
                    detectedOptions = detected,
                    expectedOption = expected,
                    outcome = outcome,
                    marksAwarded = marks
                )
            )
        }

        val attempted = correct + wrong + multi
        val maxMarks = keyConfiguredCount * key.correctMarks
        val accuracy = if (attempted > 0) (correct.toDouble() / attempted) * 100.0 else 0.0

        return GradingSummary(
            answerKeyId = key.id,
            answerKeyName = key.name,
            examMode = key.examMode,
            paperType = key.paperType,
            questionCount = activeCount,
            correctCount = correct,
            wrongCount = wrong,
            blankCount = blank,
            multiMarkedCount = multi,
            totalMarks = totalMarks,
            maxMarks = maxMarks,
            accuracyPercent = accuracy,
            positiveMarks = positiveMarks,
            negativeMarksDeducted = negativeDeducted,
            noKeyCount = noKey,
            results = results
        )
    }

    /**
     * Builds the effective grading key for a saved ScanRecord so History, PDF export,
     * and Analytics ALWAYS respect the Exam Mode, Paper Type, Question Count, and
     * official marking scheme recorded when the scan was evaluated (even if the saved
     * AnswerKey in SQLite originally belonged to a different exam mode).
     */
    fun effectiveKeyForRecord(existingKey: AnswerKey?, record: ScanRecord): AnswerKey? {
        val base = existingKey ?: return null
        val mode = record.examMode
        return if (mode != ExamMode.CUSTOM_160) {
            base.copy(
                examMode = mode,
                paperType = record.paperType,
                questionCount = mode.questionCount,
                correctMarks = mode.correctMarks,
                wrongMarks = mode.wrongMarks,
                blankMarks = mode.blankMarks
            )
        } else {
            base.copy(
                examMode = mode,
                paperType = record.paperType,
                questionCount = record.questionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
            )
        }
    }

    fun formatFilteredQuestionsForCopy(
        filterLabel: String,
        examShortName: String,
        testTitle: String,
        items: List<QuestionResult>
    ): String {
        val headerTitle = if (testTitle.isNotBlank()) "$examShortName · $testTitle" else examShortName
        val sb = StringBuilder()
        sb.append("$filterLabel (${items.size}) — $headerTitle\n")
        items.forEachIndexed { idx, qr ->
            if (idx > 0) sb.append('\n')
            val marked = formatOptionLabels(qr.detectedOptions)
            val expected = qr.expectedOption.ifBlank { "—" }
            sb.append("Q${qr.questionNumber}: Marked $marked | Key $expected")
        }
        return sb.toString()
    }

    fun encodeDetectedAnswers(detectedAnswers: List<List<Int>>): String {
        val sb = StringBuilder(OmrTemplate.QUESTION_COUNT * 4)
        sb.append('[')
        for (i in 0 until OmrTemplate.QUESTION_COUNT) {
            if (i > 0) sb.append(',')
            val opts = detectedAnswers.getOrNull(i).orEmpty()
                .filter { it in 0 until OmrTemplate.OPTIONS_PER_QUESTION }
                .distinct()
                .sorted()
            val label = opts.joinToString("") { idx ->
                OmrTemplate.OPTION_LABELS.getOrNull(idx).orEmpty()
            }
            sb.append('"').append(label).append('"')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeDetectedAnswers(json: String): List<List<Int>> {
        val tokens = parseSimpleJsonStringArray(json)
        val result = ArrayList<List<Int>>(OmrTemplate.QUESTION_COUNT)
        for (i in 0 until OmrTemplate.QUESTION_COUNT) {
            val token = tokens.getOrNull(i).orEmpty()
            val indices = token.uppercase().mapNotNull { ch ->
                val idx = OmrTemplate.OPTION_LABELS.indexOf(ch.toString())
                if (idx >= 0) idx else null
            }.distinct().sorted()
            result.add(indices)
        }
        return result
    }

    private fun parseSimpleJsonStringArray(json: String): List<String> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
        val body = trimmed.substring(1, trimmed.length - 1).trim()
        if (body.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var i = 0
        while (i < body.length) {
            while (i < body.length && (body[i].isWhitespace() || body[i] == ',')) i++
            if (i >= body.length) break
            if (body[i] == '"') {
                i++
                val sb = StringBuilder()
                while (i < body.length && body[i] != '"') {
                    if (body[i] == '\\' && i + 1 < body.length) {
                        i++
                    }
                    sb.append(body[i])
                    i++
                }
                if (i < body.length && body[i] == '"') i++
                out.add(sb.toString())
            } else {
                val start = i
                while (i < body.length && body[i] != ',') i++
                out.add(body.substring(start, i).trim())
            }
        }
        return out
    }

    fun formatOptionLabels(indices: List<Int>): String =
        if (indices.isEmpty()) "—"
        else indices.distinct().sorted().joinToString(",") { OmrTemplate.OPTION_LABELS.getOrNull(it).orEmpty() }
}

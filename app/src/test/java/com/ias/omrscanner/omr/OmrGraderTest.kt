package com.ias.omrscanner.omr

import com.ias.omrscanner.data.AnswerKey
import com.ias.omrscanner.data.QuestionOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OmrGraderTest {

    @Test
    fun templateHasValidCoordinatesForAll640Bubbles() {
        for (q in 0 until OmrTemplate.QUESTION_COUNT) {
            for (opt in 0 until OmrTemplate.OPTIONS_PER_QUESTION) {
                val b = OmrTemplate.answerBubble(q, opt)
                assertTrue("u out of range for Q${q + 1}", b.u in 0.15f..0.99f)
                assertTrue("v out of range for Q${q + 1}", b.v in 0.01f..0.99f)
                assertTrue("rU invalid for Q${q + 1}", b.rU in 0.005f..0.02f)
            }
        }
        // Verify Q121 (col 4 row 1) sits measurably higher than Q1 (col 1 row 1)
        val q1 = OmrTemplate.answerBubble(0, 0)
        val q121 = OmrTemplate.answerBubble(120, 0)
        assertTrue("Expected Col 4 Q121 (${q121.v}) above Col 1 Q1 (${q1.v})", q121.v < q1.v - 0.004f)
    }

    @Test
    fun gradingCalculatesCorrectWrongBlankMultiWithNegativeMarking() {
        val answers = MutableList(160) { "" }
        answers[0] = "A" // correct
        answers[1] = "B" // wrong (marked C)
        answers[2] = "C" // blank
        answers[3] = "D" // multi (marked A, D)
        answers[4] = "A" // correct

        val key = AnswerKey(
            id = 1L,
            name = "Unit Test Key",
            questionCount = 5,
            correctMarks = 2.0,
            wrongMarks = -0.66,
            blankMarks = 0.0,
            answers = answers
        )

        val detected = MutableList(160) { emptyList<Int>() }
        detected[0] = listOf(0)       // A -> Correct (+2.0)
        detected[1] = listOf(2)       // C -> Wrong (-0.66)
        detected[2] = emptyList()     // Blank (0.0)
        detected[3] = listOf(0, 3)    // A,D -> Multi (-0.66)
        detected[4] = listOf(0)       // A -> Correct (+2.0)

        val summary = OmrGrader.grade(detected, key)
        assertEquals(2, summary.correctCount)
        assertEquals(1, summary.wrongCount)
        assertEquals(1, summary.blankCount)
        assertEquals(1, summary.multiMarkedCount)
        assertEquals(2.68, summary.totalMarks, 0.001)
        assertEquals(10.0, summary.maxMarks, 0.001)
        assertEquals(50.0, summary.accuracyPercent, 0.001)
        assertEquals(QuestionOutcome.MULTI_MARKED, summary.results[3].outcome)
    }

    @Test
    fun encodeAndDecodeDetectedAnswersRoundTrip() {
        val detected = MutableList(160) { emptyList<Int>() }
        detected[0] = listOf(0)
        detected[1] = listOf(1, 3)
        detected[159] = listOf(2)

        val json = OmrGrader.encodeDetectedAnswers(detected)
        val decoded = OmrGrader.decodeDetectedAnswers(json)

        assertEquals(listOf(0), decoded[0])
        assertEquals(listOf(1, 3), decoded[1])
        assertEquals(emptyList<Int>(), decoded[2])
        assertEquals(listOf(2), decoded[159])
    }

    @Test
    fun examModesHaveExpectedCountsAndCsatQualification() {
        val gs1 = com.ias.omrscanner.data.ExamMode.UPSC_GS1
        assertEquals(100, gs1.questionCount)
        assertEquals(200.0, gs1.maxMarks, 0.01)
        assertEquals(-(2.0 / 3.0), gs1.wrongMarks, 0.0001)

        val csat = com.ias.omrscanner.data.ExamMode.UPSC_CSAT
        assertEquals(80, csat.questionCount)
        assertEquals(2.5, csat.correctMarks, 0.0001)
        assertEquals(-(2.5 / 3.0), csat.wrongMarks, 0.0001)
        assertEquals(66.0, csat.qualifyingMarks!!, 0.01)

        val uppcsGs1 = com.ias.omrscanner.data.ExamMode.UPPCS_PRE
        assertEquals(150, uppcsGs1.questionCount)
        assertEquals(200.0, uppcsGs1.maxMarks, 0.01)
        assertEquals(4.0 / 3.0, uppcsGs1.correctMarks, 0.0001)
        assertEquals(-(4.0 / 9.0), uppcsGs1.wrongMarks, 0.0001)

        val uppcsCsat = com.ias.omrscanner.data.ExamMode.UPPSC_CSAT
        assertEquals(100, uppcsCsat.questionCount)
        assertEquals(200.0, uppcsCsat.maxMarks, 0.01)
        assertEquals(66.0, uppcsCsat.qualifyingMarks!!, 0.01)

        val bpsc = com.ias.omrscanner.data.ExamMode.BPSC_PRE
        assertEquals(150, bpsc.questionCount)
        assertEquals(150.0, bpsc.maxMarks, 0.01)
        assertEquals(1.0, bpsc.correctMarks, 0.0001)
        assertEquals(-(1.0 / 3.0), bpsc.wrongMarks, 0.0001)
        assertEquals(0.0, bpsc.blankMarks, 0.0001)

        // Legacy BPSC_CSAT id remaps safely to BPSC_PRE
        assertEquals(bpsc, com.ias.omrscanner.data.ExamMode.fromId("BPSC_CSAT"))

        // Verify BPSC grading: 90 correct (+90), 30 wrong (-10), 30 blank (0) = 80.00 exactly
        val bpscKey = AnswerKey(name = "BPSC Test", examMode = bpsc, answers = List(160) { "A" })
        val bpscDetected = List(160) { i ->
            when {
                i < 90 -> listOf(0)
                i < 120 -> listOf(1)
                else -> emptyList()
            }
        }
        val bpscSummary = OmrGrader.grade(bpscDetected, bpscKey)
        assertEquals(80.0, bpscSummary.totalMarks, 0.001)
        assertEquals(90.0, bpscSummary.positiveMarks, 0.001)
        assertEquals(10.0, bpscSummary.negativeMarksDeducted, 0.001)

        val csatAnswers = List(160) { "A" }
        val csatKey = AnswerKey(name = "CSAT Key", examMode = csat, answers = csatAnswers)
        // 30 correct = 75 marks >= 66 -> qualified
        val passDetected = List(160) { i -> if (i < 30) listOf(0) else emptyList() }
        val passSummary = OmrGrader.grade(passDetected, csatKey)
        assertEquals(true, passSummary.isQualified)

        // 20 correct = 50 marks < 66 -> not qualified
        val failDetected = List(160) { i -> if (i < 20) listOf(0) else emptyList() }
        val failSummary = OmrGrader.grade(failDetected, csatKey)
        assertEquals(false, failSummary.isQualified)
        assertEquals(16.0, failSummary.marksToQualify!!, 0.01)
    }

    @Test
    fun scanDisplayTitleAndDateConversionWorkCorrectly() {
        val base = com.ias.omrscanner.data.ScanRecord(
            answerKeyId = 1L,
            answerKeyName = "Sample Key",
            examMode = com.ias.omrscanner.data.ExamMode.UPSC_GS1,
            rollNumber = "123456",
            subjectCode = "01",
            bookletCode = "A",
            questionCount = 100,
            correctCount = 50,
            wrongCount = 10,
            blankCount = 40,
            multiMarkedCount = 0,
            totalMarks = 93.33,
            maxMarks = 200.0,
            accuracyPercent = 83.3,
            detectedAnswersJson = "[]",
            warpedImagePath = "",
            annotatedImagePath = "",
            isPinkSheet = true
        )
        assertEquals("Roll 123456", base.displayTitle)
        assertEquals("Vision Test 7", base.copy(scanName = "  Vision Test 7  ").displayTitle)
        assertEquals("UPSC GS1", base.copy(scanName = "", rollNumber = "").displayTitle)

        // Check DatePicker UTC conversion preserves exact calendar day & local hour
        val ref = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 14, 35, 0)
        }.timeInMillis
        val utc = com.ias.omrscanner.ui.OmrViewModel.localMillisToUtcPickerMillis(ref)
        val merged = com.ias.omrscanner.ui.OmrViewModel.mergePickerDateWithTime(utc, ref)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = merged }
        assertEquals(2026, cal.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.DECEMBER, cal.get(java.util.Calendar.MONTH))
        assertEquals(28, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(14, cal.get(java.util.Calendar.HOUR_OF_DAY))
    }
}

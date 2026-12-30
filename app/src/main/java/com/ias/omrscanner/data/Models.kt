package com.ias.omrscanner.data

/**
 * Represents an answer key configuration for grading up to 160 questions.
 */
data class AnswerKey(
    val id: Long = 0L,
    val name: String,
    val bookletCode: String = "",
    val examMode: ExamMode = ExamMode.UPSC_GS1,
    val paperType: PaperType = PaperType.MOCK,
    val questionCount: Int = examMode.questionCount,
    val correctMarks: Double = examMode.correctMarks,
    val wrongMarks: Double = examMode.wrongMarks,
    val blankMarks: Double = examMode.defaultBlankMarksFor(paperType),
    val answers: List<String> = List(160) { "" },
    val updatedAt: Long = System.currentTimeMillis()
)

enum class QuestionOutcome {
    CORRECT,
    WRONG,
    BLANK,
    MULTI_MARKED,
    NO_KEY
}

data class QuestionResult(
    val questionNumber: Int,
    val detectedOptions: List<Int>,
    val expectedOption: String,
    val outcome: QuestionOutcome,
    val marksAwarded: Double
)

data class GradingSummary(
    val answerKeyId: Long,
    val answerKeyName: String,
    val examMode: ExamMode = ExamMode.CUSTOM_160,
    val paperType: PaperType = PaperType.MOCK,
    val questionCount: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val multiMarkedCount: Int,
    val totalMarks: Double,
    val maxMarks: Double,
    val accuracyPercent: Double,
    val positiveMarks: Double = 0.0,
    val negativeMarksDeducted: Double = 0.0,
    val noKeyCount: Int = 0,
    val results: List<QuestionResult>
) {
    val attemptedCount: Int get() = correctCount + wrongCount + multiMarkedCount
    val attemptRatePercent: Double
        get() = if (questionCount > 0) (attemptedCount.toDouble() / questionCount) * 100.0 else 0.0
    val isQualified: Boolean? get() = examMode.qualifyingMarks?.let { totalMarks >= it }
    val marksToQualify: Double? get() = examMode.qualifyingMarks?.let { (it - totalMarks).coerceAtLeast(0.0) }
}

data class ScanRecord(
    val id: Long = 0L,
    val answerKeyId: Long,
    val answerKeyName: String,
    val scanName: String = "",
    val examMode: ExamMode = ExamMode.CUSTOM_160,
    val paperType: PaperType = PaperType.MOCK,
    val alignmentMode: String = "AUTO",
    val rollNumber: String,
    val subjectCode: String,
    val bookletCode: String,
    val questionCount: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val blankCount: Int,
    val multiMarkedCount: Int,
    val totalMarks: Double,
    val maxMarks: Double,
    val accuracyPercent: Double,
    val detectedAnswersJson: String,
    val warpedImagePath: String,
    val annotatedImagePath: String,
    val isPinkSheet: Boolean,
    val scannedAt: Long = System.currentTimeMillis()
) {
    val displayTitle: String
        get() = scanName.trim().ifEmpty {
            if (rollNumber.isNotBlank()) "Roll $rollNumber" else examMode.shortName
        }
}

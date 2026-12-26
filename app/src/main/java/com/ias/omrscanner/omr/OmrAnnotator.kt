package com.ias.omrscanner.omr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.ias.omrscanner.data.GradingSummary
import com.ias.omrscanner.data.QuestionOutcome

/**
 * Renders color-coded verification rings directly on the warped OMR sheet using
 * either the exact Auto-Aligned bubble coordinates or the fallback template.
 */
object OmrAnnotator {

    /**
     * Draws the detected bubble grid BEFORE grading so the user can visually confirm
     * alignment on the Pre-Grade Preview screen (and fine-tune X/Y offset if needed).
     *
     * - Thin teal ring: empty bubble
     * - Bold amber halo: detected as marked (single)
     * - Bold crimson ring: detected as multi-marked (2+ in same question)
     */
    fun renderPreviewOverlay(
        warpedBitmap: Bitmap,
        bubbleCoords: List<List<BubbleCoord>>,
        detectedAnswers: List<List<Int>>,
        activeQuestionCount: Int
    ): Bitmap {
        val output = warpedBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()

        val emptyRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(135, 13, 148, 136)
            strokeWidth = 2.0f
        }
        val markedStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(21, 128, 61)
            strokeWidth = 4.2f
        }
        val markedFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(72, 16, 185, 129)
        }
        val multiStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(217, 119, 6)
            strokeWidth = 4.2f
        }
        val multiFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(72, 245, 158, 11)
        }

        val limit = activeQuestionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
        for (qIdx in 0 until limit) {
            val rowCoords = bubbleCoords.getOrNull(qIdx) ?: continue
            val picks = detectedAnswers.getOrNull(qIdx).orEmpty()
            val isMulti = picks.size > 1
            for (optIdx in rowCoords.indices) {
                val b = rowCoords[optIdx]
                val cx = b.u * w
                val cy = b.v * h
                val r = b.rU * w * 1.15f
                if (optIdx in picks) {
                    if (isMulti) {
                        canvas.drawCircle(cx, cy, r, multiFill)
                        canvas.drawCircle(cx, cy, r, multiStroke)
                    } else {
                        canvas.drawCircle(cx, cy, r, markedFill)
                        canvas.drawCircle(cx, cy, r, markedStroke)
                    }
                } else {
                    canvas.drawCircle(cx, cy, r * 0.96f, emptyRing)
                }
            }
        }
        return output
    }

    fun renderAnnotated(
        warpedBitmap: Bitmap,
        grading: GradingSummary,
        detectedBookletCode: String = "",
        bubbleCoords: List<List<BubbleCoord>>? = null
    ): Bitmap {
        val output = warpedBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()

        val correctStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(16, 163, 74)
            strokeWidth = 4.2f
        }
        val correctFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(65, 16, 185, 129)
        }
        val wrongStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(220, 38, 38)
            strokeWidth = 4.2f
        }
        val wrongFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(60, 239, 68, 68)
        }
        val multiStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(217, 119, 6)
            strokeWidth = 4.2f
        }
        val multiFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(60, 245, 158, 11)
        }
        val expectedHint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(22, 163, 74)
            strokeWidth = 3.0f
        }
        val blankDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(165, 59, 130, 246)
            strokeWidth = 2.8f
        }

        fun coordFor(qIdx: Int, optIdx: Int): BubbleCoord =
            bubbleCoords?.getOrNull(qIdx)?.getOrNull(optIdx)
                ?: OmrTemplate.answerBubble(qIdx, optIdx)

        for (qr in grading.results) {
            val qIdx = qr.questionNumber - 1
            if (qIdx !in 0 until OmrTemplate.QUESTION_COUNT) continue
            val expectedIdx = OmrTemplate.OPTION_LABELS.indexOf(qr.expectedOption)

            when (qr.outcome) {
                QuestionOutcome.CORRECT -> {
                    for (opt in qr.detectedOptions) {
                        val b = coordFor(qIdx, opt)
                        val cx = b.u * w
                        val cy = b.v * h
                        val r = b.rU * w * 1.24f
                        canvas.drawCircle(cx, cy, r, correctFill)
                        canvas.drawCircle(cx, cy, r, correctStroke)
                    }
                }
                QuestionOutcome.WRONG -> {
                    for (opt in qr.detectedOptions) {
                        val b = coordFor(qIdx, opt)
                        val cx = b.u * w
                        val cy = b.v * h
                        val r = b.rU * w * 1.24f
                        canvas.drawCircle(cx, cy, r, wrongFill)
                        canvas.drawCircle(cx, cy, r, wrongStroke)
                    }
                    if (expectedIdx in 0..3) {
                        val eb = coordFor(qIdx, expectedIdx)
                        canvas.drawCircle(eb.u * w, eb.v * h, eb.rU * w * 1.18f, expectedHint)
                    }
                }
                QuestionOutcome.MULTI_MARKED -> {
                    for (opt in qr.detectedOptions) {
                        val b = coordFor(qIdx, opt)
                        val cx = b.u * w
                        val cy = b.v * h
                        val r = b.rU * w * 1.24f
                        canvas.drawCircle(cx, cy, r, multiFill)
                        canvas.drawCircle(cx, cy, r, multiStroke)
                    }
                    if (expectedIdx in 0..3) {
                        val eb = coordFor(qIdx, expectedIdx)
                        canvas.drawCircle(eb.u * w, eb.v * h, eb.rU * w * 1.18f, expectedHint)
                    }
                }
                QuestionOutcome.BLANK -> {
                    if (expectedIdx in 0..3) {
                        val eb = coordFor(qIdx, expectedIdx)
                        canvas.drawCircle(eb.u * w, eb.v * h, eb.rU * w * 1.14f, blankDot)
                    }
                }
                QuestionOutcome.NO_KEY -> {
                    for (opt in qr.detectedOptions) {
                        val b = coordFor(qIdx, opt)
                        canvas.drawCircle(b.u * w, b.v * h, b.rU * w * 1.15f, blankDot)
                    }
                }
            }
        }

        if (detectedBookletCode.isNotBlank() && bubbleCoords == null) {
            OmrTemplate.SIDEBAR_BOOKLET_CODE.firstOrNull { it.first == detectedBookletCode }?.let { (_, b) ->
                val cx = b.u * w
                val cy = b.v * h
                val r = b.rU * w * 1.32f
                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.rgb(15, 76, 92)
                    strokeWidth = 4.5f
                }
                canvas.drawCircle(cx, cy, r, badgePaint)
            }
        }

        return output
    }
}

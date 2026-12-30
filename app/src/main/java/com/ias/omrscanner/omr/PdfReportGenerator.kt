package com.ias.omrscanner.omr

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.ias.omrscanner.data.GradingSummary
import com.ias.omrscanner.data.QuestionOutcome
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

data class PdfReportResult(
    val shareFile: File,
    val savedLocationLabel: String
)

data class ManagedPdfReport(
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val internalFile: File? = null,
    val mediaStoreUri: Uri? = null,
    val inDownloads: Boolean = false
)

/**
 * Lists, resolves URIs for, and deletes all downloaded/saved ScanMate PDF reports.
 * Handles Android 10+ Scoped Storage (MediaStore.Downloads) plus permanent internal copies
 * in files/reports/ and legacy cache/exports/ files.
 */
object PdfReportStore {

    fun listReports(context: Context): List<ManagedPdfReport> {
        val byName = linkedMapOf<String, ManagedPdfReport>()

        // 1. Permanent internal copies (files/reports/)
        val reportsDir = File(context.filesDir, "reports")
        if (reportsDir.exists()) {
            reportsDir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
                ?.forEach { f ->
                    byName[f.name] = ManagedPdfReport(
                        fileName = f.name,
                        sizeBytes = f.length(),
                        createdAtMillis = f.lastModified(),
                        internalFile = f,
                        mediaStoreUri = null,
                        inDownloads = false
                    )
                }
        }

        // 2. Public Downloads entries created by this app (API 29+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.SIZE,
                    MediaStore.Downloads.DATE_MODIFIED
                )
                val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ? OR ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
                val args = arrayOf("ScanMate_Report_%.pdf", "OMR_Report_%.pdf")
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC"
                )?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameCol = c.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    val sizeCol = c.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                    val modCol = c.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                    while (c.moveToNext()) {
                        val id = c.getLong(idCol)
                        val name = c.getString(nameCol) ?: continue
                        val size = c.getLong(sizeCol)
                        val modMs = c.getLong(modCol) * 1000L
                        val uri = android.content.ContentUris.withAppendedId(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            id
                        )
                        val existing = byName[name]
                        byName[name] = ManagedPdfReport(
                            fileName = name,
                            sizeBytes = if (size > 0L) size else (existing?.sizeBytes ?: 0L),
                            createdAtMillis = if (modMs > 0L) modMs else (existing?.createdAtMillis ?: 0L),
                            internalFile = existing?.internalFile,
                            mediaStoreUri = uri,
                            inDownloads = true
                        )
                    }
                }
            }
        } else {
            runCatching {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dl.listFiles { f ->
                    f.isFile && f.extension.equals("pdf", ignoreCase = true) &&
                        (f.name.startsWith("ScanMate_Report_") || f.name.startsWith("OMR_Report_"))
                }?.forEach { f ->
                    val existing = byName[f.name]
                    byName[f.name] = ManagedPdfReport(
                        fileName = f.name,
                        sizeBytes = f.length(),
                        createdAtMillis = f.lastModified(),
                        internalFile = existing?.internalFile ?: f,
                        mediaStoreUri = null,
                        inDownloads = true
                    )
                }
            }
        }

        // 3. Legacy cache/exports/ PDFs from pre-v2.0.5 sessions
        val cacheDir = File(context.cacheDir, "exports")
        if (cacheDir.exists()) {
            cacheDir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
                ?.forEach { f ->
                    val existing = byName[f.name]
                    if (existing == null) {
                        byName[f.name] = ManagedPdfReport(
                            fileName = f.name,
                            sizeBytes = f.length(),
                            createdAtMillis = f.lastModified(),
                            internalFile = f,
                            mediaStoreUri = null,
                            inDownloads = false
                        )
                    } else if (existing.internalFile == null) {
                        byName[f.name] = existing.copy(internalFile = f)
                    }
                }
        }

        return byName.values.sortedByDescending { it.createdAtMillis }
    }

    fun deleteReport(context: Context, report: ManagedPdfReport): Boolean {
        var deletedAny = false
        report.mediaStoreUri?.let { uri ->
            runCatching {
                if (context.contentResolver.delete(uri, null, null) > 0) deletedAny = true
            }
        }
        report.internalFile?.let { file ->
            runCatching {
                if (file.exists() && file.delete()) deletedAny = true
            }
        }
        // Clean matching filename from internal reports/, cache/exports/, and legacy Downloads
        runCatching {
            val f1 = File(File(context.filesDir, "reports"), report.fileName)
            if (f1.exists() && f1.delete()) deletedAny = true
        }
        runCatching {
            val f2 = File(File(context.cacheDir, "exports"), report.fileName)
            if (f2.exists() && f2.delete()) deletedAny = true
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val f3 = File(dl, report.fileName)
                if (f3.exists() && f3.delete()) deletedAny = true
            }
        }
        return deletedAny
    }
}

/**
 * Generates a crisp multi-page A4 PDF evaluation report using native Android PdfDocument.
 *
 * Page 1: Branded header, exam metadata, KPI score summary, CSAT qualification badge (when applicable),
 *         and embedded annotated OMR sheet image.
 * Page 2+: 4-column question-by-question answer table (Q1..QN) with color-coded outcomes.
 */
object PdfReportGenerator {

    private const val PAGE_W = 595 // A4 width in pt (72 dpi)
    private const val PAGE_H = 842 // A4 height in pt
    private const val MARGIN = 32f

    fun generateAndSave(
        context: Context,
        grading: GradingSummary,
        annotatedBitmap: Bitmap?,
        rollNumber: String,
        subjectCode: String,
        bookletCode: String,
        alignmentMode: String,
        scannedAt: Long,
        saveToDownloads: Boolean,
        scanName: String = ""
    ): PdfReportResult {
        val pdf = PdfDocument()
        val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val dateTimeFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
        val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(scannedAt))
        val safeName = scanName.trim()
            .ifEmpty { rollNumber }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(28)
            .ifEmpty { "sheet" }
        val fileName = "ScanMate_Report_${grading.examMode.id}_${safeName}_$fileStamp.pdf"

        val teal = Color.rgb(15, 76, 92)
        val green = Color.rgb(21, 128, 61)
        val red = Color.rgb(220, 38, 38)
        val amber = Color.rgb(217, 119, 6)
        val slate = Color.rgb(71, 85, 105)
        val lightBg = Color.rgb(244, 247, 248)
        val borderGray = Color.rgb(226, 232, 240)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderGray
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            textSize = 10f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slate
            textSize = 9.5f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        // --- PAGE 1: Header + KPI Summary + Annotated Sheet ---
        val p1Info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
        val p1 = pdf.startPage(p1Info)
        val c1: Canvas = p1.canvas

        // Header banner
        bgPaint.color = teal
        c1.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_W - MARGIN, MARGIN + 68f), 10f, 10f, bgPaint)
        val headerTitle = if (scanName.isNotBlank()) "ScanMate — ${scanName.trim()}" else "ScanMate — OMR Evaluation Report"
        c1.drawText(headerTitle.take(48), MARGIN + 16f, MARGIN + 28f, titlePaint)
        c1.drawText(
            "${grading.examMode.displayName}  ·  ${grading.paperType.label}  ·  ${grading.answerKeyName}  ·  ${dateFmt.format(Date(scannedAt))}",
            MARGIN + 16f,
            MARGIN + 49f,
            subTitlePaint
        )

        // Metadata row
        var y = MARGIN + 86f
        bgPaint.color = lightBg
        c1.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 36f), 8f, 8f, bgPaint)
        c1.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 36f), 8f, 8f, strokePaint)
        val metaText = "Roll: ${rollNumber.ifBlank { "—" }}   |   " +
            "Set: ${bookletCode.ifBlank { "—" }}   |   " +
            "Type: ${grading.paperType.shortLabel}   |   " +
            String.format(Locale.US, "+%.2f / −%.2f pen", grading.positiveMarks, grading.negativeMarksDeducted) +
            "   |   Align: $alignmentMode"
        c1.drawText(metaText, MARGIN + 14f, y + 22f, boldPaint.apply { textSize = 9.0f })

        // KPI summary strip
        y += 48f
        val kpiH = 74f
        val fullW = PAGE_W - 2 * MARGIN
        bgPaint.color = teal
        c1.drawRoundRect(RectF(MARGIN, y, MARGIN + 178f, y + kpiH), 8f, 8f, bgPaint)
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val scoreSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            textSize = 9.2f
        }
        // CSAT qualifying badge tucked cleanly in top-right corner above score
        grading.isQualified?.let { passed ->
            bgPaint.color = if (passed) green else red
            c1.drawRoundRect(RectF(MARGIN + 114f, y + 8f, MARGIN + 170f, y + 22f), 5f, 5f, bgPaint)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.6f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            c1.drawText(if (passed) "QUALIFIED" else "BELOW 33%", MARGIN + 142f, y + 18f, badgePaint)
        }
        c1.drawText(String.format(Locale.US, "%.2f", grading.totalMarks), MARGIN + 14f, y + 43f, scorePaint)
        c1.drawText(
            String.format(Locale.US, "out of %.1f  ·  %.1f%% acc", grading.maxMarks, grading.accuracyPercent),
            MARGIN + 14f,
            y + 60f,
            scoreSubPaint
        )

        // Right 4 stat boxes
        val stats = listOf(
            Triple("Correct", grading.correctCount.toString(), green),
            Triple("Wrong", grading.wrongCount.toString(), red),
            Triple("Blank", grading.blankCount.toString(), slate),
            Triple("Multi", grading.multiMarkedCount.toString(), amber)
        )
        val statStartX = MARGIN + 185f
        val statGap = 8f
        val statW = (fullW - 185f - 3 * statGap) / 4f
        stats.forEachIndexed { idx, (label, value, color) ->
            val sx = statStartX + idx * (statW + statGap)
            bgPaint.color = Color.WHITE
            c1.drawRoundRect(RectF(sx, y, sx + statW, y + kpiH), 8f, 8f, bgPaint)
            c1.drawRoundRect(RectF(sx, y, sx + statW, y + kpiH), 8f, 8f, strokePaint)
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val lblPaint = Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
            c1.drawText(value, sx + statW / 2f, y + 39f, numPaint)
            c1.drawText(label, sx + statW / 2f, y + 57f, lblPaint)
        }

        // Embedded annotated OMR sheet
        y += kpiH + 18f
        c1.drawText("Annotated OMR Sheet", MARGIN, y, boldPaint.apply { textSize = 11f })
        y += 8f
        val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = slate }
        c1.drawText("Legend:  Green = Correct   ·   Red = Wrong (green ring = key)   ·   Amber = Multi-marked   ·   Blue = Blank", MARGIN, y + 6f, legendPaint)
        y += 14f

        val availH = PAGE_H - MARGIN - y - 16f
        val imgRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + availH)
        bgPaint.color = lightBg
        c1.drawRoundRect(imgRect, 8f, 8f, bgPaint)
        c1.drawRoundRect(imgRect, 8f, 8f, strokePaint)

        if (annotatedBitmap != null) {
            val scale = min((imgRect.width() - 16f) / annotatedBitmap.width, (imgRect.height() - 16f) / annotatedBitmap.height)
            val drawW = annotatedBitmap.width * scale
            val drawH = annotatedBitmap.height * scale
            val left = imgRect.left + (imgRect.width() - drawW) / 2f
            val top = imgRect.top + (imgRect.height() - drawH) / 2f
            c1.drawBitmap(
                annotatedBitmap,
                Rect(0, 0, annotatedBitmap.width, annotatedBitmap.height),
                RectF(left, top, left + drawW, top + drawH),
                null
            )
        }

        pdf.finishPage(p1)

        // --- PAGE 2: Question-by-question breakdown (up to 4 columns x 40 rows = 160Q) ---
        val p2Info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 2).create()
        val p2 = pdf.startPage(p2Info)
        val c2 = p2.canvas

        bgPaint.color = teal
        c2.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_W - MARGIN, MARGIN + 34f), 8f, 8f, bgPaint)
        c2.drawText(
            "Question-by-Question Breakdown (Q1–Q${grading.questionCount})",
            MARGIN + 14f,
            MARGIN + 22f,
            titlePaint.apply { textSize = 13f }
        )

        val tableTop = MARGIN + 48f
        val colCount = 4
        val rowsPerCol = 40
        val colGap = 10f
        val colW = (fullW - (colCount - 1) * colGap) / colCount
        val rowH = 17.5f

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 7.6f
        }

        val ptsHeaderPaint = Paint(headerTextPaint).apply { textAlign = Paint.Align.RIGHT }
        val ptsCellPaint = Paint(cellPaint).apply { textAlign = Paint.Align.RIGHT }

        for (col in 0 until colCount) {
            val startIdx = col * rowsPerCol
            if (startIdx >= grading.results.size) break
            val cx = MARGIN + col * (colW + colGap)
            bgPaint.color = Color.rgb(51, 65, 85)
            c2.drawRect(cx, tableTop, cx + colW, tableTop + 16f, bgPaint)
            c2.drawText("Q#", cx + 4f, tableTop + 11f, headerTextPaint)
            c2.drawText("Mark", cx + 28f, tableTop + 11f, headerTextPaint)
            c2.drawText("Key", cx + 56f, tableTop + 11f, headerTextPaint)
            c2.drawText("Pts", cx + colW - 4f, tableTop + 11f, ptsHeaderPaint)

            for (r in 0 until rowsPerCol) {
                val idx = startIdx + r
                if (idx >= grading.results.size) break
                val qr = grading.results[idx]
                val ry = tableTop + 16f + r * rowH

                bgPaint.color = when (qr.outcome) {
                    QuestionOutcome.CORRECT -> Color.rgb(220, 252, 231)
                    QuestionOutcome.WRONG -> Color.rgb(254, 226, 226)
                    QuestionOutcome.MULTI_MARKED -> Color.rgb(254, 243, 199)
                    QuestionOutcome.BLANK, QuestionOutcome.NO_KEY -> if (r % 2 == 0) Color.WHITE else lightBg
                }
                c2.drawRect(cx, ry, cx + colW, ry + rowH, bgPaint)
                c2.drawRect(cx, ry, cx + colW, ry + rowH, strokePaint)

                cellPaint.color = Color.rgb(15, 23, 42)
                c2.drawText("${qr.questionNumber}", cx + 4f, ry + 11.5f, cellPaint)
                c2.drawText(OmrGrader.formatOptionLabels(qr.detectedOptions), cx + 28f, ry + 11.5f, cellPaint)
                c2.drawText(qr.expectedOption.ifBlank { "—" }, cx + 56f, ry + 11.5f, cellPaint)

                ptsCellPaint.color = when (qr.outcome) {
                    QuestionOutcome.CORRECT -> green
                    QuestionOutcome.WRONG -> red
                    QuestionOutcome.MULTI_MARKED -> amber
                    else -> slate
                }
                val ptsStr = String.format(Locale.US, "%+.2f", qr.marksAwarded)
                c2.drawText(ptsStr, cx + colW - 4f, ry + 11.5f, ptsCellPaint)
            }
        }

        // Footer
        c2.drawText(
            "Generated by ScanMate v2.0.6  ·  ${dateTimeFmt.format(Date())}",
            MARGIN,
            PAGE_H - 18f,
            labelPaint.apply { textSize = 8f }
        )

        pdf.finishPage(p2)

        // Always save a permanent copy in files/reports/ so the PDF Reports Manager can always view & share it
        val reportsDir = File(context.filesDir, "reports").apply { mkdirs() }
        val shareFile = File(reportsDir, fileName)
        FileOutputStream(shareFile).use { out -> pdf.writeTo(out) }

        var savedLabel = shareFile.name
        if (saveToDownloads) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        pdf.writeTo(out)
                    }
                    savedLabel = "Downloads/$fileName"
                }
            } else {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val target = File(dl, fileName)
                runCatching {
                    FileOutputStream(target).use { out -> pdf.writeTo(out) }
                    savedLabel = "Downloads/$fileName"
                }
            }
        }

        pdf.close()
        return PdfReportResult(shareFile = shareFile, savedLocationLabel = savedLabel)
    }
}

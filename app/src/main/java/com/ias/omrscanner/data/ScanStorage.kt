package com.ias.omrscanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.ias.omrscanner.omr.OmrGrader
import com.ias.omrscanner.omr.OmrTemplate
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ScanStorage {

    fun saveScanBitmap(context: Context, bitmap: Bitmap, prefix: String): String {
        val dir = File(context.filesDir, "scans").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        return file.absolutePath
    }

    fun loadBitmapFromUri(context: Context, uri: Uri, maxEdge: Int = 2200): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val largest = maxOf(bounds.outWidth, bounds.outHeight)
        while (largest / sample > maxEdge) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val rotation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)

        return if (rotation != 0f) {
            val matrix = Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            if (rotated != raw) raw.recycle()
            rotated
        } else {
            raw
        }
    }

    fun loadBitmapFromFile(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }
}

object CsvExporter {

    fun exportScansToCsv(context: Context, scans: List<ScanRecord>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "scanmate_results_$stamp.csv")
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        val sb = StringBuilder()
        // Header row
        sb.append("Scan ID,Test Name,Date,Exam Mode,Paper Type,Alignment,Roll Number,Subject Code,Booklet Code,Answer Key,")
        sb.append("Questions,Attempted,Correct,Wrong,Blank,Multi-Marked,Score,Max Marks,Accuracy %")
        for (q in 1..OmrTemplate.QUESTION_COUNT) {
            sb.append(",Q").append(q)
        }
        sb.append('\n')

        for (r in scans) {
            val attempted = r.correctCount + r.wrongCount + r.multiMarkedCount
            sb.append(r.id).append(',')
            sb.append(csvEscape(r.displayTitle)).append(',')
            sb.append(csvEscape(dateFmt.format(Date(r.scannedAt)))).append(',')
            sb.append(csvEscape(r.examMode.shortName)).append(',')
            sb.append(csvEscape(r.paperType.shortLabel)).append(',')
            sb.append(csvEscape(r.alignmentMode)).append(',')
            sb.append(csvEscape(r.rollNumber)).append(',')
            sb.append(csvEscape(r.subjectCode)).append(',')
            sb.append(csvEscape(r.bookletCode)).append(',')
            sb.append(csvEscape(r.answerKeyName)).append(',')
            sb.append(r.questionCount).append(',')
            sb.append(attempted).append(',')
            sb.append(r.correctCount).append(',')
            sb.append(r.wrongCount).append(',')
            sb.append(r.blankCount).append(',')
            sb.append(r.multiMarkedCount).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.totalMarks)).append(',')
            sb.append(String.format(Locale.US, "%.2f", r.maxMarks)).append(',')
            sb.append(String.format(Locale.US, "%.1f", r.accuracyPercent))

            val decoded = OmrGrader.decodeDetectedAnswers(r.detectedAnswersJson)
            for (q in 0 until OmrTemplate.QUESTION_COUNT) {
                val opts = decoded.getOrNull(q).orEmpty()
                val label = opts.joinToString("") { OmrTemplate.OPTION_LABELS.getOrNull(it).orEmpty() }
                sb.append(',').append(csvEscape(label))
            }
            sb.append('\n')
        }

        file.writeText(sb.toString())
        return file
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
            "\"$clean\""
        } else {
            clean
        }
    }
}

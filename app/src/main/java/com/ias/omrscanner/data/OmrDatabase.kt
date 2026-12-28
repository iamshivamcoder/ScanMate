package com.ias.omrscanner.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ias.omrscanner.omr.OmrTemplate
import org.json.JSONArray
import java.io.File

/**
 * SQLite store for Answer Keys and Scan History with non-destructive v1 -> v2 -> v3 -> v4 migrations.
 */
class OmrDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE answer_keys (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                booklet_code TEXT NOT NULL DEFAULT '',
                exam_mode TEXT NOT NULL DEFAULT 'UPSC_GS1',
                paper_type TEXT NOT NULL DEFAULT 'MOCK',
                question_count INTEGER NOT NULL DEFAULT 100,
                correct_marks REAL NOT NULL DEFAULT 2.0,
                wrong_marks REAL NOT NULL DEFAULT -0.6666667,
                blank_marks REAL NOT NULL DEFAULT 0.0,
                answers_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE scan_records (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                answer_key_id INTEGER NOT NULL,
                answer_key_name TEXT NOT NULL,
                scan_name TEXT NOT NULL DEFAULT '',
                exam_mode TEXT NOT NULL DEFAULT 'CUSTOM_160',
                paper_type TEXT NOT NULL DEFAULT 'MOCK',
                alignment_mode TEXT NOT NULL DEFAULT 'AUTO',
                roll_number TEXT NOT NULL DEFAULT '',
                subject_code TEXT NOT NULL DEFAULT '',
                booklet_code TEXT NOT NULL DEFAULT '',
                question_count INTEGER NOT NULL,
                correct_count INTEGER NOT NULL,
                wrong_count INTEGER NOT NULL,
                blank_count INTEGER NOT NULL,
                multi_marked_count INTEGER NOT NULL,
                total_marks REAL NOT NULL,
                max_marks REAL NOT NULL,
                accuracy_percent REAL NOT NULL,
                detected_answers_json TEXT NOT NULL,
                warped_image_path TEXT NOT NULL,
                annotated_image_path TEXT NOT NULL,
                is_pink_sheet INTEGER NOT NULL DEFAULT 1,
                scanned_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        seedSampleKeys(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE answer_keys ADD COLUMN exam_mode TEXT NOT NULL DEFAULT 'CUSTOM_160'") }
            runCatching { db.execSQL("ALTER TABLE scan_records ADD COLUMN exam_mode TEXT NOT NULL DEFAULT 'CUSTOM_160'") }
            runCatching { db.execSQL("ALTER TABLE scan_records ADD COLUMN alignment_mode TEXT NOT NULL DEFAULT 'TEMPLATE'") }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE answer_keys ADD COLUMN paper_type TEXT NOT NULL DEFAULT 'MOCK'") }
            runCatching { db.execSQL("ALTER TABLE scan_records ADD COLUMN paper_type TEXT NOT NULL DEFAULT 'MOCK'") }
        }
        if (oldVersion < 4) {
            // Remove non-existent BPSC CSAT sample key & remap any user records safely to BPSC_PRE
            runCatching { db.execSQL("DELETE FROM answer_keys WHERE name = 'Sample BPSC CSAT Practice (100Q)'") }
            runCatching { db.execSQL("UPDATE answer_keys SET exam_mode = 'BPSC_PRE', question_count = 150, correct_marks = 1.0, wrong_marks = -0.3333333333333333, blank_marks = 0.0 WHERE exam_mode = 'BPSC_CSAT'") }
            runCatching { db.execSQL("UPDATE scan_records SET exam_mode = 'BPSC_PRE' WHERE exam_mode = 'BPSC_CSAT'") }
            // Fix BPSC_PRE blank marks default to 0.0 and normalize exact fractions on existing exam-mode keys
            runCatching { db.execSQL("UPDATE answer_keys SET correct_marks = 2.0, wrong_marks = -0.6666666666666666, blank_marks = 0.0 WHERE exam_mode = 'UPSC_GS1' AND ABS(wrong_marks + 0.66) < 0.02") }
            runCatching { db.execSQL("UPDATE answer_keys SET correct_marks = 2.5, wrong_marks = -0.8333333333333334, blank_marks = 0.0 WHERE exam_mode = 'UPSC_CSAT'") }
            runCatching { db.execSQL("UPDATE answer_keys SET correct_marks = 1.3333333333333333, wrong_marks = -0.4444444444444444, blank_marks = 0.0 WHERE exam_mode = 'UPPCS_PRE'") }
            runCatching { db.execSQL("UPDATE answer_keys SET correct_marks = 2.0, wrong_marks = -0.6666666666666666, blank_marks = 0.0 WHERE exam_mode = 'UPPSC_CSAT'") }
            runCatching { db.execSQL("UPDATE answer_keys SET correct_marks = 1.0, wrong_marks = -0.3333333333333333, blank_marks = 0.0 WHERE exam_mode = 'BPSC_PRE'") }
            // Ensure upgraded v1/v2 installs have a sample key for every official mode
            ensureSampleKeysExist(db)
        }
        if (oldVersion < 5) {
            runCatching { db.execSQL("ALTER TABLE scan_records ADD COLUMN scan_name TEXT NOT NULL DEFAULT ''") }
        }
    }

    private fun seedSampleKeys(db: SQLiteDatabase) {
        val sampleAnswers = List(OmrTemplate.QUESTION_COUNT) { idx ->
            OmrTemplate.OPTION_LABELS[idx % 4]
        }
        val seeds = listOf(
            ExamMode.UPSC_GS1 to "Sample UPSC GS1 (100Q)",
            ExamMode.UPSC_CSAT to "Sample UPSC CSAT (80Q)",
            ExamMode.UPPCS_PRE to "Sample UPPSC GS1 (150Q)",
            ExamMode.UPPSC_CSAT to "Sample UPPSC CSAT (100Q)",
            ExamMode.BPSC_PRE to "Sample BPSC Pre (150Q)"
        )
        val now = System.currentTimeMillis()
        for ((offset, pair) in seeds.withIndex()) {
            val (mode, label) = pair
            insertSampleKey(db, mode, label, sampleAnswers, now - offset * 1000L)
        }
    }

    private fun ensureSampleKeysExist(db: SQLiteDatabase) {
        val existingModes = mutableSetOf<String>()
        db.rawQuery("SELECT DISTINCT exam_mode FROM answer_keys", null).use { c ->
            while (c.moveToNext()) existingModes.add(c.getString(0))
        }
        val sampleAnswers = List(OmrTemplate.QUESTION_COUNT) { idx ->
            OmrTemplate.OPTION_LABELS[idx % 4]
        }
        val seeds = listOf(
            ExamMode.UPSC_GS1 to "Sample UPSC GS1 (100Q)",
            ExamMode.UPSC_CSAT to "Sample UPSC CSAT (80Q)",
            ExamMode.UPPCS_PRE to "Sample UPPSC GS1 (150Q)",
            ExamMode.UPPSC_CSAT to "Sample UPPSC CSAT (100Q)",
            ExamMode.BPSC_PRE to "Sample BPSC Pre (150Q)"
        )
        val now = System.currentTimeMillis()
        for ((offset, pair) in seeds.withIndex()) {
            val (mode, label) = pair
            if (mode.id !in existingModes) {
                insertSampleKey(db, mode, label, sampleAnswers, now - offset * 1000L)
            }
        }
    }

    private fun insertSampleKey(
        db: SQLiteDatabase,
        mode: ExamMode,
        label: String,
        answers: List<String>,
        timestamp: Long
    ) {
        val values = ContentValues().apply {
            put("name", label)
            put("booklet_code", "")
            put("exam_mode", mode.id)
            put("paper_type", PaperType.MOCK.id)
            put("question_count", mode.questionCount)
            put("correct_marks", mode.correctMarks)
            put("wrong_marks", mode.wrongMarks)
            put("blank_marks", mode.blankMarks)
            put("answers_json", encodeKeyAnswers(answers))
            put("updated_at", timestamp)
        }
        db.insert("answer_keys", null, values)
    }

    fun getAllAnswerKeys(): List<AnswerKey> {
        val list = mutableListOf<AnswerKey>()
        readableDatabase.rawQuery("SELECT * FROM answer_keys ORDER BY updated_at DESC", null).use { c ->
            val modeCol = c.getColumnIndex("exam_mode")
            val paperCol = c.getColumnIndex("paper_type")
            while (c.moveToNext()) {
                val mode = ExamMode.fromId(if (modeCol >= 0) c.getString(modeCol) else null)
                val paperType = PaperType.fromId(if (paperCol >= 0) c.getString(paperCol) else null)
                list.add(
                    AnswerKey(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        bookletCode = c.getString(c.getColumnIndexOrThrow("booklet_code")),
                        examMode = mode,
                        paperType = paperType,
                        questionCount = c.getInt(c.getColumnIndexOrThrow("question_count")),
                        correctMarks = c.getDouble(c.getColumnIndexOrThrow("correct_marks")),
                        wrongMarks = c.getDouble(c.getColumnIndexOrThrow("wrong_marks")),
                        blankMarks = c.getDouble(c.getColumnIndexOrThrow("blank_marks")),
                        answers = decodeKeyAnswers(c.getString(c.getColumnIndexOrThrow("answers_json"))),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return list
    }

    fun upsertAnswerKey(key: AnswerKey): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("name", key.name.trim().ifEmpty { "Untitled Key" })
            put("booklet_code", key.bookletCode.uppercase().trim())
            put("exam_mode", key.examMode.id)
            put("paper_type", key.paperType.id)
            put("question_count", key.questionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT))
            put("correct_marks", key.correctMarks)
            put("wrong_marks", key.wrongMarks)
            put("blank_marks", key.blankMarks)
            put("answers_json", encodeKeyAnswers(key.answers))
            put("updated_at", System.currentTimeMillis())
        }
        return if (key.id <= 0L) {
            db.insert("answer_keys", null, values)
        } else {
            db.update("answer_keys", values, "id = ?", arrayOf(key.id.toString()))
            key.id
        }
    }

    fun deleteAnswerKey(id: Long) {
        writableDatabase.delete("answer_keys", "id = ?", arrayOf(id.toString()))
    }

    fun getAllScans(): List<ScanRecord> {
        val list = mutableListOf<ScanRecord>()
        readableDatabase.rawQuery("SELECT * FROM scan_records ORDER BY scanned_at DESC", null).use { c ->
            val modeCol = c.getColumnIndex("exam_mode")
            val paperCol = c.getColumnIndex("paper_type")
            val alignCol = c.getColumnIndex("alignment_mode")
            val nameCol = c.getColumnIndex("scan_name")
            while (c.moveToNext()) {
                val mode = ExamMode.fromId(if (modeCol >= 0) c.getString(modeCol) else null)
                val paperType = PaperType.fromId(if (paperCol >= 0) c.getString(paperCol) else null)
                val alignStr = if (alignCol >= 0) c.getString(alignCol) else "AUTO"
                val scanNameStr = if (nameCol >= 0) c.getString(nameCol) else ""
                list.add(
                    ScanRecord(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        answerKeyId = c.getLong(c.getColumnIndexOrThrow("answer_key_id")),
                        answerKeyName = c.getString(c.getColumnIndexOrThrow("answer_key_name")),
                        scanName = scanNameStr ?: "",
                        examMode = mode,
                        paperType = paperType,
                        alignmentMode = alignStr ?: "AUTO",
                        rollNumber = c.getString(c.getColumnIndexOrThrow("roll_number")),
                        subjectCode = c.getString(c.getColumnIndexOrThrow("subject_code")),
                        bookletCode = c.getString(c.getColumnIndexOrThrow("booklet_code")),
                        questionCount = c.getInt(c.getColumnIndexOrThrow("question_count")),
                        correctCount = c.getInt(c.getColumnIndexOrThrow("correct_count")),
                        wrongCount = c.getInt(c.getColumnIndexOrThrow("wrong_count")),
                        blankCount = c.getInt(c.getColumnIndexOrThrow("blank_count")),
                        multiMarkedCount = c.getInt(c.getColumnIndexOrThrow("multi_marked_count")),
                        totalMarks = c.getDouble(c.getColumnIndexOrThrow("total_marks")),
                        maxMarks = c.getDouble(c.getColumnIndexOrThrow("max_marks")),
                        accuracyPercent = c.getDouble(c.getColumnIndexOrThrow("accuracy_percent")),
                        detectedAnswersJson = c.getString(c.getColumnIndexOrThrow("detected_answers_json")),
                        warpedImagePath = c.getString(c.getColumnIndexOrThrow("warped_image_path")),
                        annotatedImagePath = c.getString(c.getColumnIndexOrThrow("annotated_image_path")),
                        isPinkSheet = c.getInt(c.getColumnIndexOrThrow("is_pink_sheet")) == 1,
                        scannedAt = c.getLong(c.getColumnIndexOrThrow("scanned_at"))
                    )
                )
            }
        }
        return list
    }

    fun insertScan(record: ScanRecord): Long {
        val values = ContentValues().apply {
            put("answer_key_id", record.answerKeyId)
            put("answer_key_name", record.answerKeyName)
            put("scan_name", record.scanName.trim())
            put("exam_mode", record.examMode.id)
            put("paper_type", record.paperType.id)
            put("alignment_mode", record.alignmentMode)
            put("roll_number", record.rollNumber)
            put("subject_code", record.subjectCode)
            put("booklet_code", record.bookletCode)
            put("question_count", record.questionCount)
            put("correct_count", record.correctCount)
            put("wrong_count", record.wrongCount)
            put("blank_count", record.blankCount)
            put("multi_marked_count", record.multiMarkedCount)
            put("total_marks", record.totalMarks)
            put("max_marks", record.maxMarks)
            put("accuracy_percent", record.accuracyPercent)
            put("detected_answers_json", record.detectedAnswersJson)
            put("warped_image_path", record.warpedImagePath)
            put("annotated_image_path", record.annotatedImagePath)
            put("is_pink_sheet", if (record.isPinkSheet) 1 else 0)
            put("scanned_at", record.scannedAt)
        }
        return writableDatabase.insert("scan_records", null, values)
    }

    fun updateScanNameAndDate(id: Long, scanName: String, scannedAt: Long) {
        val values = ContentValues().apply {
            put("scan_name", scanName.trim())
            put("scanned_at", scannedAt)
        }
        writableDatabase.update("scan_records", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteScan(record: ScanRecord) {
        writableDatabase.delete("scan_records", "id = ?", arrayOf(record.id.toString()))
        runCatching { if (record.warpedImagePath.isNotBlank()) File(record.warpedImagePath).delete() }
        runCatching { if (record.annotatedImagePath.isNotBlank()) File(record.annotatedImagePath).delete() }
    }

    companion object {
        private const val DB_NAME = "omr_scanner.db"
        private const val DB_VERSION = 5

        private fun encodeKeyAnswers(answers: List<String>): String {
            val arr = JSONArray()
            for (i in 0 until OmrTemplate.QUESTION_COUNT) {
                arr.put(answers.getOrNull(i)?.uppercase()?.trim().orEmpty())
            }
            return arr.toString()
        }

        private fun decodeKeyAnswers(json: String): List<String> {
            val arr = try {
                JSONArray(json)
            } catch (_: Exception) {
                JSONArray()
            }
            return List(OmrTemplate.QUESTION_COUNT) { idx ->
                arr.optString(idx, "").uppercase().trim()
            }
        }
    }
}

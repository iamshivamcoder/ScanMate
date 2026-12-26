package com.ias.omrscanner.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ias.omrscanner.omr.OmrTemplate
import org.json.JSONArray
import java.io.File

/**
 * SQLite store for Answer Keys and Scan History with non-destructive v1 -> v2 -> v3 migrations.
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
            runCatching {
                db.execSQL("ALTER TABLE answer_keys ADD COLUMN exam_mode TEXT NOT NULL DEFAULT 'CUSTOM_160'")
            }
            runCatching {
                db.execSQL("ALTER TABLE scan_records ADD COLUMN exam_mode TEXT NOT NULL DEFAULT 'CUSTOM_160'")
            }
            runCatching {
                db.execSQL("ALTER TABLE scan_records ADD COLUMN alignment_mode TEXT NOT NULL DEFAULT 'TEMPLATE'")
            }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE answer_keys ADD COLUMN paper_type TEXT NOT NULL DEFAULT 'MOCK'")
            }
            runCatching {
                db.execSQL("ALTER TABLE scan_records ADD COLUMN paper_type TEXT NOT NULL DEFAULT 'MOCK'")
            }
        }
    }

    private fun seedSampleKeys(db: SQLiteDatabase) {
        val sampleAnswers = List(OmrTemplate.QUESTION_COUNT) { idx ->
            OmrTemplate.OPTION_LABELS[idx % 4]
        }
        val seeds = listOf(
            Triple(ExamMode.UPSC_GS1, PaperType.MOCK, "Sample UPSC GS1 (100Q)"),
            Triple(ExamMode.UPSC_CSAT, PaperType.MOCK, "Sample UPSC CSAT (80Q)"),
            Triple(ExamMode.UPPCS_PRE, PaperType.MOCK, "Sample UPPSC GS1 (150Q)"),
            Triple(ExamMode.UPPSC_CSAT, PaperType.MOCK, "Sample UPPSC CSAT (100Q)"),
            Triple(ExamMode.BPSC_PRE, PaperType.MOCK, "Sample BPSC Pre (150Q)"),
            Triple(ExamMode.BPSC_CSAT, PaperType.MOCK, "Sample BPSC CSAT Practice (100Q)")
        )
        val now = System.currentTimeMillis()
        for ((offset, triple) in seeds.withIndex()) {
            val (mode, paperType, label) = triple
            val values = ContentValues().apply {
                put("name", label)
                put("booklet_code", "")
                put("exam_mode", mode.id)
                put("paper_type", paperType.id)
                put("question_count", mode.questionCount)
                put("correct_marks", mode.correctMarks)
                put("wrong_marks", mode.wrongMarks)
                put("blank_marks", mode.defaultBlankMarksFor(paperType))
                put("answers_json", encodeKeyAnswers(sampleAnswers))
                put("updated_at", now - offset * 1000L)
            }
            db.insert("answer_keys", null, values)
        }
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
            while (c.moveToNext()) {
                val mode = ExamMode.fromId(if (modeCol >= 0) c.getString(modeCol) else null)
                val paperType = PaperType.fromId(if (paperCol >= 0) c.getString(paperCol) else null)
                val alignStr = if (alignCol >= 0) c.getString(alignCol) else "AUTO"
                list.add(
                    ScanRecord(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        answerKeyId = c.getLong(c.getColumnIndexOrThrow("answer_key_id")),
                        answerKeyName = c.getString(c.getColumnIndexOrThrow("answer_key_name")),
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

    fun deleteScan(record: ScanRecord) {
        writableDatabase.delete("scan_records", "id = ?", arrayOf(record.id.toString()))
        runCatching { if (record.warpedImagePath.isNotBlank()) File(record.warpedImagePath).delete() }
        runCatching { if (record.annotatedImagePath.isNotBlank()) File(record.annotatedImagePath).delete() }
    }

    companion object {
        private const val DB_NAME = "omr_scanner.db"
        private const val DB_VERSION = 3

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

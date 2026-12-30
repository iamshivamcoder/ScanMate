package com.ias.omrscanner.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ias.omrscanner.data.AnswerKey
import com.ias.omrscanner.data.AppSettings
import com.ias.omrscanner.data.BubbleSensitivity
import com.ias.omrscanner.data.CsvExporter
import com.ias.omrscanner.data.ExamMode
import com.ias.omrscanner.data.GradingSummary
import com.ias.omrscanner.data.OmrDatabase
import com.ias.omrscanner.data.PaperType
import com.ias.omrscanner.data.QuestionOutcome
import com.ias.omrscanner.data.QuestionResult
import com.ias.omrscanner.data.ScanRecord
import com.ias.omrscanner.data.ScanStorage
import com.ias.omrscanner.data.SettingsStore
import com.ias.omrscanner.data.ThemeMode
import com.ias.omrscanner.omr.BubbleCoord
import com.ias.omrscanner.omr.ManagedPdfReport
import com.ias.omrscanner.omr.OmrAnnotator
import com.ias.omrscanner.omr.OmrEngine
import com.ias.omrscanner.omr.OmrGrader
import com.ias.omrscanner.omr.OmrScanResult
import com.ias.omrscanner.omr.OmrTemplate
import com.ias.omrscanner.omr.PdfReportGenerator
import com.ias.omrscanner.omr.PdfReportStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

/**
 * Holds a scanned/imported OMR sheet BEFORE evaluation so the user can inspect
 * bubble alignment, drag 4 corners if borders were missed, fine-tune scale & X/Y offset,
 * choose exam mode / test date, and pick or manually paste an answer key.
 */
data class PendingPreviewSession(
    val sourceBitmap: Bitmap? = null,
    val warpedBitmap: Bitmap,
    val previewOverlayBitmap: Bitmap,
    val autoBubbleCoords: List<List<BubbleCoord>>?,
    val activeBubbleCoords: List<List<BubbleCoord>>,
    val detectedAnswers: List<List<Int>>,
    val detectedBookletCode: String,
    val detectedRollNumber: String,
    val detectedSubjectCode: String,
    val topBoxVisible: Boolean,
    val isPinkSheet: Boolean,
    val alignmentMode: String, // "AUTO" or "TEMPLATE"
    val autoBlocksFound: Int,
    val physicalRowsPerBlock: Int,
    val sensitivity: BubbleSensitivity,
    val borderDetected: Boolean = true,
    val quadCornersNorm: List<Pair<Float, Float>> = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f),
    val nudgeU: Float = 0f,
    val nudgeV: Float = 0f,
    val scaleU: Float = 1f,
    val scaleV: Float = 1f,
    val testDateMillis: Long = System.currentTimeMillis(),
    val testName: String = ""
)

data class ActiveResultSession(
    val savedRecordId: Long? = null,
    val scanName: String = "",
    val warpedBitmap: Bitmap?,
    val annotatedBitmap: Bitmap?,
    val bubbleCoords: List<List<BubbleCoord>>? = null,
    val detectedAnswers: List<List<Int>>,
    val initialDetectedAnswers: List<List<Int>>? = null,
    val rollNumber: String,
    val subjectCode: String,
    val bookletCode: String,
    val topBoxVisible: Boolean,
    val isPinkSheet: Boolean,
    val alignmentMode: String = "AUTO",
    val autoBlocksFound: Int = 0,
    val selectedKey: AnswerKey,
    val grading: GradingSummary,
    val savedWarpedPath: String = "",
    val savedAnnotatedPath: String = "",
    val scannedAt: Long = System.currentTimeMillis()
) {
    val overrideCount: Int
        get() {
            val init = initialDetectedAnswers ?: return 0
            return (0 until grading.questionCount).count { q ->
                init.getOrNull(q).orEmpty().sorted() != detectedAnswers.getOrNull(q).orEmpty().sorted()
            }
        }
}

class OmrViewModel(application: Application) : AndroidViewModel(application) {
    private val db = OmrDatabase(application)
    private val settingsStore = SettingsStore(application)

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _activeExamMode = MutableStateFlow(_settings.value.defaultExamMode)
    val activeExamMode: StateFlow<ExamMode> = _activeExamMode.asStateFlow()

    private val _activePaperType = MutableStateFlow(_settings.value.defaultPaperType)
    val activePaperType: StateFlow<PaperType> = _activePaperType.asStateFlow()

    private val _answerKeys = MutableStateFlow<List<AnswerKey>>(emptyList())
    val answerKeys: StateFlow<List<AnswerKey>> = _answerKeys.asStateFlow()

    private val _selectedKeyId = MutableStateFlow<Long>(0L)
    val selectedKeyId: StateFlow<Long> = _selectedKeyId.asStateFlow()

    private val _scans = MutableStateFlow<List<ScanRecord>>(emptyList())
    val scans: StateFlow<List<ScanRecord>> = _scans.asStateFlow()

    private val _pdfReports = MutableStateFlow<List<ManagedPdfReport>>(emptyList())
    val pdfReports: StateFlow<List<ManagedPdfReport>> = _pdfReports.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _pendingPreview = MutableStateFlow<PendingPreviewSession?>(null)
    val pendingPreview: StateFlow<PendingPreviewSession?> = _pendingPreview.asStateFlow()

    private val _activeResult = MutableStateFlow<ActiveResultSession?>(null)
    val activeResult: StateFlow<ActiveResultSession?> = _activeResult.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refreshAll()
    }

    fun clearMessage() {
        _message.value = null
    }

    fun showMessage(msg: String) {
        _message.value = msg
    }

    fun updateSettings(updated: AppSettings) {
        _settings.value = updated
        settingsStore.save(updated)
        _activeExamMode.value = updated.defaultExamMode
        _activePaperType.value = updated.defaultPaperType
    }

    fun toggleLightDark(isCurrentlyDark: Boolean) {
        val next = if (isCurrentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        updateSettings(_settings.value.copy(themeMode = next))
        _message.value = "Switched to ${next.label} Theme"
    }

    fun selectExamMode(mode: ExamMode) {
        _activeExamMode.value = mode
        _answerKeys.value.firstOrNull {
            it.examMode == mode && it.paperType == _activePaperType.value
        }?.let { match ->
            _selectedKeyId.value = match.id
        } ?: _answerKeys.value.firstOrNull { it.examMode == mode }?.let { match ->
            _selectedKeyId.value = match.id
        }
    }

    fun selectPaperType(type: PaperType) {
        _activePaperType.value = type
        _answerKeys.value.firstOrNull {
            it.examMode == _activeExamMode.value && it.paperType == type
        }?.let { match ->
            _selectedKeyId.value = match.id
        }
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val keys = db.getAllAnswerKeys()
            val history = db.getAllScans()
            val pdfs = PdfReportStore.listReports(getApplication())
            _answerKeys.value = keys
            _scans.value = history
            _pdfReports.value = pdfs
            if (keys.isNotEmpty() && keys.none { it.id == _selectedKeyId.value }) {
                val match = keys.firstOrNull { it.examMode == _activeExamMode.value } ?: keys.first()
                _selectedKeyId.value = match.id
            }
        }
    }

    fun refreshPdfReports() {
        viewModelScope.launch(Dispatchers.IO) {
            _pdfReports.value = PdfReportStore.listReports(getApplication())
        }
    }

    fun selectActiveKey(keyId: Long) {
        _selectedKeyId.value = keyId
        _answerKeys.value.firstOrNull { it.id == keyId }?.let { key ->
            _activeExamMode.value = key.examMode
        }
    }

    fun currentActiveKey(): AnswerKey? =
        _answerKeys.value.firstOrNull { it.id == _selectedKeyId.value }
            ?: _answerKeys.value.firstOrNull { it.examMode == _activeExamMode.value }
            ?: _answerKeys.value.firstOrNull()

    /**
     * Scans a captured camera bitmap and navigates to the Pre-Grade Preview screen
     * (does NOT evaluate immediately until the user picks or pastes an answer key).
     */
    fun processBitmapForPreview(bitmap: Bitmap, recycleSourceAfter: Boolean = false, onPreviewReady: () -> Unit) {
        if (_isScanning.value) return
        _isScanning.value = true
        runScanInternal(bitmap, onPreviewReady)
    }

    /**
     * Single uninterrupted loading pipeline for gallery imports.
     */
    fun processGalleryUriForPreview(uri: Uri, onPreviewReady: () -> Unit) {
        if (_isScanning.value) return
        _isScanning.value = true
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                ScanStorage.loadBitmapFromUri(getApplication(), uri)
            }
            if (bmp == null) {
                _isScanning.value = false
                _message.value = "Unable to open the selected image."
                return@launch
            }
            runScanInternal(bmp, onPreviewReady = onPreviewReady)
        }
    }

    private fun downscaleForCornerPreview(src: Bitmap, maxEdge: Int = 1600): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val nw = (src.width * ratio).toInt().coerceAtLeast(1)
        val nh = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    private fun runScanInternal(bitmap: Bitmap, onPreviewReady: () -> Unit) {
        val currentSettings = _settings.value

        viewModelScope.launch {
            val keptSource = withContext(Dispatchers.Default) { downscaleForCornerPreview(bitmap) }
            val result = withContext(Dispatchers.Default) {
                OmrEngine.scanSheet(
                    sourceBitmap = bitmap,
                    settings = currentSettings,
                    expectedQuestionCount = OmrTemplate.QUESTION_COUNT
                )
            }
            when (result) {
                is OmrScanResult.Failure -> {
                    _message.value = result.message
                }
                is OmrScanResult.Success -> {
                    val out = result.output
                    val physicalTotal = (out.autoBlocksFound * out.physicalRowsPerBlock)
                        .takeIf { it > 0 } ?: OmrTemplate.QUESTION_COUNT
                    val previewOverlay = withContext(Dispatchers.Default) {
                        OmrAnnotator.renderPreviewOverlay(
                            warpedBitmap = out.warpedBitmap,
                            bubbleCoords = out.bubbleCoords,
                            detectedAnswers = out.detectedAnswers,
                            activeQuestionCount = minOf(OmrTemplate.QUESTION_COUNT, physicalTotal)
                        )
                    }
                    _pendingPreview.value = PendingPreviewSession(
                        sourceBitmap = keptSource,
                        warpedBitmap = out.warpedBitmap,
                        previewOverlayBitmap = previewOverlay,
                        autoBubbleCoords = if (out.alignmentMode == "AUTO") out.bubbleCoords else null,
                        activeBubbleCoords = out.bubbleCoords,
                        detectedAnswers = out.detectedAnswers,
                        detectedBookletCode = out.detectedBookletCode,
                        detectedRollNumber = out.detectedRollNumber,
                        detectedSubjectCode = out.detectedSubjectCode,
                        topBoxVisible = out.topBoxVisible,
                        isPinkSheet = out.isPinkSheet,
                        alignmentMode = out.alignmentMode,
                        autoBlocksFound = out.autoBlocksFound,
                        physicalRowsPerBlock = out.physicalRowsPerBlock,
                        sensitivity = currentSettings.sensitivity,
                        borderDetected = out.borderDetected,
                        quadCornersNorm = out.quadCornersNorm,
                        testDateMillis = System.currentTimeMillis()
                    )
                    if (!out.borderDetected) {
                        _message.value = "4 borders not auto-detected — drag corners or adjust alignment manually."
                    }
                    onPreviewReady()
                }
            }
            _isScanning.value = false
        }
    }

    /**
     * Re-warps the original source image using 4 user-placed corners (TL, TR, BR, BL normalized 0..1)
     * and re-runs auto-alignment + bubble detection while preserving user's test name & date.
     */
    fun applyManualCorners(cornersNorm: List<Pair<Float, Float>>, onDone: () -> Unit = {}) {
        val current = _pendingPreview.value ?: return
        val src = current.sourceBitmap ?: return
        if (_isScanning.value) return
        _isScanning.value = true
        val currentSettings = _settings.value.copy(sensitivity = current.sensitivity)

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                OmrEngine.scanWithManualCorners(
                    sourceBitmap = src,
                    cornersNorm = cornersNorm,
                    settings = currentSettings,
                    expectedQuestionCount = OmrTemplate.QUESTION_COUNT
                )
            }
            when (result) {
                is OmrScanResult.Failure -> _message.value = result.message
                is OmrScanResult.Success -> {
                    val out = result.output
                    val physicalTotal = (out.autoBlocksFound * out.physicalRowsPerBlock)
                        .takeIf { it > 0 } ?: OmrTemplate.QUESTION_COUNT
                    val previewOverlay = withContext(Dispatchers.Default) {
                        OmrAnnotator.renderPreviewOverlay(
                            warpedBitmap = out.warpedBitmap,
                            bubbleCoords = out.bubbleCoords,
                            detectedAnswers = out.detectedAnswers,
                            activeQuestionCount = minOf(OmrTemplate.QUESTION_COUNT, physicalTotal)
                        )
                    }
                    _pendingPreview.value = current.copy(
                        warpedBitmap = out.warpedBitmap,
                        previewOverlayBitmap = previewOverlay,
                        autoBubbleCoords = if (out.alignmentMode == "AUTO") out.bubbleCoords else null,
                        activeBubbleCoords = out.bubbleCoords,
                        detectedAnswers = out.detectedAnswers,
                        detectedBookletCode = out.detectedBookletCode,
                        detectedRollNumber = out.detectedRollNumber,
                        detectedSubjectCode = out.detectedSubjectCode,
                        topBoxVisible = out.topBoxVisible,
                        isPinkSheet = out.isPinkSheet,
                        alignmentMode = out.alignmentMode,
                        autoBlocksFound = out.autoBlocksFound,
                        physicalRowsPerBlock = out.physicalRowsPerBlock,
                        borderDetected = true,
                        quadCornersNorm = out.quadCornersNorm,
                        nudgeU = 0f,
                        nudgeV = 0f,
                        scaleU = 1f,
                        scaleV = 1f
                    )
                    _message.value = if (out.alignmentMode == "AUTO") {
                        "Manual corners applied · Auto-Aligned ${out.autoBlocksFound}×${out.physicalRowsPerBlock}"
                    } else {
                        "Manual corners applied · Template ready"
                    }
                    onDone()
                }
            }
            _isScanning.value = false
        }
    }

    fun updatePendingTestDate(dateMillis: Long) {
        val current = _pendingPreview.value ?: return
        _pendingPreview.value = current.copy(testDateMillis = dateMillis)
    }

    fun updatePendingTestName(name: String) {
        val current = _pendingPreview.value ?: return
        _pendingPreview.value = current.copy(testName = name)
    }

    /**
     * Live alignment fine-tuning right inside Pre-Grade Preview: shift grid by (du, dv),
     * scale grid width/height around center, switch between Auto-Aligned and Template coordinates,
     * or adjust bubble fill sensitivity.
     */
    fun adjustPendingPreview(
        newNudgeU: Float? = null,
        newNudgeV: Float? = null,
        newMode: String? = null,
        newSensitivity: BubbleSensitivity? = null,
        newScaleU: Float? = null,
        newScaleV: Float? = null
    ) {
        val current = _pendingPreview.value ?: return
        val nudgeU = newNudgeU ?: current.nudgeU
        val nudgeV = newNudgeV ?: current.nudgeV
        val scaleU = (newScaleU ?: current.scaleU).coerceIn(0.6f, 1.3f)
        val scaleV = (newScaleV ?: current.scaleV).coerceIn(0.6f, 1.3f)
        val mode = newMode ?: current.alignmentMode
        val sensitivity = newSensitivity ?: current.sensitivity

        viewModelScope.launch(Dispatchers.Default) {
            val baseCoords = if (mode == "AUTO" && current.autoBubbleCoords != null) {
                current.autoBubbleCoords
            } else {
                OmrEngine.buildTemplateCoords()
            }
            val shiftedCoords = baseCoords.map { row ->
                row.map { b ->
                    val su = 0.5f + (b.u - 0.5f) * scaleU + nudgeU
                    val sv = 0.5f + (b.v - 0.5f) * scaleV + nudgeV
                    BubbleCoord(
                        u = su.coerceIn(0.01f, 0.99f),
                        v = sv.coerceIn(0.01f, 0.99f),
                        rU = (b.rU * ((scaleU + scaleV) / 2f)).coerceIn(0.005f, 0.03f)
                    )
                }
            }
            val physicalTotal = if (mode == "AUTO" && current.autoBlocksFound > 0) {
                minOf(OmrTemplate.QUESTION_COUNT, current.autoBlocksFound * current.physicalRowsPerBlock)
            } else {
                OmrTemplate.QUESTION_COUNT
            }
            val rescored = OmrEngine.rescoreWarpedSheet(
                warpedBitmap = current.warpedBitmap,
                bubbleCoords = shiftedCoords,
                isPink = current.isPinkSheet,
                sensitivity = sensitivity,
                activeQuestionCount = physicalTotal
            )
            val overlay = OmrAnnotator.renderPreviewOverlay(
                warpedBitmap = current.warpedBitmap,
                bubbleCoords = shiftedCoords,
                detectedAnswers = rescored,
                activeQuestionCount = physicalTotal
            )
            _pendingPreview.value = current.copy(
                activeBubbleCoords = shiftedCoords,
                detectedAnswers = rescored,
                previewOverlayBitmap = overlay,
                alignmentMode = mode,
                sensitivity = sensitivity,
                nudgeU = nudgeU,
                nudgeV = nudgeV,
                scaleU = scaleU,
                scaleV = scaleV
            )
        }
    }

    /**
     * Rotates the original source image 90 degrees CW/CCW and re-runs border & auto-align detection
     * while preserving user's test name and test date.
     */
    fun rotatePendingSource90(clockwise: Boolean = true) {
        val current = _pendingPreview.value ?: return
        val src = current.sourceBitmap ?: return
        if (_isScanning.value) return
        _isScanning.value = true
        val currentSettings = _settings.value.copy(sensitivity = current.sensitivity)
        viewModelScope.launch {
            val rotated = withContext(Dispatchers.Default) {
                val matrix = android.graphics.Matrix().apply {
                    postRotate(if (clockwise) 90f else -90f)
                }
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            }
            val result = withContext(Dispatchers.Default) {
                OmrEngine.scanSheet(
                    sourceBitmap = rotated,
                    settings = currentSettings,
                    expectedQuestionCount = OmrTemplate.QUESTION_COUNT
                )
            }
            when (result) {
                is OmrScanResult.Failure -> _message.value = result.message
                is OmrScanResult.Success -> {
                    val out = result.output
                    val physicalTotal = (out.autoBlocksFound * out.physicalRowsPerBlock)
                        .takeIf { it > 0 } ?: OmrTemplate.QUESTION_COUNT
                    val previewOverlay = withContext(Dispatchers.Default) {
                        OmrAnnotator.renderPreviewOverlay(
                            warpedBitmap = out.warpedBitmap,
                            bubbleCoords = out.bubbleCoords,
                            detectedAnswers = out.detectedAnswers,
                            activeQuestionCount = minOf(OmrTemplate.QUESTION_COUNT, physicalTotal)
                        )
                    }
                    _pendingPreview.value = current.copy(
                        sourceBitmap = rotated,
                        warpedBitmap = out.warpedBitmap,
                        previewOverlayBitmap = previewOverlay,
                        autoBubbleCoords = if (out.alignmentMode == "AUTO") out.bubbleCoords else null,
                        activeBubbleCoords = out.bubbleCoords,
                        detectedAnswers = out.detectedAnswers,
                        detectedBookletCode = out.detectedBookletCode,
                        detectedRollNumber = out.detectedRollNumber,
                        detectedSubjectCode = out.detectedSubjectCode,
                        topBoxVisible = out.topBoxVisible,
                        isPinkSheet = out.isPinkSheet,
                        alignmentMode = out.alignmentMode,
                        autoBlocksFound = out.autoBlocksFound,
                        physicalRowsPerBlock = out.physicalRowsPerBlock,
                        borderDetected = out.borderDetected,
                        quadCornersNorm = out.quadCornersNorm,
                        nudgeU = 0f,
                        nudgeV = 0f,
                        scaleU = 1f,
                        scaleV = 1f
                    )
                    _message.value = if (out.borderDetected) "Rotated 90° · Border detected" else "Rotated 90° · Full image loaded"
                }
            }
            _isScanning.value = false
        }
    }

    fun evaluatePendingWithSavedKey(
        key: AnswerKey,
        examMode: ExamMode = _activeExamMode.value,
        paperType: PaperType = _activePaperType.value,
        applyModeScheme: Boolean = true,
        onResultReady: () -> Unit
    ) {
        val preview = _pendingPreview.value ?: return
        _selectedKeyId.value = key.id
        _activeExamMode.value = examMode
        _activePaperType.value = paperType

        // Always apply the selected Exam Mode's official marking scheme when requested
        // (prevents old saved keys with +2 / -0.67 from overriding BPSC Pre or UPPSC!).
        val effectiveKey = if (applyModeScheme && examMode != ExamMode.CUSTOM_160) {
            key.copy(
                examMode = examMode,
                paperType = paperType,
                questionCount = examMode.questionCount,
                correctMarks = examMode.correctMarks,
                wrongMarks = examMode.wrongMarks,
                blankMarks = examMode.blankMarks
            )
        } else {
            key.copy(examMode = examMode, paperType = paperType)
        }
        finalizeEvaluation(preview, effectiveKey, onResultReady)
    }

    fun evaluatePendingWithManualKey(
        name: String,
        examMode: ExamMode,
        paperType: PaperType,
        rawPaste: String,
        saveToLibrary: Boolean,
        onResultReady: () -> Unit
    ) {
        val preview = _pendingPreview.value ?: return
        val parsed = parseBulkAnswerKey(rawPaste)
        if (parsed.isEmpty()) {
            _message.value = "Please enter or paste at least one answer (A, B, C, or D)."
            return
        }
        val answers = MutableList(OmrTemplate.QUESTION_COUNT) { "" }
        parsed.forEach { (idx, opt) ->
            if (idx in 0 until OmrTemplate.QUESTION_COUNT) answers[idx] = opt
        }
        // Keep official exam mode question count strict so extra pasted answers never inflate maxMarks!
        val qCount = if (examMode != ExamMode.CUSTOM_160) {
            examMode.questionCount
        } else {
            (parsed.maxOf { it.first } + 1).coerceIn(1, OmrTemplate.QUESTION_COUNT)
        }
        if (examMode != ExamMode.CUSTOM_160 && parsed.any { it.first >= examMode.questionCount }) {
            _message.value = "Note: extra answers past Q${examMode.questionCount} were ignored for ${examMode.shortName}."
        }
        _activeExamMode.value = examMode
        _activePaperType.value = paperType
        val draftKey = AnswerKey(
            id = 0L,
            name = name.trim().ifEmpty { "${examMode.shortName} ${paperType.shortLabel}" },
            bookletCode = preview.detectedBookletCode,
            examMode = examMode,
            paperType = paperType,
            questionCount = qCount,
            correctMarks = examMode.correctMarks,
            wrongMarks = examMode.wrongMarks,
            blankMarks = examMode.defaultBlankMarksFor(paperType),
            answers = answers
        )
        if (saveToLibrary) {
            viewModelScope.launch(Dispatchers.IO) {
                val id = db.upsertAnswerKey(draftKey)
                val updated = db.getAllAnswerKeys()
                _answerKeys.value = updated
                _selectedKeyId.value = id
                withContext(Dispatchers.Main) {
                    finalizeEvaluation(preview, draftKey.copy(id = id), onResultReady)
                }
            }
        } else {
            finalizeEvaluation(preview, draftKey, onResultReady)
        }
    }

    private fun finalizeEvaluation(preview: PendingPreviewSession, key: AnswerKey, onResultReady: () -> Unit) {
        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(preview.detectedAnswers, key)
            // Always pass preview.activeBubbleCoords so manual Template nudges & scales render accurately on Result!
            val annotated = OmrAnnotator.renderAnnotated(
                warpedBitmap = preview.warpedBitmap,
                grading = grading,
                detectedBookletCode = preview.detectedBookletCode,
                bubbleCoords = preview.activeBubbleCoords
            )
            _activeResult.value = ActiveResultSession(
                savedRecordId = null,
                scanName = preview.testName.trim(),
                warpedBitmap = preview.warpedBitmap,
                annotatedBitmap = annotated,
                bubbleCoords = preview.activeBubbleCoords,
                detectedAnswers = preview.detectedAnswers,
                initialDetectedAnswers = preview.detectedAnswers.map { it.toList() },
                rollNumber = preview.detectedRollNumber,
                subjectCode = preview.detectedSubjectCode,
                bookletCode = preview.detectedBookletCode,
                topBoxVisible = preview.topBoxVisible,
                isPinkSheet = preview.isPinkSheet,
                alignmentMode = preview.alignmentMode,
                autoBlocksFound = preview.autoBlocksFound,
                selectedKey = key,
                grading = grading,
                scannedAt = preview.testDateMillis
            )
            withContext(Dispatchers.Main) { onResultReady() }
        }
    }

    /**
     * Tap any question row in ResultScreen to manually override a misread bubble,
     * recalculating score, accuracy, CSAT Pass/Fail, and annotated overlay live.
     */
    fun overrideDetectedAnswer(questionNumber: Int, newOptions: List<Int>) {
        val current = _activeResult.value ?: return
        val qIdx = questionNumber - 1
        if (qIdx !in 0 until OmrTemplate.QUESTION_COUNT) return
        val mutable = current.detectedAnswers.toMutableList()
        mutable[qIdx] = newOptions.distinct().sorted()

        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(mutable, current.selectedKey)
            val annotated = current.warpedBitmap?.let {
                OmrAnnotator.renderAnnotated(
                    warpedBitmap = it,
                    grading = grading,
                    detectedBookletCode = current.bookletCode,
                    bubbleCoords = current.bubbleCoords
                )
            }
            _activeResult.value = current.copy(
                detectedAnswers = mutable,
                grading = grading,
                annotatedBitmap = annotated
            )
        }
    }

    fun resetOverrides() {
        val current = _activeResult.value ?: return
        val initial = current.initialDetectedAnswers ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(initial, current.selectedKey)
            val annotated = current.warpedBitmap?.let {
                OmrAnnotator.renderAnnotated(
                    warpedBitmap = it,
                    grading = grading,
                    detectedBookletCode = current.bookletCode,
                    bubbleCoords = current.bubbleCoords
                )
            }
            _activeResult.value = current.copy(
                detectedAnswers = initial.map { it.toList() },
                grading = grading,
                annotatedBitmap = annotated
            )
            _message.value = "Manual overrides reset."
        }
    }

    fun regradeActiveSession(newKey: AnswerKey) {
        val current = _activeResult.value ?: return
        // Preserve the active scan's Exam Mode & Paper Type instead of stale global state
        val mode = current.grading.examMode
        val paperType = current.grading.paperType
        val effective = if (mode != ExamMode.CUSTOM_160) {
            newKey.copy(
                examMode = mode,
                paperType = paperType,
                questionCount = mode.questionCount,
                correctMarks = mode.correctMarks,
                wrongMarks = mode.wrongMarks,
                blankMarks = mode.blankMarks
            )
        } else {
            newKey.copy(examMode = mode, paperType = paperType)
        }
        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(current.detectedAnswers, effective)
            val annotated = current.warpedBitmap?.let {
                OmrAnnotator.renderAnnotated(
                    warpedBitmap = it,
                    grading = grading,
                    detectedBookletCode = current.bookletCode,
                    bubbleCoords = current.bubbleCoords
                )
            }
            _activeResult.value = current.copy(
                selectedKey = effective,
                grading = grading,
                annotatedBitmap = annotated
            )
        }
    }

    fun regradeActiveWithExamMode(mode: ExamMode) {
        val current = _activeResult.value ?: return
        _activeExamMode.value = mode
        val origKey = _answerKeys.value.firstOrNull { it.id == current.selectedKey.id }
        val updatedKey = if (mode != ExamMode.CUSTOM_160) {
            current.selectedKey.copy(
                examMode = mode,
                questionCount = mode.questionCount,
                correctMarks = mode.correctMarks,
                wrongMarks = mode.wrongMarks,
                blankMarks = mode.blankMarks
            )
        } else {
            current.selectedKey.copy(
                examMode = mode,
                questionCount = origKey?.questionCount ?: ExamMode.CUSTOM_160.questionCount,
                correctMarks = origKey?.correctMarks ?: ExamMode.CUSTOM_160.correctMarks,
                wrongMarks = origKey?.wrongMarks ?: ExamMode.CUSTOM_160.wrongMarks,
                blankMarks = origKey?.blankMarks ?: ExamMode.CUSTOM_160.blankMarks
            )
        }
        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(current.detectedAnswers, updatedKey)
            val annotated = current.warpedBitmap?.let {
                OmrAnnotator.renderAnnotated(
                    warpedBitmap = it,
                    grading = grading,
                    detectedBookletCode = current.bookletCode,
                    bubbleCoords = current.bubbleCoords
                )
            }
            _activeResult.value = current.copy(
                selectedKey = updatedKey,
                grading = grading,
                annotatedBitmap = annotated
            )
        }
    }

    fun regradeActiveWithPaperType(paperType: PaperType) {
        val current = _activeResult.value ?: return
        _activePaperType.value = paperType
        val updatedKey = current.selectedKey.copy(paperType = paperType)
        viewModelScope.launch(Dispatchers.Default) {
            val grading = OmrGrader.grade(current.detectedAnswers, updatedKey)
            _activeResult.value = current.copy(
                selectedKey = updatedKey,
                grading = grading
            )
        }
    }

    fun updateActiveMetadata(rollNumber: String, subjectCode: String, bookletCode: String) {
        val current = _activeResult.value ?: return
        _activeResult.value = current.copy(
            rollNumber = rollNumber,
            subjectCode = subjectCode,
            bookletCode = bookletCode
        )
    }

    fun saveActiveResult(onSaved: () -> Unit) {
        val session = _activeResult.value ?: return
        if (session.savedRecordId != null) {
            _message.value = "Scan already saved."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val warpedPath = session.warpedBitmap?.let {
                ScanStorage.saveScanBitmap(ctx, it, "warped")
            }.orEmpty()
            val annotatedPath = session.annotatedBitmap?.let {
                ScanStorage.saveScanBitmap(ctx, it, "annotated")
            }.orEmpty()

            val g = session.grading
            val record = ScanRecord(
                answerKeyId = session.selectedKey.id,
                answerKeyName = session.selectedKey.name,
                scanName = session.scanName.trim(),
                examMode = g.examMode,
                paperType = g.paperType,
                alignmentMode = session.alignmentMode,
                rollNumber = session.rollNumber.trim(),
                subjectCode = session.subjectCode.trim(),
                bookletCode = session.bookletCode.trim().uppercase(),
                questionCount = g.questionCount,
                correctCount = g.correctCount,
                wrongCount = g.wrongCount,
                blankCount = g.blankCount,
                multiMarkedCount = g.multiMarkedCount,
                totalMarks = g.totalMarks,
                maxMarks = g.maxMarks,
                accuracyPercent = g.accuracyPercent,
                detectedAnswersJson = OmrGrader.encodeDetectedAnswers(session.detectedAnswers),
                warpedImagePath = warpedPath,
                annotatedImagePath = annotatedPath,
                isPinkSheet = session.isPinkSheet,
                scannedAt = session.scannedAt
            )
            val id = db.insertScan(record)
            _activeResult.value = session.copy(
                savedRecordId = id,
                savedWarpedPath = warpedPath,
                savedAnnotatedPath = annotatedPath
            )
            _scans.value = db.getAllScans()
            _message.value = "Scan saved to history."
            withContext(Dispatchers.Main) { onSaved() }
        }
    }

    fun downloadOrSharePdf(
        shareAfter: Boolean,
        rollOverride: String? = null,
        bookletOverride: String? = null,
        subjectOverride: String? = null
    ) {
        val session = _activeResult.value ?: return
        generatePdfInternal(
            grading = session.grading,
            annotatedBitmap = session.annotatedBitmap ?: session.warpedBitmap,
            rollNumber = rollOverride ?: session.rollNumber,
            subjectCode = subjectOverride ?: session.subjectCode,
            bookletCode = bookletOverride ?: session.bookletCode,
            alignmentMode = session.alignmentMode,
            scannedAt = session.scannedAt,
            scanName = session.scanName,
            shareAfter = shareAfter
        )
    }

    /**
     * Direct PDF export right from a History card without needing to open ResultScreen first.
     */
    fun exportRecordPdf(record: ScanRecord, shareAfter: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = OmrGrader.decodeDetectedAnswers(record.detectedAnswersJson)
            val rawKey = _answerKeys.value.firstOrNull { it.id == record.answerKeyId }
            val key = OmrGrader.effectiveKeyForRecord(rawKey, record)
            val grading = if (key != null) {
                OmrGrader.grade(decoded, key)
            } else {
                GradingSummary(
                    answerKeyId = record.answerKeyId,
                    answerKeyName = record.answerKeyName,
                    examMode = record.examMode,
                    paperType = record.paperType,
                    questionCount = record.questionCount,
                    correctCount = record.correctCount,
                    wrongCount = record.wrongCount,
                    blankCount = record.blankCount,
                    multiMarkedCount = record.multiMarkedCount,
                    totalMarks = record.totalMarks,
                    maxMarks = record.maxMarks,
                    accuracyPercent = record.accuracyPercent,
                    results = decoded.take(record.questionCount).mapIndexed { i, picks ->
                        QuestionResult(i + 1, picks, "", QuestionOutcome.NO_KEY, 0.0)
                    }
                )
            }
            val bmp = ScanStorage.loadBitmapFromFile(record.annotatedImagePath)
                ?: ScanStorage.loadBitmapFromFile(record.warpedImagePath)
            withContext(Dispatchers.Main) {
                generatePdfInternal(
                    grading = grading,
                    annotatedBitmap = bmp,
                    rollNumber = record.rollNumber,
                    subjectCode = record.subjectCode,
                    bookletCode = record.bookletCode,
                    alignmentMode = record.alignmentMode,
                    scannedAt = record.scannedAt,
                    scanName = record.scanName,
                    shareAfter = shareAfter
                )
            }
        }
    }

    private fun generatePdfInternal(
        grading: GradingSummary,
        annotatedBitmap: Bitmap?,
        rollNumber: String,
        subjectCode: String,
        bookletCode: String,
        alignmentMode: String,
        scannedAt: Long,
        scanName: String,
        shareAfter: Boolean
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    PdfReportGenerator.generateAndSave(
                        context = ctx,
                        grading = grading,
                        annotatedBitmap = annotatedBitmap,
                        rollNumber = rollNumber,
                        subjectCode = subjectCode,
                        bookletCode = bookletCode,
                        alignmentMode = alignmentMode,
                        scannedAt = scannedAt,
                        saveToDownloads = true,
                        scanName = scanName
                    )
                }
            }
            result.onSuccess { pdf ->
                refreshPdfReports()
                if (shareAfter) {
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", pdf.shareFile)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "ScanMate Report - ${scanName.ifBlank { grading.examMode.shortName }}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val chooser = Intent.createChooser(intent, "Share PDF Report").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { ctx.startActivity(chooser) }
                } else {
                    _message.value = "PDF saved to ${pdf.savedLocationLabel}"
                }
            }.onFailure { err ->
                _message.value = "PDF export failed: ${err.message ?: "unknown error"}"
            }
        }
    }

    fun openSavedScan(record: ScanRecord, onReady: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val decoded = OmrGrader.decodeDetectedAnswers(record.detectedAnswersJson)
            val rawKey = _answerKeys.value.firstOrNull { it.id == record.answerKeyId }
            val existingKey = OmrGrader.effectiveKeyForRecord(rawKey, record)
            // Preserve the saved snapshot stats if the original Answer Key was deleted!
            val grading = if (existingKey != null) {
                OmrGrader.grade(decoded, existingKey)
            } else {
                GradingSummary(
                    answerKeyId = record.answerKeyId,
                    answerKeyName = "${record.answerKeyName} (archived)",
                    examMode = record.examMode,
                    paperType = record.paperType,
                    questionCount = record.questionCount,
                    correctCount = record.correctCount,
                    wrongCount = record.wrongCount,
                    blankCount = record.blankCount,
                    multiMarkedCount = record.multiMarkedCount,
                    totalMarks = record.totalMarks,
                    maxMarks = record.maxMarks,
                    accuracyPercent = record.accuracyPercent,
                    results = decoded.take(record.questionCount).mapIndexed { i, picks ->
                        QuestionResult(i + 1, picks, "", QuestionOutcome.NO_KEY, 0.0)
                    }
                )
            }
            val key = existingKey ?: AnswerKey(
                id = record.answerKeyId,
                name = record.answerKeyName,
                bookletCode = record.bookletCode,
                examMode = record.examMode,
                paperType = record.paperType,
                questionCount = record.questionCount
            )
            val warped = ScanStorage.loadBitmapFromFile(record.warpedImagePath)
            val annotated = ScanStorage.loadBitmapFromFile(record.annotatedImagePath) ?: warped

            _activeResult.value = ActiveResultSession(
                savedRecordId = record.id,
                scanName = record.scanName,
                warpedBitmap = warped,
                annotatedBitmap = annotated,
                detectedAnswers = decoded,
                rollNumber = record.rollNumber,
                subjectCode = record.subjectCode,
                bookletCode = record.bookletCode,
                topBoxVisible = record.rollNumber.isNotBlank() || record.subjectCode.isNotBlank(),
                isPinkSheet = record.isPinkSheet,
                alignmentMode = record.alignmentMode,
                selectedKey = key,
                grading = grading,
                savedWarpedPath = record.warpedImagePath,
                savedAnnotatedPath = record.annotatedImagePath,
                scannedAt = record.scannedAt
            )
            withContext(Dispatchers.Main) { onReady() }
        }
    }

    fun updateScanRecord(record: ScanRecord, newName: String, newDateMillis: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanName = newName.trim()
            db.updateScanNameAndDate(record.id, cleanName, newDateMillis)
            _scans.value = db.getAllScans()
            val cur = _activeResult.value
            if (cur != null && cur.savedRecordId == record.id) {
                _activeResult.value = cur.copy(scanName = cleanName, scannedAt = newDateMillis)
            }
            _message.value = "Scan details updated."
        }
    }

    fun deleteScan(record: ScanRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteScan(record)
            _scans.value = db.getAllScans()
            _message.value = "Scan deleted."
        }
    }

    fun deletePdfReport(report: ManagedPdfReport) {
        viewModelScope.launch(Dispatchers.IO) {
            PdfReportStore.deleteReport(getApplication(), report)
            _pdfReports.value = PdfReportStore.listReports(getApplication())
            _message.value = "Deleted ${report.fileName}"
        }
    }

    fun deleteAllPdfReports() {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            _pdfReports.value.forEach { PdfReportStore.deleteReport(ctx, it) }
            _pdfReports.value = PdfReportStore.listReports(ctx)
            _message.value = "All PDF reports deleted."
        }
    }

    fun resolvePdfUri(report: ManagedPdfReport): Uri? {
        val ctx = getApplication<Application>()
        return report.internalFile?.takeIf { it.exists() }?.let { file ->
            runCatching {
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            }.getOrNull()
        } ?: report.mediaStoreUri
    }

    fun openPdfExternally(report: ManagedPdfReport) {
        val ctx = getApplication<Application>()
        val uri = resolvePdfUri(report) ?: run {
            _message.value = "PDF file is no longer available."
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(Intent.createChooser(intent, "Open PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { _message.value = "No external PDF app found." }
    }

    fun sharePdfReport(report: ManagedPdfReport) {
        val ctx = getApplication<Application>()
        val uri = resolvePdfUri(report) ?: run {
            _message.value = "PDF file is no longer available."
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, report.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(Intent.createChooser(intent, "Share PDF Report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { _message.value = "No app available to share PDF." }
    }

    fun saveAnswerKey(key: AnswerKey) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = db.upsertAnswerKey(key)
            val updated = db.getAllAnswerKeys()
            _answerKeys.value = updated
            if (_selectedKeyId.value == 0L || key.id == 0L) {
                _selectedKeyId.value = id
            }
            _message.value = "Answer key saved."
        }
    }

    fun deleteAnswerKey(key: AnswerKey) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteAnswerKey(key.id)
            val updated = db.getAllAnswerKeys()
            _answerKeys.value = updated
            if (_selectedKeyId.value == key.id) {
                _selectedKeyId.value = updated.firstOrNull()?.id ?: 0L
            }
            _message.value = "Answer key deleted."
        }
    }

    fun exportCsvAndShare(scansToExport: List<ScanRecord>) {
        if (scansToExport.isEmpty()) {
            _message.value = "No scans to export yet."
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val file = withContext(Dispatchers.IO) {
                CsvExporter.exportScansToCsv(ctx, scansToExport)
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "ScanMate Results CSV")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Export ScanMate Results").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(chooser) }
                .onFailure { _message.value = "Saved CSV to ${file.name}, but no share app was found." }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            _scans.value.forEach { db.deleteScan(it) }
            _scans.value = emptyList()
            _message.value = "Scan history cleared."
        }
    }

    fun duplicateAnswerKey(key: AnswerKey) {
        val copy = key.copy(id = 0L, name = "${key.name} (Copy)", updatedAt = System.currentTimeMillis())
        saveAnswerKey(copy)
    }

    fun shareAnswerKeyAsText(key: AnswerKey) {
        val ctx = getApplication<Application>()
        val pairs = (0 until key.questionCount)
            .mapNotNull { i ->
                val opt = key.answers.getOrNull(i).orEmpty()
                if (opt in OmrTemplate.OPTION_LABELS) "${i + 1}:$opt" else null
            }
            .joinToString(", ")
        val body = "${key.name} [${key.examMode.shortName} · ${key.paperType.shortLabel}]\n" +
            (if (key.bookletCode.isNotBlank()) "Set: ${key.bookletCode}\n" else "") +
            "Marking: +${String.format(java.util.Locale.US, "%.2f", key.correctMarks)} / " +
            "${String.format(java.util.Locale.US, "%.2f", key.wrongMarks)} / " +
            "${String.format(java.util.Locale.US, "%.2f", key.blankMarks)}\n\n$pairs"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, key.name)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(Intent.createChooser(intent, "Share Answer Key").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { _message.value = "No app available to share text." }
    }

    fun backupAnswerKeysJson() {
        val keys = _answerKeys.value
        if (keys.isEmpty()) {
            _message.value = "No answer keys to back up."
            return
        }
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val file = withContext(Dispatchers.IO) {
                val arr = org.json.JSONArray()
                keys.forEach { k ->
                    val obj = org.json.JSONObject().apply {
                        put("name", k.name)
                        put("examMode", k.examMode.id)
                        put("paperType", k.paperType.id)
                        put("bookletCode", k.bookletCode)
                        put("questionCount", k.questionCount)
                        put("correctMarks", k.correctMarks)
                        put("wrongMarks", k.wrongMarks)
                        put("blankMarks", k.blankMarks)
                        put("answers", org.json.JSONArray(k.answers))
                    }
                    arr.put(obj)
                }
                val dir = java.io.File(ctx.cacheDir, "exports").apply { mkdirs() }
                val out = java.io.File(dir, "scanmate_answer_keys_backup.json")
                out.writeText(arr.toString(2))
                out
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "ScanMate Answer Keys Backup")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { ctx.startActivity(Intent.createChooser(intent, "Backup Answer Keys JSON").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { _message.value = "Backup created: ${file.name}" }
        }
    }

    companion object {
        /**
         * Merges the year/month/day selected in Material 3 DatePicker (UTC midnight)
         * with the hour/minute/second of an existing local timestamp so IST/other offsets
         * never shift the calendar day backward or forward.
         */
        fun mergePickerDateWithTime(utcPickerMillis: Long, referenceLocalMillis: Long): Long {
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = utcPickerMillis
            }
            val localCal = Calendar.getInstance().apply {
                timeInMillis = referenceLocalMillis
                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            }
            return localCal.timeInMillis
        }

        fun localMillisToUtcPickerMillis(localMillis: Long): Long {
            val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }

        fun parseBulkAnswerKey(input: String): List<Pair<Int, String>> {
            val punctRegex = Regex("(\\d{1,3})\\s*[:.\\-)]\\s*([A-Da-d])\\b")
            val punctMatches = punctRegex.findAll(input).toList()
            if (punctMatches.isNotEmpty()) {
                val map = linkedMapOf<Int, String>()
                punctMatches.forEach { m ->
                    val q = m.groupValues[1].toIntOrNull() ?: return@forEach
                    val opt = m.groupValues[2].uppercase()
                    if (q in 1..OmrTemplate.QUESTION_COUNT) map[q - 1] = opt
                }
                return map.entries.sortedBy { it.key }.map { it.key to it.value }
            }
            val spacePairRegex = Regex("\\b(\\d{1,3})\\s+([A-Da-d])\\b")
            val spaceMatches = spacePairRegex.findAll(input).toList()
            if (spaceMatches.size >= 3) {
                val map = linkedMapOf<Int, String>()
                spaceMatches.forEach { m ->
                    val q = m.groupValues[1].toIntOrNull() ?: return@forEach
                    val opt = m.groupValues[2].uppercase()
                    if (q in 1..OmrTemplate.QUESTION_COUNT) map[q - 1] = opt
                }
                return map.entries.sortedBy { it.key }.map { it.key to it.value }
            }
            // Pure letter stream fallback: skip prose/header lines (e.g. "ANSWER KEY BPSC SET C")
            val filtered = input.lineSequence()
                .map { it.trim() }
                .filter { line ->
                    line.isNotEmpty() &&
                        line.uppercase().count { it in 'E'..'Z' } == 0
                }
                .joinToString("")
            val source = filtered.ifEmpty { input }
            val letters = source.uppercase().filter { it in "ABCD" }
            return letters.take(OmrTemplate.QUESTION_COUNT).mapIndexed { idx, ch ->
                idx to ch.toString()
            }
        }
    }
}

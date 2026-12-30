package com.ias.omrscanner.omr

import android.graphics.Bitmap
import com.ias.omrscanner.data.AppSettings
import com.ias.omrscanner.data.BubbleSensitivity
import com.ias.omrscanner.data.SheetColorMode
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class OmrScanOutput(
    val warpedBitmap: Bitmap,
    val detectedAnswers: List<List<Int>>, // size 160, each list holds indices 0..3
    val bubbleCoords: List<List<BubbleCoord>>, // exact normalized coords used for each Q (0..159 x 0..3)
    val detectedBookletCode: String,
    val detectedRollNumber: String,
    val detectedSubjectCode: String,
    val topBoxVisible: Boolean,
    val isPinkSheet: Boolean,
    val alignmentMode: String, // "AUTO" or "TEMPLATE"
    val confidenceThreshold: Double,
    val dividerHits: Int,
    val autoBlocksFound: Int,
    val physicalRowsPerBlock: Int,
    val quadCornersOnSource: List<Point>,
    val borderDetected: Boolean = true,
    val quadCornersNorm: List<Pair<Float, Float>> = listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)
)

sealed class OmrScanResult {
    data class Success(val output: OmrScanOutput) : OmrScanResult()
    data class Failure(val message: String) : OmrScanResult()
}

/**
 * OpenCV-powered OMR scanner featuring universal Auto-Alignment:
 *
 * 1. Detects either the answer grid rectangle OR the full sheet outer border
 *    (handles sheets where header & answer grid share one box, like © UPSC ENDGAME).
 *    If 4 borders cannot be auto-detected, falls back gracefully to the full image so
 *    the sheet ALWAYS loads into Preview for auto-grid fitting or manual 4-corner drag.
 * 2. On Auto-Align mode, uses vertical dividers + HoughCircles + non-overlapping
 *    4-column block selection + smoothed row-projection fitting to snap directly
 *    onto the ACTUAL printed bubbles on the sheet (supports 80/100/150/160Q layouts).
 * 3. Uses Red-channel isolation on pink/magenta sheets (erasing printed circles & letters)
 *    and illumination-normalized grayscale on B&W photocopies.
 * 4. Falls back gracefully to the calibrated OmrTemplate if Auto-Align is disabled or
 *    cannot locate enough circle columns.
 */
object OmrEngine {
    @Volatile
    private var openCvReady: Boolean = false

    fun ensureOpenCvLoaded(): Boolean {
        if (openCvReady) return true
        return synchronized(this) {
            if (!openCvReady) {
                openCvReady = try {
                    OpenCVLoader.initLocal()
                } catch (_: Throwable) {
                    false
                }
            }
            openCvReady
        }
    }

    fun detectGridPresence(bitmap: Bitmap): Boolean {
        if (!ensureOpenCvLoaded()) return false
        val rgba = Mat()
        val bgr = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            return findSheetQuad(bgr, fastMode = true) != null
        } finally {
            rgba.release()
            bgr.release()
        }
    }

    fun scanSheet(
        sourceBitmap: Bitmap,
        settings: AppSettings = AppSettings(),
        expectedQuestionCount: Int = OmrTemplate.QUESTION_COUNT
    ): OmrScanResult {
        if (!ensureOpenCvLoaded()) {
            return OmrScanResult.Failure("OpenCV native library failed to initialize.")
        }

        val rgba = Mat()
        val bgr = Mat()
        try {
            Utils.bitmapToMat(sourceBitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)

            val quadMatch = findSheetQuad(bgr, fastMode = false)
            val borderDetected = quadMatch != null
            val srcCorners = if (quadMatch != null) {
                quadMatch.corners
            } else {
                // Graceful fallback: load the full image so the user can adjust corners or grid manually!
                val maxX = (bgr.cols() - 1).coerceAtLeast(1).toDouble()
                val maxY = (bgr.rows() - 1).coerceAtLeast(1).toDouble()
                arrayOf(
                    Point(0.0, 0.0),
                    Point(maxX, 0.0),
                    Point(maxX, maxY),
                    Point(0.0, maxY)
                )
            }
            return warpAndScore(
                bgr = bgr,
                srcCorners = srcCorners,
                borderDetected = borderDetected,
                dividerHits = quadMatch?.dividerHits ?: 0,
                settings = settings,
                expectedQuestionCount = expectedQuestionCount,
                allowAutoFlip = borderDetected
            )
        } catch (e: Exception) {
            return OmrScanResult.Failure("Scan failed: ${e.message ?: "unexpected image error"}")
        } finally {
            rgba.release()
            bgr.release()
        }
    }

    /**
     * Re-warps the original source image using 4 user-placed normalized corners
     * (order: TL, TR, BR, BL in 0..1) and re-runs auto-alignment & bubble detection.
     */
    fun scanWithManualCorners(
        sourceBitmap: Bitmap,
        cornersNorm: List<Pair<Float, Float>>,
        settings: AppSettings = AppSettings(),
        expectedQuestionCount: Int = OmrTemplate.QUESTION_COUNT
    ): OmrScanResult {
        if (!ensureOpenCvLoaded()) {
            return OmrScanResult.Failure("OpenCV native library failed to initialize.")
        }
        if (cornersNorm.size != 4) {
            return OmrScanResult.Failure("Please place exactly 4 corner points.")
        }
        val rgba = Mat()
        val bgr = Mat()
        try {
            Utils.bitmapToMat(sourceBitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            val w = (bgr.cols() - 1).coerceAtLeast(1).toDouble()
            val h = (bgr.rows() - 1).coerceAtLeast(1).toDouble()
            val rawPts = Array(4) { i ->
                Point(
                    cornersNorm[i].first.coerceIn(0f, 1f) * w,
                    cornersNorm[i].second.coerceIn(0f, 1f) * h
                )
            }
            val ordered = orderCorners(rawPts)
            return warpAndScore(
                bgr = bgr,
                srcCorners = ordered,
                borderDetected = true,
                dividerHits = 0,
                settings = settings,
                expectedQuestionCount = expectedQuestionCount,
                allowAutoFlip = false
            )
        } catch (e: Exception) {
            return OmrScanResult.Failure("Manual warp failed: ${e.message ?: "unexpected image error"}")
        } finally {
            rgba.release()
            bgr.release()
        }
    }

    private fun warpAndScore(
        bgr: Mat,
        srcCorners: Array<Point>,
        borderDetected: Boolean,
        dividerHits: Int,
        settings: AppSettings,
        expectedQuestionCount: Int,
        allowAutoFlip: Boolean
    ): OmrScanResult {
        val imgW = bgr.cols().coerceAtLeast(1).toFloat()
        val imgH = bgr.rows().coerceAtLeast(1).toFloat()
        val normCorners = srcCorners.map { p ->
            (p.x.toFloat() / imgW).coerceIn(0f, 1f) to (p.y.toFloat() / imgH).coerceIn(0f, 1f)
        }

        val wAvg = (dist(srcCorners[0], srcCorners[1]) + dist(srcCorners[3], srcCorners[2])) / 2.0
        val hAvg = (dist(srcCorners[0], srcCorners[3]) + dist(srcCorners[1], srcCorners[2])) / 2.0
        // Preserve the true warped aspect ratio so whole-page or full-image fallbacks are NOT squished!
        val ww = OmrTemplate.WARP_WIDTH
        val wh = (ww * (hAvg / max(1.0, wAvg))).roundToInt()
            .coerceIn((ww * 0.6).toInt(), (ww * 2.0).toInt())

        val srcMat = MatOfPoint2f(*srcCorners)
        val dstMat = MatOfPoint2f(
            Point(0.0, 0.0),
            Point((ww - 1).toDouble(), 0.0),
            Point((ww - 1).toDouble(), (wh - 1).toDouble()),
            Point(0.0, (wh - 1).toDouble())
        )
        val homography = Imgproc.getPerspectiveTransform(srcMat, dstMat)
        var warped = Mat()
        try {
            Imgproc.warpPerspective(bgr, warped, homography, Size(ww.toDouble(), wh.toDouble()))

            val rotated180 = allowAutoFlip && isUpsideDown(warped)
            if (rotated180) {
                val flipped = Mat()
                Core.rotate(warped, flipped, Core.ROTATE_180)
                warped.release()
                warped = flipped
            }

            val channels = ArrayList<Mat>(3)
            Core.split(warped, channels)
            val green = channels[1]
            val red = channels[2]

            val isPink = when (settings.sheetColorMode) {
                SheetColorMode.AUTO -> detectPinkSheet(red, green)
                SheetColorMode.PINK -> true
                SheetColorMode.BW -> false
            }

            val alignChannel = Mat()
            val darkMap = Mat()
            val gray = Mat()
            try {
                Imgproc.cvtColor(warped, gray, Imgproc.COLOR_BGR2GRAY)
                // Use Green channel for finding printed pink rings; Red channel for scoring fills!
                if (isPink) {
                    green.copyTo(alignChannel)
                    normalizeIlluminationToDarkness(red, darkMap)
                } else {
                    gray.copyTo(alignChannel)
                    normalizeIlluminationToDarkness(gray, darkMap)
                }

                // --- AUTO-ALIGNMENT vs TEMPLATE FALLBACK ---
                val autoAligned = if (settings.autoAlignEnabled) {
                    autoAlignBubbleGrid(
                        alignGray = alignChannel,
                        expectedQuestionCount = expectedQuestionCount.coerceIn(10, OmrTemplate.QUESTION_COUNT),
                        optionsPerQuestion = OmrTemplate.OPTIONS_PER_QUESTION
                    )
                } else {
                    null
                }

                val usedAutoAlign = autoAligned != null && autoAligned.blocksFound > 0
                val alignmentMode = if (usedAutoAlign) "AUTO" else "TEMPLATE"

                val bubbleCoords: List<List<BubbleCoord>> = if (usedAutoAlign) {
                    autoAligned!!.coords
                } else {
                    buildTemplateCoords()
                }

                val rScale = if (isPink) 0.68f else 0.60f
                val validQ = if (usedAutoAlign) {
                    autoAligned!!.validQuestionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
                } else {
                    OmrTemplate.QUESTION_COUNT
                }
                val allScores = Array(OmrTemplate.QUESTION_COUNT) { DoubleArray(OmrTemplate.OPTIONS_PER_QUESTION) }

                for (q in 0 until validQ) {
                    val rowCoords = bubbleCoords.getOrNull(q) ?: emptyList()
                    for (opt in 0 until OmrTemplate.OPTIONS_PER_QUESTION) {
                        val coord = rowCoords.getOrNull(opt) ?: continue
                        allScores[q][opt] = scoreSingleBubble(darkMap, coord.u, coord.v, coord.rU, rScale)
                    }
                }

                // Robust bimodal (p35 + p97 + 1D Otsu) + row-contrast classification across ALL mapped physical Qs
                val (detectedAnswers, threshold) = classifyBubbleScores(
                    allScores = allScores,
                    validQuestionCount = validQ,
                    isPink = isPink,
                    sensitivity = settings.sensitivity
                )

                // Booklet code: use auto-detected left-sidebar row if available, else template
                val bookletCoords = autoAligned?.bookletCoords ?: OmrTemplate.SIDEBAR_BOOKLET_CODE
                val sidebarHits = mutableListOf<String>()
                for ((label, coord) in bookletCoords) {
                    val sc = scoreSingleBubble(darkMap, coord.u, coord.v, coord.rU, rScale)
                    if (sc >= threshold) sidebarHits.add(label)
                }
                val bookletCode = if (sidebarHits.size == 1) sidebarHits[0] else ""

                // Read top-box Roll Number & Subject Code when using standard bottom-grid template warp
                var rollNumber = ""
                var subjectCode = ""
                val topVisible = borderDetected && !rotated180 &&
                    !usedAutoAlign &&
                    isTopBoxInsideImage(homography, ww, wh, bgr.cols(), bgr.rows())
                if (topVisible) {
                    val topFields = readTopBoxFields(bgr, homography, ww, wh, isPink, rScale, threshold)
                    rollNumber = topFields.first
                    subjectCode = topFields.second
                }

                val outRgba = Mat()
                val warpedBitmap = Bitmap.createBitmap(ww, wh, Bitmap.Config.ARGB_8888)
                try {
                    Imgproc.cvtColor(warped, outRgba, Imgproc.COLOR_BGR2RGBA)
                    Utils.matToBitmap(outRgba, warpedBitmap)
                } finally {
                    outRgba.release()
                }

                return OmrScanResult.Success(
                    OmrScanOutput(
                        warpedBitmap = warpedBitmap,
                        detectedAnswers = detectedAnswers,
                        bubbleCoords = bubbleCoords,
                        detectedBookletCode = bookletCode,
                        detectedRollNumber = rollNumber,
                        detectedSubjectCode = subjectCode,
                        topBoxVisible = topVisible,
                        isPinkSheet = isPink,
                        alignmentMode = alignmentMode,
                        confidenceThreshold = threshold,
                        dividerHits = dividerHits,
                        autoBlocksFound = autoAligned?.blocksFound ?: 0,
                        physicalRowsPerBlock = autoAligned?.rowsPerBlock ?: 40,
                        quadCornersOnSource = srcCorners.toList(),
                        borderDetected = borderDetected,
                        quadCornersNorm = normCorners
                    )
                )
            } finally {
                channels.forEach { it.release() }
                alignChannel.release()
                darkMap.release()
                gray.release()
            }
        } finally {
            srcMat.release()
            dstMat.release()
            homography.release()
            warped.release()
        }
    }

    /**
     * Shared bimodal bubble classifier designed to avoid false positives on blank rows
     * AND avoid missing marks on lightly attempted sheets (even 10-15% attempted):
     * - Uses p35 as empty baseline (always unfilled even at 100% attempt rate, since 75% of bubbles are empty)
     * - Uses p97 as filled peak (captures marks even when only ~12% of questions are attempted)
     * - Blends with a 1D Otsu valley threshold when the sheet has real filled/empty separation
     * - Applies a per-row contrast check so uniform shadow noise never fills an entire row,
     *   while preserving true multi-marked bubbles.
     */
    internal fun classifyBubbleScores(
        allScores: Array<DoubleArray>,
        validQuestionCount: Int,
        isPink: Boolean,
        sensitivity: BubbleSensitivity
    ): Pair<List<List<Int>>, Double> {
        val validQ = validQuestionCount.coerceIn(0, OmrTemplate.QUESTION_COUNT)
        val scoreList = ArrayList<Double>(validQ * OmrTemplate.OPTIONS_PER_QUESTION)
        for (q in 0 until validQ) {
            for (opt in 0 until OmrTemplate.OPTIONS_PER_QUESTION) {
                scoreList.add(allScores[q][opt])
            }
        }
        if (scoreList.isEmpty()) {
            return List(OmrTemplate.QUESTION_COUNT) { emptyList<Int>() } to 60.0
        }

        val sorted = scoreList.toDoubleArray().apply { sort() }
        val p35 = percentile(sorted, 0.35)
        val p97 = percentile(sorted, 0.97)
        val baseFloor = (if (isPink) 24.0 else 28.0) + sensitivity.floorOffset
        val spread = p97 - p35

        val threshold = if (spread > 20.0) {
            val pctThresh = p35 + max(baseFloor, sensitivity.spreadFactor * spread)
            val otsu = otsuThreshold(sorted).coerceIn(p35 + baseFloor, p97 - 8.0)
            // Keep threshold anchored cleanly between empty baseline and filled peak
            val blended = 0.55 * pctThresh + 0.45 * otsu
            max(p35 + baseFloor, blended)
        } else {
            // Nearly blank sheet: require solidly dark marks above empty baseline
            p35 + max(baseFloor + 16.0, 44.0)
        }

        val rowMinContrast = max(10.0, baseFloor * 0.45)
        val detected = List(OmrTemplate.QUESTION_COUNT) { q ->
            if (q >= validQ) {
                emptyList()
            } else {
                val row = allScores[q]
                val rowMin = row.minOrNull() ?: 0.0
                (0 until OmrTemplate.OPTIONS_PER_QUESTION).filter { opt ->
                    val sc = row[opt]
                    val strongAbsolute = sc >= threshold + 22.0
                    sc >= threshold && (strongAbsolute || (sc - rowMin) >= rowMinContrast)
                }
            }
        }
        return detected to threshold
    }

    private fun otsuThreshold(sorted: DoubleArray): Double {
        if (sorted.isEmpty()) return 60.0
        val hist = IntArray(256)
        var totalSum = 0.0
        for (v in sorted) {
            val b = v.roundToInt().coerceIn(0, 255)
            hist[b]++
            totalSum += b
        }
        val n = sorted.size.toDouble()
        var sumB = 0.0
        var wB = 0.0
        var maxVar = -1.0
        var bestT = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0.0) continue
            val wF = n - wB
            if (wF == 0.0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (totalSum - sumB) / wF
            val diff = mB - mF
            val between = wB * wF * diff * diff
            if (between > maxVar) {
                maxVar = between
                bestT = t
            }
        }
        return bestT.toDouble()
    }

    /**
     * Fast re-scoring of an already-warped sheet with manually nudged/scaled bubble coordinates
     * and sensitivity right inside the Pre-Grade Preview screen without retaking the photo.
     */
    fun rescoreWarpedSheet(
        warpedBitmap: Bitmap,
        bubbleCoords: List<List<BubbleCoord>>,
        isPink: Boolean,
        sensitivity: BubbleSensitivity,
        activeQuestionCount: Int
    ): List<List<Int>> {
        if (!ensureOpenCvLoaded()) return List(OmrTemplate.QUESTION_COUNT) { emptyList() }
        val rgba = Mat()
        val bgr = Mat()
        val channels = ArrayList<Mat>(3)
        val gray = Mat()
        val darkMap = Mat()
        try {
            Utils.bitmapToMat(warpedBitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            if (isPink) {
                Core.split(bgr, channels)
                normalizeIlluminationToDarkness(channels[2], darkMap)
            } else {
                Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
                normalizeIlluminationToDarkness(gray, darkMap)
            }
            val rScale = if (isPink) 0.68f else 0.60f
            val validQ = activeQuestionCount.coerceIn(1, OmrTemplate.QUESTION_COUNT)
            val allScores = Array(OmrTemplate.QUESTION_COUNT) { DoubleArray(OmrTemplate.OPTIONS_PER_QUESTION) }
            for (q in 0 until validQ) {
                val row = bubbleCoords.getOrNull(q) ?: emptyList()
                for (opt in 0 until OmrTemplate.OPTIONS_PER_QUESTION) {
                    val coord = row.getOrNull(opt) ?: continue
                    allScores[q][opt] = scoreSingleBubble(darkMap, coord.u, coord.v, coord.rU, rScale)
                }
            }
            return classifyBubbleScores(allScores, validQ, isPink, sensitivity).first
        } finally {
            rgba.release()
            bgr.release()
            channels.forEach { it.release() }
            gray.release()
            darkMap.release()
        }
    }

    fun buildTemplateCoords(): List<List<BubbleCoord>> =
        List(OmrTemplate.QUESTION_COUNT) { q ->
            List(OmrTemplate.OPTIONS_PER_QUESTION) { opt ->
                OmrTemplate.answerBubble(q, opt)
            }
        }

    private data class AutoAlignResult(
        val coords: List<List<BubbleCoord>>,
        val bookletCoords: List<Pair<String, BubbleCoord>>?,
        val blocksFound: Int,
        val rowsPerBlock: Int,
        val validQuestionCount: Int
    )

    private data class CirclePt(val x: Float, val y: Float, val r: Float)

    /**
     * Universal Auto-Alignment: locates the actual printed bubble circles right inside the
     * warped image, clusters them into 4-option question blocks (skipping headers, sidebars,
     * and question-number columns), and fits each block's rows via combined circle-density
     * + horizontal ink projection.
     */
    private fun autoAlignBubbleGrid(
        alignGray: Mat,
        expectedQuestionCount: Int,
        optionsPerQuestion: Int
    ): AutoAlignResult? {
        val h = alignGray.rows()
        val w = alignGray.cols()
        if (w < 300 || h < 300) return null

        val blur = Mat()
        val adapt = Mat()
        val vKern = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(1.0, (h * 0.38).roundToInt().toDouble()))
        val vLines = Mat()
        val roiBlur = Mat()
        val circlesMat = Mat()

        try {
            Imgproc.GaussianBlur(alignGray, blur, Size(3.0, 3.0), 0.0)
            Imgproc.adaptiveThreshold(
                blur, adapt, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, 25, 10.0
            )
            // Step 1: Detect vertical dividers to crop Y strictly to the answer grid band
            Imgproc.morphologyEx(adapt, vLines, Imgproc.MORPH_OPEN, vKern)
            val divXs = mutableListOf<Int>()
            var inRun = false
            var runStart = 0
            for (x in 0 until w) {
                var on = 0
                for (y in 0 until h) {
                    if (vLines.get(y, x)[0] > 0.0) on++
                }
                val isLine = on > h * 0.28
                if (isLine && !inRun) {
                    inRun = true
                    runStart = x
                } else if (!isLine && inRun) {
                    inRun = false
                    divXs.add((runStart + x - 1) / 2)
                }
            }
            if (inRun) divXs.add((runStart + w - 1) / 2)

            var gy1 = 0
            var gy2 = h
            if (divXs.size >= 2) {
                val needed = max(2, divXs.size / 2)
                var firstRow = -1
                var lastRow = -1
                for (y in 0 until h) {
                    var cnt = 0
                    for (dx in divXs) {
                        if (vLines.get(y, dx)[0] > 0.0) cnt++
                    }
                    if (cnt >= needed) {
                        if (firstRow == -1) firstRow = y
                        lastRow = y
                    }
                }
                if (firstRow >= 0 && lastRow - firstRow > h * 0.35) {
                    gy1 = firstRow
                    gy2 = lastRow + 1
                }
            }

            val roi = alignGray.submat(gy1, gy2, 0, w)
            val roiH = roi.rows()
            try {
                Imgproc.GaussianBlur(roi, roiBlur, Size(3.0, 3.0), 0.0)
                val minDist = max(14.0, w * 0.017)
                val minR = max(6, (w * 0.006).roundToInt())
                val maxR = max(14, (w * 0.0155).roundToInt())
                Imgproc.HoughCircles(
                    roiBlur, circlesMat, Imgproc.HOUGH_GRADIENT,
                    1.2, minDist, 80.0, 16.0, minR, maxR
                )
            } finally {
                roi.release()
            }

            if (circlesMat.cols() < 40) return null

            val rawPts = ArrayList<CirclePt>(circlesMat.cols())
            for (i in 0 until circlesMat.cols()) {
                val v = circlesMat.get(0, i) ?: continue
                rawPts.add(CirclePt(v[0].toFloat(), v[1].toFloat(), v[2].toFloat()))
            }

            val radii = rawPts.map { it.r }.sorted()
            val medR = radii[radii.size / 2]
            val filteredPts = rawPts.filter { it.r in (0.72f * medR)..(1.28f * medR) }
                .sortedBy { it.x }

            // Cluster into vertical columns
            val colTol = max(12f, medR * 1.5f)
            val xCols = mutableListOf<MutableList<CirclePt>>()
            for (p in filteredPts) {
                val last = xCols.lastOrNull()
                if (last == null || p.x - last.map { it.x }.average().toFloat() > colTol) {
                    xCols.add(mutableListOf(p))
                } else {
                    last.add(p)
                }
            }

            val denseCols = xCols
                .filter { it.size >= 11 }
                .sortedBy { it.map { p -> p.x }.average() }

            if (denseCols.size < optionsPerQuestion) return null

            val colXs = denseCols.map { col -> col.map { it.x }.average().toFloat() }
            val chosenBlocks = selectBestOptionBlocks(colXs, denseCols, optionsPerQuestion)
            if (chosenBlocks.isEmpty()) return null

            val blockCount = chosenBlocks.size

            // Build per-block combo profiles (circle centers + horizontal ink) and measure TRUE
            // physical row spacing dy via harmonic-safe 1D autocorrelation — completely
            // independent of the selected Exam Mode (so 160Q sheets align even in 100Q GS1 mode!).
            val blockCombos = ArrayList<FloatArray>(blockCount)
            val blockDys = ArrayList<Float>(blockCount)
            val minLag = max(12, (medR * 1.45f).roundToInt())
            val maxLag = max(32, (medR * 4.2f).roundToInt())

            for ((subXs, blkCols) in chosenBlocks) {
                val xMin = max(0, (subXs.first() - medR).roundToInt())
                val xMax = min(w, (subXs.last() + medR).roundToInt())
                val hProf = FloatArray(roiH)
                val stripW = max(1, xMax - xMin)
                for (y in 0 until roiH) {
                    var on = 0
                    for (x in xMin until xMax) {
                        if (adapt.get(gy1 + y, x)[0] > 0.0) on++
                    }
                    hProf[y] = on.toFloat() / stripW
                }
                val hSmooth = smooth1D(hProf, radius = 2)

                val cProf = FloatArray(roiH)
                for (col in blkCols) {
                    for (pt in col) {
                        val iy = pt.y.roundToInt()
                        if (iy in 0 until roiH) cProf[iy] += 1f
                    }
                }
                val cSmooth = smooth1D(cProf, radius = 3)
                val cMax = max(1e-4f, cSmooth.maxOrNull() ?: 1f)
                val hMax = max(1e-4f, hSmooth.maxOrNull() ?: 1f)
                val combo = FloatArray(roiH) { y ->
                    0.65f * (cSmooth[y] / cMax) + 0.35f * (hSmooth[y] / hMax)
                }
                blockCombos.add(combo)
                blockDys.add(autocorrFundamentalPeriod(combo, minLag, maxLag))
            }

            val sortedDys = blockDys.sorted()
            val dyGlobal = sortedDys[sortedDys.size / 2].coerceAtLeast(10f)
            val rawRows = (roiH / dyGlobal).roundToInt().coerceIn(10, 55)
            // Snap cleanly to standard physical block row sizes when within ±1 row
            var rowsPerBlock = rawRows
            for (std in intArrayOf(20, 25, 38, 40, 50)) {
                if (abs(std - rawRows) <= 1) {
                    rowsPerBlock = std
                    break
                }
            }

            val allCoords = MutableList<List<BubbleCoord>>(OmrTemplate.QUESTION_COUNT) { emptyList() }

            var qWriteIdx = 0
            for (bi in chosenBlocks.indices) {
                val (subXs, blkCols) = chosenBlocks[bi]
                val combo = blockCombos[bi]

                // Search exact (y0, dy) around dyGlobal independently per block (handles shifted Col 4!)
                var bestSc = -1f
                var bestY0 = dyGlobal * 0.5f
                var bestDy = dyGlobal

                val dySteps = 16
                val y0Steps = 34
                for (di in 0..dySteps) {
                    val dyC = dyGlobal * (0.96f + 0.08f * di / dySteps)
                    val y0Min = max(2f, dyC * 0.15f)
                    val y0Max = max(dyC * 0.8f, roiH - (rowsPerBlock - 1) * dyC - 2f)
                    if (y0Max <= y0Min) continue
                    for (yi in 0..y0Steps) {
                        val y0C = y0Min + (y0Max - y0Min) * yi / y0Steps
                        val yLast = y0C + (rowsPerBlock - 1) * dyC
                        if (yLast >= roiH - 1f) continue
                        var sum = 0f
                        for (r in 0 until rowsPerBlock) {
                            val iy = (y0C + r * dyC).roundToInt().coerceIn(0, roiH - 1)
                            sum += combo[iy]
                        }
                        val avg = sum / rowsPerBlock
                        if (avg > bestSc) {
                            bestSc = avg
                            bestY0 = y0C
                            bestDy = dyC
                        }
                    }
                }

                // Fit optional small linear x-drift per option column
                val colFits = blkCols.mapIndexed { oi, colPts ->
                    val rows = colPts.map { ((it.y - bestY0) / max(1f, bestDy)).roundToInt().toDouble() }
                    val xs = colPts.map { it.x.toDouble() }
                    val (slope, intercept) = linearFit(rows, xs)
                    if (colPts.size >= 5 && abs(slope) < 0.6) slope.toFloat() to intercept.toFloat()
                    else 0f to subXs[oi]
                }

                val rU = medR / w.toFloat()
                for (ri in 0 until rowsPerBlock) {
                    if (qWriteIdx >= OmrTemplate.QUESTION_COUNT) break
                    val baseY = bestY0 + ri * bestDy
                    var snappedY = baseY
                    val searchR = max(1, (bestDy * 0.16f).roundToInt())
                    var bestLocal = -1f
                    val yCenter = baseY.roundToInt()
                    for (yy in max(0, yCenter - searchR)..min(roiH - 1, yCenter + searchR)) {
                        if (combo[yy] > bestLocal) {
                            bestLocal = combo[yy]
                            snappedY = yy.toFloat()
                        }
                    }
                    val finalY = gy1 + (0.70f * baseY + 0.30f * snappedY)
                    val v = (finalY / h.toFloat()).coerceIn(0.01f, 0.99f)
                    val opts = List(optionsPerQuestion) { oi ->
                        val (xm, xb) = colFits[oi]
                        val cx = (xm * ri + xb).coerceIn(medR, w - medR)
                        BubbleCoord((cx / w.toFloat()).coerceIn(0.01f, 0.99f), v, rU)
                    }
                    allCoords[qWriteIdx] = opts
                    qWriteIdx++
                }
            }

            val firstBlockX = chosenBlocks.first().first.first()
            val bookletCoords = findSidebarBookletCode(rawPts, firstBlockX - medR * 2.5f, gy1, w, h, medR)

            return AutoAlignResult(
                coords = allCoords,
                bookletCoords = bookletCoords,
                blocksFound = blockCount,
                rowsPerBlock = rowsPerBlock,
                validQuestionCount = qWriteIdx
            )
        } finally {
            blur.release()
            adapt.release()
            vKern.release()
            vLines.release()
            roiBlur.release()
            circlesMat.release()
        }
    }

    private fun autocorrVal(centered: FloatArray, lag: Int): Float {
        val n = centered.size
        if (lag <= 0 || lag >= n - 5) return -1e9f
        var sum = 0f
        val count = n - lag
        for (i in 0 until count) {
            sum += centered[i] * centered[i + lag]
        }
        return sum / max(1, count)
    }

    private fun autocorrFundamentalPeriod(prof: FloatArray, minLag: Int, maxLag: Int): Float {
        val mean = prof.average().toFloat()
        val centered = FloatArray(prof.size) { prof[it] - mean }
        val limit = min(maxLag, centered.size / 2)
        var bestLag = minLag
        var bestVal = -1e9f
        for (lag in minLag..limit) {
            val v = autocorrVal(centered, lag)
            if (v > bestVal) {
                bestVal = v
                bestLag = lag
            }
        }
        // Harmonic check: if half-period or third-period is strong, prefer the fundamental spacing!
        for (div in intArrayOf(2, 3)) {
            val subLag = (bestLag.toFloat() / div).roundToInt()
            if (subLag >= minLag) {
                var candL = subLag
                var candV = -1e9f
                for (l in max(minLag, subLag - 2)..min(limit, subLag + 2)) {
                    val v = autocorrVal(centered, l)
                    if (v > candV) {
                        candV = v
                        candL = l
                    }
                }
                if (candV > bestVal * 0.48f) {
                    bestLag = candL
                    bestVal = candV
                }
            }
        }
        // Sub-pixel parabolic peak refinement
        val v0 = autocorrVal(centered, bestLag - 1)
        val v1 = bestVal
        val v2 = autocorrVal(centered, bestLag + 1)
        val denom = v0 - 2f * v1 + v2
        return if (abs(denom) > 1e-6f) {
            bestLag + (0.5f * (v0 - v2) / denom).coerceIn(-0.5f, 0.5f)
        } else {
            bestLag.toFloat()
        }
    }

    private fun selectBestOptionBlocks(
        colXs: List<Float>,
        colLists: List<MutableList<CirclePt>>,
        optCount: Int
    ): List<Pair<List<Float>, List<MutableList<CirclePt>>>> {
        val n = colXs.size
        if (n < optCount) return emptyList()
        val diffs = DoubleArray(n - 1) { (colXs[it + 1] - colXs[it]).toDouble() }.sortedArray()
        val optDx = percentile(diffs, 0.40).toFloat().coerceAtLeast(10f)

        data class Window(val startIdx: Int, val score: Float, val subXs: List<Float>, val subCols: List<MutableList<CirclePt>>)
        val windows = mutableListOf<Window>()

        for (i in 0..(n - optCount)) {
            val subXs = colXs.subList(i, i + optCount)
            val d = FloatArray(optCount - 1) { subXs[it + 1] - subXs[it] }
            if (d.all { it in (optDx * 0.70f)..(optDx * 1.35f) }) {
                val meanD = d.average().toFloat()
                val variance = d.map { (it - meanD) * (it - meanD) }.average().toFloat()
                val spread = sqrt(variance)
                val dxErr = d.map { abs(it - optDx) }.average().toFloat()
                val countBonus = (i until (i + optCount)).sumOf { colLists[it].size }.toFloat()
                val score = countBonus - (spread * 12f + dxErr * 6f)
                windows.add(Window(i, score, subXs.toList(), colLists.subList(i, i + optCount).toList()))
            }
        }

        windows.sortByDescending { it.score }
        val chosen = mutableListOf<Window>()
        val used = mutableSetOf<Int>()
        for (win in windows) {
            if ((win.startIdx until (win.startIdx + optCount)).any { it in used }) continue
            chosen.add(win)
            for (k in win.startIdx until (win.startIdx + optCount)) used.add(k)
        }
        chosen.sortBy { it.subXs.first() }
        return chosen.map { it.subXs to it.subCols }
    }

    private fun findSidebarBookletCode(
        pts: List<CirclePt>,
        maxX: Float,
        gy1: Int,
        w: Int,
        h: Int,
        medR: Float
    ): List<Pair<String, BubbleCoord>>? {
        val leftPts = pts.filter { it.x < maxX && it.y > h * 0.25f }.sortedBy { it.y }
        val rows = mutableListOf<MutableList<CirclePt>>()
        for (p in leftPts) {
            val last = rows.lastOrNull()
            if (last == null || p.y - last.map { it.y }.average().toFloat() > medR * 1.2f) {
                rows.add(mutableListOf(p))
            } else {
                last.add(p)
            }
        }
        // Booklet series row sits lower down (avoid the EXAMPLE row near top)
        val candidate = rows.filter { it.size == 4 }.maxByOrNull { row -> row.map { it.y }.average() }
            ?: return null
        val sorted = candidate.sortedBy { it.x }
        return OmrTemplate.OPTION_LABELS.zip(sorted).map { (label, pt) ->
            label to BubbleCoord(
                u = (pt.x / w.toFloat()).coerceIn(0.01f, 0.99f),
                v = ((gy1 + pt.y) / h.toFloat()).coerceIn(0.01f, 0.99f),
                rU = medR / w.toFloat()
            )
        }
    }

    private fun smooth1D(arr: FloatArray, radius: Int): FloatArray {
        val out = FloatArray(arr.size)
        for (i in arr.indices) {
            var sum = 0f
            var cnt = 0
            for (k in max(0, i - radius)..min(arr.size - 1, i + radius)) {
                sum += arr[k]
                cnt++
            }
            out[i] = if (cnt > 0) sum / cnt else 0f
        }
        return out
    }

    private fun linearFit(xs: List<Double>, ys: List<Double>): Pair<Double, Double> {
        val n = xs.size
        if (n < 2) return 0.0 to (ys.firstOrNull() ?: 0.0)
        val mx = xs.average()
        val my = ys.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - mx
            num += dx * (ys[i] - my)
            den += dx * dx
        }
        val slope = if (abs(den) > 1e-6) num / den else 0.0
        return slope to (my - slope * mx)
    }

    private data class QuadMatch(
        val corners: Array<Point>,
        val score: Double,
        val dividerHits: Int
    )

    private fun findSheetQuad(bgr: Mat, fastMode: Boolean): QuadMatch? {
        val maxDim = if (fastMode) 640.0 else 1000.0
        val scale = min(1.0, maxDim / max(bgr.rows(), bgr.cols()).toDouble())
        val small = Mat()
        val channels = ArrayList<Mat>(3)
        val blurredG = Mat()
        val adapt = Mat()
        val rFloat = Mat()
        val gFloat = Mat()
        val diff = Mat()
        val denom = Mat()
        val ratio = Mat()
        val m1 = Mat()
        val m2 = Mat()
        val mag = Mat()
        val closeKernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))

        try {
            Imgproc.resize(
                bgr,
                small,
                Size((bgr.cols() * scale).roundToInt().toDouble(), (bgr.rows() * scale).roundToInt().toDouble())
            )
            Core.split(small, channels)
            val green = channels[1]
            val red = channels[2]

            Imgproc.GaussianBlur(green, blurredG, Size(3.0, 3.0), 0.0)
            Imgproc.adaptiveThreshold(
                blurredG, adapt, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, 25, 8.0
            )

            red.convertTo(rFloat, CvType.CV_32F)
            green.convertTo(gFloat, CvType.CV_32F)
            Core.subtract(rFloat, gFloat, diff)
            Core.max(rFloat, Scalar(1.0), denom)
            Core.divide(diff, denom, ratio)
            Core.compare(ratio, Scalar(0.14), m1, Core.CMP_GT)
            Core.compare(diff, Scalar(18.0), m2, Core.CMP_GT)
            Core.bitwise_and(m1, m2, mag)

            val imgArea = small.rows().toDouble() * small.cols().toDouble()
            val minArea = imgArea * 0.08
            val maxArea = imgArea * 0.96
            val targetAr = OmrTemplate.ASPECT_RATIO.toDouble()
            val minDividerHits = if (fastMode) 4 else 5

            val strictCandidates = mutableListOf<QuadMatch>()
            val fallbackPaperCandidates = mutableListOf<QuadMatch>()
            val masks = listOf(mag, adapt)

            for (rawMask in masks) {
                val closed = Mat()
                val hierarchy = Mat()
                val contours = mutableListOf<MatOfPoint>()
                try {
                    Imgproc.morphologyEx(rawMask, closed, Imgproc.MORPH_CLOSE, closeKernel)
                    Imgproc.findContours(
                        closed, contours, hierarchy,
                        Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE
                    )
                    for (c in contours) {
                        val area = Imgproc.contourArea(c)
                        if (area < minArea || area > maxArea) continue
                        val c2f = MatOfPoint2f(*c.toArray())
                        val approx2f = MatOfPoint2f()
                        val approxPts = MatOfPoint()
                        try {
                            val peri = Imgproc.arcLength(c2f, true)
                            Imgproc.approxPolyDP(c2f, approx2f, 0.025 * peri, true)
                            val pts = approx2f.toArray()
                            if (pts.size != 4) continue
                            approxPts.fromArray(*pts)
                            if (!Imgproc.isContourConvex(approxPts)) continue

                            val ordered = orderCorners(pts)
                            val wAvg = (dist(ordered[0], ordered[1]) + dist(ordered[3], ordered[2])) / 2.0
                            val hAvg = (dist(ordered[0], ordered[3]) + dist(ordered[1], ordered[2])) / 2.0
                            if (hAvg < 40.0 || wAvg < 40.0) continue

                            val ar = wAvg / hAvg
                            if (ar !in 0.58..1.20) continue

                            val duplicate = (strictCandidates + fallbackPaperCandidates).any { existing ->
                                (0..3).sumOf { i ->
                                    abs(existing.corners[i].x - ordered[i].x) + abs(existing.corners[i].y - ordered[i].y)
                                } / 8.0 < 10.0
                            }
                            if (duplicate) continue

                            val (hits, divScore) = dividerMatchScore(closed, ordered)
                            val arPen = exp(-((ar - targetAr) / 0.16).let { it * it })
                            if (hits >= minDividerHits) {
                                val totalScore = (hits / 8.0) * 2.0 + divScore + arPen * 0.5
                                strictCandidates.add(QuadMatch(ordered, totalScore, hits))
                            } else if (ar in 0.60..1.05 && area > imgArea * 0.25) {
                                // Keep large full-sheet quads as fallback for Auto-Alignment sheets
                                // with non-standard vertical divider placements (e.g., © UPSC ENDGAME).
                                val score = (area / imgArea) + arPen * 0.35 + (hits / 8.0) * 0.5
                                fallbackPaperCandidates.add(QuadMatch(ordered, score, hits))
                            }
                        } finally {
                            c2f.release()
                            approx2f.release()
                            approxPts.release()
                        }
                    }
                } finally {
                    contours.forEach { it.release() }
                    hierarchy.release()
                    closed.release()
                }
            }

            val best = strictCandidates.maxByOrNull { it.score }
                ?: fallbackPaperCandidates.maxByOrNull { it.score }
                ?: return null
            val scaledCorners = Array(4) { i ->
                Point(best.corners[i].x / scale, best.corners[i].y / scale)
            }
            return QuadMatch(scaledCorners, best.score, best.dividerHits)
        } finally {
            small.release()
            channels.forEach { it.release() }
            blurredG.release()
            adapt.release()
            rFloat.release()
            gFloat.release()
            diff.release()
            denom.release()
            ratio.release()
            m1.release()
            m2.release()
            mag.release()
            closeKernel.release()
        }
    }

    private fun dividerMatchScore(mask: Mat, corners: Array<Point>): Pair<Int, Double> {
        val tw = 280
        val th = 320
        val srcMat = MatOfPoint2f(*corners)
        val dstMat = MatOfPoint2f(
            Point(0.0, 0.0),
            Point((tw - 1).toDouble(), 0.0),
            Point((tw - 1).toDouble(), (th - 1).toDouble()),
            Point(0.0, (th - 1).toDouble())
        )
        val m = Imgproc.getPerspectiveTransform(srcMat, dstMat)
        val patch = Mat()
        try {
            Imgproc.warpPerspective(mask, patch, m, Size(tw.toDouble(), th.toDouble()))
            val rowStart = 10
            val rowEnd = th - 10
            val rowCount = (rowEnd - rowStart).toDouble()

            var hits = 0
            var totalStrength = 0.0
            for (u in OmrTemplate.EXPECTED_DIVIDERS_U) {
                val cx = (u * tw).roundToInt()
                val x1 = max(0, cx - 3)
                val x2 = min(tw, cx + 4)
                var maxColDensity = 0.0
                for (x in x1 until x2) {
                    var on = 0
                    for (y in rowStart until rowEnd) {
                        if (patch.get(y, x)[0] > 0.0) on++
                    }
                    val density = on / rowCount
                    if (density > maxColDensity) maxColDensity = density
                }
                if (maxColDensity > 0.60) {
                    hits++
                    totalStrength += maxColDensity
                }
            }

            val midCols = floatArrayOf(0.25f, 0.47f, 0.69f, 0.91f)
            var midDensity = 0.0
            for (u in midCols) {
                val cx = (u * tw).roundToInt()
                val x1 = max(0, cx - 2)
                val x2 = min(tw, cx + 3)
                var on = 0
                var tot = 0
                for (x in x1 until x2) {
                    for (y in rowStart until rowEnd) {
                        if (patch.get(y, x)[0] > 0.0) on++
                        tot++
                    }
                }
                midDensity += if (tot > 0) on.toDouble() / tot else 0.0
            }
            midDensity /= midCols.size
            return hits to ((totalStrength / OmrTemplate.EXPECTED_DIVIDERS_U.size) - midDensity)
        } finally {
            srcMat.release()
            dstMat.release()
            m.release()
            patch.release()
        }
    }

    private fun isUpsideDown(warped: Mat): Boolean {
        val gray = Mat()
        val bin = Mat()
        try {
            Imgproc.cvtColor(warped, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.adaptiveThreshold(
                gray, bin, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY_INV, 25, 10.0
            )
            val w = bin.cols()
            val h = bin.rows()
            val leftRoi = bin.submat((h * 0.05).toInt(), (h * 0.55).toInt(), (w * 0.02).toInt(), (w * 0.11).toInt())
            val rightRoi = bin.submat((h * 0.45).toInt(), (h * 0.95).toInt(), (w * 0.89).toInt(), (w * 0.98).toInt())
            try {
                val leftDensity = Core.countNonZero(leftRoi).toDouble() / (leftRoi.rows() * leftRoi.cols())
                val rightDensity = Core.countNonZero(rightRoi).toDouble() / (rightRoi.rows() * rightRoi.cols())
                return leftDensity > rightDensity * 2.4 && leftDensity > 0.14 && rightDensity < 0.08
            } finally {
                leftRoi.release()
                rightRoi.release()
            }
        } finally {
            gray.release()
            bin.release()
        }
    }

    private fun detectPinkSheet(red: Mat, green: Mat): Boolean {
        val rFloat = Mat()
        val gFloat = Mat()
        val diff = Mat()
        val mask = Mat()
        try {
            red.convertTo(rFloat, CvType.CV_32F)
            green.convertTo(gFloat, CvType.CV_32F)
            Core.subtract(rFloat, gFloat, diff)
            Core.compare(diff, Scalar(22.0), mask, Core.CMP_GT)
            val ratio = Core.countNonZero(mask).toDouble() / (red.rows().toDouble() * red.cols().toDouble())
            return ratio > 0.02
        } finally {
            rFloat.release()
            gFloat.release()
            diff.release()
            mask.release()
        }
    }

    private fun normalizeIlluminationToDarkness(channel: Mat, outDarkness: Mat) {
        val bg = Mat()
        val chF = Mat()
        val bgF = Mat()
        val normF = Mat()
        val normU = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(45.0, 45.0))
        try {
            Imgproc.morphologyEx(channel, bg, Imgproc.MORPH_CLOSE, kernel)
            channel.convertTo(chF, CvType.CV_32F)
            bg.convertTo(bgF, CvType.CV_32F)
            Core.max(bgF, Scalar(1.0), bgF)
            Core.divide(chF, bgF, normF, 255.0)
            normF.convertTo(normU, CvType.CV_8U)
            Core.bitwise_not(normU, outDarkness)
        } finally {
            bg.release()
            chF.release()
            bgF.release()
            normF.release()
            normU.release()
            kernel.release()
        }
    }

    private fun scoreSingleBubble(darkMap: Mat, u: Float, v: Float, rU: Float, rScale: Float): Double {
        val w = darkMap.cols()
        val h = darkMap.rows()
        val cx = (u * w).roundToInt()
        val cy = (v * h).roundToInt()
        val r = max(4, (rU * w * rScale).roundToInt())
        val x1 = max(0, cx - r)
        val x2 = min(w, cx + r + 1)
        val y1 = max(0, cy - r)
        val y2 = min(h, cy + r + 1)
        if (x2 <= x1 || y2 <= y1) return 0.0

        val rSq = r * r
        var sum = 0.0
        var count = 0
        for (y in y1 until y2) {
            val dy = y - cy
            val dySq = dy * dy
            for (x in x1 until x2) {
                val dx = x - cx
                if (dx * dx + dySq <= rSq) {
                    sum += darkMap.get(y, x)[0]
                    count++
                }
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    private fun isTopBoxInsideImage(
        homography: Mat,
        ww: Int,
        wh: Int,
        imgW: Int,
        imgH: Int
    ): Boolean {
        val hInv = Mat()
        val srcPts = MatOfPoint2f(
            Point(ww * 0.50, -wh * 0.28),
            Point(ww * 0.99, -wh * 0.28),
            Point(ww * 0.99, -wh * 0.02),
            Point(ww * 0.50, -wh * 0.02)
        )
        val dstPts = MatOfPoint2f()
        try {
            if (Core.invert(homography, hInv) == 0.0) return false
            Core.perspectiveTransform(srcPts, dstPts, hInv)
            return dstPts.toArray().all { p ->
                p.x >= 0.0 && p.x < imgW && p.y >= 0.0 && p.y < imgH
            }
        } finally {
            hInv.release()
            srcPts.release()
            dstPts.release()
        }
    }

    private fun readTopBoxFields(
        bgr: Mat,
        homography: Mat,
        ww: Int,
        wh: Int,
        isPink: Boolean,
        rScale: Float,
        threshold: Double
    ): Pair<String, String> {
        val topH = (wh * 0.30).toInt()
        val shift = Mat.eye(3, 3, CvType.CV_64F)
        val zero = Mat()
        val combined = Mat()
        val warpedTop = Mat()
        val topChannels = ArrayList<Mat>(3)
        val topGray = Mat()
        val topDark = Mat()
        try {
            shift.put(1, 2, topH.toDouble())
            Core.gemm(shift, homography, 1.0, zero, 0.0, combined)
            Imgproc.warpPerspective(bgr, warpedTop, combined, Size(ww.toDouble(), topH.toDouble()))

            if (isPink) {
                Core.split(warpedTop, topChannels)
                normalizeIlluminationToDarkness(topChannels[2], topDark)
            } else {
                Imgproc.cvtColor(warpedTop, topGray, Imgproc.COLOR_BGR2GRAY)
                normalizeIlluminationToDarkness(topGray, topDark)
            }

            fun decodeDigitColumns(cols: List<List<BubbleCoord>>): String {
                val sb = StringBuilder()
                for (col in cols) {
                    val hits = mutableListOf<Int>()
                    for ((digit, coord) in col.withIndex()) {
                        val shiftedV = (coord.v * wh + topH) / topH
                        val sc = scoreSingleBubble(topDark, coord.u, shiftedV, coord.rU, rScale)
                        if (sc >= threshold) hits.add(digit)
                    }
                    sb.append(if (hits.size == 1) hits[0].toString() else "?")
                }
                val result = sb.toString()
                return if (result.all { it == '?' }) "" else result
            }

            val roll = decodeDigitColumns(OmrTemplate.ROLL_NUMBER_COLUMNS)
            val subject = decodeDigitColumns(OmrTemplate.SUBJECT_CODE_COLUMNS)
            return roll to subject
        } finally {
            shift.release()
            zero.release()
            combined.release()
            warpedTop.release()
            topChannels.forEach { it.release() }
            topGray.release()
            topDark.release()
        }
    }

    private fun orderCorners(pts: Array<Point>): Array<Point> {
        val tl = pts.minByOrNull { it.x + it.y }!!
        val br = pts.maxByOrNull { it.x + it.y }!!
        val tr = pts.minByOrNull { it.y - it.x }!!
        val bl = pts.maxByOrNull { it.y - it.x }!!
        return arrayOf(tl, tr, br, bl)
    }

    private fun dist(a: Point, b: Point): Double = hypot(a.x - b.x, a.y - b.y)

    private fun percentile(sorted: DoubleArray, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = (p * (sorted.size - 1)).coerceIn(0.0, (sorted.size - 1).toDouble())
        val lo = idx.toInt()
        val hi = min(sorted.size - 1, lo + 1)
        val frac = idx - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }
}

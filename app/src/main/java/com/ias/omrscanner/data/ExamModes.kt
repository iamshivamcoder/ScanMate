package com.ias.omrscanner.data

/**
 * Official Indian Civil Services Prelims marking schemes (exact fractions).
 *
 * - UPSC Pre GS1: 100Q, +2.0 correct, -2/3 (-0.67) wrong, 0.0 blank, Max 200 (2h)
 * - UPSC Pre CSAT: 80Q, +2.5 correct, -2.5/3 (-0.83) wrong, 0.0 blank, Max 200, 33% qualifying (66)
 * - UPPSC Pre GS1: 150Q, +4/3 (+1.33) correct, -4/9 (-0.44) wrong, 0.0 blank, Max 200 (2h)
 * - UPPSC Pre CSAT: 100Q, +2.0 correct, -2/3 (-0.67) wrong, 0.0 blank, Max 200, 33% qualifying (66)
 * - BPSC Pre GS: 150Q, +1.0 correct, -1/3 (-0.33) wrong, 0.0 blank, Max 150 (2h)
 * - Custom 160Q: Editable question count & marks
 */
enum class ExamMode(
    val id: String,
    val displayName: String,
    val shortName: String,
    val questionCount: Int,
    val correctMarks: Double,
    val wrongMarks: Double,
    val blankMarks: Double,
    val maxMarks: Double,
    val durationMinutes: Int = 120,
    val qualifyingMarks: Double? = null,
    val description: String,
    val officialNote: String = ""
) {
    UPSC_GS1(
        id = "UPSC_GS1",
        displayName = "UPSC Pre · GS Paper I",
        shortName = "UPSC GS1",
        questionCount = 100,
        correctMarks = 2.0,
        wrongMarks = -(2.0 / 3.0),
        blankMarks = 0.0,
        maxMarks = 200.0,
        durationMinutes = 120,
        description = "100Q · +2 / −0.67 (−2/3) · Max 200 · 2h",
        officialNote = "Official UPSC 1/3rd negative marking."
    ),
    UPSC_CSAT(
        id = "UPSC_CSAT",
        displayName = "UPSC Pre · CSAT (GS II)",
        shortName = "UPSC CSAT",
        questionCount = 80,
        correctMarks = 2.5,
        wrongMarks = -(2.5 / 3.0),
        blankMarks = 0.0,
        maxMarks = 200.0,
        durationMinutes = 120,
        qualifyingMarks = 66.0,
        description = "80Q · +2.5 / −0.83 (−5/6) · 33% Qualifying · 2h",
        officialNote = "Qualifying paper: 66/200 (33%) required."
    ),
    UPPCS_PRE(
        id = "UPPCS_PRE",
        displayName = "UPPSC Pre · GS Paper I",
        shortName = "UPPSC GS1",
        questionCount = 150,
        correctMarks = 4.0 / 3.0,
        wrongMarks = -(4.0 / 9.0),
        blankMarks = 0.0,
        maxMarks = 200.0,
        durationMinutes = 120,
        description = "150Q · +1.33 (+4/3) / −0.44 (−4/9) · Max 200 · 2h",
        officialNote = "Official UPPSC 200/150 marks & 1/3rd penalty."
    ),
    UPPSC_CSAT(
        id = "UPPSC_CSAT",
        displayName = "UPPSC Pre · CSAT (GS II)",
        shortName = "UPPSC CSAT",
        questionCount = 100,
        correctMarks = 2.0,
        wrongMarks = -(2.0 / 3.0),
        blankMarks = 0.0,
        maxMarks = 200.0,
        durationMinutes = 120,
        qualifyingMarks = 66.0,
        description = "100Q · +2 / −0.67 (−2/3) · 33% Qualifying · 2h",
        officialNote = "Official UPPSC CSAT: 66/200 (33%) required."
    ),
    BPSC_PRE(
        id = "BPSC_PRE",
        displayName = "BPSC Pre · General Studies",
        shortName = "BPSC Pre",
        questionCount = 150,
        correctMarks = 1.0,
        wrongMarks = -(1.0 / 3.0),
        blankMarks = 0.0,
        maxMarks = 150.0,
        durationMinutes = 120,
        qualifyingMarks = 60.0, // 40% minimum qualifying for General category
        description = "150Q · +1 / −0.33 (−1/3) · Max 150 · 2h",
        officialNote = "Single GS paper of 150Q / 150 marks. No separate CSAT paper."
    ),
    CUSTOM_160(
        id = "CUSTOM_160",
        displayName = "Custom / 160Q Sheet",
        shortName = "Custom 160Q",
        questionCount = 160,
        correctMarks = 2.0,
        wrongMarks = -(2.0 / 3.0),
        blankMarks = 0.0,
        maxMarks = 320.0,
        durationMinutes = 120,
        description = "Up to 160Q · Editable marking scheme",
        officialNote = "Customize question count and marks per answer key."
    );

    fun defaultBlankMarksFor(paperType: PaperType): Double = blankMarks

    companion object {
        fun fromId(id: String?): ExamMode = when {
            id.equals("BPSC_CSAT", ignoreCase = true) -> BPSC_PRE
            else -> entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: UPSC_GS1
        }
    }
}

enum class PaperType(val id: String, val label: String, val shortLabel: String) {
    PYQ("PYQ", "PYQ Paper", "PYQ"),
    MOCK("MOCK", "Mock Test", "Mock");

    companion object {
        fun fromId(id: String?): PaperType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MOCK
    }
}

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("SYSTEM", "System"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

enum class BubbleSensitivity(val id: String, val label: String, val floorOffset: Double, val spreadFactor: Double) {
    LIGHT("LIGHT", "Light Pencil", -6.0, 0.34),
    BALANCED("BALANCED", "Balanced", 0.0, 0.42),
    DARK("DARK", "Dark Pen", 8.0, 0.48);

    companion object {
        fun fromId(id: String?): BubbleSensitivity =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

enum class SheetColorMode(val id: String, val label: String) {
    AUTO("AUTO", "Auto Detect"),
    PINK("PINK", "Pink / Magenta"),
    BW("BW", "B&W Print");

    companion object {
        fun fromId(id: String?): SheetColorMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

data class AppSettings(
    val defaultExamMode: ExamMode = ExamMode.UPSC_GS1,
    val defaultPaperType: PaperType = PaperType.MOCK,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoAlignEnabled: Boolean = true,
    val sensitivity: BubbleSensitivity = BubbleSensitivity.BALANCED,
    val sheetColorMode: SheetColorMode = SheetColorMode.AUTO,
    val defaultTorchEnabled: Boolean = false
)

data class ChangelogRelease(
    val version: String,
    val date: String,
    val title: String,
    val highlights: List<String>
)

object AppChangelog {
    const val VERSION_POLICY = "Versioning: 2.0.1 → 2.0.2 → 2.0.3 → 2.0.4 → 2.0.5 → 2.0.6 → … → 2.0.9 → 2.1.0"

    val RELEASES = listOf(
        ChangelogRelease(
            version = "v2.0.6",
            date = "December 2026",
            title = "Copy Marked & Key, 3x Loupe + Zoom, Accurate Attempt Detection & Evaluation Audit",
            highlights = listOf(
                "UPDATED Copy button in Question Breakdown to 'Copy w/ Key' — copies every filtered question with both Marked option and Answer Key (e.g., Q3: Marked B | Key A).",
                "ADDED 3x circular magnifying loupe with precision crosshair while dragging corners, plus pinch-to-zoom, double-tap zoom, +/−/Reset buttons, and parent-scroll locking in both Corner Crop and Preview/Result viewers.",
                "FIXED inaccurate attempted counts: replaced p50/p92 thresholding with a shared bimodal p35/p97 + 1D Otsu + per-row contrast classifier (works even on 10–15% attempted sheets and blank rows), removed phantom (0.5, 0.5) unmapped coordinates, and tightened bubble sample radius.",
                "FIXED evaluation audit bugs: saved scans/PDFs/Analytics now preserve their recorded Exam Mode & marking scheme via effectiveKeyForRecord, manual Template nudges render on Result, stale global modes no longer affect scans or key switching, duplicate option indices are deduplicated, and bulk key parser now strips noisy header lines and handles space-separated pairs.",
                "ADDED Rotate 90° on Preview, Missing-Key completeness warning, Attempted Q1–QN pill, live PYQ/Mock toggle + Reset Overrides + No Key chip on Result, and Sort menu (Newest, Oldest, High/Low Score, A–Z) in History."
            )
        ),
        ChangelogRelease(
            version = "v2.0.5",
            date = "December 2026",
            title = "PDF Manager, Manual 4-Corner Fallback, Test Date, Copy Q# & Key Layout Fix",
            highlights = listOf(
                "FIXED Answer Key card layout so long key names are fully readable instead of getting squeezed behind badges and icons.",
                "ADDED Copy Q# button in Question Breakdown whenever a filter chip (All, Correct, Wrong, Blank, Multi) is selected.",
                "FIXED border-detection failures: sheets without 4 detectable borders now load straight into Preview with interactive 4-corner drag placement plus manual grid scale and offset controls.",
                "MOVED Exam Mode selection off the Home screen so you pick it right after capturing or importing a sheet in Preview.",
                "ADDED Test Date picker (and optional Test Name) on Pre-Grade Preview, preserved through evaluation, history, CSV, and PDF reports.",
                "MADE scan Name and Date editable directly from the History screen (SQLite non-destructive DB v5 migration).",
                "ADDED PDF Reports Manager (accessible from Home, History, and Settings) to view with built-in PDF viewer, open externally, share, and delete downloaded reports."
            )
        ),
        ChangelogRelease(
            version = "v2.0.4",
            date = "December 2026",
            title = "Rebranded to ScanMate",
            highlights = listOf(
                "Renamed app, home header, PDF evaluation reports, share labels, backup filenames, and project repository to ScanMate (keeping package ID unchanged so upgrades preserve all your saved keys and scan history)."
            )
        ),
        ChangelogRelease(
            version = "v2.0.3",
            date = "December 2026",
            title = "Marking Scheme Fix, BPSC Cleanup & Dark Theme Fix",
            highlights = listOf(
                "FIXED BPSC Prelims scheme: 150 questions, 150 marks, 2 hours, +1 correct, −1/3 (−0.33) wrong, 0 blank.",
                "REMOVED non-existent BPSC CSAT mode (legacy saved records safely map to BPSC Pre; stale sample key deleted via DB v4 migration).",
                "FIXED marking scheme application bug: evaluation now explicitly applies the selected Exam Mode's official marking scheme (+1/−0.33, +1.33/−0.44, +2.5/−0.83, +2/−0.67) instead of getting stuck on old saved keys' +2/−0.67.",
                "ADDED live Exam Mode / Marking Scheme selector on both Pre-Grade Preview and Result screens (switching modes re-grades instantly).",
                "FIXED Dark Theme toggle on Home to immediately flip between actual Light and Dark states (instead of silently cycling System → Dark with no visual change), updated system status/navigation bars, and fixed dark-on-dark icon/text contrast across all screens."
            )
        ),
        ChangelogRelease(
            version = "v2.0.2",
            date = "December 2026",
            title = "Official Marking Schemes, UPPSC CSAT, PYQ/Mock Toggle & Dark Theme",
            highlights = listOf(
                "Added exact fractional marking schemes, UPPSC Pre CSAT (100Q), PYQ/Mock toggle, Material 3 Dark Theme, PYQ vs Mock Analytics, Score Impact breakdown, 2h Exam Timer, Key Duplicate/Share, and JSON Backup."
            )
        ),
        ChangelogRelease(
            version = "v2.0.1",
            date = "December 2026",
            title = "Pre-Grade Preview, Autocorrelation Auto-Align & Bug Fixes",
            highlights = listOf(
                "Added Pre-Grade Preview flow, harmonic-safe 1D autocorrelation Auto-Alignment, manual nudge controls, tap-to-override bubbles, History filters, direct PDF export, and cutoff line in Analytics."
            )
        ),
        ChangelogRelease(
            version = "v2.0.0",
            date = "December 2026",
            title = "Auto-Alignment, Exam Modes, Analytics & PDF Reports",
            highlights = listOf(
                "Added Homepage dashboard, Exam Modes, downloadable A4 PDF reports, Analytics charts, Settings, and Changelog."
            )
        ),
        ChangelogRelease(
            version = "v1.0.0",
            date = "December 2026",
            title = "Initial Release",
            highlights = listOf(
                "CameraX live OMR scanning, dual pink/B&W detection, answer key editor, zoomable overlay, SQLite history, and CSV export."
            )
        )
    )
}

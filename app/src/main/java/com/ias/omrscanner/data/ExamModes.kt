package com.ias.omrscanner.data

/**
 * Official Indian Civil Services Prelims marking schemes (verified December 2026)
 * using exact fractional values to eliminate cumulative rounding drift.
 *
 * Note on BPSC: Official BPSC CCE Prelims is a single 150Q/150-mark paper covering
 * both GS and General Mental Ability (no separate CSAT paper). The 72nd CCE (May 2026
 * notice) introduced mandatory Option E ("Not Attempted") where leaving a row blank
 * carries the same -1/3 penalty as a wrong answer. For pre-72nd PYQs, blank marks
 * default to 0.0 (editable per Answer Key). BPSC_CSAT is provided as an optional
 * aptitude practice preset.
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
        description = "100Q · +2 / −⅔ (−0.67) · Max 200 · 2h",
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
        description = "80Q · +2.5 / −⅚ (−0.83) · 33% Qualifying · 2h",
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
        description = "150Q · +4/3 (+1.33) / −4/9 (−0.44) · Max 200 · 2h",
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
        description = "100Q · +2 / −⅔ (−0.67) · 33% Qualifying · 2h",
        officialNote = "Official UPPSC CSAT: 66/200 (33%) required."
    ),
    BPSC_PRE(
        id = "BPSC_PRE",
        displayName = "BPSC Pre · Integrated GS",
        shortName = "BPSC Pre",
        questionCount = 150,
        correctMarks = 1.0,
        wrongMarks = -(1.0 / 3.0),
        blankMarks = -(1.0 / 3.0), // 72nd CCE Option-E rule (blank row = -1/3)
        maxMarks = 150.0,
        durationMinutes = 120,
        qualifyingMarks = 60.0, // 40% minimum qualifying for General category
        description = "150Q · +1 / −⅓ wrong & blank* · Max 150 · 2h",
        officialNote = "72nd CCE (May 2026): blank row = −⅓ without Option E. Set blank to 0 for pre-72nd PYQs."
    ),
    BPSC_CSAT(
        id = "BPSC_CSAT",
        displayName = "BPSC · CSAT / Aptitude",
        shortName = "BPSC CSAT",
        questionCount = 100,
        correctMarks = 2.0,
        wrongMarks = -(2.0 / 3.0),
        blankMarks = 0.0,
        maxMarks = 200.0,
        durationMinutes = 120,
        qualifyingMarks = 66.0,
        description = "100Q · +2 / −⅔ · Practice Preset · 2h",
        officialNote = "Practice mode: official BPSC CCE has no separate CSAT paper (aptitude is inside GS 150Q)."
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

    /**
     * Effective blank penalty for a given paper type: pre-72nd BPSC PYQs commonly use 0.0,
     * while BPSC 72nd+ Mocks apply the mandatory Option-E -1/3 blank penalty.
     */
    fun defaultBlankMarksFor(paperType: PaperType): Double =
        if (this == BPSC_PRE && paperType == PaperType.PYQ) 0.0 else blankMarks

    companion object {
        fun fromId(id: String?): ExamMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: UPSC_GS1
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
    const val VERSION_POLICY = "Versioning: 2.0.1 → 2.0.2 → … → 2.0.9 → 2.1.0"

    val RELEASES = listOf(
        ChangelogRelease(
            version = "v2.0.2",
            date = "December 2026",
            title = "Official Marking Schemes, CSAT Modes, PYQ/Mock Toggle & Dark Theme",
            highlights = listOf(
                "FIXED official marking schemes with exact fractions (no rounding drift): UPSC GS1 (+2/−⅔), UPSC CSAT (+2.5/−⅚), UPPSC GS1 (+4/3, −4/9), UPPSC CSAT (+2/−⅔), and BPSC 72nd CCE (+1/−⅓ wrong & −⅓ blank without Option E).",
                "ADDED UPPSC Pre CSAT (GS II, 100Q, 33% qualifying) and BPSC CSAT / Aptitude practice mode (clearly noted that official BPSC CCE is a single integrated 150Q paper).",
                "ADDED PYQ / Mock toggle across every Exam Mode (Home, Scan, Preview, Keys, History, Analytics, CSV, and PDF Reports). BPSC PYQ automatically uses 0 blank penalty for pre-72nd papers.",
                "ADDED full Material 3 Dark Theme toggle (System / Light / Dark) in Settings plus a quick theme button on Home.",
                "NEW: PYQ vs Mock side-by-side comparison card in Analytics.",
                "NEW: Score Impact breakdown (Gross Positive Marks, Negative Penalty Lost, Attempt Rate %) in Result & PDF reports.",
                "NEW: Built-in 2-hour Exam Practice Timer dialog on Home (Start / Pause / Reset).",
                "NEW: Answer Key Duplicate & Share-as-Text actions in Keys screen.",
                "NEW: JSON Backup & Share for all saved Answer Keys from Settings."
            )
        ),
        ChangelogRelease(
            version = "v2.0.1",
            date = "December 2026",
            title = "Pre-Grade Preview, Autocorrelation Auto-Align & Bug Fixes",
            highlights = listOf(
                "NEW Pre-Grade Preview flow: preview aligned bubbles first, then choose a saved Answer Key or paste/enter one manually before evaluating.",
                "FIXED Auto-Alignment root cause using harmonic-safe 1D autocorrelation so 160Q sheets align cleanly regardless of Exam Mode.",
                "FIXED upside-down false triggers, duplicate fallback paper quads, PDF score/badge overlap, and saved scan stats after deleting a key.",
                "IMPROVED: Manual alignment nudge (X/Y + Auto/Template + sensitivity), tap-to-override bubbles, Exam Mode filters & direct PDF export in History, and cutoff line in Analytics."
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

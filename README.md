# ScanMate (Android + OpenCV)

Native Android app (**Kotlin + Jetpack Compose + Material 3 + CameraX + OpenCV 4.10.0**) for scanning, auto-aligning, grading, and reporting Indian Civil Services Prelims OMR sheets.

## Features (v2.0.6)
- **Universal Auto-Alignment + 3× Loupe Corner Editor:** Vertical divider detection + `HoughCircles` + non-overlapping 4-column block selector + harmonic-safe 1D autocorrelation row fitting (works across 80Q, 100Q, 150Q, and 160Q sheets). Sheets where 4 borders aren't detected load into Preview with a **3× magnifying loupe**, pinch/double-tap/`+`/`−` zoom, **Rotate 90°**, and grid X/Y scale & offset controls.
- **Accurate Attempt Detection:** Shared bimodal `p35`/`p97` + 1D Otsu + per-row contrast classifier handles lightly-attempted (10–15%) and fully-attempted sheets while preventing phantom marks and duplicate-index multi-marks.
- **Pink & B&W Photocopy Support:** Red-channel isolation erases printed magenta circles/letters while preserving black/blue pen and pencil marks; illumination-normalized grayscale handles B&W photocopies.
- **Pre-Grade Preview & Key Selection:** Inspect detected bubbles, see `Attempted Q1–QN` vs sheet count, catch missing answer-key entries, pick the **Test Date**, optional **Test Name**, **Exam Mode / Marking Scheme**, and select a saved Answer Key or paste/enter one manually (exam mode selector stays off the Home screen).
- **Official Exam Modes (exact fractional marking):**
  - **UPSC Pre · GS Paper I:** 100Q · `+2 / −2/3 (−0.67)` · Max 200 · 2h
  - **UPSC Pre · CSAT (GS II):** 80Q · `+2.5 / −5/6 (−0.83)` · Max 200 · 33% Qualifying (`66`)
  - **UPPSC Pre · GS Paper I:** 150Q · `+4/3 (+1.33) / −4/9 (−0.44)` · Max 200 · 2h
  - **UPPSC Pre · CSAT (GS II):** 100Q · `+2 / −2/3 (−0.67)` · Max 200 · 33% Qualifying (`66`)
  - **BPSC Pre · General Studies:** 150Q · `+1 / −1/3 (−0.33)` wrong · `0` blank · Max 150 · 2h
  - **Custom / 160Q Sheet:** Editable question count and marks
- **PYQ / Mock Toggle, Editable History & Sorting:** Live `PYQ/Mock` switcher and `Reset Overrides` on Result; edit any saved scan's **Name** and **Test Date** and sort by Newest, Oldest, High/Low Score, or Name A–Z in History.
- **Copy Filtered Questions with Marked & Key:** In Question Breakdown, tap `Copy w/ Key` to copy every filtered question (`All`, `Correct`, `Wrong`, `Blank`, `Multi`, `No Key`) along with the marked option and answer key (`Q3: Marked B | Key A`).
- **PDF Reports Manager:** View generated PDFs inside the built-in `PdfRenderer` viewer, open externally, share, search, and delete reports (from Home, History, or Settings).
- **Downloadable A4 PDF Reports:** Saves to `Downloads/` and permanent app storage containing score impact, CSAT qualifying status, embedded annotated sheet, and Q1–QN table.
- **Analytics:** PYQ vs Mock comparison, score trend chart with target cutoff line & delta, outcome donut chart, 25-Q section accuracy bars, and most-missed questions.
- **Dark Theme & Extras:** System/Light/Dark Material 3 theme, 2-hour Practice Timer, Answer Key Duplicate & Share-as-Text, Tap-to-Override bubble correction, JSON Keys backup, CSV export, Settings, and Changelog (`2.0.1 → 2.0.9 → 2.1.0`).

## Build
```bash
# Universal APK (all ABIs, for phones & emulators)
gradle testDebugUnitTest assembleDebug

# Compact arm64-v8a-only APK (~40 MB, for modern Android phones)
gradle assembleDebug -Parm64Only=true
```

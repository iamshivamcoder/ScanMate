# OMR Scanner (Android + OpenCV)

Native Android app (**Kotlin + Jetpack Compose + Material 3 + CameraX + OpenCV 4.10.0**) for scanning, auto-aligning, grading, and reporting Indian Civil Services Prelims OMR sheets.

## Features (v2.0.2)
- **Universal Auto-Alignment:** Vertical divider detection + `HoughCircles` + non-overlapping 4-column block selector + harmonic-safe 1D autocorrelation row fitting (works across 80Q, 100Q, 150Q, and 160Q physical sheets regardless of Exam Mode).
- **Pink & B&W Photocopy Support:** Red-channel isolation erases printed magenta circles/letters while preserving black/blue pen and pencil marks; illumination-normalized grayscale handles B&W photocopies.
- **Pre-Grade Preview & Key Selection:** Inspect detected bubbles, nudge X/Y offset (`Auto ↔ Template`, sensitivity), and either choose a saved Answer Key or paste/enter one manually before evaluating.
- **Official Exam Modes (exact fractional marking, verified Dec 2026):**
  - **UPSC Pre · GS Paper I:** 100Q · `+2 / −⅔` · Max 200
  - **UPSC Pre · CSAT (GS II):** 80Q · `+2.5 / −⅚` · Max 200 · 33% Qualifying (`66`)
  - **UPPSC Pre · GS Paper I:** 150Q · `+4/3 / −4/9` · Max 200
  - **UPPSC Pre · CSAT (GS II):** 100Q · `+2 / −⅔` · Max 200 · 33% Qualifying (`66`)
  - **BPSC Pre · Integrated GS:** 150Q · `+1 / −⅓` wrong & `−⅓` blank (72nd CCE Option-E rule; auto-switches blank to `0` for pre-72nd PYQs) · Max 150
  - **BPSC · CSAT / Aptitude (Practice):** 100Q · `+2 / −⅔` · Max 200 *(note: official BPSC CCE has no separate CSAT paper)*
  - **Custom / 160Q Sheet:** Editable question count and marks
- **PYQ / Mock Toggle:** Track and compare PYQ papers vs Mock tests across Home, Keys, Preview, Result, History, Analytics, CSV, and PDF.
- **Downloadable A4 PDF Reports:** Saves directly to `Downloads/` (with Share PDF) containing score impact, CSAT qualifying status, embedded annotated sheet, and Q1–QN table.
- **Analytics:** PYQ vs Mock comparison, score trend chart with target cutoff line & delta, outcome donut chart, 25-Q section accuracy bars, and most-missed questions.
- **Dark Theme & Extras:** System/Light/Dark Material 3 theme, 2-hour Practice Timer, Answer Key Duplicate & Share-as-Text, Tap-to-Override bubble correction, JSON Keys backup, CSV export, Settings, and Changelog (`2.0.1 → 2.0.9 → 2.1.0`).

## Build
```bash
# Universal APK (all ABIs, for phones & emulators)
gradle testDebugUnitTest assembleDebug

# Compact arm64-v8a-only APK (~40 MB, for modern Android phones)
gradle assembleDebug -Parm64Only=true
```

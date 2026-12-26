package com.ias.omrscanner.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        defaultExamMode = ExamMode.fromId(prefs.getString(KEY_EXAM_MODE, ExamMode.UPSC_GS1.id)),
        defaultPaperType = PaperType.fromId(prefs.getString(KEY_PAPER_TYPE, PaperType.MOCK.id)),
        themeMode = ThemeMode.fromId(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.id)),
        autoAlignEnabled = prefs.getBoolean(KEY_AUTO_ALIGN, true),
        sensitivity = BubbleSensitivity.fromId(prefs.getString(KEY_SENSITIVITY, BubbleSensitivity.BALANCED.id)),
        sheetColorMode = SheetColorMode.fromId(prefs.getString(KEY_SHEET_MODE, SheetColorMode.AUTO.id)),
        defaultTorchEnabled = prefs.getBoolean(KEY_TORCH, false)
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_EXAM_MODE, settings.defaultExamMode.id)
            .putString(KEY_PAPER_TYPE, settings.defaultPaperType.id)
            .putString(KEY_THEME_MODE, settings.themeMode.id)
            .putBoolean(KEY_AUTO_ALIGN, settings.autoAlignEnabled)
            .putString(KEY_SENSITIVITY, settings.sensitivity.id)
            .putString(KEY_SHEET_MODE, settings.sheetColorMode.id)
            .putBoolean(KEY_TORCH, settings.defaultTorchEnabled)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "omr_scanner_settings"
        private const val KEY_EXAM_MODE = "default_exam_mode"
        private const val KEY_PAPER_TYPE = "default_paper_type"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_ALIGN = "auto_align_enabled"
        private const val KEY_SENSITIVITY = "bubble_sensitivity"
        private const val KEY_SHEET_MODE = "sheet_color_mode"
        private const val KEY_TORCH = "default_torch"
    }
}

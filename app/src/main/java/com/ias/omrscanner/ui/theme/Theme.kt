package com.ias.omrscanner.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ias.omrscanner.data.ThemeMode

val BrandTeal = Color(0xFF0F4C5C)
val BrandTealLight = Color(0xFF1F7A8C)
val BrandAccent = Color(0xFF0D9488)
val BrandAccentDark = Color(0xFF2DD4BF)

val SurfaceBg = Color(0xFFF4F7F8)
val CardWhite = Color(0xFFFFFFFF)
val SlateText = Color(0xFF0F172A)
val SlateMuted = Color(0xFF64748B)
val BorderLight = Color(0xFFE2E8F0)

val OutcomeCorrect = Color(0xFF15803D)
val OutcomeCorrectBg = Color(0xFFDCFCE7)
val OutcomeWrong = Color(0xFFDC2626)
val OutcomeWrongBg = Color(0xFFFEE2E2)
val OutcomeMulti = Color(0xFFD97706)
val OutcomeMultiBg = Color(0xFFFEF3C7)
val OutcomeBlank = Color(0xFF475569)
val OutcomeBlankBg = Color(0xFFF1F5F9)

private val AppLightColors = lightColorScheme(
    primary = BrandTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEF3),
    onPrimaryContainer = BrandTeal,
    secondary = BrandAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF115E59),
    background = SurfaceBg,
    onBackground = SlateText,
    surface = CardWhite,
    onSurface = SlateText,
    surfaceVariant = Color(0xFFEEF2F5),
    onSurfaceVariant = SlateMuted,
    outline = BorderLight,
    error = OutcomeWrong,
    onError = Color.White
)

private val AppDarkColors = darkColorScheme(
    primary = BrandAccentDark,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF113946),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF0B1217),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF131E26),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1D2C36),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF263845),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

@Composable
private fun buildTypography(textColor: Color, mutedColor: Color) = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = textColor,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = textColor
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        color = textColor
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = mutedColor
    )
)

@Composable
fun effectiveIsDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun OmrScannerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = effectiveIsDarkTheme(themeMode)
    val colors = if (useDark) AppDarkColors else AppLightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colors.surface.toArgb()
            window.navigationBarColor = colors.surface.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = buildTypography(colors.onSurface, colors.onSurfaceVariant),
        content = content
    )
}

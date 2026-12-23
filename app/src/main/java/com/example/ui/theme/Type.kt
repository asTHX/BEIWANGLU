package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Bundled static fonts for Chrono-Paper Atelier:
 * - SpaceGroteskFontFamily: razor-sharp geometric display headers & telemetry labels.
 * - PlusJakartaFontFamily: clean Latin UI paired seamlessly with Android CJK sans fallback.
 * - JetBrainsMonoFontFamily: Swiss-precision monospace for timers, countdowns, week stamps & KPIs.
 */
val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

/**
 * Clean open-zero geometric numeral font family (Space Grotesk).
 * Replaces dotted/slashed zero glyphs with crisp open `0` while keeping tabular alignment via `"tnum 1, zero 0"`.
 */
val ChronoNumeralFontFamily: FontFamily = SpaceGroteskFontFamily

/**
 * Legacy alias mapped to [ChronoNumeralFontFamily] so every clock, countdown, KPI, and badge
 * across the entire app renders clean open zeros with zero horizontal jitter.
 */
val JetBrainsMonoFontFamily: FontFamily = ChronoNumeralFontFamily

/**
 * Complete Material Design 3 15-step Type Scale calibrated for CJK reading density
 * (1.45x–1.55x comfortable Chinese line-height) + tabular open-zero numerals for Display figures.
 */
val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 62.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    ),
    displayMedium = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 50.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    ),
    displaySmall = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    ),
    headlineLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.2.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.3.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp
    ),
    labelSmall = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.45.sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
)

/**
 * Emphasized editorial type scale with elevated weight for primary actions,
 * hero titles, active navigation pills, and section headlines.
 */
object EmphasizedTypography {
    val displayLarge: TextStyle = Typography.displayLarge.copy(fontWeight = FontWeight.Bold)
    val displayMedium: TextStyle = Typography.displayMedium.copy(fontWeight = FontWeight.Bold)
    val displaySmall: TextStyle = Typography.displaySmall.copy(fontWeight = FontWeight.Bold)
    val headlineLarge: TextStyle = Typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
    val headlineMedium: TextStyle = Typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
    val headlineSmall: TextStyle = Typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
    val titleLarge: TextStyle = Typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val titleMedium: TextStyle = Typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val titleSmall: TextStyle = Typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val labelLarge: TextStyle = Typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val labelMedium: TextStyle = Typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val labelSmall: TextStyle = Typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
}

/**
 * Dedicated Swiss-horology tabular numeral styles (`tnum 1, zero 0` enforced on every style)
 * for zero-jitter ticking clocks, live DDL countdowns, academic week stamps, and KPI metrics.
 */
object ChronoTypography {
    val heroClock: TextStyle = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 62.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
    val kpiMetric: TextStyle = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
    val countdownValue: TextStyle = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
    val telemetryPill: TextStyle = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
    val eyebrowCode: TextStyle = TextStyle(
        fontFamily = ChronoNumeralFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.7.sp,
        fontFeatureSettings = "tnum 1, zero 0"
    )
}

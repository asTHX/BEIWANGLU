package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Material Design 3 8dp-baseline Spacing system (01-Foundations/spacing.md).
 * Exposed via [LocalSpacing] so screens and components consume semantic spacing tokens
 * instead of magic dp literals.
 */
@Immutable
data class Spacing(
    val space0: Dp = 0.dp,
    val space25: Dp = 2.dp,
    val space50: Dp = 4.dp,
    val space75: Dp = 6.dp,
    val space100: Dp = 8.dp,
    val space150: Dp = 12.dp,
    val space200: Dp = 16.dp,
    val space250: Dp = 20.dp,
    val space300: Dp = 24.dp,
    val space400: Dp = 32.dp,
    val space500: Dp = 40.dp,
    val space600: Dp = 48.dp,
    val space700: Dp = 56.dp,
    val space800: Dp = 64.dp,
    val space900: Dp = 72.dp,

    // Semantic aliases
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,

    // MD3 layout pane & card margins
    val screenMarginCompact: Dp = 16.dp,
    val screenMarginMedium: Dp = 24.dp,
    val cardPadding: Dp = 16.dp,
    val sectionGap: Dp = 24.dp,
    val itemGap: Dp = 12.dp
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

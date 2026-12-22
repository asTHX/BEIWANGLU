package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official Material Design 3 5-tier Window Width Size Classes (01-Foundations/layout.md).
 * Computed from container available width (BoxWithConstraints maxWidth) rather than
 * physical device assumptions, ensuring correctness in multi-window & foldable layouts.
 */
enum class WidthClass {
    Compact,    // < 600.dp (phones portrait)
    Medium,     // 600..839.dp (foldables unfolded, small tablets)
    Expanded,   // 840..1199.dp (tablets landscape, large foldables)
    Large,      // 1200..1599.dp (desktop / ChromeOS windows)
    ExtraLarge; // >= 1600.dp (ultra-wide monitors)

    val isCompact: Boolean get() = this == Compact
    val useNavigationRail: Boolean get() = this != Compact

    val horizontalScreenMargin: Dp
        get() = when (this) {
            Compact -> 16.dp
            Medium, Expanded, Large, ExtraLarge -> 24.dp
        }

    val contentMaxWidth: Dp
        get() = when (this) {
            Compact -> Dp.Unspecified
            Medium -> 720.dp
            Expanded, Large, ExtraLarge -> 840.dp
        }

    val gridColumns: Int
        get() = when (this) {
            Compact -> 2
            Medium -> 2
            Expanded, Large, ExtraLarge -> 4
        }

    companion object {
        fun fromWidth(width: Dp): WidthClass = when {
            width < 600.dp -> Compact
            width < 840.dp -> Medium
            width < 1200.dp -> Expanded
            width < 1600.dp -> Large
            else -> ExtraLarge
        }
    }
}

val LocalWidthClass = staticCompositionLocalOf { WidthClass.Compact }

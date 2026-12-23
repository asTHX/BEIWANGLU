package com.example.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.settings.AppPreferencesState
import com.example.ui.settings.ThemePreferenceMode
import com.example.ui.theme.CampusPalette
import com.example.ui.theme.DynamicWallpaperColorEngine

internal data class WidgetThemePalette(
    val isDark: Boolean,
    val cardFillArgb: Int,
    val cardBorderArgb: Int,
    val spotlightFillArgb: Int,
    val spotlightBorderArgb: Int,
    val primaryTextArgb: Int,
    val secondaryTextArgb: Int,
    val accentArgb: Int,
    val addBtnBgArgb: Int,
    val addBtnIconArgb: Int,
    val checkSpotlightTintArgb: Int,
    val checkRowTintArgb: Int,
    val overdueTextArgb: Int
)

/**
 * Resolves the Desktop Widget's live visual palette directly from the app's persisted
 * [AppPreferencesState] (Light/Dark/System, 6 Paper-Ink palettes, and Android wallpaper
 * Material You Dynamic Color), and renders razor-sharp translucent rounded cards for RemoteViews.
 */
internal object WidgetThemeRenderer {
    private const val THEME_PREFS_NAME = "campus_ddl_theme_prefs"

    fun resolvePalette(context: Context): WidgetThemePalette {
        val prefs = context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
        val appPrefs = AppPreferencesState.load(prefs)
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val isDark = when (appPrefs.themeMode) {
            ThemePreferenceMode.DARK -> true
            ThemePreferenceMode.LIGHT -> false
            ThemePreferenceMode.SYSTEM -> systemDark
        }

        val selectedPalette = CampusPalette.fromId(appPrefs.selectedPaletteId)
        val colorScheme = if (appPrefs.useDynamicColor && DynamicWallpaperColorEngine.isSupported()) {
            val snapshot = DynamicWallpaperColorEngine.readSnapshot(context)
            DynamicWallpaperColorEngine.resolveColorScheme(
                context = context,
                snapshot = snapshot,
                darkTheme = isDark,
                fallbackPalette = selectedPalette
            )
        } else {
            selectedPalette.colorScheme(isDark)
        }

        val surfaceBase = colorScheme.surfaceContainerLowest.toArgb()
        val spotlightBase = if (isDark) {
            colorScheme.surfaceContainerHigh.toArgb()
        } else {
            colorScheme.surfaceContainer.toArgb()
        }
        val primaryText = colorScheme.onSurface.toArgb()
        val secondaryText = colorScheme.onSurfaceVariant.toArgb()
        val accent = colorScheme.primary.toArgb()
        val outlineVariant = colorScheme.outlineVariant.toArgb()
        val errorColor = colorScheme.error.toArgb()

        // Translucent card (~90% in dark mode for wallpaper harmony, ~94% in light paper mode)
        val cardFill = ColorUtils.setAlphaComponent(surfaceBase, if (isDark) 0xE6 else 0xF0)
        val cardBorder = ColorUtils.setAlphaComponent(
            if (isDark) primaryText else outlineVariant,
            if (isDark) 0x22 else 0x5C
        )
        val spotlightFill = ColorUtils.setAlphaComponent(spotlightBase, if (isDark) 0xD9 else 0xE8)
        val spotlightBorder = ColorUtils.setAlphaComponent(
            if (isDark) primaryText else outlineVariant,
            if (isDark) 0x16 else 0x33
        )
        val addBtnBg = ColorUtils.setAlphaComponent(accent, if (isDark) 0x2E else 0x22)
        val checkSpotlightTint = ColorUtils.setAlphaComponent(accent, if (isDark) 0xE6 else 0xE0)
        val checkRowTint = ColorUtils.setAlphaComponent(secondaryText, if (isDark) 0xC8 else 0xB8)

        return WidgetThemePalette(
            isDark = isDark,
            cardFillArgb = cardFill,
            cardBorderArgb = cardBorder,
            spotlightFillArgb = spotlightFill,
            spotlightBorderArgb = spotlightBorder,
            primaryTextArgb = primaryText,
            secondaryTextArgb = secondaryText,
            accentArgb = accent,
            addBtnBgArgb = addBtnBg,
            addBtnIconArgb = accent,
            checkSpotlightTintArgb = checkSpotlightTint,
            checkRowTintArgb = checkRowTint,
            overdueTextArgb = errorColor
        )
    }

    fun resolveCategoryDotArgb(category: String, isDark: Boolean): Int {
        return parseCategoryInkColor(category, isDark).toArgb()
    }

    /**
     * Renders an anti-aliased rounded rectangle card with translucent fill and ultra-fine rim stroke.
     * Coordinates are bounded cleanly so RemoteViews IPC payload stays well under Android's Binder limit.
     */
    fun renderRoundedPanelBitmap(
        widthDp: Int,
        heightDp: Int,
        cornerRadiusDp: Float,
        fillArgb: Int,
        strokeArgb: Int,
        strokeWidthDp: Float = 1f
    ): Bitmap {
        val safeWidthDp = widthDp.coerceIn(140, 420)
        val safeHeightDp = heightDp.coerceIn(48, 360)
        val scale = 1.5f
        val widthPx = (safeWidthDp * scale).toInt().coerceIn(200, 620)
        val heightPx = (safeHeightDp * scale).toInt().coerceIn(72, 540)

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val strokePx = (strokeWidthDp * scale).coerceAtLeast(1f)
        val halfStroke = strokePx / 2f
        val rect = RectF(
            halfStroke,
            halfStroke,
            widthPx - halfStroke,
            heightPx - halfStroke
        )
        val radiusPx = (cornerRadiusDp * scale).coerceAtMost(minOf(rect.width(), rect.height()) / 2f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillArgb
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)

        if ((strokeArgb ushr 24) > 0) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = strokeArgb
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
        }

        return bitmap
    }
}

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
    val addBtnBorderArgb: Int,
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
                fallbackPalette = selectedPalette,
                fallbackCustomSeedColor = appPrefs.customSeedColor
            )
        } else {
            selectedPalette.colorScheme(
                darkTheme = isDark,
                customSeedColorArgb = appPrefs.customSeedColor
            )
        }

        val surfaceBase = colorScheme.surfaceContainer.toArgb()
        val spotlightBase = if (isDark) {
            colorScheme.surfaceContainerHigh.toArgb()
        } else {
            colorScheme.surfaceContainerLowest.toArgb()
        }
        val primaryText = colorScheme.onSurface.toArgb()
        val secondaryText = colorScheme.onSurfaceVariant.toArgb()
        val accent = colorScheme.primary.toArgb()
        val outlineVariant = colorScheme.outlineVariant.toArgb()
        val errorColor = colorScheme.error.toArgb()

        val isTranslucent = appPrefs.widgetBgStyle == com.example.ui.settings.WidgetBgStyle.TRANSLUCENT
        // SOLID: ~96-97% high-opacity paper card; TRANSLUCENT: ~86-88% translucent glass card blending with wallpaper
        val cardFillAlpha = if (isTranslucent) {
            if (isDark) 0xDC else 0xE0
        } else {
            if (isDark) 0xF5 else 0xF7
        }
        val spotlightFillAlpha = if (isTranslucent) {
            if (isDark) 0xD9 else 0xE6
        } else {
            if (isDark) 0xF5 else 0xFC
        }
        val cardBorderAlpha = if (isTranslucent) {
            if (isDark) 0x6E else 0x8A
        } else {
            if (isDark) 0x54 else 0x78
        }

        val cardFill = ColorUtils.setAlphaComponent(surfaceBase, cardFillAlpha)
        val cardBorder = ColorUtils.setAlphaComponent(outlineVariant, cardBorderAlpha)
        val spotlightFill = ColorUtils.setAlphaComponent(spotlightBase, spotlightFillAlpha)
        val spotlightBorder = ColorUtils.setAlphaComponent(
            outlineVariant,
            if (isDark) 0x36 else 0x4D
        )
        val addBtnBg = ColorUtils.setAlphaComponent(accent, if (isDark) 0x30 else 0x1F)
        val addBtnBorder = ColorUtils.setAlphaComponent(accent, if (isDark) 0x52 else 0x3D)
        val checkSpotlightTint = ColorUtils.setAlphaComponent(accent, if (isDark) 0xEB else 0xE6)
        val checkRowTint = ColorUtils.setAlphaComponent(secondaryText, if (isDark) 0xD0 else 0xC2)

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
            addBtnBorderArgb = addBtnBorder,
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

    /**
     * Renders a soft translucent circular badge bitmap (avoiding OEM RemoteViews vector tint bugs
     * that can turn tinted white circles into harsh opaque white dots).
     */
    fun renderCircleButtonBitmap(
        sizeDp: Int = 28,
        fillArgb: Int,
        strokeArgb: Int,
        strokeWidthDp: Float = 1f
    ): Bitmap {
        val scale = 3f
        val sizePx = (sizeDp.coerceIn(20, 48) * scale).toInt()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val strokePx = (strokeWidthDp * scale).coerceAtLeast(1.5f)
        val radius = sizePx / 2f - strokePx / 2f
        val center = sizePx / 2f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillArgb
        }
        canvas.drawCircle(center, center, radius, fillPaint)

        if ((strokeArgb ushr 24) > 0) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = strokeArgb
            }
            canvas.drawCircle(center, center, radius, strokePaint)
        }
        return bitmap
    }

    /**
     * Renders a crisp theme-colored outline '+' glyph bitmap for the widget quick-add button.
     */
    fun renderPlusIconBitmap(
        sizeDp: Int = 15,
        strokeArgb: Int
    ): Bitmap {
        val scale = 3f
        val sizePx = (sizeDp.coerceIn(12, 32) * scale).toInt()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.8f * scale).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
            color = strokeArgb
        }
        val pad = sizePx * 0.22f
        val mid = sizePx / 2f
        canvas.drawLine(pad, mid, sizePx - pad, mid, paint)
        canvas.drawLine(mid, pad, mid, sizePx - pad, paint)
        return bitmap
    }
}

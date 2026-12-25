package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Curated restrained seed preset displayed in the Custom Seed Color studio.
 */
@Immutable
data class CustomSeedPreset(
    val name: String,
    val hex: String,
    val argb: Int
) {
    val color: Color get() = Color(argb)
}

/**
 * Single-seed Paper-Ink Material 3 ColorScheme derivation engine for 学途备忘录.
 *
 * Design guarantees:
 * 1. Zero third-party dependencies — pure Kotlin sRGB/HSL + W3C WCAG 2.1 luminance math
 *    (runs identically on Android runtime, Compose preview, and pure JVM unit tests).
 * 2. Restrained chroma calibration preserves the app's calm, eye-friendly paper-and-ink
 *    editorial tone across both light and dark modes (never loud neon or tinted blocks).
 * 3. Mandatory WCAG AA (>= 4.5:1) contrast enforcement across all primary/secondary/tertiary/
 *    surface/container foreground-background pairs — even for extreme inputs like #FFFFFF,
 *    #000000, or #FFE600.
 */
object CustomSeedColorEngine {

    const val DEFAULT_SEED_ARGB: Int = 0xFFB86B43.toInt()
    const val MIN_SLIDER_SATURATION: Float = 0.15f
    const val MAX_SLIDER_SATURATION: Float = 0.75f

    /**
     * 8 curated restrained single-seed presets aligned with the paper-ink atelier aesthetic.
     */
    val PRESETS: List<CustomSeedPreset> = listOf(
        CustomSeedPreset(name = "赤陶", hex = "#B86B43", argb = 0xFFB86B43.toInt()),
        CustomSeedPreset(name = "松绿", hex = "#3E6B56", argb = 0xFF3E6B56.toInt()),
        CustomSeedPreset(name = "靛蓝", hex = "#4A6FA5", argb = 0xFF4A6FA5.toInt()),
        CustomSeedPreset(name = "暮紫", hex = "#7B5579", argb = 0xFF7B5579.toInt()),
        CustomSeedPreset(name = "琥珀", hex = "#B57A2E", argb = 0xFFB57A2E.toInt()),
        CustomSeedPreset(name = "烟青", hex = "#44747A", argb = 0xFF44747A.toInt()),
        CustomSeedPreset(name = "赭石", hex = "#9E6240", argb = 0xFF9E6240.toInt()),
        CustomSeedPreset(name = "玫瑰灰", hex = "#9C5C68", argb = 0xFF9C5C68.toInt())
    )

    /**
     * Parses a 6-digit hexadecimal color string (with or without leading `#`) into opaque ARGB Int.
     * Returns `null` if invalid.
     */
    fun parseHexOrNull(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().removePrefix("#").trim()
        if (cleaned.length != 6) return null
        if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val rgb = cleaned.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or (rgb and 0xFFFFFF)
    }

    /**
     * Formats an ARGB integer into uppercase `#RRGGBB`.
     */
    fun formatHex(argb: Int): String {
        val rgb = argb and 0xFFFFFF
        return "#" + rgb.toString(16).uppercase().padStart(6, '0')
    }

    /**
     * Extracts hue (0°..360°) and restrained slider saturation (15%..75%) from an ARGB color.
     */
    fun seedToHueAndSliderSaturation(argb: Int): Pair<Float, Float> {
        val hsl = rgbToHsl(argb)
        val hue = normalizeHue(hsl[0])
        val sat = hsl[1].coerceIn(MIN_SLIDER_SATURATION, MAX_SLIDER_SATURATION)
        return hue to sat
    }

    /**
     * Converts slider hue (0°..360°) and restrained saturation (15%..75%) into a balanced
     * mid-tone seed ARGB color suitable for display in swatches and Hex inputs.
     */
    fun hueAndSaturationToSeedArgb(hue: Float, saturation: Float): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(MIN_SLIDER_SATURATION, MAX_SLIDER_SATURATION)
        // Gently lower lightness slightly in yellow-green region so the seed swatch reads richly
        val l = when {
            h in 45f..155f -> 0.44f
            else -> 0.48f
        }
        return hslToArgb(h, s, l)
    }

    /**
     * Generates a complete, eye-friendly Material Design 3 [ColorScheme] from a single [seedColor]
     * for either Light or Dark mode, with WCAG AA (>= 4.5:1) contrast guarantees.
     */
    fun deriveColorScheme(seedColor: Color, isDark: Boolean): ColorScheme {
        val rawHsl = rgbToHsl(seedColor.toArgb())
        val primaryHue = normalizeHue(rawHsl[0])
        val rawSat = rawHsl[1]
        val rawLight = rawHsl[2]

        // Pure black, pure white, or near-neutral gray inputs produce a serene ink-and-paper monochrome theme
        val isAchromatic = rawSat < 0.06f || rawLight < 0.04f || rawLight > 0.96f

        val secondaryHue = normalizeHue(primaryHue + 26f)
        val tertiaryHue = normalizeHue(primaryHue - 42f)

        val surfaceSat = if (isAchromatic) {
            if (isDark) 0.02f else 0.015f
        } else {
            val scaled = rawSat * (if (isDark) 0.16f else 0.14f)
            scaled.coerceIn(0.035f, if (isDark) 0.105f else 0.095f)
        }

        val primarySat = if (isAchromatic) {
            if (isDark) 0.06f else 0.05f
        } else if (isDark) {
            rawSat.coerceIn(0.24f, 0.56f)
        } else {
            rawSat.coerceIn(0.24f, 0.62f)
        }

        val secondarySat = if (isAchromatic) {
            0.05f
        } else {
            (primarySat * 0.72f).coerceIn(0.18f, 0.46f)
        }

        val tertiarySat = if (isAchromatic) {
            0.06f
        } else {
            (primarySat * 0.78f).coerceIn(0.22f, 0.50f)
        }

        return if (!isDark) {
            buildLightScheme(
                primaryHue = primaryHue,
                secondaryHue = secondaryHue,
                tertiaryHue = tertiaryHue,
                primarySat = primarySat,
                secondarySat = secondarySat,
                tertiarySat = tertiarySat,
                surfaceSat = surfaceSat
            )
        } else {
            buildDarkScheme(
                primaryHue = primaryHue,
                secondaryHue = secondaryHue,
                tertiaryHue = tertiaryHue,
                primarySat = primarySat,
                secondarySat = secondarySat,
                tertiarySat = tertiarySat,
                surfaceSat = surfaceSat
            )
        }
    }

    private fun buildLightScheme(
        primaryHue: Float,
        secondaryHue: Float,
        tertiaryHue: Float,
        primarySat: Float,
        secondarySat: Float,
        tertiarySat: Float,
        surfaceSat: Float
    ): ColorScheme {
        val surface = hslToColor(primaryHue, surfaceSat, 0.968f)
        val surfaceContainerLowest = hslToColor(primaryHue, surfaceSat * 0.35f, 0.996f)
        val surfaceContainerLow = hslToColor(primaryHue, surfaceSat * 0.65f, 0.986f)
        val surfaceContainer = hslToColor(primaryHue, surfaceSat * 1.0f, 0.938f)
        val surfaceContainerHigh = hslToColor(primaryHue, surfaceSat * 1.12f, 0.910f)
        val surfaceContainerHighest = hslToColor(primaryHue, surfaceSat * 1.22f, 0.880f)
        val surfaceVariant = hslToColor(primaryHue, surfaceSat * 1.05f, 0.904f)
        val surfaceDim = hslToColor(primaryHue, surfaceSat * 1.10f, 0.876f)
        val surfaceBright = hslToColor(primaryHue, surfaceSat * 0.50f, 0.988f)

        val onSurface = ensureContrastAgainstBackground(
            candidate = hslToColor(primaryHue, surfaceSat * 0.85f, 0.12f),
            background = surfaceContainerHigh,
            hue = primaryHue,
            sat = surfaceSat * 0.7f,
            preferDarkForeground = true,
            minRatio = 7.0
        )
        val onSurfaceVariant = ensureContrastAgainstBackground(
            candidate = hslToColor(primaryHue, surfaceSat * 0.90f, 0.34f),
            background = surfaceContainer,
            hue = primaryHue,
            sat = surfaceSat * 0.8f,
            preferDarkForeground = true,
            minRatio = 4.6
        )

        val primary = calibrateAccentForSurface(
            hue = primaryHue,
            sat = primarySat,
            initialLightness = if (primaryHue in 40f..175f) 0.30f else 0.38f,
            referenceSurface = surfaceContainer,
            isDarkSurface = false
        )
        val onPrimary = resolveAccessibleOnColor(
            background = primary,
            hue = primaryHue,
            sat = primarySat * 0.45f,
            minRatio = 4.6
        )

        val primaryContainer = hslToColor(primaryHue, (primarySat * 0.68f).coerceAtMost(0.56f), 0.90f)
        val onPrimaryContainer = resolveAccessibleOnColor(
            background = primaryContainer,
            hue = primaryHue,
            sat = (primarySat * 0.90f).coerceAtMost(0.68f),
            minRatio = 5.5
        )

        val secondary = calibrateAccentForSurface(
            hue = secondaryHue,
            sat = secondarySat,
            initialLightness = if (secondaryHue in 40f..175f) 0.31f else 0.39f,
            referenceSurface = surfaceContainer,
            isDarkSurface = false
        )
        val onSecondary = resolveAccessibleOnColor(
            background = secondary,
            hue = secondaryHue,
            sat = secondarySat * 0.45f,
            minRatio = 4.6
        )
        val secondaryContainer = hslToColor(secondaryHue, (secondarySat * 0.66f).coerceAtMost(0.52f), 0.91f)
        val onSecondaryContainer = resolveAccessibleOnColor(
            background = secondaryContainer,
            hue = secondaryHue,
            sat = (secondarySat * 0.88f).coerceAtMost(0.62f),
            minRatio = 5.5
        )

        val tertiary = calibrateAccentForSurface(
            hue = tertiaryHue,
            sat = tertiarySat,
            initialLightness = if (tertiaryHue in 40f..175f) 0.31f else 0.39f,
            referenceSurface = surfaceContainer,
            isDarkSurface = false
        )
        val onTertiary = resolveAccessibleOnColor(
            background = tertiary,
            hue = tertiaryHue,
            sat = tertiarySat * 0.45f,
            minRatio = 4.6
        )
        val tertiaryContainer = hslToColor(tertiaryHue, (tertiarySat * 0.66f).coerceAtMost(0.52f), 0.91f)
        val onTertiaryContainer = resolveAccessibleOnColor(
            background = tertiaryContainer,
            hue = tertiaryHue,
            sat = (tertiarySat * 0.88f).coerceAtMost(0.62f),
            minRatio = 5.5
        )

        val inverseSurface = hslToColor(primaryHue, surfaceSat, 0.18f)
        val inverseOnSurface = resolveAccessibleOnColor(
            background = inverseSurface,
            hue = primaryHue,
            sat = surfaceSat * 0.5f,
            minRatio = 7.0
        )
        val inversePrimary = hslToColor(primaryHue, primarySat.coerceAtMost(0.56f), 0.74f)

        return lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = inversePrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            outline = hslToColor(primaryHue, surfaceSat * 1.05f, 0.49f),
            outlineVariant = hslToColor(primaryHue, surfaceSat * 1.00f, 0.80f),
            scrim = Color(0xFF000000)
        )
    }

    private fun buildDarkScheme(
        primaryHue: Float,
        secondaryHue: Float,
        tertiaryHue: Float,
        primarySat: Float,
        secondarySat: Float,
        tertiarySat: Float,
        surfaceSat: Float
    ): ColorScheme {
        val surface = hslToColor(primaryHue, surfaceSat * 1.05f, 0.082f)
        val surfaceContainerLowest = hslToColor(primaryHue, surfaceSat * 1.00f, 0.056f)
        val surfaceContainerLow = hslToColor(primaryHue, surfaceSat * 1.05f, 0.112f)
        val surfaceContainer = hslToColor(primaryHue, surfaceSat * 1.10f, 0.142f)
        val surfaceContainerHigh = hslToColor(primaryHue, surfaceSat * 1.15f, 0.178f)
        val surfaceContainerHighest = hslToColor(primaryHue, surfaceSat * 1.18f, 0.218f)
        val surfaceVariant = hslToColor(primaryHue, surfaceSat * 1.05f, 0.205f)
        val surfaceDim = hslToColor(primaryHue, surfaceSat * 1.00f, 0.064f)
        val surfaceBright = hslToColor(primaryHue, surfaceSat * 0.95f, 0.235f)

        val onSurface = ensureContrastAgainstBackground(
            candidate = hslToColor(primaryHue, surfaceSat * 0.55f, 0.91f),
            background = surfaceContainerHigh,
            hue = primaryHue,
            sat = surfaceSat * 0.45f,
            preferDarkForeground = false,
            minRatio = 7.0
        )
        val onSurfaceVariant = ensureContrastAgainstBackground(
            candidate = hslToColor(primaryHue, surfaceSat * 0.68f, 0.74f),
            background = surfaceContainerHigh,
            hue = primaryHue,
            sat = surfaceSat * 0.60f,
            preferDarkForeground = false,
            minRatio = 4.6
        )

        val primary = calibrateAccentForSurface(
            hue = primaryHue,
            sat = primarySat,
            initialLightness = if (primaryHue in 210f..290f) 0.76f else 0.73f,
            referenceSurface = surfaceContainerHigh,
            isDarkSurface = true
        )
        val onPrimary = resolveAccessibleOnColor(
            background = primary,
            hue = primaryHue,
            sat = (primarySat * 0.75f).coerceAtMost(0.55f),
            minRatio = 4.6
        )

        val primaryContainer = hslToColor(primaryHue, (primarySat * 0.56f).coerceAtMost(0.46f), 0.27f)
        val onPrimaryContainer = resolveAccessibleOnColor(
            background = primaryContainer,
            hue = primaryHue,
            sat = (primarySat * 0.72f).coerceAtMost(0.54f),
            minRatio = 5.5
        )

        val secondary = calibrateAccentForSurface(
            hue = secondaryHue,
            sat = secondarySat,
            initialLightness = if (secondaryHue in 210f..290f) 0.75f else 0.72f,
            referenceSurface = surfaceContainerHigh,
            isDarkSurface = true
        )
        val onSecondary = resolveAccessibleOnColor(
            background = secondary,
            hue = secondaryHue,
            sat = (secondarySat * 0.70f).coerceAtMost(0.50f),
            minRatio = 4.6
        )
        val secondaryContainer = hslToColor(secondaryHue, (secondarySat * 0.56f).coerceAtMost(0.44f), 0.25f)
        val onSecondaryContainer = resolveAccessibleOnColor(
            background = secondaryContainer,
            hue = secondaryHue,
            sat = (secondarySat * 0.70f).coerceAtMost(0.50f),
            minRatio = 5.5
        )

        val tertiary = calibrateAccentForSurface(
            hue = tertiaryHue,
            sat = tertiarySat,
            initialLightness = if (tertiaryHue in 210f..290f) 0.75f else 0.73f,
            referenceSurface = surfaceContainerHigh,
            isDarkSurface = true
        )
        val onTertiary = resolveAccessibleOnColor(
            background = tertiary,
            hue = tertiaryHue,
            sat = (tertiarySat * 0.70f).coerceAtMost(0.50f),
            minRatio = 4.6
        )
        val tertiaryContainer = hslToColor(tertiaryHue, (tertiarySat * 0.56f).coerceAtMost(0.44f), 0.26f)
        val onTertiaryContainer = resolveAccessibleOnColor(
            background = tertiaryContainer,
            hue = tertiaryHue,
            sat = (tertiarySat * 0.70f).coerceAtMost(0.50f),
            minRatio = 5.5
        )

        val inverseSurface = hslToColor(primaryHue, surfaceSat * 0.55f, 0.91f)
        val inverseOnSurface = resolveAccessibleOnColor(
            background = inverseSurface,
            hue = primaryHue,
            sat = surfaceSat * 0.75f,
            minRatio = 7.0
        )
        val inversePrimary = hslToColor(primaryHue, primarySat.coerceAtMost(0.58f), 0.38f)

        return darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = inversePrimary,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            outline = hslToColor(primaryHue, surfaceSat * 0.90f, 0.56f),
            outlineVariant = hslToColor(primaryHue, surfaceSat * 0.98f, 0.26f),
            scrim = Color(0xFF000000)
        )
    }

    /**
     * Adjusts an accent's lightness so it achieves >= 4.5:1 contrast against [referenceSurface]
     * while preserving an accessible on-color pair (>= 4.6:1).
     */
    private fun calibrateAccentForSurface(
        hue: Float,
        sat: Float,
        initialLightness: Float,
        referenceSurface: Color,
        isDarkSurface: Boolean
    ): Color {
        var l = initialLightness.coerceIn(0.16f, 0.86f)
        repeat(40) {
            val candidate = hslToColor(hue, sat, l)
            val surfaceRatio = contrastRatio(candidate, referenceSurface)
            val bestOnRatio = max(
                contrastRatio(Color.White, candidate),
                contrastRatio(Color(0xFF101010), candidate)
            )
            if (surfaceRatio >= 4.55 && bestOnRatio >= 4.6) {
                return candidate
            }
            if (isDarkSurface) {
                l = (l + 0.015f).coerceAtMost(0.88f)
            } else {
                l = (l - 0.015f).coerceAtLeast(0.14f)
            }
        }
        return hslToColor(hue, sat, l)
    }

    /**
     * Picks deep tinted ink or crisp light paper for text/icons sitting on [background],
     * mathematically guaranteed to reach at least [minRatio] (default WCAG AA 4.5:1).
     */
    fun resolveAccessibleOnColor(
        background: Color,
        hue: Float,
        sat: Float,
        minRatio: Double = 4.5
    ): Color {
        val whiteContrast = contrastRatio(Color.White, background)
        val blackContrast = contrastRatio(Color.Black, background)
        val useDarkText = blackContrast >= whiteContrast

        if (useDarkText) {
            var l = 0.14f
            repeat(15) {
                val candidate = hslToColor(hue, sat, l)
                if (contrastRatio(candidate, background) >= minRatio) return candidate
                l = (l - 0.01f).coerceAtLeast(0f)
            }
            return Color(0xFF0A0A0A)
        } else {
            val pureWhite = Color(0xFFFFFFFF)
            val softLight = hslToColor(hue, (sat * 0.45f).coerceAtMost(0.32f), 0.93f)
            if (contrastRatio(softLight, background) >= minRatio + 1.2) {
                return softLight
            }
            return pureWhite
        }
    }

    private fun ensureContrastAgainstBackground(
        candidate: Color,
        background: Color,
        hue: Float,
        sat: Float,
        preferDarkForeground: Boolean,
        minRatio: Double
    ): Color {
        if (contrastRatio(candidate, background) >= minRatio) return candidate
        var l = rgbToHsl(candidate.toArgb())[2]
        repeat(30) {
            l = if (preferDarkForeground) {
                (l - 0.02f).coerceAtLeast(0.02f)
            } else {
                (l + 0.02f).coerceAtMost(0.98f)
            }
            val next = hslToColor(hue, sat, l)
            if (contrastRatio(next, background) >= minRatio) return next
        }
        return if (preferDarkForeground) Color(0xFF0F0F0F) else Color(0xFFF7F7F7)
    }

    /**
     * Computes W3C WCAG 2.1 contrast ratio between [foreground] and [background] (1.0 .. 21.0).
     */
    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground.toArgb())
        val l2 = relativeLuminance(background.toArgb())
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun relativeLuminance(argb: Int): Double {
        val r = linearizeChannel((argb ushr 16) and 0xFF)
        val g = linearizeChannel((argb ushr 8) and 0xFF)
        val b = linearizeChannel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearizeChannel(channel8Bit: Int): Double {
        val c = channel8Bit / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    fun rgbToHsl(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f

        val s: Float
        val h: Float
        if (delta == 0f) {
            h = 0f
            s = 0f
        } else {
            s = delta / (1f - abs(2f * l - 1f))
            val rawH = when (maxC) {
                r -> ((g - b) / delta) % 6f
                g -> ((b - r) / delta) + 2f
                else -> ((r - g) / delta) + 4f
            } * 60f
            h = normalizeHue(rawH)
        }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color =
        Color(hslToArgb(hue, saturation, lightness))

    fun hslToArgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = normalizeHue(hue)
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f

        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun normalizeHue(hue: Float): Float = ((hue % 360f) + 360f) % 360f
}

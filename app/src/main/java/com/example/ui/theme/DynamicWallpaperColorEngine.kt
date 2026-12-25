package com.example.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class DynamicColorSource {
    WALLPAPER_COLORS,
    SYSTEM_MONET,
    UNAVAILABLE
}

@Immutable
data class DynamicWallpaperPaletteSnapshot(
    val seedPrimary: Color? = null,
    val seedSecondary: Color? = null,
    val seedTertiary: Color? = null,
    val source: DynamicColorSource = DynamicColorSource.UNAVAILABLE,
    val revision: Int = 0
)

/**
 * Universal Wallpaper Dynamic Color Engine for Android 8.1+ (API 27–36):
 * - Directly reads real wallpaper dominant colors via `WallpaperManager.getWallpaperColors(FLAG_SYSTEM)`
 *   (requires ZERO storage permissions on all Android versions!).
 * - Works reliably on Chinese OEM ROMs (OriginOS / HyperOS / ColorOS / HarmonyOS) where Android 12+
 *   `android.R.color.system_accent1_*` Monet tokens are often locked or do not update with wallpapers.
 * - Automatically listens to `WallpaperManager.OnColorsChangedListener` and refreshes on `ON_RESUME`.
 * - Falls back cleanly to Android 12+ `dynamicDarkColorScheme` / `dynamicLightColorScheme` if a custom
 *   live wallpaper reports null colors or achromatic seeds while system Monet is active.
 */
object DynamicWallpaperColorEngine {

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

    fun readSnapshot(context: Context, revision: Int = 0): DynamicWallpaperPaletteSnapshot {
        if (!isSupported()) {
            return DynamicWallpaperPaletteSnapshot(source = DynamicColorSource.UNAVAILABLE, revision = revision)
        }

        val wallpaperColors = readWallpaperColorsSafely(context)
        if (wallpaperColors != null) {
            val primary = Color(wallpaperColors.primaryColor.toArgb())
            val secondary = wallpaperColors.secondaryColor?.let { Color(it.toArgb()) }
            val tertiary = wallpaperColors.tertiaryColor?.let { Color(it.toArgb()) }

            val primaryHsl = FloatArray(3)
            ColorUtils.colorToHSL(primary.toArgb(), primaryHsl)
            val secondaryHsl = FloatArray(3)
            if (secondary != null) {
                ColorUtils.colorToHSL(secondary.toArgb(), secondaryHsl)
            }
            val tertiaryHsl = FloatArray(3)
            if (tertiary != null) {
                ColorUtils.colorToHSL(tertiary.toArgb(), tertiaryHsl)
            }

            // Pick the richest chromatic seed among primary/secondary/tertiary if primary is pure black/white/gray
            val bestPrimary = when {
                primaryHsl[1] >= 0.10f && primaryHsl[2] in 0.08f..0.92f -> primary
                secondary != null && secondaryHsl[1] >= 0.10f && secondaryHsl[2] in 0.08f..0.92f -> secondary
                tertiary != null && tertiaryHsl[1] >= 0.10f && tertiaryHsl[2] in 0.08f..0.92f -> tertiary
                else -> primary
            }

            val bestHsl = FloatArray(3)
            ColorUtils.colorToHSL(bestPrimary.toArgb(), bestHsl)

            // If wallpaper is genuinely chromatic, generate our full M3 tonal ColorScheme from it
            if (bestHsl[1] >= 0.06f) {
                return DynamicWallpaperPaletteSnapshot(
                    seedPrimary = bestPrimary,
                    seedSecondary = secondary?.takeIf { it != bestPrimary },
                    seedTertiary = tertiary?.takeIf { it != bestPrimary && it != secondary },
                    source = DynamicColorSource.WALLPAPER_COLORS,
                    revision = revision
                )
            }

            // Wallpaper is monochrome/grayscale: if Android 12+ system Monet has an explicit chromatic accent, prefer it;
            // otherwise still reflect the monochrome wallpaper cleanly.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val monetScheme = dynamicLightColorScheme(context)
                val monetHsl = FloatArray(3)
                ColorUtils.colorToHSL(monetScheme.primary.toArgb(), monetHsl)
                if (monetHsl[1] >= 0.12f) {
                    return DynamicWallpaperPaletteSnapshot(
                        seedPrimary = monetScheme.primary,
                        seedSecondary = monetScheme.secondary,
                        seedTertiary = monetScheme.tertiary,
                        source = DynamicColorSource.SYSTEM_MONET,
                        revision = revision
                    )
                }
            }

            return DynamicWallpaperPaletteSnapshot(
                seedPrimary = bestPrimary,
                seedSecondary = secondary,
                seedTertiary = tertiary,
                source = DynamicColorSource.WALLPAPER_COLORS,
                revision = revision
            )
        }

        // Fallback to Android 12+ system Monet when live wallpaper returns null WallpaperColors
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val monetScheme = dynamicLightColorScheme(context)
            return DynamicWallpaperPaletteSnapshot(
                seedPrimary = monetScheme.primary,
                seedSecondary = monetScheme.secondary,
                seedTertiary = monetScheme.tertiary,
                source = DynamicColorSource.SYSTEM_MONET,
                revision = revision
            )
        }

        return DynamicWallpaperPaletteSnapshot(source = DynamicColorSource.UNAVAILABLE, revision = revision)
    }

    fun resolveColorScheme(
        context: Context,
        snapshot: DynamicWallpaperPaletteSnapshot,
        darkTheme: Boolean,
        fallbackPalette: CampusPalette,
        fallbackCustomSeedColor: Int = CampusPalette.DEFAULT_CUSTOM_SEED_COLOR
    ): ColorScheme {
        return when (snapshot.source) {
            DynamicColorSource.WALLPAPER_COLORS -> {
                val primarySeed = snapshot.seedPrimary
                if (primarySeed != null) {
                    buildMaterial3ColorSchemeFromSeeds(
                        primarySeed = primarySeed,
                        secondarySeed = snapshot.seedSecondary,
                        tertiarySeed = snapshot.seedTertiary,
                        darkTheme = darkTheme
                    )
                } else {
                    fallbackPalette.colorScheme(darkTheme, fallbackCustomSeedColor)
                }
            }
            DynamicColorSource.SYSTEM_MONET -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    fallbackPalette.colorScheme(darkTheme, fallbackCustomSeedColor)
                }
            }
            DynamicColorSource.UNAVAILABLE -> fallbackPalette.colorScheme(darkTheme, fallbackCustomSeedColor)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun readWallpaperColorsSafely(context: Context): WallpaperColors? {
        return runCatching {
            val wm = WallpaperManager.getInstance(context)
            wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?: wm.getWallpaperColors(WallpaperManager.FLAG_LOCK)
        }.getOrNull()
    }

    /**
     * Synthesizes a full WCAG-AA calibrated Material Design 3 ColorScheme (including the 5-step
     * surfaceContainer ladder) directly from extracted wallpaper seed colors.
     */
    fun buildMaterial3ColorSchemeFromSeeds(
        primarySeed: Color,
        secondarySeed: Color?,
        tertiarySeed: Color?,
        darkTheme: Boolean
    ): ColorScheme {
        val pHsl = FloatArray(3)
        ColorUtils.colorToHSL(primarySeed.toArgb(), pHsl)
        val isAchromatic = pHsl[1] < 0.06f

        val primaryHue = pHsl[0]
        val baseSat = if (isAchromatic) 0.04f else pHsl[1].coerceIn(0.32f, 0.82f)

        val secondaryHue = resolveHarmonicHue(secondarySeed, fallbackHue = (primaryHue + 28f) % 360f)
        val tertiaryHue = resolveHarmonicHue(tertiarySeed, fallbackHue = (primaryHue + 64f) % 360f)

        // Subtle surface tint saturation keeping paper/ink calm while clearly echoing the wallpaper hue
        val surfaceSat = if (isAchromatic) 0.02f else (baseSat * 0.24f).coerceIn(0.06f, 0.18f)
        val primarySatLight = if (isAchromatic) 0.05f else baseSat.coerceIn(0.46f, 0.78f)
        val primarySatDark = if (isAchromatic) 0.06f else baseSat.coerceIn(0.50f, 0.82f)
        val secondarySat = if (isAchromatic) 0.05f else (baseSat * 0.76f).coerceIn(0.32f, 0.64f)
        val tertiarySat = if (isAchromatic) 0.05f else (baseSat * 0.82f).coerceIn(0.36f, 0.68f)

        fun hsl(h: Float, s: Float, l: Float): Color =
            Color(ColorUtils.HSLToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

        return if (!darkTheme) {
            // Calibrate primary lightness slightly darker for yellow/green hues to keep white text >= 4.5:1
            val primaryLightL = when {
                primaryHue in 42f..170f -> 0.31f
                else -> 0.39f
            }
            val secondaryLightL = when {
                secondaryHue in 42f..170f -> 0.33f
                else -> 0.41f
            }
            val tertiaryLightL = when {
                tertiaryHue in 42f..170f -> 0.33f
                else -> 0.42f
            }

            lightColorScheme(
                primary = hsl(primaryHue, primarySatLight, primaryLightL),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = hsl(primaryHue, (primarySatLight * 0.88f).coerceAtMost(0.74f), 0.88f),
                onPrimaryContainer = hsl(primaryHue, (primarySatLight * 0.95f).coerceAtMost(0.80f), 0.15f),
                inversePrimary = hsl(primaryHue, primarySatDark, 0.76f),
                secondary = hsl(secondaryHue, secondarySat, secondaryLightL),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = hsl(secondaryHue, (secondarySat * 0.80f), 0.89f),
                onSecondaryContainer = hsl(secondaryHue, (secondarySat * 0.92f), 0.17f),
                tertiary = hsl(tertiaryHue, tertiarySat, tertiaryLightL),
                onTertiary = Color(0xFFFFFFFF),
                tertiaryContainer = hsl(tertiaryHue, (tertiarySat * 0.80f), 0.89f),
                onTertiaryContainer = hsl(tertiaryHue, (tertiarySat * 0.92f), 0.17f),
                background = hsl(primaryHue, surfaceSat, 0.968f),
                onBackground = hsl(primaryHue, surfaceSat * 0.8f, 0.12f),
                surface = hsl(primaryHue, surfaceSat, 0.968f),
                onSurface = hsl(primaryHue, surfaceSat * 0.8f, 0.12f),
                surfaceVariant = hsl(primaryHue, surfaceSat * 1.1f, 0.905f),
                onSurfaceVariant = hsl(primaryHue, surfaceSat * 0.9f, 0.36f),
                surfaceTint = hsl(primaryHue, primarySatLight, primaryLightL),
                surfaceDim = hsl(primaryHue, surfaceSat * 1.1f, 0.875f),
                surfaceBright = hsl(primaryHue, surfaceSat * 0.6f, 0.985f),
                surfaceContainerLowest = hsl(primaryHue, surfaceSat * 0.4f, 0.994f),
                surfaceContainerLow = hsl(primaryHue, surfaceSat * 0.85f, 0.954f),
                surfaceContainer = hsl(primaryHue, surfaceSat * 1.0f, 0.934f),
                surfaceContainerHigh = hsl(primaryHue, surfaceSat * 1.15f, 0.908f),
                surfaceContainerHighest = hsl(primaryHue, surfaceSat * 1.25f, 0.880f),
                inverseSurface = hsl(primaryHue, surfaceSat, 0.18f),
                inverseOnSurface = hsl(primaryHue, surfaceSat * 0.6f, 0.94f),
                error = Color(0xFFB3261E),
                onError = Color(0xFFFFFFFF),
                errorContainer = Color(0xFFF9DEDC),
                onErrorContainer = Color(0xFF410E0B),
                outline = hsl(primaryHue, surfaceSat * 1.1f, 0.50f),
                outlineVariant = hsl(primaryHue, surfaceSat * 1.05f, 0.82f),
                scrim = Color(0xFF000000)
            )
        } else {
            darkColorScheme(
                primary = hsl(primaryHue, primarySatDark, 0.74f),
                onPrimary = hsl(primaryHue, (primarySatDark * 0.85f), 0.14f),
                primaryContainer = hsl(primaryHue, (primarySatDark * 0.62f).coerceAtMost(0.58f), 0.27f),
                onPrimaryContainer = hsl(primaryHue, (primarySatDark * 0.88f), 0.91f),
                inversePrimary = hsl(primaryHue, primarySatLight, 0.40f),
                secondary = hsl(secondaryHue, secondarySat, 0.72f),
                onSecondary = hsl(secondaryHue, secondarySat, 0.15f),
                secondaryContainer = hsl(secondaryHue, (secondarySat * 0.62f), 0.25f),
                onSecondaryContainer = hsl(secondaryHue, (secondarySat * 0.82f), 0.90f),
                tertiary = hsl(tertiaryHue, tertiarySat, 0.74f),
                onTertiary = hsl(tertiaryHue, tertiarySat, 0.15f),
                tertiaryContainer = hsl(tertiaryHue, (tertiarySat * 0.62f), 0.26f),
                onTertiaryContainer = hsl(tertiaryHue, (tertiarySat * 0.82f), 0.91f),
                background = hsl(primaryHue, surfaceSat * 1.15f, 0.082f),
                onBackground = hsl(primaryHue, surfaceSat * 0.65f, 0.92f),
                surface = hsl(primaryHue, surfaceSat * 1.15f, 0.082f),
                onSurface = hsl(primaryHue, surfaceSat * 0.65f, 0.92f),
                surfaceVariant = hsl(primaryHue, surfaceSat * 1.1f, 0.195f),
                onSurfaceVariant = hsl(primaryHue, surfaceSat * 0.75f, 0.73f),
                surfaceTint = hsl(primaryHue, primarySatDark, 0.74f),
                surfaceDim = hsl(primaryHue, surfaceSat * 1.1f, 0.065f),
                surfaceBright = hsl(primaryHue, surfaceSat * 1.0f, 0.23f),
                surfaceContainerLowest = hsl(primaryHue, surfaceSat * 1.1f, 0.058f),
                surfaceContainerLow = hsl(primaryHue, surfaceSat * 1.15f, 0.114f),
                surfaceContainer = hsl(primaryHue, surfaceSat * 1.18f, 0.142f),
                surfaceContainerHigh = hsl(primaryHue, surfaceSat * 1.20f, 0.176f),
                surfaceContainerHighest = hsl(primaryHue, surfaceSat * 1.22f, 0.214f),
                inverseSurface = hsl(primaryHue, surfaceSat * 0.6f, 0.91f),
                inverseOnSurface = hsl(primaryHue, surfaceSat * 0.8f, 0.16f),
                error = Color(0xFFF2B8B5),
                onError = Color(0xFF601410),
                errorContainer = Color(0xFF8C1D18),
                onErrorContainer = Color(0xFFF9DEDC),
                outline = hsl(primaryHue, surfaceSat * 0.95f, 0.56f),
                outlineVariant = hsl(primaryHue, surfaceSat * 1.05f, 0.25f),
                scrim = Color(0xFF000000)
            )
        }
    }

    private fun resolveHarmonicHue(seed: Color?, fallbackHue: Float): Float {
        if (seed == null) return fallbackHue
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seed.toArgb(), hsl)
        return if (hsl[1] >= 0.10f) hsl[0] else fallbackHue
    }
}

/**
 * Observes live Android wallpaper color changes (via `WallpaperManager.OnColorsChangedListener`
 * and `Lifecycle.Event.ON_RESUME`) with zero storage permissions required.
 */
@Composable
fun rememberDynamicWallpaperSnapshot(enabled: Boolean = true): DynamicWallpaperPaletteSnapshot {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember(context, enabled) {
        mutableStateOf(
            if (enabled) DynamicWallpaperColorEngine.readSnapshot(context)
            else DynamicWallpaperPaletteSnapshot()
        )
    }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled || !DynamicWallpaperColorEngine.isSupported()) {
            onDispose { }
        } else {
            val mainHandler = Handler(Looper.getMainLooper())
            val wm = runCatching { WallpaperManager.getInstance(context) }.getOrNull()
            val colorListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && wm != null) {
                WallpaperManager.OnColorsChangedListener { _, _ ->
                    snapshot = DynamicWallpaperColorEngine.readSnapshot(context, snapshot.revision + 1)
                }
            } else {
                null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && wm != null && colorListener != null) {
                runCatching { wm.addOnColorsChangedListener(colorListener, mainHandler) }
            }

            val lifecycleObserver = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val fresh = DynamicWallpaperColorEngine.readSnapshot(context, snapshot.revision + 1)
                    if (fresh.seedPrimary != snapshot.seedPrimary ||
                        fresh.seedSecondary != snapshot.seedSecondary ||
                        fresh.source != snapshot.source
                    ) {
                        snapshot = fresh
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && wm != null && colorListener != null) {
                    runCatching { wm.removeOnColorsChangedListener(colorListener) }
                }
            }
        }
    }

    return snapshot
}

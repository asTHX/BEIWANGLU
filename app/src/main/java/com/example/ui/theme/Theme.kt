package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Authoritative Material Design 3 Theme Entry Point (03-Android-Compose/material-theme.md):
 * - Supports live Wallpaper Dynamic Color (Android 8.1+ via WallpaperManager.getWallpaperColors
 *   with Android 12+ Material You Monet fallback) and 6 curated Paper-Ink static palettes.
 * - Provides complete [CampusShapes], CJK-calibrated [Typography], [LocalSpacing],
 *   [LocalExtendedColors], and [LocalReducedMotion].
 * - Syncs edge-to-edge status & navigation bar light/dark icon contrast via WindowInsetsController.
 */
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    palette: CampusPalette = CampusPalette.WARM_PAPER,
    dynamicColor: Boolean = false,
    customSeedColor: Int = CampusPalette.DEFAULT_CUSTOM_SEED_COLOR,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val dynamicSnapshot = rememberDynamicWallpaperSnapshot(enabled = dynamicColor)

    val targetScheme = remember(dynamicColor, darkTheme, palette, customSeedColor, dynamicSnapshot) {
        if (dynamicColor && DynamicWallpaperColorEngine.isSupported()) {
            DynamicWallpaperColorEngine.resolveColorScheme(
                context = context,
                snapshot = dynamicSnapshot,
                darkTheme = darkTheme,
                fallbackPalette = palette,
                fallbackCustomSeedColor = customSeedColor
            )
        } else {
            palette.colorScheme(darkTheme = darkTheme, customSeedColorArgb = customSeedColor)
        }
    }

    val animatedScheme = animateColorSchemeSingleDriver(
        target = targetScheme,
        reducedMotion = reducedMotion
    )
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val spacing = remember { Spacing() }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalSpacing provides spacing,
        LocalExtendedColors provides extendedColors
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = Typography,
            shapes = CampusShapes,
            content = content
        )
    }
}

private fun colorSchemeKey(scheme: ColorScheme): List<ULong> = listOf(
    scheme.primary.value,
    scheme.primaryContainer.value,
    scheme.secondary.value,
    scheme.tertiary.value,
    scheme.surface.value,
    scheme.surfaceContainerLow.value,
    scheme.onSurface.value
)

/**
 * Single-driver ColorScheme transition replacing concurrent per-token animators.
 * Compares color token values (not ColorScheme reference identity) so theme updates fire once
 * cleanly without spurious restarts on recomposition.
 */
@Composable
private fun animateColorSchemeSingleDriver(
    target: ColorScheme,
    reducedMotion: Boolean
): ColorScheme {
    val targetKey = remember(target) { colorSchemeKey(target) }
    var fromScheme by remember { mutableStateOf(target) }
    var activeTarget by remember { mutableStateOf(target) }
    var activeKey by remember { mutableStateOf(targetKey) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(targetKey, reducedMotion) {
        if (targetKey == activeKey) return@LaunchedEffect
        val currentRendered = if (progress.value >= 0.999f) {
            activeTarget
        } else {
            lerpColorScheme(fromScheme, activeTarget, progress.value)
        }
        fromScheme = currentRendered
        activeTarget = target
        activeKey = targetKey
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 220,
                    easing = CampusMotion.StandardEasing
                )
            )
        }
    }

    val fraction = progress.value
    return if (fraction >= 0.999f || colorSchemeKey(fromScheme) == activeKey) {
        activeTarget
    } else {
        lerpColorScheme(fromScheme, activeTarget, fraction)
    }
}

private fun lerpColorScheme(from: ColorScheme, to: ColorScheme, fraction: Float): ColorScheme {
    val t = fraction.coerceIn(0f, 1f)
    return to.copy(
        primary = lerp(from.primary, to.primary, t),
        onPrimary = lerp(from.onPrimary, to.onPrimary, t),
        primaryContainer = lerp(from.primaryContainer, to.primaryContainer, t),
        onPrimaryContainer = lerp(from.onPrimaryContainer, to.onPrimaryContainer, t),
        inversePrimary = lerp(from.inversePrimary, to.inversePrimary, t),
        secondary = lerp(from.secondary, to.secondary, t),
        onSecondary = lerp(from.onSecondary, to.onSecondary, t),
        secondaryContainer = lerp(from.secondaryContainer, to.secondaryContainer, t),
        onSecondaryContainer = lerp(from.onSecondaryContainer, to.onSecondaryContainer, t),
        tertiary = lerp(from.tertiary, to.tertiary, t),
        onTertiary = lerp(from.onTertiary, to.onTertiary, t),
        tertiaryContainer = lerp(from.tertiaryContainer, to.tertiaryContainer, t),
        onTertiaryContainer = lerp(from.onTertiaryContainer, to.onTertiaryContainer, t),
        background = lerp(from.background, to.background, t),
        onBackground = lerp(from.onBackground, to.onBackground, t),
        surface = lerp(from.surface, to.surface, t),
        onSurface = lerp(from.onSurface, to.onSurface, t),
        surfaceVariant = lerp(from.surfaceVariant, to.surfaceVariant, t),
        onSurfaceVariant = lerp(from.onSurfaceVariant, to.onSurfaceVariant, t),
        surfaceDim = lerp(from.surfaceDim, to.surfaceDim, t),
        surfaceBright = lerp(from.surfaceBright, to.surfaceBright, t),
        surfaceContainerLowest = lerp(from.surfaceContainerLowest, to.surfaceContainerLowest, t),
        surfaceContainerLow = lerp(from.surfaceContainerLow, to.surfaceContainerLow, t),
        surfaceContainer = lerp(from.surfaceContainer, to.surfaceContainer, t),
        surfaceContainerHigh = lerp(from.surfaceContainerHigh, to.surfaceContainerHigh, t),
        surfaceContainerHighest = lerp(from.surfaceContainerHighest, to.surfaceContainerHighest, t),
        inverseSurface = lerp(from.inverseSurface, to.inverseSurface, t),
        inverseOnSurface = lerp(from.inverseOnSurface, to.inverseOnSurface, t),
        error = lerp(from.error, to.error, t),
        onError = lerp(from.onError, to.onError, t),
        errorContainer = lerp(from.errorContainer, to.errorContainer, t),
        onErrorContainer = lerp(from.onErrorContainer, to.onErrorContainer, t),
        outline = lerp(from.outline, to.outline, t),
        outlineVariant = lerp(from.outlineVariant, to.outlineVariant, t),
        scrim = lerp(from.scrim, to.scrim, t)
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

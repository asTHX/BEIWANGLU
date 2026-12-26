package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spatial rhythm tokens aligned with 4dp micro-grid & 8dp rhythm ([LocalSpacing]).
 */
object CampusSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 48.dp
}

/**
 * Unified Material 3 Expressive (M3E) Layout & Concentric Corner Tokens.
 * - Outer card radius 24.dp + 8.dp inset -> Inner radius 16.dp
 * - Compact card radius 20.dp + 8.dp inset -> Inner radius 12.dp
 */
object AtelierDimens {
    val ScreenHorizontalPadding: Dp = 16.dp
    val SheetHorizontalPadding: Dp = 16.dp
    val CardPadding: Dp = 16.dp
    val CardRadiusOuter: Dp = 24.dp
    val CardInsetPadding: Dp = 8.dp
    val CardRadiusInner: Dp = 16.dp
    val CompactCardRadiusOuter: Dp = 20.dp
    val CompactCardRadiusInner: Dp = 12.dp
    val TopBarMinHeight: Dp = 64.dp
    val TopBarActionSpacing: Dp = 4.dp
    val FadingEdgeWidth: Dp = 16.dp
}

/**
 * Corner radius scale aligned with Chrono-Paper Atelier [CampusShapes].
 */
object CampusRadius {
    val tag: Dp = 6.dp
    val pill: Dp = 10.dp
    val cardInner: Dp = AtelierDimens.CardRadiusInner
    val card: Dp = AtelierDimens.CardRadiusOuter
    val feature: Dp = AtelierDimens.CardRadiusOuter
    val sheet: Dp = 28.dp
}

/**
 * Material 3 Expressive (M3E) Tonal Surface Ladder & Selective Rim Helpers:
 * - Page canvas: `surface` / `surfaceContainerLowest`
 * - Level-1 card container: `surfaceContainerLow` (24.dp radius, 0.dp shadow, zero passive gray border)
 * - Level-2 inset sub-block: `surfaceContainer` or `surfaceContainerHigh` (16.dp concentric radius)
 * - Borders are strictly reserved for selected states, focused inputs, and high-priority / error alerts.
 */
object CampusDepth {
    val Level0: Dp = 0.dp
    val Level1: Dp = 1.dp
    val Level2: Dp = 3.dp
    val Level3: Dp = 6.dp
    val Level4: Dp = 8.dp
    val Level5: Dp = 12.dp

    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    /**
     * M3E cards rely on Tonal Surface contrast rather than drop shadows.
     */
    @Composable
    fun cardShadowElevation(isRaised: Boolean = true): Dp = Level0

    @Composable
    fun dockShadowElevation(): Dp = if (isDarkTheme()) Level0 else Level2

    @Composable
    fun floatingShadowElevation(): Dp = if (isDarkTheme()) Level0 else Level2

    /**
     * Selective border token: returns `null` for resting/unselected cards so M3E tonal surfaces
     * breathe without 1dp gray boxes, while keeping crisp outlines for highlighted, selected,
     * focused, or error/warning containers.
     */
    @Composable
    fun hairlineBorder(
        highlightColor: Color? = null,
        emphasis: Boolean = false
    ): BorderStroke? {
        val dark = isDarkTheme()
        return when {
            highlightColor != null -> BorderStroke(width = 1.25.dp, color = highlightColor)
            emphasis -> BorderStroke(
                width = 1.25.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.55f else 0.45f)
            )
            else -> null
        }
    }

    @Composable
    fun outlinedButtonBorder(): BorderStroke = BorderStroke(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkTheme()) 0.72f else 0.65f)
    )

    @Composable
    fun darkCardRimBorder(highlightColor: Color? = null): BorderStroke? =
        highlightColor?.let { BorderStroke(1.5.dp, it) }

    @Composable
    fun outlinedCardBorder(selected: Boolean = false): BorderStroke? = if (selected) {
        BorderStroke(width = 1.5.dp, color = MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    /**
     * M3E Level-1 card container (`surfaceContainerLow`), clearly lifted from canvas `surface` / `surfaceContainerLowest`.
     */
    @Composable
    fun editorialCardContainer(): Color = MaterialTheme.colorScheme.surfaceContainerLow

    /**
     * M3E Level-2 inset sub-container (`surfaceContainer`) inside a Level-1 card.
     */
    @Composable
    fun nestedCardContainer(): Color = MaterialTheme.colorScheme.surfaceContainer

    /**
     * M3E Level-2 emphasized inset container (`surfaceContainerHigh`).
     */
    @Composable
    fun nestedCardContainerHigh(): Color = MaterialTheme.colorScheme.surfaceContainerHigh
}

/**
 * Accessibility reduced-motion flag driven by Android's global Animator Duration Scale.
 * When `true`, all [CampusMotion] specs degrade cleanly to instant [snap].
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Visibility flag provided by keep-alive tab slots so hidden tabs automatically pause
 * infinite animations (e.g., breathing dots, soundscape waveform bars, dial aura).
 */
val LocalTabVisible = staticCompositionLocalOf { true }

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Chrono-Paper Atelier Physics-Driven Motion System:
 * - Expressive spatial springs (`expressiveSpatial`, `dockMorphSpring`) give tactile bounce
 *   to the Floating Dock, Quick-Add FAB, and completion checkmarks.
 * - Crisp spatial springs (`spatialFast`, `spatialDefault`) handle press feedback and chips.
 * - Critically damped effects springs (`effectsFast`, `effectsDefault`, `effectsSlow`) ensure
 *   colors, opacity, and theme transitions NEVER overshoot.
 * - All specs automatically honor [LocalReducedMotion].
 */
object CampusMotion {
    const val Micro = 110
    const val Standard = 200
    const val Panel = 260
    const val Exit = 150
    const val Chart = 420

    val EaseOutCubic: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f) // M3 Emphasized Decelerate
    val EaseInQuick: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f) // M3 Emphasized Accelerate
    val StandardEasing: Easing = FastOutSlowInEasing

    fun duration(ms: Int, reducedMotion: Boolean): Int = if (reducedMotion) 0 else ms

    // Expressive Springs (tactile kinetic bounce for dock pill morph, FAB pop, completion ticks)
    @Composable
    fun <T> expressiveSpatial(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 0.72f, stiffness = 520f)
    }

    @Composable
    fun <T> dockMorphSpring(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else tween(durationMillis = Standard, easing = EaseOutCubic)
    }

    @Composable
    fun <T> bouncyPop(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 0.62f, stiffness = 620f)
    }

    // Crisp MD3 Spatial Springs (movement, scale, layout bounds)
    @Composable
    fun <T> spatialFast(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 0.85f, stiffness = 1350f)
    }

    @Composable
    fun <T> spatialDefault(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 0.85f, stiffness = 700f)
    }

    @Composable
    fun <T> spatialSlow(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 0.88f, stiffness = 320f)
    }

    // Critically Damped Effects Springs (color, alpha — zero overshoot)
    @Composable
    fun <T> effectsFast(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 1.0f, stiffness = 3800f)
    }

    @Composable
    fun <T> effectsDefault(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 1.0f, stiffness = 1600f)
    }

    @Composable
    fun <T> effectsSlow(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else spring(dampingRatio = 1.0f, stiffness = 800f)
    }

    // Backwards-compatible aliases
    @Composable
    fun <T> microTween(): FiniteAnimationSpec<T> = effectsFast()

    @Composable
    fun <T> standardTween(): FiniteAnimationSpec<T> = effectsDefault()

    @Composable
    fun <T> panelTween(): FiniteAnimationSpec<T> {
        val reduced = LocalReducedMotion.current
        return if (reduced) snap() else tween(durationMillis = Panel, easing = EaseOutCubic)
    }

    @Composable
    fun <T> springCrisp(): FiniteAnimationSpec<T> = spatialDefault()

    @Composable
    fun <T> springGentle(): FiniteAnimationSpec<T> = spatialSlow()

    fun fastFadeThroughTabTransition(reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        return (fadeIn(
            animationSpec = tween(durationMillis = 160, delayMillis = 60, easing = EaseOutCubic)
        ) + scaleIn(
            initialScale = 0.975f,
            animationSpec = tween(durationMillis = 180, delayMillis = 60, easing = EaseOutCubic)
        )) togetherWith fadeOut(
            animationSpec = tween(durationMillis = 70, easing = EaseInQuick)
        )
    }

    fun directionalTabTransition(forward: Boolean, reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        val sign = if (forward) 1 else -1
        return (fadeIn(tween(200, easing = EaseOutCubic)) +
            slideInHorizontally(tween(240, easing = EaseOutCubic)) { fullWidth ->
                (fullWidth / 28) * sign
            }) togetherWith (fadeOut(tween(Exit, easing = EaseInQuick)) +
            slideOutHorizontally(tween(Exit, easing = EaseInQuick)) { fullWidth ->
                -(fullWidth / 36) * sign
            })
    }

    fun panelCrossfadeScale(reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        return (fadeIn(tween(220, easing = EaseOutCubic)) +
            scaleIn(
                initialScale = 0.98f,
                animationSpec = tween(220, easing = EaseOutCubic)
            )) togetherWith fadeOut(tween(Exit, easing = EaseInQuick))
    }

    fun directionalContentSlide(forward: Boolean, reducedMotion: Boolean): ContentTransform {
        if (reducedMotion) {
            return fadeIn(snap()) togetherWith fadeOut(snap())
        }
        val sign = if (forward) 1 else -1
        return (fadeIn(tween(Standard, easing = EaseOutCubic)) +
            slideInHorizontally(tween(Standard, easing = EaseOutCubic)) { width ->
                (width / 32) * sign
            }) togetherWith (fadeOut(tween(Micro, easing = EaseInQuick)) +
            slideOutHorizontally(tween(Micro, easing = EaseInQuick)) { width ->
                -(width / 40) * sign
            })
    }

    fun overlaySlideUpEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(snap())
        return fadeIn(tween(Panel, easing = EaseOutCubic)) +
            slideInVertically(tween(Panel, easing = EaseOutCubic)) { height -> height / 18 }
    }

    fun overlaySlideDownExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(snap())
        return fadeOut(tween(160, easing = EaseInQuick)) +
            slideOutVertically(tween(160, easing = EaseInQuick)) { height -> height / 22 }
    }

    fun immersiveScaleEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(snap())
        return fadeIn(tween(Panel, easing = EaseOutCubic)) +
            scaleIn(initialScale = 0.95f, animationSpec = tween(Panel, easing = EaseOutCubic))
    }

    fun immersiveScaleExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(snap())
        return fadeOut(tween(170, easing = EaseInQuick)) +
            scaleOut(targetScale = 0.97f, animationSpec = tween(170, easing = EaseInQuick))
    }

    fun panelExpandEnter(reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return fadeIn(snap())
        return expandVertically(
            animationSpec = tween(Panel, easing = EaseOutCubic),
            expandFrom = Alignment.Top
        ) + fadeIn(tween(Standard, easing = EaseOutCubic))
    }

    fun panelShrinkExit(reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return fadeOut(snap())
        return shrinkVertically(
            animationSpec = tween(Standard, easing = EaseInQuick),
            shrinkTowards = Alignment.Top
        ) + fadeOut(tween(Micro, easing = EaseInQuick))
    }
}

/**
 * Solid pre-blended muted text colors derived from the active [ColorScheme]:
 * preserves the surface hue instead of washing text out with raw opacity.
 */
@Composable
fun ColorScheme.solidMutedTextOnSurface(strength: Float = 0.78f): Color =
    onSurfaceVariant.copy(alpha = strength).compositeOver(surfaceContainerLow)

@Composable
fun ColorScheme.solidMutedTextOnBackground(strength: Float = 0.78f): Color =
    onSurfaceVariant.copy(alpha = strength).compositeOver(surface)

@Composable
fun ColorScheme.solidSecondaryOnContainer(
    container: Color,
    onContainer: Color,
    strength: Float = 0.80f
): Color = onContainer.copy(alpha = strength).compositeOver(container)

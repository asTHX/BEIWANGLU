package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.system.SyncDialogImmersiveSystemBars
import com.example.system.atelierImeNavigationPadding
import kotlinx.coroutines.delay
import com.example.ui.theme.AtelierDimens
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LocalTabVisible

/**
 * Architectural surface tiers for Chrono-Paper Atelier cards.
 * Every tier binds exclusively to Material 3 semantic color roles so Light, Dark,
 * all 6 Paper-Ink palettes, and Android 12+ Material You dynamic color stay harmonious.
 */
enum class AtelierCardStyle {
    /** Crisp editorial paper face (`surfaceContainerLowest` in Light, `surfaceContainerLow` in Dark) + 1.dp hairline rim. */
    ELEVATED,
    /** Soft recessed tonal module (`surfaceContainer`) for secondary controls and grouped panels. */
    TONAL,
    /** Transparent or quiet paper card with crisp 1.dp hairline outline (`surface`). */
    OUTLINED,
    /** High-prominence hero container with primary tint wash & emphasized rim. */
    HERO
}

/**
 * Tactile Chrono-Paper Atelier card component with precision hairline rim,
 * optional semantic accent indicator, and GPU-driven spring press feedback when clickable.
 */
@Composable
fun AtelierCard(
    modifier: Modifier = Modifier,
    style: AtelierCardStyle = AtelierCardStyle.ELEVATED,
    shape: Shape = CampusShapeTokens.largeIncreased,
    contentPadding: PaddingValues = PaddingValues(AtelierDimens.CardPadding),
    accentBorderColor: Color? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val containerColor = when (style) {
        AtelierCardStyle.ELEVATED -> MaterialTheme.colorScheme.surfaceContainerLow
        AtelierCardStyle.TONAL -> MaterialTheme.colorScheme.surfaceContainer
        AtelierCardStyle.OUTLINED -> MaterialTheme.colorScheme.surfaceContainerLow
        AtelierCardStyle.HERO -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    val borderStroke: BorderStroke? = when {
        accentBorderColor != null -> BorderStroke(1.25.dp, accentBorderColor)
        selected -> CampusDepth.outlinedCardBorder(selected = true)
        else -> null
    }

    val interactiveModifier = if (onClick != null) {
        Modifier.campusPressable(
            pressedScale = 0.985f,
            haptic = CampusHaptic.LIGHT_CLICK,
            role = Role.Button,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .then(interactiveModifier),
        shape = shape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Primary Atelier CTA button: pill silhouette, 48.dp+ touch target, crisp haptic click.
 */
@Composable
fun AtelierPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = CampusShapeTokens.pill,
        contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 1.dp
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = EmphasizedTypography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Secondary Atelier Tonal CTA button (`secondaryContainer` / `onSecondaryContainer`),
 * 48.dp+ touch target, hairline rim in dark mode for crisp separation.
 */
@Composable
fun AtelierTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    val haptic = LocalHapticFeedback.current
    FilledTonalButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = CampusShapeTokens.pill,
        contentPadding = contentPadding,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = EmphasizedTypography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Tertiary Atelier Outlined CTA button with hairline border and 48.dp+ touch target.
 */
@Composable
fun AtelierOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    val haptic = LocalHapticFeedback.current
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = CampusShapeTokens.pill,
        border = CampusDepth.outlinedButtonBorder(),
        contentPadding = contentPadding,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = EmphasizedTypography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Recessed tactile input field following Chrono-Paper Atelier standards:
 * soft `surfaceContainerHigh` tray, hairline rim that smoothly illuminates to `primary` on focus,
 * comfortable CJK vertical breathing room, and 48.dp+ minimum height.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AtelierTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation =
        androidx.compose.ui.text.input.VisualTransformation.None,
    shape: Shape = MaterialTheme.shapes.medium
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(isFocused) {
        if (isFocused) {
            delay(180L)
            bringIntoViewRequester.bringIntoView()
        }
    }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        },
        animationSpec = CampusMotion.effectsFast(),
        label = "atelier_textfield_border"
    )

    Row(
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .padding(
                horizontal = 14.dp,
                vertical = if (singleLine) 12.dp else 14.dp
            )
    ) {
        if (leadingIcon != null) {
            Box(contentAlignment = Alignment.Center) {
                leadingIcon()
            }
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = textStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (singleLine) 1 else maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                interactionSource = interactionSource,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                visualTransformation = visualTransformation,
                textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailingIcon != null) {
            Box(contentAlignment = Alignment.Center) {
                trailingIcon()
            }
        }
    }
}

/**
 * Compact Swiss-editorial metadata tag with optional leading icon.
 */
@Composable
fun AtelierTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color? = null,
    leadingIcon: ImageVector? = null,
    isTabular: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = CampusShapeTokens.extraSmall,
        color = containerColor,
        contentColor = contentColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = if (isTabular) ChronoTypography.telemetryPill else MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Smooth breathing indicator dot for live Pomodoro telemetry or active DDL urgency.
 * Automatically becomes static when [LocalReducedMotion] is enabled.
 */
@Composable
fun LiveBreathingDot(
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val tabVisible = LocalTabVisible.current
    val pulseState = if (reducedMotion || !tabVisible) {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "live_breathing_dot").animateFloat(
            initialValue = 0.42f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250),
                repeatMode = RepeatMode.Reverse
            ),
            label = "live_dot_alpha"
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size * 1.9f)
    ) {
        Box(
            modifier = Modifier
                .size(size * 1.9f)
                .graphicsLayer { alpha = pulseState.value * 0.32f }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/**
 * Flighty / Horology-inspired tabular-nums telemetry pill badge.
 * Uses JetBrains Mono (`tnum`) so ticking countdowns or academic week stamps never jitter horizontally.
 */
@Composable
fun ChronoBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    showLiveDot: Boolean = false,
    dotColor: Color = contentColor,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val surfaceMod = if (onClick != null) {
        modifier
            .heightIn(min = 32.dp)
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier
    }

    Surface(
        modifier = surfaceMod,
        shape = CampusShapeTokens.pill,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            if (showLiveDot) {
                LiveBreathingDot(color = dotColor, size = 6.dp)
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = ChronoTypography.telemetryPill,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Editorial section header combining a quiet monospace eyebrow (optional),
 * bold Chinese headline, and optional trailing action slot.
 */
@Composable
fun AtelierSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = title,
                style = EmphasizedTypography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailing
            )
        }
    }
}

/**
 * Standardized Chrono-Paper Atelier ModalBottomSheet:
 * - Signature 28.dp top curvature (`CampusShapeTokens.extraLargeTop`)
 * - Tactile `surfaceContainerLow` sheet face + sculpted minimalist drag bar
 * - Automatic `navigationBarsPadding()` safe bottom clearance
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtelierBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    title: String? = null,
    subtitle: String? = null,
    contentHeightFraction: Float? = null,
    bottomPadding: Dp = 20.dp,
    horizontalPadding: Dp = AtelierDimens.SheetHorizontalPadding,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        },
        modifier = modifier
    ) {
        SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (contentHeightFraction != null) {
                        Modifier.fillMaxHeight(contentHeightFraction.coerceIn(0.4f, 0.95f))
                    } else {
                        Modifier
                    }
                )
                .atelierImeNavigationPadding()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = bottomPadding)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = EmphasizedTypography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            content()
        }
    }
}

/**
 * Standardized Chrono-Paper Atelier Modal Dialog:
 * crisp `surfaceContainerHigh` face, 28.dp rounded silhouette, hairline rim, and generous padding.
 * Automatically lifts above the soft keyboard (IME) while keeping action buttons reachable.
 */
@Composable
fun AtelierDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    properties: DialogProperties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false
    ),
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        SyncDialogImmersiveSystemBars()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .atelierImeNavigationPadding()
                .padding(horizontal = AtelierDimens.SheetHorizontalPadding, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                shape = CampusShapeTokens.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = CampusDepth.floatingShadowElevation(),
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 20.dp)
                ) {
                    if (!eyebrow.isNullOrBlank()) {
                        Text(
                            text = eyebrow,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = title,
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        content = content
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

/**
 * Subtle theme-reactive top horizon ambient glow drawn in the GPU draw phase.
 * Adapts automatically across Light, Dark, all 6 Paper-Ink themes, and Android 12+ Material You,
 * breaking flat pure-black backgrounds with restrained atmospheric depth.
 *
 * When [fadeToBottom] is true (e.g. on top headers), the glow smoothly feathers into [surface]
 * near the bottom edge so there is never a hard horizontal seam below the top bar.
 */
@Composable
fun Modifier.atelierHorizonGlow(
    intensity: Float = 1f,
    fadeToBottom: Boolean = false
): Modifier {
    val isDark = CampusDepth.isDarkTheme()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val primaryGlow = MaterialTheme.colorScheme.primary.copy(
        alpha = (if (isDark) 0.145f else 0.085f) * intensity
    )
    val tertiaryGlow = MaterialTheme.colorScheme.tertiary.copy(
        alpha = (if (isDark) 0.085f else 0.052f) * intensity
    )
    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val primaryBrush = if (w > 0f && h > 0f) {
            Brush.radialGradient(
                colors = listOf(primaryGlow, Color.Transparent),
                center = Offset(w * 0.16f, 0f),
                radius = maxOf(w * 0.88f, h * 1.15f)
            )
        } else null
        val tertiaryBrush = if (w > 0f && h > 0f) {
            Brush.radialGradient(
                colors = listOf(tertiaryGlow, Color.Transparent),
                center = Offset(w * 0.88f, h * 0.14f),
                radius = maxOf(w * 0.68f, h * 0.95f)
            )
        } else null
        val bottomFeatherBrush = if (fadeToBottom && w > 0f && h > 0f) {
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.58f to Color.Transparent,
                    1.0f to surfaceColor
                ),
                startY = 0f,
                endY = h
            )
        } else null

        onDrawBehind {
            if (primaryBrush != null && tertiaryBrush != null) {
                drawRect(brush = primaryBrush)
                drawRect(brush = tertiaryBrush)
            }
            if (bottomFeatherBrush != null) {
                drawRect(brush = bottomFeatherBrush)
            }
        }
    }
}

/**
 * Reusable M3E trailing horizontal fading edge mask (`BlendMode.DstIn` on an offscreen layer).
 * Prevents horizontally scrollable chip rows from hard-clipping CJK characters or pills at the right edge.
 */
fun Modifier.horizontalFadingEdge(
    edgeWidth: Dp = AtelierDimens.FadingEdgeWidth
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadePx = edgeWidth.toPx().coerceAtMost(size.width * 0.25f)
        if (fadePx > 1f) {
            val startX = (size.width - fadePx).coerceAtLeast(0f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startX = startX,
                    endX = size.width
                ),
                topLeft = Offset(startX, 0f),
                size = Size(fadePx, size.height),
                blendMode = BlendMode.DstIn
            )
        }
    }

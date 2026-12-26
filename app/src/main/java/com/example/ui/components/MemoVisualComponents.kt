package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.solidMutedTextOnSurface

enum class CampusHaptic {
    NONE,
    LIGHT_CLICK,
    CONFIRM
}

/**
 * Tactile press modifier running in GPU Draw phase (`graphicsLayer`) with Material Ripple
 * and automatic reduced-motion accessibility degradation.
 */
@Composable
fun Modifier.campusPressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.975f,
    haptic: CampusHaptic = CampusHaptic.NONE,
    role: Role? = null,
    showIndication: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val reducedMotion = LocalReducedMotion.current
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = CampusMotion.spatialFast(),
        label = "campus_press_scale"
    )
    val indication = if (showIndication) LocalIndication.current else null

    return this
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = indication,
            role = role,
            onClick = {
                when (haptic) {
                    CampusHaptic.LIGHT_CLICK -> hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    CampusHaptic.CONFIRM -> hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    CampusHaptic.NONE -> Unit
                }
                onClick()
            }
        )
}

/**
 * Reusable M3E GPU-only press-scale feedback modifier (`graphicsLayer` scale 1f -> [pressedScale]).
 * Automatically no-ops when [LocalReducedMotion] is active.
 */
@Composable
fun Modifier.atelierPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f,
    enabled: Boolean = true
): Modifier {
    val reducedMotion = LocalReducedMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = CampusMotion.spatialFast(),
        label = "atelier_press_scale"
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Accessible MD3 circular check control enforcing a minimum 48.dp touch target,
 * Material ripple indication, critically-damped color transition, and spatial spring checkmark.
 */
@Composable
fun MinimalistCheckCircle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    touchTargetSize: Dp = 48.dp,
    circleSize: Dp = 22.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    uncheckedBorderColor: Color = MaterialTheme.colorScheme.outline,
    checkmarkTint: Color = MaterialTheme.colorScheme.onPrimary
) {
    val reducedMotion = LocalReducedMotion.current
    val hapticFeedback = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val safeTargetSize = touchTargetSize.coerceAtLeast(48.dp)

    val fillColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color.Transparent,
        animationSpec = CampusMotion.effectsDefault(),
        label = "check_circle_fill"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) accentColor else uncheckedBorderColor,
        animationSpec = CampusMotion.effectsDefault(),
        label = "check_circle_border"
    )
    val checkScaleState = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (checked) CampusMotion.bouncyPop() else CampusMotion.spatialFast(),
        label = "check_circle_icon_scale"
    )
    val ringScaleState = animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.88f else 1f,
        animationSpec = CampusMotion.spatialFast(),
        label = "check_circle_press_scale"
    )
    val cornerPercent by androidx.compose.animation.core.animateIntAsState(
        targetValue = if (checked) 30 else 50,
        animationSpec = if (reducedMotion) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 520f)
        },
        label = "check_morph_corner_pct"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(safeTargetSize)
            .clip(CircleShape)
            .semantics {
                contentDescription = if (checked) "已完成" else "标记为完成"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                }
            )
    ) {
        Surface(
            shape = RoundedCornerShape(percent = cornerPercent.coerceIn(24, 50)),
            color = fillColor,
            border = BorderStroke(1.8.dp, borderColor),
            modifier = Modifier
                .size(circleSize)
                .graphicsLayer {
                    val s = ringScaleState.value
                    scaleX = s
                    scaleY = s
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = checkmarkTint,
                    modifier = Modifier
                        .size(14.dp)
                        .graphicsLayer {
                            val s = checkScaleState.value
                            scaleX = s
                            scaleY = s
                            alpha = s.coerceIn(0f, 1f)
                        }
                )
            }
        }
    }
}

/**
 * Standard Material Design 3 Switch with checked checkmark thumb icon,
 * 48.dp accessible touch target, and subtle haptic feedback.
 */
@Composable
fun MinimalistToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val hapticFeedback = LocalHapticFeedback.current
    Switch(
        checked = checked,
        onCheckedChange = { next ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(next)
        },
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else null,
        modifier = modifier
    )
}

/**
 * Authoritative MD3 State Views (07-Development-Rules/android-ui-rules.md E1/E2/E3):
 * Unified Loading, Empty (with actionable primary CTA), and Error (with retry) views.
 */
@Composable
fun Md3LoadingState(
    message: String? = null,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        if (!message.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(spacing.lg))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun Md3EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.xl, vertical = spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = CampusDepth.hairlineBorder(
                highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            ),
            modifier = Modifier.size(66.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Text(
            text = title,
            style = EmphasizedTypography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(spacing.xs))
            FilledTonalButton(
                onClick = onAction,
                shape = CampusShapeTokens.full,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = EmphasizedTypography.labelLarge
                )
            }
        }
    }
}

@Composable
fun Md3ErrorState(
    title: String = "加载遇到问题",
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            border = CampusDepth.hairlineBorder(
                highlightColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
            ),
            modifier = Modifier.size(66.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(spacing.lg))
        Text(
            text = title,
            style = EmphasizedTypography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(spacing.xl))
            FilledTonalButton(
                onClick = onRetry,
                shape = CampusShapeTokens.full,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(spacing.sm))
                Text("重试", style = EmphasizedTypography.labelLarge)
            }
        }
    }
}

enum class EmptyStateMotif {
    CALENDAR,
    TIMELINE,
    HOURGLASS,
    NOTES
}

/**
 * Refined MD3 editorial empty state with primaryContainer badge, clean vector motif,
 * optional subtitle, and optional actionable CTA button (E2).
 */
@Composable
fun MinimalistLineArtEmptyState(
    motif: EmptyStateMotif,
    title: String,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 32.dp,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val accentStroke = MaterialTheme.colorScheme.primary
    val spacing = LocalSpacing.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPadding, horizontal = spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.size(66.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(36.dp)) {
                    val w = size.width
                    val h = size.height
                    val thin = Stroke(
                        width = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    when (motif) {
                        EmptyStateMotif.CALENDAR -> {
                            drawRoundRect(
                                color = strokeColor,
                                topLeft = Offset(w * 0.16f, h * 0.22f),
                                size = Size(w * 0.68f, h * 0.60f),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                style = thin
                            )
                            drawLine(
                                color = strokeColor,
                                start = Offset(w * 0.16f, h * 0.40f),
                                end = Offset(w * 0.84f, h * 0.40f),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = accentStroke,
                                start = Offset(w * 0.34f, h * 0.14f),
                                end = Offset(w * 0.34f, h * 0.28f),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = accentStroke,
                                start = Offset(w * 0.66f, h * 0.14f),
                                end = Offset(w * 0.66f, h * 0.28f),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = accentStroke,
                                radius = 2.6.dp.toPx(),
                                center = Offset(w * 0.50f, h * 0.61f)
                            )
                        }
                        EmptyStateMotif.TIMELINE -> {
                            drawCircle(
                                color = strokeColor,
                                radius = w * 0.34f,
                                center = Offset(w * 0.50f, h * 0.50f),
                                style = thin
                            )
                            drawLine(
                                color = accentStroke,
                                start = Offset(w * 0.50f, h * 0.50f),
                                end = Offset(w * 0.50f, h * 0.28f),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = strokeColor,
                                start = Offset(w * 0.50f, h * 0.50f),
                                end = Offset(w * 0.67f, h * 0.56f),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        EmptyStateMotif.HOURGLASS -> {
                            val topPath = Path().apply {
                                moveTo(w * 0.26f, h * 0.18f)
                                lineTo(w * 0.74f, h * 0.18f)
                                lineTo(w * 0.50f, h * 0.50f)
                                close()
                            }
                            val bottomPath = Path().apply {
                                moveTo(w * 0.50f, h * 0.50f)
                                lineTo(w * 0.26f, h * 0.82f)
                                lineTo(w * 0.74f, h * 0.82f)
                                close()
                            }
                            drawPath(topPath, color = strokeColor, style = thin)
                            drawPath(bottomPath, color = strokeColor, style = thin)
                            drawLine(
                                color = accentStroke,
                                start = Offset(w * 0.36f, h * 0.74f),
                                end = Offset(w * 0.64f, h * 0.74f),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        EmptyStateMotif.NOTES -> {
                            drawRoundRect(
                                color = strokeColor,
                                topLeft = Offset(w * 0.22f, h * 0.16f),
                                size = Size(w * 0.56f, h * 0.68f),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                style = thin
                            )
                            drawLine(
                                color = accentStroke,
                                start = Offset(w * 0.34f, h * 0.38f),
                                end = Offset(w * 0.66f, h * 0.38f),
                                strokeWidth = 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = strokeColor,
                                start = Offset(w * 0.34f, h * 0.52f),
                                end = Offset(w * 0.58f, h * 0.52f),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = strokeColor,
                                start = Offset(w * 0.34f, h * 0.66f),
                                end = Offset(w * 0.50f, h * 0.66f),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = title,
            style = EmphasizedTypography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            FilledTonalButton(
                onClick = onAction,
                shape = CampusShapeTokens.full,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, style = EmphasizedTypography.labelLarge)
            }
        }
    }
}

@Composable
fun MemoImageAttachmentCard(
    uriString: String,
    modifier: Modifier = Modifier,
    height: Dp = 110.dp,
    onRemove: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        if (uriString.startsWith("preset://")) {
            PresetAcademicDiagram(
                presetKey = uriString.removePrefix("preset://"),
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = Uri.parse(uriString),
                contentDescription = "备忘录插图",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (onRemove != null) {
            // Preserve full 48.dp IconButton touch target; size only inner visual badge
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "移除图片",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetAcademicDiagram(
    presetKey: String,
    modifier: Modifier = Modifier
) {
    val bgColors = when (presetKey) {
        "board_algorithm" -> listOf(Color(0xFF1E2B25), Color(0xFF2B3E35))
        "board_calculus" -> listOf(Color(0xFF233038), Color(0xFF324550))
        else -> listOf(Color(0xFF332924), Color(0xFF4A3B34))
    }
    val title = when (presetKey) {
        "board_algorithm" -> "算法与红黑树板书推导"
        "board_calculus" -> "高等数学微积分推导板书"
        else -> "章节知识结构笔记"
    }
    val subtitle = when (presetKey) {
        "board_algorithm" -> "O(V + E log V) · 树节点平衡旋转"
        "board_calculus" -> "∫ f(x)dx · 泰勒级数展开式"
        else -> "核心考点 · 错题归档 · 实验结论"
    }

    Box(
        modifier = modifier.background(Brush.linearGradient(bgColors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val gridPaintColor = Color(0xFFEAE6DF).copy(alpha = 0.12f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

            drawLine(
                color = gridPaintColor,
                start = Offset(0f, h * 0.35f),
                end = Offset(w, h * 0.35f),
                strokeWidth = 2f,
                pathEffect = dash
            )
            drawLine(
                color = gridPaintColor,
                start = Offset(0f, h * 0.7f),
                end = Offset(w, h * 0.7f),
                strokeWidth = 2f,
                pathEffect = dash
            )

            val p1 = Offset(w * 0.74f, h * 0.28f)
            val p2 = Offset(w * 0.62f, h * 0.68f)
            val p3 = Offset(w * 0.86f, h * 0.68f)

            drawLine(Color(0xFFD6CEC2), p1, p2, strokeWidth = 3.5f)
            drawLine(Color(0xFFD99B7E), p1, p3, strokeWidth = 3.5f)
            drawCircle(Color(0xFFEAE3D5), radius = 10f, center = p1)
            drawCircle(Color(0xFF9AB8A8), radius = 8.5f, center = p2)
            drawCircle(Color(0xFFD99B7E), radius = 8.5f, center = p3)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        tint = Color(0xFFF2EFE9),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "手写板书附图",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF2EFE9)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFF7F4EE)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE2DDD3)
            )
        }
    }
}

/**
 * Returns the soft pastel category tag container color adapting automatically to Light/Dark mode.
 */
@Composable
fun parseCategoryColor(category: String): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return parseCategoryColor(category, isDark)
}

fun parseCategoryColor(category: String, isDark: Boolean): Color {
    if (isDark) {
        return when (category) {
            "个人" -> Color(0xFF1E2D3D)
            "工作" -> Color(0xFF3A2229)
            "课程作业" -> Color(0xFF1D3328)
            "考试复习" -> Color(0xFF3C261A)
            "生日" -> Color(0xFF362B19)
            "倒数日" -> Color(0xFF1A332D)
            "科研实验" -> Color(0xFF23293E)
            "社团活动" -> Color(0xFF293220)
            "个人日常" -> Color(0xFF292D2A)
            else -> Color(0xFF23302A)
        }
    }
    return when (category) {
        "个人" -> Color(0xFFE6F1FC)
        "工作" -> Color(0xFFFBE9EE)
        "课程作业" -> Color(0xFFE4F4EB)
        "考试复习" -> Color(0xFFFCEEE1)
        "生日" -> Color(0xFFFBF1DA)
        "倒数日" -> Color(0xFFE2F4F0)
        "科研实验" -> Color(0xFFEAEFFC)
        "社团活动" -> Color(0xFFECF4E2)
        "个人日常" -> Color(0xFFECEEEB)
        else -> Color(0xFFE7F2EC)
    }
}

/**
 * Returns the paired WCAG AA contrast ink color for text, borders, and checkmarks inside a category tag.
 */
@Composable
fun parseCategoryInkColor(category: String): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return parseCategoryInkColor(category, isDark)
}

fun parseCategoryInkColor(category: String, isDark: Boolean): Color {
    if (isDark) {
        return when (category) {
            "个人" -> Color(0xFFA2CCFA)
            "工作" -> Color(0xFFF5B8C6)
            "课程作业" -> Color(0xFF9CDDB4)
            "考试复习" -> Color(0xFFF8BC92)
            "生日" -> Color(0xFFF6D590)
            "倒数日" -> Color(0xFF96DAC8)
            "科研实验" -> Color(0xFFB8C4FA)
            "社团活动" -> Color(0xFFC4DF9C)
            "个人日常" -> Color(0xFFD2D8D4)
            else -> Color(0xFFAAD4C2)
        }
    }
    return when (category) {
        "个人" -> Color(0xFF1C4A73)
        "工作" -> Color(0xFF7D2E40)
        "课程作业" -> Color(0xFF1B5237)
        "考试复习" -> Color(0xFF8A410E)
        "生日" -> Color(0xFF744F10)
        "倒数日" -> Color(0xFF165649)
        "科研实验" -> Color(0xFF2E3F73)
        "社团活动" -> Color(0xFF3E5522)
        "个人日常" -> Color(0xFF424A45)
        else -> Color(0xFF284F3F)
    }
}

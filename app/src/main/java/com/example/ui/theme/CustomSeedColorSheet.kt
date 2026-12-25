package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.components.AtelierBottomSheet
import kotlin.math.roundToInt

/**
 * Single-seed Custom Theme Picker bottom sheet:
 * - Strictly reuses [AtelierBottomSheet] so immersive fullscreen never leaks the status bar
 *   and IME padding keeps both the Hex field and action bar clear of the soft keyboard.
 * - Dragging Hue/Saturation sliders only updates the local preview card & swatch without
 *   triggering global theme flicker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomSeedColorBottomSheet(
    initialSeedArgb: Int,
    initialDarkPreview: Boolean,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val spacing = LocalSpacing.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current

    val initialPair = remember(initialSeedArgb) {
        CustomSeedColorEngine.seedToHueAndSliderSaturation(initialSeedArgb)
    }

    var tempSeedArgb by remember(initialSeedArgb) { mutableIntStateOf(initialSeedArgb) }
    var sliderHue by remember(initialSeedArgb) { mutableFloatStateOf(initialPair.first) }
    var sliderSat by remember(initialSeedArgb) { mutableFloatStateOf(initialPair.second) }
    var previewDarkMode by remember(initialDarkPreview) { mutableStateOf(initialDarkPreview) }
    var hexDigits by remember(initialSeedArgb) {
        mutableStateOf(CustomSeedColorEngine.formatHex(initialSeedArgb).removePrefix("#"))
    }
    var hexErrorText by remember(initialSeedArgb) { mutableStateOf<String?>(null) }

    val isHexValid = hexErrorText == null && CustomSeedColorEngine.parseHexOrNull(hexDigits) != null

    val derivedPreviewScheme = remember(tempSeedArgb, previewDarkMode) {
        CustomSeedColorEngine.deriveColorScheme(
            seedColor = Color(tempSeedArgb),
            isDark = previewDarkMode
        )
    }

    val applyButtonBg by animateColorAsState(
        targetValue = derivedPreviewScheme.primary,
        animationSpec = tween(140),
        label = "custom_apply_bg"
    )
    val applyButtonFg by animateColorAsState(
        targetValue = derivedPreviewScheme.onPrimary,
        animationSpec = tween(140),
        label = "custom_apply_fg"
    )

    fun selectSeedDirectly(argb: Int) {
        tempSeedArgb = argb
        val (h, s) = CustomSeedColorEngine.seedToHueAndSliderSaturation(argb)
        sliderHue = h
        sliderSat = s
        hexDigits = CustomSeedColorEngine.formatHex(argb).removePrefix("#")
        hexErrorText = null
    }

    fun updateFromSliders(newHue: Float, newSat: Float) {
        sliderHue = newHue.coerceIn(0f, 360f)
        sliderSat = newSat.coerceIn(
            CustomSeedColorEngine.MIN_SLIDER_SATURATION,
            CustomSeedColorEngine.MAX_SLIDER_SATURATION
        )
        val computed = CustomSeedColorEngine.hueAndSaturationToSeedArgb(sliderHue, sliderSat)
        tempSeedArgb = computed
        hexDigits = CustomSeedColorEngine.formatHex(computed).removePrefix("#")
        hexErrorText = null
    }

    AtelierBottomSheet(
        onDismissRequest = onDismiss,
        bottomPadding = 16.dp,
        horizontalPadding = spacing.space250
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_seed_color_sheet"),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // Scrollable picker workspace (stays comfortably above pinned footer when IME opens)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.lg)
            ) {
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "CUSTOM SEED STUDIO",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "自定义主色",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "挑选 1 个主色，系统自动推导整套护眼深浅配色",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Local real-time preview card with isolated Light/Dark preview toggle pill
                ThemeSpecimenPreviewCard(
                    previewColorScheme = derivedPreviewScheme,
                    paletteName = "自定义 · ${CustomSeedColorEngine.formatHex(tempSeedArgb)}",
                    accentDots = listOf(
                        derivedPreviewScheme.primary,
                        derivedPreviewScheme.secondary,
                        derivedPreviewScheme.tertiary,
                        derivedPreviewScheme.surfaceContainerHighest
                    ),
                    isDarkPreview = previewDarkMode,
                    trailingAction = {
                        PreviewLightDarkToggleCapsule(
                            isDarkPreview = previewDarkMode,
                            previewScheme = derivedPreviewScheme,
                            onSelectDark = { previewDarkMode = it }
                        )
                    }
                )

                // 8 Restrained Presets (2 rows x 4)
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        text = "克制色点预设",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    CustomSeedColorEngine.PRESETS.chunked(4).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            rowPresets.forEach { preset ->
                                val isMatched = (tempSeedArgb and 0xFFFFFF) == (preset.argb and 0xFFFFFF)
                                val presetOnColor = remember(preset.argb) {
                                    CustomSeedColorEngine.resolveAccessibleOnColor(
                                        background = preset.color,
                                        hue = 0f,
                                        sat = 0f,
                                        minRatio = 4.5
                                    )
                                }
                                Surface(
                                    onClick = {
                                        focusManager.clearFocus()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectSeedDirectly(preset.argb)
                                    },
                                    shape = CampusShapeTokens.medium,
                                    color = if (isMatched) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    },
                                    border = if (isMatched) {
                                        BorderStroke(1.5.dp, preset.color)
                                    } else {
                                        BorderStroke(
                                            0.75.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 58.dp)
                                        .testTag("custom_seed_preset_${preset.hex.removePrefix("#")}")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(preset.color)
                                                .border(
                                                    width = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isMatched) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "已选${preset.name}",
                                                    tint = presetOnColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isMatched) FontWeight.SemiBold else FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2 Restrained Continuous Sliders: Hue (0°..360°) & Saturation (15%..75%)
                Surface(
                    shape = CampusShapeTokens.large,
                    color = CampusDepth.editorialCardContainer(),
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val hueSpectrum = remember {
                            (0..12).map { step ->
                                CustomSeedColorEngine.hslToColor(step * 30f, 0.56f, 0.50f)
                            }
                        }
                        val satGradient = remember(sliderHue) {
                            listOf(
                                CustomSeedColorEngine.hslToColor(
                                    sliderHue,
                                    CustomSeedColorEngine.MIN_SLIDER_SATURATION,
                                    0.48f
                                ),
                                CustomSeedColorEngine.hslToColor(
                                    sliderHue,
                                    (CustomSeedColorEngine.MIN_SLIDER_SATURATION + CustomSeedColorEngine.MAX_SLIDER_SATURATION) / 2f,
                                    0.48f
                                ),
                                CustomSeedColorEngine.hslToColor(
                                    sliderHue,
                                    CustomSeedColorEngine.MAX_SLIDER_SATURATION,
                                    0.48f
                                )
                            )
                        }

                        SeedGradientSlider(
                            label = "色相",
                            valueText = "${sliderHue.roundToInt()}°",
                            value = sliderHue,
                            valueRange = 0f..360f,
                            trackColors = hueSpectrum,
                            thumbColor = CustomSeedColorEngine.hslToColor(sliderHue, 0.56f, 0.50f),
                            onValueChange = { nextHue ->
                                focusManager.clearFocus()
                                updateFromSliders(nextHue, sliderSat)
                            },
                            testTag = "custom_seed_hue_slider"
                        )

                        SeedGradientSlider(
                            label = "饱和度（克制区间）",
                            valueText = "${(sliderSat * 100f).roundToInt()}%",
                            value = sliderSat,
                            valueRange = CustomSeedColorEngine.MIN_SLIDER_SATURATION..CustomSeedColorEngine.MAX_SLIDER_SATURATION,
                            trackColors = satGradient,
                            thumbColor = Color(tempSeedArgb),
                            onValueChange = { nextSat ->
                                focusManager.clearFocus()
                                updateFromSliders(sliderHue, nextSat)
                            },
                            testTag = "custom_seed_sat_slider"
                        )
                    }
                }

                // 6-Digit Hex Color Input (#RRGGBB)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "十六进制色值",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = CampusShapeTokens.medium,
                        color = CampusDepth.editorialCardContainer(),
                        border = BorderStroke(
                            width = if (hexErrorText != null) 1.25.dp else 1.dp,
                            color = if (hexErrorText != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(tempSeedArgb))
                                    .border(
                                        width = 0.5.dp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = "#",
                                style = ChronoTypography.countdownValue.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            BasicTextField(
                                value = hexDigits,
                                onValueChange = { raw ->
                                    val normalized = raw
                                        .trim()
                                        .removePrefix("#")
                                        .replace(" ", "")
                                        .uppercase()
                                        .take(6)
                                    hexDigits = normalized
                                    val parsed = CustomSeedColorEngine.parseHexOrNull(normalized)
                                    if (parsed != null) {
                                        tempSeedArgb = parsed
                                        val (h, s) = CustomSeedColorEngine.seedToHueAndSliderSaturation(parsed)
                                        sliderHue = h
                                        sliderSat = s
                                        hexErrorText = null
                                    } else {
                                        hexErrorText = if (normalized.length < 6) {
                                            "请输入完整的 6 位十六进制色值（如 4A6FA5）"
                                        } else {
                                            "包含无效字符，仅支持 0-9 与 A-F"
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = ChronoTypography.countdownValue.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(derivedPreviewScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { focusManager.clearFocus() }
                                ),
                                decorationBox = { innerTextField ->
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (hexDigits.isEmpty()) {
                                            Text(
                                                text = "B86B43",
                                                style = ChronoTypography.countdownValue,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_seed_hex_input")
                            )
                            Text(
                                text = if (isHexValid) "有效" else "待完善",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isHexValid) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }

                    if (hexErrorText != null) {
                        Text(
                            text = hexErrorText!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("custom_seed_hex_error")
                        )
                    }
                }
            }

            // Pinned bottom action bar (always clear of IME and navigation bar)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CampusShapeTokens.pill,
                    border = CampusDepth.hairlineBorder(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("custom_seed_cancel_btn")
                ) {
                    Text(
                        text = "取消",
                        style = EmphasizedTypography.labelLarge
                    )
                }

                Button(
                    onClick = {
                        if (isHexValid) {
                            onApply(tempSeedArgb)
                        }
                    },
                    enabled = isHexValid,
                    shape = CampusShapeTokens.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = applyButtonBg,
                        contentColor = applyButtonFg
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("custom_seed_apply_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "应用配色",
                        style = EmphasizedTypography.labelLarge
                    )
                }
            }
        }
    }
}

/**
 * Minimal segmented capsule embedded inside the customizer preview card for toggling
 * Light vs Dark preview locally without mutating global app dark mode.
 */
@Composable
private fun PreviewLightDarkToggleCapsule(
    isDarkPreview: Boolean,
    previewScheme: androidx.compose.material3.ColorScheme,
    onSelectDark: (Boolean) -> Unit
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = previewScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(0.75.dp, previewScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            listOf(false to "浅色", true to "深色").forEach { (darkOption, label) ->
                val selected = isDarkPreview == darkOption
                Surface(
                    onClick = { onSelectDark(darkOption) },
                    shape = CampusShapeTokens.pill,
                    color = if (selected) previewScheme.primary else Color.Transparent,
                    modifier = Modifier.testTag(
                        if (darkOption) "custom_preview_dark_btn" else "custom_preview_light_btn"
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (darkOption) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = "预览${label}模式",
                            tint = if (selected) previewScheme.onPrimary else previewScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) previewScheme.onPrimary else previewScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Smooth continuous gradient slider with 48.dp touch target, tap-to-seek, drag support,
 * and a crisp bordered thumb showing the live color value.
 */
@Composable
private fun SeedGradientSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    trackColors: List<Color>,
    thumbColor: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val thumbDiameter = 22.dp
    val trackHeight = 12.dp
    val density = LocalDensity.current
    val outlineBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val thumbOuterRing = MaterialTheme.colorScheme.surfaceContainerLowest

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = ChronoTypography.telemetryPill,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        BoxWithConstraints(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics {
                    contentDescription = "$label $valueText"
                    progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                }
                .testTag(testTag)
        ) {
            val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val thumbPx = with(density) { thumbDiameter.toPx() }
            val usableWidthPx = (totalWidthPx - thumbPx).coerceAtLeast(1f)

            fun emitForX(xPx: Float) {
                val f = ((xPx - thumbPx / 2f) / usableWidthPx).coerceIn(0f, 1f)
                onValueChange(valueRange.start + f * span)
            }

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pointerInput(valueRange, usableWidthPx) {
                        detectTapGestures { offset -> emitForX(offset.x) }
                    }
                    .pointerInput(valueRange, usableWidthPx) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            emitForX(change.position.x)
                        }
                    }
            ) {
                // Gradient bar track
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = thumbDiameter / 2)
                        .height(trackHeight)
                ) {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(trackColors),
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = outlineBorder,
                        cornerRadius = radius,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.75.dp.toPx())
                    )
                }

                // Crisp circular thumb
                val offsetX = (fraction * usableWidthPx).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = offsetX, y = 0) }
                        .size(thumbDiameter)
                        .clip(CircleShape)
                        .background(thumbOuterRing)
                        .border(1.5.dp, outlineBorder, CircleShape)
                        .padding(2.5.dp)
                        .clip(CircleShape)
                        .background(thumbColor)
                )
            }
        }
    }
}

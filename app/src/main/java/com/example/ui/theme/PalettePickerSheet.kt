package com.example.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AtelierBottomSheet

/**
 * Chrono-Paper Atelier Theme & Paper Studio Bottom Sheet:
 * - Refined reusable [ThemeSpecimenPreviewCard] reflecting the active theme in real time.
 * - Material You Dynamic Color spotlight card with crisp rimmed swatch dots.
 * - 6 curated Paper-Ink static palettes + dedicated Custom Seed Color entry card.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PalettePickerBottomSheet(
    currentPalette: CampusPalette,
    isDarkMode: Boolean,
    useDynamicColor: Boolean = false,
    customSeedColor: Int = CampusPalette.DEFAULT_CUSTOM_SEED_COLOR,
    onSelectPalette: (CampusPalette) -> Unit,
    onApplyCustomSeedColor: (Int) -> Unit = {},
    onToggleDynamicColor: ((Boolean) -> Unit)? = null,
    onToggleDarkMode: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val staticPaletteRows = remember { CampusPalette.STATIC_PALETTES.chunked(2) }
    val spacing = LocalSpacing.current
    val supportsDynamicColor = DynamicWallpaperColorEngine.isSupported()
    val liveWallpaperSnapshot = rememberDynamicWallpaperSnapshot(enabled = supportsDynamicColor)
    var showCustomSeedSheet by rememberSaveable { mutableStateOf(false) }

    val activeScheme = MaterialTheme.colorScheme
    val isDynamicActive = supportsDynamicColor && useDynamicColor
    val isCustomActive = !isDynamicActive && currentPalette == CampusPalette.CUSTOM
    val activeLabel = when {
        isDynamicActive -> "Material You"
        isCustomActive -> "自定义 · ${CustomSeedColorEngine.formatHex(customSeedColor)}"
        else -> currentPalette.title
    }
    val useTertiaryHighlight = !isDynamicActive && currentPalette == CampusPalette.NOCTURNE_CARBON

    AtelierBottomSheet(
        onDismissRequest = onDismiss,
        bottomPadding = spacing.space300,
        horizontalPadding = spacing.space250
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.lg)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "PAPER & INK STUDIO",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "主题与纸墨工坊",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            isDynamicActive -> "当前生效：Material You 动态壁纸取色"
                            isCustomActive -> "当前生效：自定义主色 ${CustomSeedColorEngine.formatHex(customSeedColor)} · ${if (isDarkMode) "深色护眼" else "浅色纸感"}"
                            else -> "当前生效：${currentPalette.title} · ${if (isDarkMode) "深色护眼" else "浅色纸感"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onToggleDarkMode != null) {
                    FilledTonalButton(
                        onClick = onToggleDarkMode,
                        shape = CampusShapeTokens.full,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dark_mode_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "切换深浅模式",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text(
                            text = if (isDarkMode) "浅色" else "深色",
                            style = EmphasizedTypography.labelLarge
                        )
                    }
                }
            }

            // Refined Real-Time Preview Card
            ThemeSpecimenPreviewCard(
                previewColorScheme = activeScheme,
                paletteName = activeLabel,
                accentDots = listOf(
                    activeScheme.primary,
                    activeScheme.secondary,
                    activeScheme.tertiary,
                    activeScheme.surfaceContainerHighest
                ),
                isDarkPreview = isDarkMode,
                useTertiaryAccentHighlight = useTertiaryHighlight
            )

            // Material You Dynamic Color Card (Android 8.1+)
            if (supportsDynamicColor && onToggleDynamicColor != null) {
                Surface(
                    shape = CampusShapeTokens.large,
                    color = if (useDynamicColor) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else {
                        CampusDepth.editorialCardContainer()
                    },
                    border = if (useDynamicColor) {
                        BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    } else {
                        CampusDepth.hairlineBorder()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.lg, vertical = spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CampusShapeTokens.medium)
                                .background(
                                    if (useDynamicColor) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (useDynamicColor) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "动态取色 (Material You)",
                                style = EmphasizedTypography.titleSmall,
                                color = if (useDynamicColor) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = when (liveWallpaperSnapshot.source) {
                                    DynamicColorSource.WALLPAPER_COLORS ->
                                        if (useDynamicColor) "已实时提取当前壁纸色系，换壁纸自动更新"
                                        else "已识别当前壁纸主色，开启即可一键同步配色"
                                    DynamicColorSource.SYSTEM_MONET ->
                                        "跟随系统 Material You 色系；关闭后可选纸墨主题"
                                    DynamicColorSource.UNAVAILABLE ->
                                        "提取系统壁纸色系；关闭后可自由选定下方纸墨主题"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (useDynamicColor) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            val previewSwatches = listOfNotNull(
                                liveWallpaperSnapshot.seedPrimary,
                                liveWallpaperSnapshot.seedSecondary,
                                liveWallpaperSnapshot.seedTertiary
                            )
                            if (previewSwatches.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    previewSwatches.forEach { swatch ->
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .border(
                                                    width = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                                                    shape = CircleShape
                                                )
                                        )
                                    }
                                    Text(
                                        text = "壁纸取色样本",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (useDynamicColor) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        }
                                    )
                                }
                            }
                        }
                        Switch(
                            checked = useDynamicColor,
                            onCheckedChange = onToggleDynamicColor,
                            thumbContent = if (useDynamicColor) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize)
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("dynamic_color_toggle_switch")
                        )
                    }
                }
            }

            // Section caption for Paper-Ink Palettes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "纸墨护眼典藏 · 6 套静态色卡",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "PAPER-INK",
                    style = ChronoTypography.eyebrowCode,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.md),
                modifier = Modifier.alpha(if (isDynamicActive) 0.72f else 1f)
            ) {
                staticPaletteRows.forEach { rowPalettes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        rowPalettes.forEach { palette ->
                            PaperPalettePreviewCard(
                                palette = palette,
                                isDarkMode = isDarkMode,
                                isSelected = !isDynamicActive && palette == currentPalette,
                                onClick = { onSelectPalette(palette) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPalettes.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Dedicated Custom Seed Color Card below the 6 static cards
                CustomSeedPaletteEntryCard(
                    customSeedColor = customSeedColor,
                    isDarkMode = isDarkMode,
                    isSelected = isCustomActive,
                    onClickSelect = { onSelectPalette(CampusPalette.CUSTOM) },
                    onOpenCustomizer = { showCustomSeedSheet = true }
                )
            }
        }
    }

    if (showCustomSeedSheet) {
        CustomSeedColorBottomSheet(
            initialSeedArgb = customSeedColor,
            initialDarkPreview = isDarkMode,
            onApply = { chosenArgb ->
                onApplyCustomSeedColor(chosenArgb)
                showCustomSeedSheet = false
            },
            onDismiss = { showCustomSeedSheet = false }
        )
    }
}

/**
 * Refined reusable Real-Time Theme Specimen Preview Card:
 * - Accepts external [previewColorScheme], [paletteName], and [accentDots] so it works both
 *   for the live active studio and for isolated temporary previews in [CustomSeedColorBottomSheet].
 * - Uses soft outer `outlineVariant` rim and borderless inner tonal card (eliminates box-in-box clutter).
 * - Adds crisp 0.5.dp `onSurface.copy(alpha = 0.22f)` rims on all accent dots so dark dots stay legible.
 * - Uses clean Chinese labels ("实时预览", "3 天后") with non-slashed tabular numerals (`tnum 1, zero 0`).
 * - Highlights signature accent (e.g. vermilion seal on 极简墨韵) when [useTertiaryAccentHighlight] is true.
 */
@Composable
fun ThemeSpecimenPreviewCard(
    previewColorScheme: ColorScheme,
    paletteName: String,
    accentDots: List<Color>,
    isDarkPreview: Boolean,
    modifier: Modifier = Modifier,
    useTertiaryAccentHighlight: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val outerBorderColor = previewColorScheme.outlineVariant.copy(
        alpha = if (isDarkPreview) 0.62f else 0.54f
    )
    val innerCardColor = if (isDarkPreview) {
        previewColorScheme.surfaceContainer
    } else {
        previewColorScheme.surfaceContainerLowest
    }
    val glowPrimary = previewColorScheme.primary
    val glowTertiary = previewColorScheme.tertiary
    val accentBadgeBg = if (useTertiaryAccentHighlight) {
        previewColorScheme.tertiary
    } else {
        previewColorScheme.primary
    }
    val accentBadgeFg = if (useTertiaryAccentHighlight) {
        previewColorScheme.onTertiary
    } else {
        previewColorScheme.onPrimary
    }
    val barGradient = if (useTertiaryAccentHighlight) {
        listOf(previewColorScheme.tertiary, previewColorScheme.primary)
    } else {
        listOf(previewColorScheme.primary, previewColorScheme.tertiary)
    }

    Surface(
        shape = CampusShapeTokens.large,
        color = previewColorScheme.surface,
        border = BorderStroke(1.dp, outerBorderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowPrimary.copy(alpha = if (isDarkPreview) 0.14f else 0.08f),
                                glowTertiary.copy(alpha = if (isDarkPreview) 0.05f else 0.03f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.18f, 0f),
                            radius = size.width * 0.85f
                        )
                    )
                }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    accentDots.forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = 0.5.dp,
                                    color = previewColorScheme.onSurface.copy(alpha = 0.22f),
                                    shape = CircleShape
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "$paletteName · ${if (isDarkPreview) "夜间" else "日间"}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = previewColorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (trailingAction != null) {
                    trailingAction()
                } else {
                    Text(
                        text = "实时预览",
                        style = MaterialTheme.typography.labelSmall,
                        color = previewColorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                }
            }

            // Inner Editorial DDL card specimen (pure tonal hierarchy, no harsh inner border)
            Surface(
                shape = CampusShapeTokens.medium,
                color = innerCardColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(barGradient))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "高等数学 · 期末总复习纲要",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = previewColorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "第 14 周 · 周五 23:59 截止",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum 1, zero 0"
                                ),
                                color = previewColorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = accentBadgeBg
                    ) {
                        Text(
                            text = "3 天后",
                            style = ChronoTypography.telemetryPill,
                            color = accentBadgeFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom Seed Color entry card placed cleanly beneath the 6 static paper-ink cards.
 * - Tap selects CUSTOM immediately; long-press or tap the edit button opens [CustomSeedColorBottomSheet].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomSeedPaletteEntryCard(
    customSeedColor: Int,
    isDarkMode: Boolean,
    isSelected: Boolean,
    onClickSelect: () -> Unit,
    onOpenCustomizer: () -> Unit
) {
    val derivedScheme = remember(customSeedColor, isDarkMode) {
        CustomSeedColorEngine.deriveColorScheme(Color(customSeedColor), isDarkMode)
    }
    val hexLabel = remember(customSeedColor) {
        CustomSeedColorEngine.formatHex(customSeedColor)
    }

    Surface(
        shape = CampusShapeTokens.large,
        color = derivedScheme.surfaceContainerLow,
        border = if (isSelected) {
            BorderStroke(2.dp, derivedScheme.primary)
        } else {
            BorderStroke(1.dp, derivedScheme.outlineVariant.copy(alpha = 0.72f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(CampusShapeTokens.large)
            .combinedClickable(
                onClick = {
                    if (isSelected) {
                        onOpenCustomizer()
                    } else {
                        onClickSelect()
                    }
                },
                onLongClick = onOpenCustomizer
            )
            .testTag("dialog_palette_custom")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Seed color swatch emblem
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CampusShapeTokens.medium)
                    .background(derivedScheme.primaryContainer)
                    .border(
                        width = 0.5.dp,
                        color = derivedScheme.onSurface.copy(alpha = 0.16f),
                        shape = CampusShapeTokens.medium
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Colorize,
                    contentDescription = null,
                    tint = derivedScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "自定义主色",
                        style = EmphasizedTypography.titleSmall,
                        color = derivedScheme.onSurface
                    )
                    if (isSelected) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(derivedScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "已选中自定义主色",
                                tint = derivedScheme.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                Text(
                    text = if (isSelected) {
                        "当前主色 $hexLabel · 点击或长按调整配色"
                    } else {
                        "挑选 1 个主色，自动生成整套深浅配色"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = derivedScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(top = 1.dp)
                ) {
                    listOf(
                        Color(customSeedColor),
                        derivedScheme.primary,
                        derivedScheme.secondary,
                        derivedScheme.tertiary
                    ).forEach { dotColor ->
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    width = 0.5.dp,
                                    color = derivedScheme.onSurface.copy(alpha = 0.22f),
                                    shape = CircleShape
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = hexLabel,
                        style = ChronoTypography.eyebrowCode,
                        color = derivedScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onOpenCustomizer,
                modifier = Modifier.testTag("custom_palette_edit_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "编辑自定义主色",
                    tint = derivedScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PaperPalettePreviewCard(
    palette: CampusPalette,
    isDarkMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewScheme = palette.colorScheme(isDarkMode)
    val accentColor = previewScheme.primary
    val secondaryColor = previewScheme.secondary
    val tertiaryColor = previewScheme.tertiary
    val isNocturne = palette == CampusPalette.NOCTURNE_CARBON

    OutlinedCard(
        onClick = onClick,
        shape = CampusShapeTokens.large,
        colors = CardDefaults.outlinedCardColors(
            containerColor = previewScheme.surfaceContainerLow
        ),
        border = if (isSelected) {
            BorderStroke(2.dp, accentColor)
        } else {
            BorderStroke(1.dp, previewScheme.outlineVariant)
        },
        modifier = modifier
            .heightIn(min = 112.dp)
            .testTag("dialog_palette_${palette.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CampusShapeTokens.small)
                        .background(previewScheme.surfaceContainerLowest)
                        .border(0.75.dp, previewScheme.outlineVariant.copy(alpha = 0.65f), CampusShapeTokens.small)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(26.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        if (isNocturne) listOf(tertiaryColor, accentColor)
                                        else listOf(accentColor, secondaryColor)
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(previewScheme.onSurface.copy(alpha = 0.80f))
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf(accentColor, secondaryColor, tertiaryColor).forEach { dot ->
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(dot)
                                            .border(
                                                width = 0.5.dp,
                                                color = previewScheme.onSurface.copy(alpha = 0.22f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.42f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(previewScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = palette.title,
                        style = EmphasizedTypography.titleSmall,
                        color = previewScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = palette.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = previewScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn(CampusMotion.effectsFast()) + scaleIn(CampusMotion.spatialFast()),
                exit = fadeOut(CampusMotion.effectsFast()) + scaleOut(CampusMotion.effectsFast()),
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "已选中${palette.title}",
                        tint = previewScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

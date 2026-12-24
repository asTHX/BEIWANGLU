package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.ChronoBadge
import com.example.ui.components.atelierHorizonGlow

/**
 * Chrono-Paper Atelier Theme & Paper Studio Bottom Sheet:
 * - Top live Mini Editorial Specimen Preview reflecting active palette / Material You / dark mode in real time.
 * - Android 12+ Material You Dynamic Color spotlight card with live 4-swatch preview.
 * - 2-column Paper-Ink Specimen Grid with crisp hairline rims and animated check seals.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PalettePickerBottomSheet(
    currentPalette: CampusPalette,
    isDarkMode: Boolean,
    useDynamicColor: Boolean = false,
    onSelectPalette: (CampusPalette) -> Unit,
    onToggleDynamicColor: ((Boolean) -> Unit)? = null,
    onToggleDarkMode: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val paletteRows = CampusPalette.entries.chunked(2)
    val spacing = LocalSpacing.current
    val supportsDynamicColor = DynamicWallpaperColorEngine.isSupported()
    val liveWallpaperSnapshot = rememberDynamicWallpaperSnapshot(enabled = supportsDynamicColor)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
        }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.space250)
                .padding(bottom = spacing.space300),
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
                        text = if (supportsDynamicColor && useDynamicColor) {
                            "当前生效：Material You 动态壁纸取色"
                        } else {
                            "当前生效：${currentPalette.title} · ${if (isDarkMode) "深色护眼" else "浅色纸感"}"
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

            // Live Mini Editorial Specimen Preview (reacts immediately to active theme)
            LiveThemeSpecimenPreview(
                activeLabel = if (supportsDynamicColor && useDynamicColor) "Material You" else currentPalette.title,
                isDarkMode = isDarkMode
            )

            // Material You Dynamic Color Card (Android 12+)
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
                                                    0.6.dp,
                                                    MaterialTheme.colorScheme.outlineVariant,
                                                    CircleShape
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
                modifier = Modifier.alpha(if (useDynamicColor && supportsDynamicColor) 0.72f else 1f)
            ) {
                paletteRows.forEach { rowPalettes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md)
                    ) {
                        rowPalettes.forEach { palette ->
                            PaperPalettePreviewCard(
                                palette = palette,
                                isDarkMode = isDarkMode,
                                isSelected = !useDynamicColor && palette == currentPalette,
                                onClick = {
                                    onSelectPalette(palette)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowPalettes.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live interactive preview card demonstrating how the currently active ColorScheme
 * renders typography, tabular numerals, accent pills, and paper surfaces.
 */
@Composable
private fun LiveThemeSpecimenPreview(
    activeLabel: String,
    isDarkMode: Boolean
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CampusShapeTokens.large,
        color = scheme.surface,
        border = CampusDepth.hairlineBorder(emphasis = true),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierHorizonGlow(intensity = 0.85f)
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        scheme.primary,
                        scheme.secondary,
                        scheme.tertiary,
                        scheme.surfaceContainerHighest
                    ).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(0.5.dp, scheme.outlineVariant, CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "$activeLabel · ${if (isDarkMode) "夜间" else "日间"}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurfaceVariant
                    )
                }
                ChronoBadge(
                    text = "LIVE SPECIMEN",
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer
                )
            }

            // Mini Editorial DDL card specimen
            Surface(
                shape = CampusShapeTokens.medium,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                .background(Brush.verticalGradient(listOf(scheme.primary, scheme.tertiary)))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "高等数学 · 期末总复习纲要",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "第 14 周 · 周五 23:59 截稿",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = scheme.primary
                    ) {
                        Text(
                            text = "03d",
                            style = ChronoTypography.telemetryPill,
                            color = scheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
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
                                    Brush.verticalGradient(listOf(accentColor, secondaryColor))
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
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(secondaryColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(tertiaryColor)
                                )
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

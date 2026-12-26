package com.example.ui.pomodoro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusRadius
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.solidMutedTextOnSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class BriefingCardStyle(val label: String) {
    BOOKPLATE("本周学途手账"),
    COMPACT("精简数据简报")
}

data class FocusBriefingData(
    val periodLabel: String,
    val dateRangeText: String,
    val academicWeekText: String,
    val totalMinutes: Int,
    val completedRounds: Int,
    val completedTodosCount: Int,
    val topCategories: List<CategorySlice>,
    val effectiveSessionCount: Int = completedRounds,
    val latestSessionEndTimeText: String? = null
)

internal fun resolveWeeklySealLabel(
    completedTodos: Int,
    completedRounds: Int,
    totalMinutes: Int
): String = when {
    totalMinutes >= 300 || completedRounds >= 10 -> "心流拉满"
    completedTodos >= 5 -> "死线突围"
    totalMinutes >= 60 || completedTodos >= 1 -> "稳扎稳打"
    else -> "蓄力启程"
}

internal fun formatBriefingDurationLabel(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    return when {
        safe <= 0 -> "0 分钟"
        safe < 60 -> "$safe 分钟"
        safe % 60 == 0 -> "${safe / 60} 小时"
        else -> "${safe / 60} 小时 ${safe % 60} 分钟"
    }
}

internal fun buildBookplateCompanionQuote(briefing: FocusBriefingData): String {
    val latestTime = briefing.latestSessionEndTimeText?.trim().orEmpty()
    val latestHour = latestTime.substringBefore(":").toIntOrNull()
    val isLateNight = latestHour != null && (latestHour >= 22 || latestHour <= 4)
    val topCat = briefing.topCategories.firstOrNull()
    return when {
        isLateNight ->
            "最晚一次静心收尾在 $latestTime，纸墨留存此刻沉淀"
        topCat != null && topCat.minutes >= 45 ->
            "本周期在「${topCat.label}」投入最多，累计沉淀 ${formatBriefingDurationLabel(topCat.minutes)}"
        briefing.effectiveSessionCount > 0 ->
            "本周期共完成 ${briefing.effectiveSessionCount} 次有效专注，步履沉稳有序"
        else ->
            "提笔落墨，记录这一程的每一次笃定出发"
    }
}

@Composable
fun FocusBriefingPreviewDialog(
    briefing: FocusBriefingData,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var cardStyle by rememberSaveable { mutableStateOf(BriefingCardStyle.BOOKPLATE) }
    var isSavingImage by remember { mutableStateOf(false) }
    var isSharingImage by remember { mutableStateOf(false) }
    var inlineFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(inlineFeedback) {
        if (inlineFeedback != null) {
            delay(2200L)
            inlineFeedback = null
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val top3 = remember(briefing.topCategories) { briefing.topCategories.take(3) }
    val sealText = remember(briefing.completedTodosCount, briefing.completedRounds, briefing.totalMinutes) {
        resolveWeeklySealLabel(
            completedTodos = briefing.completedTodosCount,
            completedRounds = briefing.completedRounds,
            totalMinutes = briefing.totalMinutes
        )
    }
    val companionQuote = remember(briefing) { buildBookplateCompanionQuote(briefing) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .verticalScroll(rememberScrollState())
                    .testTag("focus_briefing_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // M3E Segmented Style Switcher + Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BriefingCardStyle.entries.forEach { style ->
                                val selected = cardStyle == style
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) colorScheme.primaryContainer else Color.Transparent,
                                    animationSpec = CampusMotion.effectsFast(),
                                    label = "briefing_style_bg_${style.name}"
                                )
                                val pillFg by animateColorAsState(
                                    targetValue = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                    animationSpec = CampusMotion.effectsFast(),
                                    label = "briefing_style_fg_${style.name}"
                                )
                                Surface(
                                    shape = CampusShapeTokens.pill,
                                    color = pillBg,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(CampusShapeTokens.pill)
                                        .clickable(role = Role.Tab) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            cardStyle = style
                                        }
                                        .testTag("briefing_style_${style.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = style.label,
                                            style = if (selected) EmphasizedTypography.labelLarge else MaterialTheme.typography.labelLarge,
                                            color = pillFg,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("briefing_close_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "关闭复盘卡",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Card Preview (Paper-Ink Bookplate vs Compact Briefing)
                if (cardStyle == BriefingCardStyle.BOOKPLATE) {
                    BookplateJournalPreviewCard(
                        briefing = briefing,
                        sealText = sealText,
                        companionQuote = companionQuote
                    )
                } else {
                    CompactBriefingPreviewCard(
                        briefing = briefing,
                        top3 = top3
                    )
                }

                // Inline feedback pill
                AnimatedVisibility(
                    visible = !inlineFeedback.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = inlineFeedback.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }

                // Action Row: Save PNG / System Share / Copy Markdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val busy = isSavingImage || isSharingImage
                    Button(
                        onClick = {
                            if (busy) return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isSavingImage = true
                            scope.launch {
                                val result = saveBriefingImageToGallery(
                                    context = context,
                                    briefing = briefing,
                                    style = cardStyle,
                                    sealText = sealText,
                                    companionQuote = companionQuote,
                                    backgroundArgb = colorScheme.background.toArgb(),
                                    surfaceArgb = colorScheme.surfaceContainerLow.toArgb(),
                                    onSurfaceArgb = colorScheme.onSurface.toArgb(),
                                    onSurfaceVariantArgb = colorScheme.onSurfaceVariant.toArgb(),
                                    primaryArgb = colorScheme.primary.toArgb(),
                                    secondaryArgb = colorScheme.secondary.toArgb(),
                                    outlineVariantArgb = colorScheme.outlineVariant.toArgb(),
                                    trackArgb = colorScheme.surfaceContainerHigh.toArgb()
                                )
                                isSavingImage = false
                                result.onSuccess {
                                    inlineFeedback = "已保存高清手账图至系统相册"
                                    onShowMessage("已保存高清复盘图至相册")
                                }.onFailure { err ->
                                    val msg = err.localizedMessage ?: "保存失败，请稍后重试"
                                    inlineFeedback = msg
                                    onShowMessage(msg)
                                }
                            }
                        },
                        enabled = !busy,
                        shape = CampusShapeTokens.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1.15f)
                            .heightIn(min = 50.dp)
                            .testTag("briefing_save_image_btn")
                    ) {
                        if (isSavingImage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("生成中…", style = EmphasizedTypography.labelLarge, maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("保存相册", style = EmphasizedTypography.labelLarge, maxLines = 1)
                        }
                    }

                    Button(
                        onClick = {
                            if (busy) return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isSharingImage = true
                            scope.launch {
                                val result = shareBriefingImageViaSystemSheet(
                                    context = context,
                                    briefing = briefing,
                                    style = cardStyle,
                                    sealText = sealText,
                                    companionQuote = companionQuote,
                                    backgroundArgb = colorScheme.background.toArgb(),
                                    surfaceArgb = colorScheme.surfaceContainerLow.toArgb(),
                                    onSurfaceArgb = colorScheme.onSurface.toArgb(),
                                    onSurfaceVariantArgb = colorScheme.onSurfaceVariant.toArgb(),
                                    primaryArgb = colorScheme.primary.toArgb(),
                                    secondaryArgb = colorScheme.secondary.toArgb(),
                                    outlineVariantArgb = colorScheme.outlineVariant.toArgb(),
                                    trackArgb = colorScheme.surfaceContainerHigh.toArgb()
                                )
                                isSharingImage = false
                                result.onFailure { err ->
                                    val msg = err.localizedMessage ?: "拉起系统分享失败"
                                    inlineFeedback = msg
                                    onShowMessage(msg)
                                }
                            }
                        },
                        enabled = !busy,
                        shape = CampusShapeTokens.pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("briefing_system_share_btn")
                    ) {
                        if (isSharingImage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colorScheme.onSecondaryContainer
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("系统分享", style = EmphasizedTypography.labelLarge, maxLines = 1)
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val markdown = buildMarkdownBriefing(briefing, sealText, companionQuote)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("学途手账简报", markdown))
                                inlineFeedback = "已复制文本版学情简报"
                                onShowMessage("已复制文本简报至剪贴板")
                            }
                            .testTag("briefing_copy_text_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "复制文本简报",
                                tint = colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookplateJournalPreviewCard(
    briefing: FocusBriefingData,
    sealText: String,
    companionQuote: String
) {
    val colorScheme = MaterialTheme.colorScheme
    val topCat = briefing.topCategories.firstOrNull()
    val sealColor = Color(0xFFB83B2E) // Classic Cinnabar Ink Seal

    Surface(
        shape = RoundedCornerShape(CampusRadius.sheet),
        color = colorScheme.background,
        tonalElevation = 0.dp,
        shadowElevation = if (CampusDepth.isDarkTheme()) 0.dp else 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("briefing_preview_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .atelierHorizonGlow(intensity = 0.7f, fadeToBottom = true)
                .padding(14.dp)
        ) {
            // Subtle Ex-Libris bookplate inner decorative frame
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .background(colorScheme.surfaceContainerLow.copy(alpha = 0.72f))
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Header with dynamic cinnabar seal stamp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${briefing.academicWeekText} · 学途手账",
                                style = EmphasizedTypography.headlineSmall,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "${briefing.periodLabel} · ${briefing.dateRangeText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }

                        // Rotated -8° Cinnabar Seal Stamp
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = sealColor.copy(alpha = 0.08f),
                            border = BorderStroke(1.5.dp, sealColor.copy(alpha = 0.78f)),
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .rotate(-8f)
                                .testTag("briefing_seal_stamp")
                        ) {
                            Text(
                                text = sealText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.5.sp
                                ),
                                color = sealColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.38f)
                    )

                    // 3 Tabular KPI Columns
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BookplateKpiCell(
                            label = "攻克任务",
                            value = "${briefing.completedTodosCount}",
                            unit = "项",
                            modifier = Modifier.weight(1f)
                        )
                        BookplateKpiCell(
                            label = "深度专注",
                            value = "${briefing.totalMinutes}",
                            unit = "分钟",
                            modifier = Modifier.weight(1.15f)
                        )
                        BookplateKpiCell(
                            label = "最常投入",
                            value = topCat?.label ?: "自由自习",
                            unit = topCat?.let { "${it.minutes} 分钟" } ?: "${briefing.completedRounds} 轮",
                            isTextValue = true,
                            modifier = Modifier.weight(1.15f)
                        )
                    }

                    // Top categories mini bar breakdown (if available)
                    if (briefing.topCategories.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            briefing.topCategories.take(3).forEach { slice ->
                                val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(slice.color)
                                            )
                                            Text(
                                                text = slice.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = "${slice.minutes} 分钟 · $pct%",
                                            style = ChronoTypography.eyebrowCode,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.surfaceContainerHigh)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(slice.ratio.coerceIn(0.06f, 1f))
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(slice.color)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Companion quote block
                    Surface(
                        shape = CampusShapeTokens.medium,
                        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "「$companionQuote」",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 19.sp
                            ),
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }

                    // Footer watermark
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "学途备忘录",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                            color = colorScheme.solidMutedTextOnSurface(0.58f)
                        )
                        Text(
                            text = "纸墨藏书票 · ${briefing.completedRounds} 轮番茄",
                            style = ChronoTypography.eyebrowCode,
                            color = colorScheme.solidMutedTextOnSurface(0.55f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookplateKpiCell(
    label: String,
    value: String,
    unit: String,
    isTextValue: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = CampusShapeTokens.medium,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = if (isTextValue) {
                    EmphasizedTypography.titleMedium
                } else {
                    ChronoTypography.countdownValue.copy(fontSize = 22.sp)
                },
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = unit,
                style = ChronoTypography.eyebrowCode.copy(fontSize = 10.sp),
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactBriefingPreviewCard(
    briefing: FocusBriefingData,
    top3: List<CategorySlice>
) {
    val colorScheme = MaterialTheme.colorScheme
    val mutedLabelColor = colorScheme.solidMutedTextOnSurface(0.76f)

    Surface(
        shape = RoundedCornerShape(CampusRadius.sheet),
        color = CampusDepth.editorialCardContainer(),
        tonalElevation = 0.dp,
        shadowElevation = if (CampusDepth.isDarkTheme()) 0.dp else 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("briefing_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CampusSpacing.xl, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(CampusSpacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "精简数据简报",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
                Text(
                    text = "${briefing.periodLabel} · ${briefing.dateRangeText} · ${briefing.academicWeekText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(
                thickness = 0.6.dp,
                color = colorScheme.onSurface.copy(alpha = 0.08f)
            )

            Column(verticalArrangement = Arrangement.spacedBy(CampusSpacing.xs)) {
                Text(
                    text = "累计专注时长",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedLabelColor
                )
                Row(horizontalArrangement = Arrangement.spacedBy(CampusSpacing.xs)) {
                    Text(
                        text = "${briefing.totalMinutes}",
                        style = MaterialTheme.typography.displayLarge,
                        color = colorScheme.onSurface,
                        modifier = Modifier.alignByBaseline()
                    )
                    Text(
                        text = "分钟",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline()
                    )
                    if (briefing.totalMinutes >= 60) {
                        val h = briefing.totalMinutes / 60
                        val m = briefing.totalMinutes % 60
                        Text(
                            text = "≈ ${h}h ${m}m",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.primary,
                            modifier = Modifier
                                .alignByBaseline()
                                .padding(start = CampusSpacing.xs)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CampusSpacing.lg)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("完成番茄轮次", style = MaterialTheme.typography.labelSmall, color = mutedLabelColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${briefing.completedRounds}",
                            style = ChronoTypography.countdownValue.copy(fontSize = 26.sp),
                            color = colorScheme.onSurface,
                            modifier = Modifier.alignByBaseline()
                        )
                        Text(
                            text = "轮",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("已完成待办", style = MaterialTheme.typography.labelSmall, color = mutedLabelColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${briefing.completedTodosCount}",
                            style = ChronoTypography.countdownValue.copy(fontSize = 26.sp),
                            color = colorScheme.onSurface,
                            modifier = Modifier.alignByBaseline()
                        )
                        Text(
                            text = "项",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }
            }

            if (top3.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("专注投入前三分类", style = MaterialTheme.typography.labelSmall, color = mutedLabelColor)
                    top3.forEach { slice ->
                        val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = slice.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "${slice.minutes} 分钟 · $pct%",
                                style = ChronoTypography.eyebrowCode,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = "学途备忘录",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                color = colorScheme.solidMutedTextOnSurface(0.55f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun buildMarkdownBriefing(
    briefing: FocusBriefingData,
    sealText: String,
    companionQuote: String
): String = buildString {
    appendLine("【学途备忘录 · ${briefing.academicWeekText}学途手账】")
    appendLine("周期：${briefing.periodLabel}（${briefing.dateRangeText}）｜状态印章：「$sealText」")
    appendLine("- 累计专注：${formatBriefingDurationLabel(briefing.totalMinutes)}（${briefing.completedRounds} 轮完整番茄）")
    appendLine("- 攻克任务：${briefing.completedTodosCount} 项")
    if (briefing.topCategories.isNotEmpty()) {
        appendLine("- 投入前三分类：")
        briefing.topCategories.take(3).forEachIndexed { idx, slice ->
            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
            appendLine("  ${idx + 1}. ${slice.label}：${slice.minutes} 分钟（$pct%）")
        }
    }
    append("「$companionQuote」")
}

private suspend fun renderBriefingBitmap(
    briefing: FocusBriefingData,
    style: BriefingCardStyle,
    sealText: String,
    companionQuote: String,
    backgroundArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    primaryArgb: Int,
    secondaryArgb: Int,
    outlineVariantArgb: Int,
    trackArgb: Int
): Bitmap = withContext(Dispatchers.Default) {
    val width = 1080
    val height = 1560
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (style == BriefingCardStyle.BOOKPLATE) {
        drawBookplatePosterCanvas(
            canvas = canvas,
            width = width,
            height = height,
            briefing = briefing,
            sealText = sealText,
            companionQuote = companionQuote,
            backgroundArgb = backgroundArgb,
            surfaceArgb = surfaceArgb,
            onSurfaceArgb = onSurfaceArgb,
            onSurfaceVariantArgb = onSurfaceVariantArgb,
            primaryArgb = primaryArgb,
            outlineVariantArgb = outlineVariantArgb,
            trackArgb = trackArgb
        )
    } else {
        drawCompactBriefingCanvas(
            canvas = canvas,
            width = width,
            height = height,
            briefing = briefing,
            backgroundArgb = backgroundArgb,
            surfaceArgb = surfaceArgb,
            onSurfaceArgb = onSurfaceArgb,
            onSurfaceVariantArgb = onSurfaceVariantArgb,
            primaryArgb = primaryArgb,
            trackArgb = trackArgb
        )
    }
    bitmap
}

private suspend fun saveBriefingImageToGallery(
    context: Context,
    briefing: FocusBriefingData,
    style: BriefingCardStyle,
    sealText: String,
    companionQuote: String,
    backgroundArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    primaryArgb: Int,
    secondaryArgb: Int,
    outlineVariantArgb: Int,
    trackArgb: Int
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = renderBriefingBitmap(
            briefing = briefing,
            style = style,
            sealText = sealText,
            companionQuote = companionQuote,
            backgroundArgb = backgroundArgb,
            surfaceArgb = surfaceArgb,
            onSurfaceArgb = onSurfaceArgb,
            onSurfaceVariantArgb = onSurfaceVariantArgb,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            outlineVariantArgb = outlineVariantArgb,
            trackArgb = trackArgb
        )
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "XueTu_Journal_$timestamp.png"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/XueTuMemo")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建相册图片文件")
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 编码失败")
                }
            } ?: throw IllegalStateException("无法写入相册输出流")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } finally {
            bitmap.recycle()
        }
    }
}

private suspend fun shareBriefingImageViaSystemSheet(
    context: Context,
    briefing: FocusBriefingData,
    style: BriefingCardStyle,
    sealText: String,
    companionQuote: String,
    backgroundArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    primaryArgb: Int,
    secondaryArgb: Int,
    outlineVariantArgb: Int,
    trackArgb: Int
): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = renderBriefingBitmap(
            briefing = briefing,
            style = style,
            sealText = sealText,
            companionQuote = companionQuote,
            backgroundArgb = backgroundArgb,
            surfaceArgb = surfaceArgb,
            onSurfaceArgb = onSurfaceArgb,
            onSurfaceVariantArgb = onSurfaceVariantArgb,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            outlineVariantArgb = outlineVariantArgb,
            trackArgb = trackArgb
        )
        val shareDir = File(context.cacheDir, "briefing_share").apply { mkdirs() }
        val file = File(shareDir, "xuetu_journal_latest.png")
        try {
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("PNG 编码失败")
                }
            }
        } finally {
            bitmap.recycle()
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "学途备忘录 · ${briefing.academicWeekText}学途手账")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "分享学途手账").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        withContext(Dispatchers.Main) {
            context.startActivity(chooser)
        }
    }
}

private fun drawBookplatePosterCanvas(
    canvas: Canvas,
    width: Int,
    height: Int,
    briefing: FocusBriefingData,
    sealText: String,
    companionQuote: String,
    backgroundArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    primaryArgb: Int,
    outlineVariantArgb: Int,
    trackArgb: Int
) {
    // 1. Paper-ink backdrop + subtle top horizon glow
    canvas.drawColor(backgroundArgb)
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            0f,
            height * 0.34f,
            withAlpha(primaryArgb, 0.14f),
            withAlpha(primaryArgb, 0f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height * 0.34f, glowPaint)

    // 2. Ex-Libris bookplate card & hairline decorative frame
    val outerRect = RectF(64f, 76f, width - 64f, height - 76f)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceArgb }
    canvas.drawRoundRect(outerRect, 48f, 48f, cardPaint)

    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(outlineVariantArgb, 0.42f)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    canvas.drawRoundRect(outerRect, 48f, 48f, framePaint)

    val left = 124f
    val right = width - 124f
    val contentWidth = right - left
    var y = 196f

    // 3. Title & date range
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 56f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("${briefing.academicWeekText} · 学途手账", left, y, titlePaint)
    y += 58f

    val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 32f
    }
    canvas.drawText("${briefing.periodLabel} · ${briefing.dateRangeText}", left, y, subtitlePaint)

    // 4. Rotated -8° Cinnabar Seal Stamp
    val cinnabarArgb = 0xFFB83B2E.toInt()
    canvas.save()
    canvas.translate(right - 118f, 186f)
    canvas.rotate(-8f)
    val sealBgRect = RectF(-106f, -44f, 106f, 44f)
    val sealFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(cinnabarArgb, 0.10f) }
    val sealStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(cinnabarArgb, 0.85f)
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    canvas.drawRoundRect(sealBgRect, 16f, 16f, sealFillPaint)
    canvas.drawRoundRect(sealBgRect, 16f, 16f, sealStrokePaint)
    val sealTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cinnabarArgb
        textSize = 36f
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText(sealText, 0f, 13f, sealTextPaint)
    canvas.restore()

    y += 52f
    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(outlineVariantArgb, 0.45f)
        strokeWidth = 2f
    }
    canvas.drawLine(left, y, right, y, dividerPaint)
    y += 52f

    // 5. Three Tabular KPI Tiles
    val tileGap = 24f
    val tileW = (contentWidth - tileGap * 2) / 3f
    val tileH = 216f
    val topCat = briefing.topCategories.firstOrNull()
    val kpis = listOf(
        Triple("攻克任务", "${briefing.completedTodosCount}", "项"),
        Triple("深度专注", "${briefing.totalMinutes}", "分钟"),
        Triple("最常投入", topCat?.label?.take(5) ?: "自由自习", topCat?.let { "${it.minutes} 分钟" } ?: "${briefing.completedRounds} 轮")
    )
    val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(trackArgb, 0.85f) }
    val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 28f
    }
    val kpiNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 56f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val kpiTextValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 42f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val kpiUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        textSize = 26f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    kpis.forEachIndexed { idx, (label, value, unit) ->
        val tx = left + idx * (tileW + tileGap)
        canvas.drawRoundRect(RectF(tx, y, tx + tileW, y + tileH), 28f, 28f, tilePaint)
        canvas.drawText(label, tx + 24f, y + 54f, kpiLabelPaint)
        val valPaint = if (idx == 2) kpiTextValPaint else kpiNumPaint
        canvas.drawText(value, tx + 24f, y + 132f, valPaint)
        canvas.drawText(unit, tx + 24f, y + 184f, kpiUnitPaint)
    }
    y += tileH + 74f

    // 6. Top 3 Category Distribution Bars
    val sectionLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 30f
    }
    canvas.drawText("时间投入分布", left, y, sectionLabelPaint)
    y += 54f

    val top3 = briefing.topCategories.take(3)
    if (top3.isEmpty()) {
        val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(onSurfaceVariantArgb, 0.7f)
            textSize = 32f
        }
        canvas.drawText("本周期尚无分类专注记录，开启一轮番茄即可点亮分布", left, y + 12f, emptyPaint)
        y += 96f
    } else {
        val catNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceArgb
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val catValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceVariantArgb
            textSize = 28f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackArgb }

        top3.forEach { slice ->
            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slice.color.toArgb() }
            canvas.drawCircle(left + 12f, y - 10f, 9f, dotPaint)
            canvas.drawText(slice.label, left + 36f, y, catNamePaint)
            canvas.drawText("${slice.minutes} 分钟 · $pct%", right, y, catValPaint)
            y += 24f
            canvas.drawRoundRect(RectF(left, y, right, y + 16f), 8f, 8f, barTrackPaint)
            val fillW = (contentWidth * slice.ratio.coerceIn(0.05f, 1f)).coerceAtLeast(16f)
            canvas.drawRoundRect(RectF(left, y, left + fillW, y + 16f), 8f, 8f, dotPaint)
            y += 72f
        }
    }

    // 7. Companion Quote Box
    val quoteBoxTop = (height - 420f).coerceAtLeast(y + 18f)
    val quoteBoxRect = RectF(left, quoteBoxTop, right, quoteBoxTop + 150f)
    canvas.drawRoundRect(quoteBoxRect, 28f, 28f, tilePaint)
    val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 28f
    }
    val quoteLines = wrapTextToTwoLines("「$companionQuote」", quotePaint, contentWidth - 64f)
    quoteLines.forEachIndexed { idx, line ->
        canvas.drawText(line, left + 32f, quoteBoxTop + 62f + idx * 44f, quotePaint)
    }

    // 8. Footer Watermark
    val footerY = height - 156f
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.65f)
        textSize = 28f
        letterSpacing = 0.24f
    }
    canvas.drawText("学途备忘录", left, footerY, brandPaint)

    val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.58f)
        textSize = 26f
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }
    canvas.drawText("纸墨藏书票 · ${briefing.completedRounds} 轮番茄", right, footerY, metaPaint)
}

private fun wrapTextToTwoLines(text: String, paint: Paint, maxWidth: Float): List<String> {
    if (paint.measureText(text) <= maxWidth) return listOf(text)
    var split = text.length
    while (split > 1 && paint.measureText(text.substring(0, split)) > maxWidth) {
        split--
    }
    // Avoid leaving 1~3 orphan characters (like "淀」") on the second line by breaking at natural punctuation
    val naturalBreak = text.substring(0, split).lastIndexOfAny(charArrayOf('，', '、', '·', '；', ' '))
    if (naturalBreak >= 4 && (text.length - split) <= 4) {
        val candidateFirst = text.substring(0, naturalBreak + 1).trimEnd()
        val candidateSecond = text.substring(naturalBreak + 1).trimStart()
        if (paint.measureText(candidateFirst) <= maxWidth && paint.measureText(candidateSecond) <= maxWidth) {
            return listOf(candidateFirst, candidateSecond)
        }
    }
    val first = text.substring(0, split)
    val remainder = text.substring(split)
    if (paint.measureText(remainder) <= maxWidth) return listOf(first, remainder)
    var end = remainder.length
    while (end > 1 && paint.measureText(remainder.substring(0, end) + "…") > maxWidth) {
        end--
    }
    return listOf(first, remainder.substring(0, end) + "…")
}

private fun drawCompactBriefingCanvas(
    canvas: Canvas,
    width: Int,
    height: Int,
    briefing: FocusBriefingData,
    backgroundArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int,
    onSurfaceVariantArgb: Int,
    primaryArgb: Int,
    trackArgb: Int
) {
    canvas.drawColor(backgroundArgb)
    val cardRect = RectF(64f, 76f, width - 64f, height - 76f)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceArgb }
    canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

    val left = 128f
    val right = width - 128f
    val contentWidth = right - left
    var y = 196f

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        letterSpacing = 0.08f
    }
    canvas.drawText(briefing.periodLabel, left, y, labelPaint)
    y += 54f

    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 36f
    }
    canvas.drawText("${briefing.dateRangeText} · ${briefing.academicWeekText}", left, y, datePaint)
    y += 56f

    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceArgb, 0.09f)
        strokeWidth = 2f
    }
    canvas.drawLine(left, y, right, y, dividerPaint)
    y += 72f

    val sectionLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.85f)
        textSize = 30f
    }
    canvas.drawText("累计专注时长", left, y, sectionLabelPaint)
    y += 126f

    val heroValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 128f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val heroText = "${briefing.totalMinutes}"
    canvas.drawText(heroText, left, y, heroValuePaint)
    val heroAdvance = heroValuePaint.measureText(heroText)

    val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 36f
    }
    canvas.drawText("分钟", left + heroAdvance + 18f, y - 8f, unitPaint)
    if (briefing.totalMinutes >= 60) {
        val h = briefing.totalMinutes / 60
        val m = briefing.totalMinutes % 60
        val approxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryArgb, 0.85f)
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("≈ ${h}h ${m}m", left + heroAdvance + 108f, y - 8f, approxPaint)
    }
    y += 96f

    val col2Left = left + contentWidth * 0.52f
    canvas.drawText("完成番茄轮次", left, y, sectionLabelPaint)
    canvas.drawText("已完成待办", col2Left, y, sectionLabelPaint)
    y += 70f

    val statNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceArgb
        textSize = 64f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val statUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onSurfaceVariantArgb
        textSize = 30f
    }

    val roundsStr = "${briefing.completedRounds}"
    canvas.drawText(roundsStr, left, y, statNumPaint)
    canvas.drawText("轮", left + statNumPaint.measureText(roundsStr) + 12f, y - 4f, statUnitPaint)

    val todosStr = "${briefing.completedTodosCount}"
    canvas.drawText(todosStr, col2Left, y, statNumPaint)
    canvas.drawText("项", col2Left + statNumPaint.measureText(todosStr) + 12f, y - 4f, statUnitPaint)
    y += 94f

    canvas.drawText("专注投入前三分类", left, y, sectionLabelPaint)
    y += 56f

    val top3 = briefing.topCategories.take(3)
    if (top3.isEmpty()) {
        val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(onSurfaceVariantArgb, 0.65f)
            textSize = 32f
        }
        canvas.drawText("本周期暂无分类专注记录", left, y + 10f, emptyPaint)
    } else {
        val catNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceArgb
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val catValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceVariantArgb
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(trackArgb, 0.72f)
        }

        top3.forEach { slice ->
            val pct = (slice.ratio * 100f).roundToInt().coerceIn(0, 100)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = slice.color.toArgb() }
            canvas.drawCircle(left + 12f, y - 11f, 10f, dotPaint)
            canvas.drawText(slice.label, left + 38f, y, catNamePaint)
            canvas.drawText("${slice.minutes} 分钟 · $pct%", right, y, catValPaint)
            y += 24f

            val barRect = RectF(left, y, right, y + 14f)
            canvas.drawRoundRect(barRect, 7f, 7f, trackPaint)
            val fillWidth = (contentWidth * slice.ratio.coerceIn(0.04f, 1f)).coerceAtLeast(14f)
            val fillRect = RectF(left, y, left + fillWidth, y + 14f)
            canvas.drawRoundRect(fillRect, 7f, 7f, dotPaint)
            y += 72f
        }
    }

    val footerLineY = height - 208f
    canvas.drawLine(left, footerLineY, right, footerLineY, dividerPaint)

    val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(onSurfaceVariantArgb, 0.55f)
        textSize = 26f
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.28f
    }
    canvas.drawText("学途备忘录", width / 2f, height - 144f, watermarkPaint)
}

private fun withAlpha(argb: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    return (argb and 0x00FFFFFF) or (a shl 24)
}

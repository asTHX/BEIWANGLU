package com.example.ui.editor

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryTag
import com.example.system.CampusAcademicHelper
import com.example.system.CustomAiClient
import com.example.system.CustomAiConfig
import com.example.system.ParsedCampusNotice
import com.example.system.atelierImeNavigationPadding
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTextField
import com.example.ui.components.MemoImageAttachmentCard
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun EditorGroupCard(
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = CampusDepth.editorialCardContainer(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = CampusDepth.hairlineBorder(),
        shadowElevation = CampusDepth.cardShadowElevation(),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow,
                    style = ChronoTypography.eyebrowCode,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
                )
            }
            content()
        }
    }
}

@Composable
internal fun EditorHairline() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

/**
 * Tactile two-option segmented pill toggle inside editor rows (replaces clunky radio buttons
 * while maintaining exact testTags and >= 48.dp touch targets).
 */
@Composable
internal fun EditorSegmentedOptionPair(
    leftLabel: String,
    leftSelected: Boolean,
    leftTag: String,
    onSelectLeft: () -> Unit,
    rightLabel: String,
    rightSelected: Boolean,
    rightTag: String,
    onSelectRight: () -> Unit,
    rightAccentError: Boolean = false
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CampusDepth.hairlineBorder()
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedPillCell(
                label = leftLabel,
                selected = leftSelected,
                accentError = false,
                onClick = onSelectLeft,
                tag = leftTag
            )
            SegmentedPillCell(
                label = rightLabel,
                selected = rightSelected,
                accentError = rightAccentError,
                onClick = onSelectRight,
                tag = rightTag
            )
        }
    }
}

@Composable
private fun SegmentedPillCell(
    label: String,
    selected: Boolean,
    accentError: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && accentError -> MaterialTheme.colorScheme.errorContainer
            selected -> MaterialTheme.colorScheme.primary
            else -> Color.Transparent
        },
        animationSpec = CampusMotion.effectsFast(),
        label = "editor_seg_bg_$tag"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            selected && accentError -> MaterialTheme.colorScheme.error
            selected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = CampusMotion.effectsFast(),
        label = "editor_seg_fg_$tag"
    )
    Surface(
        shape = CampusShapeTokens.pill,
        color = bgColor,
        contentColor = fgColor,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = if (selected) EmphasizedTypography.labelMedium else MaterialTheme.typography.labelMedium,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

/**
 * Visual DDL Gradient Reminder Timeline preview strip inside the Editor's Reminder Studio card:
 * displays active escalation nodes (e.g. 24h → 6h → 1h → DDL) with tabular numerals and optional alarm icon.
 */
@Composable
internal fun EditorGradientTimelineStrip(
    continuousHint: String?,
    smartGradientSummary: String?,
    usesSystemClock: Boolean
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = CampusDepth.hairlineBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!smartGradientSummary.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (usesSystemClock) {
                        Icon(
                            imageVector = Icons.Filled.AccessAlarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = smartGradientSummary,
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!continuousHint.isNullOrBlank()) {
                Text(
                    text = continuousHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Pinned keyboard-safe bottom formatting & attachment dock for narrow mobile screens.
 * Keeps Checklist, Bullet List, Image Insert, and Rich-Text Style buttons within effortless thumb reach.
 */
@Composable
internal fun EditorPinnedFormattingDock(
    activeBold: Boolean,
    activeItalic: Boolean,
    activeUnderline: Boolean,
    activeHighlight: Boolean,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onToggleHighlight: () -> Unit,
    onToggleChecklist: () -> Unit,
    onToggleBullet: () -> Unit,
    onInsertImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .horizontalFadingEdge()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FormatDockPill(
                    icon = Icons.Filled.Checklist,
                    label = "清单",
                    selected = false,
                    onClick = onToggleChecklist,
                    testTag = "format_checklist_btn"
                )
                FormatDockPill(
                    icon = Icons.Filled.FormatListBulleted,
                    label = "列表",
                    selected = false,
                    onClick = onToggleBullet,
                    testTag = "format_bullet_btn"
                )
                FormatDockPill(
                    icon = Icons.Filled.AddPhotoAlternate,
                    label = "插图",
                    selected = false,
                    onClick = onInsertImage,
                    testTag = "insert_image_btn"
                )

                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                )

                FormatDockIconToggle(
                    icon = Icons.Filled.FormatBold,
                    contentDescription = "加粗",
                    selected = activeBold,
                    onClick = onToggleBold,
                    testTag = "format_bold_btn"
                )
                FormatDockIconToggle(
                    icon = Icons.Filled.FormatItalic,
                    contentDescription = "斜体",
                    selected = activeItalic,
                    onClick = onToggleItalic,
                    testTag = "format_italic_btn"
                )
                FormatDockIconToggle(
                    icon = Icons.Filled.FormatUnderlined,
                    contentDescription = "下划线",
                    selected = activeUnderline,
                    onClick = onToggleUnderline,
                    testTag = "format_underline_btn"
                )
                FormatDockIconToggle(
                    icon = Icons.Filled.BorderColor,
                    contentDescription = "高亮",
                    selected = activeHighlight,
                    onClick = onToggleHighlight,
                    testTag = "format_highlight_btn"
                )
            }
        }
    }
}

@Composable
private fun FormatDockPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CampusShapeTokens.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CampusShapeTokens.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = EmphasizedTypography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun FormatDockIconToggle(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)) else null,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun EditorReminderPickerDialog(
    options: List<Pair<Int, String>>,
    selectedOffset: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AtelierDialog(
        onDismissRequest = onDismiss,
        title = "选择提醒时间",
        actions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("关闭", style = EmphasizedTypography.labelLarge)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (mins, label) ->
                val isCurrent = selectedOffset == mins
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onSelect(mins) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorRepeatPickerDialog(
    options: List<String>,
    selectedRule: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AtelierDialog(
        onDismissRequest = onDismiss,
        title = "选择重复周期",
        actions = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("关闭", style = EmphasizedTypography.labelLarge)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { option ->
                val isCurrent = selectedRule == option
                val displayLabel = if (option == "工作日") "工作日（周一至周五）" else option
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        Color.Transparent
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onSelect(option) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorCategoryManagerDialog(
    availableCategories: List<CategoryTag>,
    customCategoryInput: String,
    onInputChange: (String) -> Unit,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (CategoryTag) -> Unit,
    onDismiss: () -> Unit
) {
    AtelierDialog(
        onDismissRequest = onDismiss,
        title = "管理分类标签",
        actions = {
            TextButton(
                onClick = {
                    if (customCategoryInput.isNotBlank()) {
                        onAddCategory(customCategoryInput.trim())
                    }
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("完成", style = EmphasizedTypography.labelLarge)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AtelierTextField(
                    value = customCategoryInput,
                    onValueChange = onInputChange,
                    placeholder = "输入新分类名称",
                    modifier = Modifier.weight(1f)
                )
                AtelierPrimaryButton(
                    text = "添加",
                    onClick = {
                        if (customCategoryInput.isNotBlank()) {
                            onAddCategory(customCategoryInput.trim())
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            if (availableCategories.isNotEmpty()) {
                EditorHairline()
                Text(
                    text = "现有分类（点击右侧图标可删除）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableCategories.forEach { cat ->
                        val pastelBg = parseCategoryColor(cat.name)
                        val inkColor = parseCategoryInkColor(cat.name)
                        Surface(
                            color = CampusDepth.editorialCardContainer(),
                            shape = MaterialTheme.shapes.medium,
                            border = CampusDepth.hairlineBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = pastelBg,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.6f)),
                                        modifier = Modifier.size(12.dp)
                                    ) {}
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCategory(cat) },
                                    modifier = Modifier.testTag("editor_delete_category_${cat.name}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "删除分类 ${cat.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditorNoticeExtractDialog(
    context: Context,
    clipboardManager: ClipboardManager,
    availableCategories: List<CategoryTag>,
    noticeRawInput: String,
    onNoticeInputChange: (String) -> Unit,
    onApplyParsed: (ParsedCampusNotice) -> Unit,
    onDismiss: () -> Unit
) {
    val customAiConfig = remember { CustomAiConfig.load(context) }
    val extractScope = rememberCoroutineScope()
    var isAiExtracting by remember { mutableStateOf(false) }
    var aiExtractError by remember { mutableStateOf<String?>(null) }

    val livePreview = remember(noticeRawInput) {
        if (noticeRawInput.isBlank()) null
        else CampusAcademicHelper.parseCampusNoticeText(
            rawText = noticeRawInput,
            nowMillis = System.currentTimeMillis(),
            context = context
        )
    }

    AtelierDialog(
        onDismissRequest = { if (!isAiExtracting) onDismiss() },
        title = "群通知智能提取 DDL",
        actions = {
            TextButton(
                onClick = onDismiss,
                enabled = !isAiExtracting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("取消", style = EmphasizedTypography.labelLarge)
            }
            AtelierPrimaryButton(
                text = "一键填充",
                enabled = noticeRawInput.isNotBlank() && !isAiExtracting,
                onClick = {
                    if (noticeRawInput.isNotBlank()) {
                        val parsed = livePreview ?: CampusAcademicHelper.parseCampusNoticeText(
                            rawText = noticeRawInput,
                            nowMillis = System.currentTimeMillis(),
                            context = context
                        )
                        onApplyParsed(parsed)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_notice_extract_btn")
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "支持识别中文/数字日期（今天/明天/下周三/第8周周四）及时间段（下午2点半到4点、17:00前）：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AtelierTextField(
                value = noticeRawInput,
                onValueChange = {
                    onNoticeInputChange(it)
                    aiExtractError = null
                },
                placeholder = "粘贴或输入群通知，例如：明天下午2点半在教三302召开班会...",
                singleLine = false,
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.testTag("notice_extract_input")
            )

            if (livePreview != null) {
                val previewFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA) }
                val timeSummary = if (livePreview.startTimeMillis == livePreview.deadlineMillis) {
                    previewFormat.format(Date(livePreview.deadlineMillis))
                } else {
                    "${previewFormat.format(Date(livePreview.startTimeMillis))} ~ ${previewFormat.format(Date(livePreview.deadlineMillis))}"
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "实时预览 · 本地秒级识别",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = livePreview.title,
                            style = EmphasizedTypography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = timeSummary,
                            style = ChronoTypography.telemetryPill,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = buildString {
                                append("分类：${livePreview.category}")
                                if (livePreview.location.isNotBlank()) {
                                    append(" · 地点：${livePreview.location}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (customAiConfig.isConfigured) {
                OutlinedButton(
                    onClick = {
                        if (noticeRawInput.isBlank() || isAiExtracting) return@OutlinedButton
                        isAiExtracting = true
                        aiExtractError = null
                        val nowMs = System.currentTimeMillis()
                        val localFallback = livePreview ?: CampusAcademicHelper.parseCampusNoticeText(
                            rawText = noticeRawInput,
                            nowMillis = nowMs,
                            context = context
                        )
                        val weekBadge = CampusAcademicHelper.formatAcademicWeekBadge(context, nowMs)
                        extractScope.launch {
                            val result = CustomAiClient.parseCampusNoticeWithAi(
                                config = customAiConfig,
                                rawNoticeText = noticeRawInput,
                                nowMillis = nowMs,
                                academicWeekBadge = weekBadge,
                                availableCategories = availableCategories.map { it.name },
                                fallbackLocalParsed = localFallback
                            )
                            isAiExtracting = false
                            result.onSuccess { aiParsed ->
                                onApplyParsed(aiParsed)
                                onDismiss()
                            }.onFailure { err ->
                                aiExtractError = err.message ?: "AI 提取失败，可使用下方本地提取"
                            }
                        }
                    },
                    enabled = noticeRawInput.isNotBlank() && !isAiExtracting,
                    shape = CampusShapeTokens.pill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_deep_extract_btn")
                ) {
                    if (isAiExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI 正在深度解析群通知...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("AI 深度提取（${customAiConfig.preset.displayName}）")
                    }
                }
            }

            if (!aiExtractError.isNullOrBlank()) {
                Text(
                    text = aiExtractError.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        onNoticeInputChange("通知：请同学们于明天下午2点半到4点在教三302参加《操作系统》课程设计答辩，请准时到场。")
                        aiExtractError = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("填入示例群通知")
                }
                TextButton(
                    onClick = {
                        val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                        if (clip.isNotEmpty()) {
                            onNoticeInputChange(clip)
                            aiExtractError = null
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("读取剪贴板")
                }
            }
        }
    }
}

@Composable
internal fun EditorImageAttachmentGrid(
    images: List<String>,
    onImageClick: (Int) -> Unit,
    onImageRemove: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (images.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            images.size == 1 -> {
                MemoImageAttachmentCard(
                    uriString = images[0],
                    modifier = Modifier.fillMaxWidth(),
                    height = 180.dp,
                    onClick = { onImageClick(0) },
                    onRemove = { onImageRemove(0) }
                )
            }
            images.size in 2..4 -> {
                val chunked = images.chunked(2)
                chunked.forEachIndexed { rowIndex, rowImages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowImages.forEachIndexed { colIndex, uriStr ->
                            val actualIndex = rowIndex * 2 + colIndex
                            MemoImageAttachmentCard(
                                uriString = uriStr,
                                modifier = Modifier.weight(1f),
                                height = 120.dp,
                                onClick = { onImageClick(actualIndex) },
                                onRemove = { onImageRemove(actualIndex) }
                            )
                        }
                        if (rowImages.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            else -> {
                val chunked = images.chunked(3)
                chunked.forEachIndexed { rowIndex, rowImages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowImages.forEachIndexed { colIndex, uriStr ->
                            val actualIndex = rowIndex * 3 + colIndex
                            MemoImageAttachmentCard(
                                uriString = uriStr,
                                modifier = Modifier.weight(1f),
                                height = 95.dp,
                                onClick = { onImageClick(actualIndex) },
                                onRemove = { onImageRemove(actualIndex) }
                            )
                        }
                        repeat(3 - rowImages.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

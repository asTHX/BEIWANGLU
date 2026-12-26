package com.example.ui.assistant

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryTag
import com.example.system.CampusAcademicHelper
import com.example.system.CustomAiClient
import com.example.system.CustomAiConfig
import com.example.system.MemoTimeEngine
import com.example.system.ReminderSchedulePolicy
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTextField
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Lightweight half-screen M3E modal sheet launched directly from Android ACTION_SEND
 * or ACTION_PROCESS_TEXT intents. Strictly consumes only explicit Intent text (never clipboard).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickShareDdlExtractSheet(
    rawSharedText: String,
    sourceLabel: String,
    availableCategories: List<CategoryTag>,
    defaultCategory: String,
    defaultReminderOffsetMinutes: Int,
    defaultReminderMode: String,
    defaultShowInCountdown: Boolean,
    defaultDueHour: Int,
    defaultDueMinute: Int,
    onSaveMemo: (
        title: String,
        plainContent: String,
        category: String,
        startTimeMillis: Long,
        deadlineMillis: Long,
        reminderMillis: Long,
        reminderOffsetMinutes: Int,
        reminderMode: String,
        location: String,
        showInCountdown: Boolean,
        priority: Long
    ) -> Unit,
    onFinished: (saved: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customAiConfig = remember(context) { CustomAiConfig.load(context) }

    val parsedInitial = remember(rawSharedText) {
        CampusAcademicHelper.parseCampusNoticeText(
            rawText = rawSharedText,
            nowMillis = System.currentTimeMillis(),
            context = context
        )
    }

    val initialCategory = remember(parsedInitial, availableCategories, defaultCategory) {
        val parsedCat = parsedInitial.category
        if (availableCategories.any { it.name == parsedCat }) {
            parsedCat
        } else {
            ReminderSchedulePolicy.resolveDefaultCategory(
                savedCategory = defaultCategory,
                availableCategories = availableCategories
            )
        }
    }

    val fallbackDeadline = remember(defaultDueHour, defaultDueMinute) {
        ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
            nowMillis = System.currentTimeMillis(),
            defaultHour = defaultDueHour,
            defaultMinute = defaultDueMinute
        )
    }

    var title by remember(rawSharedText) { mutableStateOf(parsedInitial.title) }
    var plainContent by remember(rawSharedText) { mutableStateOf(parsedInitial.plainContent) }
    var selectedCategory by remember(rawSharedText) { mutableStateOf(initialCategory) }
    var location by remember(rawSharedText) { mutableStateOf(parsedInitial.location) }
    var startTimeMillis by remember(rawSharedText) { mutableLongStateOf(parsedInitial.startTimeMillis) }
    var deadlineMillis by remember(rawSharedText) {
        mutableLongStateOf(
            if (parsedInitial.deadlineMillis > 0L) parsedInitial.deadlineMillis else fallbackDeadline
        )
    }

    var isAiRefining by remember { mutableStateOf(false) }
    var aiStatusHint by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingPickedYmd by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }

    val dateTimeFmt = remember { SimpleDateFormat("yyyy 年 MM 月 dd 日 HH:mm", Locale.CHINA) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!isAiRefining) onFinished(false) },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "快速提取 DDL",
                        style = EmphasizedTypography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$sourceLabel · 已自动解析标题、时间与分类",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onFinished(false) },
                    enabled = !isAiRefining,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_share_cancel_btn")
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
            }

            // Original shared snippet preview (read-only, borderless M3E tonal surface)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "原文片段",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = rawSharedText.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Optional BYOK AI deep refinement chip (only shown if user configured AI)
            if (customAiConfig.isConfigured) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(enabled = !isAiRefining) {
                            isAiRefining = true
                            aiStatusHint = null
                            scope.launch {
                                val nowMs = System.currentTimeMillis()
                                val weekBadge = CampusAcademicHelper.formatAcademicWeekBadge(context, nowMs)
                                val res = CustomAiClient.parseCampusNoticeWithAi(
                                    config = customAiConfig,
                                    rawNoticeText = rawSharedText,
                                    nowMillis = nowMs,
                                    academicWeekBadge = weekBadge,
                                    availableCategories = availableCategories.map { it.name },
                                    fallbackLocalParsed = parsedInitial
                                )
                                isAiRefining = false
                                res.onSuccess { aiParsed ->
                                    title = aiParsed.title
                                    plainContent = aiParsed.plainContent
                                    if (availableCategories.any { it.name == aiParsed.category }) {
                                        selectedCategory = aiParsed.category
                                    }
                                    if (aiParsed.location.isNotBlank()) {
                                        location = aiParsed.location
                                    }
                                    startTimeMillis = aiParsed.startTimeMillis
                                    if (aiParsed.deadlineMillis > 0L) {
                                        deadlineMillis = aiParsed.deadlineMillis
                                    }
                                    aiStatusHint = "已通过已配置 AI 更新解析结果"
                                }.onFailure { err ->
                                    aiStatusHint = "AI 解析失败，已保留离线规则结果：${err.message ?: "请检查网络"}"
                                }
                            }
                        }
                        .testTag("quick_share_ai_refine_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isAiRefining) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = if (isAiRefining) "正在调用已配置 AI 复核…" else "用已配置 AI 复核解析",
                            style = EmphasizedTypography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (!aiStatusHint.isNullOrBlank()) {
                Text(
                    text = aiStatusHint!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Editable Title
            AtelierTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = "任务标题",
                singleLine = true,
                modifier = Modifier.testTag("quick_share_title_input")
            )

            // Deadline Selector Card (borderless M3E tonal surface)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clickable { showDatePicker = true }
                    .testTag("quick_share_pick_deadline_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = "截止时间",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "截止时间",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = dateTimeFmt.format(Date(deadlineMillis)),
                        style = ChronoTypography.telemetryPill,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Category Chips Row
            val categoriesToShow = remember(availableCategories) {
                availableCategories.ifEmpty { com.example.data.model.PresetCategories.DEFAULT_LIST }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "任务分类",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(categoriesToShow, key = { it.name }) { tag ->
                        val isSelected = selectedCategory == tag.name
                        Surface(
                            shape = CampusShapeTokens.pill,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { selectedCategory = tag.name }
                                .testTag("quick_share_category_${tag.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tag.name,
                                    style = EmphasizedTypography.labelLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Optional Location
            AtelierTextField(
                value = location,
                onValueChange = { location = it },
                placeholder = "地点（选填，例如教室或线上链接）",
                singleLine = true,
                modifier = Modifier.testTag("quick_share_location_input")
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Primary One-Tap Save Button
            AtelierPrimaryButton(
                text = "一键保存",
                enabled = !isAiRefining,
                onClick = {
                    val finalTitle = title.trim().ifEmpty {
                        rawSharedText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(40)
                            ?: "未命名 DDL"
                    }
                    val finalDeadline = deadlineMillis.coerceAtLeast(System.currentTimeMillis() + 60_000L)
                    val finalStart = if (startTimeMillis in 1L until finalDeadline) startTimeMillis else 0L
                    val effectiveReminderOffset = defaultReminderOffsetMinutes
                    val reminderMs = if (effectiveReminderOffset < 0) {
                        0L
                    } else {
                        MemoTimeEngine.computePrimaryReminderMillis(
                            isAllDay = false,
                            startTimeMillis = finalStart,
                            deadlineMillis = finalDeadline,
                            reminderOffsetMinutes = effectiveReminderOffset
                        )
                    }
                    onSaveMemo(
                        finalTitle,
                        plainContent.ifBlank { rawSharedText.trim() },
                        selectedCategory,
                        finalStart,
                        finalDeadline,
                        reminderMs,
                        effectiveReminderOffset,
                        defaultReminderMode,
                        location.trim(),
                        defaultShowInCountdown,
                        2L
                    )
                    Toast.makeText(
                        context,
                        "已保存「${finalTitle.take(18)}」到学途备忘录",
                        Toast.LENGTH_SHORT
                    ).show()
                    onFinished(true)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("quick_share_save_btn")
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = deadlineMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtc = datePickerState.selectedDateMillis ?: deadlineMillis
                        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = selectedUtc
                        }
                        pendingPickedYmd = Triple(
                            utcCal.get(Calendar.YEAR),
                            utcCal.get(Calendar.MONTH),
                            utcCal.get(Calendar.DAY_OF_MONTH)
                        )
                        showDatePicker = false
                        showTimePicker = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("下一步", style = EmphasizedTypography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val curCal = remember(deadlineMillis) {
            Calendar.getInstance().apply { timeInMillis = deadlineMillis }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = curCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = curCal.get(Calendar.MINUTE),
            is24Hour = true
        )
        AtelierDialog(
            onDismissRequest = { showTimePicker = false },
            title = "选择截止时刻",
            actions = {
                TextButton(
                    onClick = { showTimePicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("取消", style = EmphasizedTypography.labelLarge)
                }
                Spacer(modifier = Modifier.width(4.dp))
                AtelierPrimaryButton(
                    text = "确定",
                    onClick = {
                        val ymd = pendingPickedYmd
                        val updatedCal = Calendar.getInstance().apply {
                            timeInMillis = deadlineMillis
                            if (ymd != null) {
                                set(Calendar.YEAR, ymd.first)
                                set(Calendar.MONTH, ymd.second)
                                set(Calendar.DAY_OF_MONTH, ymd.third)
                            }
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        deadlineMillis = updatedCal.timeInMillis
                        if (startTimeMillis > deadlineMillis) {
                            startTimeMillis = 0L
                        }
                        showTimePicker = false
                    }
                )
            }
        ) {
            TimePicker(state = timePickerState)
        }
    }
}

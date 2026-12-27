package com.example.ui.editor

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CategoryTag
import com.example.data.model.MemoItem
import com.example.data.model.RichStyleSpan
import com.example.data.model.RichStyleType
import com.example.data.model.RichTextSerializer
import com.example.system.CampusAcademicHelper
import com.example.system.LocalImmersiveFullscreen
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoTimeEngine
import com.example.system.ParsedCampusNotice
import com.example.system.SmartDdlReminderConfig
import com.example.system.SyncDialogImmersiveSystemBars
import com.example.ui.components.AtelierDatePickerDialog
import com.example.ui.components.AtelierTag
import com.example.ui.components.AtelierTimePickerDialog
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.MinimalistToggleSwitch
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.components.parseCategoryColor
import com.example.ui.components.parseCategoryInkColor
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.solidMutedTextOnSurface
import com.example.ui.viewmodel.MemoViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val REMINDER_OFFSETS = listOf(
    -1 to "不提醒",
    0 to "准时提醒",
    5 to "5 分钟前",
    15 to "15 分钟前",
    30 to "30 分钟前",
    60 to "1 小时前",
    120 to "2 小时前",
    360 to "6 小时前",
    1440 to "1 天前",
    2880 to "2 天前",
    4320 to "3 天前"
)

private val REPEAT_OPTIONS = listOf(
    "一次性日程",
    "每天",
    "工作日",
    "每周",
    "每两周",
    "每月",
    "每年"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RichTextMemoEditorSheet(
    initialMemo: MemoItem?,
    initialDefaultDeadlineMillis: Long = 0L,
    useExactInitialTime: Boolean = false,
    defaultReminderOffsetMinutes: Int = 5,
    defaultReminderMode: String = "NOTIFICATION",
    defaultShowInCountdown: Boolean = true,
    defaultDueHour: Int = 23,
    defaultDueMinute: Int = 59,
    defaultCategory: String = "",
    openNoticeExtractInitially: Boolean = false,
    availableCategories: List<CategoryTag>,
    onAddCustomCategory: (String, String) -> Unit = { _, _ -> },
    onDeleteCategory: (CategoryTag) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        title: String,
        plainContent: String,
        styleSpansJson: String,
        imageUrisJson: String,
        category: String,
        isAllDay: Boolean,
        startTimeMillis: Long,
        deadlineMillis: Long,
        reminderMillis: Long,
        reminderOffsetMinutes: Int,
        reminderMode: String,
        repeatRule: String,
        location: String,
        isCompleted: Boolean,
        isPinnedToNotification: Boolean,
        showInCountdown: Boolean,
        priority: Long,
        estimatedPomodoros: Int
    ) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current

    val now = remember { System.currentTimeMillis() }
    val (defaultStartMillis, defaultEndMillis) = remember(
        initialMemo?.id,
        initialDefaultDeadlineMillis,
        useExactInitialTime,
        defaultDueHour,
        defaultDueMinute
    ) {
        if (initialMemo != null) {
            val rawEnd = if (initialMemo.deadlineMillis > 0L) initialMemo.deadlineMillis else now + 3600_000L
            val rawStart = if (initialMemo.startTimeMillis > 0L) initialMemo.startTimeMillis else 0L
            if (initialMemo.isAllDay) {
                val allDayAnchor = if (rawStart > 0L) rawStart else rawEnd
                Pair(
                    MemoTimeEngine.normalizeToStartOfDay(allDayAnchor),
                    MemoTimeEngine.normalizeToEndOfDay(rawEnd.coerceAtLeast(allDayAnchor))
                )
            } else {
                Pair(rawStart, rawEnd)
            }
        } else if (useExactInitialTime && initialDefaultDeadlineMillis > 0L) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = initialDefaultDeadlineMillis
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.HOUR_OF_DAY, 1)
            val end = cal.timeInMillis
            Pair(start, end)
        } else if (initialDefaultDeadlineMillis > 0L) {
            // Calendar date override (external date selected): deadline-only unless user explicitly sets start time
            val isTargetToday = MemoViewModel.isSameDay(initialDefaultDeadlineMillis, now)
            if (isTargetToday) {
                val end = com.example.system.ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
                    nowMillis = now,
                    defaultHour = defaultDueHour,
                    defaultMinute = defaultDueMinute
                )
                Pair(0L, end)
            } else {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = initialDefaultDeadlineMillis
                    set(Calendar.HOUR_OF_DAY, defaultDueHour.coerceIn(0, 23))
                    set(Calendar.MINUTE, defaultDueMinute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                Pair(0L, cal.timeInMillis)
            }
        } else {
            // Standard new memo creation without external override: deadline-only (no fabricated start time)
            val end = com.example.system.ReminderSchedulePolicy.computeDefaultNewMemoDueMillis(
                nowMillis = now,
                defaultHour = defaultDueHour,
                defaultMinute = defaultDueMinute
            )
            Pair(0L, end)
        }
    }

    var title by rememberSaveable(initialMemo?.id) { mutableStateOf(initialMemo?.title ?: "") }
    var savedBodyText by rememberSaveable(initialMemo?.id) { mutableStateOf(initialMemo?.plainContent ?: "") }
    var textFieldValue by remember(initialMemo?.id) {
        mutableStateOf(TextFieldValue(text = savedBodyText, selection = TextRange(savedBodyText.length)))
    }
    var lastNonEmptySelection by remember(initialMemo?.id) { mutableStateOf<TextRange?>(null) }
    var location by rememberSaveable(initialMemo?.id) { mutableStateOf(initialMemo?.location ?: "") }

    val spans = remember(initialMemo?.id) {
        mutableStateListOf<RichStyleSpan>().apply {
            if (initialMemo != null) {
                addAll(RichTextSerializer.deserializeSpans(initialMemo.styleSpansJson))
            }
        }
    }

    val attachedImages = remember(initialMemo?.id) {
        mutableStateListOf<String>().apply {
            if (initialMemo != null) {
                addAll(RichTextSerializer.deserializeImages(initialMemo.imageUrisJson))
            }
        }
    }

    var isBodyFocused by remember { mutableStateOf(false) }
    var pendingHighlightTyping by remember { mutableStateOf(false) }
    val spansSnapshot = spans.toList()
    val activeStyles = remember(isBodyFocused, textFieldValue, spansSnapshot, pendingHighlightTyping) {
        if (!isBodyFocused) {
            emptySet()
        } else {
            RichTextEditorHelper.resolveActiveStylesAtSelection(
                value = textFieldValue,
                spans = spansSnapshot,
                pendingHighlight = pendingHighlightTyping
            )
        }
    }
    val activeBold = RichStyleType.BOLD in activeStyles
    val activeItalic = RichStyleType.ITALIC in activeStyles
    val activeUnderline = RichStyleType.UNDERLINE in activeStyles
    val activeHighlight = RichStyleType.HIGHLIGHT in activeStyles
    var fullscreenImageIndex by remember { mutableStateOf<Int?>(null) }

    var selectedCategory by rememberSaveable(initialMemo?.id, defaultCategory) {
        mutableStateOf(
            initialMemo?.category
                ?: com.example.system.ReminderSchedulePolicy.resolveDefaultCategory(
                    savedCategory = defaultCategory,
                    availableCategories = availableCategories
                )
        )
    }
    var isAllDay by rememberSaveable(initialMemo?.id) { mutableStateOf(initialMemo?.isAllDay ?: false) }
    var hasDeadline by rememberSaveable(initialMemo?.id) {
        mutableStateOf(initialMemo == null || initialMemo.deadlineMillis > 0L)
    }
    var startTimeMillis by rememberSaveable(initialMemo?.id, initialDefaultDeadlineMillis, useExactInitialTime) {
        mutableLongStateOf(defaultStartMillis)
    }
    var deadlineMillis by rememberSaveable(initialMemo?.id, initialDefaultDeadlineMillis, useExactInitialTime) {
        mutableLongStateOf(defaultEndMillis)
    }
    var reminderOffsetMinutes by rememberSaveable(initialMemo?.id) {
        mutableIntStateOf(initialMemo?.reminderOffsetMinutes ?: defaultReminderOffsetMinutes)
    }
    var reminderMode by rememberSaveable(initialMemo?.id) {
        mutableStateOf(initialMemo?.reminderMode ?: defaultReminderMode)
    }
    var repeatRule by rememberSaveable(initialMemo?.id) {
        mutableStateOf(initialMemo?.repeatRule ?: "一次性日程")
    }
    var isPinnedToNotification by rememberSaveable(initialMemo?.id) {
        mutableStateOf(initialMemo?.isPinnedToNotification ?: true)
    }
    var showInCountdown by rememberSaveable(initialMemo?.id) {
        mutableStateOf(initialMemo?.showInCountdown ?: defaultShowInCountdown)
    }
    var priority by rememberSaveable(initialMemo?.id) {
        mutableLongStateOf(initialMemo?.priority ?: 2L)
    }
    var estimatedPomodoros by rememberSaveable(initialMemo?.id) {
        mutableIntStateOf((initialMemo?.estimatedPomodoros ?: 0).coerceIn(0, 12))
    }

    var showReminderDialog by remember { mutableStateOf(false) }
    var showRepeatDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var customCategoryInput by remember { mutableStateOf("") }
    var showNoticeExtractDialog by rememberSaveable(openNoticeExtractInitially) {
        mutableStateOf(openNoticeExtractInitially)
    }
    var noticeRawInput by rememberSaveable { mutableStateOf("") }
    var titleErrorHint by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current

    fun applyParsedNotice(parsed: ParsedCampusNotice) {
        title = parsed.title
        titleErrorHint = null
        savedBodyText = parsed.plainContent
        textFieldValue = TextFieldValue(
            text = parsed.plainContent,
            selection = TextRange(parsed.plainContent.length)
        )
        if (availableCategories.any { it.name == parsed.category }) {
            selectedCategory = parsed.category
        }
        if (parsed.location.isNotBlank()) {
            location = parsed.location
        }
        if (parsed.deadlineMillis > 0L) {
            hasDeadline = true
        }
        startTimeMillis = parsed.startTimeMillis
        deadlineMillis = parsed.deadlineMillis
        isAllDay = false
    }

    val fullDateTimeFormat = remember { SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.CHINA) }
    val allDayDateFormat = remember { SimpleDateFormat("yyyy.MM.dd", Locale.CHINA) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val uriStr = uri.toString()
            if (uriStr !in attachedImages) {
                attachedImages.add(uriStr)
            }
        }
    }

    fun toggleOrApplyStyle(styleType: RichStyleType) {
        if (!isBodyFocused) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val currentSelection = textFieldValue.selection
        val hasSelection = currentSelection.min < currentSelection.max

        if (styleType == RichStyleType.HIGHLIGHT) {
            if (hasSelection) {
                val updated = RichTextEditorHelper.toggleStyleSpan(
                    spans,
                    currentSelection.min,
                    currentSelection.max,
                    RichStyleType.HIGHLIGHT
                )
                spans.clear()
                spans.addAll(updated)
                pendingHighlightTyping = false
            } else {
                pendingHighlightTyping = !pendingHighlightTyping
            }
            return
        }

        // Backward compatibility: if an older Room memo used RichStyleSpan on this exact selection
        // without inline Markdown markers, allow toggling that legacy span off cleanly.
        if (hasSelection) {
            val hasLegacyCoveringSpan = spans.any {
                it.type == styleType &&
                    it.start <= currentSelection.min &&
                    it.end >= currentSelection.max
            }
            if (hasLegacyCoveringSpan) {
                val updated = RichTextEditorHelper.toggleStyleSpan(
                    spans,
                    currentSelection.min,
                    currentSelection.max,
                    styleType
                )
                spans.clear()
                spans.addAll(updated)
                return
            }
        }

        val oldText = textFieldValue.text
        val nextValue = RichTextEditorHelper.toggleInlineMarkdownFormat(
            value = textFieldValue,
            styleType = styleType
        )
        val adjusted = RichTextEditorHelper.adjustSpansOnTextChange(
            oldText = oldText,
            newText = nextValue.text,
            oldSpans = spans,
            cursorPosition = nextValue.selection.end
        )
        spans.clear()
        spans.addAll(adjusted)
        textFieldValue = nextValue
        savedBodyText = nextValue.text
        lastNonEmptySelection = if (nextValue.selection.min != nextValue.selection.max) {
            nextValue.selection
        } else {
            null
        }
    }

    var activePickerInitialMs by remember { mutableLongStateOf(0L) }
    var activePickerDateOnly by remember { mutableStateOf(false) }
    var activePickerIsStartBound by remember { mutableStateOf(false) }
    var activePickerOnSelected by remember { mutableStateOf<((Long) -> Unit)?>(null) }
    var activePickerStep by remember { mutableStateOf<String?>(null) } // "DATE" or "TIME"
    var activePickerChosenYmd by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }

    fun pickDateTime(
        initialMs: Long,
        dateOnly: Boolean,
        isStartBound: Boolean = false,
        onSelected: (Long) -> Unit
    ) {
        activePickerInitialMs = if (initialMs > 0L) initialMs else System.currentTimeMillis() + 3600_000L
        activePickerDateOnly = dateOnly
        activePickerIsStartBound = isStartBound
        activePickerOnSelected = onSelected
        activePickerChosenYmd = null
        activePickerStep = "DATE"
    }

    fun submitMemo() {
        val trimmedTitle = title.trim()
        val firstBodyLine = com.example.data.model.RichTextMarkdownParser.stripPairedMarkers(
            textFieldValue.text
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()
        ).trim()
        if (trimmedTitle.isEmpty() && firstBodyLine.isEmpty()) {
            titleErrorHint = "请输入备忘标题"
            android.widget.Toast.makeText(context, "请输入备忘标题", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        titleErrorHint = null
        val finalTitle = trimmedTitle.ifEmpty { firstBodyLine.take(20) }
        val finalStartMillis = if (!hasDeadline) {
            0L
        } else if (isAllDay) {
            val anchor = if (startTimeMillis > 0L) startTimeMillis else deadlineMillis
            MemoTimeEngine.normalizeToStartOfDay(anchor)
        } else {
            startTimeMillis
        }
        val finalDeadlineMillis = if (!hasDeadline) {
            0L
        } else if (isAllDay) {
            MemoTimeEngine.normalizeToEndOfDay(deadlineMillis.coerceAtLeast(finalStartMillis))
        } else {
            deadlineMillis
        }
        val effectiveReminderOffset = if (!hasDeadline) -1 else reminderOffsetMinutes
        val rawReminderMillis = if (effectiveReminderOffset < 0) {
            0L
        } else {
            MemoTimeEngine.computePrimaryReminderMillis(
                isAllDay = isAllDay,
                startTimeMillis = finalStartMillis,
                deadlineMillis = finalDeadlineMillis,
                reminderOffsetMinutes = effectiveReminderOffset
            )
        }
        val computedReminderMillis = if (effectiveReminderOffset < 0) 0L else rawReminderMillis
        val smartConfig = SmartDdlReminderConfig.load(context)
        val shouldSyncNativeClock = hasDeadline && effectiveReminderOffset >= 0 && (
            reminderMode == "ALARM" ||
                (smartConfig.enabled && smartConfig.autoSyncNativeClockOnSave && priority >= 2L)
            )
        if (shouldSyncNativeClock) {
            val anchorForClock = MemoTimeEngine.computeReminderAnchorMillis(
                isAllDay = isAllDay,
                startTimeMillis = finalStartMillis,
                deadlineMillis = finalDeadlineMillis
            )
            MemoAlarmScheduler.openSystemClockAlarm(
                context = context,
                title = finalTitle,
                triggerMillis = if (rawReminderMillis > 0L) rawReminderMillis else anchorForClock,
                skipUi = true
            )
        }
        onSave(
            initialMemo?.id,
            finalTitle,
            textFieldValue.text,
            RichTextSerializer.serializeSpans(spans),
            RichTextSerializer.serializeImages(attachedImages),
            selectedCategory,
            isAllDay && hasDeadline,
            finalStartMillis,
            finalDeadlineMillis,
            computedReminderMillis,
            effectiveReminderOffset,
            reminderMode,
            if (hasDeadline) repeatRule else "一次性日程",
            location,
            initialMemo?.isCompleted ?: false,
            isPinnedToNotification,
            showInCountdown && hasDeadline,
            if (reminderMode == "ALARM" && hasDeadline) 3L else priority,
            estimatedPomodoros.coerceIn(0, 12)
        )
        onDismiss()
    }

    BackHandler(onBack = onDismiss)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
                // 1. Pinned Serene Atelier Header (never scrolls away while writing)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .atelierHorizonGlow(intensity = 0.75f, fadeToBottom = true)
                        .windowInsetsPadding(com.example.system.atelierTopBarWindowInsets())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("editor_cancel_btn")
                        ) {
                            Text(
                                text = "取消",
                                style = EmphasizedTypography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (initialMemo == null) "新建备忘" else "编辑备忘",
                            style = EmphasizedTypography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("editor_header_title")
                        )

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                submitMemo()
                            },
                            shape = CampusShapeTokens.pill,
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("save_memo_btn")
                        ) {
                            Text(
                                text = "保存",
                                style = EmphasizedTypography.labelLarge
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }

                // 2. Scrollable Writing-First Canvas + Chrono DDL Studio
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                    // Sculptural Category Pill Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalFadingEdge()
                                .horizontalScroll(rememberScrollState())
                                .padding(end = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            availableCategories.forEach { cat ->
                                val isSelected = selectedCategory == cat.name
                                val pastelTagColor = parseCategoryColor(cat.name)
                                val inkColor = parseCategoryInkColor(cat.name)
                                val chipBg by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else CampusDepth.editorialCardContainer(),
                                    animationSpec = CampusMotion.effectsFast(),
                                    label = "ed_cat_bg_${cat.name}"
                                )
                                val chipFg by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = CampusMotion.effectsFast(),
                                    label = "ed_cat_fg_${cat.name}"
                                )
                                Surface(
                                    shape = CampusShapeTokens.pill,
                                    color = chipBg,
                                    contentColor = chipFg,
                                    border = if (isSelected) null else CampusDepth.hairlineBorder(),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CampusShapeTokens.pill)
                                        .clickable(role = Role.Tab) { selectedCategory = cat.name }
                                        .testTag("editor_category_${cat.name}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        if (!isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(pastelTagColor)
                                                    .border(1.dp, inkColor.copy(alpha = 0.6f), CircleShape)
                                            )
                                        }
                                        Text(
                                            text = cat.name,
                                            style = if (isSelected) EmphasizedTypography.labelMedium else MaterialTheme.typography.labelMedium,
                                            color = chipFg,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = { showAddCategoryDialog = true },
                            modifier = Modifier.testTag("editor_add_category_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "新增分类",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Stationery Writing Canvas Card (Title + Smart Extract + Serene Body + Images)
                    EditorGroupCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "备忘详情",
                                    style = ChronoTypography.eyebrowCode,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Surface(
                                    shape = CampusShapeTokens.pill,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CampusShapeTokens.pill)
                                        .clickable(role = Role.Button) {
                                            showNoticeExtractDialog = true
                                        }
                                        .testTag("smart_notice_extract_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "智能提取",
                                            style = EmphasizedTypography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            BasicTextField(
                                value = title,
                                onValueChange = {
                                    title = it
                                    if (titleErrorHint != null && it.isNotBlank()) {
                                        titleErrorHint = null
                                    }
                                },
                                singleLine = true,
                                textStyle = EmphasizedTypography.headlineSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            if (title.isEmpty()) {
                                                Text(
                                                    text = "写下待办事项或课程 DDL...",
                                                    style = EmphasizedTypography.headlineSmall,
                                                    color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.48f)
                                                )
                                            }
                                            innerTextField()
                                        }
                                        titleErrorHint?.let { hint ->
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = hint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.testTag("editor_title_error_hint")
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .testTag("editor_title_input")
                            )

                            EditorHairline()

                            var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                            val bodyBringIntoViewRequester = remember { BringIntoViewRequester() }
                            val editorImeScope = rememberCoroutineScope()
                            val markerColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                            val italicTintColor = lerp(
                                MaterialTheme.colorScheme.onSurface,
                                MaterialTheme.colorScheme.primary,
                                0.28f
                            )
                            val richVisualTransformation = remember(spansSnapshot, markerColor, italicTintColor) {
                                MemoRichTextVisualTransformation(
                                    spans = spansSnapshot,
                                    markerColor = markerColor,
                                    italicColor = italicTintColor
                                )
                            }
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { newValue ->
                                    val oldText = textFieldValue.text
                                    val newText = newValue.text

                                    val autoContinuation = RichTextEditorHelper.handleAutoListContinuation(
                                        oldText = oldText,
                                        newText = newText,
                                        cursor = newValue.selection.end
                                    )
                                    if (autoContinuation != null) {
                                        val (continuedText, newCursor) = autoContinuation
                                        val adjusted = RichTextEditorHelper.adjustSpansOnTextChange(
                                            oldText = oldText,
                                            newText = continuedText,
                                            oldSpans = spans,
                                            cursorPosition = newCursor
                                        )
                                        spans.clear()
                                        spans.addAll(adjusted)
                                        val finalValue = TextFieldValue(
                                            text = continuedText,
                                            selection = TextRange(newCursor)
                                        )
                                        textFieldValue = finalValue
                                        savedBodyText = continuedText
                                        lastNonEmptySelection = null
                                        return@BasicTextField
                                    }

                                    var adjusted = RichTextEditorHelper.adjustSpansOnTextChange(
                                        oldText = oldText,
                                        newText = newText,
                                        oldSpans = spans,
                                        cursorPosition = newValue.selection.end
                                    )
                                    val delta = newText.length - oldText.length
                                    if (pendingHighlightTyping && delta > 0) {
                                        val insertEnd = newValue.selection.end.coerceIn(0, newText.length)
                                        val insertStart = (insertEnd - delta).coerceIn(0, insertEnd)
                                        if (insertEnd > insertStart) {
                                            adjusted = RichTextEditorHelper.toggleStyleSpan(
                                                spans = adjusted,
                                                selectionStart = insertStart,
                                                selectionEnd = insertEnd,
                                                type = RichStyleType.HIGHLIGHT
                                            )
                                        }
                                    }
                                    spans.clear()
                                    spans.addAll(adjusted)
                                    textFieldValue = newValue
                                    savedBodyText = newValue.text
                                    lastNonEmptySelection = if (newValue.selection.min != newValue.selection.max) {
                                        newValue.selection
                                    } else {
                                        null
                                    }
                                },
                                onTextLayout = { textLayoutResult = it },
                                visualTransformation = richVisualTransformation,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSynthesis = FontSynthesis.All
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (textFieldValue.text.isEmpty()) {
                                            Text(
                                                text = "记录课程要求、提交路径、子步骤清单或灵感笔记...",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.45f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(bodyBringIntoViewRequester)
                                    .onFocusEvent { focusState ->
                                        isBodyFocused = focusState.isFocused
                                        if (!focusState.isFocused) {
                                            pendingHighlightTyping = false
                                        } else {
                                            editorImeScope.launch {
                                                delay(180L)
                                                bodyBringIntoViewRequester.bringIntoView()
                                            }
                                        }
                                    }
                                    .defaultMinSize(minHeight = 112.dp)
                                    .pointerInput(textFieldValue.text) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val layout = textLayoutResult ?: return@awaitEachGesture
                                            val charIndex = layout.getOffsetForPosition(down.position)
                                            val text = textFieldValue.text
                                            if (text.isNotEmpty()) {
                                                val safeCharIndex = charIndex.coerceIn(0, text.length)
                                                val line = layout.getLineForOffset(safeCharIndex)
                                                val lineStart = layout.getLineStart(line)
                                                val lineEnd = layout.getLineEnd(line)
                                                val lineText = text.substring(lineStart, lineEnd)
                                                if (safeCharIndex in lineStart..(lineStart + 2).coerceAtMost(text.length)) {
                                                    if (lineText.startsWith("☐ ") || lineText.startsWith("☑ ")) {
                                                        val up = waitForUpOrCancellation()
                                                        if (up != null) {
                                                            up.consume()
                                                            down.consume()
                                                            val newText = if (lineText.startsWith("☐ ")) {
                                                                text.substring(0, lineStart) + "☑ " + text.substring(lineStart + 2)
                                                            } else {
                                                                text.substring(0, lineStart) + "☐ " + text.substring(lineStart + 2)
                                                            }
                                                            textFieldValue = TextFieldValue(
                                                                text = newText,
                                                                selection = TextRange(safeCharIndex.coerceIn(0, newText.length))
                                                            )
                                                            savedBodyText = newText
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    .testTag("editor_content_input")
                            )

                            if (attachedImages.isNotEmpty()) {
                                EditorImageAttachmentGrid(
                                    images = attachedImages,
                                    onImageClick = { index -> fullscreenImageIndex = index },
                                    onImageRemove = { index -> attachedImages.removeAt(index) },
                                    modifier = Modifier.testTag("editor_attached_images_grid")
                                )
                            }
                        }
                    }

                    // 3. Chrono Schedule & Deadline Card
                    EditorGroupCard(eyebrow = "时间安排") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "设定截止时间",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                MinimalistToggleSwitch(
                                    checked = hasDeadline,
                                    onCheckedChange = { enabled ->
                                        hasDeadline = enabled
                                        if (enabled && deadlineMillis <= 0L) {
                                            startTimeMillis = defaultStartMillis
                                            deadlineMillis = defaultEndMillis
                                        }
                                    },
                                    modifier = Modifier.testTag("editor_has_deadline_switch")
                                )
                            }

                            AnimatedVisibility(
                                visible = hasDeadline,
                                enter = CampusMotion.panelExpandEnter(reducedMotion),
                                exit = CampusMotion.panelShrinkExit(reducedMotion)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    EditorHairline()

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "全天事项",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        MinimalistToggleSwitch(
                                            checked = isAllDay,
                                            onCheckedChange = { checked ->
                                                isAllDay = checked
                                                if (checked) {
                                                    val anchor = if (startTimeMillis > 0L) startTimeMillis else deadlineMillis
                                                    startTimeMillis = MemoTimeEngine.normalizeToStartOfDay(anchor)
                                                    deadlineMillis = MemoTimeEngine.normalizeToEndOfDay(
                                                        deadlineMillis.coerceAtLeast(startTimeMillis)
                                                    )
                                                } else {
                                                    val anchorDay = if (deadlineMillis > 0L) deadlineMillis else System.currentTimeMillis()
                                                    val endCal = Calendar.getInstance().apply {
                                                        timeInMillis = anchorDay
                                                        set(Calendar.HOUR_OF_DAY, defaultDueHour.coerceIn(0, 23))
                                                        set(Calendar.MINUTE, defaultDueMinute.coerceIn(0, 59))
                                                        set(Calendar.SECOND, 0)
                                                        set(Calendar.MILLISECOND, 0)
                                                    }
                                                    startTimeMillis = 0L
                                                    deadlineMillis = endCal.timeInMillis
                                                }
                                            },
                                            modifier = Modifier.testTag("editor_all_day_switch")
                                        )
                                    }

                                    EditorHairline()

                                    // 开始时间 Row (选填：未设置时不误判为「进行中」)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable {
                                                val pickerSeed = if (startTimeMillis > 0L) {
                                                    startTimeMillis
                                                } else if (deadlineMillis > 0L) {
                                                    (deadlineMillis - 3600_000L).coerceAtLeast(MemoTimeEngine.normalizeToStartOfDay(deadlineMillis))
                                                } else {
                                                    System.currentTimeMillis()
                                                }
                                                pickDateTime(
                                                    initialMs = pickerSeed,
                                                    dateOnly = isAllDay,
                                                    isStartBound = true
                                                ) { picked ->
                                                    startTimeMillis = picked
                                                    if (isAllDay) {
                                                        if (deadlineMillis < picked) {
                                                            deadlineMillis = MemoTimeEngine.normalizeToEndOfDay(picked)
                                                        }
                                                    } else if (deadlineMillis < picked) {
                                                        deadlineMillis = picked + 3600_000L
                                                    }
                                                }
                                            }
                                            .padding(vertical = 12.dp)
                                            .testTag("pick_start_time_btn"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "开始",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (startTimeMillis > 0L) {
                                                AtelierTag(
                                                    text = CampusAcademicHelper.formatShortWeekTag(context, startTimeMillis),
                                                    isTabular = true
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = when {
                                                    startTimeMillis <= 0L && !isAllDay -> "不设开始（仅截止）"
                                                    isAllDay -> "${allDayDateFormat.format(Date(startTimeMillis.takeIf { it > 0L } ?: deadlineMillis))} 全天"
                                                    else -> fullDateTimeFormat.format(Date(startTimeMillis))
                                                },
                                                style = ChronoTypography.telemetryPill,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!isAllDay && startTimeMillis > 0L) {
                                                IconButton(
                                                    onClick = { startTimeMillis = 0L },
                                                    modifier = Modifier.testTag("clear_start_time_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "清除开始时间",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    EditorHairline()

                                    // 截止时间 Row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clickable {
                                                pickDateTime(
                                                    initialMs = deadlineMillis,
                                                    dateOnly = isAllDay,
                                                    isStartBound = false
                                                ) { picked ->
                                                    deadlineMillis = picked
                                                    if (isAllDay) {
                                                        if (startTimeMillis > picked) {
                                                            startTimeMillis = MemoTimeEngine.normalizeToStartOfDay(picked)
                                                        }
                                                    } else if (startTimeMillis > 0L && startTimeMillis > picked) {
                                                        startTimeMillis = (picked - 3600_000L).coerceAtLeast(0L)
                                                    }
                                                }
                                            }
                                            .padding(vertical = 12.dp)
                                            .testTag("pick_deadline_btn"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "截止",
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            AtelierTag(
                                                text = CampusAcademicHelper.formatShortWeekTag(context, deadlineMillis),
                                                isTabular = true,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                                contentColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (isAllDay) {
                                                    "${allDayDateFormat.format(Date(deadlineMillis))} 全天"
                                                } else {
                                                    fullDateTimeFormat.format(Date(deadlineMillis))
                                                },
                                                style = ChronoTypography.telemetryPill,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Filled.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    EditorHairline()

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showInCountdown = !showInCountdown }
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "显示在首页重点倒计时",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        MinimalistToggleSwitch(
                                            checked = showInCountdown,
                                            onCheckedChange = { showInCountdown = it },
                                            modifier = Modifier.testTag("editor_show_in_countdown_switch")
                                        )
                                    }
                                }
                            }

                            EditorHairline()

                            // Optional Estimated Pomodoro Rounds Stepper (0 = 不设, 1..12 轮)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "预估专注轮数",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "可选 · 默认不设，每轮约 25 分钟",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Surface(
                                    shape = CampusShapeTokens.pill,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                if (estimatedPomodoros > 0) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    estimatedPomodoros -= 1
                                                }
                                            },
                                            enabled = estimatedPomodoros > 0,
                                            modifier = Modifier.testTag("editor_est_pomodoro_dec")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Remove,
                                                contentDescription = "减少预估专注轮数",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = if (estimatedPomodoros <= 0) "不设" else "$estimatedPomodoros 轮",
                                            style = ChronoTypography.telemetryPill,
                                            color = if (estimatedPomodoros > 0) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier
                                                .padding(horizontal = 4.dp)
                                                .testTag("editor_est_pomodoro_value")
                                        )
                                        IconButton(
                                            onClick = {
                                                if (estimatedPomodoros < 12) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    estimatedPomodoros += 1
                                                }
                                            },
                                            enabled = estimatedPomodoros < 12,
                                            modifier = Modifier.testTag("editor_est_pomodoro_inc")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "增加预估专注轮数",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. DDL Gradient Reminder Studio Card
                    EditorGroupCard(eyebrow = "提醒方式") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            val baseReminderLabel = REMINDER_OFFSETS.firstOrNull {
                                it.first == reminderOffsetMinutes
                            }?.second ?: MemoAlarmScheduler.formatOffsetLabel(reminderOffsetMinutes)
                            val previewTriggerMs = remember(isAllDay, startTimeMillis, deadlineMillis, reminderOffsetMinutes) {
                                MemoTimeEngine.computePrimaryReminderMillis(
                                    isAllDay = isAllDay,
                                    startTimeMillis = startTimeMillis,
                                    deadlineMillis = deadlineMillis,
                                    reminderOffsetMinutes = reminderOffsetMinutes
                                )
                            }
                            val currentReminderLabel = remember(baseReminderLabel, previewTriggerMs, reminderOffsetMinutes) {
                                if (reminderOffsetMinutes < 0 || previewTriggerMs <= 0L) {
                                    baseReminderLabel
                                } else {
                                    val triggerClock = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(previewTriggerMs))
                                    "$baseReminderLabel · $triggerClock"
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { showReminderDialog = true }
                                    .padding(vertical = 12.dp)
                                    .testTag("pick_reminder_btn"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "提前提醒",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = currentReminderLabel,
                                        style = ChronoTypography.telemetryPill,
                                        color = if (reminderOffsetMinutes >= 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            EditorHairline()

                            val isNotificationSelected = reminderMode.startsWith("NOTIFICATION")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "唤醒方式",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                EditorSegmentedOptionPair(
                                    leftLabel = "通知",
                                    leftSelected = isNotificationSelected,
                                    leftTag = "reminder_mode_notification",
                                    onSelectLeft = {
                                        if (!reminderMode.startsWith("NOTIFICATION")) {
                                            reminderMode = "NOTIFICATION"
                                        }
                                    },
                                    rightLabel = "系统闹钟",
                                    rightSelected = reminderMode == "ALARM",
                                    rightTag = "reminder_mode_alarm",
                                    onSelectRight = { reminderMode = "ALARM" },
                                    rightAccentError = true
                                )
                            }

                            if (isNotificationSelected && reminderOffsetMinutes >= 0) {
                                EditorHairline()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "通知策略",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    EditorSegmentedOptionPair(
                                        leftLabel = "单次",
                                        leftSelected = reminderMode == "NOTIFICATION",
                                        leftTag = "reminder_freq_once",
                                        onSelectLeft = { reminderMode = "NOTIFICATION" },
                                        rightLabel = "持续多节点",
                                        rightSelected = reminderMode == "NOTIFICATION_CONTINUOUS",
                                        rightTag = "reminder_freq_continuous",
                                        onSelectRight = { reminderMode = "NOTIFICATION_CONTINUOUS" }
                                    )
                                }
                            }

                            val activeSmartConfig = remember(context) { SmartDdlReminderConfig.load(context) }
                            val showContinuousHint = isNotificationSelected &&
                                reminderOffsetMinutes >= 0 &&
                                reminderMode == "NOTIFICATION_CONTINUOUS"
                            val continuousHintText = if (showContinuousHint) {
                                val isTimedWithRange = !isAllDay && startTimeMillis in 1 until deadlineMillis
                                when {
                                    reminderOffsetMinutes == 0 && isTimedWithRange ->
                                        "持续提醒节点：开始 → 过半(50%) → 75% → 截止"
                                    reminderOffsetMinutes == 0 ->
                                        "持续提醒节点：准时截止 → 超时5分 → 超时15分"
                                    else -> {
                                        val offsetLabel = REMINDER_OFFSETS.firstOrNull { it.first == reminderOffsetMinutes }?.second
                                            ?: MemoAlarmScheduler.formatOffsetLabel(reminderOffsetMinutes)
                                        "持续提醒节点：${offsetLabel} → 关键节点 → 截止前"
                                    }
                                }
                            } else null

                            val smartGradientApplies = hasDeadline &&
                                reminderOffsetMinutes >= 0 &&
                                activeSmartConfig.enabled &&
                                activeSmartConfig.tiersMinutes.isNotEmpty() &&
                                (!activeSmartConfig.highPriorityOnly || priority >= 2L)
                            val smartGradientHintText = if (smartGradientApplies) {
                                val clockSuffix = if (activeSmartConfig.useSystemAlarmClock) " · 联动系统闹钟" else ""
                                "智能梯度：${activeSmartConfig.formatCompactSummary()}$clockSuffix"
                            } else null

                            AnimatedVisibility(
                                visible = continuousHintText != null || smartGradientHintText != null,
                                enter = CampusMotion.panelExpandEnter(reducedMotion),
                                exit = CampusMotion.panelShrinkExit(reducedMotion)
                            ) {
                                EditorGradientTimelineStrip(
                                    continuousHint = continuousHintText,
                                    smartGradientSummary = smartGradientHintText,
                                    usesSystemClock = activeSmartConfig.useSystemAlarmClock
                                )
                            }
                        }
                    }

                    // 5. Repeat, Priority & Location Card
                    EditorGroupCard(eyebrow = "标签属性") {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            if (hasDeadline) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable { showRepeatDialog = true }
                                        .padding(vertical = 12.dp)
                                        .testTag("pick_repeat_btn"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "重复周期",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = repeatRule,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                EditorHairline()
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "优先级",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                val priorityOptions = remember {
                                    listOf(1L to "普通", 2L to "重要", 3L to "紧急")
                                }
                                SingleChoiceSegmentedButtonRow(
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    priorityOptions.forEachIndexed { idx, (level, label) ->
                                        val isSel = priority == level
                                        SegmentedButton(
                                            selected = isSel,
                                            onClick = { priority = level },
                                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = priorityOptions.size),
                                            colors = if (level == 3L) {
                                                SegmentedButtonDefaults.colors(
                                                    activeContainerColor = MaterialTheme.colorScheme.errorContainer,
                                                    activeContentColor = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            } else {
                                                SegmentedButtonDefaults.colors()
                                            },
                                            icon = {},
                                            modifier = Modifier.testTag("editor_priority_$level")
                                        ) {
                                            Text(
                                                text = label,
                                                style = EmphasizedTypography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            EditorHairline()

                            val locationBringIntoViewRequester = remember { BringIntoViewRequester() }
                            val locationImeScope = rememberCoroutineScope()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(locationBringIntoViewRequester)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "地点",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(16.dp))
                                BasicTextField(
                                    value = location,
                                    onValueChange = { location = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    decorationBox = { innerField ->
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            if (location.isEmpty()) {
                                                Text(
                                                    text = "选填教室、实验室或线上链接",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.45f)
                                                )
                                            }
                                            innerField()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .onFocusEvent { focusState ->
                                            if (focusState.isFocused) {
                                                locationImeScope.launch {
                                                    delay(180L)
                                                    locationBringIntoViewRequester.bringIntoView()
                                                }
                                            }
                                        }
                                        .testTag("editor_location_input")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isBodyFocused) 32.dp else 48.dp))
                }

                // 3. Focus-Reactive Keyboard-Safe Formatting & Attachment Dock
                // Stays hidden in silent-read mode and when focus is on Title/Location;
                // rises smoothly only when the body BasicTextField holds focus.
                val reducedMotion = com.example.ui.theme.LocalReducedMotion.current
                AnimatedVisibility(
                    visible = isBodyFocused,
                    enter = if (reducedMotion) {
                        fadeIn(tween(0))
                    } else {
                        fadeIn(tween(180)) +
                            slideInVertically(tween(200)) { it / 2 } +
                            expandVertically(tween(200))
                    },
                    exit = if (reducedMotion) {
                        fadeOut(tween(0))
                    } else {
                        fadeOut(tween(140)) +
                            slideOutVertically(tween(160)) { it / 2 } +
                            shrinkVertically(tween(160))
                    }
                ) {
                    EditorPinnedFormattingDock(
                        activeBold = activeBold,
                        activeItalic = activeItalic,
                        activeUnderline = activeUnderline,
                        activeHighlight = activeHighlight,
                        onToggleBold = { toggleOrApplyStyle(RichStyleType.BOLD) },
                        onToggleItalic = { toggleOrApplyStyle(RichStyleType.ITALIC) },
                        onToggleUnderline = { toggleOrApplyStyle(RichStyleType.UNDERLINE) },
                        onToggleHighlight = { toggleOrApplyStyle(RichStyleType.HIGHLIGHT) },
                        onToggleChecklist = {
                            val currentSel = textFieldValue.selection
                            val oldText = textFieldValue.text
                            val (newText, newRange) = RichTextEditorHelper.toggleChecklistAtRange(
                                text = oldText,
                                start = currentSel.min,
                                end = currentSel.max
                            )
                            val adjusted = RichTextEditorHelper.adjustSpansOnTextChange(
                                oldText = oldText,
                                newText = newText,
                                oldSpans = spans,
                                cursorPosition = newRange.end
                            )
                            spans.clear()
                            spans.addAll(adjusted)
                            textFieldValue = TextFieldValue(text = newText, selection = newRange)
                            savedBodyText = newText
                            lastNonEmptySelection = if (newRange.min != newRange.max) newRange else null
                        },
                        onToggleBullet = {
                            val currentSel = textFieldValue.selection
                            val oldText = textFieldValue.text
                            val (newText, newRange) = RichTextEditorHelper.toggleBulletAtRange(
                                text = oldText,
                                start = currentSel.min,
                                end = currentSel.max
                            )
                            val adjusted = RichTextEditorHelper.adjustSpansOnTextChange(
                                oldText = oldText,
                                newText = newText,
                                oldSpans = spans,
                                cursorPosition = newRange.end
                            )
                            spans.clear()
                            spans.addAll(adjusted)
                            textFieldValue = TextFieldValue(text = newText, selection = newRange)
                            savedBodyText = newText
                            lastNonEmptySelection = if (newRange.min != newRange.max) newRange else null
                        },
                        onInsertImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }

                // Keep gesture navigation bar & IME safe clearance when formatting dock is collapsed
                if (!isBodyFocused) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    )
                }
        }
    }

    fullscreenImageIndex?.let { index ->
        FullscreenImageViewerDialog(
            images = attachedImages,
            initialIndex = index,
            onDismissRequest = { fullscreenImageIndex = null },
            onDeleteImage = { targetIdx ->
                if (targetIdx in attachedImages.indices) {
                    attachedImages.removeAt(targetIdx)
                }
            }
        )
    }

    if (showReminderDialog) {
        EditorReminderPickerDialog(
            options = REMINDER_OFFSETS,
            selectedOffset = reminderOffsetMinutes,
            onSelect = { mins ->
                reminderOffsetMinutes = mins
                showReminderDialog = false
            },
            onDismiss = { showReminderDialog = false }
        )
    }

    if (showRepeatDialog) {
        EditorRepeatPickerDialog(
            options = REPEAT_OPTIONS,
            selectedRule = repeatRule,
            onSelect = { option ->
                repeatRule = option
                showRepeatDialog = false
            },
            onDismiss = { showRepeatDialog = false }
        )
    }

    if (showAddCategoryDialog) {
        EditorCategoryManagerDialog(
            availableCategories = availableCategories,
            customCategoryInput = customCategoryInput,
            onInputChange = { customCategoryInput = it },
            onAddCategory = { trimmed ->
                onAddCustomCategory(trimmed, "#F3F9F5")
                selectedCategory = trimmed
                customCategoryInput = ""
            },
            onDeleteCategory = { cat ->
                onDeleteCategory(cat)
                if (selectedCategory == cat.name) {
                    val remaining = availableCategories.filterNot { it.name == cat.name }
                    selectedCategory = remaining.firstOrNull()?.name ?: "个人"
                }
            },
            onDismiss = { showAddCategoryDialog = false }
        )
    }

    if (showNoticeExtractDialog) {
        EditorNoticeExtractDialog(
            context = context,
            clipboardManager = clipboardManager,
            availableCategories = availableCategories,
            noticeRawInput = noticeRawInput,
            onNoticeInputChange = { noticeRawInput = it },
            onApplyParsed = { parsed -> applyParsedNotice(parsed) },
            onDismiss = { showNoticeExtractDialog = false }
        )
    }

    if (activePickerStep == "DATE") {
        AtelierDatePickerDialog(
            initialMillis = activePickerInitialMs,
            title = if (activePickerIsStartBound) "选择开始日期" else "选择截止日期",
            confirmLabel = if (activePickerDateOnly) "确认" else "下一步",
            onDismissRequest = {
                activePickerStep = null
                activePickerOnSelected = null
            },
            onConfirm = { year, month, day ->
                if (activePickerDateOnly) {
                    val pickedCal = Calendar.getInstance().apply {
                        if (activePickerIsStartBound) {
                            set(year, month, day, 0, 0, 0)
                            set(Calendar.MILLISECOND, 0)
                        } else {
                            set(year, month, day, 23, 59, 59)
                            set(Calendar.MILLISECOND, 999)
                        }
                    }
                    val callback = activePickerOnSelected
                    activePickerStep = null
                    activePickerOnSelected = null
                    callback?.invoke(pickedCal.timeInMillis)
                } else {
                    activePickerChosenYmd = Triple(year, month, day)
                    activePickerStep = "TIME"
                }
            }
        )
    }

    if (activePickerStep == "TIME" && activePickerChosenYmd != null) {
        val (year, month, day) = activePickerChosenYmd!!
        val initCal = remember(activePickerInitialMs) {
            Calendar.getInstance().apply { timeInMillis = activePickerInitialMs }
        }
        AtelierTimePickerDialog(
            initialHour = initCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = initCal.get(Calendar.MINUTE),
            title = if (activePickerIsStartBound) "选择开始时间" else "选择截止时间",
            confirmLabel = "确认",
            onDismissRequest = {
                activePickerStep = null
                activePickerChosenYmd = null
                activePickerOnSelected = null
            },
            onConfirm = { hour, minute ->
                val pickedCal = Calendar.getInstance().apply {
                    set(year, month, day, hour, minute, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val callback = activePickerOnSelected
                activePickerStep = null
                activePickerChosenYmd = null
                activePickerOnSelected = null
                callback?.invoke(pickedCal.timeInMillis)
            }
        )
    }
}

package com.example.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.MemoItem
import com.example.system.DDLReminderGuardianWorker
import com.example.system.MemoAlarmScheduler
import com.example.system.OemKeepAliveHelper
import com.example.system.ReminderLeadUnit
import com.example.system.SmartDdlReminderConfig
import com.example.system.SystemAlarmLinkScope
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.ChronoBadge
import com.example.ui.components.MinimalistToggleSwitch
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.CampusSpacing
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.solidMutedTextOnSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartDdlReminderSheet(
    initialConfig: SmartDdlReminderConfig,
    allMemos: List<MemoItem>,
    onConfigSaved: (SmartDdlReminderConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var draft by remember(initialConfig) { mutableStateOf(initialConfig.normalized()) }
    var selectedUnit by remember { mutableStateOf(ReminderLeadUnit.DAYS) }
    var customValue by remember { mutableIntStateOf(2) }

    var canExactAlarm by remember {
        mutableStateOf(OemKeepAliveHelper.canScheduleExactAlarms(context))
    }
    var nextSystemAlarmMillis by remember {
        mutableStateOf(MemoAlarmScheduler.getNextSystemAlarmMillis(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canExactAlarm = OemKeepAliveHelper.canScheduleExactAlarms(context)
                nextSystemAlarmMillis = MemoAlarmScheduler.getNextSystemAlarmMillis(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val persistAndReschedule: (SmartDdlReminderConfig, Boolean) -> Unit = { updated, notifyUser ->
        val clean = updated.normalized()
        draft = clean
        SmartDdlReminderConfig.save(context, clean)
        val stats = MemoAlarmScheduler.rescheduleAllActiveRemindersWithStats(context, allMemos)
        DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(context)
        nextSystemAlarmMillis = MemoAlarmScheduler.getNextSystemAlarmMillis(context)
        onConfigSaved(clean)
        if (notifyUser) {
            val msg = if (!clean.enabled) {
                "已关闭自定义多重梯度，已按单条待办重新校准 ${stats.scheduledMemoCount} 项提醒"
            } else if (stats.scheduledStageCount > 0) {
                val nextLabel = stats.nextTriggerMillis?.let { " · 下次 ${MemoAlarmScheduler.formatDateTime(it)}" }.orEmpty()
                "已为 ${stats.scheduledMemoCount} 项待办注册 ${stats.scheduledStageCount} 个梯度（含 ${stats.systemAlarmStageCount} 个系统闹钟）$nextLabel"
            } else {
                "智能提醒梯度已保存，后续新建 DDL 将自动生效"
            }
            onShowMessage(msg)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            persistAndReschedule(draft, false)
            onDismiss()
        },
        sheetState = sheetState,
        shape = CampusShapeTokens.extraLargeTop,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SettingsSheetDragBar() }
    ) {
        com.example.system.SyncDialogImmersiveSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = CampusSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "GRADIENT ALARM ENGINE",
                        style = ChronoTypography.eyebrowCode,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "DDL 智能提醒梯度",
                        style = EmphasizedTypography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (draft.enabled) {
                            "已启用 ${draft.tiersMinutes.size} 级梯度 · ${draft.alarmClockScope.shortLabel}"
                        } else {
                            "已暂停，仅按单条备忘提醒提前量触发"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(CampusSpacing.sm))
                MinimalistToggleSwitch(
                    checked = draft.enabled,
                    onCheckedChange = { enabled -> draft = draft.copy(enabled = enabled) },
                    modifier = Modifier.testTag("smart_ddl_enabled_switch")
                )
            }

            // 2. Presets & Active Multi-Tier Gradient Card
            AnimatedVisibility(
                visible = draft.enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Preset Pills Card
                    Surface(
                        shape = CampusShapeTokens.large,
                        color = CampusDepth.editorialCardContainer(),
                        border = CampusDepth.hairlineBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "快捷梯度模板",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SmartDdlReminderConfig.PRESETS.forEach { preset ->
                                    val isPresetActive = draft.tiersMinutes == preset.tiersMinutes
                                    Surface(
                                        shape = CampusShapeTokens.medium,
                                        color = if (isPresetActive) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = if (isPresetActive) {
                                            BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                        } else {
                                            CampusDepth.hairlineBorder()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 52.dp)
                                            .clip(CampusShapeTokens.medium)
                                            .clickable {
                                                draft = draft.copy(tiersMinutes = preset.tiersMinutes).normalized()
                                            }
                                            .testTag("smart_ddl_preset_${preset.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (isPresetActive) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isPresetActive) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${preset.tiersMinutes.size} 级",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = if (isPresetActive) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Multi-Tier Gradient Timeline Card
                    Surface(
                        shape = CampusShapeTokens.large,
                        color = CampusDepth.editorialCardContainer(),
                        border = CampusDepth.hairlineBorder(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "已配置的多重梯度（按触发先后）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ChronoBadge(
                                    text = "${draft.tiersMinutes.size}/${SmartDdlReminderConfig.MAX_TIERS}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            if (draft.tiersMinutes.isEmpty()) {
                                Text(
                                    text = "尚未添加梯度，请在下方按天、小时或分钟添加提前量",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    draft.tiersMinutes.forEach { offsetMins ->
                                        val isAlarmClockTier = draft.useSystemAlarmClock && (
                                            draft.alarmClockScope == SystemAlarmLinkScope.ALL_TIERS ||
                                                (draft.alarmClockScope == SystemAlarmLinkScope.FINAL_WINDOW && offsetMins in 0..1440)
                                            )
                                        InputChip(
                                            selected = isAlarmClockTier,
                                            onClick = { draft = draft.withRemovedTier(offsetMins) },
                                            label = {
                                                Text(
                                                    text = SmartDdlReminderConfig.formatOffsetLabel(offsetMins, withPrefix = true),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isAlarmClockTier) Icons.Filled.Alarm else Icons.Filled.Notifications,
                                                    contentDescription = if (isAlarmClockTier) "系统闹钟梯度" else "通知梯度",
                                                    modifier = Modifier.size(InputChipDefaults.IconSize)
                                                )
                                            },
                                            trailingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            draft = draft.withRemovedTier(offsetMins)
                                                        }
                                                        .testTag("smart_ddl_remove_tier_$offsetMins"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "移除梯度",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            },
                                            shape = CircleShape,
                                            modifier = Modifier.testTag("smart_ddl_tier_chip_$offsetMins")
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            )

                            // Custom Add Tier Builder
                            Text(
                                text = "自定义新增提前量",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Sculptural Unit Pill Tray
                            Surface(
                                shape = CampusShapeTokens.pill,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = CampusDepth.hairlineBorder(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ReminderLeadUnit.entries.forEach { unit ->
                                        val selected = selectedUnit == unit
                                        Surface(
                                            shape = CampusShapeTokens.pill,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(CampusShapeTokens.pill)
                                                .clickable {
                                                    selectedUnit = unit
                                                    customValue = when (unit) {
                                                        ReminderLeadUnit.DAYS -> 2
                                                        ReminderLeadUnit.HOURS -> 4
                                                        ReminderLeadUnit.MINUTES -> 15
                                                    }
                                                }
                                                .testTag("smart_ddl_unit_${unit.name.lowercase()}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = unit.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Numeric Stepper + Add Button
                            val candidateOffsetMinutes = (customValue * selectedUnit.minutesPerUnit)
                                .coerceIn(0, SmartDdlReminderConfig.MAX_OFFSET_MINUTES)
                            val alreadyExists = candidateOffsetMinutes in draft.tiersMinutes
                            val isAtLimit = draft.tiersMinutes.size >= SmartDdlReminderConfig.MAX_TIERS

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CampusShapeTokens.pill,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = CampusDepth.hairlineBorder(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val step = if (selectedUnit == ReminderLeadUnit.MINUTES) 5 else 1
                                                customValue = (customValue - step).coerceAtLeast(selectedUnit.minValue)
                                            },
                                            enabled = customValue > selectedUnit.minValue,
                                            modifier = Modifier.testTag("smart_ddl_value_dec")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Remove,
                                                contentDescription = "减少数值",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = "提前 $customValue ${selectedUnit.shortLabel}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        IconButton(
                                            onClick = {
                                                val step = if (selectedUnit == ReminderLeadUnit.MINUTES) 5 else 1
                                                customValue = (customValue + step).coerceAtMost(selectedUnit.maxValue)
                                            },
                                            enabled = customValue < selectedUnit.maxValue,
                                            modifier = Modifier.testTag("smart_ddl_value_inc")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "增加数值",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                AtelierPrimaryButton(
                                    text = when {
                                        alreadyExists -> "已存在"
                                        isAtLimit -> "已满"
                                        else -> "添加"
                                    },
                                    icon = Icons.Filled.Add,
                                    enabled = !alreadyExists && !isAtLimit,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    onClick = {
                                        if (!alreadyExists && !isAtLimit) {
                                            draft = draft.withAddedTier(candidateOffsetMinutes)
                                        }
                                    },
                                    modifier = Modifier.testTag("smart_ddl_add_tier_btn")
                                )
                            }

                            // Quick Pick Pills for active unit
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                selectedUnit.quickValues.forEach { qVal ->
                                    val qMins = qVal * selectedUnit.minutesPerUnit
                                    val isInTiers = qMins in draft.tiersMinutes
                                    Surface(
                                        shape = CampusShapeTokens.pill,
                                        color = if (isInTiers) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = if (isInTiers) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                        } else {
                                            CampusDepth.hairlineBorder()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CampusShapeTokens.pill)
                                            .clickable {
                                                customValue = qVal
                                                if (!isInTiers && draft.tiersMinutes.size < SmartDdlReminderConfig.MAX_TIERS) {
                                                    draft = draft.withAddedTier(qMins)
                                                }
                                            }
                                            .testTag("smart_ddl_quick_${selectedUnit.name.lowercase()}_$qVal")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = if (isInTiers) "✓ ${qVal}${selectedUnit.shortLabel}" else "+ ${qVal}${selectedUnit.shortLabel}",
                                                style = ChronoTypography.telemetryPill,
                                                color = if (isInTiers) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. System Alarm Service Deep Linkage Card
            val extendedColors = LocalExtendedColors.current
            Surface(
                shape = CampusShapeTokens.large,
                color = CampusDepth.editorialCardContainer(),
                border = CampusDepth.hairlineBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "系统闹钟服务深度联动",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val bannerBg = if (canExactAlarm) {
                        extendedColors.successContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                    val bannerFg = if (canExactAlarm) {
                        extendedColors.onSuccessContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                    Surface(
                        shape = CampusShapeTokens.medium,
                        color = bannerBg,
                        border = BorderStroke(1.dp, bannerFg.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (canExactAlarm) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = bannerFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (canExactAlarm) {
                                        val nextStr = nextSystemAlarmMillis?.let { MemoAlarmScheduler.formatDateTime(it) }
                                        if (nextStr != null) "系统闹钟就绪 · 下次唤醒 $nextStr" else "系统精确闹钟通道已授权"
                                    } else {
                                        "尚未授权「闹钟与提醒」精确权限"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = bannerFg
                                )
                                Text(
                                    text = if (canExactAlarm) {
                                        "通过 AlarmManager.setAlarmClock 穿透系统休眠并显示状态栏闹钟"
                                    } else {
                                        "授权后可在息屏 Doze 模式下准时强唤醒"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bannerFg.copy(alpha = 0.84f)
                                )
                            }
                            if (!canExactAlarm) {
                                Button(
                                    onClick = { OemKeepAliveHelper.openExactAlarmSettings(context) },
                                    shape = CampusShapeTokens.pill,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("smart_ddl_grant_exact_alarm_btn")
                                ) {
                                    Text(
                                        text = "去授权",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Toggle: AlarmClock strong wakeup channel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                draft = draft.copy(useSystemAlarmClock = !draft.useSystemAlarmClock)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AlarmOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启用系统 AlarmClock 强唤醒通道",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "状态栏展示系统闹钟标识，防系统后台查杀与延迟",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.72f)
                            )
                        }
                        MinimalistToggleSwitch(
                            checked = draft.useSystemAlarmClock,
                            onCheckedChange = { draft = draft.copy(useSystemAlarmClock = it) },
                            modifier = Modifier.testTag("smart_ddl_system_alarm_switch")
                        )
                    }

                    // Sculptural Scope Pill Tray when AlarmClock is enabled
                    AnimatedVisibility(visible = draft.useSystemAlarmClock && draft.enabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CampusShapeTokens.pill,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = CampusDepth.hairlineBorder(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SystemAlarmLinkScope.entries.forEach { scope ->
                                        val selected = draft.alarmClockScope == scope
                                        Surface(
                                            shape = CampusShapeTokens.pill,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(CampusShapeTokens.pill)
                                                .clickable { draft = draft.copy(alarmClockScope = scope) }
                                                .testTag("smart_ddl_scope_${scope.id.lowercase()}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = scope.shortLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Text(
                                text = draft.alarmClockScope.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.72f)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    // Toggle: High priority only
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                draft = draft.copy(highPriorityOnly = !draft.highPriorityOnly)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "仅对重要与紧急 DDL 应用多重梯度",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "普通优先级待办保持单次提醒，避免通知过载",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.72f)
                            )
                        }
                        MinimalistToggleSwitch(
                            checked = draft.highPriorityOnly,
                            onCheckedChange = { draft = draft.copy(highPriorityOnly = it) },
                            modifier = Modifier.testTag("smart_ddl_high_priority_only_switch")
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )

                    // Toggle: Auto-sync native Clock app for urgent DDL
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                draft = draft.copy(autoSyncNativeClockOnSave = !draft.autoSyncNativeClockOnSave)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "保存高优 DDL 时联动手机原生时钟",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "自动调用系统时钟 App 写入最近一次临近提醒闹钟",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.solidMutedTextOnSurface(0.72f)
                            )
                        }
                        MinimalistToggleSwitch(
                            checked = draft.autoSyncNativeClockOnSave,
                            onCheckedChange = { draft = draft.copy(autoSyncNativeClockOnSave = it) },
                            modifier = Modifier.testTag("smart_ddl_auto_native_clock_switch")
                        )
                    }
                }
            }

            // 4. Bottom Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AtelierPrimaryButton(
                    text = "保存梯度并重算全部系统闹钟",
                    icon = Icons.Filled.Sync,
                    onClick = {
                        persistAndReschedule(draft, true)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_ddl_apply_reschedule_btn")
                )

                AtelierOutlinedButton(
                    text = "一键同步最近 DDL 到手机原生时钟",
                    icon = Icons.Filled.AlarmAdd,
                    onClick = {
                        persistAndReschedule(draft, false)
                        val synced = MemoAlarmScheduler.syncNextUpcomingDdlToNativeClock(
                            context = context,
                            memos = allMemos,
                            skipUi = false
                        )
                        if (synced != null) {
                            val (memo, stage) = synced
                            onShowMessage(
                                "已联动系统时钟：${memo.title}（${MemoAlarmScheduler.formatDateTime(stage.triggerMillis)}）"
                            )
                        } else {
                            onShowMessage("当前暂无未来待触发的 DDL 提醒可同步至系统时钟")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_ddl_sync_native_clock_btn")
                )
            }
        }
    }
}

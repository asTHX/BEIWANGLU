package com.example.ui.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EnergySavingsLeaf
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.system.SmartDdlReminderConfig
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.ChronoBadge
import com.example.ui.components.LiveBreathingDot
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.components.horizontalFadingEdge
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusPalette
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.CustomSeedColorEngine
import com.example.ui.theme.DynamicColorSource
import com.example.ui.theme.DynamicWallpaperColorEngine
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.rememberDynamicWallpaperSnapshot
import com.example.ui.theme.LocalExtendedColors

internal enum class SettingsSubPage(val title: String) {
    APPEARANCE("外观与纸墨"),
    HOME_TODO("首页与待办"),
    REMINDERS("提醒与通知"),
    FOCUS_CALENDAR("专注与周历"),
    PERMISSIONS_WIDGETS("权限与小组件"),
    DATA_MAINTENANCE("云同步与数据")
}

@Composable
private fun SettingsSubPageContainer(
    testTag: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .atelierHorizonGlow(intensity = 0.5f),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 6.dp, bottom = 36.dp)
                .testTag(testTag)
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SettingsAppearancePage(
    preferences: AppPreferencesState,
    currentPalette: CampusPalette,
    onSelectThemeMode: (ThemePreferenceMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onToggleImmersiveFullscreen: (Boolean) -> Unit,
    onSelectPalette: (CampusPalette) -> Unit = {},
    onOpenCustomSeedPicker: () -> Unit = {},
    onOpenPalettePicker: () -> Unit,
    onToggleCompactCard: (Boolean) -> Unit
) {
    val supportsDynamicColor = DynamicWallpaperColorEngine.isSupported()
    val isDarkMode = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val liveWallpaperSnapshot = rememberDynamicWallpaperSnapshot(enabled = supportsDynamicColor)
    val dynamicSubtitle = when {
        !preferences.useDynamicColor && liveWallpaperSnapshot.source == DynamicColorSource.WALLPAPER_COLORS ->
            "已检测到系统壁纸主色，开启后实时生成动态配色"
        preferences.useDynamicColor && liveWallpaperSnapshot.source == DynamicColorSource.WALLPAPER_COLORS ->
            "已实时提取当前壁纸色系，更换壁纸后自动同步"
        preferences.useDynamicColor && liveWallpaperSnapshot.source == DynamicColorSource.SYSTEM_MONET ->
            "已启用系统 Material You 动态配色方案"
        else ->
            "提取系统壁纸主色，自动生成纸墨协调配色"
    }

    SettingsSubPageContainer(testTag = "settings_subpage_appearance") {
        AtelierSettingsGroupHeader(
            title = "明暗模式与动态取色"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalThemeModeSelector(
                    icon = Icons.Outlined.BrightnessAuto,
                    selectedMode = preferences.themeMode,
                    onSelectMode = onSelectThemeMode
                )
            }
            if (supportsDynamicColor) {
                item {
                    MinimalSettingSwitchRow(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "动态取色 (Material You)",
                        subtitle = dynamicSubtitle,
                        checked = preferences.useDynamicColor,
                        onCheckedChange = onToggleDynamicColor,
                        testTag = "settings_dynamic_color_switch"
                    )
                }
            }
        }

        AtelierSettingsGroupHeader(
            title = "纸墨护眼主题快选"
        )
        AtelierSettingsSegmentedGroup {
            item {
            // Inline horizontal 6-palette + Custom swatch rail for effortless 1-tap preview & switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (supportsDynamicColor && preferences.useDynamicColor) 0.72f else 1f)
                    .horizontalFadingEdge()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CampusPalette.STATIC_PALETTES.forEach { palette ->
                    val scheme = palette.colorScheme(isDarkMode)
                    val isSelected = !preferences.useDynamicColor && palette == currentPalette
                    Surface(
                        shape = CampusShapeTokens.medium,
                        color = scheme.surfaceContainer,
                        border = if (isSelected) {
                            BorderStroke(2.dp, scheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .width(96.dp)
                            .heightIn(min = 78.dp)
                            .clip(CampusShapeTokens.medium)
                            .clickable {
                                onSelectPalette(palette)
                            }
                            .testTag("settings_quick_palette_${palette.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(scheme.primary, scheme.secondary, scheme.surfaceContainerLowest).forEach { dot ->
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(dot)
                                                .border(0.5.dp, scheme.onSurface.copy(alpha = 0.22f), CircleShape)
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(scheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "已选中",
                                            tint = scheme.onPrimary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = palette.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 7th swatch: Custom Seed Color (tap selects; tap when selected or long-press opens customizer)
                val customScheme = CustomSeedColorEngine.deriveColorScheme(
                    seedColor = Color(preferences.customSeedColor),
                    isDark = isDarkMode
                )
                val isCustomSelected = !preferences.useDynamicColor && currentPalette == CampusPalette.CUSTOM
                Surface(
                    shape = CampusShapeTokens.medium,
                    color = customScheme.surfaceContainer,
                    border = if (isCustomSelected) {
                        BorderStroke(2.dp, customScheme.primary)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .width(104.dp)
                        .heightIn(min = 78.dp)
                        .clip(CampusShapeTokens.medium)
                        .combinedClickable(
                            onClick = {
                                if (isCustomSelected) {
                                    onOpenCustomSeedPicker()
                                } else {
                                    onSelectPalette(CampusPalette.CUSTOM)
                                }
                            },
                            onLongClick = onOpenCustomSeedPicker
                        )
                        .testTag("settings_quick_palette_custom")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    Color(preferences.customSeedColor),
                                    customScheme.primary,
                                    customScheme.secondary
                                ).forEach { dot ->
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(dot)
                                            .border(0.5.dp, customScheme.onSurface.copy(alpha = 0.22f), CircleShape)
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isCustomSelected) Icons.Filled.Check else Icons.Outlined.Edit,
                                contentDescription = "自定义主色",
                                tint = customScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "自定义",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Medium,
                            color = customScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            }

            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Palette,
                    title = "打开完整纸墨预览工坊",
                    subtitle = if (supportsDynamicColor && preferences.useDynamicColor) {
                        "当前已启用动态取色（点击可预览全部纸墨色卡）"
                    } else {
                        null
                    },
                    subtitleContent = if (supportsDynamicColor && preferences.useDynamicColor) {
                        null
                    } else {
                        {
                            MinimalPaletteSubtitle(
                                palette = currentPalette,
                                customSeedColor = preferences.customSeedColor
                            )
                        }
                    },
                    onClick = onOpenPalettePicker,
                    testTag = "settings_palette_row"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "屏幕显示与密度"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.Fullscreen,
                    title = "沉浸式全屏",
                    subtitle = "每次进入应用自动隐藏顶部状态栏与底部系统导航栏（边缘滑动可临时呼出）",
                    checked = preferences.immersiveFullscreen,
                    onCheckedChange = onToggleImmersiveFullscreen,
                    testTag = "settings_immersive_fullscreen_switch"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.ViewAgenda,
                    title = "紧凑卡片列表",
                    subtitle = "缩小卡片留白，同屏展示更多待办",
                    checked = preferences.compactCardMode,
                    onCheckedChange = onToggleCompactCard,
                    testTag = "settings_compact_card_switch"
                )
            }
        }
    }
}

@Composable
internal fun SettingsHomeTodoPage(
    preferences: AppPreferencesState,
    resolvedDefaultCategoryLabel: String,
    onOpenSortOrderPicker: () -> Unit,
    onOpenDefaultDueTimePicker: () -> Unit,
    onOpenDefaultCategoryPicker: () -> Unit,
    onUpdatePreferences: (AppPreferencesState) -> Unit,
    onToggleRequireManualCheckDaily: (Boolean) -> Unit
) {
    val defaultDueTimeText = com.example.system.ReminderSchedulePolicy.formatHourMinute(
        preferences.defaultDueHour,
        preferences.defaultDueMinute
    )

    SettingsSubPageContainer(testTag = "settings_subpage_home_todo") {
        AtelierSettingsGroupHeader(
            title = "新建待办默认值"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Schedule,
                    title = "新建默认截止时间",
                    subtitle = "$defaultDueTimeText · 今日已过则自动顺延至明日",
                    tabularSubtitle = true,
                    onClick = onOpenDefaultDueTimePicker,
                    testTag = "settings_default_due_time_row"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Label,
                    title = "新建默认分类",
                    subtitle = resolvedDefaultCategoryLabel,
                    onClick = onOpenDefaultCategoryPicker,
                    testTag = "settings_default_category_row"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.Alarm,
                    title = "新建默认加入倒计时",
                    subtitle = "带截止时间的任务自动参与倒计时",
                    checked = preferences.defaultShowInCountdown,
                    onCheckedChange = {
                        onUpdatePreferences(preferences.copy(defaultShowInCountdown = it))
                    },
                    testTag = "settings_default_show_in_countdown_switch"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "首页显隐与默认筛选"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.AutoMirrored.Outlined.Sort,
                    title = "列表排序规则",
                    subtitle = preferences.memoSortOrder.label,
                    onClick = onOpenSortOrderPicker,
                    testTag = "settings_sort_order_row"
                )
            }
            item {
                AtelierInlineSegmentedChoiceRow(
                    icon = Icons.Outlined.FilterList,
                    title = "首页默认筛选",
                    subtitle = "仅决定每次打开应用时的默认视图，不影响手动切换筛选",
                    options = HomeStatusFilterDefault.entries.map { it to it.label },
                    selected = preferences.defaultHomeStatusFilter,
                    onSelect = { chosen ->
                        onUpdatePreferences(preferences.copy(defaultHomeStatusFilter = chosen))
                    },
                    testTagPrefix = "settings_home_status_filter"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.DashboardCustomize,
                    title = "显示顶部 DDL 雷达卡",
                    subtitle = "关闭后隐藏顶部雷达卡与合并逾期条，主列表仍保留全部事项",
                    checked = preferences.showHomeRadarCard,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(
                            preferences.copy(
                                showHomeRadarCard = enabled,
                                showCountdownBannerOnHome = enabled
                            )
                        )
                    },
                    testTag = "settings_show_home_radar_card_switch"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.EventAvailable,
                    title = "显示首页「今日待办」卡片",
                    subtitle = "聚合展示当天待推进任务与进度",
                    checked = preferences.showTodayTodoCardOnHome,
                    onCheckedChange = {
                        onUpdatePreferences(preferences.copy(showTodayTodoCardOnHome = it))
                    },
                    testTag = "settings_show_today_card_switch"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.WarningAmber,
                    title = "显示逾期顺延预警",
                    subtitle = "雷达卡开启时，任务过期提示一键顺延至明天",
                    checked = preferences.showOverdueRescueBannerOnHome,
                    onCheckedChange = {
                        onUpdatePreferences(preferences.copy(showOverdueRescueBannerOnHome = it))
                    },
                    testTag = "settings_show_overdue_banner_switch"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.UnfoldLess,
                    title = "默认折叠阶段计划",
                    subtitle = "每次打开应用时先收起阶段计划卡片，点击标题仍可展开",
                    checked = preferences.collapseHomeMilestonesByDefault,
                    onCheckedChange = {
                        onUpdatePreferences(preferences.copy(collapseHomeMilestonesByDefault = it))
                    },
                    testTag = "settings_collapse_milestones_switch"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "勾选与打卡行为"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.CheckBox,
                    title = "完成前二次确认",
                    subtitle = "关闭后点圆点或右滑直接完成，并弹出撤销提示",
                    checked = preferences.confirmBeforeComplete,
                    onCheckedChange = {
                        onUpdatePreferences(preferences.copy(confirmBeforeComplete = it))
                    },
                    testTag = "settings_confirm_before_complete_switch"
                )
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.TaskAlt,
                    title = "每日任务需手动打卡",
                    subtitle = "开启后未按时勾选将标记为逾期",
                    checked = preferences.requireManualCheckForDaily,
                    onCheckedChange = onToggleRequireManualCheckDaily,
                    testTag = "settings_require_manual_check_daily_switch"
                )
            }
        }
    }
}

@Composable
internal fun SettingsRemindersPage(
    preferences: AppPreferencesState,
    smartDdlConfig: SmartDdlReminderConfig,
    dailyDigestEnabled: Boolean,
    onOpenSmartDdlSheet: () -> Unit,
    onOpenReminderOffsetPicker: () -> Unit,
    onOpenReminderModePicker: () -> Unit,
    onToggleDailyDigest: (Boolean) -> Unit,
    onOpenMorningDigestTimePicker: () -> Unit,
    onOpenEveningDigestTimePicker: () -> Unit,
    onToggleDndEnabled: (Boolean) -> Unit,
    onOpenDndStartTimePicker: () -> Unit,
    onOpenDndEndTimePicker: () -> Unit,
    onToggleOngoingNotification: (Boolean) -> Unit
) {
    val offsetLabel = SmartDdlReminderConfig.formatOffsetLabel(
        minutes = preferences.defaultReminderOffsetMinutes,
        withPrefix = true
    )
    val modeLabel = when (preferences.defaultReminderMode) {
        "NOTIFICATION" -> "单次通知"
        "NOTIFICATION_CONTINUOUS" -> "持续阶段通知"
        "ALARM" -> "同步系统闹钟"
        else -> "单次通知"
    }
    val morningTimeText = com.example.system.ReminderSchedulePolicy.formatHourMinute(
        preferences.morningDigestHour,
        preferences.morningDigestMinute
    )
    val eveningTimeText = com.example.system.ReminderSchedulePolicy.formatHourMinute(
        preferences.eveningDigestHour,
        preferences.eveningDigestMinute
    )
    val dndStartText = com.example.system.ReminderSchedulePolicy.formatHourMinute(
        preferences.dndStartHour,
        preferences.dndStartMinute
    )
    val dndEndText = com.example.system.ReminderSchedulePolicy.formatHourMinute(
        preferences.dndEndHour,
        preferences.dndEndMinute
    )
    val dndStartMin = preferences.dndStartHour * 60 + preferences.dndStartMinute
    val dndEndMin = preferences.dndEndHour * 60 + preferences.dndEndMinute
    val dndEndLabel = when {
        dndStartMin == dndEndMin -> "$dndEndText · 起止相同暂不生效"
        dndStartMin > dndEndMin -> "次日 $dndEndText"
        else -> dndEndText
    }

    SettingsSubPageContainer(testTag = "settings_subpage_reminders") {
        AtelierSettingsGroupHeader(
            title = "DDL 多级梯度与新建默认"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Alarm,
                    title = "DDL 智能梯度提醒",
                    subtitle = if (smartDdlConfig.enabled) {
                        smartDdlConfig.formatCompactSummary()
                    } else {
                        "已关闭"
                    },
                    tabularSubtitle = true,
                    onClick = onOpenSmartDdlSheet,
                    testTag = "settings_smart_ddl_gradient_row"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.AlarmOn,
                    title = "新建默认提醒量",
                    subtitle = offsetLabel,
                    tabularSubtitle = true,
                    onClick = onOpenReminderOffsetPicker,
                    testTag = "settings_reminder_offset_row"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Notifications,
                    title = "新建默认提醒方式",
                    subtitle = modeLabel,
                    onClick = onOpenReminderModePicker,
                    testTag = "settings_reminder_mode_row"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "每日推送与常驻看板"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "每日早晚简报与盘点",
                    subtitle = "早间推送今明待办简报，晚间盘点未来 72 小时日程",
                    checked = dailyDigestEnabled,
                    onCheckedChange = onToggleDailyDigest,
                    testTag = "settings_daily_digest_switch"
                )
            }
            if (dailyDigestEnabled) {
                item {
                    MinimalSettingRow(
                        icon = Icons.Outlined.WbSunny,
                        title = "早间简报时间",
                        subtitle = morningTimeText,
                        tabularSubtitle = true,
                        onClick = onOpenMorningDigestTimePicker,
                        testTag = "settings_morning_digest_time_row"
                    )
                }
                item {
                    MinimalSettingRow(
                        icon = Icons.Outlined.Bedtime,
                        title = "晚间盘点时间",
                        subtitle = eveningTimeText,
                        tabularSubtitle = true,
                        onClick = onOpenEveningDigestTimePicker,
                        testTag = "settings_evening_digest_time_row"
                    )
                }
            }
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.Notifications,
                    title = "通知栏常驻待办看板",
                    subtitle = "在系统通知栏常驻展示关键 DDL，跨天自动静默刷新并支持防误滑恢复",
                    checked = preferences.enableOngoingNotification,
                    onCheckedChange = onToggleOngoingNotification,
                    testTag = "settings_ongoing_notification_switch"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "免打扰时段"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingSwitchRow(
                    icon = Icons.Outlined.DoNotDisturbOn,
                    title = "开启免打扰时段",
                    subtitle = "仅静默普通提醒与盘点，不拦截系统闹钟强唤醒",
                    checked = preferences.dndEnabled,
                    onCheckedChange = onToggleDndEnabled,
                    testTag = "settings_dnd_enabled_switch"
                )
            }
            if (preferences.dndEnabled) {
                item {
                    MinimalSettingRow(
                        icon = Icons.Outlined.Schedule,
                        title = "免打扰开始时间",
                        subtitle = dndStartText,
                        tabularSubtitle = true,
                        onClick = onOpenDndStartTimePicker,
                        testTag = "settings_dnd_start_time_row"
                    )
                }
                item {
                    MinimalSettingRow(
                        icon = Icons.Outlined.Schedule,
                        title = "免打扰结束时间",
                        subtitle = dndEndLabel,
                        tabularSubtitle = true,
                        onClick = onOpenDndEndTimePicker,
                        testTag = "settings_dnd_end_time_row"
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsFocusCalendarPage(
    defaultPomodoroMinutes: Int,
    currentAcademicWeekBadge: String,
    onSelectPomodoroMinutes: (Int) -> Unit,
    onOpenWeekCalibrate: () -> Unit
) {
    SettingsSubPageContainer(testTag = "settings_subpage_focus_calendar") {
        AtelierSettingsGroupHeader(
            title = "番茄专注默认节奏"
        )
        AtelierSettingsGroupCard {
            MinimalPomodoroSelector(
                icon = Icons.Outlined.Timer,
                selectedMinutes = defaultPomodoroMinutes,
                onSelectMinutes = onSelectPomodoroMinutes
            )
        }

        AtelierSettingsGroupHeader(
            title = "学期教学周历"
        )
        AtelierSettingsGroupCard {
            MinimalSettingRow(
                icon = Icons.Outlined.DateRange,
                title = "学校教学周历校准",
                subtitle = currentAcademicWeekBadge,
                tabularSubtitle = true,
                onClick = onOpenWeekCalibrate,
                testTag = "settings_calibrate_week_btn"
            )
        }
    }
}

@Composable
internal fun SettingsPermissionsWidgetsPage(
    readyCount: Int,
    isBatteryUnrestricted: Boolean,
    canExactAlarm: Boolean,
    widgetBgStyle: WidgetBgStyle = WidgetBgStyle.SOLID,
    onSelectWidgetBgStyle: (WidgetBgStyle) -> Unit = {},
    onOpenPermissionGuide: () -> Unit = {},
    onOpenBatterySettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenAutoStartSettings: () -> Unit,
    onPinOrRefreshWidget: () -> Unit,
    onPushOngoingNotification: () -> Unit
) {
    val allReady = readyCount >= 3
    val extendedColors = LocalExtendedColors.current
    val bannerContainer = if (allReady) {
        extendedColors.successContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val bannerContent = if (allReady) {
        extendedColors.onSuccessContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    SettingsSubPageContainer(testTag = "settings_subpage_permissions_widgets") {
        Surface(
            color = bannerContainer,
            shape = CampusShapeTokens.largeIncreased,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (allReady) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = bannerContent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (allReady) "后台提醒守护全部就绪" else "仍有 ${3 - readyCount} 项系统权限待开启",
                        style = EmphasizedTypography.titleSmall,
                        color = bannerContent
                    )
                    Text(
                        text = if (allReady) {
                            "省电白名单、精确闹钟与通知权限均正常"
                        } else {
                            "开启后可保障息屏与深度休眠下准点唤醒"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = bannerContent.copy(alpha = 0.85f)
                    )
                }
                ChronoBadge(
                    text = "$readyCount/3",
                    containerColor = bannerContent.copy(alpha = 0.14f),
                    contentColor = bannerContent,
                    showLiveDot = !allReady,
                    dotColor = bannerContent
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "系统级提醒保活权限"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.VerifiedUser,
                    title = "重新打开权限引导",
                    subtitle = "分步检测通知、精确闹钟与省电白名单状态",
                    onClick = onOpenPermissionGuide,
                    testTag = "settings_reopen_permission_guide_btn"
                )
            }
            item {
                MinimalSettingStatusRow(
                    icon = Icons.Outlined.EnergySavingsLeaf,
                    title = "省电白名单",
                    subtitle = "避免息屏清理导致定时提醒延迟",
                    isGranted = isBatteryUnrestricted,
                    onClick = onOpenBatterySettings,
                    testTag = "battery_whitelist_btn"
                )
            }
            item {
                MinimalSettingStatusRow(
                    icon = Icons.Outlined.AlarmOn,
                    title = "精确闹钟权限",
                    subtitle = "确保截止倒计时与闹钟准点触发",
                    isGranted = canExactAlarm,
                    onClick = onOpenExactAlarmSettings,
                    testTag = "exact_alarm_perm_btn"
                )
            }
            item {
                MinimalSettingStatusRow(
                    icon = Icons.Outlined.PhoneAndroid,
                    title = "后台自启动",
                    subtitle = "重启手机后自动恢复后台提醒守护",
                    isGranted = null,
                    onClick = onOpenAutoStartSettings,
                    testTag = "oem_autostart_btn"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "桌面小组件与常驻通知"
        )
        AtelierSettingsSegmentedGroup {
            item {
                AtelierInlineSegmentedChoiceRow(
                    icon = Icons.Outlined.Layers,
                    title = "小组件背景风格",
                    subtitle = widgetBgStyle.subtitle,
                    options = WidgetBgStyle.entries.map { it to it.label },
                    selected = widgetBgStyle,
                    onSelect = onSelectWidgetBgStyle,
                    testTagPrefix = "settings_widget_bg_style"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Widgets,
                    title = "桌面小组件添加 / 刷新",
                    subtitle = "放置或同步刷新桌面待办小组件",
                    onClick = onPinOrRefreshWidget,
                    testTag = "settings_pin_or_refresh_widget_btn"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "立即推送常驻通知栏",
                    subtitle = "立刻在通知栏更新最新待办看板",
                    onClick = onPushOngoingNotification,
                    testTag = "refresh_notification_bar_btn"
                )
            }
        }
    }
}

@Composable
private fun <T> AtelierInlineSegmentedChoiceRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTagPrefix: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = CampusShapeTokens.pill,
            border = CampusDepth.hairlineBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEachIndexed { idx, (value, label) ->
                    val isSelected = value == selected
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        shape = CampusShapeTokens.pill,
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(CampusShapeTokens.pill)
                            .clickable { onSelect(value) }
                            .testTag("${testTagPrefix}_$idx")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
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
    }
}

@Composable
internal fun SettingsDataMaintenancePage(
    totalCount: Int,
    pendingCount: Int,
    completedCount: Int,
    cloudUserEmail: String? = null,
    isCloudSyncBusy: Boolean = false,
    onSignInCloudAccount: (() -> Unit)? = null,
    onSignOutCloudAccount: (() -> Unit)? = null,
    onExportJsonFile: () -> Unit,
    onImportJsonFile: () -> Unit,
    onCopyBackupClipboard: () -> Unit,
    onOpenPasteRestore: () -> Unit,
    onRestoreDefaultCategories: () -> Unit,
    onClearCompletedClick: () -> Unit
) {
    val hasCompleted = completedCount > 0
    val isCloudConnected = !cloudUserEmail.isNullOrBlank()
    val extendedColors = LocalExtendedColors.current
    val destructiveTint = if (hasCompleted) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
    }
    val destructiveSubTint = if (hasCompleted) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)
    }

    SettingsSubPageContainer(testTag = "settings_subpage_data_maintenance") {
        // Optional Real Google Cloud Account Sync Section
        if (onSignInCloudAccount != null || onSignOutCloudAccount != null) {
            AtelierSettingsGroupHeader(
                title = "云端账号同步"
            )
            AtelierSettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CampusShapeTokens.medium)
                                    .background(
                                        if (isCloudConnected) {
                                            extendedColors.successContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isCloudConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                    contentDescription = null,
                                    tint = if (isCloudConnected) extendedColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isCloudConnected) "云端实时同步已连接" else "本地离线模式（免登录）",
                                    style = EmphasizedTypography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isCloudConnected) {
                                        cloudUserEmail.orEmpty()
                                    } else {
                                        "数据保存在本机；登录 Google 账号可开启 Firestore 云端同步"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (isCloudConnected) {
                            LiveBreathingDot(color = extendedColors.success, size = 7.dp)
                        }
                    }

                    if (isCloudSyncBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "正在验证 Google 账号...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (isCloudConnected && onSignOutCloudAccount != null) {
                        AtelierOutlinedButton(
                            text = "退出云端账号并切回本地模式",
                            onClick = onSignOutCloudAccount,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_cloud_sign_out_btn")
                        )
                    } else if (!isCloudConnected && onSignInCloudAccount != null) {
                        AtelierPrimaryButton(
                            text = "登录 Google 账号开启云同步",
                            onClick = onSignInCloudAccount,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_cloud_sign_in_btn")
                        )
                    }
                }
            }
        }

        AtelierSettingsGroupHeader(
            title = "离线 JSON 备份与迁移"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "导出 .json 备份文件",
                    subtitle = "保存全部待办至本地文件防丢失",
                    onClick = onExportJsonFile,
                    testTag = "settings_export_json_btn"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.FileUpload,
                    title = "从文件导入恢复",
                    subtitle = "选择本地备份文件恢复备忘数据",
                    onClick = onImportJsonFile,
                    testTag = "settings_import_json_btn"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.ContentCopy,
                    title = "复制备份到剪贴板",
                    subtitle = "复制 JSON 文本便于跨设备迁移",
                    onClick = onCopyBackupClipboard,
                    testTag = "settings_copy_backup_btn"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.ContentPaste,
                    title = "从剪贴板粘贴恢复",
                    subtitle = "粘贴备份 JSON 文本合并恢复",
                    onClick = onOpenPasteRestore,
                    testTag = "settings_paste_restore_btn"
                )
            }
        }

        AtelierSettingsGroupHeader(
            title = "分类与归档清理"
        )
        AtelierSettingsSegmentedGroup {
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.Restore,
                    title = "恢复默认分类标签",
                    subtitle = "补全系统内置的学业与生活分类",
                    onClick = onRestoreDefaultCategories,
                    testTag = "settings_restore_default_categories_btn"
                )
            }
            item {
                MinimalSettingRow(
                    icon = Icons.Outlined.CleaningServices,
                    title = "清理已完成归档",
                    subtitle = if (!hasCompleted) {
                        "当前暂无已完成的归档事项"
                    } else {
                        "清空全部 $completedCount 条已完成事项"
                    },
                    titleColor = destructiveTint,
                    subtitleColor = destructiveSubTint,
                    iconTint = destructiveTint,
                    tabularSubtitle = true,
                    onClick = onClearCompletedClick,
                    testTag = "settings_clear_completed_btn"
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            ChronoBadge(
                text = "共 $totalCount 条 · 待办 $pendingCount · 已归档 $completedCount",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

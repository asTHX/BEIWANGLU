package com.example.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.MemoItem
import com.example.system.CustomAiConfig
import com.example.system.DDLNotificationHelper
import com.example.system.DDLReminderGuardianWorker
import com.example.system.MemoAlarmScheduler
import com.example.system.MemoTimeEngine
import com.example.system.OemKeepAliveHelper
import com.example.system.SmartDdlReminderConfig
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierOutlinedButton
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.AtelierTag
import com.example.ui.components.AtelierTextField
import com.example.ui.components.ChronoBadge
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusPalette
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.DynamicWallpaperColorEngine
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.PalettePickerBottomSheet
import com.example.widget.DDLAppWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ThemePreferenceMode(val id: String, val label: String, val subtitle: String) {
    SYSTEM("SYSTEM", "跟随系统", "根据系统深浅色外观自动切换"),
    LIGHT("LIGHT", "浅色纸感", "全天候米白纸质手账风格"),
    DARK("DARK", "深色护眼", "高对比深色纸墨夜间护眼风格");

    companion object {
        fun fromId(id: String?): ThemePreferenceMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class MemoSortOrder(val id: String, val label: String, val subtitle: String) {
    BY_DEADLINE("BY_DEADLINE", "按截止时间（近→远）", "临近 DDL 事项优先展示置顶"),
    BY_PRIORITY("BY_PRIORITY", "按重要优先级（高→低）", "星标重要待办排在前方"),
    BY_CATEGORY("BY_CATEGORY", "按分类标签聚合", "按课程、复习、项目分类聚合归类");

    companion object {
        fun fromId(id: String?): MemoSortOrder =
            entries.firstOrNull { it.id == id } ?: BY_DEADLINE
    }
}

@androidx.compose.runtime.Immutable
data class AppPreferencesState(
    val themeMode: ThemePreferenceMode = ThemePreferenceMode.SYSTEM,
    val selectedPaletteId: String = CampusPalette.WARM_PAPER.id,
    val useDynamicColor: Boolean = false,
    val immersiveFullscreen: Boolean = false,
    val compactCardMode: Boolean = false,
    val showCountdownBannerOnHome: Boolean = true,
    val showTodayTodoCardOnHome: Boolean = true,
    val showOverdueRescueBannerOnHome: Boolean = true,
    val defaultShowInCountdown: Boolean = true,
    val memoSortOrder: MemoSortOrder = MemoSortOrder.BY_DEADLINE,
    val defaultReminderOffsetMinutes: Int = 5,
    val defaultReminderMode: String = "NOTIFICATION",
    val defaultPomodoroMinutes: Int = 25,
    val enableOngoingNotification: Boolean = true,
    val confirmBeforeComplete: Boolean = false,
    val requireManualCheckForDaily: Boolean = false
) {
    companion object {
        fun load(prefs: SharedPreferences): AppPreferencesState {
            return AppPreferencesState(
                themeMode = ThemePreferenceMode.fromId(prefs.getString("pref_theme_mode", ThemePreferenceMode.SYSTEM.id)),
                selectedPaletteId = prefs.getString("selected_palette", CampusPalette.WARM_PAPER.id)
                    ?: CampusPalette.WARM_PAPER.id,
                useDynamicColor = prefs.getBoolean("pref_use_dynamic_color", false),
                immersiveFullscreen = prefs.getBoolean("pref_immersive_fullscreen", false),
                compactCardMode = prefs.getBoolean("pref_compact_card_mode", false),
                showCountdownBannerOnHome = prefs.getBoolean("pref_show_countdown_banner", true),
                showTodayTodoCardOnHome = prefs.getBoolean("pref_show_today_todo_card", true),
                showOverdueRescueBannerOnHome = prefs.getBoolean("pref_show_overdue_rescue_banner", true),
                defaultShowInCountdown = prefs.getBoolean("pref_default_show_in_countdown", true),
                memoSortOrder = MemoSortOrder.fromId(prefs.getString("pref_memo_sort_order", MemoSortOrder.BY_DEADLINE.id)),
                defaultReminderOffsetMinutes = prefs.getInt("default_reminder_offset_minutes", 5),
                defaultReminderMode = prefs.getString("pref_default_reminder_mode", "NOTIFICATION") ?: "NOTIFICATION",
                defaultPomodoroMinutes = prefs.getInt("pref_default_pomodoro_minutes", 25),
                enableOngoingNotification = prefs.getBoolean("pref_enable_ongoing_notification", true),
                confirmBeforeComplete = prefs.getBoolean("pref_confirm_before_complete", false),
                requireManualCheckForDaily = prefs.getBoolean("pref_require_manual_check_for_daily", false)
            )
        }

        fun save(prefs: SharedPreferences, state: AppPreferencesState) {
            prefs.edit()
                .putString("pref_theme_mode", state.themeMode.id)
                .putString("selected_palette", state.selectedPaletteId)
                .putBoolean("pref_use_dynamic_color", state.useDynamicColor)
                .putBoolean("pref_immersive_fullscreen", state.immersiveFullscreen)
                .putBoolean("pref_compact_card_mode", state.compactCardMode)
                .putBoolean("pref_show_countdown_banner", state.showCountdownBannerOnHome)
                .putBoolean("pref_show_today_todo_card", state.showTodayTodoCardOnHome)
                .putBoolean("pref_show_overdue_rescue_banner", state.showOverdueRescueBannerOnHome)
                .putBoolean("pref_default_show_in_countdown", state.defaultShowInCountdown)
                .putString("pref_memo_sort_order", state.memoSortOrder.id)
                .putInt("default_reminder_offset_minutes", state.defaultReminderOffsetMinutes)
                .putString("pref_default_reminder_mode", state.defaultReminderMode)
                .putInt("pref_default_pomodoro_minutes", state.defaultPomodoroMinutes)
                .putBoolean("pref_enable_ongoing_notification", state.enableOngoingNotification)
                .putBoolean("pref_confirm_before_complete", state.confirmBeforeComplete)
                .putBoolean("pref_require_manual_check_for_daily", state.requireManualCheckForDaily)
                .apply()
        }
    }
}

/**
 * Chrono-Paper Atelier 多级设置中心（分组卡片一级目录 + 二级子页 + 关于工坊弹窗）
 * 全屏 Dialog 承载，系统返回键/顶部返回箭头逐级返回：二级子页 → 一级目录 → 应用主页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsMenuSheet(
    preferences: AppPreferencesState,
    currentAcademicWeekBadge: String,
    allMemos: List<MemoItem>,
    onUpdatePreferences: (AppPreferencesState) -> Unit,
    onOpenWeekCalibrate: () -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Unit,
    onClearCompletedMemos: (List<MemoItem>) -> Unit,
    onRestoreDefaultCategories: () -> Unit = {},
    cloudUserEmail: String? = null,
    isCloudSyncBusy: Boolean = false,
    onSignInCloudAccount: (() -> Unit)? = null,
    onSignOutCloudAccount: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = LocalReducedMotion.current

    var activeSubPageName by rememberSaveable { mutableStateOf<String?>(null) }
    val activeSubPage = remember(activeSubPageName) {
        activeSubPageName?.let { name -> SettingsSubPage.entries.firstOrNull { it.name == name } }
    }

    var dailyDigestEnabled by remember {
        mutableStateOf(DDLReminderGuardianWorker.isDailyDigestEnabled(context))
    }

    var showPalettePicker by rememberSaveable { mutableStateOf(false) }
    var showSortOrderPicker by rememberSaveable { mutableStateOf(false) }
    var showSmartDdlReminderSheet by rememberSaveable { mutableStateOf(false) }
    var showCustomAiConfigSheet by rememberSaveable { mutableStateOf(false) }
    var showReminderOffsetPicker by rememberSaveable { mutableStateOf(false) }
    var showReminderModePicker by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var smartDdlConfig by remember { mutableStateOf(SmartDdlReminderConfig.load(context)) }
    var customAiConfig by remember { mutableStateOf(CustomAiConfig.load(context)) }

    var showRestoreDialog by rememberSaveable { mutableStateOf(false) }
    var showClearCompletedConfirm by rememberSaveable { mutableStateOf(false) }
    var restoreJsonInput by rememberSaveable { mutableStateOf("") }

    var notificationPermGranted by remember {
        mutableStateOf(DDLNotificationHelper.hasNotificationPermission(context))
    }
    var isBatteryUnrestricted by remember {
        mutableStateOf(OemKeepAliveHelper.isIgnoringBatteryOptimizations(context))
    }
    var canExactAlarm by remember {
        mutableStateOf(OemKeepAliveHelper.canScheduleExactAlarms(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermGranted = DDLNotificationHelper.hasNotificationPermission(context)
                isBatteryUnrestricted = OemKeepAliveHelper.isIgnoringBatteryOptimizations(context)
                canExactAlarm = OemKeepAliveHelper.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPermGranted = granted
        if (granted) {
            DDLNotificationHelper.updateOngoingDDLNotification(context, allMemos, forceShow = true)
        }
    }

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = onExportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("已导出 ${allMemos.size} 条备忘至本地 JSON 文件")
            }.onFailure { e ->
                onShowMessage("导出文件失败：${e.localizedMessage ?: "未知错误"}")
            }
        }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val rawJson = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                }.orEmpty()
                if (rawJson.isNotBlank()) {
                    onImportBackupJson(rawJson)
                } else {
                    onShowMessage("所选文件内容为空，请检查备份文件")
                }
            }.onFailure { e ->
                onShowMessage("读取备份文件失败：${e.localizedMessage ?: "格式不支持"}")
            }
        }
    }

    val completedMemos = remember(allMemos) { allMemos.filter { it.isCompleted } }
    val pendingCount = allMemos.size - completedMemos.size
    val currentPalette = remember(preferences.selectedPaletteId) {
        CampusPalette.fromId(preferences.selectedPaletteId)
    }
    val shortWeekSummary = remember(currentAcademicWeekBadge) {
        currentAcademicWeekBadge
            .substringBefore("·")
            .replace(" ", "")
            .trim()
            .ifBlank { currentAcademicWeekBadge }
    }

    val readyCount = (if (notificationPermGranted) 1 else 0) +
        (if (canExactAlarm) 1 else 0) +
        (if (isBatteryUnrestricted) 1 else 0)
    val allPermissionsReady = readyCount == 3
    val isDynamicActive = preferences.useDynamicColor && DynamicWallpaperColorEngine.isSupported()
    val isCloudConnected = !cloudUserEmail.isNullOrBlank()
    val extendedColors = LocalExtendedColors.current

    val handleNavigateBack: () -> Unit = {
        if (activeSubPage != null) {
            activeSubPageName = null
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = handleNavigateBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        com.example.system.SyncDialogImmersiveSystemBars(enabled = preferences.immersiveFullscreen)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            BackHandler(onBack = handleNavigateBack)

            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    TopAppBar(
                        windowInsets = if (preferences.immersiveFullscreen) {
                            androidx.compose.foundation.layout.WindowInsets.displayCutout
                        } else {
                            TopAppBarDefaults.windowInsets
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = handleNavigateBack,
                                modifier = Modifier.testTag("settings_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (activeSubPage != null) "返回设置目录" else "返回主页",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        title = {
                            Text(
                                text = activeSubPage?.title ?: "偏好与工坊设置",
                                style = EmphasizedTypography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                }
            ) { innerPadding ->
                AnimatedContent(
                    targetState = activeSubPage,
                    transitionSpec = {
                        if (reducedMotion) {
                            ContentTransform(
                                targetContentEnter = fadeIn(snap()),
                                initialContentExit = fadeOut(snap())
                            )
                        } else if (targetState != null) {
                            ContentTransform(
                                targetContentEnter = slideInHorizontally(
                                    animationSpec = tween(220, easing = CampusMotion.EaseOutCubic)
                                ) { fullWidth -> fullWidth },
                                initialContentExit = slideOutHorizontally(
                                    animationSpec = tween(220, easing = CampusMotion.EaseOutCubic)
                                ) { fullWidth -> -(fullWidth / 4) },
                                targetContentZIndex = 1f
                            )
                        } else {
                            ContentTransform(
                                targetContentEnter = slideInHorizontally(
                                    animationSpec = tween(220, easing = CampusMotion.EaseOutCubic)
                                ) { fullWidth -> -(fullWidth / 4) },
                                initialContentExit = slideOutHorizontally(
                                    animationSpec = tween(220, easing = CampusMotion.EaseOutCubic)
                                ) { fullWidth -> fullWidth },
                                targetContentZIndex = 0f
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    label = "settings_multilevel_transition"
                ) { page ->
                    when (page) {
                        null -> {
                            // Level 1: Atelier Grouped Settings Directory
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .atelierHorizonGlow(intensity = 0.6f),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 720.dp)
                                        .verticalScroll(rememberScrollState())
                                        .navigationBarsPadding()
                                        .padding(top = 6.dp, bottom = 36.dp)
                                        .testTag("settings_menu_sheet")
                                ) {
                                    // Top Workspace & Active Theme Overview Card
                                    SettingsAtelierHeroSummaryCard(
                                        activeThemeLabel = if (isDynamicActive) "Material You 动态取色" else currentPalette.title,
                                        themeModeLabel = preferences.themeMode.label,
                                        pendingCount = pendingCount,
                                        completedCount = completedMemos.size,
                                        isCloudConnected = isCloudConnected,
                                        onOpenThemeStudio = { showPalettePicker = true }
                                    )

                                    AtelierSettingsGroupHeader(
                                        eyebrow = "APPEARANCE & DISPLAY",
                                        title = "外观与界面"
                                    )
                                    AtelierSettingsGroupCard {
                                        MinimalSettingRow(
                                            icon = Icons.Outlined.Palette,
                                            title = "外观与纸墨",
                                            trailingText = if (isDynamicActive) "动态取色" else currentPalette.title,
                                            onClick = { activeSubPageName = SettingsSubPage.APPEARANCE.name },
                                            testTag = "settings_dir_appearance"
                                        )

                                        AtelierSettingsHairlineDivider()

                                        MinimalSettingRow(
                                            icon = Icons.Outlined.DashboardCustomize,
                                            title = "首页与待办",
                                            trailingText = preferences.memoSortOrder.label.substringBefore("（"),
                                            onClick = { activeSubPageName = SettingsSubPage.HOME_TODO.name },
                                            testTag = "settings_dir_home_todo"
                                        )
                                    }

                                    AtelierSettingsGroupHeader(
                                        eyebrow = "SCHEDULE & INTELLIGENCE",
                                        title = "排期、提醒与智能"
                                    )
                                    AtelierSettingsGroupCard {
                                        MinimalSettingRow(
                                            icon = Icons.Outlined.Notifications,
                                            title = "提醒与通知",
                                            trailingText = if (smartDdlConfig.enabled) "${smartDdlConfig.tiersMinutes.size} 级梯度" else "单次提醒",
                                            onClick = { activeSubPageName = SettingsSubPage.REMINDERS.name },
                                            testTag = "settings_dir_reminders"
                                        )

                                        AtelierSettingsHairlineDivider()

                                        MinimalSettingRow(
                                            icon = Icons.Outlined.Timer,
                                            title = "专注与周历",
                                            trailingText = shortWeekSummary,
                                            onClick = { activeSubPageName = SettingsSubPage.FOCUS_CALENDAR.name },
                                            testTag = "settings_dir_focus_calendar"
                                        )

                                        AtelierSettingsHairlineDivider()

                                        MinimalSettingRow(
                                            icon = Icons.Outlined.AutoAwesome,
                                            title = "AI 模型与 API",
                                            subtitle = customAiConfig.formatCompactSummary(),
                                            subtitleColor = if (customAiConfig.isConfigured) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            onClick = { showCustomAiConfigSheet = true },
                                            testTag = "settings_custom_ai_row"
                                        )
                                    }

                                    AtelierSettingsGroupHeader(
                                        eyebrow = "GUARDIAN & DATA",
                                        title = "权限、云同步与维护"
                                    )
                                    AtelierSettingsGroupCard {
                                        MinimalSettingRow(
                                            icon = Icons.Outlined.VerifiedUser,
                                            title = "权限与小组件",
                                            trailingText = "$readyCount/3 就绪",
                                            trailingTextColor = if (allPermissionsReady) {
                                                extendedColors.success
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            onClick = { activeSubPageName = SettingsSubPage.PERMISSIONS_WIDGETS.name },
                                            testTag = "settings_dir_permissions_widgets"
                                        )

                                        AtelierSettingsHairlineDivider()

                                        MinimalSettingRow(
                                            icon = Icons.Outlined.FolderOpen,
                                            title = "云同步与数据",
                                            trailingText = if (isCloudConnected) "云端已连" else "待办 $pendingCount",
                                            trailingTextColor = if (isCloudConnected) {
                                                extendedColors.success
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            onClick = { activeSubPageName = SettingsSubPage.DATA_MAINTENANCE.name },
                                            testTag = "settings_dir_data_maintenance"
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(26.dp))

                                    // Interactive About Atelier Footer Pill
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CampusShapeTokens.pill,
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = CampusDepth.hairlineBorder(),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(CampusShapeTokens.pill)
                                                .clickable { showAboutDialog = true }
                                                .testTag("settings_about_btn")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Info,
                                                    contentDescription = "关于学途备忘录",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "学途备忘录 v2.5.0 · 关于与设计说明",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsSubPage.APPEARANCE -> {
                            SettingsAppearancePage(
                                preferences = preferences,
                                currentPalette = currentPalette,
                                onSelectThemeMode = { mode ->
                                    onUpdatePreferences(preferences.copy(themeMode = mode))
                                },
                                onToggleDynamicColor = { enabled ->
                                    onUpdatePreferences(preferences.copy(useDynamicColor = enabled))
                                },
                                onToggleImmersiveFullscreen = { enabled ->
                                    onUpdatePreferences(preferences.copy(immersiveFullscreen = enabled))
                                },
                                onSelectPalette = { palette ->
                                    onUpdatePreferences(
                                        preferences.copy(
                                            selectedPaletteId = palette.id,
                                            useDynamicColor = false
                                        )
                                    )
                                },
                                onOpenPalettePicker = { showPalettePicker = true },
                                onToggleCompactCard = { compact ->
                                    onUpdatePreferences(preferences.copy(compactCardMode = compact))
                                }
                            )
                        }

                        SettingsSubPage.HOME_TODO -> {
                            SettingsHomeTodoPage(
                                preferences = preferences,
                                onOpenSortOrderPicker = { showSortOrderPicker = true },
                                onUpdatePreferences = onUpdatePreferences,
                                onToggleRequireManualCheckDaily = { requireManual ->
                                    MemoTimeEngine.setRequireManualCheckForDaily(context, requireManual)
                                    onUpdatePreferences(preferences.copy(requireManualCheckForDaily = requireManual))
                                }
                            )
                        }

                        SettingsSubPage.REMINDERS -> {
                            SettingsRemindersPage(
                                preferences = preferences,
                                smartDdlConfig = smartDdlConfig,
                                dailyDigestEnabled = dailyDigestEnabled,
                                onOpenSmartDdlSheet = { showSmartDdlReminderSheet = true },
                                onOpenReminderOffsetPicker = { showReminderOffsetPicker = true },
                                onOpenReminderModePicker = { showReminderModePicker = true },
                                onToggleDailyDigest = { enabled ->
                                    dailyDigestEnabled = enabled
                                    DDLReminderGuardianWorker.setDailyDigestEnabled(context, enabled)
                                },
                                onToggleOngoingNotification = { enabled ->
                                    val updated = preferences.copy(enableOngoingNotification = enabled)
                                    onUpdatePreferences(updated)
                                    if (enabled) {
                                        DDLNotificationHelper.updateOngoingDDLNotification(
                                            context = context,
                                            memos = allMemos,
                                            forceShow = false
                                        )
                                    } else {
                                        DDLNotificationHelper.cancelNotification(context, 1001)
                                    }
                                }
                            )
                        }

                        SettingsSubPage.FOCUS_CALENDAR -> {
                            SettingsFocusCalendarPage(
                                defaultPomodoroMinutes = preferences.defaultPomodoroMinutes,
                                currentAcademicWeekBadge = currentAcademicWeekBadge,
                                onSelectPomodoroMinutes = { mins ->
                                    onUpdatePreferences(preferences.copy(defaultPomodoroMinutes = mins))
                                },
                                onOpenWeekCalibrate = onOpenWeekCalibrate
                            )
                        }

                        SettingsSubPage.PERMISSIONS_WIDGETS -> {
                            SettingsPermissionsWidgetsPage(
                                readyCount = readyCount,
                                isBatteryUnrestricted = isBatteryUnrestricted,
                                canExactAlarm = canExactAlarm,
                                onOpenBatterySettings = {
                                    OemKeepAliveHelper.openBatteryOptimizationSettings(context)
                                },
                                onOpenExactAlarmSettings = {
                                    OemKeepAliveHelper.openExactAlarmSettings(context)
                                },
                                onOpenAutoStartSettings = {
                                    OemKeepAliveHelper.openOemAutoStartSettings(context)
                                },
                                onPinOrRefreshWidget = {
                                    val refreshed = DDLAppWidgetProvider.pinOrRefreshWidget(context, allMemos)
                                    MemoAlarmScheduler.rescheduleAllActiveReminders(context, allMemos)
                                    DDLReminderGuardianWorker.ensurePeriodicGuardianScheduled(context)
                                    if (refreshed) {
                                        onShowMessage("已同步刷新桌面小组件（长按边框可调大小）")
                                    } else {
                                        onShowMessage("已发起桌面小组件添加请求，添加后可长按调大小")
                                    }
                                },
                                onPushOngoingNotification = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermGranted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        DDLNotificationHelper.updateOngoingDDLNotification(
                                            context = context,
                                            memos = allMemos,
                                            forceShow = true
                                        )
                                        onShowMessage("已推送常驻待办看板至系统通知栏")
                                    }
                                }
                            )
                        }

                        SettingsSubPage.DATA_MAINTENANCE -> {
                            SettingsDataMaintenancePage(
                                totalCount = allMemos.size,
                                pendingCount = pendingCount,
                                completedCount = completedMemos.size,
                                cloudUserEmail = cloudUserEmail,
                                isCloudSyncBusy = isCloudSyncBusy,
                                onSignInCloudAccount = onSignInCloudAccount,
                                onSignOutCloudAccount = onSignOutCloudAccount,
                                onExportJsonFile = {
                                    val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())
                                    exportDocumentLauncher.launch("campus_ddl_backup_$dateTag.json")
                                },
                                onImportJsonFile = {
                                    importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onCopyBackupClipboard = {
                                    val json = onExportBackupJson()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("campus_ddl_backup", json))
                                    onShowMessage("已复制 ${allMemos.size} 条备忘备份数据至剪贴板")
                                },
                                onOpenPasteRestore = { showRestoreDialog = true },
                                onRestoreDefaultCategories = onRestoreDefaultCategories,
                                onClearCompletedClick = {
                                    if (completedMemos.isEmpty()) {
                                        onShowMessage("当前没有已完成事项需要清理")
                                    } else {
                                        showClearCompletedConfirm = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // 底部面板：主题与纸墨工坊
    if (showPalettePicker) {
        PalettePickerBottomSheet(
            currentPalette = CampusPalette.fromId(preferences.selectedPaletteId),
            isDarkMode = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
            useDynamicColor = preferences.useDynamicColor,
            onSelectPalette = { palette ->
                onUpdatePreferences(
                    preferences.copy(
                        selectedPaletteId = palette.id,
                        useDynamicColor = false
                    )
                )
            },
            onToggleDynamicColor = { enabled ->
                onUpdatePreferences(preferences.copy(useDynamicColor = enabled))
            },
            onDismiss = { showPalettePicker = false }
        )
    }

    // 底部面板：待办列表排序规则
    if (showSortOrderPicker) {
        MinimalistOptionPickerSheet(
            title = "待办列表排序规则",
            caption = "决定首页待办卡片的默认排列顺序",
            options = MemoSortOrder.entries.map { order ->
                MinimalistPickerOption(
                    value = order,
                    title = order.label,
                    subtitle = order.subtitle,
                    testTag = "settings_sort_order_${order.id}"
                )
            },
            selectedValue = preferences.memoSortOrder,
            onSelect = { order ->
                onUpdatePreferences(preferences.copy(memoSortOrder = order))
            },
            onDismiss = { showSortOrderPicker = false }
        )
    }

    // 底部面板：自定义 DDL 智能提醒梯度与系统闹钟联动
    if (showSmartDdlReminderSheet) {
        SmartDdlReminderSheet(
            initialConfig = smartDdlConfig,
            allMemos = allMemos,
            onConfigSaved = { updated -> smartDdlConfig = updated },
            onShowMessage = onShowMessage,
            onDismiss = { showSmartDdlReminderSheet = false }
        )
    }

    // 底部面板：自带大模型（BYOK）API 配置
    if (showCustomAiConfigSheet) {
        CustomAiConfigSheet(
            initialConfig = customAiConfig,
            onConfigSaved = { updated -> customAiConfig = updated },
            onShowMessage = onShowMessage,
            onDismiss = { showCustomAiConfigSheet = false }
        )
    }

    // 底部面板：新建默认提醒提前量
    if (showReminderOffsetPicker) {
        val offsetOptions = remember {
            listOf(
                MinimalistPickerOption(-1, "不提醒", "仅记录事项，不触发推送", "settings_reminder_offset_-1"),
                MinimalistPickerOption(0, "准时提醒", "到达截止时间准点推送", "settings_reminder_offset_0"),
                MinimalistPickerOption(5, "提前 5 分钟", "临近交卷或签到推荐", "settings_reminder_offset_5"),
                MinimalistPickerOption(15, "提前 15 分钟", "出发赶往考场或教室", "settings_reminder_offset_15"),
                MinimalistPickerOption(30, "提前 30 分钟", "课前预备与材料检查", "settings_reminder_offset_30"),
                MinimalistPickerOption(60, "提前 1 小时", "充裕准备与收尾阶段", "settings_reminder_offset_60"),
                MinimalistPickerOption(120, "提前 2 小时", "作业核对与提交缓冲", "settings_reminder_offset_120"),
                MinimalistPickerOption(360, "提前 6 小时", "当日冲刺预警", "settings_reminder_offset_360"),
                MinimalistPickerOption(1440, "提前 1 天", "大作业或考试前日提醒", "settings_reminder_offset_1440"),
                MinimalistPickerOption(2880, "提前 2 天", "阶段性复习预警", "settings_reminder_offset_2880"),
                MinimalistPickerOption(4320, "提前 3 天", "重大截稿长周期提醒", "settings_reminder_offset_4320")
            )
        }
        MinimalistOptionPickerSheet(
            title = "新建默认提醒提前量",
            caption = "新建带截止时间的事项时自动应用",
            options = offsetOptions,
            selectedValue = preferences.defaultReminderOffsetMinutes,
            onSelect = { minutes ->
                onUpdatePreferences(preferences.copy(defaultReminderOffsetMinutes = minutes))
            },
            onDismiss = { showReminderOffsetPicker = false }
        )
    }

    // 底部面板：新建默认提醒方式
    if (showReminderModePicker) {
        val modeOptions = remember {
            listOf(
                MinimalistPickerOption(
                    value = "NOTIFICATION",
                    title = "单次通知",
                    subtitle = "到期发送一次系统通知栏提醒",
                    testTag = "settings_reminder_mode_NOTIFICATION"
                ),
                MinimalistPickerOption(
                    value = "NOTIFICATION_CONTINUOUS",
                    title = "持续阶段通知",
                    subtitle = "临近截止日分阶段持续推送提醒",
                    testTag = "settings_reminder_mode_NOTIFICATION_CONTINUOUS"
                ),
                MinimalistPickerOption(
                    value = "ALARM",
                    title = "同步系统闹钟",
                    subtitle = "响铃唤醒屏幕并触发高优先级提醒",
                    testTag = "settings_reminder_mode_ALARM"
                )
            )
        }
        MinimalistOptionPickerSheet(
            title = "新建默认提醒方式",
            caption = "决定新建待办时的默认打扰级别",
            options = modeOptions,
            selectedValue = preferences.defaultReminderMode,
            onSelect = { modeKey ->
                onUpdatePreferences(preferences.copy(defaultReminderMode = modeKey))
            },
            onDismiss = { showReminderModePicker = false }
        )
    }

    // 清理已完成待办确认弹窗（AtelierDialog）
    if (showClearCompletedConfirm) {
        AtelierDialog(
            onDismissRequest = { showClearCompletedConfirm = false },
            eyebrow = "ARCHIVE CLEANUP",
            title = "确认清理已完成事项",
            actions = {
                AtelierOutlinedButton(
                    text = "取消",
                    onClick = { showClearCompletedConfirm = false }
                )
                Button(
                    onClick = {
                        showClearCompletedConfirm = false
                        onClearCompletedMemos(completedMemos)
                    },
                    shape = CampusShapeTokens.pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "确认清理 (${completedMemos.size})",
                        style = EmphasizedTypography.labelLarge
                    )
                }
            }
        ) {
            Text(
                text = "确定要清空全部 ${completedMemos.size} 项已完成的归档事项吗？未完成的待办与提醒不会受到影响。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 粘贴恢复弹窗（AtelierDialog + AtelierTextField）
    if (showRestoreDialog) {
        AtelierDialog(
            onDismissRequest = { showRestoreDialog = false },
            eyebrow = "CLIPBOARD RESTORE",
            title = "粘贴 JSON 备份恢复",
            actions = {
                AtelierOutlinedButton(
                    text = "取消",
                    onClick = { showRestoreDialog = false }
                )
                AtelierPrimaryButton(
                    text = "确认恢复",
                    enabled = restoreJsonInput.isNotBlank(),
                    onClick = {
                        if (restoreJsonInput.isNotBlank()) {
                            onImportBackupJson(restoreJsonInput.trim())
                            restoreJsonInput = ""
                            showRestoreDialog = false
                        }
                    }
                )
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AtelierOutlinedButton(
                    text = "一键读取剪贴板",
                    icon = Icons.Outlined.ContentPaste,
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clipText.isNotBlank()) {
                            restoreJsonInput = clipText
                        } else {
                            onShowMessage("剪贴板暂无可用文本")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                AtelierTextField(
                    value = restoreJsonInput,
                    onValueChange = { restoreJsonInput = it },
                    placeholder = "在此粘贴备份 JSON 文本...",
                    singleLine = false,
                    minLines = 4,
                    maxLines = 7
                )
            }
        }
    }

    // 关于学途备忘录弹窗（AtelierDialog）
    if (showAboutDialog) {
        AtelierDialog(
            onDismissRequest = { showAboutDialog = false },
            eyebrow = "CHRONO-PAPER ATELIER",
            title = "学途备忘录 v2.5.0",
            actions = {
                AtelierPrimaryButton(
                    text = "关闭",
                    onClick = { showAboutDialog = false }
                )
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "专为大学生与自律学习者打造的 Material Design 3 校园 DDL 管理与沉浸专注工坊。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AtelierTag(text = "Material You")
                    AtelierTag(text = "6 套纸墨护眼")
                    AtelierTag(text = "本地优先")
                }
                Text(
                    text = "默认全量本地存储，支持 JSON 离线迁移与可选 Google 云同步；BYOK 大模型密钥仅保存在本机。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsAtelierHeroSummaryCard(
    activeThemeLabel: String,
    themeModeLabel: String,
    pendingCount: Int,
    completedCount: Int,
    isCloudConnected: Boolean,
    onOpenThemeStudio: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val ext = LocalExtendedColors.current
    Surface(
        shape = CampusShapeTokens.large,
        color = CampusDepth.editorialCardContainer(),
        border = CampusDepth.hairlineBorder(emphasis = true),
        shadowElevation = CampusDepth.cardShadowElevation(isRaised = true),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(CampusShapeTokens.large)
            .clickable(onClick = onOpenThemeStudio)
            .testTag("settings_hero_theme_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .atelierHorizonGlow(intensity = 0.78f)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "WORKSPACE & PALETTE",
                        style = ChronoTypography.eyebrowCode,
                        color = scheme.primary
                    )
                    Text(
                        text = activeThemeLabel,
                        style = EmphasizedTypography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Live 4-swatch indicator
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf(
                        scheme.primary,
                        scheme.secondary,
                        scheme.tertiary,
                        scheme.surfaceContainerHighest
                    ).forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(0.6.dp, scheme.outlineVariant, CircleShape)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChronoBadge(
                    text = themeModeLabel,
                    containerColor = scheme.primaryContainer.copy(alpha = 0.75f),
                    contentColor = scheme.onPrimaryContainer
                )
                ChronoBadge(
                    text = "待办 $pendingCount · 已完 $completedCount",
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurfaceVariant
                )
                ChronoBadge(
                    text = if (isCloudConnected) "云同步" else "本地",
                    containerColor = if (isCloudConnected) ext.successContainer else scheme.surfaceContainerHigh,
                    contentColor = if (isCloudConnected) ext.onSuccessContainer else scheme.onSurfaceVariant
                )
            }
        }
    }
}

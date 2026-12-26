package com.example.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.system.DDLNotificationHelper
import com.example.system.OemKeepAliveHelper
import com.example.system.SyncDialogImmersiveSystemBars
import com.example.system.atelierTopBarWindowInsets
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.ChronoBadge
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.theme.CampusMotion
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalReducedMotion

/**
 * Checks whether all 3 core reminder/keep-alive permissions are already granted:
 * 1. System notifications (POST_NOTIFICATIONS on Android 13+ / enabled channel state)
 * 2. Exact alarms (SCHEDULE_EXACT_ALARM on Android 12+, true on older versions)
 * 3. Battery optimization whitelist (ignoring battery optimizations)
 */
fun areAllCorePermissionsReady(context: Context): Boolean {
    return DDLNotificationHelper.hasNotificationPermission(context) &&
        OemKeepAliveHelper.canScheduleExactAlarms(context) &&
        OemKeepAliveHelper.isIgnoringBatteryOptimizations(context)
}

internal fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        OemKeepAliveHelper.openAppDetailsSettings(context)
    }
}

/**
 * 首次启动核心权限分步引导（亦支持从「设置 → 权限与小组件」手动重新打开）。
 * 非阻塞式体验：支持随时「稍后再说」跳过或未全部开启时直接进入应用。
 */
@Composable
fun CorePermissionGuideDialog(
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = LocalReducedMotion.current
    val extendedColors = LocalExtendedColors.current

    var notificationGranted by remember {
        mutableStateOf(DDLNotificationHelper.hasNotificationPermission(context))
    }
    var exactAlarmGranted by remember {
        mutableStateOf(OemKeepAliveHelper.canScheduleExactAlarms(context))
    }
    var batteryUnrestricted by remember {
        mutableStateOf(OemKeepAliveHelper.isIgnoringBatteryOptimizations(context))
    }
    var hasRequestedNotificationRuntime by rememberSaveable { mutableStateOf(false) }

    val refreshAllStates = remember(context) {
        {
            notificationGranted = DDLNotificationHelper.hasNotificationPermission(context)
            exactAlarmGranted = OemKeepAliveHelper.canScheduleExactAlarms(context)
            batteryUnrestricted = OemKeepAliveHelper.isIgnoringBatteryOptimizations(context)
        }
    }

    DisposableEffect(lifecycleOwner, refreshAllStates) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAllStates()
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
        notificationGranted = granted || DDLNotificationHelper.hasNotificationPermission(context)
        if (!notificationGranted) {
            hasRequestedNotificationRuntime = true
        }
    }

    val readyCount = (if (notificationGranted) 1 else 0) +
        (if (exactAlarmGranted) 1 else 0) +
        (if (batteryUnrestricted) 1 else 0)
    val allReady = readyCount == 3
    val animatedProgress by animateFloatAsState(
        targetValue = readyCount / 3f,
        animationSpec = tween(durationMillis = CampusMotion.duration(360, reducedMotion)),
        label = "permission_guide_progress"
    )

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        SyncDialogImmersiveSystemBars()
        BackHandler(onBack = onFinish)

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("core_permission_guide_dialog"),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .atelierHorizonGlow(intensity = 0.65f)
            ) {
                // 顶部栏：应用图标徽章 + 标题 + 稍后再说
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(atelierTopBarWindowInsets())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CampusShapeTokens.small)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = "核心权限引导",
                            style = EmphasizedTypography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("perm_guide_skip_btn")
                    ) {
                        Text(
                            text = "稍后再说",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 主体可滚动内容区
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // 顶部说明与进度卡片
                        Surface(
                            shape = CampusShapeTokens.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (allReady) {
                                    extendedColors.success.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (allReady) "全部核心权限已就绪" else "保障关键提醒不漏接",
                                        style = EmphasizedTypography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ChronoBadge(
                                        text = "已就绪 $readyCount / 3",
                                        containerColor = if (allReady) {
                                            extendedColors.successContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        contentColor = if (allReady) {
                                            extendedColors.onSuccessContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        showLiveDot = !allReady,
                                        dotColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("perm_guide_progress_badge")
                                    )
                                }

                                Text(
                                    text = if (allReady) {
                                        "通知、精确闹钟与省电白名单均已开启，学途备忘录将在锁屏与休眠状态下稳定守护每一项截止任务。"
                                    } else {
                                        "按需开启以下 3 项系统权限，可确保 DDL 准点唤醒、通知栏常驻待办与专注白噪音稳定运行。"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("perm_guide_segmented_progress"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(3) { index ->
                                        val isSegmentGranted = index < readyCount
                                        val segmentColor by animateColorAsState(
                                            targetValue = if (isSegmentGranted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                            animationSpec = tween(240),
                                            label = "perm_segment_$index"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(segmentColor)
                                        )
                                    }
                                }
                            }
                        }

                        // 卡片 1：通知权限
                        PermissionGuideStepCard(
                            stepNumber = "01",
                            icon = Icons.Outlined.NotificationsActive,
                            title = "通知权限",
                            subtitle = "用于发送 DDL 提醒、常驻待办看板与晚间盘点",
                            isGranted = notificationGranted,
                            actionTag = "perm_guide_notification_btn",
                            onRequestClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasRequestedNotificationRuntime) {
                                    hasRequestedNotificationRuntime = true
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(context)
                                }
                            }
                        )

                        // 卡片 2：精确闹钟
                        PermissionGuideStepCard(
                            stepNumber = "02",
                            icon = Icons.Outlined.AlarmOn,
                            title = "精确闹钟",
                            subtitle = "确保截止前按点强唤醒，不延迟漏接",
                            isGranted = exactAlarmGranted,
                            actionTag = "perm_guide_exact_alarm_btn",
                            onRequestClick = {
                                OemKeepAliveHelper.openExactAlarmSettings(context)
                            }
                        )

                        // 卡片 3：省电白名单
                        PermissionGuideStepCard(
                            stepNumber = "03",
                            icon = Icons.Outlined.BatteryChargingFull,
                            title = "省电白名单",
                            subtitle = "防止息屏清理后台，保障提醒与白噪音稳定运行",
                            isGranted = batteryUnrestricted,
                            actionTag = "perm_guide_battery_btn",
                            onRequestClick = {
                                OemKeepAliveHelper.openBatteryOptimizationSettings(context)
                            }
                        )

                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                // 底部固定操作区
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AtelierPrimaryButton(
                                text = if (allReady) "开始使用" else "完成，先体验应用",
                                onClick = onFinish,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("perm_guide_finish_btn")
                            )

                            if (!allReady) {
                                Text(
                                    text = "未开启的权限可随时在「设置 → 权限与小组件」中重新开启",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionGuideStepCard(
    stepNumber: String,
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    actionTag: String,
    onRequestClick: () -> Unit
) {
    val extendedColors = LocalExtendedColors.current
    val cardBorderColor = if (isGranted) {
        extendedColors.success.copy(alpha = 0.34f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val iconContainerColor = if (isGranted) {
        extendedColors.successContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val iconTint = if (isGranted) {
        extendedColors.success
    } else {
        MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = CampusShapeTokens.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, cardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CampusShapeTokens.medium)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stepNumber,
                        style = ChronoTypography.telemetryPill,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = EmphasizedTypography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isGranted) {
                Surface(
                    shape = CircleShape,
                    color = extendedColors.successContainer,
                    border = BorderStroke(1.dp, extendedColors.success.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("${actionTag}_granted")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "已开启",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = extendedColors.onSuccessContainer
                        )
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "已开启",
                            tint = extendedColors.onSuccessContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            } else {
                Button(
                    onClick = onRequestClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(actionTag)
                ) {
                    Text(
                        text = "去开启",
                        style = EmphasizedTypography.labelMedium
                    )
                }
            }
        }
    }
}

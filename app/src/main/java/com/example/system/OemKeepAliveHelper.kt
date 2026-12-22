package com.example.system

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class OemKeepAliveGuide(
    val brandName: String,
    val osName: String,
    val steps: List<String>
)

object OemKeepAliveHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun detectCurrentOemGuide(): OemKeepAliveGuide {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") -> OemKeepAliveGuide(
                brandName = "小米 / Redmi",
                osName = "澎湃 HyperOS / MIUI",
                steps = listOf(
                    "1. 进入【设置 -> 应用设置 -> 应用管理 -> 学途备忘录】开启【自启动】。",
                    "2. 将【省电策略】设为【无限制】，避免锁屏后后台定时器被清理。",
                    "3. 在最近任务多任务界面下拉锁定本应用卡片（显示小锁图标）。"
                )
            )
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> OemKeepAliveGuide(
                brandName = "华为 / 荣耀",
                osName = "HarmonyOS / MagicOS",
                steps = listOf(
                    "1. 进入【手机管家 -> 应用启动管理 -> 学途备忘录】。",
                    "2. 关闭【自动管理】，在弹窗中手动勾选【允许自启动】【允许关联启动】【允许后台活动】。",
                    "3. 在多任务视图中下拉卡片加锁固定。"
                )
            )
            manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus") -> OemKeepAliveGuide(
                brandName = "OPPO / 一加 / 真我",
                osName = "ColorOS",
                steps = listOf(
                    "1. 进入【设置 -> 应用 -> 应用管理 -> 学途备忘录 -> 耗电管理】。",
                    "2. 开启【允许完全后台行为】与【允许应用自启动】。",
                    "3. 开启通知栏常驻开关以确保提醒实时触达。"
                )
            )
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> OemKeepAliveGuide(
                brandName = "vivo / iQOO",
                osName = "OriginOS",
                steps = listOf(
                    "1. 进入【设置 -> 电池 -> 后台耗电管理 -> 学途备忘录】。",
                    "2. 选择【允许后台高耗电】，并在应用权限中开启【自启动】与【悬浮窗/锁屏显示】。",
                    "3. 将【学途 DDL 倒计时】桌面小组件添加至主屏幕增强系统保活权重。"
                )
            )
            manufacturer.contains("samsung") -> OemKeepAliveGuide(
                brandName = "三星 Samsung",
                osName = "One UI",
                steps = listOf(
                    "1. 进入【设置 -> 应用程序 -> 学途备忘录 -> 电池】。",
                    "2. 选择【不受限制（Unrestricted）】，防止深度休眠拦截定时广播。"
                )
            )
            else -> OemKeepAliveGuide(
                brandName = "通用 Android 设备 (${Build.MANUFACTURER})",
                osName = "Android ${Build.VERSION.RELEASE}",
                steps = listOf(
                    "1. 点击下方按钮将应用电池策略设置为【无限制 / 忽略电池优化】。",
                    "2. 授予【精确闹钟权限】与【通知权限】。",
                    "3. 开启【常驻通知栏看板】并将【学途桌面小组件】添加到手机桌面。"
                )
            )
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppDetailsSettings(context)
        }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        openAppDetailsSettings(context)
    }

    fun openOemAutoStartSettings(context: Context) {
        val candidateComponents = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        )
        for (component in candidateComponents) {
            try {
                val intent = Intent().apply {
                    this.component = component
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}

# 《学途备忘录》应用全貌与测试交接报告（APP_HANDOFF.md）

> **文档说明**：本文档完全基于当前代码仓库真实已实现代码编写，面向具备视觉识别与 ADB 操控能力的外部 QA Agent（Antigravity）在 MuMu 模拟器环境执行全链路实测与审核。严禁将第 2 节列出的“刻意设计”误判为功能缺陷；对于第 6 节列出的模拟器受限项与外部依赖项，请按指引降级验证。

---

## 1. 基础标识与运行环境

### 1.1 应用标识与构建参数
| 项目 | 实际配置值 | 依据文件 |
| :--- | :--- | :--- |
| **应用名称** | `学途备忘录` | `app/src/main/res/values/strings.xml` |
| **包名 (`applicationId`)** | `com.aistudio.campusddl.hvaxrb` | `app/build.gradle.kts` |
| **源码命名空间 (`namespace`)** | `com.example` | `app/build.gradle.kts` |
| **主启动 Activity** | `com.example.MainActivity`（ADB 完整组件名：`com.aistudio.campusddl.hvaxrb/com.example.MainActivity`） | `app/src/main/AndroidManifest.xml` |
| **版本号** | `versionCode = 2` / `versionName = "2.5.1"` | `app/build.gradle.kts` |
| **Android SDK 版本** | `minSdk = 24`（Android 7.0） / `targetSdk = 36`（Android 16） / `compileSdk = 36.1` | `app/build.gradle.kts` |
| **Activity 启动与窗口特性** | `launchMode="singleTop"`、`windowSoftInputMode="adjustResize"`、`enableOnBackInvokedCallback="true"`、`configChanges="orientation\|screenSize\|screenLayout\|smallestScreenSize"` | `app/src/main/AndroidManifest.xml` |

### 1.2 技术栈架构
- **纯原生 Android（Kotlin + Jetpack Compose + Material Design 3）**，**无 WebView、无混合容器、无 JS Bridge**。
- **状态管理**：`ViewModel` + `StateFlow` / `collectAsStateWithLifecycle`，配合自定义 `AtelierAppShell` 单 Activity 状态驱动导航（全部二级面板与弹窗均挂载 `BackHandler`）。
- **本地持久化**：
  - **Room SQLite**（`campus_ddl_room_v1.db`）：存储备忘录、分类标签、番茄专注会话记录。
  - **SharedPreferences**：存储外观/主题/偏好开关、智能递进提醒配置、AI 接口配置、教学周历锚点、常驻/守卫去重账本、循环任务当日完成账本、模板库与桌面小组件缓存。
  - **本地 JSON 导入导出**：通过 SAF（`CreateDocument` / `OpenDocument`）完成备份与恢复。
- **系统后台与媒体能力**：
  - `AlarmManager` + `MemoAlarmReceiver`（精确定时提醒、闹钟/强提醒与开机重排）
  - `WorkManager`（`DDLReminderGuardianWorker`，1 小时周期性自愈巡检 + 晨报/晚间盘点推送）
  - `PomodoroForegroundService`（`foregroundServiceType="specialUse"`，番茄计时保活与常驻进度通知）
  - `AmbientNoiseSynthesizer`（基于原生 `AudioTrack` 44.1kHz 立体声实时合成 4 种白噪音 + SAF `MediaPlayer` 本地音频导入）
  - `DDLAppWidgetProvider`（4×2 桌面小组件，`RemoteViews` 自适应主题与卡片透明度）
  - Coil Compose + 零权限 Android Photo Picker（`PickVisualMedia`）

### 1.3 外部依赖条件与系统权限
- **联网需求**：
  - **核心功能 100% 纯离线可用**（备忘增删改查、富文本/清单/图片、日历四视图、番茄专注与白噪音、全屏翻页时钟、离线任务拆解、通知提取、本地备份、12 套纸墨主题与自定义主色、小组件）。
  - **需联网的可选功能 1 — AI 能力（BYOK 模式）**：使用用户自带的 OpenAI-compatible 接口（`CustomAiClient` 通过原生 `HttpURLConnection` 直连）。配置入口：`设置 → AI 模型与 API`，内置 **DeepSeek / 通义千问 / 硅基流动 / Kimi / 自定义** 预设，填入 `Base URL + API Key + Model` 后启用（无内置硬编码密钥）。
  - **需联网的可选功能 2 — Firebase 云同步**：集成 Firebase Auth（Google Sign-In / Credential Manager）+ Cloud Firestore + App Check，但**默认不拦截启动**，需手动进入 `设置 → 云同步与数据` 登录（详见第 6 节关于 `default_web_client_id` 与 MuMu 缺少 GMS 的说明）。
- **Manifest 声明权限清单**：
  - **普通/安装期权限**：`INTERNET`、`ACCESS_NETWORK_STATE`、`VIBRATE`、`RECEIVE_BOOT_COMPLETED`、`com.android.alarm.permission.SET_ALARM`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`。
  - **运行时/特殊系统权限**：
    - `POST_NOTIFICATIONS`（Android 13+ 运行时授权，用于截止提醒、常驻面板、番茄专注前台通知）
    - `SCHEDULE_EXACT_ALARM`（Android 12+ 系统特殊授权页，用于准点闹钟/精确提醒）
    - `USE_FULL_SCREEN_INTENT`（Android 14+ 特殊授权，用于强提醒/闹钟亮屏）
    - 忽略电池优化检测（`OemKeepAliveHelper.isIgnoringBatteryOptimizations`，引导跳转系统电源设置）
  - **明确未申请的敏感权限**：不申请 `READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`（图片走系统 Photo Picker，音频走 SAF），不申请 `SYSTEM_ALERT_WINDOW`（应用内横幅为 Activity 内部 Compose 浮层）。

---

## 2. 产品定位与刻意设计（防误判区）

### 2.1 产品定位与视觉交互风格
**一句话定位**：面向高校学生与深度学习者的「离线优先、时间与截止日期（DDL）管理 + 番茄深度专注 + 可选 AI 协同」学习工作台。

**视觉与交互风格（`Chrono-Paper Atelier` 纸墨工坊美学）**：
- 温润纸张基底（非纯白 `#FFFFFF` / 非死黑 `#000000`）、顶部低饱和径向光晕（`atelierHorizonGlow`）、1dp 极细纸墨描边（`outlineVariant`）与克制层次投影，拒绝花哨渐变与高饱和拟物。
- 内置 **6 套纸墨预设色卡**（素笺琥珀、琉璃霁蓝、青瓷松烟、暮山绛紫、烟雨青岚、极简墨韵）× 浅色/深色（即 12 套纸墨主题）+ **动态取色（Material You）** + **自定义主色（单种子色自动推导深浅高对比 `ColorScheme`）**。
- 数值与倒计时使用等宽字体（`JetBrains Mono` / `Space Grotesk` + `tnum`），避免数字跳动导致布局抖动。

### 2.2 容易被误判为 Bug 的刻意设计清单（QA 必读）
| 序号 | 现象描述 | 真实设计意图（非 Bug） | 对应源码 |
| :--- | :--- | :--- | :--- |
| **1** | **启动即进入首页，没有登录/注册页** | 刻意采用**本地离线优先、免登录直进**；Google 云同步仅作为 `设置 → 云同步与数据` 内的可选入口。 | `MainActivity.kt`、`SettingsSubPages.kt` |
| **2** | **首次冷启动自动弹出「开启核心提醒权限」对话框；跳过后不再反复弹** | 仅当 `has_completed_permission_guide == false` 且 3 项核心权限未全绿时自动弹出 1 次；点击「稍后再说」或完成后写入持久化标记，后续可在 `设置 → 权限与小组件` 手动重开。 | `CorePermissionGuideDialog.kt` |
| **3** | **番茄专注运行中，顶部操作栏与底部导航栏自动消失** | `isFocusImmersiveChromeHidden` 刻意在 `POMODORO` 页且计时器 `isRunning == true` 时隐藏顶栏与底栏以减少分心；**暂停或停止**后立即恢复。 | `AtelierAppShell.kt`、`MainActivity.kt` |
| **4** | **开启「沉浸式全屏」或进入「翻页时钟」后状态栏/导航栏消失** | 通过 `WindowInsetsControllerCompat` 刻意隐藏系统栏（边缘滑动可临时呼出，弹窗与输入法收起后通过 `SyncDialogImmersiveSystemBars` / `SyncImmersiveOnImeHide` 自动恢复全屏）。 | `SystemBarsHelper.kt`、`ImmersiveFocusClockOverlay.kt` |
| **5** | **翻页时钟进入 3.2 秒后按钮全部自动隐去** | `HUD_AUTO_HIDE_DELAY_MS = 3200L` 刻意设计，防止屏幕元素遮挡翻页表盘；**轻触屏幕任意位置**即可唤出顶部/底部控制栏。 | `ImmersiveFocusClockOverlay.kt` |
| **6** | **勾选待办完成时弹出二次确认弹窗（而非直接划掉）** | 默认 `confirm_before_complete = true` 防止误触；在 `设置 → 首页与待办` 关闭「完成任务前二次确认」后，即可切换为直接完成 + 底部「撤销」Snackbar。 | `MainActivity.kt`、`SettingsSubPages.kt` |
| **7** | **完成「每天/每周/工作日」等循环任务后，该任务仍在待办列表中且时间变晚了** | 刻意滚动周期：完成循环任务不会永久归档，而是将当日打卡记入 `TodayRecurringCompletionLedger`（今日专注进度计为已完成），并自动把起止时间顺延至下一周期。 | `MemoViewModel.kt`、`TodayRecurringCompletionLedger.kt` |
| **8** | **免打扰时段内，显式「闹钟」提醒依然会响** | `ReminderSchedulePolicy` 刻意规定：免打扰仅静默普通通知并推迟晨报/晚间盘点，**绝不拦截显式 `ALARM` 闹钟与智能递进的闹钟阶段**，防止错过关键考试/提交截止时间。 | `ReminderSchedulePolicy.kt` |
| **9** | **重启应用后，AI 助手对话记录清空** | 双模式 AI 助手消息**刻意仅驻留内存（不建 Room 表）**，避免隐私滞留与数据库迁移风险；重启进程自动归零。 | `AiAssistantViewModel.kt`、`AiAssistantModels.kt` |
| **10** | **AI 助手提出新增/修改任务后，首页没有立刻生效** | 安全确认协议：AI 严禁静默改库，所有建议动作渲染为**可勾选预览卡片**，需用户点击「执行所选」才真实写入 Room；且协议禁止 AI 删除数据或修改系统设置。 | `AiAssistantActionCards.kt`、`AiActionExecutor.kt` |
| **11** | **未配置 API Key 时，「AI 助手」显示引导态、「阶段任务拆解」仍可正常生成步骤** | AI 助手在未配置 Key 时刻意隐藏底部输入框并展示配置/离线引导；阶段任务拆解支持「离线规则引擎（智能识别/章节/考试/编程/论文/计划）」与「AI 增强」无缝降级。 | `AiAssistantBottomSheet.kt`、`ToolboxSheets.kt` |
| **12** | **开启「自定义主色」会自动关闭「动态取色」，反之亦然** | 两者刻意互斥，但切回动态取色时**保留**上次保存的 `custom_seed_color`，再次点选「自定义」色卡无需重新调色。 | `LocalMemoStore.kt`、`SettingsSubPages.kt` |
| **13** | **日历月视图支持近 200 年跨度滑动，页签切换无夸张左右弹跳** | 月历使用 2400 页 `HorizontalPager`（锚点第 1200 页）；底部 Dock 切换采用平滑透明度/色彩过渡而非回弹抖动。 | `CalendarScreen.kt`、`AtelierAppShell.kt` |

---

## 3. 全局路由与页面地图

### 3.1 页面层级总览树
```text
MainActivity (单 Activity 容器 + AtelierAppShell 自适应壳层)
├── [一级 Tab 1] 清单 (HOME / 备忘清单)
│   ├── 顶部栏内嵌搜索框 (展开式搜索)
│   ├── 首页雷达卡 (紧迫截止倒计时，可配置显隐)
│   ├── 阶段计划折叠卡 (点击标题栏折叠/展开，可配置默认收起)
│   ├── 今日聚焦进度卡 (可配置显隐)
│   ├── 逾期抢救横幅 (可配置显隐)
│   └── 备忘清单流 (分类筛选 / 状态筛选 / 排序 / 批量模式 / 左右滑手势)
├── [一级 Tab 2] 日历 (CALENDAR / 教学周历)
│   └── 4 种视图模式切换：月视图(MONTH) / 热力图(HEATMAP) / 周日程(WEEK) / 日时间轴(DAY)
├── [一级 Tab 3] 专注 (POMODORO / 深度专注)
│   ├── 专注/正计时/休息环形表盘 + 绑定待办 + 白噪音混音台 + 严格模式
│   ├── [全屏覆盖层] 3D 翻页沉浸时钟 (ImmersiveFocusClockOverlay)
│   └── [全屏二级页] 专注复盘统计 (FocusAnalyticsScreen) → 战报分享弹窗 (FocusBriefingShareModal)
├── [一级 Tab 4] 工坊 (ASSISTANT / 效率工坊)
│   ├── 双模式 AI 助手入口 (行动 / 对话)
│   ├── 群通知智能解析 Sheet (CampusNoticeParserSheet)
│   ├── 阶段任务拆解 Sheet (StageBreakdownSheet)
│   ├── 高频模板速建 Sheet (StudyTemplateSheet)
│   ├── 专注复盘统计入口
│   └── 后台防杀与保活诊断卡 (OEM 自启 / 电池优化 / 权限自检)
├── [全局悬浮/弹窗/底部抽屉]
│   ├── 富文本备忘编辑器 Sheet (RichTextMemoEditorSheet)
│   │   ├── 日期与时间选择器 Sheet (AtelierDateTimePickers)
│   │   ├── 全屏图片查看器 (FullscreenImageViewerDialog)
│   │   └── 提醒方式/重复周期/分类管理子面板 (EditorAtelierPanels)
│   ├── 双模式 AI 助手 Sheet (AiAssistantBottomSheet) → AI 模型与 API 配置 Sheet (CustomAiConfigSheet)
│   ├── 教学周历校准弹窗 (AcademicWeekCalibrationDialog)
│   ├── 快捷主题切换 Sheet (PalettePickerBottomSheet) → 自定义主色工坊 Sheet (CustomSeedColorBottomSheet)
│   ├── 首次核心权限引导弹窗 (CorePermissionGuideDialog)
│   ├── 完成确认 / 删除确认 / 延期时间选择 / 番茄复盘 / 严格模式分心弹窗
│   └── 设置总览 Sheet (SettingsMenuSheet) — 6 个二级设置页
│       ├── 1. 首页与待办 (HOME_AND_MEMO)
│       ├── 2. 提醒与通知 (REMINDERS) → 智能递进提醒配置 Sheet (SmartDdlReminderSheet)
│       ├── 3. 外观与主题 (APPEARANCE) → 自定义主色工坊 Sheet (CustomSeedColorBottomSheet)
│       ├── 4. AI 模型与 API (触发 CustomAiConfigSheet)
│       ├── 5. 云同步与数据 (CLOUD_AND_DATA) → Google 登录 / 本地 JSON 导入导出
│       └── 6. 权限与小组件 (SYSTEM_AND_WIDGET) → 权限引导 / 小组件外观与快捷开关 / 厂商保活
└── [系统外部入口]
    ├── 桌面小组件 (4×2 近期截止清单 + 快捷新建 + 刷新)
    └── 常驻通知栏 (近期截止常驻卡 + 番茄专注进度通知 + 到点/强提醒通知)
```

### 3.2 页面与弹窗完整映射表
| 页面 / 弹窗名称 | 类型 | 进入路径 / 触发手势 | 返回 / 退出方式 | 对应的核心源码文件路径 |
| :--- | :--- | :--- | :--- | :--- |
| **清单页（首页）** | 一级 Tab | 启动默认页；或点击底栏/侧栏 `清单`（`nav_tab_home`） | 切换其他 Tab 或系统返回退出 | `app/src/main/java/com/example/ui/home/HomeScreen.kt`<br>`app/src/main/java/com/example/ui/home/HomeHeroComponents.kt`<br>`app/src/main/java/com/example/ui/home/HomeEnhancementCards.kt` |
| **日历视图页** | 一级 Tab | 点击底栏/侧栏 `日历`（`nav_tab_calendar`） | 切换其他 Tab | `app/src/main/java/com/example/ui/calendar/CalendarScreen.kt`<br>`app/src/main/java/com/example/ui/calendar/CalendarAtelierViews.kt` |
| **深度专注页** | 一级 Tab | 点击底栏/侧栏 `专注`（`nav_tab_pomodoro`）；或左滑备忘卡点「专注」；或点击番茄常驻通知 | 切换其他 Tab（运行中需先暂停/停止恢复导航栏） | `app/src/main/java/com/example/ui/pomodoro/PomodoroScreen.kt`<br>`app/src/main/java/com/example/ui/pomodoro/PomodoroComponents.kt`<br>`app/src/main/java/com/example/ui/pomodoro/PomodoroViewModel.kt` |
| **效率工坊页** | 一级 Tab | 点击底栏/侧栏 `工坊`（`nav_tab_assistant`） | 切换其他 Tab | `app/src/main/java/com/example/ui/assistant/KeepAliveAndAiScreen.kt` |
| **富文本备忘编辑器** | 全屏化 BottomSheet | 点底栏中央 `+`（`fab_add_memo`）；点首页/日历备忘卡片；点小组件「+」；点日历日期新建 | 顶部取消/保存、下滑关闭、系统返回键 | `app/src/main/java/com/example/ui/editor/RichTextMemoEditorSheet.kt`<br>`app/src/main/java/com/example/ui/editor/EditorAtelierPanels.kt`<br>`app/src/main/java/com/example/ui/editor/MemoRichTextVisualTransformation.kt` |
| **全屏图片预览器** | 全屏 Dialog | 在备忘编辑器中点击已附加的缩略图 | 点击右上角关闭按钮或系统返回键 | `app/src/main/java/com/example/ui/components/FullscreenImageViewerDialog.kt` |
| **双模式 AI 助手** | 底部抽屉 BottomSheet | **长按**底栏/侧栏 `+` 按钮（直进「行动」模式）；或点击顶栏 AI 入口 / 工坊页「行动 / 对话」卡片 | 顶部关闭按钮、下滑关闭、系统返回键 | `app/src/main/java/com/example/ui/assistant/AiAssistantBottomSheet.kt`<br>`app/src/main/java/com/example/ui/assistant/AiAssistantActionCards.kt`<br>`app/src/main/java/com/example/ui/assistant/AiAssistantViewModel.kt` |
| **3D 翻页沉浸时钟** | 全屏覆盖层 Overlay | 专注页点击「全屏翻页时钟」按钮 | 轻触屏幕唤出 HUD 后点右上角退出全屏图标，或按系统返回键（自动恢复竖屏与系统栏） | `app/src/main/java/com/example/ui/pomodoro/ImmersiveFocusClockOverlay.kt` |
| **专注复盘统计页** | 全屏二级页 | 专注页或工坊页点击「复盘统计」 | 顶部返回按钮或系统返回键 | `app/src/main/java/com/example/ui/pomodoro/FocusAnalyticsScreen.kt`<br>`app/src/main/java/com/example/ui/pomodoro/FocusAnalyticsCharts.kt` |
| **专注战报分享弹窗** | Modal Dialog | 专注复盘统计页点击分享战报按钮 | 点击关闭或外部遮罩或系统返回键 | `app/src/main/java/com/example/ui/pomodoro/FocusBriefingShareModal.kt` |
| **群通知提取 / 阶段拆解 / 模板库** | 底部抽屉 BottomSheet | 工坊页点击对应工具卡片（群通知提取、阶段任务拆解、高频模板速建） | 顶部关闭、下滑关闭、系统返回键 | `app/src/main/java/com/example/ui/assistant/ToolboxSheets.kt` |
| **设置总览与 6 个二级设置页** | 底部抽屉 BottomSheet | 点击顶栏右上角齿轮图标（`btn_open_settings`） | 二级页点左上角返回回总览；总览点关闭/下滑/系统返回退出 | `app/src/main/java/com/example/ui/settings/SettingsSheet.kt`<br>`app/src/main/java/com/example/ui/settings/SettingsSubPages.kt`<br>`app/src/main/java/com/example/ui/settings/SettingsComponents.kt` |
| **主题与纸墨快捷选择器** | 底部抽屉 BottomSheet | 点击顶栏调色板图标（`btn_open_palette`） | 选色实时生效，点击关闭/下滑/系统返回退出 | `app/src/main/java/com/example/ui/theme/PalettePickerSheet.kt` |
| **自定义主色工坊** | 底部抽屉 BottomSheet | 在外观设置页或主题快捷面板点选「自定义」色卡（已选中时**再次点击或长按**可重开调色） | 点击「应用该主色」生效并关闭，或取消/下滑退出 | `app/src/main/java/com/example/ui/theme/CustomSeedColorSheet.kt`<br>`app/src/main/java/com/example/ui/theme/CustomSeedColorEngine.kt` |
| **AI 模型与 API 配置** | 底部抽屉 BottomSheet | `设置 → AI 模型与 API`；或 AI 助手未配置态点「去配置」；或阶段拆解内点 AI 配置 | 点击「保存配置」或关闭/下滑退出 | `app/src/main/java/com/example/ui/settings/CustomAiConfigSheet.kt` |
| **智能递进提醒配置** | 底部抽屉 BottomSheet | `设置 → 提醒与通知 → 智能递进提醒` | 点击保存或关闭/下滑退出 | `app/src/main/java/com/example/ui/settings/SmartDdlReminderSheet.kt` |
| **教学周历校准弹窗** | Dialog | 点击首页/日历顶栏的「第 X 周」教学周印章；或 `设置 → 首页与待办` 内入口 | 点击确定保存或取消关闭 | `app/src/main/java/com/example/MainTabContainers.kt`<br>`app/src/main/java/com/example/system/CampusAcademicHelper.kt` |
| **核心提醒权限引导弹窗** | Dialog | 首次启动自动弹出（权限未齐时）；或 `设置 → 权限与小组件` 手动打开 | 点击「稍后再说」/「完成」/系统返回 | `app/src/main/java/com/example/ui/settings/CorePermissionGuideDialog.kt` |
| **专注结束复盘 / 严格模式分心弹窗** | Dialog | 番茄倒计时自然结束触发复盘；严格模式开启且专注期间切出后台返回后触发分心弹窗 | 点击对应动作按钮确认关闭 | `app/src/main/java/com/example/ui/pomodoro/PomodoroDialogs.kt` |
| **桌面小组件（4×2）** | 系统 AppWidget | 系统桌面长按 → 添加小组件 → `学途备忘录` | 桌面移除小组件 | `app/src/main/java/com/example/widget/DDLAppWidgetProvider.kt`<br>`app/src/main/java/com/example/widget/WidgetThemeRenderer.kt` |
| **常驻提醒 & 番茄前台通知** | 系统通知栏 | 存在未完成截止事项且开启常驻开关 / 启动番茄计时 | 关闭对应开关 / 停止番茄计时 | `app/src/main/java/com/example/system/NotificationAndAlarmManager.kt`<br>`app/src/main/java/com/example/system/PomodoroForegroundService.kt` |

---

## 4. 核心功能与主链路清单（按优先级分级）

### 4.1 P0 核心必测闭环（阻断级）
1. **备忘录完整生命周期（CRUD + 持久化）**
   - **路径**：点中央 `+` → 输入标题、富文本正文（测试加粗/高亮/待办勾选框）、选择分类（或新建自定义分类）、设定截止日期与时间、提醒方式（通知/闹钟/应用内浮窗）、重复周期、是否显示在首页雷达 → 保存。
   - **预期**：立即出现在清单列表与对应日历日期；若开启雷达且含截止时间则更新顶部雷达倒计时；**强杀进程（`adb shell am force-stop com.aistudio.campusddl.hvaxrb`）重启后数据完整保留**。
2. **任务完成、二次确认、延期与删除**
   - **路径**：在清单卡点击勾选框或**右滑卡片**触发完成；测试默认开启 `confirm_before_complete` 时的二次确认弹窗；进入 `设置 → 首页与待办` 关闭二次确认后再测直接完成 + 底部「撤销」；左滑卡片点击「删除」确认删除。
   - **预期**：状态切换、撤销、删除均实时更新计数与 Room 数据库，重启后状态一致。
3. **日历四视图联动**
   - **路径**：切至 `日历` Tab → 依次切换 `月视图 / 热力图 / 周日程 / 日时间轴` → 左右滑动翻月 → 点选有任务的日期查看下方当日任务 → 点击日期快捷新建并校验日期预填准确。
   - **预期**：各视图事件圆点/热力色阶/时间轴块与清单数据完全一致，点击「今」按钮回到当天。
4. **番茄深度专注 + 前台保活 + 翻页时钟**
   - **路径**：切至 `专注` Tab（或从备忘卡片左滑点「专注」绑定任务）→ 开启倒计时/正计时 → 验证顶栏与底栏平滑隐藏、通知栏出现前台计时进度 → 点入「全屏翻页时钟」→ 切换横屏/纸笺墨韵表面/白噪音 → 返回暂停并结束 → 查看「专注复盘统计」记录增加。
   - **预期**：锁屏/切后台期间计时不漂移（基于时间戳差值而非单纯递增计数），统计记录落盘 Room，杀进程重启后今日/累计专注时长保留。

### 4.2 P1 重要功能链路（核心体验级）
1. **主题工坊与自定义主色（第 6 轮核心）**
   - **路径**：打开 `设置 → 外观与主题`（或顶栏调色板）→ 切换浅色/深色/跟随系统、切换 6 套纸墨色卡 → 点击「自定义」色卡进入自定义主色工坊 → 滑动色相/饱和度/明度条或输入 6 位 Hex（如 `#4A6FA5`）→ 实时观察顶部预览卡 → 点击应用 → 杀进程重启验证配色未丢失。
   - **预期**：应用自定义主色后自动关闭动态取色；全局 4 个 Tab、底部 Dock、弹窗、按钮全部跟随新配色且文字对比度清晰可读。
2. **实用细节自定义设置（第 7 轮核心）**
   - **路径**：
     - `设置 → 首页与待办`：修改「新建默认截止时间」「新建默认分类」「首页雷达显隐」「默认折叠阶段计划」「默认状态筛选（全部/未完成）」「完成前二次确认」并回到首页与新建编辑器逐项核验。
     - `设置 → 提醒与通知`：修改晨报/晚间盘点时间、开启「免打扰时段」并设置跨午夜时段（如 `23:00–07:00`）、进入「智能递进提醒」调整提前阶梯。
     - `设置 → 权限与小组件`：切换桌面小组件外观（高不透明纸卡 `SOLID` vs 微透融合 `TRANSLUCENT`），验证小组件立即刷新。
   - **预期**：全部偏好写入 `campus_ddl_theme_prefs.xml`，杀进程重启后仍生效。
3. **效率工坊离线三件套**
   - **群通知智能提取**：粘贴包含时间/地点/课程信息的群通知文本 → 自动解析标题、日期、地点、分类 → 一键生成备忘。
   - **阶段任务拆解**：选择离线模式（如「考试复习 / 论文报告 / 章节切分」）+ 设定目标截止日 → 自动倒推生成多阶段子任务 → 勾选导入后在首页「阶段计划」折叠卡成组展示。
   - **高频模板速建**：选择预设或自定义模板快速创建备忘。
4. **本地 JSON 备份与恢复**
   - **路径**：`设置 → 云同步与数据` → 导出 JSON 备份文件 → 删除/修改部分本地备忘或主题设置 → 重新导入该 JSON 文件。
   - **预期**：备忘、分类、偏好（含自定义主色与第 7 轮新增设置项）完整恢复；导入缺字段的旧版 JSON 不崩溃。
5. **批量管理与搜索排序**
   - **路径**：首页展开顶栏搜索框输入关键词过滤；进入批量模式多选备忘，批量完成/删除/改分类；切换排序规则（智能综合 / 截止时间 / 创建时间 / 优先级）。

### 4.3 P2 进阶与依赖外部配置功能
1. **双模式 AI 助手（需配置 BYOK API Key）**
   - **路径**：长按 `+` 或通过工坊进入 → 测试未配置态的引导提示 → 点击「去配置」填入有效 API Key 并点「测试连接」→ 返回 AI 助手切换 **`行动`** 与 **`对话`** 双模式 → 在「行动」模式输入自然语言（如「明天下午3点交高数作业，拆成2步」）→ 勾选/取消动作卡片子项 → 点击「执行所选」验证真实落库（支持 7 种受控动作：`CreateMemo`、`CreateStagePlan`、`UpdateMemoTime`、`UpdateMemoMeta`、`AppendNote`、`CompleteMemo`、`StartFocus`）。
2. **内置白噪音合成与本地音频导入**
   - **路径**：专注页打开声音面板 → 切换 4 种内置实时合成声景（**暖调深雨 / 暖炉微火 / 深夜微风 / 静谧自习**）+ 调节音量滑块 → 通过 SAF 导入本地音频文件播放。
3. **可选 Google 云同步**
   - 详见第 6 节模拟器与配置局限说明。

### 4.4 隐藏手势与进阶交互清单（QA 必测）
| 手势 / 触发方式 | 触发位置 | 预期响应行为 |
| :--- | :--- | :--- |
| **长按底部/侧栏 `+` 按钮** | `AtelierFloatingDockBar` / `AtelierNavigationRail` | 直接呼出双模式 AI 助手并定位在「行动」模式（短按为普通新建备忘） |
| **向右滑动备忘卡片** | 首页 `SwipeableMemoItemCard` | 超过阈值触发震动反馈，松手完成任务（已完成卡片右滑为恢复待办）；批量模式下禁用滑动 |
| **向左滑动备忘卡片** | 首页 `SwipeableMemoItemCard` | 展开右侧快捷胶囊按钮：**「专注」**（带入番茄计时）与 **「删除」**（弹出删除确认） |
| **点击已展开左滑卡片本身** | 首页已左滑状态的卡片 | 自动回弹收起，不会误触打开编辑器 |
| **点击顶部「第 X 周」印章** | 首页/日历顶栏左侧 | 打开「教学周历校准」弹窗 |
| **点击「阶段计划」卡片标题栏** | 首页阶段计划区 | 折叠/展开整个阶段任务组 |
| **长按或再次点击「自定义」色卡** | 外观设置 / 快捷主题面板 | 重新呼出「自定义主色工坊」编辑当前种子色 |
| **拖拽/点选 HSL 颜色滑块** | `CustomSeedColorBottomSheet` | 实时平滑更新色相/饱和度/明度及顶部预览卡 |
| **全屏翻页时钟轻触屏幕** | `ImmersiveFocusClockOverlay` | 显隐顶部/底部控制 HUD（3.2 秒无操作自动隐去） |
| **全屏图片双击 / 双指缩放 / 拖拽** | `FullscreenImageViewerDialog` | 放大/缩小与平移查看备忘附图 |
| **点击专注柱状图柱体** | `FocusAnalyticsCharts` | 高亮并显示该日详细专注分钟数气泡 |

---

## 5. 关键交互与边界场景（重点施压区）

1. **空状态与首启状态**
   - 清除应用数据冷启动：验证「核心提醒权限引导弹窗」展示逻辑、空清单插画（`MinimalistLineArtEmptyState`）、日历无日程空态、专注统计 0 记录空态、搜索无结果空态无崩溃/无重叠。
2. **超长文本与特殊字符压力**
   - 标题输入 100+ 字符（含 Emoji、换行、Markdown 符号 `**` / `- [ ]`）、正文输入 2000+ 字符、分类名输入超长文本：检查首页卡片截断（`TextOverflow.Ellipsis`）、日历格子不撑爆、顶部雷达卡不挤压按钮、JSON 备份转义正常。
3. **软键盘弹出与沉浸式冲突（高危回归区）**
   - 开启「沉浸式全屏」后，依次在 **首页搜索框、富文本编辑器、AI 助手底部输入框、自定义主色 Hex 输入框、AI 配置 API Key 输入框** 唤起软键盘并收起：验证底部发送/保存按钮紧贴键盘上方不被遮挡，收起键盘后状态栏自动重新隐藏（不出现顶部黑条/漏出状态栏）。
4. **高频连续点击与防重入**
   - 快速连点底部 4 个 Tab、连点 `+` FAB、连点番茄「开始/暂停」、连点 AI 助手发送按钮：验证无重复弹窗叠加、无并发重复写入同一条备忘。
5. **断网 / 弱网 / 无效 API Key**
   - 飞行模式下使用全部本地功能应零报错；在 AI 助手发送消息或 AI 配置点「测试连接」应展示清晰中文错误提示并允许停止/重试，绝不闪退或永久转圈。
6. **权限拒绝与降级**
   - 拒绝 `POST_NOTIFICATIONS`、不授予 `SCHEDULE_EXACT_ALARM`：新建带提醒备忘时应用不崩溃（`MemoAlarmScheduler` 会捕获 `SecurityException` 并降级为非精确闹钟），权限自检页准确标红缺失项并可跳转系统设置。
7. **主题与自适应布局切换**
   - 在浅色/深色、6 套纸墨色卡、自定义极浅色（如 `#F5F5DC`）与极深色（如 `#121212`）种子色之间快速切换：验证 `CustomSeedColorEngine` 强制对比度钳制生效，无白字白底或黑字黑底。
   - 横竖屏切换（或平板宽屏分屏）：验证底栏自动切换为左侧 `AtelierNavigationRail`，翻页时钟横屏退出后正确恢复竖屏。
8. **跨午夜时间与免打扰边界**
   - 设置免打扰为 `23:00–07:00`，测试跨午夜时段判定；修改系统时间至午夜前后验证循环任务当日完成状态重置与截止倒计时文本更新。
9. **前后台切换与锁屏行为**
   - 番茄专注开启「严格模式」后按 Home 键切出后台再返回：验证触发 `StrictModeDistractionDialog` 分心提醒弹窗；普通模式切后台 1 分钟再返回，验证倒计时按真实经过秒数精确扣除。

---

## 6. 已知局限、未完成项与 MuMu 模拟器适配说明

### 6.1 当前代码真实局限（如实告知，勿当未声明缺陷）
1. **Google 云同步配置占位**：`app/src/main/res/values/strings.xml` 中 `default_web_client_id` 当前为空字符串 `""`，且 `app/google-services.json` 依赖外部 Firebase 项目 OAuth 配置；点击 Google 登录若未配置有效 Web Client ID 或设备无 GMS，会触发登录失败提示（本地离线模式不受影响）。
2. **AI 助手依赖外部 Key（BYOK）**：应用内未预置任何免费公共 API Key，未配置时 AI 对话与云端提取无法直接请求远端模型（需测试员在 `设置 → AI 模型与 API` 填入测试 Key，或重点测试未配置态引导与离线拆解/通知解析）。
3. **应用内浮窗横幅仅限前台生效**：`IN_APP_POPUP` 提醒模式基于 Activity 内部 Compose 浮层（不申请系统 `SYSTEM_ALERT_WINDOW` 悬浮窗权限），应用退到后台时自动由系统通知兜底。

### 6.2 MuMu 模拟器专属适配注意点
| 硬件 / 系统能力 | MuMu 模拟器常见表现 | QA 验证策略 |
| :--- | :--- | :--- |
| **触觉反馈 / 震动 (`VIBRATE`)** | 模拟器无物理线性马达，右滑完成、翻页秒针震动、长按反馈无物理手感 | 通过视觉高亮动画与 Logcat 无异常判定通过，不以“无震动”提 Bug |
| **GMS / Google Sign-In** | 国内版 MuMu 默认未装 Google 服务或无法连通 Google | 跳过 Google 云登录实测，仅验证点击登录按钮有优雅错误提示且不崩溃 |
| **OEM 厂商保活跳转** | MuMu 设备 `Build.MANUFACTURER` 多为通用/Netease/Xiaomi 模拟值，部分厂商专属自启 Activity 不存在 | `OemKeepAliveHelper` 已内置降级逻辑，跳转失败自动兜底至系统「应用详情页」，验证跳转不闪退即可 |
| **桌面小组件（AppWidget）** | 部分模拟器第三方桌面不支持主动 Pin 弹窗（`requestPinAppWidget`）或刷新偏慢 | 通过系统桌面长按手动添加 4×2 小组件，修改小组件样式（纸卡/微透）或增删待办后观察是否同步刷新 |
| **Material You 动态取色** | Android 12+ 以下镜像不支持动态取色；部分模拟器壁纸取色色板变化不明显 | 若 MuMu 为 Android 12+ 镜像可测开关切换与自定义主色互斥；若为 Android 11 及以下验证优雅回退至纸墨主题 |
| **实时音频合成 (`AudioTrack`)** | 模拟器虚拟声卡偶发轻微缓冲延迟或宿主静音 | 确认开启白噪音后界面播放态切换正常、无 `AudioTrack` 崩溃日志（`AmbientNoiseSynth`），有条件可听宿主音频输出 |
| **精准闹钟与熄屏唤醒** | 模拟器通常无真实物理锁屏唤醒流程，Doze 模式表现与真机不同 | 可通过将待办截止时间设为当前时间 +2 分钟并授予 `POST_NOTIFICATIONS` + `SCHEDULE_EXACT_ALARM` 验证准点通知触发 |

---

## 7. 调试与排障线索

### 7.1 核心 Logcat 过滤 Tag 与关键字
推荐 ADB 抓取命令：
```bash
adb logcat -s DDLGuardianWorker MemoAlarmScheduler MemoAlarmReceiver DDLNotification PomodoroFGS AmbientNoiseSynth PomodoroAudioCtrl MemoViewModel Auth FirestoreError AppCheckInit AndroidRuntime
```

| Logcat Tag | 所属模块 | 关键排障线索 |
| :--- | :--- | :--- |
| `MemoViewModel` | 首页与数据中枢 | 备忘增删改查、循环任务滚期、本地/云端同步状态异常 |
| `MemoAlarmScheduler` / `MemoAlarmReceiver` | 精确闹钟调度与接收 | 精确闹钟权限降级（`SecurityException`）、开机重排、到点触发与免打扰判定 |
| `DDLGuardianWorker` | WorkManager 后台巡检 | 1 小时周期巡检、晨报/晚间盘点触发窗口与去重日志 |
| `DDLNotification` | 通知栏构建与常驻更新 | 通知渠道创建、权限缺失跳过、常驻通知刷新 |
| `PomodoroFGS` | 番茄前台服务 | 前台服务启停、通知更新、Android 14+ `specialUse` 启动异常 |
| `AmbientNoiseSynth` / `PomodoroAudioCtrl` | 白噪音合成与本地音频 | 44.1kHz `AudioTrack` 初始化、本地 SAF `MediaPlayer` 播放/释放日志 |
| `Auth` / `FirestoreError` / `AppCheckInit` | 可选 Firebase 云同步 | Google Credential Manager 登录异常、Firestore 权限错误、App Check 初始化 |

### 7.2 通知渠道 ID（便于排查通知拦截）
- `campus_ddl_ongoing_channel`（常驻通知 ID：`1001`）
- `campus_ddl_alarm_channel`（强提醒/闹钟）
- `campus_ddl_heads_up_v4`（顶部悬浮普通提醒）
- `campus_ddl_pomodoro_ongoing_v1`（番茄专注进行中）
- `campus_ddl_pomodoro_complete_v1`（番茄专注完成）

### 7.3 本地存储路径与核心键值（ADB `run-as` 可直接检查）
> 根目录：`/data/data/com.aistudio.campusddl.hvaxrb/`

1. **Room SQLite 数据库**：
   - `databases/campus_ddl_room_v1.db`（主数据表：备忘录、分类标签、专注会话）
2. **SharedPreferences 文件清单**（`shared_prefs/`）：
   - `campus_ddl_theme_prefs.xml`（**核心全局偏好**）：
     - 外观：`pref_theme_mode`、`selected_palette`、`custom_seed_color`、`pref_use_dynamic_color`、`pref_immersive_fullscreen`、`pref_compact_card_mode`、`widget_bg_style`
     - 首页与新建默认值：`show_home_radar_card`、`pref_show_countdown_banner`、`pref_show_today_todo_card`、`pref_show_overdue_rescue_banner`、`pref_default_show_in_countdown`、`pref_memo_sort_order`、`default_due_hour`、`default_due_minute`、`default_category`、`collapse_home_milestones_by_default`、`default_home_status_filter`、`confirm_before_complete`
     - 提醒与免打扰：`default_reminder_offset_minutes`、`pref_default_reminder_mode`、`pref_enable_ongoing_notification`、`pref_require_manual_check_for_daily`、`morning_digest_hour`、`morning_digest_minute`、`evening_digest_hour`、`evening_digest_minute`、`dnd_enabled`、`dnd_start_hour`、`dnd_start_minute`、`dnd_end_hour`、`dnd_end_minute` + 智能递进配置键
     - 引导：`has_completed_permission_guide`
   - `campus_ddl_local_store_v1.xml`（本地备忘/分类快照兼容层）
   - `campus_ddl_custom_ai_prefs.xml`（BYOK 配置：`ai_enabled`、`ai_preset_id`、`ai_base_url`、`ai_api_key`、`ai_model_name`）
   - `campus_ddl_pomodoro_stats.xml`（番茄计时参数、本地导入音频列表）
   - `campus_academic_week_prefs.xml`（教学周历第 1 周周一锚点 `week_one_monday_millis`）
   - `campus_ddl_guardian_prefs.xml`（巡检与盘点去重：`daily_digest_enabled`、`last_digest_slot`、`sched_<id>`、`stages_<id>`）
   - `campus_ddl_recurring_today_ledger_v1.xml`（循环任务当日完成账本）
   - `campus_study_templates_prefs.xml`（高频模板库）
   - `campus_ddl_widget_cache.xml`（桌面小组件渲染缓存）

---

## 8. 面向 QA Agent 的推荐测试顺序（14 步冒烟与深度验收清单）

> 建议按以下顺序执行，并在标注「**需截图**」的步骤留存视觉证据供人工/自动视觉审核。

| 步骤 | 测试模块 | 操作与断言要点 | 是否需截图 |
| :--- | :--- | :--- | :--- |
| **01** | **首次冷启动与权限引导** | 清数据冷启动 `com.aistudio.campusddl.hvaxrb/com.example.MainActivity`。确认免登录直达首页；验证「核心提醒权限引导弹窗」展示完整（文字无截断）；测试点击授权通知权限或「稍后再说」关闭弹窗。 | **是（首启弹窗 + 首页空态）** |
| **02** | **新建备忘（含富文本/分类/截止时间）** | 点击底栏中央 `+`（`fab_add_memo`）新建 2 条不同分类的备忘（其中 1 条设为明天截止并勾选「显示在首页雷达」，另 1 条设为「每天」循环任务）。验证保存后首页雷达卡、列表排序、教学周标签显示正确。 | **是（编辑器填写态 + 首页有数据态）** |
| **03** | **杀进程持久化校验（P0 必测）** | 执行 `adb shell am force-stop com.aistudio.campusddl.hvaxrb` 并重新启动，确认刚刚新建的 2 条备忘、雷达倒计时均完整恢复，且权限引导弹窗不再重复弹出。 | 否（对比前序状态） |
| **04** | **手势交互与二次确认闭环** | 1) 右滑普通任务，确认弹出完成二次确认弹窗并点击确认；2) 右滑循环任务确认，验证任务自动顺延至下一周期且今日聚焦进度 +1；3) 左滑任务展开「专注 / 删除」胶囊，测试点击删除确认弹窗并删除。 | **是（左滑展开胶囊 + 确认弹窗）** |
| **05** | **日历四视图与教学周历校准** | 切换至 `日历` Tab，依次点击切换 `月视图 / 热力图 / 周日程 / 日时间轴`，点击有任务日期核验下方清单；点击顶栏「第 X 周」修改教学周数并验证全局周次刷新。 | **是（月视图 + 日时间轴视图）** |
| **06** | **深度专注、隐藏导航栏与翻页时钟** | 切至 `专注` Tab，开启 25 分钟倒计时并打开一种内置白噪音（如「暖调深雨」）。验证顶栏与底栏平滑隐藏、通知栏出现前台进度；点击进入「3D 翻页时钟」，验证 3.2 秒后 HUD 自动隐去、轻触屏幕唤出 HUD、切换「纸笺/墨韵」外观及横屏按钮，最后退出翻页时钟恢复竖屏并暂停停止。 | **是（专注运行沉浸态 + 翻页时钟横屏态）** |
| **07** | **专注复盘统计页** | 从专注页进入「复盘统计」，核验页面图表与空/非空卡片渲染正常、点击返回正确退回。 | **是（复盘统计页）** |
| **08** | **效率工坊离线三件套** | 切至 `工坊` Tab，依次测试：1) 群通知提取（粘贴含时间地点的示例文本并解析）；2) 阶段任务拆解（离线模式生成 3–4 个阶段并导入，回首页确认「阶段计划」折叠卡可正常折叠/展开）；3) 高频模板速建。 | **是（阶段拆解结果 + 首页阶段计划卡）** |
| **09** | **双模式 AI 助手（长按隐藏入口）** | **长按**底部 `+` 按钮直呼 AI 助手。1) 未配置 Key 时验证展示友好引导态且无死链；2) 切换顶栏 **`行动`** ｜ **`对话`** 胶囊，确认激活态高对比度明显；3) 若持有测试 API Key，在 `AI 模型与 API` 填入并测试连通后，发送指令验证生成可勾选动作预览卡并执行落库。 | **是（AI 助手未配置态 / 动作卡片态）** |
| **10** | **12 套纸墨主题与自定义主色工坊** | 进入 `设置 → 外观与主题`，切换深色模式 + 任意纸墨色卡；点击「自定义」进入自定义主色工坊，拖动色相/饱和度/明度条或输入 Hex `#4A6FA5`，核验顶部实时预览卡同步变化，应用后返回首页并强杀重启确认配色持久生效，且动态取色已自动关闭。 | **是（自定义主色工坊 + 应用后深/浅色首页）** |
| **11** | **第 7 轮实用细节自定义闭环** | 依次进入 `设置 → 首页与待办`（修改默认截止时间、关闭雷达卡、关闭完成前二次确认、默认筛选改「未完成」）与 `设置 → 提醒与通知`（修改盘点时间、开启免打扰跨午夜时段），返回首页和新建编辑器逐项验证生效。 | **是（设置二级页 + 关闭雷达后的首页）** |
| **12** | **沉浸式全屏 + 软键盘防遮挡压测** | 在外观设置开启「沉浸式全屏」，依次在首页搜索框、新建编辑器正文、AI 助手（若已配置）或自定义主色 Hex 输入框唤起与收起软键盘，核验输入框/底部按钮不被键盘遮挡、收起后系统栏自动隐藏无漏边。 | **是（沉浸模式下键盘弹出态）** |
| **13** | **本地 JSON 备份导出与恢复** | 进入 `设置 → 云同步与数据`，导出本地 JSON 备份，新建/删改一条测试备忘后重新导入该 JSON，验证数据与自定义主色恢复完整且无异常弹窗。 | 否（校验数据一致性） |
| **14** | **桌面小组件与最终 Logcat 巡检** | 返回系统桌面添加 4×2 `学途备忘录` 小组件，回到 `设置 → 权限与小组件` 切换「纸卡 / 微透」样式验证桌面刷新；最后检查全流程 Logcat 确认无未捕获异常（`FATAL EXCEPTION` / `ANR`）。 | **是（桌面小组件）** |

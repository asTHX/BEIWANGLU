# 学途备忘录 · DESIGN.md

> **Chrono-Paper Atelier（时序纸墨工坊）**
> *Editorial Paper Tactility × Swiss Horology Precision × Material Design 3 Expressive Kinetics*

---

## 1. 设计宣言与审美坐标

### 1.1 旧版诊断（为什么必须推倒重塑）
1. **伪自定义字体**：`Type.kt` 名义上声明了 `PlusJakartaFontFamily` 与 `JetBrainsMonoFontFamily`，实际直接指向系统默认 `SansSerif / Monospace`，导致中英混排和所有倒计时、教学周次、番茄时钟缺乏精致仪表感。
2. **样板化导航壳层**：顶部是平庸的 64dp 通用栏（纯文字标题 + 三个孤立图标），底部是贴边通栏的传统灰色 `NavigationBar` 加悬空方形 FAB，缺乏记忆点、呼吸感与上下文生命力。
3. **表面层级张力不足**：画布与卡片之间的明暗阶差过弱，缺少发丝级精密描边（Hairline Rim）与顶部微氛围光洗，整体观感偏灰、偏平。
4. **缺少统一的高质感基础组件库**：各业务页零散手写 `Surface` / `Card` / `OutlinedTextField`，导致圆角、内边距、触控反馈和弹层语言不统一。

### 1.2 核心视觉气质
- **纸墨温度（Things 3 × Craft）**：保留并强化 6 套纸墨护眼主题的温润触感，卡片如精印活页纸，辅以极克制的 `1.dp` 发丝边框与顶部微光氛围层。
- **时序精密感（Flighty × Linear × Nothing OS）**：所有倒计时、教学周次、番茄时钟、完成率统一采用真实打包的 `JetBrains Mono` 与 `Space Grotesk`，强制 `tabular-nums`（`tnum`）等宽对齐，跳动零抖动。
- **灵动表达力（MD3 Expressive × Arc Search × 潮汐 Tide）**：引入标志性 **悬浮胶囊导航坞（Floating Capsule Dock）+ 独立拇指快建圆钮**、**顶栏实况遥测胶囊（跨页实时显示进行中的番茄专注脉冲）** 以及基于弹簧物理的丝滑交互。

### 1.3 设计铁律
- **100% 语义化主题绑定**：严禁写死纯黑/纯白或脱离主题的固定色值；完整兼容 **Android 12+ Material You 动态取色**、**6 套纸墨护眼主题** 与 **浅色/深色模式**。
- **中文阅读密度与单手拇指优先**：中文行高保持 `1.45x–1.55x` 舒适呼吸感；高频操作集中在底部拇指弧区；所有交互控件严格满足 `≥ 48.dp × 48.dp` 触控热区，零 Hover 依赖。
- **原生能力零妥协**：完整保留系统闹钟强唤醒、常驻通知栏、桌面小组件、权限自启引导、本地离线 JSON 备份与云端同步、白噪音合成器等全部底层桥接与状态逻辑。

---

## 2. Design Tokens

### 2.1 色彩角色与 5 级表面阶梯
| 语义角色 | 浅色模式职责 | 深色模式职责 |
|---|---|---|
| `surface` / `background` | 纸墨主画布（带极轻微顶部主题氛围光洗） | 深墨护眼主画布（零刺眼纯黑） |
| `surfaceContainerLowest` | 核心信息卡片正面（最高明度纸面，配发丝描边） | 凹陷槽位与次级轨道底层 |
| `surfaceContainerLow` | 底部抽屉（Sheet）、次级卡片、侧边导航轨 | 一级卡片与底部抽屉底面 |
| `surfaceContainer` | 滚动后顶栏染色、辅助面板 | 滚动后顶栏与次级面板 |
| `surfaceContainerHigh` | 悬浮导航坞、顶栏操作胶囊、对话框、输入框底 | 悬浮导航坞、顶栏胶囊、对话框、嵌套卡片 |
| `surfaceContainerHighest` | 进度条轨道、步进器底槽、未选中开关轨道 | 进度轨道、嵌套按钮底槽 |
| `outlineVariant` | `1.dp` 精密发丝边框（轻态 `55%` / 深态 `70%`） | 深色卡片与悬浮坞微亮轮廓线 |
| `ExtendedColors` | `success` / `warning` / `info` 及其 `Container / onContainer` 全套 WCAG AA 语义色 | 同左，深色低饱和护眼校准 |

**内置 6 套纸墨护眼主题 + Material You**：
1. `WARM_PAPER`（素笺琥珀）— 暖麻纸 × 焦糖琥珀 × 松绿点缀
2. `SWISS_PORCELAIN`（琉璃霁蓝）— 瑞士冷瓷 × 牛津钴蓝 × 铜赭点缀
3. `BOTANICAL_JADE`（青瓷松烟）— 雾雪青宣 × 松烟翡翠 × 檀木点缀
4. `ROSEWOOD_DUSK`（暮山绛紫）— 丝绒宣纸 × 陈酿绛红 × 黛青点缀
5. `SCANDIC_INK`（烟雨青岚）— 石灰原纸 × 峡湾深靛 × 暖茶点缀
6. `NOCTURNE_CARBON`（极简墨韵）— 素银纸面 × 曜石墨黑 × 朱砂印泥点缀
7. **Material You 动态取色**（Android 12+）— 自动读取系统壁纸生成全套 5 级表面与语义色

### 2.2 中英混排字体阶梯与等宽数字规范
本地静态打包三套字体（`app/src/main/res/font/`）：
- **Display / Geometric Header**：`Space Grotesk`（数字标头、英文微标、仪表标题）
- **UI Latin & CJK Pairing**：`Plus Jakarta Sans` + 系统中文无衬线回退
- **Chrono / Tabular Numerals**：`JetBrains Mono`（全部时钟、DDL 倒计时、周次、进度百分比，强制 `fontFeatureSettings = "tnum"`）

| 层级 | 字号 / 行高 | 字重 | 典型用途 |
|---|---|---|---|
| `displayLarge` | `56sp / 62sp` | Bold (`tnum`) | 番茄大时钟、沉浸翻页数字 |
| `displayMedium` | `44sp / 50sp` | Bold (`tnum`) | DDL 倒计时墙主数字、学情核心 KPI |
| `displaySmall` | `34sp / 40sp` | SemiBold (`tnum`) | 首页英雄倒计时剩余天/小时 |
| `headlineLarge` | `30sp / 40sp` | Bold | 大屏/欢迎页主标题 |
| `headlineMedium` | `26sp / 36sp` | Bold | 顶部主视图编辑体标题 |
| `headlineSmall` | `22sp / 31sp` | SemiBold | 底部抽屉与弹窗标题 |
| `titleLarge` | `20sp / 28sp` | SemiBold | 页面顶栏与分区标题 |
| `titleMedium` | `16sp / 24sp` | SemiBold | 卡片主标题、待办事项名 |
| `titleSmall` | `14sp / 20sp` | Medium | 卡片副标、分组眉标 |
| `bodyLarge` | `16sp / 25sp` | Normal | 富文本正文、设置项主文 |
| `bodyMedium` | `14sp / 22sp` | Normal | 备忘摘要、弹窗说明 |
| `bodySmall` | `12sp / 18sp` | Normal | 辅助注释、时间戳 |
| `labelLarge` | `14sp / 20sp` | SemiBold | 胶囊主按钮、分段按钮 |
| `labelMedium` | `12sp / 16sp` | Medium | 标签芯片、导航选中态文字 |
| `labelSmall` | `11sp / 15sp` | Medium (`tnum`) | 眉标遥测码（如 `WK 08 · 12.21`） |

### 2.3 间距、网格与安全区
- 基准单位：`4.dp` 微格 / `8.dp` 节律栅格（`LocalSpacing`：`xs=4`, `sm=8`, `md=12`, `lg=16`, `xl=24`, `xxl=32`, `xxxl=48`）。
- 页面边距：Compact（`<600dp`）`16.dp`；Medium/Expanded（`≥600dp`）`24.dp` + 内容居中最大宽度 `720–840.dp`。
- 安全区：全屏 `enableEdgeToEdge()`；顶栏自动吸收 `statusBarsPadding()`；悬浮导航坞严格绑定 `navigationBarsPadding()` + `10.dp` 悬空呼吸距，适配手势导航条与三键导航栏。

### 2.4 圆角、边框与高程规则
- **圆角（Shape Scale）**：`extraSmall=6dp`（微标）、`small=10dp`（芯片）、`medium=16dp`（输入框/嵌套卡片）、`large=22dp`（主内容卡片）、`extraLarge=28dp`（弹窗/底部抽屉顶圆角）、`full=CircleShape`（胶囊按钮/悬浮导航坞/快建圆钮）。
- **发丝边框（Hairline Rim）**：浅色模式 `1.dp` `outlineVariant.copy(alpha = 0.55f)`；深色模式 `1.dp` `outlineVariant.copy(alpha = 0.72f)`，取代厚重投影实现瑞士卡片质感。
- **高程（Elevation）**：浅色模式卡片 `0–1.dp` 极轻抬升，悬浮导航坞与快建按钮 `4–8.dp`；深色模式卡片严格 `0.dp` 阴影，完全依靠 5 级 `surfaceContainer` 亮度阶差与发丝轮廓线表达前后景深。

---

## 3. 动效物理系统（Atelier Motion）

所有动效通过 `CampusMotion` 统一驱动，严格读取系统 `ANIMATOR_DURATION_SCALE`（`LocalReducedMotion`），减弱动画模式下全部无损退化为 `snap()`。

| 类别 | 物理参数 / 曲线 | 时长参考 | 适用场景 |
|---|---|---|---|
| **Expressive Spatial**（弹性空间） | `spring(dampingRatio = 0.72f, stiffness = 520f)` | ~260ms | 悬浮导航坞激活胶囊展开、快建按钮显隐、勾选完成弹跳 |
| **Crisp Spatial**（利落空间） | `spring(dampingRatio = 0.85f, stiffness = 1200f)` | ~140ms | 按钮/卡片 GPU 按压缩放（`0.97f`）、芯片切换 |
| **Gentle Spatial**（舒缓空间） | `spring(dampingRatio = 0.88f, stiffness = 320f)` | ~360ms | 面板展开收起、大卡片形态过渡 |
| **Critically Damped Effects**（零过冲效果） | `spring(dampingRatio = 1.0f, stiffness = 1600–3800f)` | 120–220ms | 色彩、透明度、主题切换（严禁过冲闪烁） |
| **Emphasized Decelerate / Accelerate** | `CubicBezier(0.05, 0.7, 0.1, 1.0)` / `(0.3, 0.0, 0.8, 0.15)` | Enter `240ms` / Exit `150ms` | 全屏叠层、Tab 保活切换微呼吸 |

---

## 4. 宣传片级高光时刻规划（4 轮路线图）

1. **高光时刻一 · 时序脉冲壳层与悬浮导航坞（第 1 轮已落地底座 + 第 2 轮深化首页）**
   - **本轮落地**：编辑体顶栏（`JetBrains Mono` 教学周次眉标 + 右侧精密操作胶囊组 + 跨页实时跳动的「番茄专注实况脉冲胶囊」）、底部 **Floating Capsule Dock**（弹簧伸缩激活胶囊）与独立拇指快建圆钮。
   - **第 2 轮深化**：首页改造为「Flighty 级时序驾驶舱」——英雄级 DDL 实时等宽倒计时卡 + 紧凑活页卡片流 + 丝滑滑动勾选/顺延微交互。
2. **高光时刻二 · 手账时间轴与灵动富文本编辑器（第 2 轮）**
   - 重塑日历视图（Notion Calendar 空间节律 + 教学周次索引条 + 时间槽高亮脉冲）与富文本编辑抽屉（无干扰卡片式排版 + 智能语义解析即时高亮）。
3. **高光时刻三 · 声景心流专注舱与学情海报（第 3 轮）**
   - 重塑番茄专注主舞台（呼吸光环与白噪音波形联动、高精度等宽机械时钟表盘、升级沉浸翻页时钟）与数据统计页（Opal / Tide 质感学情卡片 + 杂志级可分享学习简报海报）。
4. **高光时刻四 · 灵感 Bento 工具工坊与材质设置中心（第 4 轮）**
   - 重塑工具栏为高对比 Bento 矩阵，升级 AI 阶段拆解预览时间轴、截稿倒计时海报墙、拖延破冰与实时可视化的主题/智能梯度闹钟工坊。

# 开发交接状态

更新时间：2026-12-31

## 本轮（v3.4.53，公开发布：离线导入原生引擎、全应用性能优化与交互修复）

- 当前版本：3.4.53 / versionCode 173，公开发布。
- 离线网格识别引擎：新增 `offline-import/` Rust 核心与 C JNI 桥接，生成 `arm64-v8a` / `armeabi-v7a` / `x86_64` / `x86` 四个 ABI 的 `liboffline_grid.so`（16 KiB 页对齐），保持现有 `.xls/.xlsx` 解析链路和体积预算不变。
- 两轮全应用性能优化与 Compose 稳定性治理：
  - 主课表与翻页：抽离 `EmptyCellsLayer`（仅订阅 `settledPage`）、`MonthPageSemanticsBox`、`ScheduleTopChrome`，隔离 `ScheduleNavigationRow`、`ViewModeMenuButton`、`AnimatedWeekProgressRuler`；取消视图切换时的逐帧高度动画并合并 `WEEK`/`WORK_WEEK` 内容键；`CourseCard` 合并 `.shadow + .clip` 为单层 `graphicsLayer`；`WeekDrag.cardInput` 去除常驻 `SideEffect` 与非拖课态图形层；`pressScale` 改为懒分配 `ModifierNodeElement`。
  - 详情、日程、设置、弹窗与控件：`CourseDetailScreen` 下拉手势 0 重组；`AgendaScreen` 移除 `IntrinsicSize.Min` 双重测量与滚动期 `boundsInRoot()` 状态写入，新增 `AgendaListCalculator.filterGroups` 内存过滤；`AppPanel` 静态态零动画；`NativeControls` 与 `AppPickerSheets` 动画/滚动值下沉至绘制与图层阶段；`SettingsScreen` 异步计算 `NextReminderRow` 并隔离 `ThemeAccentSwatch`/`PeriodTimesSettingItem`；`CourseEditDialog` 拆出 `PeriodSelectorRow`/`WeekSelectorSection`/`CourseColorSelectorRow`。
  - 数据层、冷启动与热路径分配：`CourseRepository` 增加磁盘原文实例缓存；`AppShortcuts.installOnce` 迁至后台线程；`MainActivity` 排除 `viewMode` 触发小组件刷新并将设置页检查移入 `Screen.SETTINGS`；`ScheduleGrid` 与 `CourseWidgetProvider` 用 `LocalTime.now()` 替换 `Calendar.getInstance()`；热路径 `Regex`/`DateTimeFormatter` 全部预编译或缓存。
- 课表管理删除修复与全面审查加固：
  - 主 Bug 修复：删除当前选中课表时确认抽屉收起动画被手势/状态中断可能取消 `hide()` 并吞掉 `onDelete`，且 `MainViewModel.deleteTable` 旧下标算法未优先选上一个未归档课表；同时 `TableManageScreen` 以 `idx` 为 key 且未由 `MainActivity` 显式订阅 `model.state`。现已改为确认立即提交 `onDelete`、`rememberSheetDismiss` 兜底 `CancellationException`、新增 `MainUiState.afterDeleting`（优先上一未归档课表，无则顺延下一张）、引入 `tableKeys` + `launchTableWrite` 锁内重定位、`ViewModeWriteGate` 改按 `tableKey` 追踪、`Screen.TABLE_MANAGE` 显式读取 `model.state` 并补齐 `R.string.table_last_live_required`。
  - 其余修复：`NumberWheel` 重复滚动确认值更新、`ChineseCalendarUtils` 时区绑定缓存、`CourseRepository.saveTogether` 失败回滚清缓存与防错绑原文、`ScheduleNavigation` 月视图课数副标题居中防溢出、`AiExcelConvertScreen` 重选当前供应商不清空已填配置、`WeekDrag` 返回键完整重置、`AppShortcuts` 文案资源化与返回值校验、`MappedTextScheduleParser` 边界校验、`MinimalXlsxReader` 部件上限/DTD 扫描/SAX 共享字符串、`ReminderCalculator` `windowOrNextDay` 跨日窗口修正。
  - 新增测试：`TableDeletionTest`（JVM）、`TableManageScreenTest`（Android UI）、以及 `MonthGridNavigationTest`/`SettingsPickerSheetsTest`/`AiExcelConvertEntryTest`/`CourseRepositoryHistoryTest`/`ReminderCalculatorTest`/Parser/Rust 边界回归用例。
- 周视图快速翻页顶部胶囊实时响应优化：
  - `CourseTableScreen.kt` 提升 `weekPagerState` 与命令状态 `weekRequests`（顶层与 `HorizontalPager` 页 lambda 组合期零读取滑动状态），在 `ScheduleTopChrome` 内直接订阅 `weekPagerState.currentPage`，跨过页面中线即刻同步顶部胶囊标题、课程数、本周高亮、进度标尺、校历提示、星期表头、回今日按钮、左右箭头及触觉反馈；`onLocateToday` 统一夹紧语义；`PeriodTitle` 关闭固定容器多余尺寸动画测量（`using null`）。
  - `ScheduleNavigation.kt` 新增 `WeekRequests`、`WeekPagerSync` 与 `SyncWeekPager`，严格隔离连点异步回流覆写竞态（`1 → 2 → 3` 期间滞后的 `sourceWeek = 2` 不再拉回第 2 周）、显式命令序号打断惯性与旧动画、停稳上报后等待回流无闪回、切回周视图静默对齐、拖课优先显示 `drag.week` 且锚定 Pager、双栏右栏仅基于停稳周次计算。
  - 新增测试：`ScheduleNavigationTest` 新增 13 项纯逻辑回归用例，`ViewPagingNavigationTest` 新增手指未松开时顶部胶囊跟随翻页的 UI 回归测试。
- 全面恢复性能改造中丢失或受损的动效：
  - `CourseTableScreen.kt`：恢复停课周/校历提示条（`CalendarContextStrip`）、周进度标尺（`WeekProgressRuler`）与日视图星期选择条（`DayChipRow`）的 `AnimatedVisibility` 弹性展开/收起及淡入淡出动画，通过 `rememberVisibleValue` 在退出收起期间缓存整行避免文案先闪变常规周；恢复视图切换 `scaleIn(Motion.interactive(), 0.985f)` 弹性微缩放淡入，七天 ↔ 五天保持单一 `HorizontalPager` 并以 GPU 图层 `Animatable` 还原微缩放淡入；恢复周页内停课空态 / 搜索无结果 / 网格的 `AnimatedContent` 淡入淡出。
  - `HeroTransition.kt` / `ScheduleGrid.kt` / `AgendaScreen.kt` / `CourseDetailScreen.kt`：修复相邻周预热卡片覆写 `cardCoords` 导致详情页返回 Hero 飞偏的问题，以及下拉关闭详情页时未按需读取松手瞬间实时 header 位置的问题（翻页/滚动/下拉全程零重组）。
  - `Tokens.kt` / `AppPickerSheets.kt`：`PressScaleNode` 将图层开关移入 placement 阶段消除按下/松手子树重测；恢复日期选择器选中数字绘制期颜色平滑渐变。
  - 新增测试：`HeroTransitionSeedTest` 新增 4 项回归用例，`ViewPagingNavigationTest` 补齐校历条退出防闪与按压缩放测量 UI 回归测试。
- 验证：Rust 单测 5 passed / 0 failed；`scripts/test-offline-import.ps1` 全量 JVM + JNI 测试 295 tests / 0 failures / 0 errors / 0 skipped；Release Lint 0 errors / 21 warnings / 1 hint；Debug / Release / DebugAndroidTest 构建通过；全量 Compose Compiler 报告 `total=147 restartable=130 skippable=130 non_skippable=0`。
- 数据格式保持 `schemaVersion 4`，包名 `com.jaysay.coursetable` 与兼容升级签名保持不变。签名 APK 为 `JaySayCourseTable-v3.4.53-release.apk`（2,338,130 字节，SHA-256 `7C9CCD42BC76634A665F8D74ED4B71216FECB6AD31FA648EE8499DC297B983BC`，v2/v3 证书与 v3.4.52 一致，16 KiB 页对齐通过）。经用户真机实测确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.53。

## 上轮（v3.4.52，界面对齐、月视图响应与文案精简）

- 当前版本：3.4.52 / versionCode 172，公开发布。
- 搜索框共用 `AppSearchField`，提示和输入使用同一文字样式。统一单行字段标签，多行输入从顶部开始。调整设置、编辑、学期安排、AI 转换、课表管理与导入界面的图标和按钮间距。
- 月视图手势读取 `currentPage`，程序跳转期间显示请求页，停稳后同步月份。月历与表头复用课程索引，按学期预计算各月课数，预热左右相邻页。
- 二级页面共用 `AppSectionHeader` 与 `AppHairlineDivider`。设置拆分为独立分组，课程详情移除重复标签，课表管理收起次要操作，课程编辑统一选择器和范围开关布局。
- 日程与平板窄栏共用课程列表面板。主课表删除停课周的重复提示，双周网格与移课手势保持原有实现。
- 更新课程删除的三项 UI 断言，新增搜索框高度和垂直居中回归测试，以及月视图导航的三项 JVM 测试。数据格式保持 schemaVersion 4。
- JDK 17 本地验证通过。246 项 JVM 测试全部通过，Android 测试代码编译通过，Release Lint 为 0 错误、22 警告、1 提示，未发现未使用资源。Android UI 测试包已生成，本轮未运行设备端自动化 UI 测试。手动试装确认后，清理内置导入模板的编辑信息和绝对路径，增加模板发布审计。重签后除模板和签名文件外，APK 所有条目与试装版逐字节一致。R8 Release 构建与本地审计通过，v2/v3 证书与 v3.4.51 一致。签名 APK 为 JaySayCourseTable-v3.4.52-release.apk（2,412,922 字节，SHA-256 5CF623CFFF3C80E0AB8A7D7A3F0558D323352E3C2BDD9BADB4812D9AAE71AAF6）。

## 上轮（v3.4.50，公开发布：持续待机调时长、双指跨周移课、平板双栏双向自由操作与胶囊导航升级）

- 当前版本：3.4.50 / versionCode 170。
- 持续待机模式、跨周移课与拉长缩短调时长：在 WeekDrag.kt、ScheduleGrid.kt、CourseTableScreen.kt、MainActivity.kt 与 CourseImportAnalyzer.kt 中重构长按交互为全程运行于 PointerEventPass.Initial 的稳定持续待机态；WeekDrag 改为常驻实例并通过 SideEffect 实时同步卡片信息，彻底根治冷启动与改课保存后立即长按无响应问题。长按震动后锁定待机并常驻上下拉伸手柄与简洁提示（拖中间移课 · 拉边调时长），拉手柄可平滑跨分隔条调整起止节次，拖中部立即浮起本体跟手移动（保留 grabOffset、精准吸附分隔条／边列／末节），支持双指协作横滑或点顶部按钮翻周跨周与最外侧 12dp 边缘悬停翻周；平板双周视图放开右栏起手能力并按 originWeek 独立追踪源周次，实现左右栏双向自由移动、调时长与 170ms 同步滑切，全流程复用统一冲突确认（含跨周同系列同槽位冲突）与撤销链路。
- 按钮翻周／定位防闪回与苹果风胶囊导航升级：新增 ScheduleNavigation.kt 与 WorkWeekIcon.kt，通过 SyncSchedulePager 显式隔离程序跳转与手滑落定回写并采用临界阻尼动画，彻底解决点击左右翻周与定位今天闪回原周的问题；顶部周／月导航改为 CircleShape 真胶囊（平板右栏配对同步），去掉「· 本周」文字改为整颗胶囊本周／本月高亮平滑过渡，并加入整颗胶囊翻页轻推弹性回弹、回本周确认微弹与箭头按压联动；视图切换按钮改为等高正圆形单图标按钮与气泡弹性弹出菜单，新增居中双竖柱五天图标以区分七天三竖柱图标；调整导航底边距与 WeekProgressRuler 基线实现进度条上下严格等距对称（10dp : 10dp）。
- 验证与交付：243 项 JVM 单元测试（含新增 ScheduleNavigationTest 与扩充后的 WeekDragTest）全部通过，compileDebugAndroidTestKotlin 通过，Release Lint 0 错误，R8 Release 构建、发布前本地脱敏审计与原兼容升级证书 v2/v3 签名校验通过。签名 APK 位于 交付成品/JaySayCourseTable-v3.4.50-release.apk（2,421,114 字节，SHA-256 CCB6450A193A9550D6C8C12F7837C1AC6E3314C3AD638B659D72ED453265DC09）。经用户上机实测确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.50。
## v3.4.41（公开发布：平行视界双周网格逐行对齐与一体化优化）

- 当前版本：3.4.41 / versionCode 161。
- 逐行配对一体化排版：在 `CourseTableScreen.kt` 引入 `WeekRow` 配对行结构并与 `NextWeekPane.kt`、`CourseTableSections.kt`、`MainActivity.kt` 协同，使双周网格模式下的顶栏摘要、周次胶囊与日期跨度卡、周进度标尺、校历提示条、星期表头（含通栏 `HorizontalDivider`）和课表网格逐层水平成对对齐；右栏切入详情或设置时保持占位不绘制不拦截语义，左栏尺寸和滚动位置纹丝不动。
- 一体化视觉与大字体适配：右栏头部补齐下周日期范围与有课天数摘要、周进度／周标签徽标、同款下周周次胶囊及同步进度标尺；双栏共享底层自定义壁纸与遮罩；`DayHeader` 按 `fontScale` 自适应高度，避免大字体裁切。
- 验证与交付：228 项 JVM 单元测试全部通过，`compileDebugAndroidTestKotlin` 通过（在 `ParallelScheduleUiTest.kt` 新增 `pairedRowsStayAlignedAcrossResizeSearchAndCalendar` 零像素误差回归断言，覆盖横竖屏、1.5x 大字体、单侧长校历标签与搜索框展开），Release Lint 0 错误，R8 Release 构建、发布前本地脱敏审计与原兼容升级证书 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.41-release.apk`（2,388,346 字节，SHA-256 `10E72AED07332BB8A0A0634408104D525A2DADAD9B7A5C8A2F9447F4CBDB108E`）。经用户平板实机测试确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.41。

## 本轮（v3.4.40，公开发布：平行视界式双栏与周课表长按拖动改课）

- 当前版本：3.4.40 / versionCode 160。
- 平行视界双栏：新增 `ParallelSchedule.kt` 与 `NextWeekPane.kt`，基于窗口可用宽度、时间栏宽、网格列数与 `fontScale` 在双周网格、左周网格＋右下周分组列表与手机单栏三档间自适应切换，不硬塞两张表也不自动把七天切五天；学期最后一周显示「已到学期末」，右栏复用 `ScheduleDateResolver` / `AcademicCalendarStatusResolver` 展示停课、补课与周标签。点击课程或设置及二级设置只替换右栏，左栏保持周次、滚动与选中高亮；窗口缩窄以单栏全屏接住详情/设置，拉宽恢复双栏；课程编辑弹窗新增未保存修改关闭确认，右栏点开课程严格按实际发生周次读取、编辑与拆周。
- 周课表长按拖动改课：新增 `WeekDrag.kt` 并接入 `ScheduleGrid.kt` / `CourseTableScreen.kt` / `MainActivity.kt`，仅在五天／七天主课表启用，保持单击、纵向滚动与左右翻周不退化；长按触发轻触反馈、跟手预览、目标槽位高亮及等时长移动，松手原地、越界、超出可用节次或窗口变化自动取消且不误触详情；重复课程复用 `CourseEditScope`（默认「仅本周」）与弹窗编辑共享同一套 `CourseChange`、冲突确认、`MainViewModel.updateCourses` 及撤销链路；补课与只读模式禁用拖动并给出提示。
- 验证与交付：228 项 JVM 单元测试（含新增 `ParallelScheduleTest` 6 项与 `WeekDragTest` 4 项）全部通过，`compileDebugAndroidTestKotlin`（含新增 `ParallelScheduleUiTest`）通过，Release Lint 0 错误，R8 Release 构建、发布前本地脱敏审计与原兼容升级证书 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.40-release.apk`（2,388,346 字节，SHA-256 `4B3892748F87B3FAF36896B79F4CE70FF092ADA77888C4F962144FA39F6AA81C`）。经用户上机实测确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.40。

## 本轮（v3.4.39，公开发布：全应用界面规范统一与弹性非线性动效升级）

- 当前版本：3.4.39 / versionCode 159。
- 仅优化界面视觉规范与动效体验，未修改任何 `data/`、`widget/` 实质功能及 `ScheduleGrid`/`MonthGrid`/`DayScheduleView` 受保护紧凑布局契约。
- 动效引擎与控件：建立弹性灵动四档弹簧体系（`snappy` / `interactive` / `page` / `momentum` + `interactiveCriticallyDamped` 尺寸守护 + 非对称贝塞尔 `enterEasing`/`exitEasing`）；升级 `pressScale`、基础控件（开关按压拉长、复选/单选弹性弹入、输入框聚焦高亮）、弹窗自定义 `pathInterpolator` 动画、触发角锚定下拉菜单及 `AppDropdownMenuItem`、日期/时间选择器连续滚轮插值与 `rememberSheetDismiss` 统一。
- 页面与主课表：以显式导航拓扑替代枚举 `ordinal` 判定，修复 `AI_CONVERT ↔ IMPORT_CONFIRM` 方向反转；全屏页面统一 Push/Pop 视差弹性转场，对称化课程详情 Hero 转场并为日程卡片补齐 Hero 坐标注册；主课表四视图切换、顶栏搜索栏、周进度标尺、日视图星期条与周内空态均补齐非线性过渡，周视图对齐单页阻尼翻页。
- 界面统一与热区加固：统一所有二级页面水平边距为 `20.dp`（主课表顶部对齐 `16.dp`）、卡片内边距 `16.dp` 与底部抽屉 `navigationBarsPadding()`；清理非网格页面散落硬编码字号与碎片圆角，修正 `AppPanelShape` 漂移与日程卡字号层级倒挂；分组卡片统一柔和无描边风格；设置页 8 套主题色升级为 2×4 宽松网格，分离顶栏课表名与今日摘要点击区，并全面加固交互热区至 ≥ 44–52dp。
- 验证与交付：218 项 JVM 单元测试（含新增路由方向与 `MotionTokensTest` 契约测试）全通过，`compileDebugAndroidTestKotlin` 通过，Release Lint 0 错误，发布前本地审计与原兼容升级证书 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.39-release.apk`（2,351,482 字节，SHA-256 `B40D7F62CB0AF8158591C0C0D24E49D1DC91D73F5880A68CFE9C816BF29103FC`）。经用户真机实测确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.39。

## 本轮（v3.4.38，公开发布：桌面小组件全厂商与全网格布局自适应）

- 当前版本：3.4.38 / versionCode 158。
- 解决桌面网格切换为 `4×7` 等高密度布局后小组件塌缩为单行、无法垂直拉伸及课程内容被截断的问题：两个小组件元数据（实心/毛玻璃）均开启 `horizontal|vertical` 双向拉伸，默认最小尺寸设为 `180×110dp`（最小调整尺寸 `110×56dp`，取消最大尺寸限制）。
- 新增 `WidgetHeightMode`（单行横幅 `< 115dp` / 紧凑双行 `115..174dp` / 舒展多行 `>= 175dp`）与 `WidgetWidthMode` 组合的 3×3 响应式规格；新增跨厂商 `AppWidgetOptions` 尺寸解析（覆盖 AOSP 横竖屏 `MIN/MAX`、仅填 `MIN_*` 的定制桌面与首次添加空 Bundle），Android 12+ 使用 3×3 笛卡尔积 `RemoteViews(Map<SizeF, RemoteViews>)` 映射，Android 8–11 为集合服务 URI 补充高度档位与变体标记防止缓存错位，并强化 `onAppWidgetOptionsChanged` 快照刷新。
- 验证：214 项 JVM 单元测试全部通过（含新增 `WidgetResponsiveLayoutTest` 7 项元数据、全厂商网格模拟、笛卡尔积断点、跨厂商选项解析与高度预算验证）；`compileDebugAndroidTestKotlin` 通过（含 `WidgetVariantLayoutTest` 三档高度条目测试）；Release Lint 0 错误。
- 原兼容升级证书 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.38-release.apk`，2,334,930 字节，SHA-256 `B515D033F075C26693094B1829BAE5D02FBA169AC4E973A540C695EA9D40DC96`。经用户真机实测确认后，已通过脱敏检查并公开发布 GitHub Release v3.4.38。

## 本轮（v3.4.37，公开发布：小组件深浅色主题同步）

- 当前版本：3.4.37 / versionCode 157。
- 已在 API 34 复现同一份 RemoteViews 在深色宿主中继续显示浅色强调色，而背景资源已切到深色。修复计划与证据见 `docs/BUGFIX_WIDGET_NIGHT_ACCENT_2026-09-27.md`。
- 定向设备测试 7/7 通过，覆盖实心/毛玻璃、八套主题色、浅→深→浅、资源解析与已有视图重放；旧版工厂复用时实际条目随最新偏好换色。API 34 全量设备测试分五批完成：124 项中 117 项通过、7 项私有真实课表样本测试按设计跳过、0 失败。
- 207 项 JVM 测试全部通过；Release Lint 0 错误／34 警告／1 提示，与上一版一致。Release 构建通过，四份小组件内容布局除颜色引用外保持原尺寸、间距和内容排列。
- 原兼容升级证书 v2/v3 签名通过，API 34 模拟器从 v3.4.36 / 156 覆盖安装到 v3.4.37 / 157，冷启动成功且未记录 AndroidRuntime 崩溃。签名 APK 为 `交付成品/JaySayCourseTable-v3.4.37-release.apk`，2,334,930 字节，SHA-256 `CFACD2BE5C45995EA85372B42977FBB4303D5F275D3204DA095C21999ADDA41D`。
- 已通过脱敏检查并公开发布 GitHub Release v3.4.37。旧系统路径通过 API 34 上的资源解析与工厂测试验证；各厂商桌面和旧系统真机仍需实测复核。

## 本轮（v3.4.36，公开发布：AI 转换页面重设计）

- 当前版本：3.4.36 / versionCode 156。
- 针对 v3.4.35 转换页在窄屏上大段说明和按钮平铺、与设置页风格脱节的问题，按文件、供应商、转换、结果的顺序重排；使用同一套顶栏、卡片与控件，保留供应商/Key、连接检测和导入业务行为。设计与验收边界见 `docs/AI_CONVERSION_UI_REDESIGN_PLAN_2026-09-23.md`。
- 视觉复核：API 34 模拟器在 320×640 分辨率下检查浅色、深色及 1.3 倍字体；供应商选项在按钮下方展开，不再遮住文件卡。新页面入口、禁用状态、选择位置和窄屏结果预览的定向设备测试 2/2 通过。
- 验证：207 项 JVM 单元测试通过；API 34 设备端全量 122 项分四批执行，115 项通过、7 项因缺少私有真实课表样本按设计跳过、0 失败。清理 7 条旧页面未用文案后再次运行 JVM 与页面定向设备测试，均通过。Release Lint 0 错误／34 警告／1 提示，Release 构建、发布前本地审计与 `git diff --check` 均通过。
- 原兼容升级证书的 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.36-release.apk`，2,316,642 字节，SHA-256 `C7A149DD141C040D6905874D8B69869F63F6E6C2049DB0FC00F60D63EE69749F`。API 34 模拟器从 v3.4.35 / versionCode 155 覆盖安装到 v3.4.36 / 156，冷启动成功；已公开脱敏发布 GitHub Release v3.4.36。

## 本轮（v3.4.35，本地交付：AI 供应商预设与连接检测）

- 当前版本：3.4.35 / versionCode 155。
- AI 转换页面提供多家供应商预设与自定义兼容接口；预设自带接口和默认模型，用户可保存供应商配置，并可选择将 API Key 通过 Android Keystore 加密保存在本机。模型连接检测使用不含课表的最小请求，区分成功与常见失败原因。实现边界见 `docs/AI_PROVIDER_PRESETS_PLAN_2026-09-23.md`。
- 验证：207 项 JVM 单元测试通过；API 34 设备端 121 项分四批执行，114 项通过、7 项因缺少私有真实课表样本按设计跳过、0 失败。新增供应商配置、合成连接响应分类与 Android Keystore 加密／损坏恢复测试均通过。未使用真实 API Key 向供应商发起在线请求；实际账号权限、模型和地区配置需用户使用自己的 Key 检测。
- 最终源码的 AI 页面定向设备测试再次通过；Release Lint 0 错误／34 警告／1 提示，Release 构建通过。新增 1 条警告来自供应商配置保存为核对落盘结果而显式使用 `SharedPreferences.commit()`。
- 原兼容升级证书的 v2/v3 签名校验通过。签名 APK 位于 `交付成品/JaySayCourseTable-v3.4.35-release.apk`，2,316,642 字节，SHA-256 `457F7ECE4CB51B89FDABF20052A378474D0E9F31AB40A3F01B1362244C7DCAA0`。API 34 模拟器从 v3.4.34 / versionCode 154 覆盖安装到 v3.4.35 / 155，冷启动成功。本轮仅本地交付，未公开发布。

## 本轮（v3.4.34，本地交付：自带 API Key 的 AI Excel 课表转换）

- 当前版本：3.4.34 / versionCode 154。
- 设置页新增 AI 转换入口：用户选择 `.xls`/`.xlsx`、填写 Chat Completions 兼容 HTTPS 接口／模型／API Key，主动同意后发送首个可见工作表的限量文本。返回课程经严格本地校验，可导出为现有 19 列模板，或进入已有导入确认页逐项选择。
- API Key 仅驻留于当前页面内存，不保存到偏好或备份；转换失败、字段不明确、来源行缺失时不写入课表。课程数据格式、包名和升级签名不变。实现与限制见 `docs/AI_EXCEL_CONVERSION_PLAN_2026-09-23.md`。
- 验证：203 项 JVM 测试全部通过；API 34 设备端 120 项分四批执行，113 项通过、7 项因没有私有真实课表样本按设计跳过、0 失败。首次连续运行在第 81 项附近遇到模拟器系统崩溃；冷启动后失败的月视图导航类单独重跑 4/4 通过，随后四批原始 XML 合计覆盖全部 120 项且无失败。Release Lint 0 错误／33 警告／1 提示；发布前审计通过。
- Release 签名 APK 为 `交付成品/JaySayCourseTable-v3.4.34-release.apk`，2,300,258 字节，SHA-256 `8D98FD35A93CDCE8CC3BA991F9BF95E31D459D2E47B342A0B6A7EDA4808CFF8A`。原升级证书的 v2/v3 签名校验通过；API 34 模拟器从 v3.4.33 / versionCode 153 覆盖安装到 v3.4.34 / 154，冷启动成功。本轮仅本地交付，未公开发布。
- 未使用真实 API Key 调用外部模型；不同服务商的实际兼容性和学校课表识别正确率仍需用户用自己的接口上机核对。

## 本轮（v3.4.33，本地交付：现有计算等价优化）

- 当前版本：3.4.33 / versionCode 153。
- 月视图计数与日期格复用单次构建的日期解析器；周／日视图预计算节次纵向偏移，减少重复遍历。只改计算路径，不改功能、布局、文案、交互、数据格式或升级签名；详见 `docs/CODE_OPTIMIZATION_PLAN_2026-09-23.md`。
- JVM 测试 194 项通过、0 失败；代码优化完成后、版本推进前的 API 34 全量界面回归为 119 项中 112 通过、7 项因未提供私有真实课表样本按设计跳过、0 失败。推进版本号后再次运行全量回归，其中 1 项未改动的紧凑顶栏测试遇到 Compose 等待空闲超时，单独重跑该项通过；其余执行项没有失败。Release Lint 0 错误、33 警告、1 提示。
- Release 构建成功；原兼容升级证书的 v2/v3 签名校验通过。签名 APK 2,279,778 字节，SHA-256 `18F74FC8FFC6CBA9DC0EF44C9DE9E0AB06E4A0444EB5F4579DB95880169ADA9E`，位于本机 `交付成品/JaySayCourseTable-v3.4.33-release.apk`。API 34 模拟器从 v3.4.32 / versionCode 152 直接覆盖升级到 v3.4.33 / 153，冷启动成功。本轮仅本地交付，未公开发布。

## 上一轮（v3.4.32，本地交付：课程卡片留白等距＋提高空间利用率）

- 当前版本：3.4.32 / versionCode 152。
- 用户反馈课程方格里文字左右预留空间不对称、空间利用率低，五天与七天视图都有。定位到 `ScheduleGrid.kt` 的 `CourseCard` 内边距：周视图 `PaddingValues(4, 5, 3, 4)`、其余 `PaddingValues(7, 5, 6, 4)`——**start 恒比 end 多 1dp**，文字块整体偏右。
- 改为左右取同一值，且横向留白总量严格小于改前（旧 4+3=7、7+6=13）：除单日视图保留 6dp 外统一 3dp。纵向行距不动（上下不对称是有意的）。
- 实测文字占卡片宽度：七天 85.6%→91.8%、五天 74%→92%、单日约 95%→96%，三种视图左右差归零。
- 新增 4 条布局契约用例（`CourseTableVisualContractTest`）：给卡片加 `course-card-{星期}-{起始节}` testTag，量卡片与文字节点的 `getUnclippedBoundsInRoot()`，断言左右留白差 ≤0.5dp 且文字占卡片 ≥82%，覆盖周／工作日视图 × 时间段栏显示／隐藏。改前该断言实测 76% 会失败。
- 中途自查修正：第一版为了对称把周视图做成 4+4=8，反而比改前的 7 更挤；第二版还留了个 ≥64dp 用 6dp 的档，会把利用率压到 81.8% 跌破自设底线。最终收敛成"两档、且总量必小于改前"，保证没有任何一列变差。
- 剩余的几个 dp 不是留白问题：46–52dp 的列宽下 10.5/13sp 中文一行只放得下三个字，第四个字必然换行。要继续提高密度只能降字号或收窄左侧时间栏，二者都牺牲可读性，且与代码里"放不下时先减少显示信息而不是压字号"的既有原则冲突，按用户决定保持现状。
- 课程卡片配色、三档保存／删除范围、节次分组与网格线绘制均未改动。
- 最终验证：193 项 JVM 与 119 项 API 34 设备端测试 0 失败；其中 7 项是 `RealScheduleRegressionTest`，按设计在本机没有真实课表样本时自动跳过（`Assume`），干净设备与 CI 上为 112 执行 + 7 跳过。本轮另外把用户本机真实课表推到设备跑过一次，该 7 项全部真实执行且 0 失败。Release Lint 0 错误／33 警告／1 提示（与 v3.4.31 全清重跑后的基线一致）；Release 构建与原证书签名校验通过，签名包覆盖安装冷启动正常，设备核对 versionName 3.4.32、versionCode 152，安装包 2,263,394 字节，SHA-256 `CABB87EABFA2788EFAB8F319528970E425A3206F7D14CF3A38372324C1C250EE`。
- 真实课表导入实测（仅本机，样本不进仓库）：走 App 内「导入课表」→ SAF → 导入确认页，报共解析 18 条、新增 18、合并 0、冲突 0、重复 0、无错误行；落盘核对 schemaVersion 4、18 条记录、周次 1–18、星期 1–5、最晚 12 节。同时量得「不显示上课时间段」把左侧栏从 46dp 压到 26dp，省下的 20dp 摊到七列每列只多 2.7dp（多放一个中文字需约 10.5dp），因此七天视图仍是 4 字/行，五天视图每列多 4dp 后最长课名从截断变为完整显示。
- 视觉证据：`交付记录/v3.4.32-课程卡片留白/`（七天、五天、深色单日、设置页等渲染截图与真机冷启动截图）。
- 数据格式仍为 schemaVersion 4，包名与升级签名不变，可从 v3.4.x 直接覆盖升级。已公开脱敏发布：GitHub Release `v3.4.32`（标签指向 `ca302a7`，附签名 APK 与 SHA256.txt；匿名下载公开副本与本地成品逐字节一致，GitHub 服务端回算摘要同样等于本地值）。

## 上一轮（v3.4.31，本地交付：中性框染上主题色＋周次一键清除）

- 当前版本：3.4.31 / versionCode 151。
- 用户反馈"搜索框和上午/下午/晚上那一行的框泛绿"。定位到根因是中性框令牌 `surfaceVariant`：浅色 `#EDEFF0`、深色 `#232628` 自带冷绿偏移，且节次分组行另有一份硬编码冷灰（`#F0F1F2`／`#17191B`）。
- 改法：基底换成无色相的 `NeutralField #F2F2F2`／`DarkNeutralField #262626`，再按 `FIELD_TINT_LIGHT 0.45`／`FIELD_TINT_DARK 0.35` 混向该主题色的**容器色**；节次分组行删掉自带底色，改用同一令牌。15 处中性框（搜索框、选项块、分组底）一次全部跟随主题色。
- 为什么用容器色而不是 primary 叠加：同样对比度预算下，容器色混色的可见色相约为 primary 低透明度叠加的两倍（primary 叠加要到 8–10% 才看得出来，但那会把框上文字压到 4.5:1 以下）。
- 对比度实测：框上标签与占位文字（`onSurfaceVariant`）在八套主题色、深浅两端都 ≥4.5:1，浅色最差 4.67、深色最差 5.29，由新增 JVM 用例锁住；另一条用例要求八套色下的中性框两两可辨、且仍比纯白内容面暗。
- 课程编辑的上课周次新增"清除"芯片：与全学期／单周／双周同一行、同样式、同 72×40dp，`selected = selectedWeeks.isEmpty()`，点击 `selectWeeks(emptySet())`；文案入 `strings.xml`（`edit_weeks_clear`）。空选保存仍被 `edit_error_weeks_invalid` 拦下，符合"空选不得回退为全学期"的既有不变量。
- 同类问题复查：业务代码里已无其它固定中性填充（`Color(0x...)` 字面量只剩 1 处主题色选项的勾选墨色，本就该是墨色）；课表与月视图所有强调位都取自 `MaterialTheme.colorScheme.primary`；描边与正文墨色刻意保持无色相，理由：1px 描边跟着染色只会让整页显脏，且这些值此前已按肉眼不可辨的 1–3/255 偏移保留。
- 踩到的坑（记下来避免重复）：① 横向滚动行里的芯片，`performScrollTo()` 之后再去点另一个节点会让目标滚出屏幕（bounds 出现负坐标 x=-247），合成点击静默落空——点击断言留在 `totalWeeks=4` 的 `CourseEditorWeeksTest`，`RevisionVisualTest` 里只做同行/等高布局断言；② `createComposeRule` 的 `setContent` 每个用例只能调用一次，八套主题色要在同一次组合里各套一层 `JaySayTheme` 逐层取回 `ColorScheme`；③ 编辑过程中一次 Edit 误删了"全学期"芯片，靠复查 `git diff` 发现并补回——重签后的 APK SHA-256 与首次签名完全一致，反证最终源码与首次构建逐字节相同。
- 最终验证：193 项 JVM 与 114 项 API 34 设备端测试全部通过且无跳过；Release Lint 0 错误／30 警告／1 提示（与基线一致）；Release 构建、原证书签名校验通过，签名包覆盖安装冷启动正常，设备核对 versionName 3.4.31、versionCode 151，安装包 2,263,394 字节，SHA-256 `8BA3FA137DCD9F7E86D46B34588F1B6E05D980FBA881CD325DF82FD7F47C6C4B`。
- 视觉证据：`交付记录/v3.4.31-主题色浅染与周次清除/` —— 深色＋品红设置页（搜索框泛品红）、浅色＋紫罗兰周视图（分组带泛紫）、默认青绿设置页与周视图（淡薄荷）、真机冷启动截图。
- 数据格式仍为 schemaVersion 4，包名与升级签名不变，可从 v3.4.x 直接覆盖升级。已公开脱敏发布：GitHub Release `v3.4.31`（标签指向 `f2f2384`，源码与签名 APK 均已上传，上传后 GitHub 服务端回算的 APK SHA-256 与本地逐字节一致）。

## 上一轮（v3.4.30，本地交付：清除主题色的最后几处青绿残留）

- 当前版本：3.4.30 / versionCode 150。
- 深色模式的 `onPrimary`／`onSecondary`／`onTertiary` 此前是八套主题色共用的一个青绿近黑（`#00332C`），换色后按钮与开关上的文字仍压着一层绿底；现在 `AccentPalette` 每套颜色自带同色相近黑，青绿保持原值逐位不变，默认观感不受影响。
- 桌面小组件：集合服务被系统单独拉起、没拿到 Provider 下发色值时，自己读偏好按同一规则换算强调色，不再停在布局资源里的默认青绿；删掉从未被调用的 `WidgetAccent.fallbackTextColor`。
- 上课提醒：通知此前完全没下发颜色（部分系统一律用默认 teal），现按用户所选主题色 `setColor`；通知渠道 `setLightColor` 同步跟随，且换色后就地更新已存在的渠道，不重建、不丢用户设置。
- 复核收口：全量检索确认业务代码已无固定品牌色，课表与月视图的强调位（周次切换、节次分组、今日高亮、月视图日期）都取自 `MaterialTheme.colorScheme.primary`；课程卡片 24 色按设计保持独立，不随主题色变化（用户确认）。
- 新增契约用例：JVM 侧 3 项（深色文字对自身 primary 对比度 ≥ 4.5:1、非默认主题色不得沿用青绿且八色互不相同、通知色逐色可辨且青绿端逐值不变）；设备侧 2 项（同一次组合内套八层 `JaySayTheme` 逐层取回 `ColorScheme` 验证接线，以及深色＋品红设置页取证）。
- 中途教训：最初想用像素断言证明界面上不再出现旧青绿，但周视图根本没有主色填充的表面，断言必然找不到目标色；改为直接读取 `ColorScheme` 验证接线，另配截图作视觉取证。另注意 `createComposeRule` 的 `setContent` 每个用例只能调用一次。
- 最终验证：191 项 JVM 与 112 项 API 34 设备端测试全部通过且无跳过；Release Lint 0 错误／30 警告／1 提示（与 v3.4.29 基线一致）；Release 构建、原证书签名校验通过，签名包覆盖安装冷启动正常，设备核对 versionName 3.4.30、versionCode 150，安装包 2,263,394 字节，SHA-256 `AADEECB377656D804454A88B92DDD278E03E369A5CED82625B90D6DDCF15B516`。
- 视觉证据：深色＋品红设置页与本轮全部渲染截图在 `交付记录/v3.4.30-主题色残留/`。
- 数据格式仍为 schemaVersion 4，包名与升级签名不变，可从 v3.4.x 直接覆盖升级。本轮仅本地交付，未公开发布。

## 上一轮（v3.4.29，本地交付：时间段模式、主题色、毛玻璃小组件与两处布局）

- 当前版本：3.4.29 / versionCode 149。
- 通用设置新增“不显示上课时间段”：左侧节次栏只显示节数，栏位 46/50/64dp → 32/34/40dp，省下的宽度给课程列。
- 通用设置新增“主题色”：八种强调色，青绿为默认且与 v3.4.28 品牌色逐值一致；浅深色各一套容器与文字，调色板由 JVM 用例守住“容器/文字对比度 ≥ 4.5:1、primary 对底色 ≥ 3:1”。
- 新增毛玻璃材质小组件：与实体版共用全部数据与渲染逻辑，只切换布局与材质；两个变体的存在性、刷新与“是否已添加小组件”判断统一走 widget 包入口。
- 课表管理页第一张卡片与顶栏间距改为与卡片间距一致（各 5dp，合计 10dp）。
- 停课周改为等宽网格：列数按可用宽度自适应并保住 44dp 触碰下限，横竖间距统一，选中态主色填充。
- 数据格式仍为 schemaVersion 4（新增偏好都有默认值），包名与升级签名不变。
- 最终验证：185 项 JVM 与 107 项 API 34 设备端测试全部通过且无跳过（新增主题色调色板对比度、小组件变体布局一致性、时间段模式三组用例）；Release Lint 0 错误／30 警告／1 提示；Release 构建、原证书签名校验与签名包覆盖安装冷启动通过，设备核对 versionName 3.4.29、versionCode 149，安装包 2,263,394 字节，SHA-256 `D8671E156403B7336FF6361ACCF8C19F5FCC0E35708D9E709D9B22FACE1ACFD7`。
- 视觉证据：周视图（不显示时间段）、设置页（外观模式＋八色主题色）、学期安排（停课周网格）截图在 `交付记录/v3.4.29-新功能/`。
- 复核打磨：节次分组标签改走 colorScheme（此前固定青绿）；两个小组件的强调色元素（星期徽标、今日/明日标题、条目时间）随主题色下发，徽标底色改中性；偏好变化即刷新小组件；设置页两项去掉小字说明；不显示时间段的栏位重做为“只有节数”，宽度 26/26/30dp。
- 主题色全量复核：逐文件核对“会随主题色变的颜色”与“固定颜色”。应用代码里已无裸品牌常量引用（区分大小写全量检索为空），全部品牌位都走 `colorScheme`；剩余字面量只有课程卡片配色（设计上不跟随）、中性地色与错误色。中性灰底/描边（浅色 `surfaceVariant`、`outline`、`outlineVariant`、节次分组底色、小组件边框／条目底／分隔线）改为不带色相的中性灰，换色后不再残留绿意；正文墨色与次要文字仅 1–3/255 的绿偏，肉眼不可辨，保持原值以维持既有对比度。
- 复核验证：188 项 JVM 与 110 项 API 34 设备端测试全绿（新增小组件取色 3 项 JVM、2 项设备用例，以及紫罗兰主题色周视图截图）；安装包 2,263,394 字节，SHA-256 `87BC0DF0514E645558D654EE59ED161A771A65C1EFB3A1B1E2FF484217ECD1D4`。

## 本轮（v3.4.28，本地交付：统一界面与动效）

- 当前版本：3.4.28 / versionCode 148。
- 参考 Emil Kowalski 的 Apple Design / animate 原则，统一全应用共用控件、顶栏、菜单、表单和弹层；消除默认 Material 涟漪、色调叠加、胶囊按钮与缺口输入框。
- 底部面板动作等待收回且防止重复提交；居中弹窗使用对称窗口进出；详情下拉改为直接跟手，回位才运行弹簧。
- 保留课程卡片颜色、自定义背景、Hero 配对返回、三档保存/删除范围与 schemaVersion 4。
- 复核修复：面板确认动作改为不可取消地等待收起后执行（宿主提前销毁不再吞掉删除/恢复/导入）；详情页下拉手势不再因父级重组被重置。两条回归用例在修复前均复现失败。
- 定稿打磨：下拉阈值回调到 v3.4.27 手感（88dp／300dp·s⁻¹）；单选未选中补外环（截图见 交付记录/v3.4.28-界面动效/settings-radio.png）；点课表名补按压反馈；日历与时间面板的中文字面量全部移入 strings.xml。
- 最终验证（独立复跑）：178 项 JVM 单元测试与 94 项 API 34 设备端测试全部通过且无跳过；另在关闭系统动画（window/transition/animator scale = 0）后复跑 28 项动画敏感用例全部通过。浅深色编辑器、设置、详情、日/周/月视图及学期安排截图已检查，并捕获编辑弹窗退出中间帧确认窗口动画实际生效。
- Release Lint：0 错误、30 警告、1 提示；Release 构建、原证书签名验证及签名 APK 覆盖安装/冷启动均通过；安装后核对 versionName 3.4.28、versionCode 148。安装包 2,254,866 字节，SHA-256 `C2BB8A399075680F43CF560A9A3CE417BA4B2BC8C4029AFA822AD26693662F00`。本轮仅本地交付，未公开发布。

## 本轮（v3.4.27，本地交付：删除同样遵循三档编辑范围）

- 当前版本：3.4.27 / versionCode 147。
- 编辑器删除按钮与确认文案随保存范围变化：删除本周／删除本周起（本周及以后）／删除全部；删除动作与保存使用同一个 scope，不再固定成“只删本周”。
- 数据层新增 `CourseSeriesOperations.deleteFromWeekOnward`：只摘除该系列第 N 周及以后的周次，旧于第 N 周的记录原样保留，记录被摘空则整条移除；定向撤销可完整还原。
- 回归：范围删除 JVM 用例（拆周记录、跨系列隔离、锚点之后整门课、撤销还原）、编辑器三档删除标签与回传范围用例、删除文案不裁切用例，以及范围删除的真实落盘用例。
- 其它课程编辑入口核对：新增课程没有删除入口；详情页“从本周移除课程”是单次移除的独立入口，文案已写明只影响该周；保存与删除共用同一范围定义。
- 最终验证：178 项 JVM 与 85 项 API 34 设备端测试全部通过且无跳过；Release Lint 无错误，Release 构建、签名校验与签名包安装启动通过；已公开脱敏发布 GitHub Release v3.4.27。

## 本轮（v3.4.26，本地交付：日程编辑范围定位修复）

- 当前版本：3.4.26 / versionCode 146。
- 日程列表点击课程时保留该条日程的实际周次，编辑“应用到本周及以后周次”由该周作为起点，避免误用应用当前周。
- 新增日程点击周次回归断言；待完成完整构建、签名和安装核验后交付。

## 本轮（v3.4.25，本地交付：现有代码等价优化）

- 当前版本：3.4.25 / versionCode 145。
- 以 v3.4.24 为基线，保留三档 CourseEditScope、仅移动这一次课以及保留目标周原课的语义。
- 日程、日历导出和提醒按批次建立星期/日期索引；日程按天排序，移除整个学期实例的重复排序与分组。
- 索引无全局状态，不跨写入缓存；变更课程后新建索引反映新结果。验证说明见 `docs/OPTIMIZATION_MATRIX_2026-09-20-v3.4.25.md`。
- 最终验证：173 项 JVM 与 80 项 API 34 设备端测试全部通过且无跳过；Release Lint 无错误，构建、签名校验、最终 APK 覆盖安装与启动通过。

## 本轮（v3.4.24，本地交付：新增“应用到本周及以后周次”）

- 当前版本：3.4.24 / versionCode 144。
- 课程编辑新增范围开关“应用到本周及以后周次”，位于“应用到全部周”下方、样式一致：只改写被编辑那一周及其后的周次，早于该周的周次完全不动。
- 两个范围开关互斥（共用同一范围状态）；默认仍是“只改被编辑的这一周”。
- 保存范围由布尔升级为三档枚举 `CourseEditScope`（CURRENT_WEEK / FROM_CURRENT_WEEK / ALL_WEEKS），删除路径仍按“是否全部周”处理。
- 回归：新增数据层范围用例、编辑器互斥用例，以及真实样本“从中间某一周起改到周六”的端到端用例。
- 脱敏发布准备：移除源码与文档里的真实课名、真实文件名与本机路径，真实数据回归改为按属性选课。

## 上一轮（v3.4.23，本地交付：调课语义修正）

- 当前版本：3.4.23 / versionCode 143。
- 调课（把第 1 周的课改到第 2 周）不再接管目标周：只让这一次课离开第 1 周，其它记录一律不动，第 2 周原本那一节保留并与调过来的这一次课并存。
- 周次状态文字改为“课程当前所在：第 N 周”。
- 真实课表回归（仅本机有样本时运行）：真实样本解析正常；真实编辑器完成调课后，目标周同时存在原有那节与调入的这一次课，来源周清空。

## 上一轮（v3.4.22，本地交付：这一次课语义与导入按名同一门课）

- 当前版本：3.4.22 / versionCode 142。
- 保存语义按用户口述重做：关闭“应用到全部周”时，编辑只作用于被编辑的这一周这一次课；周次属于这一次课——不动周次＝只改本周，改周次＝把这一次课整体挪到所选周次（第 1 周 → 第 2 周是位移，不删除、不重复）。
- `CourseSeriesOperations.replaceCurrentWeekInstance` 承担该路径；`replaceWeek` 已删除（被它包含）。
- 周次区域同时显示课程排课周次与“本次编辑：第 N 周”。
- 导入识别与系列归一按课名确认同一门课（课名 + 上课时段），修复“同一门课在不同周次各自为政、应用到全部周改不全”的问题。
- 回归：168 项 JVM、API 34 UI 全量通过；整套 UI 运行前清空模拟器数据。

## 上一轮（v3.4.21，本地交付：拆周定位）

- 详情页/编辑器改为按“系列 + 具体记录”还原，修复其他周点进去显示成别周那一条。
- v3.4.20 的“取消勾选当前周＝只从这一周移除”与 v3.4.21 的“周次改动重写整组”均已被 v3.4.22 的“这一次课”语义取代。
## 上一轮（v3.4.17，代码与性能整理）

在 v3.4.16 功能与视觉状态上做等价优化：课程按星期预分组，周/月日期解析避免反复扫描整表；移除周分页中的重复搜索和常规课程复制；课程稳定键改为实例级缓存；搜索、日期例外、校历计数和当前时间线减少临时集合与字符串分配；月视图直接复用主屏配色映射。数据格式与交互行为不变，验证记录见 `docs/OPTIMIZATION_MATRIX_2026-09-07-v3.4.17.md`。

- 当前版本：3.4.18 / versionCode 138。

## 历史（v3.4.16，本地交付：自定义配色与界面修复）

基于上一轮界面专项修改，版本递增为 3.4.16 / versionCode 136，签名交付。本轮修复自定义课程配色在网格、月视图和详情页的映射链路，并保持界面专项修复，逐项证据见 `docs/OPTIMIZATION_MATRIX_2026-09-07-v3.4.16.md`。

- 当前版本：3.4.16 / versionCode 136。

- **功能键对齐**：日视图星期条选中态改内缩胶囊、今日圆点锚定文字下方；顶栏功能键统一 44dp；窄屏摘要行定高居中。
- **毛玻璃课程卡**：恢复 3.4.12 透明背景层次；浅色使用平面透明填充，深色增强三段渐变与压暗；自定义壁纸 blur(14dp)（Android 12+）。
- **设置页与交互收敛**：移除服务状态/提醒恢复板块及周视图精简卡片开关；顶栏定位按钮按周次水平动画显隐；分页滑动参数优化；月视图显示课程名与节数；新增/编辑课程共用可点击周次/节次选择器；弹出层入退场方向对称。
- 161 项 JVM 测试、Release Lint 0 错误与 Release 构建通过；Android UI 回归 60/61，通过项覆盖新增交互，剩余 1 项为连续持久化数据下旧回归脚本超时。

## 上一轮（v3.4.13，本地交付）

- 当前版本：3.4.13 / versionCode 133。
- 保存预览分离、请求序号门控、月视图实测字体布局、日视图教室与时间层级、独立今日摘要、Hero 几何与速度续接、真实服务状态与按需基准模块。
- 本轮验证与限制以 `docs/OPTIMIZATION_MATRIX_2026-09-06.md` 为准；下方测试数量均为对应历史版本记录。

## 历史（2026-09-05，v3.4.12：可读性、稳定性与效率优化）

基于 main 分支 v3.4.11 提交 cb0d186 修改，版本递增为 3.4.12 / versionCode 132，签名交付并发布 GitHub Release。逐项证据与状态见 `docs/OPTIMIZATION_MATRIX_2026-09-05.md`。

- **课程卡片对比度体系重写**：文字色改为按“实际渲染最不利背景”以最小混色动态派生（标题 5.5:1、次级 4.5:1），深色渐变高光亮度封顶使白字仍达标；测试改为从渲染真相函数（courseCardFillStops/courseCardUnderlays）独立合成，覆盖浅/深色 × 自定义背景遮罩开/关 × 全部 48 预设色。
- **跨午夜日期状态**：新增 `util/TodayState.kt`（可注入时钟 + ON_RESUME 校准 + 系统日期/时区广播），月视图、主屏、日视图、日程列表接入；只更新今日高亮与派生摘要，不驱动导航。
- **Hero 详情转场中断续接**：飞行进度实时登记，返回/重入/旋转从当前在途进度续接，不再先跳端点再起飞；种子逻辑有 JVM 测试。
- **周视图信息层级**：字号按实际列宽 ÷ 系统字体缩放分档（下限 9sp/8sp，废除 7sp），放不下先减信息（教师进详情）再缩字，省略号替代 Clip；新增“周视图精简课程卡片”偏好（默认关闭，保持旧习惯）。
- **月视图**：日期数字 11sp；课程行文字改用中性单元格背景派色（不再用圆点底色派生）；矮行按“先农历后课程名”降级为“N 门课”计数，停课/节假日永不隐藏。
- **顶栏**：紧凑宽度导入收进更多菜单（空课表仍保留明显导入按钮）；浏览非今日日期时“回到今天”直达；搜索框展开即持焦。
- **视觉与动效**：普通课程阴影降低（深 3dp/浅 1.5dp），在上课 8dp + 品牌描边强化；卡片圆角归入 AppShapes 令牌。
- **性能**：课程配色映射一次性构建（O(n²)→O(n)）；视图模式切换即时更新 UI、写入移入后台且不再产生无意义课程历史快照（失败时回滚展示状态）；Macrobenchmark 脚手架与 benchmark 变体就绪（无网络/真机，未取得数值）。
- **拆分**：主屏静态区块（星期条/日期表头/进度标尺/校历提示条/空课表）提取为 `ui/screen/CourseTableSections.kt`，行为不变。

本次验证（命令与原始输出见工作区日志）：
- 2026-09-05 `gradlew :app:testDebugUnitTest --rerun-tasks`：基线 138 项 0 失败；改动后 154 项 0 失败（含新增对比度矩阵、TodayState、Hero 种子、视图模式免快照回归）。
- 2026-09-05 `gradlew :app:connectedDebugAndroidTest`（testavd API 34 模拟器，320dp 窄屏）：最终代码状态单次完整运行 51 项 0 失败（过程：首跑 49/51 → 更新 2 项顶栏契约断言 → 修复宽屏定位按钮重复 → 清理注入数据后全量绿跑）。
- 2026-09-05 视觉验证：320dp 浅/深色周/日/月视图 + 菜单共 11 张截图（`visual-check/2026-09-05/`），使用完全虚构课表数据。
- 2026-09-05 `gradlew :app:lintRelease :app:assembleRelease`：见优化清单矩阵结果行。

## 上一轮（v3.4.0–v3.4.11）：日视图导航根治与视觉统一

- v3.4.0–v3.4.2（内部测试）：共享元素课程详情转场重做、真实学校 Excel 导入回归、小组件重写；Hero 转场改为手动 overlay 方案。
- v3.4.4–v3.4.6：定位到今天按日期令牌钳制学期范围；单一日期源重构；顶栏遮挡回退修复。
- v3.4.7–v3.4.9：单手势一页的甩动上限、落定回写基线化；日视图重做为 DayViewController + DaySchedulePager（页码为唯一事实来源、可中断导航）；浅色主题统一纯白；开学日期与节次时间改为应用内自绘面板。
- v3.4.10：根治全视图翻页乱跳（日视图周次回写只在 DAY 分支激活、日/周收集器以启动基线判断真实翻页、月锚点换学期才重建）；日视图翻页共享滚动位置；开学日期保存所选原日期并新增年份快速选择条。
- v3.4.11：深色课程卡片三段式渐变加强；翻周进度条重设计为渐变胶囊 + 当前周光点。
- v3.4.11 最终优化：Release 交付包保持约 2.30 MB；日视图取消视口外重型页面预加载，顶部日期改为跟随当前页即时更新，并减少单日网格无效分组重组；时间轮与设置页交互尺寸、无障碍语义统一。
- v3.4.11（versionCode 131）经用户真机实测确认后发布 GitHub Release。
- 本地验证：138 项 JVM 测试、49 项 API 34 UI 测试、Lint、Release 构建全部通过。

## 上一轮（v3.2.4–v3.2.6）：视图翻页体系与日视图打磨

- v3.2.4：日视图左右滑动按天翻页（跨周自动衔接）；月视图按月翻页，头部显示年月与本月节数；返回操作分流（月视图点日期进入日视图后返回回月视图）；月课程统计改为按节次计数。
- v3.2.5：日视图星期导航增加“今日”标识（品牌色加粗 + 圆点）；日视图翻页范围限制在学期日期内。
- v3.2.6：修复日视图滑动后顶部导航不跟随的竞态（以“双方确认日期令牌”解耦回写与回正）。
- JVM 136 项、API 34 UI 38 项、Release Lint 0 错误全部通过。

## 上一轮（v3.2.3）：主题精简与课表收尾

- 移除"跟随系统取色"开关与相关偏好字段：主题固定使用内置青绿配色（浅/深双模式不变），旧数据中的该字段被安全忽略。
- 移除周视图/五天视图/单日视图底部的 48dp 收尾空隙：3.2.1/3.2.2 时间线重设计后不再需要额外滚动余量。
- 数据格式向后兼容；JVM 136 项、API 34 UI 35 项、Release Lint 0 错误全部通过。
- 版本 3.2.3（versionCode 115）已签名交付并发布 GitHub Release（用户确认后发布）。

## 历史（v3.2.0）：十项稳定性与体积优化

- 已完成十项优化：Excel 兼容性与 SAX 流式解析、导入竞态/错误分层、`.xls` 体积取舍、历史快照合并、UI 结构拆分、更新检查限流、无障碍大字体回归及小组件跨日/时区回归。
- 旧周视图小组件已移除，仅保留 `CourseWidgetProvider`；`.xlsx` 不重新引入 POI OOXML，Release 包保持约 2.30 MB。
- 逐项证据与验收结果见 `docs/OPTIMIZATION_MATRIX.md`（v3.2.0 交付说明存于本机交付记录，不随仓库发布）。

## 历史（v2.18.2）：下载 Excel 导入模板

- “数据备份与恢复”板块新增“下载 Excel 导入模板”，将内置空白课表模板保存到用户选择的位置。
- 模板随安装包内置（`app/src/main/assets/import_template.xlsx`），不依赖网络，帮助用户自行制作 Excel 导入文件。

## 上一轮（v2.18.1）：学期安排交互补全与背景遮罩控制

- 课表校历提示条可直接进入学期安排，并按进入来源正确返回。
- 具体日期安排支持原位编辑，添加按钮与周标签统一；保存保留原记录 ID，不产生重复。
- 自定义背景可读遮罩可由用户开关，旧设置与旧备份默认开启，保持升级后的原显示效果。
- 320×640 模拟器人工复核添加入口、编辑弹窗、课表直达提示条和遮罩设置布局。

## v2.18.0 基线：学期安排、可见状态、防回归与结构优化

- “学期安排”统一管理停课周、周标签与具体日期安排；设置即时保存，整个学期均可滚动选择。
- 停课周与搜索空结果仍保留课表横向切周手势；课表和小组件都会解释周标签、停课与日期调整状态。
- 新增 `AcademicCalendarStatusResolver`，由课表和小组件共用校历展示语义，避免不同入口各自计算后产生偏差。
- 新增三种视图、深浅色、自定义背景和紧凑屏视觉契约，并修复单日课程名末端亚像素裁切。
- Android 12+ 小组件改用 `RemoteCollectionItems`，Android 8–11 保留旧服务；条目布局与稳定 ID 共用。
- 提醒恢复广播增加事件白名单，移除厂商检测私有 API 反射；动态快捷方式增加匿名使用上报。
- `CourseTableScreen.kt` 从 1093 行降至约 667 行，网格/卡片拆到 `ScheduleGrid.kt`；小组件解析与页面返回规则也分别拆分。
- 新增 JDK 17 构建预检，发布审计会校验版本、SDK、Gradle 与文档同步。

## 版本与安全基线

- 当前开发分支：main；离线导入原生引擎设计见 `docs/OFFLINE_IMPORT.md`。
- 当前公开发布：3.4.53 / versionCode 173（GitHub Release）。
- 当前本地交付：3.4.53 / versionCode 173（签名 APK 与 SHA-256 已写入本地 `交付成品/`）。
- 历史发布：v3.0.0、v3.1.0–v3.1.2、v3.2.0–v3.2.6、v3.3.2、v3.4.11、v3.4.12、v3.4.27、v3.4.31、v3.4.32、v3.4.36、v3.4.37、v3.4.38、v3.4.39、v3.4.40、v3.4.41、v3.4.50、v3.4.52、v3.4.53。
- 数据格式未变化：tables/preferences 仍 schemaVersion 4，可从 v2.17.1 直接覆盖升级。

## 自动化测试基线

- 本轮 5 项 Rust 单元测试与 295 项 JVM/JNI 测试全部通过（0 失败、0 错误、0 跳过）。Android UI 测试包已编译，设备端自动化测试未运行。
- Release Lint 无错误；剩余提示为版本升级建议和状态装箱提示等非阻断项。
- Debug APK 与 R8 压缩的 Release APK 均需在最终签名交付前重新生成并校验。
- 普通推送：JVM 测试、Lint、Debug 构建和 Release 构建。
- 拉取请求、手动触发和每周计划：在上述检查之外运行 API 34 UI 测试。
- 每周计划或手动勾选完整旧版矩阵：额外运行 API 26/29 UI 测试。
- 发布前必须在本地 API 34 模拟器运行完整 UI 回归；GitHub 托管模拟器偶发启动超时，不能代替本地最终验证。

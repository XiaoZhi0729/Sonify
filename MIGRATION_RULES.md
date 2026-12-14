# Sonify 液态玻璃迁移规范（Backdrop → Glasmio 0.1.6）

> **目标库**：`io.github.neoruaa.glasmio:glasmio-ui:0.1.6`（Maven Central 预编译 AAR；本地源码 `D:\adxm\Glasmio-0.1.6` 仅作查阅）  
> **生效范围**：`d:\adxm\FlamingoSank\FlamingoSank` 分支 `feat/migrate-glasmio`（基于 `master@7ea742c`）  
> **最后更新**：2026-12-13（D1~D7 已全部拍板，Phase 0 启动）

---

## 一、防失忆强制流程（每次操作前必读）

1. **改前必读**：每次修改新文件前，必须先重新读取本文件（`MIGRATION_RULES.md`）和 `MIGRATION_TODO.md`，禁止仅凭对话记忆写代码。
2. **小步快跑 + 节点提交**：每完成 **1~2 个文件** 并验证编译通过（`.\gradlew.bat :app:compileDebugKotlin` 或 `:app:assembleDebug` + 相关单测）后，立刻更新 `MIGRATION_TODO.md` 打钩，并执行一次 `git commit` 保存节点（**严禁 `git add .`**，只显式暂存本次迁移文件）。
3. **断点恢复**：如中途发生上下文压缩或重置，优先读取 `MIGRATION_RULES.md` + `MIGRATION_TODO.md` + `git log -5`，直接从第一个未勾选条目继续，**禁止重复扫描全仓**。
4. **文档同步**：任何新发现的坑点、API 适配约定或用户拍板的设计决策，必须立即补写进本文件对应章节。

---

## 二、已拍板决策清单（D1~D7 全部确认）

| 编号 | 决策项 | 当前状态 | 正式方案 |
| --- | --- | --- | --- |
| D1 | **`minSdk` 策略** | `[已确认]` | 直接将 `app/build.gradle` 的 `minSdk` 升级到 **31**（Android 12）。 |
| D2 | **Glasmio 引入方式** | `[已确认]` | 使用 Maven Central 的 **`io.github.neoruaa.glasmio:glasmio-ui:0.1.6`** 预编译 AAR；本地 `D:\adxm\Glasmio-0.1.6` 仅作源码查阅，不走本地源码联编。 |
| D3 | **引入的模块范围** | `[已确认]` | **只引入 `glasmio-ui:0.1.6`**（传递引入 `glasmio-glass`、`glasmio-core`、`glasmio-icons`），不引入 `glasmio-scaffold`，保留现有 `CirroNavHost` 与 `Title` 导航骨架。 |
| D4 | **工作区基线 & `:liquid_menu_core`** | `[已确认]` | 基于干净的 `master@7ea742c` 直接切出 `feat/migrate-glasmio` 分支（无需备份分支/stash）；下拉菜单与旧 backdrop 交互已收敛至 `SonifyBackdropBridge.kt`，**Phase 2** 统一将 `:liquid_menu_core` 与 `SonifyBackdropBridge.kt` 切到 `glasmio-ui:0.1.6` 并移除本地 `:liquid_menu_core` 模块。 |
| D5 | **材质调节口径** | `[已确认]` | 玻璃调节对齐 Glasmio 原生 **`GlassAppearance.glassDiffusion`**（`0f..1f` 扩散度调节，Clear ↔ Tinted），不再强留旧的 `0..2x` 自由模糊倍率；在 `YosMusicTheme` 中将配置映射进 `GlassAppearance(glassDiffusion = ...)`。 |
| D6 | **图标体系** | `[已确认]` | 保留 Sonify 现有矢量 / Drawable 图标，通过组件内容插槽或 `GlasmioIconResolver` 适配，本次不切换 SF Symbols。 |
| D7 | **底栏组件策略** | `[已修订→见 D9]` | 原方案已由 D9 升级为三端自适应 1:1 对齐 Glasmio Demo，且去除底栏与迷你播放器的专辑页取色染色。 |
| D8 | **1:1 复刻 Glasmio 原生样式与级联下拉动效** | `[已确认]` | Glasmio 0.1.6 已自带完整 iOS 27 光学、描边、投影与交互参数。**全面移除旧 Backdrop 时代的手工描边、手工 `BlurMaskFilter` 投影、外层 `.clip(CircleShape)`（避免裁断原生 `navigationGlassBoxShadow`）、旧 `InteractiveHighlight` 与全站按钮/底栏/迷你条染色（`LocalTitleBarAccentTint` / `tintColorProvider`）**：顶栏圆钮 1:1 复刻 `GlasmioIconButton` / `GlassSurface`（含原生 `navigationGlassBoxShadow`、`io.github.neoruaa.glasmio.glass.InteractiveHighlight`、`applyGlassDragScale(nativeButtonLift = true, allowPressOvershoot = true)` 与 `nativeNavigationFlex` 弹簧，收起态菜单钮同样直传 `layerBlock` 进 `navigationGlassBackground`）；一级下拉菜单 1:1 对齐 `IosMenus.kt` + `MenuDragTargets.kt` + `MenuPanelMotion.kt`（单一平滑滑动的高亮矩形 `ContinuousRoundedRectangle`、`SelectionBoundsSpring 0.12s`、`SelectionFadeSpring 0.30s`、`White@12% / #767680@12%`、`SegmentFrequentTick` 触觉、500ms 悬停自动展开二级与弹性面板拉伸）；二级下拉菜单 1:1 复刻 `IosCascadingMenu.kt` 完整动效（四组 UIKit 弹簧、父面板绕顶中缩至 `0.97` / 淡至 `0.5`、触发行原位淡出并长出 `32.dp` 二级玻璃卡、`FontWeight 500→700` + 箭头 `0°→90°` 旋转），并加严格高度上限（≤360dp / ≤58% 视口）与无 `graphicsLayer` 污染的静止坐标采集和防底栏回弹修正；对话框对齐 `IosAlerts.kt`（`rememberSettledBackdrop` + 原生 `InteractiveHighlight`）。 |
| D9 | **三端自适应导航（1:1 对齐 Glasmio Demo）** | `[已确认]` | 通过 `LocalGlasmioIconResolver` 接入 Sonify 现有 `ic_uitabbar_*` 矢量图标，直接复用 `glasmio-ui:0.1.6` 内置的 `GlasmioNavigationBar` / `BottomNavigationContact` / `GlasmioTabBar` / `GlasmioSidebar` / `GlasmioSidebarMorphSurface`（无需引入 `glasmio-scaffold` 避开 `miuix` / `navigation3` 依赖冲突），并彻底移除底栏与迷你播放器的详情页取色染色：① **手机竖屏**（`sw < 600dp` 且竖屏）：采用 1:1 Demo `BottomNavigationContact` + `GlasmioNavigationBar` + `FloatingNavigationControl`，默认保持整条合并胶囊（支持在底栏设置里切换分离搜索圆钮），滚动收缩时由 Glasmio 原生液态融合桥平滑拉丝分离为左圆钮 + 居中 43dp 迷你播放器 + 右搜索圆钮；② **手机横屏**（`sw < 600dp` 且横屏）：取消旧版左右分栏，保持居中上下叠放（迷你播放器在上、底栏在下），底栏切换为横排紧凑胶囊（图标在左、文字在右，46dp 高度）；③ **平板**（`sw >= 600dp`）：1:1 复刻 Demo 顶部居中 `GlasmioTabBar` 胶囊 + 左侧 `GlasmioSidebar` 玻璃分栏（含 `_UITabMorphTransition` 两段变形、`crossBlurWhenMorphing` 与 `rememberSidebarBackgroundExtensionBackdrop` 背景延展），展开侧栏时主页面与迷你播放器平滑右移分栏，全屏播放页覆盖双栏展开。 |

---

## 三、构建与依赖约束

1. **包冲突红线（`com.kyant.capsule`）**：
   - `glasmio-core:0.1.6` 通过 `api("io.github.kyant0:capsule:2.1.3")` 暴露 `com.kyant.capsule.*`。
   - **引入 Glasmio 的同一批次，必须删除 `app/src/main/java/com/kyant/capsule/` 全部 16 个源码文件**，否则编译必然报 Duplicate Class。
   - 同时检查 `MochiPrimitives.kt`、`ListenTogether*.kt`、`SearchPage.kt` 等文件对 `ContinuousCapsule`、`G1Continuity`、`toPath` 的引用与 `capsule:2.1.3` 的兼容性。
2. **形状库版本（`com.kyant.shapes`）**：
   - `glasmio-glass:0.1.6` 通过 `api("io.github.kyant0:shapes:1.2.1")` 传递形状库；已移除 `app/build.gradle` 中旧的 `io.github.kyant0:shapes:1.0.0`。
   - **实测 `shapes:1.2.1` 签名变更**：`RoundedRectangularShape.cornerRadii(...)` 已替换为 `corners(size, direction, density)`（返回 `.topLeft/.topRight/.bottomRight/.bottomLeft`）；`Capsule` 变为类构造 `Capsule()`（不再是伴生对象）。
3. **JVM、内存与 Compose 版本对齐**：
   - Glasmio 0.1.6 传递引入 `compose-bom:2026.09.00`、`foundation:1.12.1`、`activity-compose:1.13.0`；在当前 `compileOptions = VERSION_11` + Kotlin `2.4.20` 下实测与全仓第三方库零冲突通过。
   - **JVM 单测 JDK 版本注意**：本机默认 `JAVA_HOME` 为 JDK 17（Gradle 与 `jlink` 均需使用默认 JDK 17，不要切换至缺少 `jlink.exe` 的 `jbr_jcef-21.0.10`）。Glasmio AAR（及传递的 `capsule:2.1.3`）为 Java 21（classfile v65）编译，Android APK 经 D8 转译无碍，但纯逻辑单测应避免在默认 JDK 17 下触发文件 `<clinit>` 直接类加载 Glasmio/`capsule` 类（例如避免在被单测文件内放顶层 `val ... = ContinuousRoundedRectangle(...)`，如 `SearchPage.kt:2617`，Phase 5.3 顺手拆出/惰性化）。
   - **内存约束**：首次全量编译含 Glasmio 与 Compose 1.12.1 会超出原 `1536m` 堆上限，已将 `gradle.properties` 中 `kotlin.daemon.jvmargs` 提升至 `-Xmx2560m`。
4. **可同步清理的死依赖**：
   - `dev.chrisbanes.haze:haze*:2.1.0`（全仓 Kotlin 代码 0 引用）。
   - 迁移完成后删除 `app/src/main/java/com/kyant/backdrop/`（41 main + 2 test）、`:liquid_menu_core` 模块、以及不再需要的 `org.jetbrains:annotations:26.1.0`。
5. **绞杀者共存策略（过渡期）**：
   - `com.kyant.backdrop.*` 与 `io.github.neoruaa.glasmio.glass.render.*` 包名不冲突，允许在迁移期间短期共存。
   - 过渡期建立单文件零拷贝桥接 `GlasmioBackdropBridge.kt`（双向包装 `Backdrop` 接口），确保每改 1~2 个文件均可独立编译运行；Phase 6 统一删除该桥接文件及旧 `com.kyant.backdrop` 目录。

---

## 四、核心架构与编码红线

### 1. 背景采样与控件分层（严禁自引用循环）
- **永远不要把玻璃控件放进它自己采样的 `LayerBackdrop` 子树内**（会导致 RenderNode 自引用循环崩溃/黑屏）。
- 使用 `GlasmioBackdropHost(sampledContent = { ... }, overlayContent = { ... })`（纯色背景优先用 `GlasmioBackdropHost(sampledColor = ...)` 以启用静态缓存优化）。
- 若页面已有外部 `LayerBackdrop`，使用：
  ```kotlin
  // 录制端必须同时挂采样源与位置追踪（同一个 LayerBackdrop 实例）
  Modifier
      .glassBackdropSource(pageBackdrop)
      .trackBackdropPosition(pageBackdrop)
  ```
  并通过 `GlasmioBackdropProvider(pageBackdrop) { ... }` 下发给 `LocalGlassBackdrop` / `LocalBlurBackdrop`。
- **独立窗口（Dialog / Popup / BottomSheet）**：必须使用 `LocalBlurBackdrop` 或 `rememberCrossWindowBackdrop(backdrop)` 做屏幕坐标映射，不可直接跨窗口共享普通相对坐标 `LayerBackdrop`。

### 2. 主题适配（`YosMusicTheme` → `GlasmioTheme`）
- 保留 `YosMusicTheme` 的莫奈动态取色、封面取色与深浅色切换逻辑，在内部组装 `GlassColors`、`GlassAppearance`、`GlasmioShapes`，再委托给 `GlasmioTheme(...)`。
- **禁止双层 `MaterialTheme` 嵌套**：`GlasmioTheme` 内部已经调用 `MaterialTheme(colorScheme, materialShapes, materialTypography, content)`。原有的 `LocalTextSelectionColors`、`LocalOverscrollFactory`、`LocalMonetThemeStatus` 仍须置于 `GlasmioTheme` 内容块**内部**，防止被内部 `MaterialTheme` 覆盖。
- **关闭 Glasmio 自动刘海/Insets 覆盖**：`GlasmioTheme` 默认会调用 `ProvideGlasmioDisplayCutoutFix()` 覆盖宿主 View 的 `OnApplyWindowInsetsListener` 与 `WindowInsetsAnimation.Callback`。由于 Sonify 已有 `enableEdgeToEdge()` + `ProvideRawWindowInsets` + `StatusBarTopPin`，必须在 `GlasmioTheme` 外层显式提供 `LocalGlasmioDisplayCutoutFixEnabled provides false`。
- `GlassAppearance` 映射约定（已按 D5 确认）：
  - `liquidGlassEnabled = SettingsLibrary.BarBlurEffect`
  - `reduceTransparency = false`
  - `adaptiveColorScheme = false`（全局默认关，需要局部背景明暗自适应的容器可局部覆盖 `LocalGlassAppearance`）
  - `glassDiffusion = normalizeGlassDiffusion(yos.music.player.ui.widgets.liquid.glassDiffusion)`（复用既有 `SettingsLibrary.GlassBlurScale` `0..2f` 键无损映射至 `0..1f`，默认值 `1.0f -> 0.5f = DefaultGlassDiffusion`；混色模糊仍使用独立的 `FrostedBlurScale` `0..2f`）

### 3. 控件渲染与材质红线
- **优先使用高层原生组件与 `GlassSurface`**，不要再手写 `blur + lens + vibrancy + ios27GlassEdge` 拼装：
  - 小按钮/胶囊/工具栏：`GlassSurface(material = NavigationGlassMaterial.RegularSmall)` 或 `GlasmioButton` / `GlasmioIconButton`
  - 菜单/弹窗：`NavigationGlassMaterial.RegularMedium` 或 `GlasmioMenu` / `GlasmioCascadingMenu` / `GlasmioAlertDialog`
  - Sheet / 大面板：`NavigationGlassMaterial.RegularLarge` 或 `GlasmioBottomSheet`
  - 通透覆层（视频/封面之上）：`NavigationGlassMaterial.Clear`
- **控件透镜（Switch / Slider / Segmented / Tab）**：由 `GlasmioSwitch` / `GlasmioSlider` / `GlasmioSegmentedControl` / `GlasmioNavigationBar` 内置 `nativeControlLens` 接管；不要用普通 `GlassSurface` 去仿制拇指/选中指示器，也不要把普通层和选中层文字揉进同一背景采样层（会导致双重折射）。
- **低层 `drawBackdrop` 仅限确实无法由高层组件覆盖的定制场景**（如特殊封面舞台、自定义渐进模糊），且一律使用 `io.github.neoruaa.glasmio.glass.render.*`。

### 4. Sonify 既有 UI 规范保持不变
- 遵守项目根 `AGENTS.md` 中的 **Sonify Apple-Style UI Guardrails**（避免 MD3 Tonal 紫底、保留 `AppleSearchField`、保留 `SettingBackground` 刷新规范、保留 `20.dp / 5.dp` 分组圆角规范）。
- 遵守包名规范：Android `applicationId` 为 `com.sonify.music`，Kotlin `namespace` 为 `yos.music.player`。

---

## 五、旧 API → Glasmio 0.1.6 映射速查表

### A. 底层 Backdrop & Effects 映射

| 旧用法 (`com.kyant.backdrop.*`) | Glasmio 对应 (`io.github.neoruaa.glasmio.glass.*`) | 参数差异 / 适配要点 |
| --- | --- | --- |
| `Backdrop`, `LayerBackdrop`, `emptyBackdrop()` | `render.Backdrop`, `render.backdrops.LayerBackdrop`, `render.backdrops.emptyBackdrop()` | 包名迁移至 `io.github.neoruaa.glasmio.glass.render.*` |
| `rememberLayerBackdrop(onDraw = ...)` | `render.backdrops.rememberLayerBackdrop(onDraw = ...)` | **移除 `blitRecordedContent` 与 `setBlitRecordedContent()`**；需要复用录制内容时改传 `Modifier.layerBackdrop(backdrop, reuseContent = true)` |
| `Modifier.layerBackdrop(backdrop, recordKey, mustRecord, enabled, clipRect)` | `Modifier.glassBackdropSource(backdrop)` + `Modifier.trackBackdropPosition(backdrop)`，或 `Modifier.conditionalLayerBackdrop(backdrop, captureEnabled, maxCaptureHeight, reuseContent)` | **无 `recordKey` / `mustRecord` / `clipRect`**：`enabled` → `captureEnabled`；顶栏截断高度 `clipRect` → `maxCaptureHeight`；静态场景依赖 Glasmio 签名缓存与 `sampledColor` |
| `rememberCanvasBackdrop { ... }` | `render.backdrops.rememberCanvasBackdrop { ... }` 或 `rememberCanvasBackdrop(color)` | 支持纯色重载（触发位置无关静态缓存） |
| `rememberCombinedBackdrop(...)` | `render.backdrops.rememberCombinedBackdrop(...)` | 签名兼容（2/3/vararg 重载） |
| `Modifier.drawBackdrop(..., freezeSample, cacheRenderedSurface)` | 高层改用 `GlassSurface(...)`；低层 `render.drawBackdrop(..., luminanceState, samplingScale)` | **无 `freezeSample` / `cacheRenderedSurface`**：转场冻结评估用 `rememberStationaryBackdrop` / `SettledBackdrop` / `rememberRasterizedBackdrop`；新增 `luminanceState` 与 `samplingScale` |
| `Modifier.drawPlainBackdrop(..., freezeSample)` | `render.drawPlainBackdrop(..., luminanceState, samplingScale)` | 同上，去掉 `freezeSample` |
| `effects.blur` / `effects.lens` / `effects.vibrancy` / `effects.colorFilter` | `render.effects.blur` / `lens` / `vibrancy(saturation)` / `colorFilter` / `opacity` | `lens` 新增 `outerRefractionHeight` / `outerRefractionAmount` / `refractionOpacity`；`vibrancy` 支持 `saturation` 参数 |
| `effects.colorControls(...)` (`BackdropAdaptiveLuminance`) | **无此 API** → 改用 `GlassAppearance(adaptiveColorScheme = true)` + `Modifier.sampleBackdropLuminance` + `rememberGlassMaterialContext` | Glasmio 原生支持 30Hz 限频回读 + 迟滞区间 + 弹簧过渡 |
| `effects.dualLayerLiquidGlass(...)` (`Ios27GlassMaterial`) | **废除** → `GlassSurface(material = NavigationGlassMaterial.*)` / `navigationGlassBackground` | Glasmio 使用原生 13-tap Mip 金字塔 + 完整 iOS 27 材质配方 |
| `backdrops.recordSharedHaze(...)` (`MainActivity`) | **废除** → `rememberSharedGlassBackdrop` / `rememberDetachedSharedGlassBackdrop` | 去掉手工共享模糊录制 |
| `internal.RuntimeShaderEffect` (`TitleBarProgressiveBlur`) | `render.effects.runtimeShaderEffect(key, shader, uniform)` 或直接用 `progressiveBackdropBlur` / `Modifier.progressiveBlurBackdrop` | Glasmio 已内置双通高斯渐进模糊 + `scrollEdgeContentFade` |
| `edgelight.edgeLight` (`DropdownCompat`, `ListPopup`) | **废除** → `GlassSurface` / `GlasmioMenu` 内置原生边缘与暗环 | 无 `edgelight` 独立包 |
| `highlight.Highlight` / `HighlightStyle` / `WrapHighlightStyle` | `render.highlight.Highlight` / `HighlightStyle`（原生 CASDF） | `HighlightStyle.Default` 默认 `BlendMode.SrcOver` + 白色，走原生 vibrant matrix；若保留自定义 `WrapHighlightStyle` 需改 import 到 `glasmio.glass.render.*` |
| `shadow.Shadow` / `InnerShadow` | `render.shadow.Shadow` / `InnerShadow`；外投影亦可用 `navigationGlassBoxShadow` | `Shadow.Default` 默认参数变为 `radius=4.dp, offset=(0,8).dp, alpha=0.04f`，新增 `radiusIsSigma`；`PlayerShellShadow` 改用原生 `BlurMaskFilter` 脱离 `internal.blur` |
| `LocalTitlePageBackdrop` / `LocalTitleBarMenuBackdrop` | `LocalGlassBackdrop` / `LocalBlurBackdrop`（通过 `GlasmioBackdropHost` / `GlasmioBackdropProvider` 提供） | 迁移期可并行提供，Phase 6 统一收口 |
| `LocalGlassContentColor` (`BackdropAdaptiveLuminance.kt`) | `io.github.neoruaa.glasmio.core.LocalGlassContentColor` | 改为动态 `compositionLocalOf<Color?>`（原为 `staticCompositionLocalOf`） |

### B. 业务组件映射

| 旧组件（Sonify） | Glasmio 对应模块与组件 | 参数差异 / 适配要点 |
| --- | --- | --- |
| `YosSwitch` / `LiquidSwitch` | `glasmio-ui`: `GlasmioSwitch` | 旧版 `checkedState: (() -> Boolean)?` 用于“只读/展示型开关回弹”，需在外层 `onCheckedChange` 控制状态；`switchHeight` 固定 iOS 标准规格；`contentBackdrop` → `backdrop`（默认 `LocalGlassBackdrop.current`）；`onTintColor` 传 `MaterialTheme.colorScheme.primary` |
| `YosSlider` / `LiquidSlider` | `glasmio-ui`: `GlasmioSlider` / `GlasmioVolumeSlider` / `GlasmioAdaptiveSlider` | 旧版 `value: () -> Float` 改为值参数 `value: Float`（需注意读取作用域避免大树重组）；新增 `onValueChangeFinished`；强校验 `value` 与 `valueRange` 有限且递增 |
| `LiquidTopBarButton` / `TitleBarIcon` | `glasmio-ui`: `GlasmioIconButton` + `GlasmioToolbarActionGroup`（或 `GlassSurface(RegularSmall)`） | Sonify 的 `backdropAlpha`（滚动淡入圆底）与 `idleIconTint`（无底时图标反色）需在包装层 `TitleBarIcon` 中保留；`GlasmioIconButton` 支持 `onLongClick`、`morphProgress`、`groupSurfaceSeparation` |
| `LiquidBottomTabs` / `BottomNavigator` / `CompactBottomNavigation` | `glasmio-glass`: `GlassSurface` + `nativeControlLens(NativeControlLensStyle.Tab)` + `navigationGlassBackground`（按 D7 保留 Sonify 定制底栏） | 保留现有底栏与迷你播放器联动及动态取色逻辑；抽离普通行与选中行平面给 `nativeControlLens(..., liftedContent = ...)`，避免双重折射 |
| `SonifyDialog` / `SonifyDialogHost` | `glasmio-ui`: `GlasmioAlertDialog` / `GlasmioAlertSurface` / `GlasmioAlertButton` | `GlasmioAlertDialog` 采用常驻组合 + `visible: Boolean` 驱动出入场动画，按钮使用 `GlasmioAlertButtonSpec`；Sonify 22 处调用 `SonifyDialog` 带 `content` / `wide` / `cornerRadius` / `tertiaryContent`，**建议保留 `SonifyDialog` 公开签名不变**，仅将内部宿主与面板渲染替换为 `GlasmioAlertSurface` / `GlassSurface(RegularMedium)` + `rememberCrossWindowBackdrop` |
| `TitleBarGlassMenu` / `LiquidDropdown` / `LiquidGlassDropdownMenu` / `ListPopup` / `SonifyLiquidMorphMenu` | `glasmio-ui`: `GlasmioMenu` / `GlasmioCascadingMenu` / `GlasmioPopUpButton` + `glasmio-glass`: `GlasmioMenuAnchorState` + `Modifier.glasmioMenuAnchor` + `LiquidMenuMorphSurface` | 保留 Sonify 的 `TitleBarGlassMenu` 与 `LiquidDropdown` 对外调用契约（减少 15+ 业务页面改动），内部切换为 Glasmio 菜单与 `LiquidMenuMorphSurface`，彻底废弃 `:liquid_menu_core` 与 `ListPopup` / `LiquidDropdownLegacy` |
| `TitleBarProgressiveBlur` | `glasmio-glass`: `Modifier.progressiveBlurBackdrop` / `progressiveBackdropBlur` / `scrollEdgeContentFade` | Glasmio 原生渐进模糊默认无 tint（靠前景 alpha mask 衰减），若 Sonify 顶栏需要保留页面色 `tintColor` 渐变曲线，可使用 `progressiveBackdropBlur(maxRadius, tint, tintIntensity, ...)` 或 `runtimeShaderEffect` |
| `Ios27GlassEdge` / `ClassyabaButtonBorder` / `Ios27GlassMaterial` | **整体淘汰** → 由 `GlassSurface` / `NavigationGlassMaterial` 接管 | 待所有调用方迁移完毕后于 Phase 6 删除 |
| `InteractiveHighlight` / `DampedDragAnimation` / `DragGestureInspector` / `GlassDragScale` | `glasmio-glass`: 同名组件 + `applyGlassDragScale` | 核对参数差异后逐步切换到 `glasmio-glass` 版本并删掉本地副本 |

---

## 六、编译与验证标准

每个提交节点（1~2 个文件）必须执行：
1. `.\gradlew.bat :app:compileDebugKotlin`（快速编译检查）
2. 涉及逻辑/组件单测时运行对应测试：`.\gradlew.bat :app:testDebugUnitTest --tests "<TestClass>"`
3. 每完成一个完整 Phase，执行一次完整 `.\gradlew.bat :app:assembleDebug`，并视需要通过无线 ADB 安装到手机（仅手机，不装平板，包名 `com.sonify.music`）验证渲染效果。
4. 每次验证通过后立刻更新 `MIGRATION_TODO.md` 并 `git commit`。

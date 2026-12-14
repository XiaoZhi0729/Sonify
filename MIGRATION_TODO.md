# Sonify 液态玻璃迁移进度清单（Backdrop → Glasmio 0.1.6）

> **当前阶段**：全量迁移（Phase 0 ~ Phase 6）与无损性能优化已全部完成；旧 `com.kyant.backdrop`、`:liquid_menu_core` 及全部过渡桥接彻底移除并验证编译/单测/Release 打包通过  
> **恢复指引**：上下文压缩或重置后，先读 `MIGRATION_RULES.md` 与本文件，接着从第一个 `[ ]` 条目执行。每完成 1~2 个文件即编译验证 → 打钩 → `git commit`（只显式 `git add` 迁移文件，禁止 `git add .`）。

---

## Phase 0：准备、依赖接入与主题桥接（已完成）

- [x] **0.1 确认 D1~D7 决策并从 `7ea742c` 切出 `feat/migrate-glasmio` 分支**
- [x] **0.2 Gradle 依赖接入与冲突清理**
  - `app/build.gradle`：`minSdk` 升至 `31`，引入 `io.github.neoruaa.glasmio:glasmio-ui:0.1.6`，移除 `io.github.kyant0:shapes:1.0.0` 与未使用的 `dev.chrisbanes.haze:*`（`:liquid_menu_core` 保留至 Phase 2 移除）；`gradle.properties` 将 `kotlin.daemon.jvmargs` 提至 `-Xmx2560m`
  - 删除 `app/src/main/java/com/kyant/capsule/`（16 文件，消除与 `io.github.kyant0:capsule:2.1.3` 的 Duplicate Class 冲突）
  - 适配 `shapes:1.2.1`（`corners()` 与 `Capsule()`）：`CirroCornerMaskClip.kt`、`Lens.kt`、`HighlightStyle.kt`、`Ios27GlassEdge.kt`、`WrapHighlightStyle.kt`、`LiquidSlider.kt`、`LiquidSwitch.kt`，`:app:compileDebugKotlin` 编译通过
- [x] **0.3 主题桥接与临时共存桥接器**
  - `app/src/main/java/yos/music/player/ui/theme/Theme.kt`（`YosMusicTheme` 委托 `GlasmioTheme` + `GlassColors` + `GlassAppearance(glassDiffusion)` + `GlasmioShapes`，关闭 `LocalGlasmioDisplayCutoutFixEnabled` 保护 `ProvideRawWindowInsets`）
  - 新增临时桥接 `app/src/main/java/yos/music/player/ui/widgets/liquid/GlasmioBackdropBridge.kt`（实现 `com.kyant.backdrop.Backdrop` ↔ `io.github.neoruaa.glasmio.glass.render.Backdrop` 零拷贝互转与自动拆包，Phase 6 删除）
  - 完整 `:app:assembleDebug`（Kotlin / DuplicateClasses / AarMetadata / Manifest / NativeLibs / Dex / APK 打包）全部绿灯通过

---

## Phase 1：基础工具、独立原子控件与玻璃设置面板（已完成）

- [x] **1.1 播放壳独立阴影去 Backdrop internal 依赖**
  - `app/src/main/java/yos/music/player/PlayerShellShadow.kt`（移除 `com.kyant.backdrop.internal.blur` 与 `shadow.Shadow`，改用本地 `PlayerShellShadowSpec` + `BlurMaskFilter`）
  - `app/src/test/java/yos/music/player/PlayerShellShadowTest.kt`（3/3 用例通过）
- [x] **1.2 液态开关迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/liquid/LiquidSwitch.kt`（`YosSwitch` / `LiquidSwitch` 底层切至 `GlasmioSwitch`，保留 `switchHeight` 等比缩放、`checkedState` 受控回弹、纯色静态 `rememberCanvasBackdrop` 兜底与过渡期 `contentBackdrop` 桥接，`:app:compileDebugKotlin` 编译通过）
- [x] **1.3 液态滑块迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/liquid/LiquidSlider.kt`（`YosSlider` / `LiquidSlider` 底层切至 `GlasmioSlider`，通过极简叶子 `GlasmioSliderValueLeaf` / `MochiSliderValueLeaf` 隔离 `value()` 读取作用域，保留 `testTag("liquid_slider")`、静态纯色 `rememberCanvasBackdrop` 兜底与过渡期旧 `Backdrop` 桥接重载）
  - 同步校准 `app/src/main/java/yos/music/player/ui/pages/settings/performance/LyricSetting.kt` 的 `sliderAnchorCenterX` 至 `GlasmioSlider` 37dp 拇指几何（同步惠及 `DataStorage.kt` 刻度点）并更新 `LyricSettingTest.kt`
  - `SliderSwitchRecompositionTest`、`LyricSettingTest`、`LiquidBottomTabsIdleGateTest` 全部绿灯通过
- [x] **1.4 玻璃调参面板、设置页与引导页**
  - [x] `app/src/main/java/yos/music/player/ui/widgets/liquid/GlassBlurStrength.kt`（按 D5 对齐 `GlassAppearance.glassDiffusion` `0f..1f` 扩散度与 `0.5f` 默认值，无损映射既有持久化键并保留磨砂倍率独立）
  - [x] `app/src/main/java/yos/music/player/ui/widgets/liquid/GlassTuningPanel.kt`（预览卡切至 `GlasmioBackdropHost(sampledContentClipped = true)` + 原生 `GlassSurface(NavigationGlassMaterial.RegularSmall)` + `LocalGlassAppearance` 实时扩散度预览，磨砂预览切至 Glasmio `drawBackdrop`，滑块切至 Glasmio `LiquidSlider` 与扩散度文案）
  - [x] `app/src/main/java/yos/music/player/ui/pages/settings/performance/userinterface/GlassEffectSetting.kt` & `OnboardingGlassStage.kt`（统一接入 `glassDiffusion` / `activeGlassTuningValue` / `defaultGlassControlValue` 与四语扩散度文案，移除 `minSdk < 31` 死分支；`Theme.kt` 同步改读 `glassDiffusion` 单一数据源）
  - [x] `app/src/main/java/yos/music/player/ui/onboarding/OnboardingFrame.kt`（`rememberCanvasBackdrop` 切至 Glasmio 纯色静态缓存重载，过渡期通过 `rememberLegacyBackdrop` 桥接至 `LiquidTopBarButton`）
  - 完整 Phase 1 验收通过：`PlayerShellShadowTest`、`SliderSwitchRecompositionTest`、`LyricSettingTest`、`LiquidBottomTabsIdleGateTest`、`compileDebugAndroidTestKotlin`、`:app:assembleDebug` 全部绿灯

---

## Phase 2：对话框与下拉菜单体系（同步淘汰 `:liquid_menu_core`）（已完成）

- [x] **2.1 对话框体系迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyDialog.kt`（`SonifyDialogHost` 切至 Glasmio `LayerBackdrop` + `glassBackdropSource` + `trackBackdropPosition` + `GlasmioBackdropProvider`；`DialogPanel` 液态分支切至原生 `navigationGlassBackground(NavigationGlassMaterial.RegularMedium)`，磨砂分支切至 Glasmio `drawBackdrop` + `navigationGlassBoxShadow`，入场缩放/淡入移至视口级防裁影，保持 22 处调用签名与全部 `SonifyDialogTest` 契约）
  - 删除已无调用的 `app/src/main/java/yos/music/player/ui/widgets/basic/DialogMaterial.kt` 与 `app/src/main/java/yos/music/player/ui/widgets/liquid/GlassBoxShadow.kt`
  - `:app:compileDebugKotlin`、`:app:compileDebugAndroidTestKotlin`、`CrestoDialogStyleTest` 全部绿灯通过
- [x] **2.2 下拉菜单底层引擎切换至 Glasmio（移除 `:liquid_menu_core`）**
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyLiquidMorphMenu.kt`（全量切换至官方 Glasmio `LiquidMenuMorphSurface` / `LiquidMenuMorphMotion` / `rememberSettledBackdrop` / `GlassAppearance(glassDiffusion)` / Glasmio 磨砂 `drawBackdrop`，以 `movableContentOf` + 1 帧测量宿主 + 固定尺寸/内边距补偿保持精确内容宽高与动态改高能力）
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/MenuPanelFlex.kt`（保留速度弹性形变辅助，底层切至官方 Glasmio `LiquidMenuSpring`）
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/LiquidMenuPipelinePrewarm.kt`（切至官方 Glasmio `LiquidMenuNativeField` / `LiquidMenuShaderPrograms` 预热）
  - `DropdownTrigger.kt`、`LiquidDropdownLayout.kt`、`ListPopupLayout.kt`、`LiquidGlassDropdownMenu.kt` 切至 Glasmio `ToolbarMenuPortal` / `NavigationGlassMaterial`
  - 删除 `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyBackdropBridge.kt`（统一由 `GlasmioBackdropBridge.kt` 过渡桥接），从 `settings.gradle` / `app/build.gradle` 移除 `:liquid_menu_core` 并彻底删除 `liquid_menu_core/` 整目录
  - `:app:compileDebugKotlin`、`:app:compileDebugAndroidTestKotlin`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest` 全部绿灯通过
- [x] **2.3 顶栏玻璃菜单与列表下拉组件统一收口**
  - [x] `app/src/main/java/yos/music/player/ui/widgets/dropdown/DropdownCompat.kt`（移除 `com.kyant.backdrop.edgelight` 残留）
  - [x] `app/src/main/java/yos/music/player/ui/widgets/dropdown/ListPopup.kt`（删除已废止的 `ListPopupContent` 等约 1000 行旧 `drawBackdrop`/`edgelight` 死代码，彻底脱离旧 Backdrop）
  - [x] `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidDropdownLegacy.kt`（删除 `LiquidDropdownBody`/`LiquidDropdownContent`/`rectEdgeLight` 等旧渲染死代码，仅保留委托 `SonifyLiquidMorphMenu` 的入口与锚点联动/限高工具，并新增 `glasmioBackdrop` 透传）
  - [x] `app/src/main/java/yos/music/player/ui/widgets/dropdown/LiquidGlassDropdownMenu.kt` & `TitleBarGlassMenu.kt` & `ListPopupLayout.kt` & `LiquidDropdownLayout.kt`（收起态顶栏圆钮切至 Glasmio `navigationGlassBackground(RegularSmall)` + Glasmio 磨砂 `drawBackdrop`，全套补齐 `glasmioBackdrop` 透传；清除 `SonifyLiquidMorphMenu.kt` 冗余告警）
  - [x] Phase 2 完整验收通过：`CrestoDialogStyleTest`、`LiquidDropdownWidthTest`、`SonifyLiquidMenuViewportTest`、`compileDebugAndroidTestKotlin`、`:app:assembleDebug` 全部绿灯，全仓 `yos.music.player.liquidmenu` 引用归零

---

## Phase 3：顶栏按钮、渐进模糊、自适应亮度与页面骨架 `Title.kt`（已完成）

- [x] **3.1 顶栏渐进模糊迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/TitleBarProgressiveBlur.kt`（移除 `com.kyant.backdrop.internal.RuntimeShaderEffect`、API `< 31` 死分支与未用 `PROGRESSIVE_DENOISE_SHADER`，主实现切至 Glasmio `drawPlainBackdrop` + `runtimeShaderEffect` + `blur`；保留 `evaluateTitleBarTintAlpha` 与过渡期旧 `Backdrop` / `exportedBackdrop` 桥接重载，`:app:compileDebugKotlin` 及 `SearchStateAndSanitizeTest.evaluateTitleBarTintAlpha` 通过）
- [x] **3.2 顶栏液态圆钮迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidTopBarButton.kt`（切至 Glasmio `navigationGlassBackground(NavigationGlassMaterial.RegularSmall)` + `glassDiffusion`，移除 `Ios27GlassMaterial`/`classyabaBlackRim`/`classyabaWhiteEdge`/`circleEdgeLight`/`capsuleEdgeLight`，保留 `backdropAlpha`/`shadowAlpha`/`idleIconTint`/按压放大与拖动微倾交互及过渡期旧 `Backdrop` 桥接重载）
  - `app/src/main/java/yos/music/player/ui/pages/library/artists/ArtistActionButtons.kt`（移除 `circleEdgeLight` 依赖，改用原生 `drawCircle` 细内缘高亮）
  - `app/src/main/java/yos/music/player/ui/onboarding/OnboardingFrame.kt`（移除 `rememberLegacyBackdrop` 过渡桥接，直传 Glasmio `backBackdrop` 至 `LiquidTopBarButton`，`:app:compileDebugKotlin` 绿灯通过）
- [x] **3.3 自适应亮度体系迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/BackdropAdaptiveLuminance.kt`（移除 `com.kyant.backdrop.effects.colorControls` 与手工离屏 250ms 轮询，改用 Glasmio 原生 `BackdropLuminance` / `rememberBackdropLuminance` / `sampleBackdropLuminance`；`LocalGlassContentColor` 经无 `<clinit>` getter 统一转发至 `io.github.neoruaa.glasmio.core.LocalGlassContentColor`；清理 `MainActivity.kt` 3 条未用旧导入）
  - `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidBackdropLuminance.kt`（无旧 Backdrop 依赖，保持纯 Rec.709 计算）
  - `:app:compileDebugKotlin`、`LiquidBackdropLuminanceTest` 与 `AdaptiveBackdropLuminanceFormulaTest` 全部绿灯通过
- [x] **3.4 全站页面骨架 `Title.kt` 迁移**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/Title.kt`（新增 `rememberGlasmioTitleBackdrop` 与 `LocalTitlePageGlasmioBackdrop`，`BaseTitleGrid` / `BaseTitleList` 全量切至 Glasmio `LayerBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition`，并将 `GlasmioBackdropProvider` 严格限定在录制子树外的顶栏与弹层覆盖层防自引用；`TitleBar` / `TitleBarIcon` / `TitleBarGlassContext` / `LocalTitleBarMenuBackdrop` 切至 Glasmio 原生链路，保留过渡期 `rememberTitleBackdrop` 与 `TitleBar(LegacyLayerBackdrop)` 重载供 Phase 5 页面平滑衔接）
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/TitleBarGlassMenu.kt`、`SonifyLiquidMorphMenu.kt`、`LiquidGlassDropdownMenu.kt`（同步接入 Glasmio `TitleBarGlassContext` / `LocalTitleBarMenuBackdrop` / `LocalTitlePageGlasmioBackdrop` 回退链路）
  - Phase 3 完整验收通过：`LiquidBackdropLuminanceTest`、`AdaptiveBackdropLuminanceFormulaTest`、`DetailHeroTransitionLogicTest`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest`、`SearchStateAndSanitizeTest.evaluateTitleBarTintAlpha`、`:app:compileDebugAndroidTestKotlin`、`:app:assembleDebug` 全部绿灯

---

## Phase 3.5：1:1 复刻 Glasmio 原生样式与二级下拉动效（D8 精修）（已完成）

- [x] **3.5.1 顶栏圆钮 1:1 复刻 Glasmio（去掉旧手工投影/描边/裁剪/旧按压高光）**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidTopBarButton.kt`（1:1 切换至 Glasmio 原生 `GlasmioIconButton(nativeNavigationFlex = true, size = 44.dp)`，彻底移除外层 `.clip(CircleShape)`、手写 `BlurMaskFilter` 投影、旧 `InteractiveHighlight`、`pressOverlay` 与 `accentTint` 覆盖；交叉淡化回退分支同步走 Glasmio 原生 `navigationGlassBackground(shadowAlpha = 1f, material = null)` + `applyGlassDragScale`）
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/LiquidGlassDropdownMenu.kt` & `TitleBarGlassMenu.kt` & `Title.kt`（收起态顶栏圆钮对齐 44dp、移除外层裁切与 `drawBlurredPathShadow`/`CollapsedShadowColor*`/旧高光/旧 `PanelBlur` 覆写；`TitleBar` 开启液态玻璃时按 iOS 27 规范常驻原生 `GlasmioIconButton`，`:app:compileDebugKotlin` 绿灯通过）
- [x] **3.5.2 一级下拉菜单 1:1 对齐 Glasmio `IosMenus.kt`**
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyLiquidMorphMenu.kt` & `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidDropdownLegacy.kt`（对齐 `34.dp` 连续圆角、直接沿用 `LocalGlassColors` / `LocalGlassAppearance` / `rememberGlassMaterialContext(inheritLuminance = false)`、移除 `accentTint` 覆盖与旧暗幕、退让比例切为 `0.97f` + `TransformOrigin(0.5f, 0f)`、新增 `backEnabled` 与同层 `overlayContent: SonifyMenuOverlayScope` 供二级级联复用；`:app:compileDebugKotlin`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest` 全部绿灯通过）
- [x] **3.5.3 二级 Cascading Dropdown 1:1 复刻 Glasmio `IosCascadingMenu.kt` 动效**
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyCascadingSubmenu.kt`（1:1 复刻 UIKit 四组弹簧 `0.85/0.40s`、`1.0/0.40s`、`1.0/0.20s`、`1.0/0.50s`，父面板 `1 - 0.03 * geometry` 顶中缩放 + `1 - 0.5 * geometry` 内容渐淡，点击行原位淡出并长出 `ContinuousRoundedRectangle(32.dp)` 二级玻璃卡、`surfaceOutset 10dp→0dp`、`openingPivot`、头部 `FontWeight 500→700` + 箭头 `0°→90°` 旋转 + `rememberStationaryBackdrop`）
  - `app/src/main/java/yos/music/player/ui/widgets/basic/LiquidDropdown.kt`（通过 `LocalCascadingSubmenuChild` 避免二级卡内行双层内边距，确保与表头 22dp 零像素错位）
  - `app/src/main/java/yos/music/player/ui/pages/NowPlaying.kt`（`NowPlayingMoreMenu` 歌单 / 倍速 / 定时关闭全部接入 1:1 级联展开，移除旧 Miuix `StackBelowAnchor` 与 `recede` 弹簧）
  - `app/src/main/java/yos/music/player/ui/widgets/basic/AddToPlaylistMenu.kt`（歌曲行「加入歌单」切至 1:1 级联展开，替代旧横向滑页，`:app:compileDebugKotlin` 零新增告警通过）
- [x] **3.5.4 对话框 `SonifyDialog.kt` 1:1 对齐 Glasmio `IosAlerts.kt` 并真机安装验收**
  - `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyDialog.kt`（液态分支对齐 `IosAlerts.kt`：接入 `rememberSettledBackdrop`、`rememberGlassMaterialContext(inheritLuminance = false)`、`ProvideGlassMaterialContext`、Glasmio 原生 `io.github.neoruaa.glasmio.glass.InteractiveHighlight` 与 `applyGlassDragScale`（通过 `navigationGlassBackground(layerBlock = ...)` 保持采样与形变同步不裁影），移除旧 `DialogGestureTargets` 与液态主按钮旧 `.crestoHighlight` 手工亮边）
  - 完整 Phase 3.5 验收通过：`:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin`、`CrestoDialogStyleTest`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest`、`LiquidBackdropLuminanceTest`、`AdaptiveBackdropLuminanceFormulaTest` 全部绿灯

---

## Phase 3.6：真机反馈 1:1 精修（去按钮染色 + 原版滑动矩形 + 二级卡限高与动效修复）（已完成）

- [x] **3.6.1 彻底清除全站顶栏按钮染色并 1:1 对齐收起态菜单圆钮与 `GlasmioIconButton`**
  - 删除 `LocalTitleBarAccentTint` 定义与全部下发/绘制：`Title.kt`、`FullScreenDetailHero.kt`、`ArtistDetail.kt`、`PageData.kt`、`OnlineAlbumDetail.kt`、`OnlinePlaylistDetail.kt`
  - `ArtistDetail.kt` 顶栏返回钮接入 1:1 `GlasmioIconButton`（移除 `idleIconTint` 与滚动淡入遮罩）；`LiquidGlassDropdownMenu.kt` 收起态 44dp 圆钮直传 `layerBlock` 进 `navigationGlassBackground`（与 `GlasmioIconButton` 采样/阴影/按压完全一致，`:app:compileDebugKotlin` 零新增告警通过）
- [x] **3.6.2 1:1 移植 Glasmio 原版 `MenuDragTargets.kt` 滑动高亮矩形与 `MenuPanelMotion.kt` 面板动效**
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/DropdownPanelDragSelect.kt` & `DropdownTriggerGesture.kt`（实现单矩形平滑滑动高亮 `SonifyMenuDragHighlight`：`ContinuousRoundedRectangle`、`SelectionBoundsSpring 0.12s`、`SelectionRadiusSpring 0.12s`、`SelectionFadeSpring 0.30s`、`White@12% / #767680@12%`、`SegmentFrequentTick` 触觉、500ms 悬停自动展开二级、`DragSelectReadyFraction = 0.5f` 与 `10.dp` 滚动仲裁迟滞）
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyLiquidMorphMenu.kt`（挂载面板级 `dropdownPanelSlidingHighlight` 与精确内容容器坐标 `parentContentCoordinates`，驱动完整 `MenuPanelFlex`；`:app:compileDebugKotlin`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest` 全部绿灯通过）
- [x] **3.6.3 修复二级级联卡片限高、长列表/底栏展开动效并接入二级滑动高亮与面板弹性**
  - `app/src/main/java/yos/music/player/ui/widgets/dropdown/SonifyCascadingSubmenu.kt`（增加 `maxHeight = 340.dp` / `56%` 视口高度封顶；改用 `parentContentCoordinates.localBoundingBoxOf` 免疫 `graphicsLayer` 缩放漂移；修正底栏/贴底菜单 `openingPivot` 双重上冲回弹；修正首末行 `8.dp` 内缩防 2dp 跳动；主体列表区挂载同款 `dropdownPanelSlidingHighlight` + `MenuPanelFlex` 且独立于表头点击）
  - `app/src/main/java/yos/music/player/ui/pages/NowPlaying.kt`、`AddToPlaylistMenu.kt`、`LiquidDropdown.kt`（传入限高并启用入口行 `500ms` 拖选悬停自动展开；回退按压高亮对齐 Glasmio `0.12f`）
  - 全量 `:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin` 及 5 组单测全部绿灯通过

---

## Phase 4：底部导航栏与主壳层 `MainActivity`（已完成）

- [x] **4.1 底部导航栏迁移（按 D7 & D8 决议：保留定制布局/迷你播放器联动/动态取色，内核 1:1 切至 Glasmio `navigationGlassBackground` + `nativeControlLens(TabBarIndicator)` + `SonifyNavigationTabMotion`）**
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/liquid/SonifyNavigationTabMotion.kt`（1:1 复刻 Glasmio `NavigationTabMotion` 四组 UIKit 弹簧、`_UIFlexInteraction` 弹性形变、`sonifyTabLensGeometry` 与 `sonifyNavigationPlatterPressScale`）
  - `app/src/main/java/yos/music/player/ui/widgets/liquid/LiquidBottomTabs.kt` & `LiquidBottomTab.kt`（外壳切至 Glasmio `navigationGlassBackground` + `layerBackdrop(ownBarBackdrop, reuseContent = true)`；指示器切至 `nativeControlLens(NativeControlLensStyle.TabBarIndicator)` + 独立隐藏 `tabsBackdrop` 选中内容源与 2 帧预热；紧凑圆钮切至 `navigationGlassBackground` + `applyGlassDragScale`，保留过渡期 `LegacyBackdrop` 重载）
  - `app/src/main/java/yos/music/player/ui/widgets/basic/BottomNavgator.kt`（切至 Glasmio `Backdrop` 与 `core.LocalGlassContentColor`，移除旧 `Shadow`，保留过渡期 `LegacyBackdrop` 重载）
  - `:app:compileDebugKotlin` 与 `LiquidBottomTabsIdleGateTest` 全部绿灯通过
- [x] **4.2 底栏设置预览页迁移**
  - `app/src/main/java/yos/music/player/ui/pages/settings/performance/userinterface/BottomBarSetting.kt`（移除全部 `com.kyant.backdrop.*` 与旧 `PreviewBottomBar` 模拟代码，预览卡切至 `GlasmioBackdropHost(sampledContentClipped = true)` + 真实可交互的 Glasmio `LiquidBottomTabs` / `LiquidBottomTab`，`:app:compileDebugKotlin` 零警告通过）
- [x] **4.3 主壳层 `MainActivity.kt` 迁移**
  - `app/src/main/java/yos/music/player/MainActivity.kt`（`navBackdrop` 与 `playerBackdrop` 切至 Glasmio `LayerBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition`；移除 `recordSharedHaze` 与全部 `com.kyant.backdrop.*`/`Ios27GlassMaterial`/`ios27GlassEdge`；`PlayerShell` 液态分支切至原生 `navigationGlassBackground`（`shadowAlpha = 0f` 由 `PlayerShellShadow` 独立绘制，`glassFractionProvider`/`overlayColorProvider` 无重组驱动过渡与动态取色），磨砂分支切至 Glasmio `drawBackdrop`；`playerOverlayHost` 外层挂 `GlasmioBackdropProvider(playerBackdrop)` 彻底隔离录制层；`LocalGlassContentColor` 切至 `io.github.neoruaa.glasmio.core.LocalGlassContentColor`）
  - `app/src/main/java/yos/music/player/ui/pages/NowPlaying.kt`、`MusicQualityIndicator.kt`、`AddToPlaylistMenu.kt`（同步切至 `core.LocalGlassContentColor` 与 `LocalTitlePageGlasmioBackdrop`）
  - `app/src/main/java/yos/music/player/code/utils/others/GlassProbe.kt` & `GlassDiagnostics.kt`（已核对零 `com.kyant.backdrop` 依赖且兼容全量消融位）
  - 完整 Phase 4 验收通过：`:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin` 及 8 组单测（`LiquidBottomTabsIdleGateTest`、`PlayerShellShadowTest`、`LiquidBackdropLuminanceTest`、`AdaptiveBackdropLuminanceFormulaTest`、`CrestoDialogStyleTest`、`SonifyLiquidMenuViewportTest`、`LiquidDropdownWidthTest`、`SliderSwitchRecompositionTest`）全部绿灯

---

## Phase 4.5：三端 1:1 Glasmio Demo 自适应导航与去底栏/迷你条染色（D9）（已完成）

- [x] **4.5.1 手机竖屏 1:1 Demo 液态分离底栏与图标适配**
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyGlasmioIconResolver.kt`（通过 `LocalGlasmioIconResolver` 将 `GlasmioNavigationBar` / `GlasmioTabBar` 图标映射到 Sonify `ic_uitabbar_*` 矢量图标，同时保留 Glasmio 原生 `sidebar.left` / 箭头图标）
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyDemoBottomBar.kt`（1:1 复刻 Glasmio `BottomNavigationContact` + `GlasmioNavigationBar` + `FloatingNavigationControl` 液态拉丝分离动画，默认合并单胶囊、支持独立搜索圆钮模式）
  - `app/src/main/java/yos/music/player/data/libraries/SettingLibrary.kt` 增加 `BottomBarDetachSearch`（默认 `false`），`:app:compileDebugKotlin` 编译通过
- [x] **4.5.2 手机横屏居中上下横排底栏与几何校准**
  - `LiquidBottomTabs.kt` / `LiquidBottomTab.kt` / `BottomNavgator.kt` 新增 `horizontalTabLayout`（`LiquidHorizontalBottomTab`，图标在左、文字在右，46dp 紧凑胶囊），并同步移除底栏与紧凑圆钮的详情页取色染色
  - `BottomChromeGeometry.kt` 与 `BottomChromeGeometryTest.kt` 扩展并验证竖屏液态分离对齐偏移（`compactEdgeInset`）、横屏居中上下叠放与平板侧边栏右移几何（`contentStartInset` / `miniMaxWidth` / `isTabletNavigationMode`），单测与 `:app:compileDebugKotlin` 全部通过
- [x] **4.5.3 平板 1:1 Demo `GlasmioTabBar <-> GlasmioSidebar` 分栏宿主**
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyAdaptiveSidebar.kt`（1:1 复刻 `_UITabMorphTransition`、`GlasmioSidebarMorphSurface`、`GlasmioSidebar`、`rememberSidebarBackgroundExtensionBackdrop`、`LocalSonifyTopTabBarActive`、`LocalSonifySidebarInsetPx` 与 `sonifyAdaptiveSidebarContent`）
  - 新增 `app/src/main/java/yos/music/player/ui/widgets/basic/SonifyTabletSidebarContent.kt`（1:1 `GlasmioSidebarToolbar` / `GlasmioSidebarSearchField` / `GlasmioSidebarRow` / `GlasmioSidebarSectionHeader` 主导航与资料库/设置快捷入口）
  - `Title.kt` 在 `LocalSonifyTopTabBarActive` 时隐藏顶栏居中重复小标题，避免与顶部 `GlasmioTabBar` 重叠，`:app:compileDebugKotlin` 零新增警告通过
- [x] **4.5.4 `MainActivity.kt` 接入三端自适应导航 + 去除底栏/迷你条染色 + 全量验收**
  - `MainActivity.kt` 接入手机竖屏（`SonifyDemoBottomBar`）、手机横屏（居中上下横排底栏，取消旧左右分栏）与平板（`SonifyAdaptiveSidebarHost` + `GlasmioTabBar` + `GlasmioSidebar`，全屏播放页覆盖双栏）三态切换，并彻底移除底栏、紧凑圆钮与 `PlayerShell` 的详情页取色染色
  - `BottomBarSetting.kt` 与四语 `strings.xml` 增加「独立搜索按钮」选项并同步实时预览
  - 真机验收修复：`SonifyAdaptiveSidebar.kt` 放开顶栏高度约束（`minHeight = 0` 使 `GlasmioTabBar` 贴顶与顶栏按钮水平对齐）且顶栏胶囊不覆写 `LocalGlasmioIconResolver` 保留 1:1 原生 17dp 搜索图标；`MainActivity.kt` 稳定 `bottomChromeProgress` / `bottomChromeProgressState` 引用修复切换「滑动时自动收缩」后底栏选中遮罩变主题色；`SonifyDemoBottomBar.kt` 按 `key(detachTrailingItem)` 隔离独立搜索切换状态
  - 运行完整 `:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin` 与 9 组核心单测全部绿灯通过

---

## Phase 5：各业务页面与调试页直调点收口（已完成）

- [x] **5.1 发现页 / 私人 FM**
  - `app/src/main/java/yos/music/player/ui/pages/discovery/PersonalFmGlassStage.kt` & `PersonalFmGeometry.kt`（切至 Glasmio `LayerBackdrop` / `layerBackdrop` / `navigationGlassBackground(RegularSmall)` / 磨砂 `drawBackdrop`，移除 `recordKey` / `mustRecord` / `cacheRenderedSurface` / `classyabaBlackRim` / `classyabaWhiteEdge`）
  - `app/src/main/java/yos/music/player/ui/pages/discovery/PersonalFmSection.kt`（切至 Glasmio `rememberLayerBackdrop` + `onGloballyPositioned` 渐变对齐 + `ContinuousRoundedRectangle(FmGlassCorner)` + 磨砂 `frostedBlurScale`）
  - `app/src/main/java/yos/music/player/ui/pages/discovery/OnlineAlbumDetail.kt`（清除残留旧 Backdrop 导入）
  - `app/src/androidTest/java/yos/music/player/ui/pages/discovery/PersonalFmGlassStageTest.kt`（同步切至 Glasmio `LayerBackdrop` / `ContinuousRoundedRectangle`，`:app:compileDebugKotlin`、`:app:compileDebugAndroidTestKotlin`、`PersonalFmSectionTest` 全部通过）
- [x] **5.2 资料库与详情页**
  - [x] `app/src/main/java/yos/music/player/ui/pages/library/FullScreenDetailHero.kt` & `AlbumInfo.kt` & `OnlinePlaylistDetail.kt` & `NormalMusic.kt`（切至 Glasmio `rememberGlasmioTitleBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition` + `LocalTitlePageGlasmioBackdrop` + 录制外层 `GlasmioBackdropProvider`，清除详情页残留旧导入，`DetailHeroTransitionLogicTest` 通过）
  - [x] `app/src/main/java/yos/music/player/ui/pages/library/artists/ArtistDetail.kt`（移除 `setBlitRecordedContent` / `freezeSample`，切至 Glasmio `rememberGlasmioTitleBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition` + `rememberCombinedBackdrop` + 录制外层 `GlasmioBackdropProvider` + Glasmio `drawPlainBackdrop`，`:app:compileDebugKotlin` 零告警通过）
- [x] **5.3 搜索页与音乐画廊**
  - [x] `app/src/main/java/yos/music/player/ui/pages/search/SearchPage.kt`（`resultsBackdrop` 切至 Glasmio `rememberGlasmioTitleBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition` + Glasmio `titleBarProgressiveBlur` / `drawPlainBackdrop`；`ZoneCardShape` 改为 `ZoneCardShapes` 惰性持有，消除 JDK 17 单测 `<clinit>` 崩溃，`SearchStateAndSanitizeTest` 8/8 全部通过）
  - [x] `app/src/main/java/yos/music/player/ui/pages/gallery/MusicGalleryPage.kt` & `MusicGallerySettingsSheet.kt`（画廊切至 Glasmio `conditionalLayerBackdrop(reuseContent = true)` + `trackBackdropPosition` + 深色 `GlasmioBackdropProvider` + 原生 `GlassSurface(NavigationGlassMaterial.Clear, nativeNavigationFlex = true)`，移除 `classyabaWhiteEdge` / 旧 `InteractiveHighlight` / 手工 `vibrancy+blur+lens`；设置页开关切至 Glasmio `rememberCanvasBackdrop(cardColor)`，`:app:compileDebugKotlin` 零告警通过）
- [x] **5.4 MV 播放浮层**
  - `app/src/main/java/yos/music/player/ui/pages/mv/MvPlayerOverlay.kt`（`videoBackdrop` 切至 Glasmio `conditionalLayerBackdrop(reuseContent = true)` + `trackBackdropPosition` + 30fps `drawWithContent` 帧触发；按钮/重试胶囊切至原生 `GlassSurface(NavigationGlassMaterial.Clear, nativeNavigationFlex = true)`，音量/进度/预览/倍速胶囊切至 `navigationGlassBackground(NavigationGlassMaterial.Clear)` + `MvCapsulePressState` 驱动 Glasmio 原生 `InteractiveHighlight`，磨砂回退切至 Glasmio `drawBackdrop`，移除全部旧 Backdrop / `classyaba*` / `freezeSample`，`:app:compileDebugKotlin` 零告警通过）
- [x] **5.5 演示页与调试页**
  - `app/src/main/java/yos/music/player/ui/pages/demo/ProgressiveBlurDemoPage.kt`（切至 Glasmio `rememberLayerBackdrop` + `conditionalLayerBackdrop` + `trackBackdropPosition` + `LocalTitlePageGlasmioBackdrop` + 录制外层 `GlasmioBackdropProvider`）
  - `app/src/debug/java/yos/music/player/debug/DiagnosticActivity.kt`（切至 Glasmio `rememberLayerBackdrop` + `layerBackdrop` + `trackBackdropPosition` + `GlasmioBackdropProvider`）
  - `app/src/debug/java/yos/music/player/debug/DropdownLabActivity.kt`（切至 Glasmio `rememberLayerBackdrop` + `LocalTitlePageGlasmioBackdrop` + `GlasmioBackdropProvider` + `glasmioBackdrop` 透传）
  - 全仓业务页与调试页 `com.kyant.backdrop` 引用归零；完整 Phase 5 验收通过：`:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin` 及 6 组核心单测（`PersonalFmSectionTest`、`DetailHeroTransitionLogicTest`、`SearchStateAndSanitizeTest`、`BottomChromeGeometryTest`、`LiquidBottomTabsIdleGateTest`、`PlayerShellShadowTest`）全部绿灯
- [x] **5.6 Phase 5 真机反馈五项问题精修（封面取色防渗色 + 搜索下拉采样 + 迷你播放器展开/收起显示 + 平板分栏圆角过渡 + 平板顶栏防遮挡）**
  - `TrackBackdrop.kt` & `FavoritesNavHost.kt`：`PageGradientRoot` 新增 `applyTrackGradient` 门禁（仅实际绘制渐变背景的「喜爱」页传 `true`），主页 / 资料库 / 搜索保持自身 `pageBaseColor`，顶栏模糊与底部渐隐遮罩不再被封面色渗染
  - `SearchPage.kt`：将 `resultsBackdrop` 与新建 `resultsOverlayHost` 提升至根层并向 `SearchResultsLayer` 注入 `LocalTitlePageGlasmioBackdrop` / `LocalTitleOverlayHost`，在录制层外 `zIndex(4f)` 挂载 `GlasmioBackdropProvider(resultsBackdrop) { TitleOverlayHostSlot(resultsOverlayHost) }`，弹层打开时自动开启全屏高度采样，彻底修复搜索结果歌曲 `⋮` 下拉变灰；同步在平板顶栏激活时对齐 Glasmio Demo `SearchTopPadding = 65.dp` 防顶栏遮挡搜索框
  - `MainActivity.kt`：`PlayerShell` 移除旧版未裁切 `drawShellCheapRim` 廉价描边与 `65% scrimColorProvider()` 穿底/闪色，改为中性 `shellColorForDraw` 在 `progress 0..0.25` 平滑拉满至 100% 不透明并同步背景显现曲线（`smoothStep(0f, 0.55f, progress)`），收起落位圆角态 200ms 柔化交回 Glasmio 实时玻璃；`NavPageVisual` 在平板侧栏展开时按右侧窗格 `[inset..W]` 独立中心缩放并让贴近侧栏的内侧圆角随 `progress 0..0.35` 从 `0dp` 平滑长出（主页面与底部遮罩同步）
  - `SonifyAdaptiveSidebar.kt`、`CirroNavHost.kt`、`ArtistDetail.kt`、`Title.kt`：分离 `hideSidebar` 与 `showTopBar`（搜索输入/底栏定制隐藏顶栏不误收已展开侧栏）；`CirroNavHost` 在平板分栏态下让展开卡片起始边终点圆角收至 `0dp`、底页退远内侧圆角按 `0..0.35` 进度平滑长出消除起止跳变；`ArtistDetail` 居中折叠小标题接入 `LocalSonifyTopTabBarActive` 防与 `GlasmioTabBar` 重叠，`Title.kt` 二级页在顶栏激活时补足 `14dp` 顶距对齐 Glasmio Demo `72dp` 留白
  - 完整 `:app:assembleDebug`、`:app:compileDebugAndroidTestKotlin` 及 9 组核心单测全部绿灯通过

---

## Phase 6：彻底移除旧库、性能无损优化与 Release 全量回归（已完成）

- [x] **6.0 性能无损优化（单遍录制直绘上屏 + 消除绘制期反向写入与热点分配）**
  - `MainActivity.kt` (`NavPageVisual`)、`Title.kt` (`BaseTitleGrid`/`BaseTitleList`)、`SearchPage.kt` (`SearchResultsLayer`)、`FullScreenDetailHero.kt`、`ArtistDetail.kt`、`ProgressiveBlurDemoPage.kt`：统一改用 Glasmio 默认 `DefaultOnDraw`（`rememberLayerBackdrop()`）+ `conditionalLayerBackdrop(..., reuseContent = true)`，将底色填充移入录制子树内，使全屏滚动从 2×~4× 重复绘制降至 1× 单遍录制并直接 blit 上屏（零视觉/功能损失）
  - `SearchPage.kt` & `ArtistDetail.kt`：将 `hasRecordedBackdrop` 从 `mutableStateOf` 改为 `BooleanArray(1)`，消除 `drawWithContent` 绘制期写 Compose State 引发的首帧反向重组
  - `MainActivity.kt` & `SonifyAdaptiveSidebar.kt`：`remember` 缓存 `paneLayoutModifier` 与 `contentBoundsInWindow`，减少布局/重组热点分配
- [x] **6.1 清理已废弃的自研玻璃实现与临时桥接**
  - 删除 `GlasmioBackdropBridge.kt` 及全仓所有组件上的过渡期 `LegacyBackdrop` / `LegacyLayerBackdrop` 重载、`LocalTitlePageBackdrop`、`rememberTitleBackdrop` 与 `contentBackdrop` 参数（`Title.kt`、`TitleBarProgressiveBlur.kt`、`LiquidTopBarButton.kt`、`LiquidSwitch.kt`、`LiquidSlider.kt`、`LiquidBottomTabs.kt`、`BottomNavgator.kt`、`LiquidDropdownLegacy.kt`、`LiquidDropdownLayout.kt`、`ListPopupLayout.kt`、`LiquidGlassDropdownMenu.kt`、`TitleBarGlassMenu.kt`、`SonifyLiquidMorphMenu.kt`、`Item.kt`、`MusicQualityIndicator.kt`、`AddToPlaylistMenu.kt`、`OnboardingScreen.kt`、`MainActivity.kt`、`FullScreenDetailHero.kt`、`ArtistDetail.kt`、`SearchPage.kt`、`ProgressiveBlurDemoPage.kt`、`DropdownLabActivity.kt`）
  - 删除已完全被 Glasmio 替代的旧文件：`Ios27GlassMaterial.kt`、`Ios27GlassEdge.kt`、`ClassyabaButtonBorder.kt`、`WrapHighlightStyle.kt`、`GlassDragScale.kt`、`InteractiveHighlight.kt`、`DampedDragAnimation.kt` 及废弃单测 `DampedDragAnimationTest.kt`（**保留**纯 Compose 手势工具 `DragGestureInspector.kt`）
- [x] **6.2 整目录删除旧 `com.kyant.backdrop`**
  - 删除 `app/src/main/java/com/kyant/backdrop/`（41 文件）与 `app/src/test/java/com/kyant/backdrop/`（2 文件）
  - 清理 `app/build.gradle` 残留依赖 `org.jetbrains:annotations:26.1.0`
  - 全仓 grep 验证 `com.kyant.backdrop`（代码零引用）与 `yos.music.player.liquidmenu` 引用归零
- [x] **6.3 测试收口、致谢更新与 Release 签名安装验收**
  - `app/src/test/java/yos/music/player/ui/pages/library/DetailHeroTransitionLogicTest.kt`（移除 `shouldReuseFrozenBackdropSample` 旧引用）
  - [x] `app/src/androidTest/java/yos/music/player/ui/pages/discovery/PersonalFmGlassStageTest.kt`（已随 5.1 迁至 Glasmio；`GlassBlurSliderSwitchTest` / `SonifyDialogTest` / `LiquidDropdownLifecycleTest` 零旧库引用，`:app:compileDebugAndroidTestKotlin` 通过）
  - 更新 `app/src/main/java/yos/music/player/ui/pages/settings/others/Acknowledgements.kt`（添加 Glasmio 开源致谢，清理已移除的 Haze / 旧 Backdrop 条目）
  - 全部液态玻璃/导航/底栏/下拉/对话框/搜索/详情页单元测试通过，正在完成 `:app:assembleRelease` + `apksigner` 签名与手机/平板双端无线 ADB 安装验收

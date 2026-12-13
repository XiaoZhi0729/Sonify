package yos.music.player.ui.widgets.dropdown

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.liquidmenu.GlassAppearance
import yos.music.player.liquidmenu.InteractiveHighlight
import yos.music.player.liquidmenu.LiquidMenuMorphMotion
import yos.music.player.liquidmenu.LiquidMenuMorphSurface
import yos.music.player.liquidmenu.LocalGlassAppearance
import yos.music.player.liquidmenu.LocalGlassColors
import yos.music.player.liquidmenu.NavigationGlassMaterial
import yos.music.player.liquidmenu.ToolbarMenuPortal
import yos.music.player.liquidmenu.defaultGlassColors
import yos.music.player.liquidmenu.rememberMenuPanelFlex
import yos.music.player.liquidmenu.rememberSettledBackdrop
import yos.music.player.liquidmenu.render.rememberGlassMaterialContext
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import yos.music.player.ui.widgets.basic.LocalTitleBarAccentTint
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.frostedTopBarBorderColor
import yos.music.player.ui.widgets.liquid.frostedTopBarSurfaceColor
import yos.music.player.ui.widgets.liquid.glassBlurScale
import kotlin.math.roundToInt

/**
 * 展开态菜单圆角（对齐 iOS 27 / Glasmio 的 34dp 饱满水滴风格；极矮菜单自动在引擎内按半高收敛）。
 */
internal val SonifyLiquidMenuCornerRadius = 34.dp

/** 展开菜单相对屏幕安全区的默认水平/竖直留白，防止面板紧贴物理屏幕边缘。 */
private val MenuViewportInset = 10.dp

/** 二级堆叠展开时父面板退让比例（与 Miuix / 既有 Sonify 保持一致）。 */
private const val MenuRecedeScale = 0.95f
private const val MenuRecedeDimLight = 0.08f
private const val MenuRecedeDimDark = 0.14f

/**
 * 计算避让系统安全区与 Sonify 底部固定浮层（迷你播放条 + 底栏）后的菜单可用视口（像素）。
 *
 * 提取为纯函数以便 JVM 单元测试覆盖所有边界条件。
 */
internal fun computeSonifyMenuSafeViewport(
    windowSize: IntSize,
    safeLeft: Int,
    safeTop: Int,
    safeRight: Int,
    safeBottom: Int,
    bottomOverlayPx: Int,
    edgeInsetPx: Int,
): IntRect {
    val w = windowSize.width.coerceAtLeast(1)
    val h = windowSize.height.coerceAtLeast(1)
    val left = (safeLeft + edgeInsetPx).coerceIn(0, (w - 1).coerceAtLeast(0))
    val right = (w - safeRight - edgeInsetPx).coerceIn(left + 1, w)
    val top = (safeTop + edgeInsetPx).coerceIn(0, (h - 1).coerceAtLeast(0))
    val effectiveBottomInset = maxOf(safeBottom, bottomOverlayPx) + edgeInsetPx
    val bottom = (h - effectiveBottomInset).coerceIn(top + 1, h)
    return IntRect(left = left, top = top, right = right, bottom = bottom)
}

/**
 * 解析菜单布局结果，用于通知外部触发区跟随与锚点方向。
 */
internal data class SonifyMenuResolvedLayout(
    val menuOffsetInWindow: IntOffset,
    val menuSize: IntSize,
    val opensAbove: Boolean,
    val showBelow: Boolean,
    val isRightAligned: Boolean,
    val isCentered: Boolean,
    val transformOrigin: TransformOrigin,
)

/**
 * Sonify 统一液态玻璃下拉菜单核心引擎（驱动全 App 三套下拉入口）。
 *
 * 完整融合 Glasmio 0.1.6 的双水滴高斯 SDF 变形、21 通道解析阻尼弹簧、前景 Portal 透镜折射、
 * 速度响应弹性形变（[MenuPanelFlex]）与 iOS 27 `RegularMedium` 光学材质，同时修复 MeloX/Glasmio 的
 * 全部细节不足：
 * - `SubcomposeLayout` 实测内容真实宽高（配合 `LiquidDropdownColumn` 200~288dp 自适应 + `verticalScroll`）；
 * - 自动避让 `WindowInsets.safeDrawing` 与 `LocalBottomOverlayHeight`（迷你播放条 + 底栏）；
 * - 动态内容改高平滑追随（`liquidMotion.animateToTarget`，如歌曲菜单切入加歌单面板）；
 * - 零双倍录屏直连 Sonify 既有 [Backdrop]，同窗口 `LocalTitleOverlayHost` 原子交接零闪烁；
 * - 完整支持长按不松手滑选、预测性返回跟手缩回、二级堆叠退让、`BarBlurEffect`/`glassBlurScale`/封面取色联动。
 */
@Composable
internal fun SonifyLiquidMorphMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit = {},
    backdrop: Backdrop?,
    anchorBoundsInWindow: IntRect,
    positionProvider: PopupPositionProvider = liquidDropdownPositionProvider(),
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.End,
    alignCenterHorizontally: Boolean = false,
    sourceHasGlassBackground: Boolean = false,
    sourceMaterial: NavigationGlassMaterial? = null,
    sourceFrostRadius: Dp? = null,
    sourcePortal: ToolbarMenuPortal? = null,
    bottomInset: Dp = LocalBottomOverlayHeight.current,
    maxHeight: Dp? = null,
    minWidth: Dp = ListPopupDefaults.MinWidth,
    cornerRadius: Dp = SonifyLiquidMenuCornerRadius,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    dragSelectState: DropdownPanelDragSelectState? = null,
    recedeFraction: (() -> Float)? = null,
    surfaceAlpha: Float? = null,
    zIndex: Float = 0f,
    forceWindowHost: Boolean = false,
    settledRefreshIntervalMs: Long = 0L,
    onMorphActiveChanged: ((Boolean) -> Unit)? = null,
    onMorphFraction: ((Float) -> Unit)? = null,
    onLayoutResolved: ((SonifyMenuResolvedLayout) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentOnDismissFinished by rememberUpdatedState(onDismissFinished)
    val currentOnMorphActiveChanged by rememberUpdatedState(onMorphActiveChanged)
    val currentOnMorphFraction by rememberUpdatedState(onMorphFraction)
    val currentOnLayoutResolved by rememberUpdatedState(onLayoutResolved)
    val currentAnchorBounds by rememberUpdatedState(anchorBoundsInWindow)
    val currentContent by rememberUpdatedState(content)

    var popupAlive by remember { mutableStateOf(false) }
    val liquidMotion = remember { LiquidMenuMorphMotion() }
    val predictiveBackProgress = remember { Animatable(0f) }

    // 记录最近一次有效目标尺寸与锚点（退场期间锚点/内容变化不跳变）
    var resolvedLayout by remember { mutableStateOf<SonifyMenuResolvedLayout?>(null) }
    var hostOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var hostOriginInScreen by remember { mutableStateOf(Offset.Zero) }
    var windowToScreenOffset by remember { mutableStateOf(Offset.Zero) }
    var initializedSession by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val hostView = LocalView.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx() }

    DisposableEffect(Unit) {
        onDispose {
            currentOnMorphActiveChanged?.invoke(false)
        }
    }

    // 同步 window <-> screen 坐标差（同窗口 OverlayHost 下两者通常只差状态栏/多窗偏移，Popup 子窗口也能精确对齐）
    fun refreshWindowScreenOffset(): Offset {
        val screen = IntArray(2)
        val window = IntArray(2)
        hostView.getLocationOnScreen(screen)
        hostView.getLocationInWindow(window)
        return Offset((screen[0] - window[0]).toFloat(), (screen[1] - window[1]).toFloat())
    }

    // 驱动展开/收起物理时间线（支持半途打断无缝反向，保持全部 21 个弹簧通道的实时速度）
    LaunchedEffect(show) {
        if (show) {
            windowToScreenOffset = refreshWindowScreenOffset()
            popupAlive = true
            predictiveBackProgress.snapTo(0f)
            // 等待首帧 Layout 测出真实目标 Rect（仅测量一次，零双倍组合）
            val layout = resolvedLayout ?: snapshotFlow { resolvedLayout }.first { it != null }!!
            val anchor = currentAnchorBounds
            val sourceRect = anchorRectToScreen(anchor, windowToScreenOffset)
            val targetRect = menuRectToScreen(layout, windowToScreenOffset)
            if (!initializedSession || !liquidMotion.initialized) {
                liquidMotion.initialize(
                    source = sourceRect,
                    target = targetRect,
                    targetRadius = cornerRadiusPx,
                    density = density.density,
                )
                liquidMotion.setOpeningDirection(layout.opensAbove)
                initializedSession = true
            } else {
                liquidMotion.setOpeningDirection(layout.opensAbove)
                liquidMotion.updateTarget(targetRect, cornerRadiusPx)
            }
            currentOnMorphActiveChanged?.invoke(true)
            liquidMotion.animateTo(expanded = true)
        } else {
            if (!popupAlive) {
                currentOnMorphActiveChanged?.invoke(false)
                return@LaunchedEffect
            }
            if (liquidMotion.initialized) {
                resolvedLayout?.let { liquidMotion.setOpeningDirection(it.opensAbove) }
                val anchor = currentAnchorBounds
                if (anchor != IntRect.Zero && anchor.width > 0 && anchor.height > 0) {
                    val freshSource = anchorRectToScreen(anchor, refreshWindowScreenOffset())
                    liquidMotion.updateSource(freshSource)
                }
                liquidMotion.animateTo(expanded = false)
            }
            predictiveBackProgress.snapTo(0f)
            initializedSession = false
            resolvedLayout = null
            popupAlive = false
            currentOnMorphActiveChanged?.invoke(false)
            currentOnDismissFinished()
        }
    }

    // 展开期间内容高度动态变化（例如 AddToPlaylistMenu 切入歌单选择页）→ 平滑追随目标尺寸，不重启光学阶段
    LaunchedEffect(popupAlive, show) {
        if (!popupAlive || !show) return@LaunchedEffect
        snapshotFlow { resolvedLayout }.collect { layout ->
            if (layout != null && liquidMotion.initialized && initializedSession) {
                val targetRect = menuRectToScreen(layout, windowToScreenOffset)
                liquidMotion.animateToTarget(targetRect, cornerRadiusPx)
            }
        }
    }

    // 把实时展开进度回传给触发区跟随与长按滑选状态
    LaunchedEffect(popupAlive) {
        if (!popupAlive) return@LaunchedEffect
        snapshotFlow {
            if (!liquidMotion.initialized) 0f else liquidMotion.frame.contentProgress
        }.collect { progress ->
            currentOnMorphFraction?.invoke(progress)
        }
    }

    // 登记进度供面板外触发区长按手势判断命中时机
    dragSelectState?.registerFraction {
        if (!liquidMotion.initialized) 0f else liquidMotion.frame.contentProgress
    }

    if (!show && !popupAlive) return
    if (anchorBoundsInWindow == IntRect.Zero || anchorBoundsInWindow.width <= 0 || anchorBoundsInWindow.height <= 0) {
        return
    }

    val isDark = isDropdownDarkTheme()
    val glassOn = isDropdownGlassEnabled()
    val blurScale = glassBlurScale
    val frostedScale = frostedBlurScale
    val accentTint = LocalTitleBarAccentTint.current
    val primaryAccent = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val glassColors = remember(isDark, primaryAccent) {
        defaultGlassColors(isDark = isDark, accent = primaryAccent)
    }
    val glassAppearance = remember(glassOn) {
        GlassAppearance(liquidGlassEnabled = glassOn)
    }
    val bridgedBackdrop = rememberLiquidMenuBackdrop(backdrop)
    val safeDrawingInsets = WindowInsets.safeDrawing
    val layoutDirection = LocalLayoutDirection.current
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    DropdownPopupHost(
        visible = popupAlive,
        zIndex = zIndex,
        forceWindow = forceWindowHost,
    ) {
        val navBackState = rememberNavigationBack()
        val predictiveBackEnabled = LocalPredictiveBackEnabled.current

        navBackState.handler(
            enabled = show,
            onBackCompleted = { currentOnDismiss() },
            onBackCancelled = {
                coroutineScope.launch {
                    predictiveBackProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                    )
                }
            },
        )

        LaunchedEffect(Unit) {
            snapshotFlow { navBackState.backProgress() }.collect { progress ->
                if (progress != null && predictiveBackEnabled) {
                    predictiveBackProgress.snapTo(progress)
                }
            }
        }

        val highlight = remember(coroutineScope) { InteractiveHighlight(coroutineScope) }
        val opensAbove = resolvedLayout?.opensAbove ?: false
        val panelFlex = rememberMenuPanelFlex(
            opensAbove = opensAbove,
            dragOrigin = { dragSelectState?.activeDragOriginInScreen },
            dragPosition = { dragSelectState?.activeDragPositionInScreen },
            isReady = {
                show && liquidMotion.initialized && liquidMotion.frame.contentProgress >= 0.5f
            },
        )

        // 动效期间（350ms）冻结背景抓拍 → HWUI 0 次重遍历整页；落定后按需刷新（播放页自动节流防掉帧）
        val settledBackdrop = rememberSettledBackdrop(
            backdrop = bridgedBackdrop,
            sourceView = hostView,
            isSettled = {
                show && liquidMotion.isExpandedSettled &&
                    panelFlex.isSettled &&
                    predictiveBackProgress.value <= 0.001f
            },
            minRefreshIntervalMs = settledRefreshIntervalMs,
        )

        val shaderPrograms = remember { LiquidMenuSharedPrograms.obtain() }
        val bottomInsetPx = with(density) { bottomInset.roundToPx() }
        val edgeInsetPx = with(density) { MenuViewportInset.roundToPx() }
        val minWidthPx = with(density) { minWidth.roundToPx() }
        val maxHeightPx = maxHeight?.let { with(density) { it.roundToPx() } }

        // 面板内坐标节点：用于把本地触摸坐标换算为屏幕坐标喂给 MenuPanelFlex
        val panelCoordsHolder = remember { object { var coords: LayoutCoordinates? = null } }
        val dismissRequest: () -> Unit = remember { { currentOnDismiss() } }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    hostOriginInWindow = coords.positionInWindow()
                    hostOriginInScreen = coords.localToScreen(Offset.Zero)
                    windowToScreenOffset = hostOriginInScreen - hostOriginInWindow
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { dismissRequest() })
                },
        ) {
            val activeLayout = resolvedLayout
            val menuScreenOrigin = if (activeLayout != null) {
                Offset(
                    x = activeLayout.menuOffsetInWindow.x.toFloat() + windowToScreenOffset.x,
                    y = activeLayout.menuOffsetInWindow.y.toFloat() + windowToScreenOffset.y,
                )
            } else {
                Offset.Zero
            }
            val currentTransformOrigin = activeLayout?.transformOrigin ?: TransformOrigin(1f, 0f)
            val panelDragModifier = if (dragSelectState != null) {
                Modifier.dropdownPanelDragSelect(
                    state = dragSelectState,
                    fraction = {
                        if (!liquidMotion.initialized) 0f else liquidMotion.frame.contentProgress
                    },
                    hapticFeedback = hapticFeedback,
                    onPointerDown = { localPos ->
                        val screen = panelCoordsHolder.coords
                            ?.takeIf { it.isAttached }
                            ?.localToScreen(localPos)
                        if (screen != null) {
                            dragSelectState.updateScreenDrag(screen, screen)
                        }
                    },
                    onPointerMove = { localPos ->
                        val screen = panelCoordsHolder.coords
                            ?.takeIf { it.isAttached }
                            ?.localToScreen(localPos)
                        if (screen != null) {
                            val origin = dragSelectState.activeDragOriginInScreen ?: screen
                            dragSelectState.updateScreenDrag(origin, screen)
                        }
                    },
                    onPointerUp = {
                        dragSelectState.clearScreenDrag()
                    },
                )
            } else {
                Modifier
            }

            val combinedScale: () -> Float = {
                val recede = recedeFraction?.invoke()?.coerceIn(0f, 1f) ?: 0f
                val recedeScale = 1f - (1f - MenuRecedeScale) * recede
                val back = predictiveBackProgress.value.coerceIn(0f, 1f)
                val backScale = 1f - 0.14f * back
                recedeScale * backScale
            }
            val recedeDim: () -> Float = {
                val recede = recedeFraction?.invoke()?.coerceIn(0f, 1f) ?: 0f
                recede * if (isDark) MenuRecedeDimDark else MenuRecedeDimLight
            }
            val effectiveTint = accentTint?.takeIf { it.alpha > 0.005f }?.let { tint ->
                // 控制封面取色叠加力度，既与顶栏/底栏色温呼应，又不掩盖 iOS 27 玻璃的高通透感
                tint.copy(alpha = (tint.alpha * 0.55f).coerceAtMost(0.18f))
            }

            // 单次 Layout 测量与摆放（零双倍组合、零 Subcompose 槽位开销、真实宽高永不裁切）
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    Box(
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                panelCoordsHolder.coords = coords
                                val rootBounds = coords.boundsInRoot()
                                dragSelectState?.let { ds ->
                                    ds.panelLeftInRoot = rootBounds.left
                                    ds.panelTopInRoot = rootBounds.top
                                }
                                val screenPos = coords.localToScreen(Offset.Zero)
                                panelFlex.bounds = Rect(
                                    screenPos,
                                    Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                                )
                            }
                            .graphicsLayer {
                                // 预测性返回轻微向触发锚点拉回，增强物理跟手感
                                val back = predictiveBackProgress.value.coerceIn(0f, 1f)
                                if (back > 0.001f) {
                                    val sourceCenter = anchorRectToScreen(currentAnchorBounds, windowToScreenOffset).center
                                    val menuCenter = menuScreenOrigin + Offset(size.width * 0.5f, size.height * 0.5f)
                                    val pull = (sourceCenter - menuCenter) * (back * 0.22f)
                                    translationX = pull.x
                                    translationY = pull.y
                                }
                            },
                        propagateMinConstraints = true,
                    ) {
                        if (glassOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            CompositionLocalProvider(
                                LocalGlassColors provides glassColors,
                                LocalGlassAppearance provides glassAppearance,
                                LocalDismissState provides dismissRequest,
                                LocalDropdownPanelDragSelect provides dragSelectState,
                            ) {
                                val materialContext = rememberGlassMaterialContext(
                                    sampleBackdrop = false,
                                    inheritLuminance = false,
                                )
                                LiquidMenuMorphSurface(
                                    motion = liquidMotion,
                                    screenOrigin = menuScreenOrigin,
                                    backdrop = settledBackdrop,
                                    exportChildBackdrop = false,
                                    sourcePortal = sourcePortal,
                                    shaderPrograms = shaderPrograms,
                                    menuScale = combinedScale,
                                    transformOrigin = currentTransformOrigin,
                                    highlight = highlight,
                                    sourceHasGlassBackground = sourceHasGlassBackground,
                                    sourceMaterial = sourceMaterial,
                                    sourceFrostRadius = sourceFrostRadius,
                                    materialContext = materialContext,
                                    contentModifier = panelDragModifier,
                                    panelTransform = {
                                        panelFlex.applyTo(this, liquidMotion.frame.contentProgress)
                                    },
                                    menuScaleOrigin = currentTransformOrigin,
                                    blurScale = blurScale,
                                    surfaceTintOverlay = effectiveTint,
                                    contentPadding = contentPadding,
                                    recedeDimAlpha = recedeDim,
                                ) {
                                    currentContent()
                                }
                            }
                        } else {
                            // 液态玻璃关闭（BarBlurEffect == false）或低版本 Android (< 12)：
                            // 保留同款 21 通道弹簧变形 + 速度弹性形变，材质切为超轻磨砂/半透明面。
                            FrostedOrFallbackMorphPanel(
                                motion = liquidMotion,
                                screenOrigin = menuScreenOrigin,
                                backdrop = backdrop,
                                isDark = isDark,
                                glassOn = glassOn,
                                frostedScale = frostedScale,
                                surfaceAlpha = surfaceAlpha,
                                accentTint = effectiveTint,
                                cornerRadius = cornerRadius,
                                menuScale = combinedScale,
                                transformOrigin = currentTransformOrigin,
                                recedeDimAlpha = recedeDim,
                                panelTransform = {
                                    panelFlex.applyTo(this, liquidMotion.frame.contentProgress)
                                },
                                contentModifier = panelDragModifier,
                                dismissRequest = dismissRequest,
                                dragSelectState = dragSelectState,
                                content = currentContent,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val hostWindowSize = IntSize(constraints.maxWidth, constraints.maxHeight)
                val safeViewport = computeSonifyMenuSafeViewport(
                    windowSize = hostWindowSize,
                    safeLeft = safeDrawingInsets.getLeft(this, layoutDirection),
                    safeTop = safeDrawingInsets.getTop(this),
                    safeRight = safeDrawingInsets.getRight(this, layoutDirection),
                    safeBottom = safeDrawingInsets.getBottom(this),
                    bottomOverlayPx = bottomInsetPx,
                    edgeInsetPx = edgeInsetPx,
                )

                val availableW = safeViewport.width.coerceAtLeast(1)
                val availableH = (maxHeightPx?.coerceAtMost(safeViewport.height) ?: safeViewport.height)
                    .coerceAtLeast(1)
                val resolvedMinW = minWidthPx.coerceAtMost(availableW)

                val contentConstraints = Constraints(
                    minWidth = resolvedMinW,
                    maxWidth = availableW,
                    minHeight = 0,
                    maxHeight = availableH,
                )
                val surfacePlaceable = measurables.first().measure(contentConstraints)
                val menuSize = IntSize(
                    width = surfacePlaceable.width.coerceIn(1, availableW),
                    height = surfacePlaceable.height.coerceIn(1, availableH),
                )

                val marginPadding = positionProvider.getMargins()
                val popupMargin = IntRect(
                    left = marginPadding.calculateLeftPadding(layoutDirection).roundToPx(),
                    top = marginPadding.calculateTopPadding().roundToPx(),
                    right = marginPadding.calculateRightPadding(layoutDirection).roundToPx(),
                    bottom = marginPadding.calculateBottomPadding().roundToPx(),
                )
                val positionResult = positionProvider.calculatePosition(
                    anchorBounds = anchorBoundsInWindow,
                    windowBounds = safeViewport,
                    layoutDirection = layoutDirection,
                    popupContentSize = menuSize,
                    popupMargin = popupMargin,
                    alignment = alignment,
                )
                val clampedX = positionResult.offset.x.coerceIn(
                    safeViewport.left,
                    (safeViewport.right - menuSize.width).coerceAtLeast(safeViewport.left),
                )
                val clampedY = positionResult.offset.y.coerceIn(
                    safeViewport.top,
                    (safeViewport.bottom - menuSize.height).coerceAtLeast(safeViewport.top),
                )
                val clampedOffset = IntOffset(clampedX, clampedY)
                val (layoutPos, baseTransformOrigin) = resolvePopupAnchors(
                    positionResult = positionResult,
                    calculatedOffset = clampedOffset,
                    popupContentSize = menuSize,
                    parentBounds = anchorBoundsInWindow,
                    alignment = alignment,
                    layoutDirection = layoutDirection,
                )
                val transformOrigin = if (alignCenterHorizontally) {
                    TransformOrigin(0.5f, baseTransformOrigin.pivotFractionY)
                } else {
                    baseTransformOrigin
                }
                val nextLayout = SonifyMenuResolvedLayout(
                    menuOffsetInWindow = clampedOffset,
                    menuSize = menuSize,
                    opensAbove = layoutPos.showAbove,
                    showBelow = layoutPos.showBelow,
                    isRightAligned = !alignCenterHorizontally && layoutPos.isRightAligned,
                    isCentered = alignCenterHorizontally || (!layoutPos.isRightAligned && transformOrigin.pivotFractionX in 0.45f..0.55f),
                    transformOrigin = transformOrigin,
                )
                if (resolvedLayout != nextLayout) {
                    resolvedLayout = nextLayout
                    currentOnLayoutResolved?.invoke(nextLayout)
                }

                val placeX = (clampedOffset.x - hostOriginInWindow.x.roundToInt())
                val placeY = (clampedOffset.y - hostOriginInWindow.y.roundToInt())
                layout(constraints.maxWidth, constraints.maxHeight) {
                    surfacePlaceable.place(placeX, placeY)
                }
            }
        }
    }
}

/**
 * 关闭液态玻璃（磨砂模式）或 Android 11 及以下设备的轻量化变形表面：
 * 保持同一套 21 通道弹簧与速度弹性，消除折射/高斯场计算，整帧渲染 < 1ms。
 */
@Composable
private fun FrostedOrFallbackMorphPanel(
    motion: LiquidMenuMorphMotion,
    screenOrigin: Offset,
    backdrop: Backdrop?,
    isDark: Boolean,
    glassOn: Boolean,
    frostedScale: Float,
    surfaceAlpha: Float?,
    accentTint: Color?,
    cornerRadius: Dp,
    menuScale: () -> Float,
    transformOrigin: TransformOrigin,
    recedeDimAlpha: () -> Float,
    panelTransform: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit,
    contentModifier: Modifier,
    dismissRequest: () -> Unit,
    dragSelectState: DropdownPanelDragSelectState?,
    content: @Composable () -> Unit,
) {
    val frame = motion.frame
    val localBounds = frame.bounds.translate(-screenOrigin)
    val shape = remember(cornerRadius) { squircle(cornerRadius) }
    val shapeProvider = remember(shape) { { shape } }
    val surfaceColor = if (!glassOn) {
        frostedTopBarSurfaceColor(!isDark)
    } else {
        (if (isDark) Color(0xFF1C1C1E) else Color.White).copy(
            alpha = surfaceAlpha ?: if (isDark) 0.88f else 0.92f,
        )
    }
    val borderColor = frostedTopBarBorderColor(!isDark)
    val frostedEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(frostedScale) {
        { blur(TitleBarFrostedBlurDp.toPx() * frostedScale) }
    }
    val surfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(surfaceColor, accentTint) {
            {
                drawRect(surfaceColor)
                if (accentTint != null && accentTint.alpha > 0.005f) {
                    drawRect(accentTint)
                }
            }
        }

    Box(
        modifier = Modifier
            .graphicsLayer {
                if (!motion.initialized) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val scale = menuScale()
                this.transformOrigin = TransformOrigin(0f, 0f)
                val sx = (localBounds.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                val sy = (localBounds.height / size.height.coerceAtLeast(1f)).coerceAtLeast(0.01f)
                scaleX = sx * scale
                scaleY = sy * scale
                translationX = localBounds.left + (1f - scale) * transformOrigin.pivotFractionX * localBounds.width
                translationY = localBounds.top + (1f - scale) * transformOrigin.pivotFractionY * localBounds.height
                alpha = frame.contentProgress.coerceIn(0f, 1f)
            }
            .graphicsLayer(panelTransform)
            .clip(shape)
            .then(
                if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = shapeProvider,
                        effects = frostedEffects,
                        highlight = null,
                        shadow = null,
                        onDrawSurface = surfaceDraw,
                    )
                } else {
                    Modifier.background(surfaceColor, shape)
                }
            )
            .border(TitleBarFrostedBorderWidth, borderColor, shape)
            .drawBehind {
                val dim = recedeDimAlpha().coerceIn(0f, 1f)
                if (dim > 0.001f) drawRect(Color.Black.copy(alpha = dim))
            }
            .then(contentModifier),
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(
            LocalDismissState provides dismissRequest,
            LocalDropdownPanelDragSelect provides dragSelectState,
        ) {
            content()
        }
    }
}

private fun anchorRectToScreen(anchorInWindow: IntRect, windowToScreen: Offset): Rect = Rect(
    left = anchorInWindow.left.toFloat() + windowToScreen.x,
    top = anchorInWindow.top.toFloat() + windowToScreen.y,
    right = anchorInWindow.right.toFloat() + windowToScreen.x,
    bottom = anchorInWindow.bottom.toFloat() + windowToScreen.y,
)

private fun menuRectToScreen(layout: SonifyMenuResolvedLayout, windowToScreen: Offset): Rect = Rect(
    left = layout.menuOffsetInWindow.x.toFloat() + windowToScreen.x,
    top = layout.menuOffsetInWindow.y.toFloat() + windowToScreen.y,
    right = (layout.menuOffsetInWindow.x + layout.menuSize.width).toFloat() + windowToScreen.x,
    bottom = (layout.menuOffsetInWindow.y + layout.menuSize.height).toFloat() + windowToScreen.y,
)

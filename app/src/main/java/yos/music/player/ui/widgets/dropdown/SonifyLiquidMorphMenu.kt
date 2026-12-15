package yos.music.player.ui.widgets.dropdown

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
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
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.InteractiveHighlight
import io.github.neoruaa.glasmio.glass.LiquidMenuMorphMotion
import io.github.neoruaa.glasmio.glass.LiquidMenuMorphSurface
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.ToolbarMenuPortal
import io.github.neoruaa.glasmio.glass.rememberSettledBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop as GlasmioBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.ui.widgets.basic.LocalBottomOverlayHeight
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.frostedTopBarBorderColor
import yos.music.player.ui.widgets.liquid.frostedTopBarSurfaceColor
import kotlin.math.roundToInt

/**
 * 展开态菜单圆角（对齐 iOS 27 / Glasmio 的 34dp 饱满水滴风格；极矮菜单自动在引擎内按半高收敛）。
 */
internal val SonifyLiquidMenuCornerRadius = 34.dp

/** 展开菜单相对屏幕安全区的默认水平/竖直留白，防止面板紧贴物理屏幕边缘。 */
private val MenuViewportInset = 10.dp

/** 官方 Glasmio [LiquidMenuMorphSurface] 内部固定 `Column.padding(10.dp)` 的内边距。 */
private val GlasmioMorphBuiltInPadding = 10.dp

/** 二级级联菜单展开时父面板退让比例（1:1 对齐 Glasmio `IosCascadingMenu.kt` 的 `1f - 0.03f * geometry`）。 */
private const val MenuRecedeScale = 0.97f

/**
 * 提供给 [SonifyLiquidMorphMenu] `overlayContent` 插槽（例如 1:1 复刻 Glasmio `IosCascadingMenu` 的二级级联菜单）
 * 的同层坐标与背景采样上下文。
 */
data class SonifyMenuOverlayScope(
    val parentBoundsInWindow: Rect,
    val anchorBoundsInWindow: Rect,
    val hostOriginInWindow: Offset,
    val windowToScreenOffset: Offset,
    val safeViewportInWindow: IntRect,
    val backdrop: GlasmioBackdrop,
    val menuAlpha: () -> Float,
    val parentContentCoordinates: () -> LayoutCoordinates?,
)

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
 * Sonify 统一液态玻璃下拉菜单核心引擎（正式切换至 Glasmio 0.1.6 `glasmio-glass`）。
 *
 * - 液态玻璃模式：调用 Glasmio 原生 [LiquidMenuMorphSurface]（双水滴高斯 SDF + 21 通道弹簧 +
 *   前景 Portal 折射 + `GlassAppearance.glassDiffusion` 联动 + 速度响应弹性 [MenuPanelFlex]）。
 * - 尺寸契约：先通过 1 帧不可见测量宿主测出真实内容宽高，再以精确固定尺寸驱动
 *   [LiquidMenuMorphSurface]；内部以可移动内容 `movableContentOf` + 动态重测支持菜单展开期
 *   实时变高（`liquidMotion.animateToTarget`），零双倍组合、零整屏撑大。
 * - 混色模糊模式：保留同一套 21 通道弹簧与速度弹性，材质切至 Glasmio `drawBackdrop` + `blur`。
 */
@SuppressLint("RestrictedApi")
@Composable
internal fun SonifyLiquidMorphMenu(
    show: Boolean,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit = {},
    glasmioBackdrop: GlasmioBackdrop? = null,
    anchorBoundsInWindow: IntRect,
    positionProvider: PopupPositionProvider = liquidDropdownPositionProvider(),
    alignment: PopupPositionProvider.Align = PopupPositionProvider.Align.End,
    alignCenterHorizontally: Boolean = false,
    sourceHasGlassBackground: Boolean = false,
    sourceMaterial: NavigationGlassMaterial? = null,
    sourceFrostRadius: Dp? = null,
    sourcePortal: ToolbarMenuPortal? = null,
    sourceAnchorState: GlasmioMenuAnchorState? = null,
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
    backEnabled: Boolean = true,
    onMorphActiveChanged: ((Boolean) -> Unit)? = null,
    onMorphFraction: ((Float) -> Unit)? = null,
    onLayoutResolved: ((SonifyMenuResolvedLayout) -> Unit)? = null,
    overlayContent: (@Composable BoxScope.(SonifyMenuOverlayScope) -> Unit)? = null,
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
    var measuredContentSize by remember { mutableStateOf<IntSize?>(null) }
    var hostOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var hostOriginInScreen by remember { mutableStateOf(Offset.Zero) }
    var hostPositioned by remember { mutableStateOf(false) }
    var windowToScreenOffset by remember { mutableStateOf(Offset.Zero) }
    var lastSafeViewport by remember { mutableStateOf(IntRect.Zero) }
    var initializedSession by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val hostView = LocalView.current
    val cornerRadiusPx = with(density) { cornerRadius.toPx() }
    val builtInPadPx = with(density) { GlasmioMorphBuiltInPadding.roundToPx() }

    DisposableEffect(sourceAnchorState) {
        onDispose { sourceAnchorState?.release() }
    }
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
                val capturedSource = sourceAnchorState?.let { source ->
                    source.acquire(hideSource = false)?.takeIf { source.portal != null }
                }
                val morphSource = capturedSource?.translate(windowToScreenOffset) ?: sourceRect
                liquidMotion.initialize(
                    source = morphSource,
                    target = targetRect,
                    targetRadius = cornerRadiusPx,
                    density = density.density,
                    through = sourceAnchorState?.previewBounds?.takeIf { capturedSource != null }
                        ?.translate(windowToScreenOffset) ?: morphSource,
                )
                liquidMotion.setOpeningDirection(layout.opensAbove)
                initializedSession = true
                if (capturedSource != null) {
                    // The same frame picks up the recorded button at its original position.
                    sourceAnchorState.hideLiveSource()
                    withFrameNanos { }
                }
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
                val liveSource = sourceAnchorState?.takeIf { it.isLiveSourceHidden }?.liveBounds
                if (liveSource != null) {
                    val screenOffset = refreshWindowScreenOffset()
                    liquidMotion.updateSource(
                        source = liveSource.translate(screenOffset),
                        through = (sourceAnchorState.previewBounds ?: liveSource).translate(screenOffset),
                    )
                } else if (anchor != IntRect.Zero && anchor.width > 0 && anchor.height > 0) {
                    val freshSource = anchorRectToScreen(anchor, refreshWindowScreenOffset())
                    liquidMotion.updateSource(freshSource)
                }
                liquidMotion.animateTo(expanded = false)
            }
            predictiveBackProgress.snapTo(0f)
            sourceAnchorState?.release()
            initializedSession = false
            resolvedLayout = null
            measuredContentSize = null
            hostPositioned = false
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
    val frostedScale = frostedBlurScale
    // 1:1 沿用 GlasmioTheme 的原生 GlassColors 与 GlassAppearance，不再手工覆写材质与 tint
    val glassColors = LocalGlassColors.current
    val glassAppearance = LocalGlassAppearance.current
    val pageGlasmioBackdrop = LocalTitlePageGlasmioBackdrop.current
    val resolvedGlasmioBackdrop: GlasmioBackdrop = when {
        glasmioBackdrop != null -> glasmioBackdrop
        pageGlasmioBackdrop != null -> pageGlasmioBackdrop
        else -> remember { emptyBackdrop() }
    }
    val hasLiveBackdrop = glasmioBackdrop != null || pageGlasmioBackdrop != null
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
            enabled = show && backEnabled,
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

        // 动效期间冻结背景抓拍 → HWUI 0 次重遍历整页；落定后按需刷新（播放页自动节流防掉帧）
        val throttleHolder = remember { object { var lastMs = 0L } }
        val settledBackdrop = rememberSettledBackdrop(
            backdrop = resolvedGlasmioBackdrop,
            sourceView = hostView,
            isSettled = {
                val ready = show && liquidMotion.isExpandedSettled &&
                    panelFlex.isSettled &&
                    predictiveBackProgress.value <= 0.001f
                if (!ready || settledRefreshIntervalMs <= 0L) {
                    ready
                } else {
                    val now = SystemClock.uptimeMillis()
                    if (now - throttleHolder.lastMs >= settledRefreshIntervalMs) {
                        throttleHolder.lastMs = now
                        true
                    } else {
                        false
                    }
                }
            },
        )

        val shaderPrograms = remember { LiquidMenuSharedPrograms.obtain() }
        val bottomInsetPx = with(density) { bottomInset.roundToPx() }
        val edgeInsetPx = with(density) { MenuViewportInset.roundToPx() }
        val minWidthPx = with(density) { minWidth.roundToPx() }
        val maxHeightPx = maxHeight?.let { with(density) { it.roundToPx() } }

        // 面板内坐标节点：用于把本地触摸坐标换算为屏幕坐标喂给 MenuPanelFlex，以及给二级级联提供无缩放基准坐标
        val panelCoordsHolder = remember { object { var coords: LayoutCoordinates? = null } }
        val contentCoordsHolder = remember { object { var coords: LayoutCoordinates? = null } }
        val parentContentCoordsProvider = remember(contentCoordsHolder) { { contentCoordsHolder.coords } }
        val dismissRequest: () -> Unit = remember { { currentOnDismiss() } }
        val viewportConstraintsHolder = remember {
            object {
                var minW = 0
                var maxW = Constraints.Infinity
                var maxH = Constraints.Infinity
            }
        }
        val frostedSource = if (!glassOn && sourceAnchorState != null) {
            val paint = remember { Paint() }
            Modifier.drawWithContent {
                drawContent()
                if (!liquidMotion.initialized || !sourceAnchorState.isLiveSourceHidden) return@drawWithContent
                val portal = sourceAnchorState.portal ?: return@drawWithContent
                val frame = liquidMotion.frame
                val target = frame.sourceLobe?.translate(-hostOriginInScreen) ?: return@drawWithContent
                if (frame.sourceOpacity <= 0f) return@drawWithContent
                val crop = portal.currentSourceBounds
                paint.alpha = frame.sourceOpacity
                // Use the same moving source as the liquid surface, over the frosted panel.
                withTransform({
                    translate(target.center.x, target.center.y)
                    scale(target.width / crop.width * frame.sourceZoom,
                        target.height / crop.height * frame.sourceZoom, Offset.Zero)
                    translate(-crop.center.x, -crop.center.y)
                }) {
                    val canvas = drawContext.canvas
                    canvas.saveLayer(crop, paint)
                    try {
                        drawLayer(portal.layer)
                    } finally {
                        canvas.restore()
                    }
                }
            }
        } else Modifier

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    hostOriginInWindow = coords.positionInWindow()
                    hostOriginInScreen = coords.localToScreen(Offset.Zero)
                    windowToScreenOffset = hostOriginInScreen - hostOriginInWindow
                    if (!hostPositioned) hostPositioned = true
                }
                .then(frostedSource)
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
            // 1:1 对齐 Glasmio IosMenus.kt:402：二级级联退让时绕顶中 TransformOrigin(0.5f, 0f) 收缩
            val resolvedMenuScaleOrigin = if (recedeFraction != null) {
                TransformOrigin(0.5f, 0f)
            } else {
                currentTransformOrigin
            }

            // 单份可移动内容：从 1 帧不可见测量宿主无缝迁入 LiquidMenuMorphSurface，保留全部滚动/子状态
            val retainedMenuContent = remember {
                movableContentOf {
                    currentContent()
                }
            }

            val useNativeMorphSurface = glassOn && liquidMotion.initialized && activeLayout != null

            // 单次 Layout 测量与摆放（零双倍组合、真实宽高永不撑满全屏也永不裁切）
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
                        if (glassOn) {
                            CompositionLocalProvider(
                                LocalGlassColors provides glassColors,
                                LocalGlassAppearance provides glassAppearance,
                                LocalDismissState provides dismissRequest,
                                LocalDropdownPanelDragSelect provides dragSelectState,
                            ) {
                                if (useNativeMorphSurface) {
                                    // 1:1 对齐 Glasmio IosMenus.kt:428（默认 sampleBackdrop = true, inheritLuminance = false）
                                    val materialContext = rememberGlassMaterialContext(
                                        inheritLuminance = false,
                                    )
                                    LiquidMenuMorphSurface(
                                        motion = liquidMotion,
                                        screenOrigin = menuScreenOrigin,
                                        backdrop = settledBackdrop,
                                        exportChildBackdrop = false,
                                        sourcePortal = sourceAnchorState?.takeIf { it.isLiveSourceHidden }?.portal
                                            ?: sourcePortal,
                                        shaderPrograms = shaderPrograms,
                                        menuScale = combinedScale,
                                        transformOrigin = currentTransformOrigin,
                                        highlight = highlight,
                                        sourceHasGlassBackground = sourceHasGlassBackground,
                                        sourceMaterial = sourceMaterial,
                                        sourceFrostRadius = sourceFrostRadius,
                                        materialContext = materialContext,
                                        panelTransform = {
                                            panelFlex.applyTo(this, liquidMotion.frame.contentProgress)
                                        },
                                        menuScaleOrigin = resolvedMenuScaleOrigin,
                                    ) {
                                        // 抵消官方 LiquidMenuMorphSurface 内置的 10dp padding 并以视口约束
                                        // 持续实测内容真实宽高，确保既有菜单间距 1:1 且支持动态改高。
                                        Layout(
                                            content = {
                                                Box(
                                                    modifier = Modifier
                                                        .onGloballyPositioned { contentCoordsHolder.coords = it }
                                                        .then(panelDragModifier)
                                                        .dropdownPanelSlidingHighlight(dragSelectState)
                                                        .padding(contentPadding),
                                                    propagateMinConstraints = true,
                                                ) {
                                                    retainedMenuContent()
                                                }
                                            },
                                        ) { childMeasurables, incoming ->
                                            val measureConstraints = Constraints(
                                                minWidth = viewportConstraintsHolder.minW,
                                                maxWidth = viewportConstraintsHolder.maxW,
                                                minHeight = 0,
                                                maxHeight = viewportConstraintsHolder.maxH,
                                            )
                                            val p = childMeasurables.first().measure(measureConstraints)
                                            val measured = IntSize(p.width, p.height)
                                            if (measuredContentSize != measured) {
                                                measuredContentSize = measured
                                            }
                                            layout(incoming.maxWidth, incoming.maxHeight) {
                                                p.place(-builtInPadPx, -builtInPadPx)
                                            }
                                        }
                                    }
                                } else {
                                    // 首帧不可见测量宿主（对齐 Glasmio IosMenus.kt）：
                                    // 仅测真实宽高，跳过本帧 shader 编译与录屏。
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer { alpha = 0f }
                                            .padding(contentPadding),
                                        propagateMinConstraints = true,
                                    ) {
                                        retainedMenuContent()
                                    }
                                }
                            }
                        } else {
                            // 混色模糊模式（BarBlurEffect == false）：
                            // 保留同款 21 通道弹簧变形 + 速度弹性形变，材质切为 Glasmio 磨砂面。
                            FrostedOrFallbackMorphPanel(
                                motion = liquidMotion,
                                screenOrigin = menuScreenOrigin,
                                backdrop = resolvedGlasmioBackdrop.takeIf { hasLiveBackdrop },
                                isDark = isDark,
                                glassOn = glassOn,
                                frostedScale = frostedScale,
                                surfaceAlpha = surfaceAlpha,
                                cornerRadius = cornerRadius,
                                contentPadding = contentPadding,
                                menuScale = combinedScale,
                                transformOrigin = resolvedMenuScaleOrigin,
                                panelTransform = {
                                    panelFlex.applyTo(this, liquidMotion.frame.contentProgress)
                                },
                                contentModifier = Modifier
                                    .onGloballyPositioned { contentCoordsHolder.coords = it }
                                    .then(panelDragModifier)
                                    .dropdownPanelSlidingHighlight(dragSelectState),
                                dismissRequest = dismissRequest,
                                dragSelectState = dragSelectState,
                                content = retainedMenuContent,
                            )
                        }
                    }
                },
            ) { measurables, constraints ->
                val hostWindowSize = IntSize(constraints.maxWidth, constraints.maxHeight)
                // 平板侧栏展开时，页面级 OverlayHost 位于右侧窗格 [hostOriginX .. hostOriginX + paneW]，
                // 而 anchorBoundsInWindow 属于完整窗口坐标系；必须把安全视口平移回窗口坐标系
                // （同时扣掉落在左侧栏里的 safeLeft），否则右侧「更多」菜单会被错误钳制到窗格中线附近。
                val hostOriginX = hostOriginInWindow.x.roundToInt()
                val hostOriginY = hostOriginInWindow.y.roundToInt()
                val localSafeViewport = computeSonifyMenuSafeViewport(
                    windowSize = hostWindowSize,
                    safeLeft = (safeDrawingInsets.getLeft(this, layoutDirection) - hostOriginX).coerceAtLeast(0),
                    safeTop = (safeDrawingInsets.getTop(this) - hostOriginY).coerceAtLeast(0),
                    safeRight = safeDrawingInsets.getRight(this, layoutDirection),
                    safeBottom = safeDrawingInsets.getBottom(this),
                    bottomOverlayPx = bottomInsetPx,
                    edgeInsetPx = edgeInsetPx,
                )
                val safeViewport = IntRect(
                    left = localSafeViewport.left + hostOriginX,
                    top = localSafeViewport.top + hostOriginY,
                    right = localSafeViewport.right + hostOriginX,
                    bottom = localSafeViewport.bottom + hostOriginY,
                )
                if (lastSafeViewport != safeViewport) {
                    lastSafeViewport = safeViewport
                }

                val availableW = safeViewport.width.coerceAtLeast(1)
                val availableH = (maxHeightPx?.coerceAtMost(safeViewport.height) ?: safeViewport.height)
                    .coerceAtLeast(1)
                val resolvedMinW = minWidthPx.coerceAtMost(availableW)

                viewportConstraintsHolder.minW = resolvedMinW
                viewportConstraintsHolder.maxW = availableW
                viewportConstraintsHolder.maxH = availableH

                val morphLayout = if (useNativeMorphSurface) activeLayout else null
                val (surfacePlaceable, menuSize) = if (morphLayout != null) {
                    val targetW = (measuredContentSize?.width ?: morphLayout.menuSize.width)
                        .coerceIn(resolvedMinW, availableW)
                    val targetH = (measuredContentSize?.height ?: morphLayout.menuSize.height)
                        .coerceIn(1, availableH)
                    val fixedPlaceable = measurables.first().measure(Constraints.fixed(targetW, targetH))
                    fixedPlaceable to IntSize(targetW, targetH)
                } else {
                    val contentConstraints = Constraints(
                        minWidth = resolvedMinW,
                        maxWidth = availableW,
                        minHeight = 0,
                        maxHeight = availableH,
                    )
                    val loosePlaceable = measurables.first().measure(contentConstraints)
                    val size = IntSize(
                        width = loosePlaceable.width.coerceIn(1, availableW),
                        height = loosePlaceable.height.coerceIn(1, availableH),
                    )
                    if (measuredContentSize != size) {
                        measuredContentSize = size
                    }
                    loosePlaceable to size
                }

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
                if (hostPositioned && resolvedLayout != nextLayout) {
                    resolvedLayout = nextLayout
                    currentOnLayoutResolved?.invoke(nextLayout)
                }

                val placeX = (clampedOffset.x - hostOriginX)
                val placeY = (clampedOffset.y - hostOriginY)
                layout(constraints.maxWidth, constraints.maxHeight) {
                    surfacePlaceable.place(placeX, placeY)
                }
            }

            if (overlayContent != null && activeLayout != null && lastSafeViewport != IntRect.Zero) {
                val parentRect = Rect(
                    left = activeLayout.menuOffsetInWindow.x.toFloat(),
                    top = activeLayout.menuOffsetInWindow.y.toFloat(),
                    right = (activeLayout.menuOffsetInWindow.x + activeLayout.menuSize.width).toFloat(),
                    bottom = (activeLayout.menuOffsetInWindow.y + activeLayout.menuSize.height).toFloat(),
                )
                val anchorRect = Rect(
                    left = currentAnchorBounds.left.toFloat(),
                    top = currentAnchorBounds.top.toFloat(),
                    right = currentAnchorBounds.right.toFloat(),
                    bottom = currentAnchorBounds.bottom.toFloat(),
                )
                val overlayScope = SonifyMenuOverlayScope(
                    parentBoundsInWindow = parentRect,
                    anchorBoundsInWindow = anchorRect,
                    hostOriginInWindow = hostOriginInWindow,
                    windowToScreenOffset = windowToScreenOffset,
                    safeViewportInWindow = lastSafeViewport,
                    backdrop = settledBackdrop,
                    menuAlpha = {
                        if (!liquidMotion.initialized) 0f else liquidMotion.frame.contentProgress.coerceIn(0f, 1f)
                    },
                    parentContentCoordinates = parentContentCoordsProvider,
                )
                overlayContent(overlayScope)
            }
        }
    }
}

/**
 * 关闭液态玻璃（混色模糊模式）的轻量化变形表面：
 * 保持同一套 21 通道弹簧与速度弹性，底层切至 Glasmio `drawBackdrop` + `blur`。
 */
@Composable
private fun FrostedOrFallbackMorphPanel(
    motion: LiquidMenuMorphMotion,
    screenOrigin: Offset,
    backdrop: GlasmioBackdrop?,
    isDark: Boolean,
    glassOn: Boolean,
    frostedScale: Float,
    surfaceAlpha: Float?,
    cornerRadius: Dp,
    contentPadding: PaddingValues,
    menuScale: () -> Float,
    transformOrigin: TransformOrigin,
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
    val frostedEffects: BackdropEffectScope.() -> Unit = remember(frostedScale) {
        {
            val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale.coerceIn(0f, 2f)
            if (radiusPx > 0.01f) blur(radiusPx)
        }
    }
    val surfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
        remember(surfaceColor) {
            { drawRect(surfaceColor) }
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
                if (backdrop != null) {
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
            .then(contentModifier)
            .padding(contentPadding),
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

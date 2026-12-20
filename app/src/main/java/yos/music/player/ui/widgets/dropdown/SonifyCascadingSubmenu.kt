package yos.music.player.ui.widgets.dropdown

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.cormor.overscroll.core.overScrollVertical
import yos.music.player.ui.widgets.mochi.mochiScrollFadeMask
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.rememberStationaryBackdrop
import io.github.neoruaa.glasmio.glass.render.BackdropEffectScope
import io.github.neoruaa.glasmio.glass.render.ProvideGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.glass.render.drawBackdrop
import io.github.neoruaa.glasmio.glass.render.effects.blur
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import kotlinx.coroutines.flow.first
import yos.music.player.R
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBlurDp
import yos.music.player.ui.widgets.liquid.TitleBarFrostedBorderWidth
import yos.music.player.ui.widgets.liquid.frostedBlurScale
import yos.music.player.ui.widgets.liquid.frostedTopBarBorderColor
import yos.music.player.ui.widgets.liquid.frostedTopBarSurfaceColor
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * 标记当前正处于二级级联子卡片内容区内。
 *
 * 子卡片本身已经提供 Glasmio 标准的 `10.dp` 四周内容留白，因此内部 [LiquidDropdownRow]
 * 去掉外层 `8.dp` 边距并采用 `12.dp` 内边距（`10dp + 12dp = 22dp`，与父行及子卡表头零像素错位）。
 */
internal val LocalCascadingSubmenuChild = staticCompositionLocalOf { false }

private fun submenuSpring(dampingRatio: Float, responseSeconds: Float) = spring<Float>(
    dampingRatio = dampingRatio,
    stiffness = (2f * PI.toFloat() / responseSeconds).let { it * it },
    visibilityThreshold = 0.001f,
)

// 1:1 复刻 Glasmio `IosCascadingMenu.kt`（UIKit 级联下拉菜单四组独立弹簧）。
private val SubmenuOpenGeometry = submenuSpring(dampingRatio = 0.85f, responseSeconds = 0.40f)
private val SubmenuCloseGeometry = submenuSpring(dampingRatio = 1f, responseSeconds = 0.40f)
private val SubmenuOpenAppearance = submenuSpring(dampingRatio = 1f, responseSeconds = 0.20f)
private val SubmenuCloseAppearance = submenuSpring(dampingRatio = 1f, responseSeconds = 0.50f)

// 1:1 复刻 Glasmio `IosMenus.kt` 的二级卡片外投影余量（3-sigma 完整投影不裁切）。
private val CascadingMenuShadowMargin = NavigationGlassMaterial.RegularMedium.let {
    it.shadowRadius * 1.5f + it.shadowOffsetY + 1.dp
}
private val CascadingMenuShadowOutsets = LayerOutsets(
    CascadingMenuShadowMargin,
    CascadingMenuShadowMargin,
    CascadingMenuShadowMargin,
    CascadingMenuShadowMargin,
)
private val CascadingSubmenuCornerRadius = 32.dp
private val CascadingContentInset = 10.dp
private val CascadingParentEdgeMargin = 8.dp
private val DefaultCascadingSubmenuMaxHeight = 340.dp

internal data class CascadingRowRegistration(
    val coordinates: LayoutCoordinates,
    val topTrimPx: Float,
    val bottomTrimPx: Float,
)

/**
 * 1:1 复刻 Glasmio `IosCascadingMenu` 的二级级联下拉状态机。
 *
 * - 父面板缩放比例：`1f - 0.03f * geometry`（由 `SonifyLiquidMorphMenu` 通过 `recedeFraction = { state.geometry }` 消费）。
 * - 父面板非选中行透明度：`parentContentAlpha() = 1f - 0.5f * geometry`。
 * - 父面板触发行透明度：`parentRowAlpha(key) = 1f - appearance`（在原位与二级卡片表头逐帧无缝交接）。
 * - 退场期间保留 [displayedKey] 与静止起止矩形直至 `geometry == 0f && appearance == 0f`。
 */
class SonifyCascadingState<T : Any> internal constructor(private val parentVisible: State<Boolean>) {
    var displayedKey by mutableStateOf<T?>(null)
        internal set

    var childExpanded by mutableStateOf(false)
        internal set

    internal var activeSourceBoundsInWindow by mutableStateOf<Rect?>(null)
    internal var geometry by mutableFloatStateOf(0f)
    internal var appearance by mutableFloatStateOf(0f)
    internal val openingPivot = Animatable(1f)

    private val restingBoundsByKey = HashMap<T, Rect>()
    private val rowRegistrationByKey = HashMap<T, CascadingRowRegistration>()

    val isSubmenuExpanded: Boolean
        get() = parentVisible.value && childExpanded

    val hasActiveSubmenu: Boolean
        get() = displayedKey != null

    internal fun recordRowRegistration(
        key: T,
        coords: LayoutCoordinates,
        topTrimPx: Float,
        bottomTrimPx: Float,
        fallbackWindowBounds: Rect,
    ) {
        rowRegistrationByKey[key] = CascadingRowRegistration(coords, topTrimPx, bottomTrimPx)
        if (!hasActiveSubmenu && geometry == 0f && fallbackWindowBounds.width > 0f && fallbackWindowBounds.height > 0f) {
            restingBoundsByKey[key] = fallbackWindowBounds
        }
    }

    /**
     * 通过父内容容器与行节点的相对布局边界计算**完全不受 `graphicsLayer` 缩放/形变污染**的静止窗口矩形。
     */
    internal fun resolveRestingRowBounds(
        key: T,
        parentBoundsInWindow: Rect,
        parentContentCoords: LayoutCoordinates?,
    ): Rect? {
        val reg = rowRegistrationByKey[key]
        val parentCoords = parentContentCoords?.takeIf { it.isAttached }
        if (reg != null && parentCoords != null && reg.coordinates.isAttached) {
            val local = runCatching {
                parentCoords.localBoundingBoxOf(reg.coordinates, clipBounds = false)
            }.getOrNull()
            if (local != null && local.width > 0f && local.height > 0f) {
                val top = parentBoundsInWindow.top + local.top + reg.topTrimPx
                val bottom = (parentBoundsInWindow.top + local.bottom - reg.bottomTrimPx)
                    .coerceAtLeast(top + 1f)
                return Rect(
                    left = parentBoundsInWindow.left + local.left,
                    top = top,
                    right = parentBoundsInWindow.left + local.right,
                    bottom = bottom,
                )
            }
        }
        return activeSourceBoundsInWindow ?: restingBoundsByKey[key]
    }

    fun open(key: T) {
        if (!parentVisible.value) return
        val hasRow = rowRegistrationByKey.containsKey(key) || restingBoundsByKey.containsKey(key)
        if (!hasRow && activeSourceBoundsInWindow == null) return
        activeSourceBoundsInWindow = restingBoundsByKey[key] ?: activeSourceBoundsInWindow
        displayedKey = key
        childExpanded = true
    }

    fun toggle(key: T) {
        if (childExpanded && displayedKey == key) {
            close()
        } else {
            open(key)
        }
    }

    fun close() {
        childExpanded = false
    }

    internal fun clearDisplayed() {
        displayedKey = null
        activeSourceBoundsInWindow = null
    }

    /** 1:1 Glasmio `IosCascadingMenu.kt`: `1f - 0.5f * geometry.coerceIn(0f, 1f)` */
    fun parentContentAlpha(): Float = 1f - 0.5f * geometry.coerceIn(0f, 1f)

    /** 1:1 Glasmio `IosCascadingMenu.kt`: 触发行按 `1f - appearance` 淡出，其余行按 `parentContentAlpha()` 淡至 0.5。 */
    fun parentRowAlpha(key: T): Float =
        if (displayedKey == key) 1f - appearance.coerceIn(0f, 1f) else parentContentAlpha()
}

/**
 * 创建并驱动 [SonifyCascadingState] 的四组 UIKit 级联弹簧与退场清理协程。
 */
@Composable
fun <T : Any> rememberSonifyCascadingState(parentVisible: Boolean): SonifyCascadingState<T> {
    val currentParentVisible = rememberUpdatedState(parentVisible)
    val state = remember { SonifyCascadingState<T>(currentParentVisible) }

    LaunchedEffect(parentVisible) {
        if (!parentVisible) state.close()
    }

    val childExpanded = state.isSubmenuExpanded
    val target = if (childExpanded) 1f else 0f

    val geometry by animateFloatAsState(
        targetValue = target,
        animationSpec = if (childExpanded) SubmenuOpenGeometry else SubmenuCloseGeometry,
        visibilityThreshold = 0.001f,
        label = "SonifyCascadingGeometry",
    )
    val appearance by animateFloatAsState(
        targetValue = target,
        animationSpec = if (childExpanded) SubmenuOpenAppearance else SubmenuCloseAppearance,
        visibilityThreshold = 0.001f,
        label = "SonifyCascadingAppearance",
    )
    state.geometry = geometry
    state.appearance = appearance

    val hasActiveSubmenu = state.hasActiveSubmenu
    LaunchedEffect(hasActiveSubmenu) {
        if (hasActiveSubmenu) {
            state.openingPivot.animateTo(0f, SubmenuOpenGeometry)
        } else {
            state.openingPivot.snapTo(1f)
        }
    }

    LaunchedEffect(childExpanded, state.displayedKey) {
        if (!childExpanded && hasActiveSubmenu) {
            snapshotFlow { state.geometry == 0f && state.appearance == 0f }.first { it }
            if (!state.isSubmenuExpanded) {
                state.clearDisplayed()
            }
        }
    }

    return state
}

/**
 * 挂载在父菜单入口 [LiquidDropdownRow] 上的边界采集修饰符：
 * 自动剔除首行顶部 / 末行底部的 `8.dp` 呼吸边距，同时登记节点坐标供父容器计算无缩放静止矩形。
 */
fun <T : Any> Modifier.cascadingSourceRowBounds(
    state: SonifyCascadingState<T>,
    key: T,
    isFirst: Boolean = false,
    isLast: Boolean = false,
): Modifier = composed {
    val density = LocalDensity.current
    val topTrimPx = with(density) { if (isFirst) 8.dp.toPx() else 0f }
    val bottomTrimPx = with(density) { if (isLast) 8.dp.toPx() else 0f }
    Modifier.onGloballyPositioned { coords ->
        if (!coords.isAttached) return@onGloballyPositioned
        val pos = coords.positionInWindow()
        val width = coords.size.width.toFloat()
        val height = coords.size.height.toFloat()
        val top = pos.y + topTrimPx
        val bottom = (pos.y + height - bottomTrimPx).coerceAtLeast(top + 1f)
        state.recordRowRegistration(
            key = key,
            coords = coords,
            topTrimPx = topTrimPx,
            bottomTrimPx = bottomTrimPx,
            fallbackWindowBounds = Rect(
                left = pos.x,
                top = top,
                right = pos.x + width,
                bottom = bottom,
            ),
        )
    }
}

/** 传给二级卡片表头的实时形态状态（1:1 对齐 `IosCascadingMenu.kt`）。 */
data class SonifyCascadingHeaderState(
    val appearanceProgress: Float,
    val chevronRotation: Float,
    val fontWeight: FontWeight,
    val onToggle: () -> Unit,
)

/**
 * 子卡沿 Glasmio 的枢轴轨迹从父行过渡。每次布局先测量当前内容的静止尺寸，随后用
 * 同一个几何进度计算卡片的位置和揭示范围。超出 [maxHeight] 或视口 56% 的列表在卡片内滚动。
 */
@Composable
fun <T : Any> SonifyCascadingSubmenuOverlay(
    overlayScope: SonifyMenuOverlayScope,
    state: SonifyCascadingState<T>,
    onDismissAll: () -> Unit,
    maxHeight: Dp = DefaultCascadingSubmenuMaxHeight,
    enableDragSelect: (key: T) -> Boolean = { true },
    header: @Composable (key: T, headerState: SonifyCascadingHeaderState) -> Unit,
    body: @Composable ColumnScope.(key: T) -> Unit,
) {
    val key = state.displayedKey ?: return
    val parent = overlayScope.parentBoundsInWindow
    if (parent.width <= 0f || parent.height <= 0f) return

    val rawRowBounds = state.resolveRestingRowBounds(
        key = key,
        parentBoundsInWindow = parent,
        parentContentCoords = overlayScope.parentContentCoordinates(),
    ) ?: return

    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val hostOrigin = overlayScope.hostOriginInWindow
    val safeViewport = overlayScope.safeViewportInWindow
    val contentInsetPx = with(density) { CascadingContentInset.roundToPx().toFloat() }
    val parentEdgePx = with(density) { CascadingParentEdgeMargin.roundToPx().toFloat() }

    val bounds = Rect(
        left = parent.left + contentInsetPx,
        top = rawRowBounds.top,
        right = parent.right - contentInsetPx,
        bottom = rawRowBounds.bottom,
    )
    // 竖向按父菜单 8dp 呼吸边裁剪（与 LiquidDropdownRow 首末行对齐，避免首末行 2dp 跳动）
    val visibleParent = Rect(
        left = parent.left + contentInsetPx,
        top = parent.top + parentEdgePx,
        right = parent.right - contentInsetPx,
        bottom = parent.bottom - parentEdgePx,
    )
    val source = bounds.intersect(visibleParent)
    if (source.isEmpty) {
        LaunchedEffect(key) { state.close() }
        return
    }

    val onePixel = with(density) { 1.toDp() }
    val viewportHeight = with(density) { safeViewport.height.toDp() }
    val viewportWidth = with(density) { safeViewport.width.toDp() }
    val verticalMargin = minOf(12.dp, (viewportHeight - onePixel).coerceAtLeast(0.dp) / 2)
    val topLimit = with(density) { (safeViewport.top - hostOrigin.y).toDp() } + verticalMargin
    val bottomLimit = with(density) { (safeViewport.bottom - hostOrigin.y).toDp() } - verticalMargin

    val sourceHeight = with(density) { source.height.toDp() }
    val sourceTop = with(density) { (source.top - hostOrigin.y).toDp() }
    val sourceLeft = with(density) { (source.left - hostOrigin.x).toDp() }
    val sourceWidth = with(density) { source.width.toDp() }

    val viewportMaxCardHeight = (bottomLimit - topLimit).coerceAtLeast(onePixel)
    val maxCardHeight = minOf(
        viewportMaxCardHeight,
        minOf(viewportHeight * 0.56f, maxHeight),
    ).coerceAtLeast(minOf(sourceHeight, viewportMaxCardHeight))

    val targetWidth = (with(density) { bounds.width.toDp() } + CascadingContentInset * 2)
        .coerceIn(onePixel, viewportWidth.coerceAtLeast(onePixel))
    val horizontalMargin = minOf(12.dp, (viewportWidth - targetWidth).coerceAtLeast(0.dp) / 2)
    val leftLimit = with(density) { (safeViewport.left - hostOrigin.x).toDp() } + horizontalMargin
    val rightLimit = with(density) { (safeViewport.right - hostOrigin.x).toDp() } - horizontalMargin
    val targetLeft = (sourceLeft - CascadingContentInset)
        .coerceIn(leftLimit, (rightLimit - targetWidth).coerceAtLeast(leftLimit))

    val p = state.geometry
    val revealProgress = p.coerceIn(0f, 1f)
    val appearanceProgress = state.appearance.coerceIn(0f, 1f)
    val anchorCenter = overlayScope.anchorBoundsInWindow.center
    val anchorPivot = Offset(
        ((anchorCenter.x - parent.left) / parent.width).coerceIn(0f, 1f),
        ((anchorCenter.y - parent.top) / parent.height).coerceIn(0f, 1f),
    )

    val surfaceOutset = CascadingContentInset * (1f - maxOf(revealProgress, appearanceProgress))
    val contentInset = CascadingContentInset * revealProgress
    val headerOffset = with(density) { (bounds.top - source.top).toDp() } * (1f - revealProgress)
    val innerContentWidth = (targetWidth - CascadingContentInset * 2).coerceAtLeast(onePixel)

    BackHandler(enabled = state.isSubmenuExpanded) {
        state.close()
    }

    // Keep outside taps on the submenu until the return animation releases the parent rows.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = { state.close() },
            ),
    )

    val revealShape = remember { ContinuousRoundedRectangle(CascadingSubmenuCornerRadius) }
    val shapeProvider = remember(revealShape) { { revealShape } }
    val glassOn = isDropdownGlassEnabled()
    val isDark = isDropdownDarkTheme()
    val appearance = LocalGlassAppearance.current
    val materialContext = rememberGlassMaterialContext(inheritLuminance = false)
    val colors = materialContext.colors
    val innerShadows = rememberNavigationInnerShadows(true)

    val childScroll = rememberScrollState()
    val dragEnabled = enableDragSelect(key)
    val childDragSelect = remember(key, dragEnabled) {
        if (dragEnabled) DropdownPanelDragSelectState() else null
    }
    LaunchedEffect(childDragSelect, childScroll) {
        if (childDragSelect == null) return@LaunchedEffect
        snapshotFlow { childScroll.maxValue <= 1 }.collect { fits ->
            childDragSelect.fitsOnScreen = fits
        }
    }
    val childPanelCoordsHolder = remember(key) { object { var coords: LayoutCoordinates? = null } }
    var childOpensAbove by remember(key) { mutableStateOf(false) }
    val childPanelFlex = rememberMenuPanelFlex(
        opensAbove = childOpensAbove,
        dragOrigin = { childDragSelect?.activeDragOriginInScreen },
        dragPosition = { childDragSelect?.activeDragPositionInScreen },
        isReady = { state.isSubmenuExpanded && revealProgress >= 0.5f },
    )
    val childFlexLayerBlock: GraphicsLayerScope.() -> Unit = {
        childPanelFlex.applyTo(this, revealProgress)
    }

    var samplingCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val samplingCoordinatesProvider = remember { { samplingCoordinates } }
    val samplingBackdrop = if (appearance.usesBackdrop) {
        rememberStationaryBackdrop(overlayScope.backdrop, samplingCoordinatesProvider)
    } else {
        emptyBackdrop()
    }

    val childDragModifier = if (childDragSelect != null) {
        Modifier.dropdownPanelDragSelect(
            state = childDragSelect,
            fraction = { revealProgress },
            hapticFeedback = hapticFeedback,
            onPointerDown = { localPos ->
                val screen = (childDragSelect.containerCoords ?: childPanelCoordsHolder.coords)
                    ?.takeIf { it.isAttached }
                    ?.localToScreen(localPos)
                if (screen != null) {
                    childDragSelect.updateScreenDrag(screen, screen)
                }
            },
            onPointerMove = { localPos ->
                val screen = (childDragSelect.containerCoords ?: childPanelCoordsHolder.coords)
                    ?.takeIf { it.isAttached }
                    ?.localToScreen(localPos)
                if (screen != null) {
                    val origin = childDragSelect.activeDragOriginInScreen ?: screen
                    childDragSelect.updateScreenDrag(origin, screen)
                }
            },
            onPointerUp = {
                childDragSelect.clearScreenDrag()
            },
        )
    } else {
        Modifier
    }

    var cardOffset by remember { mutableStateOf(IntOffset.Zero) }
    Layout(
        modifier = Modifier
            .absoluteOffset { cardOffset }
            .onGloballyPositioned { coords ->
                childPanelCoordsHolder.coords = coords
                val rootBounds = coords.boundsInRoot()
                childDragSelect?.let { ds ->
                    ds.panelLeftInRoot = rootBounds.left
                    ds.panelTopInRoot = rootBounds.top
                }
                val screenPos = coords.localToScreen(Offset.Zero)
                childPanelFlex.bounds = Rect(
                    screenPos,
                    Size(coords.size.width.toFloat(), coords.size.height.toFloat()),
                )
            }
            .graphicsLayer { alpha = overlayScope.menuAlpha() }
            // 吃掉子卡片空白边距/分隔线上的点击，避免穿透到下方 scrim 误关二级菜单。
            .clickable(interactionSource = null, indication = null, onClick = {}),
        content = {
            if (glassOn) {
                // 1:1 复刻 Glasmio `IosMenus.kt:585-609` 嵌入式玻璃起手、阴影窗口与面板弹性。
                Spacer(
                    modifier = Modifier
                        .drawWithContent {
                            val room = CascadingMenuShadowMargin.toPx() *
                                (1f - surfaceOutset / CascadingContentInset).let { it * it }
                            clipRect(-room, -room, size.width + room, size.height + room) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .layout { measurable, constraints ->
                            val pad = surfaceOutset.roundToPx()
                            val w = constraints.maxWidth
                            val h = constraints.maxHeight
                            val glass = measurable.measure(
                                Constraints.fixed((w + 2 * pad).coerceAtLeast(1), (h + 2 * pad).coerceAtLeast(1)),
                            )
                            layout(w, h) { glass.place(-pad, -pad) }
                        }
                        .onGloballyPositioned { samplingCoordinates = it }
                        .graphicsLayer {
                            alpha = revealProgress
                            outsets = CascadingMenuShadowOutsets
                        }
                        .navigationGlassBackground(
                            backdrop = samplingBackdrop,
                            shape = shapeProvider,
                            containerColor = colors.container,
                            navigationMaterial = true,
                            innerShadows = innerShadows,
                            isDark = colors.isDark,
                            materialContext = materialContext,
                            blurRadius = NavigationGlassMaterial.RegularMedium.frostRadius,
                            appearance = appearance,
                            material = NavigationGlassMaterial.RegularMedium,
                            highlightAlphaMultiplier = appearanceProgress,
                            shadowAlpha = appearanceProgress,
                            layerBlock = childFlexLayerBlock,
                        ),
                )
            } else {
                val frostedScale = frostedBlurScale
                val surfaceColor = frostedTopBarSurfaceColor(!isDark)
                val borderColor = frostedTopBarBorderColor(!isDark)
                val frostedEffects: BackdropEffectScope.() -> Unit = remember(frostedScale) {
                    {
                        val radiusPx = TitleBarFrostedBlurDp.toPx() * frostedScale.coerceIn(0f, 2f)
                        if (radiusPx > 0.01f) blur(radiusPx)
                    }
                }
                val surfaceDraw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit =
                    remember(surfaceColor) { { drawRect(surfaceColor) } }
                Spacer(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val pad = surfaceOutset.roundToPx()
                            val w = constraints.maxWidth
                            val h = constraints.maxHeight
                            val glass = measurable.measure(
                                Constraints.fixed((w + 2 * pad).coerceAtLeast(1), (h + 2 * pad).coerceAtLeast(1)),
                            )
                            layout(w, h) { glass.place(-pad, -pad) }
                        }
                        .onGloballyPositioned { samplingCoordinates = it }
                        .graphicsLayer(childFlexLayerBlock)
                        .graphicsLayer { alpha = revealProgress }
                        .clip(revealShape)
                        .then(
                            if (appearance.usesBackdrop) {
                                Modifier.drawBackdrop(
                                    backdrop = samplingBackdrop,
                                    shape = shapeProvider,
                                    effects = frostedEffects,
                                    highlight = null,
                                    shadow = null,
                                    onDrawSurface = surfaceDraw,
                                )
                            } else {
                                Modifier.background(surfaceColor, revealShape)
                            },
                        )
                        .border(TitleBarFrostedBorderWidth, borderColor, revealShape),
                )
            }

            Column(
                modifier = Modifier
                    .graphicsLayer(childFlexLayerBlock)
                    .clip(revealShape)
                    .layout { measurable, _ ->
                        // Measure the scrollable column at its resting size before clipping it to this frame.
                        // The current rows supply the endpoint in the same pass, including after an async update.
                        val widthPx = innerContentWidth.roundToPx().coerceAtLeast(1)
                        val restingInsetPx = CascadingContentInset.roundToPx()
                        val content = measurable.measure(
                            Constraints(
                                minWidth = widthPx,
                                maxWidth = widthPx,
                                maxHeight = (maxCardHeight.roundToPx() - 2 * restingInsetPx).coerceAtLeast(0),
                            ),
                        )
                        val targetHeight = (content.height + 2 * restingInsetPx).toDp()
                            .coerceIn(minOf(sourceHeight, maxCardHeight), maxCardHeight)
                        val idealTop = sourceTop - CascadingContentInset
                        val targetTop = idealTop.coerceIn(topLimit, (bottomLimit - targetHeight).coerceAtLeast(topLimit))
                        childOpensAbove = targetTop < idealTop

                        val target = Rect(
                            Offset(targetLeft.toPx(), targetTop.toPx()),
                            Size(targetWidth.toPx(), targetHeight.toPx()),
                        )
                        val frame = cascadingSubmenuFrame(
                            source = source.translate(-hostOrigin),
                            target = target,
                            anchorPivot = anchorPivot,
                            openingPivot = state.openingPivot.value,
                            geometry = p,
                        )
                        cardOffset = IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
                        val inset = contentInset.roundToPx()
                        layout(frame.width.roundToInt().coerceAtLeast(1), frame.height.roundToInt().coerceAtLeast(1)) {
                            content.place(inset, inset)
                        }
                    },
            ) {
                ProvideGlassMaterialContext(materialContext) {
                    CompositionLocalProvider(
                        LocalCascadingSubmenuChild provides true,
                        LocalDismissState provides onDismissAll,
                    ) {
                        val headerState = SonifyCascadingHeaderState(
                            appearanceProgress = appearanceProgress,
                            chevronRotation = 90f * appearanceProgress,
                            fontWeight = FontWeight((500 + 200 * appearanceProgress).roundToInt()),
                            onToggle = { state.toggle(key) },
                        )
                        // 表头始终独立响应点击收回，不进入下方拖选区域（对齐 Glasmio `LocalMenuItemDragSelectionEnabled provides false`）
                        CompositionLocalProvider(LocalDropdownPanelDragSelect provides null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .offset(y = headerOffset)
                                    .graphicsLayer { alpha = appearanceProgress },
                            ) {
                                header(key, headerState)
                            }
                        }

                        // 主体列表区挂载 Glasmio 单一滑动高亮矩形与拖选手势（既不拦截表头点击，又天然裁在列表可视区内）
                        CompositionLocalProvider(LocalDropdownPanelDragSelect provides childDragSelect) {
                            val childCanScroll by remember(childScroll, state.isSubmenuExpanded) {
                                derivedStateOf { state.isSubmenuExpanded && childScroll.maxValue > 0 }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = appearanceProgress }
                                    .clipToBounds()
                                    .mochiScrollFadeMask(state = childScroll, extent = 32.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(childDragModifier)
                                        .dropdownPanelSlidingHighlight(childDragSelect)
                                        .then(
                                            if (childCanScroll) Modifier.overScrollVertical(nestedScrollToParent = false)
                                            else Modifier
                                        )
                                        .verticalScroll(childScroll, enabled = childCanScroll),
                                ) {
                                    SonifyCascadingMenuSeparator(horizontalInset = 12.dp)
                                    body(key)
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { (surface, contents), _ ->
        val content = contents.measure(Constraints())
        val glass = surface.measure(Constraints.fixed(content.width, content.height))
        layout(content.width, content.height) {
            glass.place(0, 0)
            content.place(0, 0)
        }
    }
}

/**
 * 1:1 复刻 Glasmio `IosCascadingMenu.kt` 的二级卡片表头行：
 * 文字粗细随 `appearanceProgress` 从 500 渐变至 700，右箭头随 `appearanceProgress` 从 0° 旋至 90°，
 * 水平内边距 `12.dp` 叠加卡片 `10.dp` 留白与父行 `8dp + 14dp = 22dp` 零错位对齐。
 */
@Composable
fun SonifyCascadingSubmenuHeader(
    title: String,
    headerState: SonifyCascadingHeaderState,
    leadingIcon: Painter? = null,
    value: String? = null,
    verticalPadding: Dp = 10.5.dp,
) {
    val isDark = isDropdownDarkTheme()
    val contentColor = if (isDark) Color.White else Color.Black
    val pressColor = (if (isDark) Color.White else Color(0xFF767680)).copy(alpha = 0.12f)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val rowShape = squircle(17.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .drawWithContent {
                drawContent()
                if (pressed) {
                    drawRoundRect(
                        color = pressColor,
                        cornerRadius = CornerRadius(17.dp.toPx()),
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = headerState.onToggle,
            )
            .padding(horizontal = 12.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                painter = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = title,
            fontSize = 15.6.sp,
            fontWeight = headerState.fontWeight,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = value,
                fontSize = 13.sp,
                color = contentColor,
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else {
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            painter = painterResource(id = R.drawable.ic_action_next),
            contentDescription = null,
            modifier = Modifier
                .height(9.dp)
                .graphicsLayer { rotationZ = headerState.chevronRotation },
            tint = contentColor.copy(alpha = 0.45f),
        )
    }
}

/**
 * 1:1 复刻 Glasmio `IosCascadingMenu.kt` 的 Luminosity 分隔线（0.5dp，12dp 高度与横向内缩）。
 */
@Composable
fun SonifyCascadingMenuSeparator(
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    horizontalInset: Dp = 12.dp,
) {
    val color = LocalGlassColors.current.content.copy(alpha = 0.16f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        HorizontalDivider(
            modifier = Modifier
                .padding(horizontal = horizontalInset)
                .graphicsLayer {
                    blendMode = BlendMode.Luminosity
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            thickness = 0.5.dp,
            color = color,
        )
    }
}

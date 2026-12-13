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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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
class SonifyCascadingState<T : Any> internal constructor() {
    var displayedKey by mutableStateOf<T?>(null)
        internal set

    var childExpanded by mutableStateOf(false)
        internal set

    internal var contentMeasuredForKey by mutableStateOf<T?>(null)
    internal var activeSourceBoundsInWindow by mutableStateOf<Rect?>(null)
    internal var geometry by mutableFloatStateOf(0f)
    internal var appearance by mutableFloatStateOf(0f)
    internal val openingPivot = Animatable(1f)

    private val restingBoundsByKey = HashMap<T, Rect>()
    private val rowRegistrationByKey = HashMap<T, CascadingRowRegistration>()

    val isSubmenuExpanded: Boolean
        get() = childExpanded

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
        val hasRow = rowRegistrationByKey.containsKey(key) || restingBoundsByKey.containsKey(key)
        if (!hasRow && activeSourceBoundsInWindow == null) return
        if (displayedKey != key) {
            contentMeasuredForKey = null
        }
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

    internal fun markContentMeasured(key: T) {
        if (displayedKey == key && contentMeasuredForKey != key) {
            contentMeasuredForKey = key
        }
    }

    internal fun clearDisplayed() {
        displayedKey = null
        contentMeasuredForKey = null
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
    val state = remember { SonifyCascadingState<T>() }

    LaunchedEffect(parentVisible) {
        if (!parentVisible) {
            state.childExpanded = false
        }
    }

    val readyToExpand = state.childExpanded &&
        state.displayedKey != null &&
        state.contentMeasuredForKey == state.displayedKey
    val target = if (readyToExpand) 1f else 0f

    val geometry by animateFloatAsState(
        targetValue = target,
        animationSpec = if (readyToExpand) SubmenuOpenGeometry else SubmenuCloseGeometry,
        visibilityThreshold = 0.001f,
        label = "SonifyCascadingGeometry",
    )
    val appearance by animateFloatAsState(
        targetValue = target,
        animationSpec = if (readyToExpand) SubmenuOpenAppearance else SubmenuCloseAppearance,
        visibilityThreshold = 0.001f,
        label = "SonifyCascadingAppearance",
    )
    state.geometry = geometry
    state.appearance = appearance

    LaunchedEffect(state.displayedKey, readyToExpand) {
        if (state.displayedKey == null) {
            state.openingPivot.snapTo(1f)
        } else if (readyToExpand) {
            state.openingPivot.animateTo(0f, SubmenuOpenGeometry)
        }
    }

    LaunchedEffect(state.childExpanded, state.displayedKey) {
        if (!state.childExpanded && state.displayedKey != null) {
            snapshotFlow { state.geometry == 0f && state.appearance == 0f }.first { it }
            if (!state.childExpanded) {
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
    val onCollapse: () -> Unit,
)

/**
 * 在 [SonifyLiquidMorphMenu] 的 `overlayContent` 插槽内绘制 1:1 Glasmio 二级级联玻璃卡。
 *
 * 完整复刻 `IosCascadingMenu.kt` + `IosMenus.kt` + `MenuDragTargets.kt` + `MenuPanelMotion.kt`：
 * 1. 严格高度上限（[maxHeight]，默认 `340.dp` 且不超过视口 `56%`），长列表（如大量歌单/定时项）自动内滚，
 *    保持后方 0.97 退让父面板清晰可读；
 * 2. 通过 `parentContentCoordinates.localBoundingBoxOf` 取得 100% 免疫 `graphicsLayer` 缩放的静止起点矩形；
 * 3. 顶部/中部向下展开保持 100% 原版 `openingPivot` 曲线；贴底展开自动按剩余向下生长比衰减 `pivotY`，
 *    杜绝底部菜单长列表展开时的上冲回弹；
 * 4. 二级卡片内部同步接入 Glasmio 单一滑动高亮矩形与弹性 `MenuPanelFlex`。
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

    var measuredHeaderHeightPx by remember(key) { mutableIntStateOf(0) }
    var measuredBodyHeightPx by remember(key) { mutableIntStateOf(0) }
    val maxCardHeightPx = with(density) { maxCardHeight.roundToPx() }.coerceAtLeast(1)
    val minCardHeightPx = source.height.roundToInt().coerceAtLeast(1)
    val insetTotalPx = with(density) { (CascadingContentInset * 2).roundToPx() }
    val rawTargetHeightPx = if (measuredBodyHeightPx > 0) {
        val headerPx = if (measuredHeaderHeightPx > 0) measuredHeaderHeightPx else minCardHeightPx
        (headerPx + measuredBodyHeightPx + insetTotalPx).coerceIn(minCardHeightPx, maxCardHeightPx)
    } else {
        0
    }
    // 首帧测到真实高度后立即锁定；仅当打开后异步加载改变高度（如歌单列表到达）时再平滑弹簧过渡。
    var initialTargetHeightPx by remember(key) { mutableIntStateOf(0) }
    val animatedTargetHeightPx = remember(key) { Animatable(0f) }
    if (rawTargetHeightPx > 0 && initialTargetHeightPx == 0) {
        initialTargetHeightPx = rawTargetHeightPx
        state.markContentMeasured(key)
    }
    LaunchedEffect(key, rawTargetHeightPx) {
        if (rawTargetHeightPx <= 0) return@LaunchedEffect
        if (animatedTargetHeightPx.value <= 0f) {
            animatedTargetHeightPx.snapTo(rawTargetHeightPx.toFloat())
            state.markContentMeasured(key)
        } else if (kotlin.math.abs(animatedTargetHeightPx.targetValue - rawTargetHeightPx.toFloat()) > 1f) {
            animatedTargetHeightPx.animateTo(rawTargetHeightPx.toFloat(), SubmenuOpenGeometry)
        }
    }
    val effectiveTargetHeightPx = when {
        animatedTargetHeightPx.value > 0f -> animatedTargetHeightPx.value
        initialTargetHeightPx > 0 -> initialTargetHeightPx.toFloat()
        else -> minCardHeightPx.toFloat()
    }
    val targetHeight = with(density) { effectiveTargetHeightPx.toDp() }.coerceIn(onePixel, maxCardHeight)

    val p = state.geometry
    val revealProgress = p.coerceIn(0f, 1f)
    val appearanceProgress = state.appearance.coerceIn(0f, 1f)
    val rawTargetTop = sourceTop - CascadingContentInset
    val targetTop = rawTargetTop.coerceIn(topLimit, (bottomLimit - targetHeight).coerceAtLeast(topLimit))

    val cardWidth = (sourceWidth + (targetWidth - sourceWidth) * p).coerceAtLeast(onePixel)
    val cardHeight = (sourceHeight + (targetHeight - sourceHeight) * p).coerceAtLeast(onePixel)

    // 1:1 Glasmio `IosCascadingMenu.kt` 枢轴迁移：顶部/中部向下展开保持原式；
    // 贴底菜单因 bottomLimit 已把 targetTop 向上推，按剩余向下生长占比衰减 pivotY 杜绝双重上冲回弹。
    val deltaH = (targetHeight - sourceHeight).coerceAtLeast(0.dp)
    val upwardClamp = (rawTargetTop - targetTop).coerceAtLeast(0.dp)
    val downwardRatio = if (deltaH > 0.dp) (1f - upwardClamp / deltaH).coerceIn(0f, 1f) else 0f
    val anchorCenter = overlayScope.anchorBoundsInWindow.center
    val pivotX = ((anchorCenter.x - parent.left) / parent.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val pivotY = ((anchorCenter.y - parent.top) / parent.height.coerceAtLeast(1f)).coerceIn(0f, 1f) * downwardRatio
    val movingPivot = state.openingPivot.value.coerceIn(0f, 1f) * p
    val top = (sourceTop + (targetTop - sourceTop) * p - deltaH * (pivotY * movingPivot))
        .coerceIn(topLimit, (bottomLimit - cardHeight).coerceAtLeast(topLimit))
    val left = sourceLeft + (targetLeft - sourceLeft) * p -
        (targetWidth - sourceWidth) * ((pivotX - 0.5f) * movingPivot)

    val surfaceOutset = CascadingContentInset * (1f - maxOf(revealProgress, appearanceProgress))
    val contentInset = CascadingContentInset * revealProgress
    val headerOffset = with(density) { (bounds.top - source.top).toDp() } * (1f - revealProgress)
    val innerContentWidth = (targetWidth - CascadingContentInset * 2).coerceAtLeast(onePixel)

    BackHandler(enabled = state.isSubmenuExpanded) {
        state.close()
    }

    // 点外（含点后方退让的父面板）只收回二级菜单，与 Glasmio `IosCascadingMenu.kt:390` 一致。
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (state.isSubmenuExpanded) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = { state.close() },
                    )
                } else {
                    Modifier
                },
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
    val childOpensAbove = targetTop < sourceTop - CascadingContentInset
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

    Box(
        modifier = Modifier
            .absoluteOffset(x = left, y = top)
            .size(width = cardWidth, height = cardHeight)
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
    ) {
        if (glassOn) {
            // 1:1 复刻 Glasmio `IosMenus.kt:585-609` 嵌入式玻璃起手、阴影窗口与面板弹性。
            Spacer(
                modifier = Modifier
                    .matchParentSize()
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
                    .matchParentSize()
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

        // 内容列：保持固定内宽（targetWidth - 20dp）避免展开期间文字折行抖动，随 revealShape 裁剪，
        // 面板弹性同步作用在整张玻璃卡与内容列上。
        Column(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(childFlexLayerBlock)
                .clip(revealShape)
                .padding(contentInset)
                .wrapContentWidth(AbsoluteAlignment.Left, unbounded = true)
                .width(innerContentWidth),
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
                        onCollapse = { state.close() },
                    )
                    // 表头始终独立响应点击收回，不进入下方拖选区域（对齐 Glasmio `LocalMenuItemDragSelectionEnabled provides false`）
                    CompositionLocalProvider(LocalDropdownPanelDragSelect provides null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                .offset(y = headerOffset)
                                .onSizeChanged { size ->
                                    if (size.height > 0 && size.height != measuredHeaderHeightPx) {
                                        measuredHeaderHeightPx = size.height
                                    }
                                }
                                .graphicsLayer { alpha = appearanceProgress },
                        ) {
                            header(key, headerState)
                        }
                    }

                    // 主体列表区挂载 Glasmio 单一滑动高亮矩形与拖选手势（既不拦截表头点击，又天然裁在列表可视区内）
                    CompositionLocalProvider(LocalDropdownPanelDragSelect provides childDragSelect) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .graphicsLayer { alpha = appearanceProgress }
                                .then(childDragModifier)
                                .dropdownPanelSlidingHighlight(childDragSelect)
                                .verticalScroll(childScroll, enabled = childScroll.maxValue > 0),
                        ) {
                            // 位于 verticalScroll 内部，始终以无界高度测出完整自然高度（含歌单异步加载后的高度变化）。
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { size ->
                                        if (size.height > 0 && size.height != measuredBodyHeightPx) {
                                            measuredBodyHeightPx = size.height
                                        }
                                    },
                            ) {
                                SonifyCascadingMenuSeparator(horizontalInset = 12.dp)
                                body(key)
                            }
                        }
                    }
                }
            }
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
                onClick = headerState.onCollapse,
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

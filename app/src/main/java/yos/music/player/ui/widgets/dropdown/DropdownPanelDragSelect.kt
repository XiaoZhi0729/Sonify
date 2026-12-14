package yos.music.player.ui.widgets.dropdown

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangularShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

// ── 跟手滑选 ────────────────────────────────────────────────────────
// 两处弹窗共用（LiquidGlassDropdownMenu 与 miuix 的 DropdownImpl + ListPopup），
// 区别只在状态由谁创建：前者自持，后者在 Popup 独立窗口里，需调用方创建后下发。
//
// 坐标系统一为**面板局部坐标**：面板整体缩放走 graphicsLayer，不进 layout 坐标。

/**
 * ⚠️ 形变参数必须**尺寸无关**。面板宽度随内容自适应（200~288dp）、高度随项数变化，
 * 「绝对 dp / 当前尺寸」的归一化会让效果在大面板上趋近于 0 ——
 * LiquidTopBarButton 的 `2dp / 高度` 就是现存的反例（42dp 上竖拖 40dp 约 4.8%，
 * 搬到几百 dp 高的面板上只剩零点几个百分点）。新增调用方别再抄那个写法。
 */

/** 沿拖动方向的最大拉伸比例（拖过行程基准时吃满） */
private const val DragStretchRatio = 0.045f

/**
 * 竖向行程基准相对横向的缩放（<1 = 更容易吃满），按展开进度插值。
 * 菜单只有几行高，竖向行程天然比横向短，用同一基准时竖拖明显迟钝。
 */
private const val VerticalDragRefScale = 0.6f

/** 长宽比惩罚下限：以 1:1 为界、偏离时才罚。coerceAtMost(1f) 在扁长面板上会砍掉三成 */
private const val AspectPenaltyFloor = 0.97f

/** 跟手滑选生效的最小展开进度：1:1 对齐 Glasmio `IosMenus.kt` 的 `MenuDragReadyProgress = 0.5f`。 */
private const val DragSelectReadyFraction = 0.5f

/**
 * 可滚动时判定「这是滚动、不是点选」的位移门槛（对齐 Glasmio `MenuDragTargets.kt:341` 的 10dp 迟滞）。
 */
private val ScrollTapSlop = 10.dp

// 1:1 复刻 Glasmio `MenuDragTargets.kt:64-85` 的滑动矩形弹簧与配色参数。
private val MenuSelectionGeometryStiffness = (2f * PI.toFloat() / 0.12f).let { it * it }
private val MenuSelectionFadeStiffness = (2f * PI.toFloat() / 0.30f).let { it * it }

private val SelectionBoundsSpring = spring<Rect>(
    dampingRatio = 1f,
    stiffness = MenuSelectionGeometryStiffness,
    visibilityThreshold = Rect(0.25f, 0.25f, 0.25f, 0.25f),
)
private val SelectionRadiusSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = MenuSelectionGeometryStiffness,
    visibilityThreshold = 0.25f,
)
private val SelectionFadeSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = MenuSelectionFadeStiffness,
    visibilityThreshold = 0.001f,
)

private fun glasmioMenuSelectionColor(isDark: Boolean): Color =
    (if (isDark) Color.White else Color(0xFF767680)).copy(alpha = 0.12f)

private fun Shape.selectionRadius(size: Size, density: Density, layoutDirection: LayoutDirection): Float =
    when (this) {
        is Capsule -> size.minDimension / 2f
        is RoundedRectangularShape -> corners(size, layoutDirection, density).topLeft.coerceIn(0f, size.minDimension / 2f)
        is CornerBasedShape -> topStart.toPx(size, density).coerceIn(0f, size.minDimension / 2f)
        else -> 0f
    }

internal data class MenuDragHighlightGeometry(
    val bounds: Rect,
    val clipping: Rect?,
    val radius: Float,
)

/**
 * 1:1 复刻 Glasmio `MenuDragTargets.kt` 的单一平滑滑动选中矩形（位置、尺寸、圆角、淡入淡出各自走临界阻尼弹簧）。
 */
internal class SonifyMenuDragHighlight {
    var clipping: Rect? by mutableStateOf(null)
        private set
    val bounds = Animatable(Rect.Zero, Rect.VectorConverter)
    val radius = Animatable(0f)
    val alpha = Animatable(0f)

    suspend fun retarget(geometry: MenuDragHighlightGeometry?, scope: CoroutineScope) {
        if (geometry == null) {
            if (alpha.targetValue != 0f) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    alpha.animateTo(0f, SelectionFadeSpring)
                }
            }
            return
        }
        if (alpha.value < 0.05f && alpha.targetValue == 0f) {
            alpha.snapTo(0f)
            bounds.snapTo(geometry.bounds)
            radius.snapTo(geometry.radius)
        }
        clipping = geometry.clipping
        if (bounds.targetValue != geometry.bounds) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                bounds.animateTo(geometry.bounds, SelectionBoundsSpring)
            }
        }
        if (radius.targetValue != geometry.radius) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                radius.animateTo(geometry.radius, SelectionRadiusSpring)
            }
        }
        if (alpha.targetValue != 1f) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                alpha.animateTo(1f, SelectionFadeSpring)
            }
        }
    }
}

/** 二级入口行悬停自动展开延迟（毫秒）；1:1 对齐 Glasmio `IosCascadingMenu.kt:537` 的 500ms。 */
val LocalMenuEntryAutoNavigateDelayMillis = compositionLocalOf<Long?> { null }

data class DragTransform(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
)

/**
 * 收起态（fraction=0，即顶栏那颗 42dp 圆钮）对齐 LiquidTopBarButton 的按压形变：
 * 放大 +6dp 当量（42dp 上 ≈14%），倾斜量 = minDimension × 0.05 × 按压点偏移/最大边。
 * 展开成面板后按 [DragStretchRatio] / tanh 跟手那一套走（面板面积大，纯缩放不够跟手）。
 */
private const val CollapsedPressScaleDp = 6f
private const val CollapsedPressTiltRatio = 0.05f

/**
 * 按压缩放 + 沿拖动方向拉伸 + tanh 阻尼跟手位移。菜单面板与整宽按钮共用这一套。
 *
 * 注意 penalty 只乘在**拉伸**项上（[DragTransform] 的 scaleX/scaleY），
 * 位移项走 tanh 且以 minDimension 归一化，不受宽高比惩罚影响。
 *
 * 两套形变按 fraction 连续插值：f=0 完全等于顶栏液态玻璃圆钮（LiquidTopBarButton）
 * 的按压手感，f=1 完全是面板原手感，展开动画中途不会跳变。
 *
 * @param shapeAspectRatio 长宽比惩罚的基准，null = 用实测宽高比。
 *   接近方形的面板传 null 即可（实测就是它的正常形状）。
 *   **天生长条**的控件（整宽按钮 360x40）必须传 1f：否则 penaltyY = 40/360 ≈ 0.11，
 *   纵向拉伸被砍到九分之一，等于把这条轴的跟手感关掉。
 *   惩罚是为防「意外扁长」，不该 punish 设计上就长条的形状。
 */
fun computeDragTransform(
    width: Float,
    height: Float,
    fraction: Float,
    pressProgress: Float,
    offset: Offset,
    density: Density,
    shapeAspectRatio: Float? = null,
): DragTransform {
    val selfH = height.coerceAtLeast(1f)
    val minDim = minOf(width, selfH).coerceAtLeast(1f)
    val f = fraction.coerceIn(0f, 1f)
    val press = pressProgress.coerceAtLeast(0f)
    val pressScale = 1f + with(density) { 4f.dp.toPx() } / selfH * press
    // 竖向行程基准按展开进度收紧（菜单就几行高，竖向行程天然短）
    val refY = minDim * (1f - (1f - VerticalDragRefScale) * f)
    val base = shapeAspectRatio
    val penaltyX = (base ?: width / selfH).coerceAtMost(AspectPenaltyFloor)
    val penaltyY = (base?.let { 1f / it } ?: (selfH / width)).coerceAtMost(AspectPenaltyFloor)
    val angle = atan2(offset.y, offset.x)
    val panelTransform = DragTransform(
        scaleX = pressScale + DragStretchRatio * abs(cos(angle) * offset.x / minDim) * penaltyX,
        scaleY = pressScale + DragStretchRatio * abs(sin(angle) * offset.y / refY) * penaltyY,
        translationX = minDim * tanh(0.08f * offset.x / minDim),
        translationY = minDim * tanh(0.08f * offset.y / minDim),
    )
    if (f >= 1f) return panelTransform
    // 收起态（= 顶栏圆钮）：+6dp 纯缩放 + 按压点倾斜，无拉伸、无 tanh 位移。
    // 倾斜照抄 LiquidTopBarButton：minDimension × 0.05 × pressOffset / maxDimension。
    val maxDim = maxOf(width, selfH).coerceAtLeast(1f)
    val collapsedScale = 1f + with(density) { CollapsedPressScaleDp.dp.toPx() } / selfH * press
    val collapsedTransform = DragTransform(
        scaleX = collapsedScale,
        scaleY = collapsedScale,
        translationX = minDim * CollapsedPressTiltRatio * offset.x / maxDim,
        translationY = minDim * CollapsedPressTiltRatio * offset.y / maxDim,
    )
    return DragTransform(
        scaleX = collapsedTransform.scaleX + (panelTransform.scaleX - collapsedTransform.scaleX) * f,
        scaleY = collapsedTransform.scaleY + (panelTransform.scaleY - collapsedTransform.scaleY) * f,
        translationX = collapsedTransform.translationX +
                (panelTransform.translationX - collapsedTransform.translationX) * f,
        translationY = collapsedTransform.translationY +
                (panelTransform.translationY - collapsedTransform.translationY) * f,
    )
}

/**
 * 滑选轴向。
 *
 * 竖排弹窗/侧栏按 Y 滑选（默认），横排面板（如课程长按的快捷条）按 X 滑选。
 * 状态上带轴向而不是各调用点各传一次：登记区间、命中测试、手势取坐标三处
 * 必须同轴，分开传迟早会漂。
 */
enum class DragSelectAxis { Vertical, Horizontal }

/** 菜单项登记信息：面板局部坐标下**沿滑选轴**的区间 + 精确节点坐标 + 点击动作 */
class DropdownPanelEntry internal constructor() {
    /**
     * 沿滑选轴的起止（不含 graphicsLayer 变换的 root 坐标减面板原点）。
     * 竖轴 = 上下缘，横轴 = 左右缘 —— 同一对字段，一套命中测试。
     */
    internal var start = 0f
    internal var end = 0f
    /** 横截轴区间（竖轴状态 = X 范围，横轴状态 = Y 范围）：二维命中用 */
    internal var crossStart = Float.NEGATIVE_INFINITY
    internal var crossEnd = Float.POSITIVE_INFINITY
    internal var action: (() -> Unit)? = null
    internal var enabled = true
    internal var coordinates: LayoutCoordinates? = null
    internal var highlightPadding: PaddingValues = PaddingValues(0.dp)
    internal var highlightShape: Shape = RectangleShape
    internal var autoNavigateDelayMillis: Long? = null

    internal fun containsInContainer(container: LayoutCoordinates?, localPos: Offset): Boolean {
        if (!enabled) return false
        val parent = container?.takeIf { it.isAttached } ?: return false
        val row = coordinates?.takeIf { it.isAttached } ?: return false
        val visible = parent.localBoundingBoxOf(row, clipBounds = true)
        return !visible.isEmpty && visible.contains(localPos)
    }

    internal fun geometry(
        container: LayoutCoordinates?,
        density: Density,
        layoutDirection: LayoutDirection,
    ): MenuDragHighlightGeometry? {
        val parent = container?.takeIf { it.isAttached } ?: return null
        val row = coordinates?.takeIf { it.isAttached } ?: return null
        val rawBounds = parent.localBoundingBoxOf(row, clipBounds = false)
        val rawVisible = parent.localBoundingBoxOf(row, clipBounds = true)
        if (rawBounds.isEmpty || rawVisible.isEmpty || !rawBounds.topLeft.isFinite || !rawBounds.bottomRight.isFinite) {
            return null
        }
        val padL = with(density) { highlightPadding.calculateLeftPadding(layoutDirection).toPx() }
        val padT = with(density) { highlightPadding.calculateTopPadding().toPx() }
        val padR = with(density) { highlightPadding.calculateRightPadding(layoutDirection).toPx() }
        val padB = with(density) { highlightPadding.calculateBottomPadding().toPx() }
        val bounds = Rect(
            left = rawBounds.left + padL,
            top = rawBounds.top + padT,
            right = (rawBounds.right - padR).coerceAtLeast(rawBounds.left + padL),
            bottom = (rawBounds.bottom - padB).coerceAtLeast(rawBounds.top + padT),
        )
        if (bounds.isEmpty) return null
        val clip = if (rawVisible != rawBounds) {
            Rect(
                left = if (rawVisible.left > rawBounds.left) rawVisible.left else 0f,
                top = if (rawVisible.top > rawBounds.top) rawVisible.top else 0f,
                right = if (rawVisible.right < rawBounds.right) rawVisible.right else parent.size.width.toFloat(),
                bottom = if (rawVisible.bottom < rawBounds.bottom) rawVisible.bottom else parent.size.height.toFloat(),
            )
        } else null
        val r = highlightShape.selectionRadius(bounds.size, density, layoutDirection)
        return MenuDragHighlightGeometry(bounds, clip, r)
    }
}

/**
 * 面板侧：把展开进度登记给状态，供面板外的驱动方（长按触发区）判断命中时机。
 *
 * 必须**成对**登记与清理：状态对象由 `remember` 长期持有，面板离场后若 provider 还
 * 指着已死亡的 `Animatable`，下次复用时 `currentFraction()` 会读到陈旧值。
 * 用 SideEffect（而非组合期直写）保证写入发生在组合成功提交之后。
 */
@Composable
fun DropdownPanelDragSelectState.registerFraction(progress: () -> Float) {
    SideEffect { registerFractionProvider(progress) }
    DisposableEffect(this) {
        onDispose { registerFractionProvider(null) }
    }
}

/** 跟手滑选状态。由面板内容层创建，经 [LocalDropdownPanelDragSelect] 下发给菜单项。
 *
 * 构造器放开为 public（2026-10-10）：创建方都是**模块外的面板**——
 * :app 的平板侧栏、:ui-shared 的玻璃菜单。internal 会让它们无法构造本状态。
 */
class DropdownPanelDragSelectState(
    /** 滑选轴向；横排面板传 [DragSelectAxis.Horizontal]，默认竖排 */
    val axis: DragSelectAxis = DragSelectAxis.Vertical,
) {
    private val entries = mutableStateListOf<DropdownPanelEntry>()

    /** 当前命中的项；null = 松手不执行，菜单保持展开 */
    var selected by mutableStateOf<DropdownPanelEntry?>(null)
        internal set

    /**
     * 列表是否一屏装得下。
     *
     * 装不下时**跟手滑选禁用**，纵向手势归 verticalScroll；
     * [dropdownPanelDragSelect] 只认「位移没超过 slop 的点按」。
     */
    var fitsOnScreen by mutableStateOf(true)
        internal set

    /** 面板顶端在 root 里的 y，供菜单项把 boundsInRoot 换算成面板局部坐标（竖轴） */
    var panelTopInRoot by mutableFloatStateOf(0f)

    /** 面板左缘在 root 里的 x（横轴用，竖轴不读） */
    var panelLeftInRoot by mutableFloatStateOf(0f)

    /** 当前活跃拖拽手势的屏幕坐标起点与实时位置（供 MenuPanelFlex 驱动速度型弹性形变） */
    var activeDragOriginInScreen by mutableStateOf<Offset?>(null)
        internal set

    var activeDragPositionInScreen by mutableStateOf<Offset?>(null)
        internal set

    /** 面板级单矩形滑动高亮层容器坐标（与菜单项同在内容子树，天然免疫 graphicsLayer 缩放/形变漂移） */
    internal var containerCoords: LayoutCoordinates? = null
    internal var layoutRevision by mutableIntStateOf(0)
        private set
    internal var hasSlidingHighlightLayer by mutableStateOf(false)
    internal val highlight = SonifyMenuDragHighlight()

    internal fun onLayoutChanged() {
        if (Snapshot.withoutReadObservation { selected != null }) {
            layoutRevision++
        }
    }

    internal fun updateScreenDrag(origin: Offset?, position: Offset?) {
        activeDragOriginInScreen = origin
        activeDragPositionInScreen = position
    }

    internal fun clearScreenDrag() {
        activeDragOriginInScreen = null
        activeDragPositionInScreen = null
    }

    /**
     * 面板展开进度提供者（0..1，可能过冲）。面板在组合期经
     * `registerFractionProvider` 登记，供**面板外**的手势（长按触发区）判断时机：
     *
     * 面板生长期间内容走 graphicsLayer 缩放，而菜单项登记的是最终布局位（不含变换），
     * 此时命中会让手指与看到的行错位。所以必须先等到 [DragSelectReadyFraction]。
     *
     * 未登记时返回 0f（而不是 1f）：没有面板就没有可命中的项，宁可不命中也不要静默错位。
     */
    private var fractionProvider: (() -> Float)? = null

    internal fun registerFractionProvider(provider: (() -> Float)?) {
        fractionProvider = provider
    }

    /** @return 当前面板展开进度；未登记 = 0f（不可命中） */
    fun currentFraction(): Float = fractionProvider?.invoke() ?: 0f

    /** 面板是否已长到可以命中菜单项的进度（同 [DragSelectReadyFraction]） */
    fun isReadyForHitTest(): Boolean = currentFraction() >= DragSelectReadyFraction

    internal fun register(entry: DropdownPanelEntry) {
        if (!entries.contains(entry)) entries.add(entry)
    }

    internal fun unregister(entry: DropdownPanelEntry) {
        entries.remove(entry)
        if (selected === entry) selected = null
    }

    internal fun updateBounds(entry: DropdownPanelEntry, start: Float, end: Float) {
        entry.start = start
        entry.end = end
    }

    internal fun updateCrossBounds(entry: DropdownPanelEntry, crossStart: Float, crossEnd: Float) {
        entry.crossStart = crossStart
        entry.crossEnd = crossEnd
    }

    /** @param position 沿滑选轴的面板局部坐标（竖轴 y / 横轴 x）；@return 命中的项，null = 空白处 */
    internal fun hitTest(position: Float): DropdownPanelEntry? {
        val hit = entries.firstOrNull { it.enabled && position >= it.start && position < it.end }
        selected = hit
        return hit
    }

    /**
     * 二维命中：轴向区间 + 横截区间同时命中才算。横排按钮（如歌曲菜单顶排三钮）
     * 在竖轴状态下共用同一条 Y 带，只有靠 X 区间才能区分；单一轴向命中会永远
     * 返回第一个登记项。
     */
    internal fun hitTest2D(x: Float, y: Float): DropdownPanelEntry? {
        val container = containerCoords?.takeIf { it.isAttached }
        if (container != null) {
            val local = Offset(x, y)
            val hitByLayout = entries.asReversed().firstOrNull { it.containsInContainer(container, local) }
            if (hitByLayout != null || entries.any { it.coordinates?.isAttached == true }) {
                selected = hitByLayout
                return hitByLayout
            }
        }
        val axisValue = if (axis == DragSelectAxis.Horizontal) x else y
        val crossValue = if (axis == DragSelectAxis.Horizontal) y else x
        val hit = entries.firstOrNull {
            it.enabled &&
                    axisValue >= it.start && axisValue < it.end &&
                    crossValue >= it.crossStart && crossValue < it.crossEnd
        }
        selected = hit
        return hit
    }

    /**
     * 面板**外**的驱动方（长按触发区）专用命中：入参是 root 坐标。
     *
     * 菜单项登记的是面板局部坐标（`boundsInRoot - panelTopInRoot/panelLeftInRoot`），
     * 面板内手势喂的 `change.position` 天然就是节点本地坐标。面板外的驱动方手里只有
     * root 坐标，换算这一步必须收在这里做 —— 让每个调用点自己减，迟早会漏。
     */
    internal fun hitTest2DInRoot(rootX: Float, rootY: Float): DropdownPanelEntry? =
        hitTest2D(rootX - panelLeftInRoot, rootY - panelTopInRoot)

    internal fun clear() {
        selected = null
    }
}

val LocalDropdownPanelDragSelect =
    compositionLocalOf<DropdownPanelDragSelectState?> { null }

/**
 * 面板上**唯一**的手势状态：按下 → 命中 → 逐帧改命中 → 松手执行。
 * 菜单项上不能再挂 clickable —— 两个手势状态互相抢事件正是「先按住再滑动会跳状态」的根因。
 *
 * 命中沿 [DragSelectAxis] 轴取坐标：竖排面板（下拉菜单/侧栏）用 y，
 * 横排面板（课程快捷条）用 x —— 三处（登记/命中/手势）同轴由状态保证。
 *
 * 收起态不接管（面板太小、没有项可选），也不消费 down 事件，收起态点按展开仍走触发区
 * 原有的 clickable。
 *
 * @param fraction 现读展开进度。**不能捕获** —— `pointerInput(Unit)` 的 lambda
 *   只在首次组合跑一次，捕获会得到陈旧值（曾因此导致「直接滑动毫无反应」）。
 * @param onPointerDown/Move/Up 指针观察回调（可选）：滑选手势消费事件后，
 *   外挂的 inspectDragGestures 会看到 isConsumed 而取消——按压高光/形变这类
 *   需要全程跟手的层应由这里直接驱动，不再自挂手势层。
 */
fun Modifier.dropdownPanelDragSelect(
    state: DropdownPanelDragSelectState,
    fraction: () -> Float,
    hapticFeedback: HapticFeedback,
    onPointerDown: ((Offset) -> Unit)? = null,
    onPointerMove: ((Offset) -> Unit)? = null,
    onPointerUp: (() -> Unit)? = null,
): Modifier = pointerInput(Unit) {
    val scrollSlop = ScrollTapSlop.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // 面板没长开时不参与：收起态照常点按展开
        if (fraction() < DragSelectReadyFraction) return@awaitEachGesture
        if (!state.fitsOnScreen) {
            // 一屏装不下：纵向手势归 verticalScroll，这里只补「点选」。
            // 位移超过 slop 判为滚动：放弃本次点选且不消费事件，滚动不受影响。
            val startY = down.position.y
            val startX = down.position.x
            state.hitTest2D(down.position.x, down.position.y)
            onPointerDown?.invoke(down.position)
            var scrolled = false
            var upChange: PointerInputChange? = null
            while (true) {
                val change = awaitPointerEvent()
                    .changes.fastFirstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    upChange = change
                    break
                }
                onPointerMove?.invoke(change.position)
                if (abs(change.position.y - startY) > scrollSlop ||
                    abs(change.position.x - startX) > scrollSlop
                ) {
                    scrolled = true
                    break
                }
            }
            val tapped = state.selected
            state.clear()
            onPointerUp?.invoke()
            if (!scrolled) {
                // 消费抬手事件，避免未消费的 tap 冒泡到外层全屏关闭遮罩（detectTapGestures），
                // 导致点击二级入口等不自动关闭面板的菜单项时「点击即返回」。
                upChange?.consume()
                tapped?.action?.invoke()
            }
            return@awaitEachGesture
        }
        // 一屏装得下：跟手滑选，独占该轴手势
        down.consume()
        var lastHit = state.hitTest2D(down.position.x, down.position.y)
        onPointerDown?.invoke(down.position)
        while (true) {
            val change = awaitPointerEvent()
                .changes.fastFirstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val hit = state.hitTest2D(change.position.x, change.position.y)
            if (hit != null && hit !== lastHit) {
                // 1:1 对齐 Glasmio `MenuDragTargets.kt:263` 的 SegmentFrequentTick 触觉反馈
                hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            lastHit = hit
            onPointerMove?.invoke(change.position)
            change.consume()
        }
        val hit = state.selected
        state.clear()
        onPointerUp?.invoke()
        hit?.action?.invoke()
    }
}

/**
 * 面板的按压 / 跟手拉伸 / 阻尼位移形变。
 *
 * 挂在两个槽位的共同父层（玻璃壳与内容层的父节点），玻璃、边光、阴影、内容
 * 才会整体变形；挂到内容层只能让文字动。收起态的形变幅度天然趋近 0。
 */
fun Modifier.dropdownPanelDragTransform(
    fraction: () -> Float,
    pressProgress: () -> Float,
    dragOffset: () -> Offset,
): Modifier = composed {
    graphicsLayer {
        val t = computeDragTransform(
            width = size.width,
            height = size.height,
            fraction = fraction(),
            pressProgress = pressProgress(),
            offset = dragOffset(),
            density = this,
        )
        scaleX = t.scaleX
        scaleY = t.scaleY
        translationX = t.translationX
        translationY = t.translationY
    }
}

/**
 * 面板级单一平滑滑动高亮层（1:1 复刻 Glasmio `MenuDragTargets.kt`）：
 * - 在面板背景与菜单项之间绘制唯一一块 `ContinuousRoundedRectangle` 高亮矩形；
 * - 位置/宽高/圆角以 `0.12s` 临界阻尼弹簧平滑跟滑变形，淡入淡出以 `0.30s` 弹簧过渡；
 * - 悬停在带二级菜单的入口行上超过 `500ms` 自动触发级联展开。
 */
@Composable
fun Modifier.dropdownPanelSlidingHighlight(
    state: DropdownPanelDragSelectState?,
): Modifier {
    if (state == null) return this
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val appDark = isDropdownDarkTheme()
    val highlightColor = rememberUpdatedState(glasmioMenuSelectionColor(appDark))
    val highlight = state.highlight

    DisposableEffect(state) {
        state.hasSlidingHighlightLayer = true
        onDispose { state.hasSlidingHighlightLayer = false }
    }

    LaunchedEffect(state, density, layoutDirection) {
        snapshotFlow {
            state.selected?.let { entry ->
                state.layoutRevision
                entry.geometry(state.containerCoords, density, layoutDirection)
            }
        }.collect { geometry ->
            highlight.retarget(geometry, this)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.selected }.collectLatest { entry ->
            val delayMs = entry?.autoNavigateDelayMillis
            if (entry != null && delayMs != null && delayMs > 0L) {
                delay(delayMs)
                if (state.selected === entry && entry.enabled) {
                    state.clear()
                    state.clearScreenDrag()
                    entry.action?.invoke()
                }
            }
        }
    }

    val outlineGeometry = remember(highlight) {
        derivedStateOf {
            highlight.bounds.value.size to highlight.radius.value
        }
    }

    return this
        .onGloballyPositioned { coords ->
            state.containerCoords = coords
            state.onLayoutChanged()
        }
        .drawWithCache {
            val (rectSize, cornerRadius) = outlineGeometry.value
            val outline = if (rectSize.isEmpty()) null
            else ContinuousRoundedRectangle(cornerRadius.coerceIn(0f, rectSize.minDimension / 2f))
                .createOutline(rectSize, layoutDirection, this)
            onDrawBehind {
                if (outline == null) return@onDrawBehind
                val tint = highlightColor.value
                val alpha = highlight.alpha.value * tint.alpha
                if (alpha <= 0.001f) return@onDrawBehind
                val offset = highlight.bounds.value.topLeft
                val clip = highlight.clipping ?: Rect(Offset.Zero, size)
                clipRect(clip.left, clip.top, clip.right, clip.bottom) {
                    translate(offset.x, offset.y) {
                        drawOutline(outline, tint.copy(alpha = alpha))
                    }
                }
            }
        }
}

/** 命中项的遮罩底色（1:1 对齐 Glasmio `MenuDragTargets.kt:65-66`） */
private fun dropdownPanelEntryHighlightColor(isDark: Boolean): Color =
    glasmioMenuSelectionColor(isDark)

@Composable
fun Modifier.dropdownPanelEntry(
    enabled: Boolean,
    state: DropdownPanelDragSelectState? = null,
    highlightPadding: PaddingValues = PaddingValues(0.dp),
    highlightShape: Shape = RectangleShape,
    selected: Boolean = false,
    autoNavigateDelayMillis: Long? = LocalMenuEntryAutoNavigateDelayMillis.current,
    action: () -> Unit,
): Modifier = composed {
    val dragSelect = state ?: LocalDropdownPanelDragSelect.current
    val entry = remember(dragSelect) { DropdownPanelEntry() }
    DisposableEffect(dragSelect, entry) {
        dragSelect?.register(entry)
        onDispose { dragSelect?.unregister(entry) }
    }
    SideEffect {
        entry.action = action
        entry.enabled = enabled
        entry.highlightPadding = highlightPadding
        entry.highlightShape = highlightShape
        entry.autoNavigateDelayMillis = autoNavigateDelayMillis
    }
    val delegatedToSlidingLayer = dragSelect?.hasSlidingHighlightLayer == true
    val dragSelected = dragSelect?.selected
    val visible = if (delegatedToSlidingLayer) {
        dragSelected == null && selected
    } else if (dragSelected != null) {
        dragSelected === entry
    } else {
        selected
    }
    val maskAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = SelectionFadeSpring,
        label = "dropdownPanelEntryAlpha",
    )
    val appDark = isDropdownDarkTheme()
    val highlightColor = dropdownPanelEntryHighlightColor(appDark)
    this
        .onGloballyPositioned {
            entry.coordinates = it
            val dragState = dragSelect ?: return@onGloballyPositioned
            dragState.onLayoutChanged()
            val bounds = it.boundsInRoot()
            if (dragState.axis == DragSelectAxis.Horizontal) {
                val left = bounds.left - dragState.panelLeftInRoot
                dragState.updateBounds(entry, left, left + it.size.width)
                val top = bounds.top - dragState.panelTopInRoot
                dragState.updateCrossBounds(entry, top, top + it.size.height)
            } else {
                val top = bounds.top - dragState.panelTopInRoot
                dragState.updateBounds(entry, top, top + it.size.height)
                val left = bounds.left - dragState.panelLeftInRoot
                dragState.updateCrossBounds(entry, left, left + it.size.width)
            }
        }
        .drawBehind {
            if (maskAlpha <= 0f) return@drawBehind
            val maskColor = highlightColor.copy(
                alpha = highlightColor.alpha * maskAlpha
            )
            val padLeft = highlightPadding.calculateLeftPadding(layoutDirection).toPx()
            val padTop = highlightPadding.calculateTopPadding().toPx()
            val padRight = highlightPadding.calculateRightPadding(layoutDirection).toPx()
            val padBottom = highlightPadding.calculateBottomPadding().toPx()
            val boxW = (size.width - padLeft - padRight).coerceAtLeast(0f)
            val boxH = (size.height - padTop - padBottom).coerceAtLeast(0f)
            val outline = highlightShape.createOutline(Size(boxW, boxH), layoutDirection, this)
            withTransform({ translate(padLeft, padTop) }) {
                when (outline) {
                    is Outline.Rectangle ->
                        clipRect(0f, 0f, boxW, boxH) { drawRect(maskColor) }
                    is Outline.Rounded ->
                        clipPath(Path().apply { addRoundRect(outline.roundRect) }) {
                            drawRect(maskColor)
                        }
                    is Outline.Generic ->
                        clipPath(Path().apply { addPath(outline.path) }) {
                            drawRect(maskColor)
                        }
                }
            }
        }
}
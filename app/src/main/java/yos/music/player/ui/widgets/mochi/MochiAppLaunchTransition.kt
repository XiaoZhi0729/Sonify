package yos.music.player.ui.widgets.mochi

import android.annotation.SuppressLint
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import yos.music.player.ui.navigation.ArtistPageAppearance
import yos.music.player.ui.navigation.LocalHouseScrimTransition
import yos.music.player.ui.navigation.PageScrimTransition
import yos.music.player.ui.theme.isFlamingoInDarkMode
import yos.music.player.ui.theme.rememberScreenCornerRadius
import java.util.WeakHashMap
import kotlin.math.ceil

/**
 * 专区卡片以 Mochi「打开应用式」容器变形展开的目标参数。
 */
@Immutable
data class MochiZoneLaunchTarget(
    val zoneId: Long,
    val ipId: Long,
    val name: String,
    val coverUrl: String
)

internal fun zoneSourceKey(zoneId: Long): String = "zone:$zoneId"

/**
 * 源自 `mochi-compose`（`MochiNavigator` + `MochiNavHost` + `NavGeometry`）的应用式容器变形协调器：
 * - 支持背景页面景深缩小（`0.94f` + 屏幕物理圆角 + 压暗 scrim + 黑色底幕）；
 * - 支持全屏任意位置右滑返回（跟手缩小 + 速度回弹 / 提交）与系统预测性返回；
 * - 支持打开/关闭中途点击或返回无缝掉头（保留弹簧速度与透明度衔接，不闪跳）。
 */
@Stable
class MochiZoneLaunchState {
    internal val entries = mutableStateListOf<MochiZoneLaunchEntry>()
    private var nextId = 1

    val canPop: Boolean get() = entries.any { !it.closing }
    val isTransitioning: Boolean get() = entries.any { it.inTransition }

    internal var underContentCoords: LayoutCoordinates? by mutableStateOf(null)
    private val sources = HashMap<String, ZoneSourceHandle>()

    internal fun registerSource(h: ZoneSourceHandle) {
        sources[h.key] = h
    }

    internal fun unregisterSource(h: ZoneSourceHandle) {
        if (sources[h.key] === h) sources.remove(h.key)
    }

    internal fun source(key: String): ZoneSourceHandle? = sources[key]

    internal fun activeEntryForSource(key: String): MochiZoneLaunchEntry? {
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            if (e.sourceKey == key) return e
        }
        return null
    }

    /**
     * 打开专区详情：若同来源正在缩回，直接原地掉头长回整屏；否则新建变形条目展开。
     */
    fun open(target: MochiZoneLaunchTarget) {
        val key = zoneSourceKey(target.zoneId)
        val leaving = entries.asReversed().takeWhile { it.closing }.firstOrNull { it.sourceKey == key }
        if (leaving != null) {
            leaving.closing = false
            return
        }
        entries.removeAll { it.closing }
        if (entries.any { it.target.zoneId == target.zoneId }) return
        entries.clear()
        entries += MochiZoneLaunchEntry(
            id = nextId++,
            target = target,
            sourceKey = key,
            opened = false
        )
    }

    /**
     * 触发当前展开页缩回来源卡片。
     */
    fun close(): Boolean {
        val open = entries.lastOrNull { !it.closing } ?: return false
        open.closing = true
        return true
    }

    internal fun remove(entry: MochiZoneLaunchEntry) {
        entries.remove(entry)
    }

    /**
     * 宿主暂时离场（如从专区详情进一步推入歌单/专辑/艺人页）时整理转场状态：
     * 清除已开始关闭的残余条目，并将打开中条目标记为恢复后直接落稳，避免返回搜索屋时重播展开动画。
     */
    internal fun settleForHostDetach() {
        entries.removeAll { it.closing }
        for (i in 0 until entries.size) {
            val e = entries[i]
            e.started = true
            e.snapOnResume = true
        }
    }
}

val LocalMochiZoneLaunchState = staticCompositionLocalOf<MochiZoneLaunchState?> { null }
internal val LocalMochiZoneEntry = staticCompositionLocalOf<MochiZoneLaunchEntry?> { null }

/**
 * 当前专区详情页的打开动画是否已落稳且未进入关闭状态；
 * 用于在 300ms 展开弹簧期间暂缓提交首批大列表 UI，消除首帧测量掉帧。
 */
@Composable
fun rememberMochiZoneSettled(): State<Boolean> {
    val e = LocalMochiZoneEntry.current
    return remember(e) { derivedStateOf { e == null || (!e.inTransition && !e.closing) } }
}

/**
 * 将详情页状态挂靠在当前 [MochiZoneLaunchEntry] 上：
 * 从专区详情页推入歌单/专辑/歌手等二级路由再返回时，条目仍在宿主栈中，状态原样保留；
 * 当专区详情关闭并退回搜索页后，条目被移除，状态随之释放。
 */
@Composable
internal fun <T : Any> rememberMochiZoneRetainedState(
    vararg keys: Any,
    factory: () -> T
): T {
    val entry = LocalMochiZoneEntry.current
    val compositeKey = remember(*keys) { keys.toList() }
    return if (entry != null) {
        remember(entry, compositeKey) { entry.getOrPutRetainedState(compositeKey, factory) }
    } else {
        remember(compositeKey) { factory() }
    }
}

/**
 * 把底栏 65% 渐隐遮罩的换色进度与 [MochiZoneLaunchState] 的容器展开/右滑/缩回同步起来：
 * 下层浏览页（如开启封面取色的搜索页）只在仍露在外面的比例内保留自己的底部色，
 * 随着详情页盖满或缩回，底栏遮罩平滑交叉过渡到详情页底色，避免出现底部渐变“抢跳”或不动的问题。
 */
@Composable
fun rememberZoneUnderScrimTransition(
    state: MochiZoneLaunchState,
    base: PageScrimTransition
): PageScrimTransition = remember(state, base) {
    PageScrimTransition(
        progress = derivedStateOf {
            val top = state.entries.lastOrNull()
            val cover = if (top == null) 0f else MochiAppLaunchMath.underScrimCover(top.progress.value, top.back.value)
            (base.progress.value * (1f - cover)).coerceIn(0f, 1f)
        },
        transitioning = derivedStateOf {
            base.transitioning.value || state.isTransitioning
        }
    )
}

internal class ZoneSourceHandle(var key: String) {
    var coords: LayoutCoordinates? = null
    var layer: GraphicsLayer? = null
    var size: Size = Size.Zero
    var radius: Float = 0f
    var color: Color = Color.Transparent
}

@Stable
internal class MochiZoneLaunchEntry(
    val id: Int,
    val target: MochiZoneLaunchTarget,
    val sourceKey: String,
    opened: Boolean
) {
    val progress = Animatable(if (opened) 1f else 0f)
    val move = Animatable(if (opened) 1f else 0f)
    val back = Animatable(0f)

    var backEdge by mutableIntStateOf(0)
    var backDy by mutableFloatStateOf(0f)
    var backActive by mutableStateOf(false)

    private var closingState by mutableStateOf(false)
    var closing: Boolean
        get() = closingState
        set(value) {
            if (value != closingState) {
                turnVelocity = progress.velocity
                turnMoveVelocity = move.velocity
            }
            closingState = value
        }

    var turnVelocity = 0f
    var turnMoveVelocity = 0f

    val fade = Animatable(1f)
    var fadeClosing = false
    var fadeFromCard = 0f
    var fadeFromCover = 0f

    var started = opened
    var snapOnResume = false

    val inTransition: Boolean by derivedStateOf {
        closing || backActive || progress.isRunning || progress.value != 1f || back.value != 0f ||
            move.isRunning || move.value != 1f
    }

    private val retainedStates = HashMap<Any, Any>()

    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> getOrPutRetainedState(key: Any, factory: () -> T): T {
        return retainedStates.getOrPut(key, factory) as T
    }
}

/**
 * 标记可作为 Mochi 容器变形来源的专区卡片，并在打开/缩回期间隐藏原位并录制一次硬件离屏层。
 * 建议放在 `mochiPressDeform()` 之前，以采集完整卡片边界并在同一层上保持连续观感。
 */
fun Modifier.mochiZoneSource(
    zoneId: Long,
    cornerRadius: Dp,
    color: Color
): Modifier = this then ZoneSourceElement(zoneSourceKey(zoneId), cornerRadius, color)

private data class ZoneSourceElement(
    val key: String,
    val radius: Dp,
    val color: Color
) : ModifierNodeElement<ZoneSourceNode>() {
    override fun create(): ZoneSourceNode = ZoneSourceNode(key, radius, color)

    override fun update(node: ZoneSourceNode) {
        node.update(key, radius, color)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "mochiZoneSource"
        properties["key"] = key
        properties["cornerRadius"] = radius
        properties["color"] = color
    }
}

private class ZoneSourceNode(
    key: String,
    private var radius: Dp,
    private var color: Color
) : Modifier.Node(),
    CompositionLocalConsumerModifierNode,
    LayoutAwareModifierNode,
    DrawModifierNode {

    private val handle = ZoneSourceHandle(key)
    private var state: MochiZoneLaunchState? = null
    private var recorded = false
    private var recordedSize = Size.Unspecified
    private var recordedEntryId = -1
    private var recordedPhase = -1

    @SuppressLint("SuspiciousCompositionLocalModifierRead")
    override fun onAttach() {
        state = currentValueOf(LocalMochiZoneLaunchState)
        sync()
        state?.registerSource(handle)
    }

    override fun onDetach() {
        state?.unregisterSource(handle)
        state = null
        handle.coords = null
        handle.layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        handle.layer = null
        resetRecording()
    }

    fun update(key: String, radius: Dp, color: Color) {
        val changed = key != handle.key || this.radius != radius || this.color != color
        this.radius = radius
        this.color = color
        if (key != handle.key) {
            state?.unregisterSource(handle)
            handle.key = key
            state?.registerSource(handle)
        }
        if (changed) resetRecording()
        if (isAttached) sync()
    }

    private fun resetRecording() {
        recorded = false
        recordedSize = Size.Unspecified
        recordedEntryId = -1
        recordedPhase = -1
    }

    private fun sync() {
        handle.radius = with(requireDensity()) { radius.toPx() }
        handle.color = color
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        handle.coords = coordinates
    }

    override fun ContentDrawScope.draw() {
        handle.size = size
        val activeEntry = state?.activeEntryForSource(handle.key)
        if (activeEntry == null) {
            handle.layer?.let {
                requireGraphicsContext().releaseGraphicsLayer(it)
                handle.layer = null
            }
            resetRecording()
            drawContent()
            return
        }
        if (size.width < 1f || size.height < 1f) {
            recorded = false
            recordedSize = Size.Unspecified
            return
        }
        // 转场中仅按阶段录制一次离屏纹理，后续每帧只由 GPU 按容器宽度缩放绘制
        val phase = (if (activeEntry.closing) 1 else 0) or (if (activeEntry.backActive) 2 else 0)
        val existing = handle.layer
        if (existing != null &&
            recorded &&
            recordedSize == size &&
            recordedEntryId == activeEntry.id &&
            recordedPhase == phase
        ) {
            return
        }
        val layer = existing ?: requireGraphicsContext().createGraphicsLayer().also { handle.layer = it }
        layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layer.record { this@draw.drawContent() }
        recorded = true
        recordedSize = size
        recordedEntryId = activeEntry.id
        recordedPhase = phase
    }
}

/**
 * 源自 `mochi-compose` `NavGeometry.kt` 与 `NavPageMask.kt` 的容器变形几何与淡化数学模型（纯函数）。
 */
internal object MochiAppLaunchMath {
    const val UnderScale: Float = 0.94f
    const val BackScale: Float = 0.86f
    const val SourceScrimLightAlpha: Float = 0.36f
    const val SourceScrimDarkAlpha: Float = 0.60f

    const val CardFadeFrom: Float = 0.22f
    const val CardFadeTo: Float = 0.72f
    const val PageFadeFrom: Float = 0.36f
    const val PageFadeTo: Float = 0.88f
    const val CloseCoverFrom: Float = 0.18f
    const val CloseCoverTo: Float = 0.74f
    const val CloseCardFrom: Float = 0.45f
    const val CloseCardTo: Float = 0.96f

    data class LaunchFrame(
        val rect: Rect,
        val cornerPx: Float,
        val contentScale: Float,
        val contentAlpha: Float,
        val coverAlpha: Float,
        val cardAlpha: Float,
        val underScale: Float,
        val underDim: Float,
        val scrimAlpha: Float,
        val hasSource: Boolean
    )

    fun openUnderScale(
        progress: Float,
        back: Float,
        underScale: Float = UnderScale
    ): Float {
        val p = progress.coerceIn(0f, 1f)
        val bk = back.coerceIn(0f, 1f)
        val opened = lerp(1f, underScale, p)
        // 拖动返回时背景页面往回长一半，预告「松手就回到这里」
        return lerp(opened, lerp(underScale, 1f, 0.5f), bk)
    }

    fun mapUnder(rect: Rect, full: Rect, underScale: Float): Rect {
        if (underScale == 1f) return rect
        val c = full.center
        return Rect(c + (rect.topLeft - c) * underScale, c + (rect.bottomRight - c) * underScale)
    }

    fun navUnderDim(progress: Float, back: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val b = back.coerceIn(0f, 1f)
        return (p * (1f - b) + 0.5f * b).coerceIn(0f, 1f)
    }

    /**
     * 底部渐隐遮罩可见度：转场离开原页时（p: 0.02..0.22）平滑淡出，
     * 中段（0.22..0.78）卡片与背景缩回期间保持 0（不卡在缩小的页面上方挡视野），
     * 展开快落定时（0.78..0.98）再平稳淡入；右滑返手一拉立刻快速淡出。
     */
    fun bottomScrimVisibility(progress: Float, back: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val b = back.coerceIn(0f, 1f)
        if (b > 0.001f) {
            return (1f - smoothstep(0f, 0.18f, b)).coerceIn(0f, 1f)
        }
        val nearUnder = 1f - smoothstep(0.02f, 0.22f, p)
        val nearDetail = smoothstep(0.78f, 0.98f, p)
        return maxOf(nearUnder, nearDetail).coerceIn(0f, 1f)
    }

    /**
     * 下层页颜色让位于目标页颜色的进度：完全在 [bottomScrimVisibility] == 0 的
     * 0.25..0.70 窗口内走完 0->1，这样遮罩退场与回场时颜色不会穿帮混合。
     */
    fun underScrimCover(progress: Float, back: Float): Float =
        smoothstep(0.25f, 0.70f, navUnderDim(progress, back))

    fun gestureRect(
        base: Rect,
        hostSize: Size,
        back: Float,
        backDy: Float,
        backEdge: Int,
        backScale: Float = BackScale
    ): Rect {
        if (back == 0f) return base
        val sc = lerp(1f, backScale, back)
        val dir = if (backEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
        val maxDy = hostSize.height * 0.04f
        val dy = (backDy * 0.1f).coerceIn(-maxDy, maxDy) * (back * 4f).coerceAtMost(1f)
        val c = base.center + Offset(dir * hostSize.width * 0.03f * back, dy)
        val half = Offset(base.width * sc / 2f, base.height * sc / 2f)
        return Rect(c - half, c + half)
    }

    fun fadeOf(
        progress: Float,
        fadeClock: Float,
        fadeClosing: Boolean,
        fadeFrom: Float,
        isCard: Boolean
    ): Float {
        val t = fadeClock.coerceIn(0f, 1f)
        val p = progress.coerceIn(0f, 1f)
        return if (fadeClosing) {
            val curve = if (isCard) {
                smoothstep(CloseCardFrom, CloseCardTo, t)
            } else {
                smoothstep(CloseCoverFrom, CloseCoverTo, t)
            }
            lerp(fadeFrom, 1f, curve)
        } else {
            val target = if (isCard) {
                1f - smoothstep(CardFadeFrom, CardFadeTo, p)
            } else {
                1f - smoothstep(PageFadeFrom, PageFadeTo, p)
            }
            lerp(fadeFrom, target, t)
        }.coerceIn(0f, 1f)
    }

    fun computeFrame(
        hostSize: Size,
        rawSourceRect: Rect?,
        sourceCornerPx: Float,
        screenCornerPx: Float,
        sizeProgress: Float,
        moveProgress: Float,
        backProgress: Float = 0f,
        backDy: Float = 0f,
        backEdge: Int = 0,
        fadeClock: Float = 1f,
        fadeClosing: Boolean = false,
        fadeFromCard: Float = 0f,
        fadeFromCover: Float = 0f,
        isDark: Boolean = false,
        targetUnderScale: Float = UnderScale
    ): LaunchFrame {
        val u = openUnderScale(sizeProgress, backProgress, targetUnderScale)
        val dim = navUnderDim(sizeProgress, backProgress)
        val scrimMax = if (isDark) SourceScrimDarkAlpha else SourceScrimLightAlpha
        val scrimAlpha = scrimMax * dim

        if (hostSize.width <= 0f || hostSize.height <= 0f) {
            return LaunchFrame(
                rect = Rect.Zero,
                cornerPx = screenCornerPx,
                contentScale = 1f,
                contentAlpha = 1f,
                coverAlpha = 0f,
                cardAlpha = 0f,
                underScale = u,
                underDim = dim,
                scrimAlpha = scrimAlpha,
                hasSource = false
            )
        }

        val full = Rect(Offset.Zero, hostSize)
        val mappedSrc = rawSourceRect?.let { mapUnder(it, full, u) }
        val mappedCorner = sourceCornerPx * u

        val contentAlpha: Float
        val base: Rect
        if (mappedSrc != null) {
            contentAlpha = 1f
            val w = lerp(mappedSrc.width, full.width, sizeProgress).coerceAtLeast(1f)
            val h = lerp(mappedSrc.height, full.height, sizeProgress).coerceAtLeast(1f)
            val cx = lerp(mappedSrc.center.x, full.center.x, moveProgress)
            val cy = lerp(mappedSrc.center.y, full.center.y, moveProgress)
            base = Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        } else {
            contentAlpha = sizeProgress.coerceIn(0f, 1f)
            val c = full.center
            val k = lerp(0.84f, 1f, sizeProgress).coerceAtLeast(1e-3f)
            val half = Offset(hostSize.width * k / 2f, hostSize.height * k / 2f)
            base = Rect(c - half, c + half)
        }

        val rect = gestureRect(base, hostSize, backProgress, backDy, backEdge)
        val coverAlpha = if (mappedSrc != null) {
            fadeOf(sizeProgress, fadeClock, fadeClosing, fadeFromCover, isCard = false)
        } else {
            0f
        }
        val cardAlpha = if (mappedSrc != null) {
            fadeOf(sizeProgress, fadeClock, fadeClosing, fadeFromCard, isCard = true)
        } else {
            0f
        }
        val wCorner = if (mappedSrc != null) {
            val kSrc = (mappedSrc.width / hostSize.width).coerceIn(0.01f, 0.999f)
            val k = (rect.width / hostSize.width).coerceIn(0.001f, 1.5f)
            smoothstep(0f, 0.5f, ((k - kSrc) / (1f - kSrc).coerceAtLeast(1e-3f)).coerceIn(0f, 1f))
        } else {
            1f
        }
        val cornerPx = lerp(mappedCorner, screenCornerPx, wCorner)

        return LaunchFrame(
            rect = rect,
            cornerPx = cornerPx,
            contentScale = (rect.width / hostSize.width).coerceAtLeast(1e-3f),
            contentAlpha = contentAlpha,
            coverAlpha = coverAlpha,
            cardAlpha = cardAlpha,
            underScale = u,
            underDim = dim,
            scrimAlpha = scrimAlpha,
            hasSource = mappedSrc != null
        )
    }
}

private class ZoneNavPageClip {
    private val path = Path()
    private var prevRect: Rect = Rect.Zero
    private var prevCorner: Float = Float.NaN

    fun draw(scope: ContentDrawScope, rect: Rect, cornerPx: Float) {
        if (cornerPx <= 0.5f) {
            if (rect.left <= 0f && rect.top <= 0f &&
                rect.right >= scope.size.width && rect.bottom >= scope.size.height
            ) {
                scope.drawContent()
            } else {
                scope.clipRect(rect.left, rect.top, rect.right, rect.bottom) { scope.drawContent() }
            }
            return
        }
        if (rect != prevRect || cornerPx != prevCorner) {
            prevRect = rect
            prevCorner = cornerPx
            path.rewind()
            path.addRoundRect(RoundRect(rect, CornerRadius(cornerPx)))
        }
        scope.clipPath(path) { scope.drawContent() }
    }
}

@Stable
private class ZoneNavGeometry(val state: MochiZoneLaunchState) {
    var size by mutableStateOf(Size.Zero)
    var screenCornerPx by mutableFloatStateOf(0f)
    var isDark by mutableStateOf(false)

    private val full get() = Rect(Offset.Zero, size)

    fun underScale(e: MochiZoneLaunchEntry): Float =
        MochiAppLaunchMath.openUnderScale(e.progress.value, e.back.value)

    private fun rawSource(e: MochiZoneLaunchEntry): Pair<Rect, ZoneSourceHandle>? {
        val h = state.source(e.sourceKey) ?: return null
        val root = state.underContentCoords?.takeIf { it.isAttached } ?: return null
        val c = h.coords?.takeIf { it.isAttached } ?: return null
        val local = root.localBoundingBoxOf(c, clipBounds = false)
        if (local.width <= 0f || !local.overlaps(full)) return null
        return local to h
    }

    fun frame(e: MochiZoneLaunchEntry): MochiAppLaunchMath.LaunchFrame {
        val src = rawSource(e)
        return MochiAppLaunchMath.computeFrame(
            hostSize = size,
            rawSourceRect = src?.first,
            sourceCornerPx = src?.second?.radius ?: 0f,
            screenCornerPx = screenCornerPx,
            sizeProgress = e.progress.value,
            moveProgress = e.move.value,
            backProgress = e.back.value,
            backDy = e.backDy,
            backEdge = e.backEdge,
            fadeClock = e.fade.value,
            fadeClosing = e.fadeClosing,
            fadeFromCard = e.fadeFromCard,
            fadeFromCover = e.fadeFromCover,
            isDark = isDark
        )
    }

    fun applyLayer(e: MochiZoneLaunchEntry, layer: androidx.compose.ui.graphics.GraphicsLayerScope) {
        if (!e.inTransition || size.width <= 0f) {
            layer.scaleX = 1f
            layer.scaleY = 1f
            layer.translationX = 0f
            layer.translationY = 0f
            layer.alpha = 1f
            return
        }
        val f = frame(e)
        layer.transformOrigin = TransformOrigin(0f, 0f)
        layer.scaleX = f.contentScale
        layer.scaleY = f.contentScale
        layer.translationX = f.rect.left
        layer.translationY = f.rect.top
        layer.alpha = f.contentAlpha
    }

    fun visibleHeight(e: MochiZoneLaunchEntry): Float {
        if (size.width <= 0f) return size.height
        val r = frame(e).rect
        return r.height * size.width / r.width.coerceAtLeast(1e-3f)
    }

    fun turnFade(e: MochiZoneLaunchEntry, closing: Boolean) {
        val p = e.progress.value
        val fc = e.fade.value
        val curClosing = e.fadeClosing
        e.fadeFromCard = MochiAppLaunchMath.fadeOf(p, fc, curClosing, e.fadeFromCard, isCard = true)
        e.fadeFromCover = MochiAppLaunchMath.fadeOf(p, fc, curClosing, e.fadeFromCover, isCard = false)
        e.fadeClosing = closing
    }

    fun drawCoverOverlay(e: MochiZoneLaunchEntry, scope: DrawScope) {
        if (!e.inTransition || size.width <= 0f) return
        val src = rawSource(e) ?: return
        val f = frame(e)
        val coverColor = src.second.color
        if (f.coverAlpha > 0.001f && coverColor.alpha > 0f) {
            scope.drawRect(coverColor.copy(alpha = coverColor.alpha * f.coverAlpha))
        }
    }

    fun drawCardOverlay(e: MochiZoneLaunchEntry, scope: DrawScope) {
        if (!e.inTransition || size.width <= 0f) return
        val src = rawSource(e) ?: return
        val f = frame(e)
        val h = src.second
        val layer = h.layer ?: return
        if (f.hasSource && h.size.width > 0f && f.cardAlpha > 0.001f) {
            val k = scope.size.width / h.size.width
            scope.scale(k, pivot = Offset.Zero) { drawLayer(layer) }
        }
    }
}

/** 只把可见高度报给命中区域，防止关闭中卡片下方多出的部分拦截下层卡片点击 */
private fun Modifier.visibleZoneHitArea(
    e: MochiZoneLaunchEntry,
    geo: ZoneNavGeometry
): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val h = ceil(geo.visibleHeight(e)).toInt().coerceIn(constraints.minHeight, p.height)
    layout(p.width, h) { p.place(0, 0) }
}

private const val FullSwipeSourceSpan = 0.7f
private val FullSwipeCancelVelocity = 150.dp

/**
 * 全屏任意位置右滑返回：手指在详情页任意位置向右滑动，页面实时跟手缩小、背景同步回弹提亮；
 * 松手时未明显向左甩则滑回卡片，否则弹性弹回整屏。
 */
private suspend fun PointerInputScope.fullZoneSwipeBack(
    e: MochiZoneLaunchEntry,
    state: MochiZoneLaunchState,
    scope: CoroutineScope
) {
    val tracker = VelocityTracker()
    var pendingBack = Float.NaN
    val dragSignal = Channel<Unit>(Channel.CONFLATED)
    val cancelSpec = MochiMotions.responseSpring(0.35f, 1f)
    val driverJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        for (ignored in dragSignal) {
            val b = pendingBack
            if (!b.isNaN()) {
                pendingBack = Float.NaN
                e.back.snapTo(b)
            }
        }
    }
    try {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val top = state.entries.lastOrNull { !it.closing }
            if (top !== e || e.closing || e.backActive) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            val w = size.width.toFloat().coerceAtLeast(1f)
            tracker.resetTracking()
            tracker.addPosition(down.uptimeMillis, down.position)
            var dx = 0f
            var dy = 0f
            var claimed = false
            var abortedByClose = false
            var baseBack = 0f
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    if (e.closing || e !in state.entries) {
                        abortedByClose = true
                        break
                    }
                    if (!claimed) {
                        if (ch.isConsumed) return@awaitEachGesture
                        dx += ch.position.x - ch.previousPosition.x
                        dy += ch.position.y - ch.previousPosition.y
                        if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) >= kotlin.math.abs(dx)) {
                            return@awaitEachGesture
                        }
                        if (dx < -slop) return@awaitEachGesture
                        if (dx > slop && dx > kotlin.math.abs(dy) * 1.2f) {
                            ch.consume()
                            claimed = true
                            e.started = true
                            baseBack = e.back.value.coerceIn(0f, 1f)
                            e.backActive = true
                            e.backEdge = BackEventCompat.EDGE_LEFT
                            dx = 0f
                            dy = 0f
                        }
                    } else {
                        tracker.addPointerInputChange(ch)
                        ch.consume()
                        dx += ch.position.x - ch.previousPosition.x
                        dy += ch.position.y - ch.previousPosition.y
                        val x = dx.coerceAtLeast(0f)
                        e.backDy = dy
                        pendingBack = (baseBack + x / (w * FullSwipeSourceSpan)).coerceIn(0f, 1f)
                        dragSignal.trySend(Unit)
                    }
                }
                val finalBack = pendingBack
                pendingBack = Float.NaN
                if (!claimed || abortedByClose || e.closing || e !in state.entries) return@awaitEachGesture
                val v = tracker.calculateVelocity().x
                val isTop = state.entries.lastOrNull { !it.closing } === e
                val commit = isTop && (dx > 0f || baseBack > 0f) && v > -FullSwipeCancelVelocity.toPx()
                e.backActive = false
                if (commit) {
                    if (!finalBack.isNaN()) {
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { e.back.snapTo(finalBack) }
                    }
                    state.close()
                } else {
                    scope.launch {
                        if (!finalBack.isNaN()) e.back.snapTo(finalBack)
                        e.back.animateTo(0f, cancelSpec)
                    }
                }
            } catch (c: CancellationException) {
                pendingBack = Float.NaN
                if (claimed && !e.closing && e in state.entries) {
                    e.backActive = false
                    scope.launch { e.back.animateTo(0f, cancelSpec) }
                }
                throw c
            } finally {
                if (claimed) e.backActive = false
            }
        }
    } finally {
        driverJob.cancel()
        dragSignal.close()
    }
}

private const val ZoneMinFrames = 1
private const val ZoneMaxSettleNanos = 40_000_000L
private const val ZoneMaxStepFrames = 2L

private val zoneSteadyMutexes = WeakHashMap<Animatable<*, *>, MutatorMutex>()

private fun zoneSteadyMutex(animatable: Animatable<*, *>): MutatorMutex = synchronized(zoneSteadyMutexes) {
    zoneSteadyMutexes.getOrPut(animatable) { MutatorMutex() }
}

private suspend fun awaitZoneFrameSettle(framePeriodNanos: Long) {
    if ((currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f) return
    val steady = maxOf(framePeriodNanos * 2, 24_000_000L)
    val start = withFrameNanos { it }
    var last = start
    var frames = 0
    while (true) {
        val t = withFrameNanos { it }
        frames++
        val dt = t - last
        last = t
        if (frames >= ZoneMinFrames && (dt <= steady || t - start >= ZoneMaxSettleNanos)) return
    }
}

private suspend fun Animatable<Float, AnimationVector1D>.animateToZoneSteady(
    target: Float,
    spec: AnimationSpec<Float>,
    initialVelocity: Float,
    framePeriodNanos: Long,
    onVelocity: (Float) -> Unit
) {
    zoneSteadyMutex(this).mutate {
        if (!value.isFinite() || !target.isFinite()) {
            if (target.isFinite()) snapTo(target)
            onVelocity(0f)
            return@mutate
        }
        val safeVelocity = if (initialVelocity.isFinite()) initialVelocity else 0f
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale <= 0f || (value == target && safeVelocity == 0f)) {
            snapTo(target)
            onVelocity(0f)
            return@mutate
        }
        val anim = TargetBasedAnimation(spec, Float.VectorConverter, value, target, safeVelocity)
        val maxStep = framePeriodNanos * ZoneMaxStepFrames
        var play = 0L
        var lastWritten = value
        var last = withFrameNanos { it }
        if (value != lastWritten) throw CancellationException("Animatable mutated externally")
        while (true) {
            val curScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
            if (curScale <= 0f) {
                if (value != lastWritten) throw CancellationException("Animatable mutated externally")
                snapTo(target)
                onVelocity(0f)
                return@mutate
            }
            val t = withFrameNanos { it }
            if (value != lastWritten) throw CancellationException("Animatable mutated externally")
            val step = (t - last).coerceIn(0L, maxStep)
            play += if (curScale == 1f) step else (step / curScale).toLong()
            last = t
            if (anim.isFinishedFromNanos(play)) {
                snapTo(target)
                onVelocity(0f)
                return@mutate
            }
            val next = anim.getValueFromNanos(play)
            if (!next.isFinite()) {
                snapTo(target)
                onVelocity(0f)
                return@mutate
            }
            snapTo(next)
            lastWritten = value
            val vel = anim.getVelocityVectorFromNanos(play).value
            onVelocity(if (vel.isFinite()) vel else 0f)
        }
    }
}

@Composable
private fun rememberZoneFramePeriodNanos(): Long {
    val view = LocalView.current
    return remember(view) {
        @Suppress("DEPRECATION")
        val hz = view.display?.refreshRate ?: 60f
        (1_000_000_000.0 / hz.coerceIn(30f, 240f)).toLong()
    }
}

private val ZoneCloseFadeSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
private val ZoneReopenFadeSpec = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)

/**
 * 真正的 Mochi「打开应用式」容器变形宿主：
 * 同框渲染下层浏览页与展开中的详情页，消除 Navigation 异步动画与帧跳变。
 */
@Composable
fun MochiZoneLaunchHost(
    state: MochiZoneLaunchState,
    modifier: Modifier = Modifier,
    underContent: @Composable () -> Unit,
    detailContent: @Composable (target: MochiZoneLaunchTarget, onBack: () -> Unit) -> Unit
) {
    val density = LocalDensity.current
    val isDark = isFlamingoInDarkMode()
    val screenCornerDp = rememberScreenCornerRadius()
    val screenCornerPx = with(density) { screenCornerDp.toPx() }
    val underClipShape = remember(screenCornerDp) { RoundedCornerShape(screenCornerDp) }
    val bgColor = MaterialTheme.colorScheme.background
    val framePeriod = rememberZoneFramePeriodNanos()
    val scope = rememberCoroutineScope()
    val reduceMotion by rememberUpdatedState(
        LocalView.current.context.let {
            @Suppress("DEPRECATION")
            android.provider.Settings.Global.getFloat(
                it.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) <= 0f
        }
    )

    val geo = remember(state) { ZoneNavGeometry(state) }
    geo.screenCornerPx = screenCornerPx
    geo.isDark = isDark

    val showUnderScrim by remember(state) {
        derivedStateOf { state.entries.lastOrNull()?.inTransition == true }
    }
    val underIsHidden by remember(state) {
        derivedStateOf {
            val top = state.entries.lastOrNull()
            top != null && !top.inTransition
        }
    }

    val openSpec = remember { MochiSprings.smooth<Float>(300, visibilityThreshold = 0.0005f) }
    val closeSpec = remember { MochiSprings.smooth<Float>(300, visibilityThreshold = 0.0005f) }
    val openMoveSpec = remember { MochiSprings.snappy<Float>(300, visibilityThreshold = 0.0005f) }
    val closeMoveSpec = remember { MochiSprings.snappy<Float>(300, visibilityThreshold = 0.0005f) }
    val cancelSpec = remember { MochiMotions.responseSpring(0.35f, 1f) }
    val houseScrim = LocalHouseScrimTransition.current
    val scrimAlphaState = remember(state, houseScrim) {
        derivedStateOf {
            if (houseScrim != null && houseScrim.progress.value <= 0.01f) {
                return@derivedStateOf 1f
            }
            val top = state.entries.lastOrNull() ?: return@derivedStateOf 1f
            if (!top.inTransition) return@derivedStateOf 1f
            MochiAppLaunchMath.bottomScrimVisibility(top.progress.value, top.back.value)
        }
    }

    DisposableEffect(state, scrimAlphaState) {
        ArtistPageAppearance.registerBottomScrimAlpha(state, scrimAlphaState)
        onDispose {
            ArtistPageAppearance.unregisterBottomScrimAlpha(state, scrimAlphaState)
            state.settleForHostDetach()
        }
    }

    CompositionLocalProvider(LocalMochiZoneLaunchState provides state) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onSizeChanged { geo.size = it.toSize() }
                .drawBehind {
                    if (state.isTransitioning) drawRect(Color.Black)
                }
        ) {
            // 下层页：转场时按 1f -> 0.94f 居中缩小，用硬件圆角裁住内部渐变与内容并压暗；详情页静止后跳过绘制
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val top = state.entries.lastOrNull()
                        val u = if (top != null) geo.underScale(top) else 1f
                        scaleX = u
                        scaleY = u
                        transformOrigin = TransformOrigin.Center
                        if (top != null && top.inTransition && u < 0.999f) {
                            shape = underClipShape
                            clip = true
                        } else {
                            clip = false
                        }
                    }
                    .drawWithContent {
                        if (!underIsHidden) drawContent()
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .drawBehind {
                            if (state.isTransitioning) drawRect(bgColor)
                        }
                        .graphicsLayer {
                            compositingStrategy = if (state.isTransitioning) {
                                androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                            } else {
                                androidx.compose.ui.graphics.CompositingStrategy.Auto
                            }
                        }
                        .onPlaced { state.underContentCoords = it }
                ) {
                    underContent()
                }
                if (showUnderScrim) {
                    val sourceScrim = Color.Black.copy(
                        alpha = if (isDark) MochiAppLaunchMath.SourceScrimDarkAlpha else MochiAppLaunchMath.SourceScrimLightAlpha
                    )
                    Spacer(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {}
                            .drawBehind {
                                val top = state.entries.lastOrNull() ?: return@drawBehind
                                val k = MochiAppLaunchMath.navUnderDim(top.progress.value, top.back.value)
                                if (k > 0.001f) drawRect(sourceScrim.copy(alpha = sourceScrim.alpha * k))
                            }
                    )
                }
            }

            // 置于下层页之后、详情页之前：保证下层页不会抢走系统返回，且详情页内子组件可按需覆盖
            PredictiveBackHandler(enabled = state.canPop) { events ->
                val e = state.entries.lastOrNull { !it.closing }
                if (e == null) {
                    events.collect { }
                    return@PredictiveBackHandler
                }
                var startY = Float.NaN
                e.backActive = true
                try {
                    events.collect { ev ->
                        if (startY.isNaN()) startY = ev.touchY
                        e.backEdge = ev.swipeEdge
                        e.backDy = ev.touchY - startY
                        e.back.snapTo(ev.progress)
                    }
                    if (e in state.entries && !e.closing) {
                        if (state.entries.lastOrNull { !it.closing } === e) {
                            state.close()
                        } else {
                            scope.launch { e.back.animateTo(0f, cancelSpec) }
                        }
                    }
                } catch (c: CancellationException) {
                    scope.launch { e.back.animateTo(0f, cancelSpec) }
                    throw c
                } finally {
                    e.backActive = false
                }
            }

            // 上层变形详情页列表
            for (i in 0 until state.entries.size) {
                val e = state.entries[i]
                key(e.id) {
                    val steadyVel = remember { FloatArray(2) }
                    val sourceClip = remember { ZoneNavPageClip() }

                    LaunchedEffect(e, e.closing) {
                        if (e.snapOnResume && !e.closing) {
                            e.snapOnResume = false
                            steadyVel[0] = 0f
                            steadyVel[1] = 0f
                            e.fadeClosing = false
                            e.fade.snapTo(1f)
                            e.back.snapTo(0f)
                            e.move.snapTo(1f)
                            e.progress.snapTo(1f)
                            e.started = true
                            return@LaunchedEffect
                        }
                        val turnV = if (e.turnVelocity != 0f) e.turnVelocity else steadyVel[0]
                        val turnMoveV = if (e.turnMoveVelocity != 0f) e.turnMoveVelocity else steadyVel[1]
                        e.turnVelocity = 0f
                        e.turnMoveVelocity = 0f

                        if (!e.closing) {
                            if (e.progress.value == 0f && !e.started && !reduceMotion) {
                                awaitZoneFrameSettle(framePeriod)
                            }
                            if (e.closing) return@LaunchedEffect
                            e.started = true
                            if (reduceMotion) {
                                steadyVel[0] = 0f
                                steadyVel[1] = 0f
                                e.fadeClosing = false
                                e.fade.snapTo(1f)
                                e.move.snapTo(1f)
                                e.progress.snapTo(1f)
                                return@LaunchedEffect
                            }
                            coroutineScope {
                                if (e.fadeClosing) {
                                    geo.turnFade(e, closing = false)
                                    e.fade.snapTo(0f)
                                    launch { e.fade.animateTo(1f, ZoneReopenFadeSpec) }
                                }
                                if (e.move.value != 1f || turnMoveV != 0f) {
                                    launch {
                                        e.move.animateToZoneSteady(1f, openMoveSpec, turnMoveV, framePeriod) {
                                            steadyVel[1] = it
                                        }
                                    }
                                }
                                if (e.progress.value != 1f || turnV != 0f) {
                                    e.progress.animateToZoneSteady(1f, openSpec, turnV, framePeriod) {
                                        steadyVel[0] = it
                                    }
                                }
                            }
                            return@LaunchedEffect
                        }

                        if (reduceMotion) {
                            steadyVel[0] = 0f
                            steadyVel[1] = 0f
                            e.progress.snapTo(0f)
                            e.move.snapTo(0f)
                            e.back.snapTo(0f)
                            if (!e.closing) return@LaunchedEffect
                            state.remove(e)
                            return@LaunchedEffect
                        }

                        geo.turnFade(e, closing = true)
                        e.fade.snapTo(0f)
                        coroutineScope {
                            launch { e.fade.animateTo(1f, ZoneCloseFadeSpec) }
                            launch { e.back.animateTo(0f, closeSpec) }
                            launch {
                                e.move.animateToZoneSteady(0f, closeMoveSpec, turnMoveV, framePeriod) {
                                    steadyVel[1] = it
                                }
                            }
                            e.progress.animateToZoneSteady(0f, closeSpec, turnV, framePeriod) {
                                steadyVel[0] = it
                            }
                        }
                        if (!e.closing) return@LaunchedEffect
                        state.remove(e)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                if (e.inTransition && size.width > 0f && size.height > 0f) {
                                    val f = geo.frame(e)
                                    sourceClip.draw(this, f.rect, f.cornerPx)
                                } else {
                                    drawContent()
                                }
                            }
                            .graphicsLayer { geo.applyLayer(e, this) }
                    ) {
                        val hit = if (e.closing) Modifier.visibleZoneHitArea(e, geo) else Modifier
                        Box(
                            modifier = hit
                                .fillMaxSize()
                                .clipToBounds()
                                .graphicsLayer {
                                    compositingStrategy = if (e.inTransition) {
                                        androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                                    } else {
                                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                                    }
                                }
                                .pointerInput(e) { fullZoneSwipeBack(e, state, scope) }
                                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        ) {
                            CompositionLocalProvider(LocalMochiZoneEntry provides e) {
                                detailContent(e.target) { state.close() }
                            }
                        }

                        if (e.closing) {
                            Spacer(
                                hit
                                    .fillMaxSize()
                                    .pointerInput(e) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                for (ch in ev.changes) ch.consume()
                                                if (e.closing && ev.changes.any { it.changedToDown() }) {
                                                    state.open(e.target)
                                                }
                                            }
                                        }
                                    }
                            )
                        }

                        if (e.inTransition) {
                            Spacer(
                                Modifier
                                    .fillMaxSize()
                                    .drawBehind { geo.drawCoverOverlay(e, this) }
                            )
                            Spacer(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = geo.frame(e).cardAlpha }
                                    .drawBehind { geo.drawCardOverlay(e, this) }
                            )
                        }
                    }
                }
            }
        }
    }
}

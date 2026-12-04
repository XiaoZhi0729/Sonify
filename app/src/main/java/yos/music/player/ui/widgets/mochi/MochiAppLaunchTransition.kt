package yos.music.player.ui.widgets.mochi

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.Build
import android.view.View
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
import androidx.compose.ui.platform.LocalConfiguration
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
import yos.music.player.data.objects.MvPlayerState
import yos.music.player.data.repositories.KugouMvItem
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

internal fun mvSourceKey(mvHash: String): String = "mv:${mvHash.trim().uppercase()}"

internal enum class MochiLaunchSourceChannel {
    Zone,
    Mv
}

internal interface MochiLaunchSourceOwner {
    var underContentCoords: LayoutCoordinates?
    var underPlacementVersion: Int
    val launchEntries: List<MochiLaunchEntryBase>
    val canPop: Boolean
    val isTransitioning: Boolean

    fun registerSource(h: ZoneSourceHandle)
    fun unregisterSource(h: ZoneSourceHandle)
    fun source(key: String): ZoneSourceHandle?
    fun activeEntryForSource(key: String): MochiLaunchEntryBase?
    fun close(): Boolean
    fun reopenEntry(entry: MochiLaunchEntryBase)
    fun removeEntry(entry: MochiLaunchEntryBase)
}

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
    internal var underPlacementVersion: Int = 0
    private val sources = HashMap<String, ZoneSourceHandle>()

    internal val launchOwner: MochiLaunchSourceOwner = object : MochiLaunchSourceOwner {
        override var underContentCoords: LayoutCoordinates?
            get() = this@MochiZoneLaunchState.underContentCoords
            set(value) {
                this@MochiZoneLaunchState.underContentCoords = value
            }
        override var underPlacementVersion: Int
            get() = this@MochiZoneLaunchState.underPlacementVersion
            set(value) {
                this@MochiZoneLaunchState.underPlacementVersion = value
            }
        override val launchEntries: List<MochiLaunchEntryBase> get() = entries
        override val canPop: Boolean get() = this@MochiZoneLaunchState.canPop
        override val isTransitioning: Boolean get() = this@MochiZoneLaunchState.isTransitioning
        override fun registerSource(h: ZoneSourceHandle) = this@MochiZoneLaunchState.registerSource(h)
        override fun unregisterSource(h: ZoneSourceHandle) = this@MochiZoneLaunchState.unregisterSource(h)
        override fun source(key: String): ZoneSourceHandle? = this@MochiZoneLaunchState.source(key)
        override fun activeEntryForSource(key: String): MochiLaunchEntryBase? =
            this@MochiZoneLaunchState.activeEntryForSource(key)
        override fun close(): Boolean = this@MochiZoneLaunchState.close()
        override fun reopenEntry(entry: MochiLaunchEntryBase) {
            val zoneEntry = entry as? MochiZoneLaunchEntry ?: return
            open(zoneEntry.target)
        }
        override fun removeEntry(entry: MochiLaunchEntryBase) {
            val zoneEntry = entry as? MochiZoneLaunchEntry ?: return
            remove(zoneEntry)
        }
    }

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

/**
 * 音乐视频（MV）全屏播放器的 Mochi「打开应用式」容器变形协调器：
 * 与搜索页下方编辑精选板块 [MochiZoneLaunchState] 共用同一套弹簧、景深、圆角与跟手返回引擎，
 * 并在打开/关闭/切集时与 [MvPlayerState] 保持严格同步。
 */
@Stable
class MochiMvLaunchState {
    internal val entries = mutableStateListOf<MochiMvLaunchEntry>()
    private var nextId = 1
    internal var handledOpenNonce: Int = 0

    val canPop: Boolean get() = entries.any { !it.closing }
    val isTransitioning: Boolean get() = entries.any { it.inTransition }
    val isFullyCovered: Boolean get() = entries.any { !it.closing && !it.inTransition }

    internal var underContentCoords: LayoutCoordinates? by mutableStateOf(null)
    internal var underPlacementVersion: Int = 0
    private val sources = HashMap<String, ZoneSourceHandle>()

    internal val launchOwner: MochiLaunchSourceOwner = object : MochiLaunchSourceOwner {
        override var underContentCoords: LayoutCoordinates?
            get() = this@MochiMvLaunchState.underContentCoords
            set(value) {
                this@MochiMvLaunchState.underContentCoords = value
            }
        override var underPlacementVersion: Int
            get() = this@MochiMvLaunchState.underPlacementVersion
            set(value) {
                this@MochiMvLaunchState.underPlacementVersion = value
            }
        override val launchEntries: List<MochiLaunchEntryBase> get() = entries
        override val canPop: Boolean get() = this@MochiMvLaunchState.canPop
        override val isTransitioning: Boolean get() = this@MochiMvLaunchState.isTransitioning
        override fun registerSource(h: ZoneSourceHandle) = this@MochiMvLaunchState.registerSource(h)
        override fun unregisterSource(h: ZoneSourceHandle) = this@MochiMvLaunchState.unregisterSource(h)
        override fun source(key: String): ZoneSourceHandle? = this@MochiMvLaunchState.source(key)
        override fun activeEntryForSource(key: String): MochiLaunchEntryBase? =
            this@MochiMvLaunchState.activeEntryForSource(key)
        override fun close(): Boolean = this@MochiMvLaunchState.close()
        override fun reopenEntry(entry: MochiLaunchEntryBase) = this@MochiMvLaunchState.reopenEntry(entry)
        override fun removeEntry(entry: MochiLaunchEntryBase) = this@MochiMvLaunchState.removeEntry(entry)
    }

    internal fun registerSource(h: ZoneSourceHandle) {
        sources[h.key] = h
    }

    internal fun unregisterSource(h: ZoneSourceHandle) {
        if (sources[h.key] === h) sources.remove(h.key)
    }

    internal fun source(key: String): ZoneSourceHandle? = sources[key]

    internal fun activeEntryForSource(key: String): MochiMvLaunchEntry? {
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            if (e.sourceKey == key) return e
        }
        return null
    }

    /**
     * 打开音乐视频：同步更新 [MvPlayerState] 队列，并以 Mochi 容器变形从来源卡片展开。
     * 若同一卡片正在缩回，直接原地掉头长回整屏（保留播放与弹簧速度）。
     */
    fun open(item: KugouMvItem, items: List<KugouMvItem> = listOf(item)) {
        MvPlayerState.open(item, items)
        handledOpenNonce = MvPlayerState.openNonce.intValue
        openEntryForItem(item)
    }

    internal fun syncExternalOpen(item: KugouMvItem) {
        openEntryForItem(item)
    }

    private fun openEntryForItem(item: KugouMvItem) {
        val key = mvSourceKey(item.mvHash)
        val leaving = entries.asReversed().takeWhile { it.closing }.firstOrNull { it.sourceKey == key }
        if (leaving != null) {
            leaving.item = item
            leaving.closing = false
            return
        }
        entries.removeAll { it.closing }
        val existingOpen = entries.lastOrNull { !it.closing }
        if (existingOpen != null && existingOpen.sourceKey == key) {
            existingOpen.item = item
            return
        }
        entries.clear()
        entries += MochiMvLaunchEntry(
            id = nextId++,
            initialItem = item,
            sourceKey = key,
            opened = false
        )
    }

    /**
     * 播放器内切换上一首/下一首 MV 时，同步更新当前展开条目的目标与回落来源卡片键。
     */
    internal fun updateActiveItem(item: KugouMvItem) {
        val open = entries.lastOrNull { !it.closing } ?: return
        val newKey = mvSourceKey(item.mvHash)
        if (open.sourceKey != newKey) {
            open.sourceKey = newKey
        }
        if (open.item != item) {
            open.item = item
        }
    }

    fun close(): Boolean {
        val open = entries.lastOrNull { !it.closing } ?: return false
        open.closing = true
        return true
    }

    internal fun reopenEntry(entry: MochiLaunchEntryBase) {
        val mvEntry = entry as? MochiMvLaunchEntry ?: return
        openEntryForItem(mvEntry.item)
    }

    internal fun removeEntry(entry: MochiLaunchEntryBase) {
        val mvEntry = entry as? MochiMvLaunchEntry ?: return
        entries.remove(mvEntry)
        if (entries.isEmpty()) {
            MvPlayerState.close()
        }
    }
}

val LocalMochiZoneLaunchState = staticCompositionLocalOf<MochiZoneLaunchState?> { null }
val LocalMochiMvLaunchState = staticCompositionLocalOf<MochiMvLaunchState?> { null }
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
    var placementVersion: Int = 0
    var layer: GraphicsLayer? by mutableStateOf(null)
    var size: Size = Size.Zero
    var radius: Float = 0f
    var topRadius: Float = 0f
    var bottomRadius: Float = 0f
    var color: Color = Color.Transparent
}

@Stable
internal open class MochiLaunchEntryBase(
    val id: Int,
    initialSourceKey: String,
    opened: Boolean
) {
    var sourceKey by mutableStateOf(initialSourceKey)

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
}

@Stable
internal class MochiZoneLaunchEntry(
    id: Int,
    val target: MochiZoneLaunchTarget,
    sourceKey: String,
    opened: Boolean
) : MochiLaunchEntryBase(id, sourceKey, opened) {
    private val retainedStates = HashMap<Any, Any>()

    @Suppress("UNCHECKED_CAST")
    internal fun <T : Any> getOrPutRetainedState(key: Any, factory: () -> T): T {
        return retainedStates.getOrPut(key, factory) as T
    }
}

@Stable
internal class MochiMvLaunchEntry(
    id: Int,
    initialItem: KugouMvItem,
    sourceKey: String,
    opened: Boolean
) : MochiLaunchEntryBase(id, sourceKey, opened) {
    var item by mutableStateOf(initialItem)
}

/**
 * 标记可作为 Mochi 容器变形来源的专区卡片，并在打开/缩回期间隐藏原位并录制一次硬件离屏层。
 * 建议放在 `mochiPressDeform()` 之前，以采集完整卡片边界并在同一层上保持连续观感。
 */
fun Modifier.mochiZoneSource(
    zoneId: Long,
    cornerRadius: Dp,
    color: Color
): Modifier = this then ZoneSourceElement(
    channel = MochiLaunchSourceChannel.Zone,
    key = zoneSourceKey(zoneId),
    topRadius = cornerRadius,
    bottomRadius = cornerRadius,
    color = color
)

/**
 * 标记可作为 Mochi 容器变形来源的音乐视频卡片，与 [mochiZoneSource] 共用同一套硬件录制与隐藏机制，
 * 并支持分组卡片上下不对称圆角（如首项 20dp/5dp、中项 5dp/5dp、末项 5dp/20dp）。
 */
fun Modifier.mochiMvSource(
    mvHash: String,
    topCornerRadius: Dp,
    bottomCornerRadius: Dp,
    color: Color
): Modifier = this then ZoneSourceElement(
    channel = MochiLaunchSourceChannel.Mv,
    key = mvSourceKey(mvHash),
    topRadius = topCornerRadius,
    bottomRadius = bottomCornerRadius,
    color = color
)

private data class ZoneSourceElement(
    val channel: MochiLaunchSourceChannel,
    val key: String,
    val topRadius: Dp,
    val bottomRadius: Dp,
    val color: Color
) : ModifierNodeElement<ZoneSourceNode>() {
    override fun create(): ZoneSourceNode = ZoneSourceNode(channel, key, topRadius, bottomRadius, color)

    override fun update(node: ZoneSourceNode) {
        node.update(channel, key, topRadius, bottomRadius, color)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = if (channel == MochiLaunchSourceChannel.Mv) "mochiMvSource" else "mochiZoneSource"
        properties["key"] = key
        properties["topCornerRadius"] = topRadius
        properties["bottomCornerRadius"] = bottomRadius
        properties["color"] = color
    }
}

private class ZoneSourceNode(
    private var channel: MochiLaunchSourceChannel,
    key: String,
    private var topRadius: Dp,
    private var bottomRadius: Dp,
    private var color: Color
) : Modifier.Node(),
    CompositionLocalConsumerModifierNode,
    LayoutAwareModifierNode,
    DrawModifierNode {

    private val handle = ZoneSourceHandle(key)
    private var state: MochiLaunchSourceOwner? = null
    private var recorded = false
    private var recordedSize = Size.Unspecified
    private var recordedEntryId = -1
    private var recordedPhase = -1

    @SuppressLint("SuspiciousCompositionLocalModifierRead")
    private fun resolveOwner(): MochiLaunchSourceOwner? = when (channel) {
        MochiLaunchSourceChannel.Zone -> currentValueOf(LocalMochiZoneLaunchState)?.launchOwner
        MochiLaunchSourceChannel.Mv -> currentValueOf(LocalMochiMvLaunchState)?.launchOwner
    }

    @SuppressLint("SuspiciousCompositionLocalModifierRead")
    override fun onAttach() {
        state = resolveOwner()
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

    fun update(
        channel: MochiLaunchSourceChannel,
        key: String,
        topRadius: Dp,
        bottomRadius: Dp,
        color: Color
    ) {
        val channelChanged = this.channel != channel
        val changed = channelChanged ||
            key != handle.key ||
            this.topRadius != topRadius ||
            this.bottomRadius != bottomRadius ||
            this.color != color
        this.topRadius = topRadius
        this.bottomRadius = bottomRadius
        this.color = color
        if (channelChanged) {
            state?.unregisterSource(handle)
            this.channel = channel
            handle.key = key
            if (isAttached) {
                state = resolveOwner()
                state?.registerSource(handle)
            }
        } else if (key != handle.key) {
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
        val density = requireDensity()
        val topPx = with(density) { topRadius.toPx() }
        val bottomPx = with(density) { bottomRadius.toPx() }
        handle.topRadius = topPx
        handle.bottomRadius = bottomPx
        handle.radius = (topPx + bottomPx) * 0.5f
        handle.color = color
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        handle.coords = coordinates
        handle.placementVersion++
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
    const val BackEdgeDown: Int = -2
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
        val hasSource: Boolean,
        val topCornerPx: Float = cornerPx,
        val bottomCornerPx: Float = cornerPx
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
        val c = if (backEdge == BackEdgeDown) {
            val maxDy = hostSize.height * 0.08f
            val dy = (backDy * 0.16f).coerceIn(0f, maxDy)
            base.center + Offset(0f, dy)
        } else {
            val dir = if (backEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
            val maxDy = hostSize.height * 0.04f
            val dy = (backDy * 0.1f).coerceIn(-maxDy, maxDy) * (back * 4f).coerceAtMost(1f)
            base.center + Offset(dir * hostSize.width * 0.03f * back, dy)
        }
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
        targetUnderScale: Float = UnderScale,
        sourceTopCornerPx: Float = sourceCornerPx,
        sourceBottomCornerPx: Float = sourceCornerPx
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
                hasSource = false,
                topCornerPx = screenCornerPx,
                bottomCornerPx = screenCornerPx
            )
        }

        val full = Rect(Offset.Zero, hostSize)
        val mappedSrc = rawSourceRect?.let { mapUnder(it, full, u) }
        val mappedCorner = sourceCornerPx * u
        val mappedTopCorner = sourceTopCornerPx * u
        val mappedBottomCorner = sourceBottomCornerPx * u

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
            smoothstep(0f, 0.5f, sizeProgress.coerceIn(0f, 1f))
        } else {
            1f
        }
        val cornerPx = lerp(mappedCorner, screenCornerPx, wCorner)
        val topCornerPx = lerp(mappedTopCorner, screenCornerPx, wCorner)
        val bottomCornerPx = lerp(mappedBottomCorner, screenCornerPx, wCorner)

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
            hasSource = mappedSrc != null,
            topCornerPx = topCornerPx,
            bottomCornerPx = bottomCornerPx
        )
    }
}

private class ZoneNavPageClip {
    private val path = Path()
    private var prevRect: Rect = Rect.Zero
    private var prevTopCorner: Float = Float.NaN
    private var prevBottomCorner: Float = Float.NaN

    fun draw(scope: ContentDrawScope, rect: Rect, topCornerPx: Float, bottomCornerPx: Float = topCornerPx) {
        if (topCornerPx <= 0.5f && bottomCornerPx <= 0.5f) {
            if (rect.left <= 0f && rect.top <= 0f &&
                rect.right >= scope.size.width && rect.bottom >= scope.size.height
            ) {
                scope.drawContent()
            } else {
                scope.clipRect(rect.left, rect.top, rect.right, rect.bottom) { scope.drawContent() }
            }
            return
        }
        if (rect != prevRect || topCornerPx != prevTopCorner || bottomCornerPx != prevBottomCorner) {
            prevRect = rect
            prevTopCorner = topCornerPx
            prevBottomCorner = bottomCornerPx
            path.rewind()
            val topR = CornerRadius(topCornerPx)
            val bottomR = CornerRadius(bottomCornerPx)
            path.addRoundRect(
                RoundRect(
                    rect = rect,
                    topLeft = topR,
                    topRight = topR,
                    bottomRight = bottomR,
                    bottomLeft = bottomR
                )
            )
        }
        scope.clipPath(path) { scope.drawContent() }
    }
}

@Stable
private class ZoneNavGeometry(val state: MochiLaunchSourceOwner) {
    var size by mutableStateOf(Size.Zero)
    var screenCornerPx by mutableFloatStateOf(0f)
    var isDark by mutableStateOf(false)

    private val full get() = Rect(Offset.Zero, size)

    // 同帧多消费点（clip / applyLayer / coverOverlay / cardAlpha / cardOverlay / visibleHeight）
    // 共享单次 localBoundingBoxOf 与 computeFrame 计算结果，100% 无损消除每帧 5 次重复布局树回溯。
    private var cachedEntryId = -1
    private var cachedSourceKey = ""
    private var cachedSize = Size.Unspecified
    private var cachedScreenCornerPx = Float.NaN
    private var cachedIsDark = false
    private var cachedProgress = Float.NaN
    private var cachedMove = Float.NaN
    private var cachedBack = Float.NaN
    private var cachedBackDy = Float.NaN
    private var cachedBackEdge = Int.MIN_VALUE
    private var cachedFade = Float.NaN
    private var cachedFadeClosing = false
    private var cachedFadeFromCard = Float.NaN
    private var cachedFadeFromCover = Float.NaN
    private var cachedRootCoords: LayoutCoordinates? = null
    private var cachedSrcCoords: LayoutCoordinates? = null
    private var cachedSrcHandle: ZoneSourceHandle? = null
    private var cachedFrame: MochiAppLaunchMath.LaunchFrame? = null

    // localBoundingBoxOf 布局树回溯缓存：仅当宿主/来源卡片 placement 或尺寸变化时重算一次，
    // 消除 120Hz 转场 36 帧逐帧沿 25+ NodeCoordinator 向上乘矩阵的开销。
    private var cachedLocalRectEntryId = -1
    private var cachedLocalRectSourceKey = ""
    private var cachedLocalRectSize = Size.Unspecified
    private var cachedLocalRectRoot: LayoutCoordinates? = null
    private var cachedLocalRectSrc: LayoutCoordinates? = null
    private var cachedLocalRectHandle: ZoneSourceHandle? = null
    private var cachedLocalRectUnderVer = -1
    private var cachedLocalRectSrcVer = -1
    private var cachedLocalRect: Rect? = null

    fun underScale(e: MochiLaunchEntryBase): Float =
        MochiAppLaunchMath.openUnderScale(e.progress.value, e.back.value)

    fun frame(e: MochiLaunchEntryBase): MochiAppLaunchMath.LaunchFrame {
        val h = state.source(e.sourceKey)
        val root = state.underContentCoords?.takeIf { it.isAttached }
        val c = h?.coords?.takeIf { it.isAttached }

        val p = e.progress.value
        val m = e.move.value
        val bk = e.back.value
        val bDy = e.backDy
        val bEdge = e.backEdge
        val fc = e.fade.value
        val fClosing = e.fadeClosing
        val fCard = e.fadeFromCard
        val fCover = e.fadeFromCover
        val curSize = size
        val curCorner = screenCornerPx
        val curDark = isDark
        val underVer = state.underPlacementVersion
        val srcVer = h?.placementVersion ?: -1

        val prev = cachedFrame
        if (prev != null &&
            cachedEntryId == e.id &&
            cachedSourceKey == e.sourceKey &&
            cachedSize == curSize &&
            cachedScreenCornerPx == curCorner &&
            cachedIsDark == curDark &&
            cachedProgress == p &&
            cachedMove == m &&
            cachedBack == bk &&
            cachedBackDy == bDy &&
            cachedBackEdge == bEdge &&
            cachedFade == fc &&
            cachedFadeClosing == fClosing &&
            cachedFadeFromCard == fCard &&
            cachedFadeFromCover == fCover &&
            cachedRootCoords === root &&
            cachedSrcCoords === c &&
            cachedSrcHandle === h &&
            cachedLocalRectUnderVer == underVer &&
            cachedLocalRectSrcVer == srcVer
        ) {
            return prev
        }

        val localRect = if (
            cachedLocalRectEntryId == e.id &&
            cachedLocalRectSourceKey == e.sourceKey &&
            cachedLocalRectSize == curSize &&
            cachedLocalRectRoot === root &&
            cachedLocalRectSrc === c &&
            cachedLocalRectHandle === h &&
            cachedLocalRectUnderVer == underVer &&
            cachedLocalRectSrcVer == srcVer
        ) {
            cachedLocalRect
        } else {
            val computedRect = if (h != null && root != null && c != null) {
                root.localBoundingBoxOf(c, clipBounds = false)
                    .takeIf { it.width > 0f && it.overlaps(full) }
            } else {
                null
            }
            cachedLocalRectEntryId = e.id
            cachedLocalRectSourceKey = e.sourceKey
            cachedLocalRectSize = curSize
            cachedLocalRectRoot = root
            cachedLocalRectSrc = c
            cachedLocalRectHandle = h
            cachedLocalRectUnderVer = underVer
            cachedLocalRectSrcVer = srcVer
            cachedLocalRect = computedRect
            computedRect
        }
        val activeHandle = if (localRect != null) h else null

        val computed = MochiAppLaunchMath.computeFrame(
            hostSize = curSize,
            rawSourceRect = localRect,
            sourceCornerPx = activeHandle?.radius ?: 0f,
            screenCornerPx = curCorner,
            sizeProgress = p,
            moveProgress = m,
            backProgress = bk,
            backDy = bDy,
            backEdge = bEdge,
            fadeClock = fc,
            fadeClosing = fClosing,
            fadeFromCard = fCard,
            fadeFromCover = fCover,
            isDark = curDark,
            sourceTopCornerPx = activeHandle?.topRadius ?: 0f,
            sourceBottomCornerPx = activeHandle?.bottomRadius ?: 0f
        )

        cachedEntryId = e.id
        cachedSourceKey = e.sourceKey
        cachedSize = curSize
        cachedScreenCornerPx = curCorner
        cachedIsDark = curDark
        cachedProgress = p
        cachedMove = m
        cachedBack = bk
        cachedBackDy = bDy
        cachedBackEdge = bEdge
        cachedFade = fc
        cachedFadeClosing = fClosing
        cachedFadeFromCard = fCard
        cachedFadeFromCover = fCover
        cachedRootCoords = root
        cachedSrcCoords = c
        cachedSrcHandle = h
        cachedFrame = computed
        return computed
    }

    fun applyLayer(e: MochiLaunchEntryBase, layer: androidx.compose.ui.graphics.GraphicsLayerScope) {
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

    fun visibleHeight(e: MochiLaunchEntryBase): Float {
        if (size.width <= 0f) return size.height
        val r = frame(e).rect
        return r.height * size.width / r.width.coerceAtLeast(1e-3f)
    }

    fun turnFade(e: MochiLaunchEntryBase, closing: Boolean) {
        val p = e.progress.value
        val fc = e.fade.value
        val curClosing = e.fadeClosing
        e.fadeFromCard = MochiAppLaunchMath.fadeOf(p, fc, curClosing, e.fadeFromCard, isCard = true)
        e.fadeFromCover = MochiAppLaunchMath.fadeOf(p, fc, curClosing, e.fadeFromCover, isCard = false)
        e.fadeClosing = closing
    }

    fun sourceCoverColor(e: MochiLaunchEntryBase): Color =
        state.source(e.sourceKey)?.color ?: Color.Transparent

    fun drawCardOverlay(e: MochiLaunchEntryBase, scope: DrawScope) {
        val h = state.source(e.sourceKey) ?: return
        val layer = h.layer ?: return
        if (h.size.width > 0f && scope.size.width > 0f) {
            val k = scope.size.width / h.size.width
            scope.scale(k, pivot = Offset.Zero) { drawLayer(layer) }
        }
    }
}

/** 只把可见高度报给命中区域，防止关闭中卡片下方多出的部分拦截下层卡片点击 */
private fun Modifier.visibleZoneHitArea(
    e: MochiLaunchEntryBase,
    geo: ZoneNavGeometry
): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val h = ceil(geo.visibleHeight(e)).toInt().coerceIn(constraints.minHeight, p.height)
    layout(p.width, h) { p.place(0, 0) }
}

private const val FullSwipeSourceSpan = 0.7f
private const val FullSwipeVerticalSpan = 0.45f
private val FullSwipeCancelVelocity = 150.dp

/**
 * 全屏任意位置右滑返回（及可选竖屏下滑返回）：手指拖动时页面实时跟手缩小、背景同步回弹提亮；
 * 松手时未明显反向甩回则按同款 Mochi 弹簧滑回来源卡片，否则弹性弹回整屏。
 */
private suspend fun PointerInputScope.fullZoneSwipeBack(
    e: MochiLaunchEntryBase,
    state: MochiLaunchSourceOwner,
    scope: CoroutineScope,
    allowVerticalSwipeDown: Boolean = false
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
            val top = state.launchEntries.lastOrNull { !it.closing }
            if (top !== e || e.closing || e.backActive) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            val w = size.width.toFloat().coerceAtLeast(1f)
            val h = size.height.toFloat().coerceAtLeast(1f)
            tracker.resetTracking()
            tracker.addPosition(down.uptimeMillis, down.position)
            var dx = 0f
            var dy = 0f
            var claimed = false
            var verticalMode = false
            var abortedByClose = false
            var baseBack = 0f
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    if (!claimed && ev.changes.count { it.pressed } >= 2) {
                        return@awaitEachGesture
                    }
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    if (e.closing || e !in state.launchEntries) {
                        abortedByClose = true
                        break
                    }
                    if (!claimed) {
                        if (ch.isConsumed) return@awaitEachGesture
                        dx += ch.position.x - ch.previousPosition.x
                        dy += ch.position.y - ch.previousPosition.y
                        if (allowVerticalSwipeDown && dy > slop && dy > kotlin.math.abs(dx) * 1.2f) {
                            ch.consume()
                            claimed = true
                            verticalMode = true
                            e.started = true
                            baseBack = e.back.value.coerceIn(0f, 1f)
                            e.backActive = true
                            e.backEdge = MochiAppLaunchMath.BackEdgeDown
                            dx = 0f
                            dy = 0f
                        } else if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) >= kotlin.math.abs(dx)) {
                            return@awaitEachGesture
                        } else if (dx < -slop) {
                            return@awaitEachGesture
                        } else if (dx > slop && dx > kotlin.math.abs(dy) * 1.2f) {
                            ch.consume()
                            claimed = true
                            verticalMode = false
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
                        if (verticalMode) {
                            val y = dy.coerceAtLeast(0f)
                            e.backDy = y
                            pendingBack = (baseBack + y / (h * FullSwipeVerticalSpan)).coerceIn(0f, 1f)
                        } else {
                            val x = dx.coerceAtLeast(0f)
                            e.backDy = dy
                            pendingBack = (baseBack + x / (w * FullSwipeSourceSpan)).coerceIn(0f, 1f)
                        }
                        dragSignal.trySend(Unit)
                    }
                }
                val finalBack = pendingBack
                pendingBack = Float.NaN
                if (!claimed || abortedByClose || e.closing || e !in state.launchEntries) return@awaitEachGesture
                val vel = tracker.calculateVelocity()
                val v = if (verticalMode) vel.y else vel.x
                val delta = if (verticalMode) dy else dx
                val isTop = state.launchEntries.lastOrNull { !it.closing } === e
                val commit = isTop && (delta > 0f || baseBack > 0f) && v > -FullSwipeCancelVelocity.toPx()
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
                if (claimed && !e.closing && e in state.launchEntries) {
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

// 单帧推进上限的时间下限（约 60Hz 两帧）：高刷屏上偶发一帧稍慢时不再「冻结」动画时钟，
// 保证较重的页面（如全屏 MV）与专区页按同样的真实时长走完弹簧，而不是被拉慢。
private const val ZoneMinStepCapNanos = 34_000_000L

private val zoneSteadyMutexes = WeakHashMap<Animatable<*, *>, MutatorMutex>()

private fun zoneSteadyMutex(animatable: Animatable<*, *>): MutatorMutex = synchronized(zoneSteadyMutexes) {
    zoneSteadyMutexes.getOrPut(animatable) { MutatorMutex() }
}

private suspend fun awaitZoneFrameSettle(framePeriodNanos: Long): Long {
    if ((currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f) <= 0f) return Long.MIN_VALUE
    val steady = maxOf(framePeriodNanos * 2, 24_000_000L)
    val start = withFrameNanos { it }
    var last = start
    var frames = 0
    while (true) {
        val t = withFrameNanos { it }
        frames++
        val dt = t - last
        last = t
        if (frames >= ZoneMinFrames && (dt <= steady || t - start >= ZoneMaxSettleNanos)) return last
    }
}

/**
 * 单 VSync 时钟同步驱动 size([progress]) 与位移([move]) 两条弹簧：
 * - 直接承接 [awaitZoneFrameSettle] 的落稳帧戳 [initialFrameNanos]，消除起跳前多余空等的一帧；
 * - 同帧同 `play` 推进，零相位差，同时将每帧协程唤醒与状态提交开销减半。
 */
private suspend fun animatePairZoneSteady(
    progress: Animatable<Float, AnimationVector1D>,
    move: Animatable<Float, AnimationVector1D>,
    target: Float,
    progressSpec: AnimationSpec<Float>,
    moveSpec: AnimationSpec<Float>,
    initialProgressVelocity: Float,
    initialMoveVelocity: Float,
    framePeriodNanos: Long,
    initialFrameNanos: Long = Long.MIN_VALUE,
    onProgressVelocity: (Float) -> Unit,
    onMoveVelocity: (Float) -> Unit
) {
    zoneSteadyMutex(progress).mutate {
        zoneSteadyMutex(move).mutate {
            val safeTarget = if (target.isFinite()) target else return@mutate
            val safePV = if (initialProgressVelocity.isFinite()) initialProgressVelocity else 0f
            val safeMV = if (initialMoveVelocity.isFinite()) initialMoveVelocity else 0f
            val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f

            var pDone = !progress.value.isFinite() || (progress.value == safeTarget && safePV == 0f)
            var mDone = !move.value.isFinite() || (move.value == safeTarget && safeMV == 0f)
            if (scale <= 0f || (pDone && mDone)) {
                progress.snapTo(safeTarget)
                move.snapTo(safeTarget)
                onProgressVelocity(0f)
                onMoveVelocity(0f)
                return@mutate
            }
            if (pDone) {
                progress.snapTo(safeTarget)
                onProgressVelocity(0f)
            }
            if (mDone) {
                move.snapTo(safeTarget)
                onMoveVelocity(0f)
            }

            val pAnim = if (!pDone) {
                TargetBasedAnimation(progressSpec, Float.VectorConverter, progress.value, safeTarget, safePV)
            } else {
                null
            }
            val mAnim = if (!mDone) {
                TargetBasedAnimation(moveSpec, Float.VectorConverter, move.value, safeTarget, safeMV)
            } else {
                null
            }

            val maxStep = maxOf(framePeriodNanos * ZoneMaxStepFrames, ZoneMinStepCapNanos)
            var play = 0L
            var lastWrittenP = progress.value
            var lastWrittenM = move.value
            var last = if (initialFrameNanos != Long.MIN_VALUE) initialFrameNanos else withFrameNanos { it }
            if (progress.value != lastWrittenP || move.value != lastWrittenM) {
                throw CancellationException("Animatable mutated externally")
            }

            while (!pDone || !mDone) {
                val curScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
                if (curScale <= 0f) {
                    if (progress.value != lastWrittenP || move.value != lastWrittenM) {
                        throw CancellationException("Animatable mutated externally")
                    }
                    if (!pDone) {
                        progress.snapTo(safeTarget)
                        onProgressVelocity(0f)
                    }
                    if (!mDone) {
                        move.snapTo(safeTarget)
                        onMoveVelocity(0f)
                    }
                    return@mutate
                }
                val t = withFrameNanos { it }
                if (progress.value != lastWrittenP || move.value != lastWrittenM) {
                    throw CancellationException("Animatable mutated externally")
                }
                val step = (t - last).coerceIn(0L, maxStep)
                play += if (curScale == 1f) step else (step / curScale).toLong()
                last = t

                if (!pDone && pAnim != null) {
                    if (pAnim.isFinishedFromNanos(play)) {
                        progress.snapTo(safeTarget)
                        lastWrittenP = progress.value
                        onProgressVelocity(0f)
                        pDone = true
                    } else {
                        val nextP = pAnim.getValueFromNanos(play)
                        if (!nextP.isFinite()) {
                            progress.snapTo(safeTarget)
                            lastWrittenP = progress.value
                            onProgressVelocity(0f)
                            pDone = true
                        } else {
                            progress.snapTo(nextP)
                            lastWrittenP = progress.value
                            val velP = pAnim.getVelocityVectorFromNanos(play).value
                            onProgressVelocity(if (velP.isFinite()) velP else 0f)
                        }
                    }
                }

                if (!mDone && mAnim != null) {
                    if (mAnim.isFinishedFromNanos(play)) {
                        move.snapTo(safeTarget)
                        lastWrittenM = move.value
                        onMoveVelocity(0f)
                        mDone = true
                    } else {
                        val nextM = mAnim.getValueFromNanos(play)
                        if (!nextM.isFinite()) {
                            move.snapTo(safeTarget)
                            lastWrittenM = move.value
                            onMoveVelocity(0f)
                            mDone = true
                        } else {
                            move.snapTo(nextM)
                            lastWrittenM = move.value
                            val velM = mAnim.getVelocityVectorFromNanos(play).value
                            onMoveVelocity(if (velM.isFinite()) velM else 0f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberZoneFramePeriodNanos(): Long {
    val view = LocalView.current
    return remember(view) {
        val display = view.display
        val peakHz = display?.supportedModes?.maxOfOrNull { it.refreshRate }
            ?: @Suppress("DEPRECATION") (display?.refreshRate ?: 60f)
        (1_000_000_000.0 / peakHz.coerceIn(30f, 240f)).toLong()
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

    // 专区展开期间向所在 house 的返回派发器声明「需要跟手预测性返回进度」，
    // 让 AppTabsShell 的 bridge 逐帧转发系统预测性返回，而不是只在松手后转发一次。
    val houseBackOwner = androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner.current
        as? yos.music.player.ui.navigation.HouseBackDispatcherOwner
    if (houseBackOwner != null && state.canPop) {
        DisposableEffect(houseBackOwner) {
            houseBackOwner.predictiveClaims += 1
            onDispose { houseBackOwner.predictiveClaims -= 1 }
        }
    }

    CompositionLocalProvider(LocalMochiZoneLaunchState provides state) {
        MochiAppLaunchHostCore(
            owner = state.launchOwner,
            modifier = modifier,
            underOffscreen = true,
            detailOffscreen = true,
            allowVerticalSwipeDown = false,
            underContent = underContent,
            detailContent = { entry, onBack ->
                val zoneEntry = entry as MochiZoneLaunchEntry
                CompositionLocalProvider(LocalMochiZoneEntry provides zoneEntry) {
                    detailContent(zoneEntry.target, onBack)
                }
            }
        )
    }
}

/**
 * 音乐视频（MV）全屏播放器的 Mochi「打开应用式」容器变形宿主：
 * 挂载于 MainActivity 顶层，将搜索页及底栏/迷你条作为统一景深背景缩放到 0.94f 并裁切物理圆角，
 * 同时让全屏 MV 影院从点击的音乐视频卡片按同款 Mochi 弹簧展开与缩回。
 */
@Composable
private fun MvExternalStateBridge(state: MochiMvLaunchState) {
    val activeMvItem = MvPlayerState.activeItem
    val mvOpenNonce = MvPlayerState.openNonce.intValue

    LaunchedEffect(mvOpenNonce) {
        if (mvOpenNonce != state.handledOpenNonce) {
            state.handledOpenNonce = mvOpenNonce
            val current = MvPlayerState.activeItem
            if (current != null) {
                state.syncExternalOpen(current)
            }
        }
    }

    LaunchedEffect(activeMvItem) {
        if (activeMvItem != null) {
            state.updateActiveItem(activeMvItem)
        } else if (state.canPop) {
            state.close()
        }
    }
}

@Composable
fun MochiMvLaunchHost(
    state: MochiMvLaunchState,
    modifier: Modifier = Modifier,
    underContent: @Composable () -> Unit,
    detailContent: @Composable (
        item: KugouMvItem,
        isClosing: Boolean,
        isBackActive: Boolean,
        isSettled: Boolean,
        onRequestClose: () -> Unit
    ) -> Unit
) {
    MvExternalStateBridge(state)

    CompositionLocalProvider(LocalMochiMvLaunchState provides state) {
        MochiAppLaunchHostCore(
            owner = state.launchOwner,
            modifier = modifier,
            // 与 MochiZoneLaunchHost 保持一致：转场期把静止的下层整屏（含玻璃底栏与迷你条）
            // 一次性缓存进内层离屏纹理，外层 RenderNode 逐帧只做 0.94f 缩放与物理圆角裁切，
            // 彻底免去每帧重跑模糊/折射着色器与搜索列表绘制。
            underOffscreen = true,
            // MV 剧场使用 TextureView 硬件纹理层，Auto 模式避免预测性返回播视频时每帧额外拷贝离屏缓冲。
            detailOffscreen = false,
            allowVerticalSwipeDown = false,
            enableInAppSwipeBack = false,
            underContent = underContent,
            detailContent = { entry, onBack ->
                val mvEntry = entry as MochiMvLaunchEntry
                val settled by remember(mvEntry) {
                    derivedStateOf { !mvEntry.inTransition && !mvEntry.closing }
                }
                detailContent(mvEntry.item, mvEntry.closing, mvEntry.backActive, settled, onBack)
            }
        )
    }
}

@Composable
private fun MochiAppLaunchHostCore(
    owner: MochiLaunchSourceOwner,
    modifier: Modifier = Modifier,
    underOffscreen: Boolean,
    detailOffscreen: Boolean,
    allowVerticalSwipeDown: Boolean,
    enableInAppSwipeBack: Boolean = true,
    underContent: @Composable () -> Unit,
    detailContent: @Composable (entry: MochiLaunchEntryBase, onBack: () -> Unit) -> Unit
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val isDark = isFlamingoInDarkMode()
    val screenCornerDp = rememberScreenCornerRadius()
    val screenCornerPx = with(density) { screenCornerDp.toPx() }
    val underClipShape = remember(screenCornerDp) { RoundedCornerShape(screenCornerDp) }
    val bgColor = MaterialTheme.colorScheme.background
    val framePeriod = rememberZoneFramePeriodNanos()
    val scope = rememberCoroutineScope()
    val reduceMotion by rememberUpdatedState(
        view.context.let {
            @Suppress("DEPRECATION")
            android.provider.Settings.Global.getFloat(
                it.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) <= 0f
        }
    )

    val geo = remember(owner) { ZoneNavGeometry(owner) }
    geo.screenCornerPx = screenCornerPx
    geo.isDark = isDark

    val showUnderScrim by remember(owner) {
        derivedStateOf { owner.launchEntries.lastOrNull()?.inTransition == true }
    }
    val underIsHidden by remember(owner) {
        derivedStateOf {
            val top = owner.launchEntries.lastOrNull()
            top != null && !top.inTransition
        }
    }

    // Android 15+ LTPO 刷新率投票：转场期间显式请求高刷（120Hz），
    // 防止刚播完 24/30/60fps 视频触发关闭缩回时 LTPO 屏幕仍锁在低刷。
    if (Build.VERSION.SDK_INT >= 35) {
        DisposableEffect(view, showUnderScrim) {
            runCatching {
                view.requestedFrameRate = if (showUnderScrim) {
                    View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                } else {
                    View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
                }
            }
            onDispose {
                if (showUnderScrim) {
                    runCatching {
                        view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
                    }
                }
            }
        }
    }

    val openSpec = remember { MochiSprings.smooth<Float>(300, visibilityThreshold = 0.0005f) }
    val closeSpec = remember { MochiSprings.smooth<Float>(300, visibilityThreshold = 0.0005f) }
    val openMoveSpec = remember { MochiSprings.snappy<Float>(300, visibilityThreshold = 0.0005f) }
    val closeMoveSpec = remember { MochiSprings.snappy<Float>(300, visibilityThreshold = 0.0005f) }
    val cancelSpec = remember { MochiMotions.responseSpring(0.35f, 1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { geo.size = it.toSize() }
            .drawBehind {
                if (owner.isTransitioning) drawRect(Color.Black)
            }
    ) {
        // 下层页：转场时按 1f -> 0.94f 居中缩小，用硬件圆角裁住内部渐变与内容并压暗；详情页静止后跳过绘制
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val top = owner.launchEntries.lastOrNull()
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
                        if (owner.isTransitioning) drawRect(bgColor)
                    }
                    .graphicsLayer {
                        compositingStrategy = if (underOffscreen && owner.isTransitioning) {
                            androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    }
                    .onPlaced {
                        owner.underContentCoords = it
                        owner.underPlacementVersion++
                    }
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
                        .graphicsLayer {
                            val top = owner.launchEntries.lastOrNull()
                            alpha = if (top != null) {
                                MochiAppLaunchMath.navUnderDim(top.progress.value, top.back.value)
                            } else {
                                0f
                            }
                        }
                        .drawBehind { drawRect(sourceScrim) }
                )
            }
        }

        // 置于下层页之后、详情页之前：保证下层页不会抢走系统返回，且详情页内子组件可按需覆盖
        PredictiveBackHandler(enabled = owner.canPop) { events ->
            val e = owner.launchEntries.lastOrNull { !it.closing }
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
                if (e in owner.launchEntries && !e.closing) {
                    if (owner.launchEntries.lastOrNull { !it.closing } === e) {
                        owner.close()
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

        // 上层变形详情页列表：隔离进独立子 Composable，条目增删绝不重入下层 underContent 作用域
        MochiLaunchOverlayEntries(
            owner = owner,
            geo = geo,
            detailOffscreen = detailOffscreen,
            allowVerticalSwipeDown = allowVerticalSwipeDown,
            enableInAppSwipeBack = enableInAppSwipeBack,
            framePeriod = framePeriod,
            scope = scope,
            reduceMotion = { reduceMotion },
            openSpec = openSpec,
            closeSpec = closeSpec,
            openMoveSpec = openMoveSpec,
            closeMoveSpec = closeMoveSpec,
            detailContent = detailContent
        )
    }
}

@Composable
private fun MochiLaunchOverlayEntries(
    owner: MochiLaunchSourceOwner,
    geo: ZoneNavGeometry,
    detailOffscreen: Boolean,
    allowVerticalSwipeDown: Boolean,
    enableInAppSwipeBack: Boolean,
    framePeriod: Long,
    scope: CoroutineScope,
    reduceMotion: () -> Boolean,
    openSpec: AnimationSpec<Float>,
    closeSpec: AnimationSpec<Float>,
    openMoveSpec: AnimationSpec<Float>,
    closeMoveSpec: AnimationSpec<Float>,
    detailContent: @Composable (entry: MochiLaunchEntryBase, onBack: () -> Unit) -> Unit
) {
    for (i in 0 until owner.launchEntries.size) {
        val e = owner.launchEntries[i]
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
                    var settledNanos = Long.MIN_VALUE
                    if (e.progress.value == 0f && !e.started && !reduceMotion()) {
                        settledNanos = awaitZoneFrameSettle(framePeriod)
                    }
                    if (e.closing) return@LaunchedEffect
                    e.started = true
                    if (reduceMotion()) {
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
                        if (e.progress.value != 1f || turnV != 0f || e.move.value != 1f || turnMoveV != 0f) {
                            animatePairZoneSteady(
                                progress = e.progress,
                                move = e.move,
                                target = 1f,
                                progressSpec = openSpec,
                                moveSpec = openMoveSpec,
                                initialProgressVelocity = turnV,
                                initialMoveVelocity = turnMoveV,
                                framePeriodNanos = framePeriod,
                                initialFrameNanos = settledNanos,
                                onProgressVelocity = { steadyVel[0] = it },
                                onMoveVelocity = { steadyVel[1] = it }
                            )
                        }
                    }
                    return@LaunchedEffect
                }

                if (reduceMotion()) {
                    steadyVel[0] = 0f
                    steadyVel[1] = 0f
                    e.progress.snapTo(0f)
                    e.move.snapTo(0f)
                    e.back.snapTo(0f)
                    if (!e.closing) return@LaunchedEffect
                    owner.removeEntry(e)
                    return@LaunchedEffect
                }

                geo.turnFade(e, closing = true)
                e.fade.snapTo(0f)
                coroutineScope {
                    launch { e.fade.animateTo(1f, ZoneCloseFadeSpec) }
                    launch { e.back.animateTo(0f, closeSpec) }
                    animatePairZoneSteady(
                        progress = e.progress,
                        move = e.move,
                        target = 0f,
                        progressSpec = closeSpec,
                        moveSpec = closeMoveSpec,
                        initialProgressVelocity = turnV,
                        initialMoveVelocity = turnMoveV,
                        framePeriodNanos = framePeriod,
                        onProgressVelocity = { steadyVel[0] = it },
                        onMoveVelocity = { steadyVel[1] = it }
                    )
                }
                if (!e.closing) return@LaunchedEffect
                owner.removeEntry(e)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (e.inTransition && size.width > 0f && size.height > 0f) {
                            val f = geo.frame(e)
                            sourceClip.draw(this, f.rect, f.topCornerPx, f.bottomCornerPx)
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
                            compositingStrategy = if (detailOffscreen && e.inTransition) {
                                androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                            } else {
                                androidx.compose.ui.graphics.CompositingStrategy.Auto
                            }
                        }
                        .then(
                            if (enableInAppSwipeBack) {
                                Modifier.pointerInput(e, allowVerticalSwipeDown) {
                                    fullZoneSwipeBack(e, owner, scope, allowVerticalSwipeDown)
                                }
                            } else {
                                Modifier
                            }
                        )
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                ) {
                    detailContent(e) { owner.close() }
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
                                            owner.reopenEntry(e)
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
                            .graphicsLayer { alpha = geo.frame(e).coverAlpha }
                            .drawBehind {
                                val coverColor = geo.sourceCoverColor(e)
                                if (coverColor.alpha > 0f) drawRect(coverColor)
                            }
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

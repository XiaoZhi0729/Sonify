package yos.music.player.ui.widgets.basic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import io.github.neoruaa.glasmio.glass.ViewportBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import yos.music.player.ui.navigation.LocalHouseActive
import yos.music.player.ui.navigation.cirro.LocalPageTransitionState
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 标记当前页面位于 `SharedNavHost`（覆写于 `AppTabsShell` 之上的根导航栈，例如画廊/弹窗页），
 * 以便 [SonifyActiveContentBackdropHost] 优先选中根栈顶页而非底层隐藏的 Tab 页。
 */
val LocalInRootSharedNav = compositionLocalOf { false }

/**
 * 页面级“纯净滚动内容层”注册宿主（不含 `TitleBar` / `TitleBarProgressiveBlur` / 顶栏圆钮）。
 *
 * 根因：如果底栏、迷你播放器与平板顶栏采样外层 `navBackdrop`（内含 `BaseTitleList` + `TitleBar`），
 * HWUI `prepareTree` 会按笛卡尔积遍历 `TitleBar(3x)` × `底部消费端(5x)` = `15x~20x LazyColumn`，
 * 导致 `prepareTree` 飙至 10~12ms、帧率跌至 48fps。
 *
 * 稳态期（无路由切换、无 Tab 交叉淡化、无播放器展开）由当前可见页将不含 `TitleBar` 的
 * `titleBackdrop` 注册于此，底部/顶部/侧栏延展消费端直接经 0.5× / 0.25× 共享栅格层采样；
 * 一旦 `expectedEntryId` 变化或任意 `CirroNavHost` / Tab 转场启动，首帧即无缝切回实时 `navBackdrop`，
 * 杜绝切换设置页或子页时的旧页闪烁与采样滞后。
 */
@Stable
class SonifyActiveContentBackdropHost {
    internal class Entry(
        val backdrop: LayerBackdrop,
        val entryId: String?,
        var inRootNav: Boolean,
        var houseActive: Boolean,
        var resumed: Boolean,
        var pageTransitioning: Boolean,
        val canSample: () -> Boolean,
    )

    private val entries = ArrayList<Entry>(8)
    private var version by mutableIntStateOf(0)

    internal fun attach(entry: Entry) {
        entries.add(entry)
        version++
    }

    internal fun detach(entry: Entry) {
        if (entries.remove(entry)) {
            version++
        }
    }

    internal fun update(
        entry: Entry,
        inRootNav: Boolean,
        houseActive: Boolean,
        resumed: Boolean,
        pageTransitioning: Boolean,
    ) {
        if (entry.inRootNav != inRootNav ||
            entry.houseActive != houseActive ||
            entry.resumed != resumed ||
            entry.pageTransitioning != pageTransitioning
        ) {
            entry.inRootNav = inRootNav
            entry.houseActive = houseActive
            entry.resumed = resumed
            entry.pageTransitioning = pageTransitioning
            version++
        }
    }

    /**
     * 解析当前稳态可见页的纯净内容 `LayerBackdrop`。
     * 严格校验 [expectedEntryId]（与当前导航栈顶 `NavBackStackEntry.id` 一致）、
     * `resumed == true` 且 `!pageTransitioning`：
     * 这样在点击「设置」或任意二级页的第 0 帧，旧页因 `entryId` 不匹配立刻被拒绝，
     * 立即切回实时 `navBackdrop` 逐帧折射滑入动画，直到新页真正落位才接管。
     */
    fun resolve(inRootRoute: Boolean, expectedEntryId: String?): LayerBackdrop? {
        @Suppress("UNUSED_EXPRESSION")
        version
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            if (!e.resumed || e.pageTransitioning) continue
            if (inRootRoute) {
                if (!e.inRootNav) continue
            } else {
                if (e.inRootNav || !e.houseActive) continue
            }
            if (expectedEntryId != null && e.entryId != null && e.entryId != expectedEntryId) {
                continue
            }
            if (e.canSample()) return e.backdrop
        }
        return null
    }
}

val LocalSonifyActiveContentBackdropHost =
    staticCompositionLocalOf<SonifyActiveContentBackdropHost?> { null }

/** 同一导航条目内有多层内容时，仅允许当前可见层供底栏采样。 */
internal val LocalSonifyActiveContentBackdropVisibility = staticCompositionLocalOf { { true } }

/**
 * 将当前页面的纯净内容 `LayerBackdrop` 注册到 [LocalSonifyActiveContentBackdropHost]。
 * 返回 `true` 表示当前宿主已接管该页面（调用方应保持 `maxCaptureHeight = Dp.Unspecified`
 * 与 `captureEnabled = true`，让 `LayerBackdropNode` 走单层 `reuseContent = true` 快路径并覆盖底部区域）。
 */
@Composable
fun rememberRegisteredActiveContentBackdrop(
    backdrop: LayerBackdrop,
    canSample: () -> Boolean = LocalSonifyActiveContentBackdropVisibility.current,
): Boolean {
    val host = LocalSonifyActiveContentBackdropHost.current ?: return false
    val inRootNav = LocalInRootSharedNav.current
    val houseActive = LocalHouseActive.current.value
    val lifecycleOwner = LocalLifecycleOwner.current
    val entryId = (lifecycleOwner as? NavBackStackEntry)?.id
    val pageTransitioning = LocalPageTransitionState.current?.isTransitioning?.value == true
    val currentCanSample by rememberUpdatedState(canSample)
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val entry = remember(backdrop, entryId) {
        SonifyActiveContentBackdropHost.Entry(
            backdrop = backdrop,
            entryId = entryId,
            inRootNav = inRootNav,
            houseActive = houseActive,
            resumed = resumed,
            pageTransitioning = pageTransitioning,
            canSample = { currentCanSample() },
        )
    }
    DisposableEffect(host, entry) {
        host.attach(entry)
        onDispose {
            host.detach(entry)
        }
    }
    SideEffect {
        host.update(
            entry = entry,
            inRootNav = inRootNav,
            houseActive = houseActive,
            resumed = resumed,
            pageTransitioning = pageTransitioning,
        )
    }
    return true
}

private val SonifyBottomCaptureHeight = 240.dp

/**
 * 动态源 0.5× 共享栅格 Backdrop（1:1 对齐 Glasmio `SharedGlassBackdrop` 几何与底部 240dp 切片策略）：
 * - 稳态期从纯净页面内容层切片采样（不含 `TitleBar`）；
 * - 转场/切换期回退至实时 [fallback]（`navBackdrop`），并通过 [fallbackRecordEpoch] 确保
 *   绝不绘制 `navBackdrop` 在旁路期间残留的过期旧帧（零旧页闪烁）。
 */
@Stable
class SonifyDynamicSharedBackdrop(
    private val fallback: LayerBackdrop,
    private val fullRaster: GraphicsLayer,
    private val bottomRaster: GraphicsLayer,
    private val fallbackRecordEpoch: () -> Int = { 0 },
    private val renderScale: Float = 0.5f,
    private val bottomCaptureHeight: Dp = SonifyBottomCaptureHeight,
) : ViewportBackdrop {

    private var activeClean: LayerBackdrop? = null
    private var previousClean: LayerBackdrop? = null
    private var minFallbackEpoch: Int = 0
    private val observers = LinkedHashSet<() -> Unit>()
    private var observerSnapshot = emptyList<() -> Unit>()
    private var fallbackUnsubscribe: (() -> Unit)? = null
    private var cleanUnsubscribe: (() -> Unit)? = null

    private val sourceToConsumer = Matrix()

    private var fullRecordedSource: LayerBackdrop? = null
    private var fullRecordedBufferSize = IntSize.Zero

    private var bottomRecordedSource: LayerBackdrop? = null
    private var bottomRecordedCaptureTop = 0
    private var bottomRecordedBufferSize = IntSize.Zero

    override val isCoordinatesDependent: Boolean get() = true

    fun setActiveCleanSource(source: LayerBackdrop?) {
        if (activeClean === source) return
        val prev = activeClean
        if (source == null && prev != null) {
            // 刚从纯净层切回 navBackdrop：要求 navBackdrop 至少完成一次新帧录制，
            // 绝不把旁路期间残留的上个页面快照画到屏幕上。
            previousClean = prev
            minFallbackEpoch = fallbackRecordEpoch() + 1
        } else if (source != null) {
            previousClean = null
            minFallbackEpoch = 0
        }
        cleanUnsubscribe?.invoke()
        cleanUnsubscribe = null
        activeClean = source
        if (observers.isNotEmpty() && source != null && source !== fallback) {
            cleanUnsubscribe = source.observeSourceChanges(::notifyObservers)
        }
        notifyObservers()
    }

    override fun observeSourceChanges(observer: () -> Unit): () -> Unit {
        if (observers.add(observer)) {
            observerSnapshot = observers.toList()
            if (fallbackUnsubscribe == null) {
                fallbackUnsubscribe = fallback.observeSourceChanges(::notifyObservers)
            }
            val clean = activeClean
            if (cleanUnsubscribe == null && clean != null && clean !== fallback) {
                cleanUnsubscribe = clean.observeSourceChanges(::notifyObservers)
            }
        }
        return {
            if (observers.remove(observer)) {
                observerSnapshot = observers.toList()
                if (observers.isEmpty()) {
                    fallbackUnsubscribe?.invoke()
                    fallbackUnsubscribe = null
                    cleanUnsubscribe?.invoke()
                    cleanUnsubscribe = null
                }
            }
        }
    }

    private fun notifyObservers() {
        observerSnapshot.forEach { it() }
    }

    private fun trySnapshot(
        candidate: LayerBackdrop?,
        consumer: LayoutCoordinates,
    ): Pair<LayerBackdrop, IntSize>? {
        if (candidate == null) return null
        val size = candidate.snapshotTransformIn(consumer, sourceToConsumer.values) ?: return null
        if (size.width <= 0 || size.height <= 0 ||
            candidate.graphicsLayer.size.width <= 0 || candidate.graphicsLayer.size.height <= 0
        ) {
            return null
        }
        return candidate to size
    }

    private fun resolveSourceAndTransform(
        consumer: LayoutCoordinates,
    ): Pair<LayerBackdrop, IntSize>? {
        val clean = activeClean
        if (clean != null) {
            trySnapshot(clean, consumer)?.let { return it }
        }
        // 若刚切回 navBackdrop 但本帧 navBackdrop 尚未完成新录制，暂保留上一有效纯净层避免闪旧帧。
        if (minFallbackEpoch > 0 && fallbackRecordEpoch() < minFallbackEpoch) {
            trySnapshot(previousClean, consumer)?.let { return it }
        } else if (minFallbackEpoch > 0) {
            previousClean = null
            minFallbackEpoch = 0
        }
        return trySnapshot(fallback, consumer)
    }

    private fun useBottomBand(
        density: Density,
        sourceSize: IntSize,
        viewportTop: Float,
    ): Boolean {
        val m = sourceToConsumer.values
        if (abs(m[Matrix.ScaleY] - 1f) > 0.01f || abs(m[Matrix.SkewY]) > 0.01f) return false
        val consumerTopInSource = -m[Matrix.TranslateY] + viewportTop
        val bandTop = sourceSize.height - with(density) { bottomCaptureHeight.toPx() }
        return consumerTopInSource - with(density) { 32.dp.toPx() } >= bandTop
    }

    private fun DrawScope.drawResolved(
        density: Density,
        consumer: LayoutCoordinates,
        viewportTop: Float,
    ) {
        val resolved = resolveSourceAndTransform(consumer) ?: return
        val source = resolved.first
        val sourceSize = resolved.second
        val isBottom = useBottomBand(density, sourceSize, viewportTop)
        val captureTop = if (isBottom) {
            (sourceSize.height - with(density) { bottomCaptureHeight.roundToPx() }).coerceAtLeast(0)
        } else {
            0
        }
        val rawBufW = ceil(sourceSize.width * renderScale).toInt().coerceAtLeast(1)
        val rawBufH = ceil((sourceSize.height - captureTop) * renderScale).toInt().coerceAtLeast(1)
        // 平板侧栏形变跟手缩放期，内容宽从 2800↔1925 逐帧变化：复用已有更大宽度的 Offscreen FBO，
        // 避免每帧重新分配 GPU 纹理（仅在切源或宽度超过当前缓冲时扩建）。
        val prevBuf = if (isBottom) bottomRecordedBufferSize else fullRecordedBufferSize
        val prevSrc = if (isBottom) bottomRecordedSource else fullRecordedSource
        val bufferSize = if (prevSrc === source && prevBuf.height == rawBufH && prevBuf.width >= rawBufW) {
            prevBuf
        } else {
            IntSize(rawBufW, rawBufH)
        }
        val cached = if (isBottom) bottomRaster else fullRaster
        // 横竖屏切换时底部条带可能复用同尺寸缓冲，但录制时的纵向偏移需要更新。
        val needsRecord = if (isBottom) {
            cached.size != bufferSize ||
                bottomRecordedBufferSize != bufferSize ||
                bottomRecordedSource !== source ||
                bottomRecordedCaptureTop != captureTop
        } else {
            cached.size != bufferSize ||
                fullRecordedBufferSize != bufferSize ||
                fullRecordedSource !== source
        }
        if (needsRecord) {
            cached.clip = true
            cached.compositingStrategy = CompositingStrategy.Offscreen
            cached.record(bufferSize) {
                withTransform({
                    scale(renderScale, renderScale, Offset.Zero)
                    if (captureTop > 0) translate(0f, -captureTop.toFloat())
                }) {
                    drawLayer(source.graphicsLayer)
                }
            }
            if (isBottom) {
                bottomRecordedSource = source
                bottomRecordedCaptureTop = captureTop
                bottomRecordedBufferSize = bufferSize
            } else {
                fullRecordedSource = source
                fullRecordedBufferSize = bufferSize
            }
        }
        withTransform({
            transform(sourceToConsumer)
            if (captureTop > 0) translate(0f, captureTop.toFloat())
            scale(1f / renderScale, 1f / renderScale, Offset.Zero)
        }) {
            drawLayer(cached)
        }
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val consumer = coordinates?.takeIf { it.isAttached } ?: return
        drawResolved(density, consumer, 0f)
    }

    override fun DrawScope.drawViewport(
        density: Density,
        coordinates: LayoutCoordinates,
        viewport: Rect,
    ) {
        if (!coordinates.isAttached) return
        drawResolved(density, coordinates, viewport.top)
    }
}

@Composable
fun rememberSonifyDynamicSharedBackdrop(
    fallback: LayerBackdrop,
    activeCleanSource: LayerBackdrop?,
    fallbackRecordEpoch: () -> Int = { 0 },
): SonifyDynamicSharedBackdrop {
    val fullRaster = rememberGraphicsLayer()
    val bottomRaster = rememberGraphicsLayer()
    val backdrop = remember(fallback, fullRaster, bottomRaster, fallbackRecordEpoch) {
        SonifyDynamicSharedBackdrop(
            fallback = fallback,
            fullRaster = fullRaster,
            bottomRaster = bottomRaster,
            fallbackRecordEpoch = fallbackRecordEpoch,
        )
    }
    SideEffect {
        backdrop.setActiveCleanSource(activeCleanSource)
    }
    return backdrop
}

/**
 * 可冻结的 Backdrop 包装层：
 * - 当 [frozen] 为 `true`（如 Cirro 卡片缩放转场或平板侧栏形变期间）时，屏蔽底层 `LayerBackdropNode.onGloballyPositioned`
 *   无条件派发的 `notifySourceRecorded()` 通知，并将 `isCoordinatesDependent` 置为 `false`，
 *   使 `TitleBarProgressiveBlur` / `TitleBarIcon` / 详情页返回圆钮在转场期不触发任何重绘，
 *   从而让外层 `1925×2000` / `1280×2772` `Offscreen` 页面图层 100% 保持 GPU 缓存命中（零 `prepareTree` 整树重走与零重光栅化）；
 * - 一旦 [frozen] 由 `true` 切回 `false`，立即单次补发 `onSourceChanged()` 无缝恢复实时采样。
 */
private class SonifyFreezableBackdrop(
    private val delegate: Backdrop,
    private val frozen: () -> Boolean,
) : Backdrop {
    private val observers = LinkedHashSet<() -> Unit>()
    private var observerSnapshot = emptyList<() -> Unit>()
    private var delegateUnsubscribe: (() -> Unit)? = null
    private var lastFrozen = false

    override val isCoordinatesDependent: Boolean
        get() = !frozen() && delegate.isCoordinatesDependent

    override fun observeSourceChanges(observer: () -> Unit): () -> Unit {
        if (observers.add(observer)) {
            observerSnapshot = observers.toList()
            if (delegateUnsubscribe == null) {
                delegateUnsubscribe = delegate.observeSourceChanges {
                    if (!frozen()) {
                        observerSnapshot.forEach { it() }
                    }
                }
            }
        }
        return {
            if (observers.remove(observer)) {
                observerSnapshot = observers.toList()
                if (observers.isEmpty()) {
                    delegateUnsubscribe?.invoke()
                    delegateUnsubscribe = null
                }
            }
        }
    }

    fun syncFrozenState(isFrozen: Boolean) {
        val wasFrozen = lastFrozen
        lastFrozen = isFrozen
        if (wasFrozen && !isFrozen && observerSnapshot.isNotEmpty()) {
            observerSnapshot.forEach { it() }
        }
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(delegate) {
            drawBackdrop(density, coordinates, layerBlock)
        }
    }
}

@Composable
fun rememberFreezableBackdrop(
    delegate: Backdrop,
    frozen: () -> Boolean,
): Backdrop {
    val frozenState = androidx.compose.runtime.rememberUpdatedState(frozen)
    val wrapper = remember(delegate) {
        SonifyFreezableBackdrop(
            delegate = delegate,
            frozen = { frozenState.value() },
        )
    }
    androidx.compose.runtime.LaunchedEffect(wrapper) {
        androidx.compose.runtime.snapshotFlow { frozenState.value() }
            .collect { isFrozen -> wrapper.syncFrozenState(isFrozen) }
    }
    return wrapper
}

/**
 * 页面顶部条带 0.5x 共享光栅源（由 `BaseTitleList` / `BaseTitleGrid` / `FullScreenDetailHero` 单次录制）：
 * - 供 `TitleBarProgressiveBlur`、`LiquidTopBarButton`、`LiquidGlassDropdownMenu` 圆钮通过 Glasmio 原生
 *   `rememberCanvasBackdrop`（内置 `PositionIndependentSource` 签名）零重播共享采样；
 * - 滚动期把原本 2~3 次全页 LazyColumn DisplayList 重播合并为 1 次顶部条带光栅 + 单四边形贴图；
 * - Cirro 卡片缩放与平板侧栏形变期停止递增 [revision]，结合 `PositionIndependentSource` 彻底杜绝
 *   `DrawBackdropNode.onGloballyPositioned` 失效外层 `1925×2000` / `1280×2772` `Offscreen` 页面缓存。
 */
@Stable
class SonifyTitleTopBandSource(
    val raster: GraphicsLayer,
    val renderScale: Float = 0.5f,
) {
    val revision = mutableIntStateOf(0)
    val rootCoordinates = arrayOfNulls<LayoutCoordinates>(1)
    var recordedSize: IntSize = IntSize.Zero
    var recordedSource: LayerBackdrop? = null
}

/**
 * 关联 `titleBackdrop -> SonifyTitleTopBandSource` 的轻量弱引用表，
 * 使平板顶栏 `SonifyTopBandBackdrop` 可零复制复用页面已光栅化的 0.5x 顶部条带，
 * 省去 `1400×225` 独立 GPU 图层与整棵 LazyColumn 二次重播。
 */
internal object SonifyTitleTopBandRegistry {
    private val map = java.util.WeakHashMap<LayerBackdrop, SonifyTitleTopBandSource>()

    fun bind(backdrop: LayerBackdrop, source: SonifyTitleTopBandSource) {
        map[backdrop] = source
    }

    fun get(backdrop: LayerBackdrop): SonifyTitleTopBandSource? = map[backdrop]
}

val LocalTitleTopBandSource = staticCompositionLocalOf<SonifyTitleTopBandSource?> { null }

@Composable
fun rememberSonifyTitleTopBandSource(
    backdrop: LayerBackdrop? = null,
    renderScale: Float = 0.5f,
): SonifyTitleTopBandSource {
    val raster = rememberGraphicsLayer()
    val source = remember(raster, renderScale) { SonifyTitleTopBandSource(raster, renderScale) }
    if (backdrop != null) {
        SideEffect { SonifyTitleTopBandRegistry.bind(backdrop, source) }
    }
    return source
}

/**
 * 挂在 `.conditionalLayerBackdrop(titleBackdrop, ...)` **之前**（外侧）：
 * 先执行 `drawContent()` 让内侧 `LayerBackdropNode` 完成当帧 `titleBackdrop.graphicsLayer` 录制，
 * 再仅于 [active] 为真时按 `0.5x` 录制顶部 [maxHeight] 条带并递增 `revision`。
 * 转场/冻结/侧栏形变期 [active] 为假，停止递增 `revision` 且不触碰 `raster`，
 * 配合 Glasmio `rememberCanvasBackdrop`（`PositionIndependentSource`）使顶栏 0 层零失效。
 */
fun androidx.compose.ui.Modifier.recordTitleTopBand(
    source: SonifyTitleTopBandSource,
    backdrop: LayerBackdrop,
    maxHeight: Dp,
    active: () -> Boolean,
    fullPaneWidthPx: Int = 0,
): androidx.compose.ui.Modifier = this.drawWithContent {
    drawContent()
    if (!active()) return@drawWithContent
    val w = size.width
    val h = kotlin.math.min(size.height, maxHeight.toPx())
    if (w <= 0f || h <= 0f) return@drawWithContent
    // 按完整视口宽分配顶带 0.5x 缓冲（平板恒定 1400×180）：侧栏形变跟手缩放期零 FBO 重建、
    // 零 revision 递增风暴，同时顶栏渐进模糊与圆钮始终实时读取最新内容。
    val targetW = maxOf(w, fullPaneWidthPx.toFloat())
    val bufSize = IntSize(
        ceil(targetW * source.renderScale).toInt().coerceAtLeast(1),
        ceil(h * source.renderScale).toInt().coerceAtLeast(1),
    )
    if (source.recordedSize != bufSize ||
        source.recordedSource !== backdrop ||
        source.raster.size != bufSize
    ) {
        source.raster.clip = true
        source.raster.compositingStrategy = CompositingStrategy.Offscreen
        source.raster.record(bufSize) {
            withTransform({
                scale(source.renderScale, source.renderScale, Offset.Zero)
            }) {
                drawLayer(backdrop.graphicsLayer)
            }
        }
        source.recordedSize = bufSize
        source.recordedSource = backdrop
        source.revision.intValue = source.revision.intValue + 1
    } else if (source.revision.intValue == 0) {
        source.revision.intValue = 1
    }
}

/**
 * 基于 Glasmio 内置 `rememberCanvasBackdrop`（`PositionIndependentSource`）的顶部条带采样适配：
 * [selfCoords] 为空时按 `(0, 0)` 对齐（用于 `TitleBarProgressiveBlur`）；非空时按页面根局部坐标对齐
 * （对 Cirro 外层页面缩放 100% 不变，转场期零重绘、零 `Offscreen` 失效）。
 */
@Composable
fun rememberTitleTopBandCanvasBackdrop(
    source: SonifyTitleTopBandSource,
    offsetRevision: (() -> Int)? = null,
    selfCoords: (() -> LayoutCoordinates?)? = null,
): Backdrop {
    val selfCoordsState = androidx.compose.runtime.rememberUpdatedState(selfCoords)
    val offsetRevisionState = androidx.compose.runtime.rememberUpdatedState(offsetRevision)
    return io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop {
        val rev = source.revision.intValue
        offsetRevisionState.value?.invoke()
        if (rev > 0 && source.raster.size.width > 0 && source.raster.size.height > 0) {
            val offset = selfCoordsState.value?.invoke()?.let { self ->
                val root = source.rootCoordinates[0]
                if (root != null && root.isAttached && self.isAttached) {
                    runCatching { root.localPositionOf(self, Offset.Zero) }.getOrNull()
                } else null
            } ?: Offset.Zero
            withTransform({
                if (offset.x != 0f || offset.y != 0f) {
                    translate(-offset.x, -offset.y)
                }
                scale(1f / source.renderScale, 1f / source.renderScale, Offset.Zero)
            }) {
                drawLayer(source.raster)
            }
        }
    }
}

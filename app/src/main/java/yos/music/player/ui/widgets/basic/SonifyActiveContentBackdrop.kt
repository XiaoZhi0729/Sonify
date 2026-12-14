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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import io.github.neoruaa.glasmio.glass.ViewportBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import yos.music.player.ui.navigation.LocalHouseActive
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 标记当前页面位于 `SharedNavHost`（覆写于 `AppTabsShell` 之上的根导航栈，例如设置页），
 * 以便 [SonifyActiveContentBackdropHost] 优先选中根栈顶页而非底层隐藏的 Tab 页。
 */
val LocalInRootSharedNav = compositionLocalOf { false }

/**
 * 页面级“纯净滚动内容层”注册宿主（不含 `TitleBar` / `TitleBarProgressiveBlur` / 顶栏圆钮）。
 *
 * 根因：如果底栏、迷你播放器与平板顶栏采样外层 `navBackdrop`（内含 `BaseTitleList` + `TitleBar`），
 * HWUI `prepareTree` 会按笛卡尔积遍历 `TitleBar(3x)` × `底部消费端(5x)` = `15x~20x LazyColumn`，
 * 导致旗舰机 `prepareTree` 飙至 10~12ms、帧率跌至 48fps。
 *
 * 稳态滚动期由当前可见页将其不含 `TitleBar` 的 `titleBackdrop` 注册于此，
 * 底部/顶部玻璃消费端直接经 0.5× 共享栅格层采样该纯净内容层，且跳过外层 `navBackdrop` 录制，
 * 将 `prepareTree` 乘法拆成加法（20x → ~6-7x）；一旦进入转场、侧栏形变、Tab 交叉淡化或播放器展开，
 * 立即无缝切回外层 `navBackdrop`，保证 100% 视觉无损。
 */
@Stable
class SonifyActiveContentBackdropHost {
    internal class Entry(
        val backdrop: LayerBackdrop,
        var inRootNav: Boolean,
        var houseActive: Boolean,
        var resumed: Boolean,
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
    ) {
        if (entry.inRootNav != inRootNav ||
            entry.houseActive != houseActive ||
            entry.resumed != resumed
        ) {
            entry.inRootNav = inRootNav
            entry.houseActive = houseActive
            entry.resumed = resumed
            version++
        }
    }

    /**
     * 解析当前稳态可见页的纯净内容 `LayerBackdrop`。
     * 在 `derivedStateOf` 内读取 [version] 以自动感知路由切换或生命周期变化。
     */
    fun resolve(inRootRoute: Boolean): LayerBackdrop? {
        @Suppress("UNUSED_EXPRESSION")
        version
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            if (!e.resumed) continue
            if (inRootRoute) {
                if (e.inRootNav) return e.backdrop
            } else {
                if (!e.inRootNav && e.houseActive) return e.backdrop
            }
        }
        return null
    }
}

val LocalSonifyActiveContentBackdropHost =
    staticCompositionLocalOf<SonifyActiveContentBackdropHost?> { null }

/**
 * 将当前页面的纯净内容 `LayerBackdrop` 注册到 [LocalSonifyActiveContentBackdropHost]。
 * 返回 `true` 表示当前宿主已接管该页面（调用方应保持 `maxCaptureHeight = Dp.Unspecified`
 * 与 `captureEnabled = true`，让 `LayerBackdropNode` 走单层 `reuseContent = true` 快路径并覆盖底部区域）。
 */
@Composable
fun rememberRegisteredActiveContentBackdrop(backdrop: LayerBackdrop): Boolean {
    val host = LocalSonifyActiveContentBackdropHost.current ?: return false
    val inRootNav = LocalInRootSharedNav.current
    val houseActive = LocalHouseActive.current.value
    val lifecycleOwner = LocalLifecycleOwner.current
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
    val entry = remember(backdrop) {
        SonifyActiveContentBackdropHost.Entry(
            backdrop = backdrop,
            inRootNav = inRootNav,
            houseActive = houseActive,
            resumed = resumed,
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
        )
    }
    return true
}

private val SonifyBottomCaptureHeight = 240.dp

/**
 * 动态源 0.5× 共享栅格 Backdrop（1:1 对齐 Glasmio `SharedGlassBackdrop` 几何与底部 240dp 切片策略）：
 * - 当 [activeCleanSource] 非空且已附着坐标时，自动从纯净页面内容层切片采样（不含 `TitleBar`）；
 * - 其余时刻（转场 / Tab 交叉淡化 / 侧栏展开或形变 / 播放器展开拖拽 / 未注册页）无缝回退到 [fallback]（`navBackdrop`）。
 * - 实例本身在全生命周期保持稳定，避免切换源时重建底层消费节点与 GPU 管线。
 */
@Stable
class SonifyDynamicSharedBackdrop(
    private val fallback: LayerBackdrop,
    private val fullRaster: GraphicsLayer,
    private val bottomRaster: GraphicsLayer,
    private val renderScale: Float = 0.5f,
    private val bottomCaptureHeight: Dp = SonifyBottomCaptureHeight,
) : ViewportBackdrop {

    private var activeClean: LayerBackdrop? = null
    private val observers = LinkedHashSet<() -> Unit>()
    private var observerSnapshot = emptyList<() -> Unit>()
    private var fallbackUnsubscribe: (() -> Unit)? = null
    private var cleanUnsubscribe: (() -> Unit)? = null

    private val sourceToConsumer = Matrix()

    private var fullRecordedSource: LayerBackdrop? = null
    private var fullRecordedSourceSize = IntSize.Zero
    private var fullRecordedBufferSize = IntSize.Zero

    private var bottomRecordedSource: LayerBackdrop? = null
    private var bottomRecordedSourceSize = IntSize.Zero
    private var bottomRecordedBufferSize = IntSize.Zero

    override val isCoordinatesDependent: Boolean get() = true

    fun setActiveCleanSource(source: LayerBackdrop?) {
        if (activeClean === source) return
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

    private fun resolveSourceAndTransform(
        consumer: LayoutCoordinates,
    ): Pair<LayerBackdrop, IntSize>? {
        val clean = activeClean
        if (clean != null) {
            val cleanSize = clean.snapshotTransformIn(consumer, sourceToConsumer.values)
            if (cleanSize != null && cleanSize.width > 0 && cleanSize.height > 0 &&
                clean.graphicsLayer.size.width > 0 && clean.graphicsLayer.size.height > 0
            ) {
                return clean to cleanSize
            }
        }
        val fbSize = fallback.snapshotTransformIn(consumer, sourceToConsumer.values) ?: return null
        if (fbSize.width <= 0 || fbSize.height <= 0) return null
        return fallback to fbSize
    }

    private fun useBottomBand(
        density: Density,
        sourceSize: IntSize,
        viewportTop: Float,
    ): Boolean {
        // 仅在近似单位缩放的平直变换下按 Y 坐标切底部 240dp 带；存在缩放/旋转时走全屏层。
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
        val bufferSize = IntSize(
            ceil(sourceSize.width * renderScale).toInt().coerceAtLeast(1),
            ceil((sourceSize.height - captureTop) * renderScale).toInt().coerceAtLeast(1),
        )
        val cached = if (isBottom) bottomRaster else fullRaster
        val needsRecord = if (isBottom) {
            cached.size != bufferSize ||
                bottomRecordedBufferSize != bufferSize ||
                bottomRecordedSourceSize != sourceSize ||
                bottomRecordedSource !== source
        } else {
            cached.size != bufferSize ||
                fullRecordedBufferSize != bufferSize ||
                fullRecordedSourceSize != sourceSize ||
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
                bottomRecordedSourceSize = sourceSize
                bottomRecordedBufferSize = bufferSize
            } else {
                fullRecordedSource = source
                fullRecordedSourceSize = sourceSize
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
): SonifyDynamicSharedBackdrop {
    val fullRaster = rememberGraphicsLayer()
    val bottomRaster = rememberGraphicsLayer()
    val backdrop = remember(fallback, fullRaster, bottomRaster) {
        SonifyDynamicSharedBackdrop(
            fallback = fallback,
            fullRaster = fullRaster,
            bottomRaster = bottomRaster,
        )
    }
    SideEffect {
        backdrop.setActiveCleanSource(activeCleanSource)
    }
    return backdrop
}

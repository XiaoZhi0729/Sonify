package yos.music.player.ui.widgets.basic

import android.graphics.Shader
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.kyant.shapes.RoundedRectangle
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.GlassColors
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.createAnimatedBlurComposeRenderEffect
import io.github.neoruaa.glasmio.glass.navigationGlassBackground
import io.github.neoruaa.glasmio.glass.rememberNavigationInnerShadows
import io.github.neoruaa.glasmio.glass.rememberRasterizedBackdrop
import io.github.neoruaa.glasmio.glass.sidebarGlass
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.drawPlainBackdrop
import io.github.neoruaa.glasmio.glass.render.rememberGlassMaterialContext
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberSidebarBackgroundExtensionBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSidebar
import io.github.neoruaa.glasmio.ui.GlasmioTabBarPresentation
import io.github.neoruaa.glasmio.ui.LocalGlasmioTabBarPresentation
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 平板端顶部 `GlasmioTabBar` 是否处于可见/过渡占据顶栏中部的状态。
 * `Title.kt` 据此在顶栏居中胶囊激活时隐藏重复小标题，避免两者重叠。
 */
val LocalSonifyTopTabBarActive = compositionLocalOf { false }

/**
 * 平板端分栏展开时实时推送给主内容区的起始缩进（px）；
 * 返回 Lambda 供 `.layout {}` 阶段读取，弹簧动画期间零重组。
 */
val LocalSonifySidebarInsetPx = staticCompositionLocalOf<() -> Int> { { 0 } }

/**
 * 平板端分栏稳定目标主窗格宽度（Dp）。
 * 仅在视口尺寸或侧栏展开目标切换时变化一次（120Hz 弹簧动画期间保持稳定），
 * 避免主页横向轨道在形变期逐帧触发 `BoxWithConstraints` 子组合与卡片/文本重排。
 */
val LocalSonifyStablePaneWidthDp = compositionLocalOf { Dp.Unspecified }

/** 平板端侧栏形变动画是否进行中（Lambda 在 `.layout {}` 阶段读取，120Hz 零重组）。 */
val LocalSonifySidebarMorphing = staticCompositionLocalOf<() -> Boolean> { { false } }

/** 平板端宿主完整窗格宽度（px）；手机端或未测量时为 0。 */
val LocalSonifyFullPaneWidthPx = compositionLocalOf { 0 }

/**
 * 顶部条带 0.5× 共享栅格 Backdrop：供平板顶部悬浮 `GlasmioTabBar` 采样，
 * 仅栅格化顶部 [maxCaptureHeight]（约 180dp）区域，让 Skia `quickReject` 跳过下方 80% 列表树，
 * 避免每帧滚动与详情转场触发全屏 `1400×1000` `SharedGlassBackdrop.full` 二次光栅化。
 * 支持稳态滚动期动态切换至当前页纯净 `titleBackdrop`（不含 `TitleBar`），
 * 消除 HWUI `prepareTree` 对顶栏玻璃与渐进模糊的多重嵌套遍历。
 */
private class SonifyTopBandBackdrop(
    private val fallback: LayerBackdrop,
    private val rasterized: GraphicsLayer,
    private val fallbackRecordEpoch: () -> Int = { 0 },
    private val renderScale: Float = 0.5f,
    private val maxCaptureHeight: Dp = 180.dp,
) : Backdrop {
    private var activeClean: LayerBackdrop? = null
    private var previousClean: LayerBackdrop? = null
    private var minFallbackEpoch: Int = 0
    private val sourceToConsumer = Matrix()
    private var recordedSource: LayerBackdrop? = null
    private var recordedSourceSize = IntSize.Zero
    private var recordedBufferSize = IntSize.Zero
    private val observers = LinkedHashSet<() -> Unit>()
    private var observerSnapshot = emptyList<() -> Unit>()
    private var fallbackUnsubscribe: (() -> Unit)? = null
    private var cleanUnsubscribe: (() -> Unit)? = null

    override val isCoordinatesDependent: Boolean get() = true

    fun setActiveCleanSource(source: LayerBackdrop?) {
        if (activeClean === source) return
        val prev = activeClean
        if (source == null && prev != null) {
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
            cleanUnsubscribe = source.observeSourceChanges(::onSourceChanged)
        }
        onSourceChanged()
    }

    override fun observeSourceChanges(observer: () -> Unit): () -> Unit {
        if (observers.add(observer)) {
            observerSnapshot = observers.toList()
            if (fallbackUnsubscribe == null) {
                fallbackUnsubscribe = fallback.observeSourceChanges(::onSourceChanged)
            }
            val clean = activeClean
            if (cleanUnsubscribe == null && clean != null && clean !== fallback) {
                cleanUnsubscribe = clean.observeSourceChanges(::onSourceChanged)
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

    private fun onSourceChanged() {
        observerSnapshot.forEach { it() }
    }

    private fun trySnapshot(candidate: LayerBackdrop?, consumer: LayoutCoordinates): Pair<LayerBackdrop, IntSize>? {
        if (candidate == null) return null
        val size = candidate.snapshotTransformIn(consumer, sourceToConsumer.values) ?: return null
        if (size.width <= 0 || size.height <= 0 ||
            candidate.graphicsLayer.size.width <= 0 || candidate.graphicsLayer.size.height <= 0
        ) return null
        return candidate to size
    }

    private fun resolveSourceAndTransform(consumer: LayoutCoordinates): Pair<LayerBackdrop, IntSize>? {
        val clean = activeClean
        if (clean != null) {
            trySnapshot(clean, consumer)?.let { return it }
        }
        if (minFallbackEpoch > 0 && fallbackRecordEpoch() < minFallbackEpoch) {
            trySnapshot(previousClean, consumer)?.let { return it }
        } else if (minFallbackEpoch > 0) {
            previousClean = null
            minFallbackEpoch = 0
        }
        return trySnapshot(fallback, consumer)
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val consumer = coordinates?.takeIf { it.isAttached } ?: return
        val resolved = resolveSourceAndTransform(consumer) ?: return
        val source = resolved.first
        val sourceSize = resolved.second
        val sharedTopBand = SonifyTitleTopBandRegistry.get(source)
        if (sharedTopBand != null &&
            sharedTopBand.recordedSource === source &&
            sharedTopBand.raster.size.width > 0 &&
            sharedTopBand.raster.size.height > 0
        ) {
            withTransform({
                transform(sourceToConsumer)
                scale(1f / sharedTopBand.renderScale, 1f / sharedTopBand.renderScale, Offset.Zero)
            }) {
                drawLayer(sharedTopBand.raster)
            }
            return
        }
        val maxHeightPx = with(density) { maxCaptureHeight.roundToPx() }.coerceAtLeast(1)
        val captureHeightPx = min(sourceSize.height, maxHeightPx)
        val bufferSize = IntSize(
            ceil(sourceSize.width * renderScale).toInt().coerceAtLeast(1),
            ceil(captureHeightPx * renderScale).toInt().coerceAtLeast(1),
        )
        if (rasterized.size != bufferSize ||
            recordedBufferSize != bufferSize ||
            recordedSourceSize != sourceSize ||
            recordedSource !== source
        ) {
            rasterized.clip = true
            rasterized.compositingStrategy = CompositingStrategy.Offscreen
            rasterized.record(bufferSize) {
                withTransform({
                    scale(renderScale, renderScale, Offset.Zero)
                }) {
                    drawLayer(source.graphicsLayer)
                }
            }
            recordedSource = source
            recordedBufferSize = bufferSize
            recordedSourceSize = sourceSize
        }
        withTransform({
            transform(sourceToConsumer)
            scale(1f / renderScale, 1f / renderScale, Offset.Zero)
        }) {
            drawLayer(rasterized)
        }
    }
}

@Composable
private fun rememberSonifyTopBandBackdrop(
    fallback: LayerBackdrop,
    activeCleanSource: LayerBackdrop?,
    fallbackRecordEpoch: () -> Int,
): SonifyTopBandBackdrop {
    val rasterized = rememberGraphicsLayer()
    val backdrop = remember(fallback, rasterized, fallbackRecordEpoch) {
        SonifyTopBandBackdrop(
            fallback = fallback,
            rasterized = rasterized,
            fallbackRecordEpoch = fallbackRecordEpoch,
        )
    }
    androidx.compose.runtime.SideEffect {
        backdrop.setActiveCleanSource(activeCleanSource)
    }
    return backdrop
}

/**
 * 侧栏延展专用 0.25× 共享栅格源（替代全树 `rememberRasterizedBackdrop(navBackdrop)`）：
 * - 先在完整视口 `[0..W, 0..H]` 铺满当前页面底色 [pageBackground]（对齐 Glasmio Demo：浅色模式纯白底、深色模式深色底，
 *   彻底消除侧栏左侧发黑/灰蒙蒙）；
 * - 再把当前可见纯净内容层 [activeClean]（或转场期 [fallback]）按真实窗格偏移叠加在右侧，
 *   使侧栏展开/收起与侧栏常驻滚动期 `prepareTree` 同样摆脱 `TitleBar` 多重遍历（11.5ms → ~1ms）。
 */
private class SonifyExtensionSourceBackdrop(
    private val fallback: LayerBackdrop,
    private val rasterized: GraphicsLayer,
    private val hostCoordinatesProvider: () -> LayoutCoordinates?,
    private val pageBackground: () -> Color,
    private val fallbackRecordEpoch: () -> Int,
    private val contentInsetPx: () -> Int = { 0 },
    private val isLtr: Boolean = true,
    private val freezeBackdrop: () -> Boolean = { false },
    private val isMorphing: () -> Boolean = { false },
    private val renderScale: Float = 0.18f,
) : Backdrop {
    private var activeClean: LayerBackdrop? = null
    private var previousClean: LayerBackdrop? = null
    private var minFallbackEpoch: Int = 0
    private val sourceToHost = Matrix()
    private val hostToConsumer = Matrix()
    private val screenToConsumer = Matrix()
    private var recordedSource: LayerBackdrop? = null
    private var recordedHostSize = IntSize.Zero
    private var recordedBufferSize = IntSize.Zero
    private var recordedBgColor = Color.Unspecified
    private var recordedOffsetX = Float.NaN
    private var recordedOffsetY = Float.NaN
    private var recordedClipInset = -1
    private var recordedClipLimit = -1
    private var lastFrozen = false
    private val observers = LinkedHashSet<() -> Unit>()
    private var observerSnapshot = emptyList<() -> Unit>()
    private var fallbackUnsubscribe: (() -> Unit)? = null
    private var cleanUnsubscribe: (() -> Unit)? = null

    override val isCoordinatesDependent: Boolean get() = !freezeBackdrop()

    fun syncFrozenState(isFrozen: Boolean) {
        val wasFrozen = lastFrozen
        lastFrozen = isFrozen
        if (wasFrozen && !isFrozen && observerSnapshot.isNotEmpty()) {
            observerSnapshot.forEach { it() }
        }
    }

    fun setActiveCleanSource(source: LayerBackdrop?) {
        if (activeClean === source) return
        val prev = activeClean
        if (source == null && prev != null) {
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
            cleanUnsubscribe = source.observeSourceChanges(::onSourceChanged)
        }
        onSourceChanged()
    }

    override fun observeSourceChanges(observer: () -> Unit): () -> Unit {
        if (observers.add(observer)) {
            observerSnapshot = observers.toList()
            if (fallbackUnsubscribe == null) {
                fallbackUnsubscribe = fallback.observeSourceChanges(::onSourceChanged)
            }
            val clean = activeClean
            if (cleanUnsubscribe == null && clean != null && clean !== fallback) {
                cleanUnsubscribe = clean.observeSourceChanges(::onSourceChanged)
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

    private fun onSourceChanged() {
        if (freezeBackdrop()) return
        observerSnapshot.forEach { it() }
    }

    private fun trySnapshotToHost(candidate: LayerBackdrop?, host: LayoutCoordinates): LayerBackdrop? {
        if (candidate == null) return null
        val size = candidate.snapshotTransformIn(host, sourceToHost.values) ?: return null
        if (size.width <= 0 || size.height <= 0 ||
            candidate.graphicsLayer.size.width <= 0 || candidate.graphicsLayer.size.height <= 0
        ) return null
        return candidate
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val consumer = coordinates?.takeIf { it.isAttached } ?: return
        val host = hostCoordinatesProvider()?.takeIf { it.isAttached } ?: return
        val hostSize = host.size
        if (hostSize.width <= 0 || hostSize.height <= 0) return

        val bufferSize = IntSize(
            ceil(hostSize.width * renderScale).toInt().coerceAtLeast(1),
            ceil(hostSize.height * renderScale).toInt().coerceAtLeast(1),
        )
        val frozen = freezeBackdrop() &&
            recordedSource != null &&
            rasterized.size == bufferSize &&
            recordedBufferSize == bufferSize &&
            recordedHostSize == hostSize
        if (!frozen) {
            val source = trySnapshotToHost(activeClean, host)
                ?: (if (minFallbackEpoch > 0 && fallbackRecordEpoch() < minFallbackEpoch) {
                    trySnapshotToHost(previousClean, host)
                } else {
                    if (minFallbackEpoch > 0) {
                        previousClean = null
                        minFallbackEpoch = 0
                    }
                    null
                })
                ?: trySnapshotToHost(fallback, host)
                ?: return

            val bgColor = pageBackground()
            val offX = sourceToHost.values[Matrix.TranslateX]
            val offY = sourceToHost.values[Matrix.TranslateY]
            val inset = contentInsetPx().coerceIn(0, hostSize.width)
            val clipInset = if (source === fallback) inset else 0
            // 侧栏展开稳态滚动（!isMorphing()）时，SidebarBackgroundExtensionBackdrop 仅镜像贴边 130dp + 30dp 高斯半径；
            // 将 0.18x 栅格绘制裁切到贴边 200dp 窄带，让 Skia 直接剔除右侧 4~5 列封面与文本（100% 像素一致）。
            val clipLimit = if (!isMorphing() && inset > 0) {
                (inset + with(density) { 200.dp.roundToPx() }).coerceAtMost(hostSize.width)
            } else {
                hostSize.width
            }
            if (rasterized.size != bufferSize ||
                recordedBufferSize != bufferSize ||
                recordedHostSize != hostSize ||
                recordedSource !== source ||
                recordedBgColor != bgColor ||
                recordedOffsetX != offX ||
                recordedOffsetY != offY ||
                recordedClipInset != clipInset ||
                recordedClipLimit != clipLimit
            ) {
                rasterized.clip = true
                rasterized.compositingStrategy = CompositingStrategy.Offscreen
                rasterized.record(bufferSize) {
                    drawRect(bgColor)
                    val drawSource: DrawScope.() -> Unit = {
                        withTransform({
                            scale(renderScale, renderScale, Offset.Zero)
                            transform(sourceToHost)
                        }) {
                            drawLayer(source.graphicsLayer)
                        }
                    }
                    val bufW = bufferSize.width.toFloat()
                    val bufH = bufferSize.height.toFloat()
                    val clipLeft = if (isLtr) {
                        if (clipInset > 0) (clipInset * renderScale).coerceIn(0f, bufW) else 0f
                    } else {
                        ((hostSize.width - clipLimit).coerceAtLeast(0) * renderScale).coerceIn(0f, bufW)
                    }
                    val clipRight = if (isLtr) {
                        (clipLimit * renderScale).coerceIn(clipLeft, bufW)
                    } else {
                        if (clipInset > 0) (bufW - clipInset * renderScale).coerceIn(clipLeft, bufW) else bufW
                    }
                    if (clipLeft > 0f || clipRight < bufW) {
                        clipRect(
                            left = clipLeft,
                            top = 0f,
                            right = clipRight,
                            bottom = bufH,
                        ) {
                            drawSource()
                        }
                    } else {
                        drawSource()
                    }
                }
                recordedSource = source
                recordedHostSize = hostSize
                recordedBufferSize = bufferSize
                recordedBgColor = bgColor
                recordedOffsetX = offX
                recordedOffsetY = offY
                recordedClipInset = clipInset
                recordedClipLimit = clipLimit
            }
        }

        hostToConsumer.reset()
        try {
            consumer.transformFrom(host, hostToConsumer)
        } catch (_: Exception) {
            hostToConsumer.reset()
            host.transformToScreen(hostToConsumer)
            screenToConsumer.reset()
            consumer.transformToScreen(screenToConsumer)
            screenToConsumer.invert()
            hostToConsumer *= screenToConsumer
        }
        withTransform({
            transform(hostToConsumer)
            scale(1f / renderScale, 1f / renderScale, Offset.Zero)
        }) {
            drawLayer(rasterized)
        }
    }
}

@Composable
private fun rememberSonifyExtensionSourceBackdrop(
    fallback: LayerBackdrop,
    activeCleanSource: LayerBackdrop?,
    hostCoordinatesProvider: () -> LayoutCoordinates?,
    pageBackground: () -> Color,
    fallbackRecordEpoch: () -> Int,
    contentInsetPx: () -> Int,
    isLtr: Boolean,
    freezeBackdrop: () -> Boolean,
    isMorphing: () -> Boolean,
): SonifyExtensionSourceBackdrop {
    val rasterized = rememberGraphicsLayer()
    val freezeState = androidx.compose.runtime.rememberUpdatedState(freezeBackdrop)
    val morphingState = androidx.compose.runtime.rememberUpdatedState(isMorphing)
    val backdrop = remember(
        fallback,
        rasterized,
        hostCoordinatesProvider,
        pageBackground,
        fallbackRecordEpoch,
        contentInsetPx,
        isLtr,
    ) {
        SonifyExtensionSourceBackdrop(
            fallback = fallback,
            rasterized = rasterized,
            hostCoordinatesProvider = hostCoordinatesProvider,
            pageBackground = pageBackground,
            fallbackRecordEpoch = fallbackRecordEpoch,
            contentInsetPx = contentInsetPx,
            isLtr = isLtr,
            freezeBackdrop = { freezeState.value() },
            isMorphing = { morphingState.value() },
        )
    }
    androidx.compose.runtime.SideEffect {
        backdrop.setActiveCleanSource(activeCleanSource)
    }
    LaunchedEffect(backdrop) {
        androidx.compose.runtime.snapshotFlow { freezeState.value() }
            .collect { isFrozen -> backdrop.syncFrozenState(isFrozen) }
    }
    return backdrop
}

/**
 * 轻量 1:1 复刻 Glasmio `GlasmioSidebar`：
 * 去除内部冗余的 `875×2000` `materialBackdrop` 二次录制层（侧栏顶角折叠钮已采样静态侧栏底色），
 * 每次右栏滚动直省 1 整张 875×2000 离屏 RenderPass，视觉与形变预览 100% 保持原版一致。
 */
@Composable
private fun SonifyGlasmioSidebar(
    modifier: Modifier = Modifier,
    backdrop: Backdrop = io.github.neoruaa.glasmio.glass.LocalGlassBackdrop.current,
    backgroundAlpha: () -> Float = { 1f },
    contentAlpha: () -> Float = { 1f },
    pressResetKey: Any? = null,
    onContentPreview: ((GraphicsLayer, IntSize) -> Unit)? = null,
    drawContentInPlace: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = LocalGlassColors.current
    val appearance = LocalGlassAppearance.current
    val rectShape = remember { { androidx.compose.ui.graphics.RectangleShape } }
    val surface = if (!appearance.usesBackdrop) {
        Modifier.drawWithContent {
            drawOutline(
                androidx.compose.ui.graphics.RectangleShape.createOutline(size, layoutDirection, this),
                colors.elevatedBackground,
            )
            drawContent()
        }
    } else {
        Modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = rectShape,
            samplingScale = { _, _ -> 0.18f },
            effects = { sidebarGlass(backdrop, colors.isDark, appearance.resolvedGlassDiffusion) },
        )
    }
    val preview = rememberGraphicsLayer()
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = backgroundAlpha().coerceIn(0f, 1f) }
                .then(surface),
        )
        GlasmioBackdropProvider(backdrop) {
            CompositionLocalProvider(io.github.neoruaa.glasmio.ui.LocalGlasmioSidebarPressReset provides pressResetKey) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = contentAlpha().coerceIn(0f, 1f) }
                        .drawWithContent {
                            if (onContentPreview != null) {
                                val endpointSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                                clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() }
                                onContentPreview(preview, endpointSize)
                                if (drawContentInPlace) drawLayer(preview)
                            } else {
                                drawContent()
                            }
                        }
                        .layout { measurable, constraints ->
                            val child = measurable.measure(constraints)
                            layout(child.width, child.height) { child.placeWithLayer(0, 0, preview) }
                        },
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * 将主内容区水平收缩并向右平移以让出平板侧边栏宽度（仅在布局阶段读取，120Hz 零重组）。
 * 页面背景与 `navBackdrop` 保持铺满全窗，供 `rememberSidebarBackgroundExtensionBackdrop` 延展采样。
 */
@Composable
fun Modifier.sonifyAdaptiveSidebarContent(): Modifier {
    val insetProvider = LocalSonifySidebarInsetPx.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return this.layout { measurable, constraints ->
        val inset = insetProvider().coerceIn(0, (constraints.maxWidth - 1).coerceAtLeast(0))
        val contentWidth = (constraints.maxWidth - inset).coerceAtLeast(1)
        val childConstraints = constraints.copy(
            minWidth = constraints.minWidth.coerceAtMost(contentWidth),
            maxWidth = contentWidth,
        )
        val placeable = measurable.measure(childConstraints)
        layout(constraints.maxWidth, placeable.height) {
            placeable.place(if (isLtr) inset else 0, 0)
        }
    }
}

@Stable
class SonifyAdaptiveSidebarState internal constructor(expanded: Boolean) {
    var sidebarExpanded by mutableStateOf(expanded)
    internal var insetReader by mutableStateOf<() -> Int>({ 0 })
    internal var morphingReader by mutableStateOf<() -> Boolean>({ false })
    val contentInsetPx: Int get() = insetReader()
    val isMorphing: Boolean get() = morphingReader()
    val tabBarBounds = mutableStateOf<Rect?>(null)

    fun toggleSidebar() {
        sidebarExpanded = !sidebarExpanded
    }
}

@Composable
fun rememberSonifyAdaptiveSidebarState(
    initiallyExpanded: Boolean = false,
): SonifyAdaptiveSidebarState = rememberSaveable(
    saver = Saver(
        save = { it.sidebarExpanded },
        restore = { SonifyAdaptiveSidebarState(it) },
    ),
) {
    SonifyAdaptiveSidebarState(initiallyExpanded)
}

internal fun sonifyAdaptiveSidebarWidth(
    widthDp: Float,
    heightDp: Float,
): Dp {
    val isNarrowWindow = widthDp < heightDp
    val maximum = if (isNarrowWindow) 320f else 400f
    return (widthDp * 0.3125f).coerceIn(280f, maximum).dp
}

private data class SonifyHeaderSpring(val duration: Float, val bounce: Float) {
    val omega = (2.0 * PI / duration).toFloat()
    val damping = if (bounce >= 0f) 1f - bounce else 1f / (1f + bounce)
}

private class SonifyHeaderTrack(
    initial: Float,
    private val positionTolerance: Float = 0.001f,
    private val velocityTolerance: Float = 0.015f,
) {
    var value by mutableFloatStateOf(initial)
        private set
    var velocity = 0f
        private set
    var target = initial
    var spring = SonifyHeaderSpring(0.4f, 0.1f)
    var delay = 0f
    val settled
        get() = abs(value - target) < positionTolerance &&
            abs(velocity) < velocityTolerance &&
            delay <= 0f

    fun snap(value: Float, velocity: Float = 0f) {
        this.value = value
        this.velocity = velocity
        target = value
        delay = 0f
    }

    fun advance(seconds: Float, reduceMotion: Boolean = false) {
        val dt = (seconds - delay.coerceAtLeast(0f)).coerceAtLeast(0f)
        delay = (delay - seconds).coerceAtLeast(0f)
        if (dt == 0f) return
        val w = spring.omega
        val z = if (reduceMotion) 1f else spring.damping
        val x = value - target
        val v = velocity
        val decay = exp(-z * w * dt)
        if (z < 1f) {
            val wd = w * sqrt(1f - z * z)
            val c = cos(wd * dt)
            val s = sin(wd * dt)
            value = target + decay * (x * c + (v + z * w * x) / wd * s)
            velocity = decay * (v * c - (z * w * v + w * w * x) / wd * s)
        } else {
            val b = v + w * x
            value = target + decay * (x + b * dt)
            velocity = decay * (v - w * b * dt)
        }
        if (settled) {
            value = target
            velocity = 0f
        }
    }
}

/**
 * 1:1 复刻 Glasmio `TabSidebarMotion`（UIKit `_UITabMorphTransition`）：
 * 六组 UIKit 弹簧、水平/垂直位移均超过 100pt 时的两段中继胶囊、实时 rebase 与可中断速度保留。
 */
private class SonifyTabSidebarMotion(initialExpanded: Boolean) {
    var running by mutableStateOf(false)
        private set
    var expanded by mutableStateOf(initialExpanded)
        private set
    var phase by mutableIntStateOf(-1)
        private set

    private var initialized = false
    private var tabs = Rect.Zero
    private var sidebar = Rect.Zero
    private var pixelsPerPoint = 1f
    private var scaleX = 1f
    private var scaleY = 1f
    private var sourceWide = false
    private var twoStage = false
    private var transitionSource = Rect.Zero

    private val centerX = SonifyHeaderTrack(0f)
    private val centerY = SonifyHeaderTrack(0f)
    private val width = SonifyHeaderTrack(0f)
    private val height = SonifyHeaderTrack(0f)
    private val corner = SonifyHeaderTrack(0f)
    private val material = SonifyHeaderTrack(if (initialExpanded) 1f else 0f)
    private val inset = SonifyHeaderTrack(if (initialExpanded) 1f else 0f)
    private val tabPreview = SonifyHeaderTrack(if (initialExpanded) 0f else 1f)
    private val sidebarPreview = SonifyHeaderTrack(if (initialExpanded) 1f else 0f)
    private val rope = SonifyHeaderTrack(0f)

    private val geometryTracks = listOf(centerX, centerY, width, height)
    private val presentationTracks =
        geometryTracks + listOf(corner, material, inset, tabPreview, sidebarPreview)

    val bounds: Rect
        get() {
            val w = max(width.value * scaleX, 0.001f)
            val h = max(height.value * scaleY, 0.001f)
            val x = centerX.value * scaleX
            val y = centerY.value * scaleY
            return Rect(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
        }
    val cornerRadius: Float
        get() = (corner.value * scaleX).coerceIn(
            0f,
            min(max(width.value * scaleX, 0.001f), max(height.value * scaleY, 0.001f)) / 2f,
        )
    val materialProgress: Float get() = material.value.coerceIn(0f, 1f)
    val contentInsetProgress: Float get() = inset.value.coerceIn(0f, 1f)
    val tabsPreviewProgress: Float get() = tabPreview.value.coerceIn(0f, 1f)
    val sidebarPreviewProgress: Float get() = sidebarPreview.value.coerceIn(0f, 1f)

    fun updateGeometry(tabs: Rect, sidebar: Rect, density: Float) {
        if (!valid(tabs) || !valid(sidebar)) return
        val newDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        if (initialized && this.tabs == tabs && this.sidebar == sidebar && pixelsPerPoint == newDensity) return
        val oldScaleX = scaleX
        val oldScaleY = scaleY
        this.tabs = tabs
        this.sidebar = sidebar
        pixelsPerPoint = newDensity
        scaleX = maxOf(
            abs(tabs.left), abs(tabs.right), abs(sidebar.left), abs(sidebar.right),
            tabs.width, sidebar.width, 1f,
        )
        scaleY = maxOf(
            abs(tabs.top), abs(tabs.bottom), abs(sidebar.top), abs(sidebar.bottom),
            tabs.height, sidebar.height, 1f,
        )
        if (initialized && running) {
            rebase(centerX, oldScaleX / scaleX)
            rebase(width, oldScaleX / scaleX)
            rebase(corner, oldScaleX / scaleX)
            rebase(centerY, oldScaleY / scaleY)
            rebase(height, oldScaleY / scaleY)
            val endpoint = if (phase == 0) {
                intermediateBounds(transitionSource, targetBounds())
            } else {
                targetBounds()
            }
            targetGeometry(
                endpoint,
                if (phase == 0) InitialSpring else if (expanded) SidebarSpring else TabsSpring,
            )
            targetCorner(
                if (phase == 0) {
                    min(endpoint.height, endpoint.width) / 2f
                } else if (expanded) {
                    0f
                } else {
                    tabs.height / 2f
                },
                if (phase == 0) InitialSpring else CornerSpring,
            )
            return
        }
        initialized = true
        snap(expanded)
    }

    fun retarget(expanded: Boolean) {
        if (this.expanded == expanded) return
        this.expanded = expanded
        if (!initialized) return
        val source = bounds
        transitionSource = source
        val target = targetBounds()
        sourceWide = source.width / source.height > 2f
        val threshold = 100f * pixelsPerPoint
        twoStage = abs(source.center.x - target.center.x) > threshold &&
            abs(source.center.y - target.center.y) > threshold
        running = true
        rope.snap(0f)
        rope.spring = RopeSpring
        rope.target = if (twoStage) 2f else 1f
        if (twoStage) {
            phase = 0
            val middle = intermediateBounds(source, target)
            targetGeometry(middle, InitialSpring)
            targetCorner(min(middle.height, middle.width) / 2f, InitialSpring)
            targetPreviews(0f, 0f, InitialSpring)
            if (sourceWide) targetInset()
        } else {
            beginTarget(2)
        }
    }

    fun advance(seconds: Float, reduceMotion: Boolean = false) {
        if (!running) return
        if (reduceMotion) {
            snap(expanded)
            return
        }
        val dt = seconds.coerceIn(0f, 1f)
        if (!dt.isFinite() || dt == 0f) return
        geometryTracks.forEach { it.advance(dt) }
        corner.advance(dt)
        inset.advance(dt)
        tabPreview.advance(dt)
        sidebarPreview.advance(dt)
        material.advance(dt)
        rope.advance(dt)
        if (phase == 0 && rope.value >= 1f) beginTarget(1)
        if (phase != 0 && presentationTracks.all { it.settled } && rope.settled) {
            snap(expanded)
        }
    }

    fun snapTo(expanded: Boolean) = snap(expanded)

    private fun intermediateBounds(source: Rect, target: Rect): Rect = if (sourceWide) {
        Rect(
            target.center.x - target.width / 2f,
            source.top,
            target.center.x + target.width / 2f,
            source.bottom,
        )
    } else {
        Rect(
            source.left,
            target.center.y - target.height / 2f,
            source.right,
            target.center.y + target.height / 2f,
        )
    }

    private fun rebase(track: SonifyHeaderTrack, factor: Float) {
        val target = track.target * factor
        val delay = track.delay
        track.snap(track.value * factor, track.velocity * factor)
        track.target = target
        track.delay = delay
    }

    private fun beginTarget(targetPhase: Int) {
        phase = targetPhase
        val spring = if (expanded) SidebarSpring else TabsSpring
        targetGeometry(targetBounds(), spring)
        targetCorner(if (expanded) 0f else tabs.height / 2f, CornerSpring)
        material.spring = spring
        material.target = if (expanded) 1f else 0f
        targetPreviews(if (expanded) 0f else 1f, if (expanded) 1f else 0f, spring)
        if (!twoStage || !sourceWide) targetInset()
    }

    private fun targetInset() {
        inset.spring = ContentSpring
        inset.target = if (expanded) 1f else 0f
    }

    private fun targetGeometry(rect: Rect, spring: SonifyHeaderSpring) {
        centerX.spring = spring; centerX.target = rect.center.x / scaleX
        centerY.spring = spring; centerY.target = rect.center.y / scaleY
        width.spring = spring; width.target = rect.width / scaleX
        height.spring = spring; height.target = rect.height / scaleY
    }

    private fun targetCorner(radius: Float, spring: SonifyHeaderSpring) {
        corner.spring = spring
        corner.target = radius / scaleX
    }

    private fun targetPreviews(tabs: Float, sidebar: Float, spring: SonifyHeaderSpring) {
        tabPreview.spring = spring; tabPreview.target = tabs
        sidebarPreview.spring = spring; sidebarPreview.target = sidebar
    }

    private fun targetBounds() = if (expanded) sidebar else tabs

    private fun snap(expanded: Boolean) {
        this.expanded = expanded
        val rect = targetBounds()
        centerX.snap(rect.center.x / scaleX)
        centerY.snap(rect.center.y / scaleY)
        width.snap(rect.width / scaleX)
        height.snap(rect.height / scaleY)
        corner.snap(if (expanded) 0f else tabs.height / (2f * scaleX))
        material.snap(if (expanded) 1f else 0f)
        inset.snap(if (expanded) 1f else 0f)
        tabPreview.snap(if (expanded) 0f else 1f)
        sidebarPreview.snap(if (expanded) 1f else 0f)
        rope.snap(2f)
        running = false
        phase = -1
    }

    private fun valid(rect: Rect) =
        rect.left.isFinite() && rect.top.isFinite() &&
            rect.right.isFinite() && rect.bottom.isFinite() &&
            rect.width > 0f && rect.height > 0f

    private companion object {
        val RopeSpring = SonifyHeaderSpring(0.3f, 0f)
        val InitialSpring = SonifyHeaderSpring(0.2f, 0f)
        val SidebarSpring = SonifyHeaderSpring(0.4f, 0.1f)
        val TabsSpring = SonifyHeaderSpring(0.45f, 0f)
        val CornerSpring = SonifyHeaderSpring(0.2f, 0.2f)
        val ContentSpring = SonifyHeaderSpring(0.4f, 0.1f)
    }
}

private class SonifyAdaptiveSidebarCoordinator(initialExpanded: Boolean) {
    val motion = SonifyTabSidebarMotion(initialExpanded)
    var usesTabMorph by mutableStateOf(true)
    var hostOrigin by mutableStateOf(Offset.Zero)
    var measuredTabsBounds by mutableStateOf<Rect?>(null)
    var tabsLayer by mutableStateOf<GraphicsLayer?>(null)
    var tabsLayerSize by mutableStateOf(IntSize.Zero)
    var tabsColors by mutableStateOf<GlassColors?>(null)
    var tabsAppearance by mutableStateOf<GlassAppearance?>(null)

    val tabPresentation = object : GlasmioTabBarPresentation {
        override val backgroundVisible = { !usesTabMorph || (!motion.running && !motion.expanded) }
        override val contentAlpha = { if (usesTabMorph && motion.expanded) 0f else 1f }
        override val interactive: Boolean get() = !usesTabMorph || (!motion.running && !motion.expanded)
        override val capturesPreview: Boolean get() = usesTabMorph && motion.running
        override val drawsContentInPlace: Boolean get() = !capturesPreview

        override fun onSurfaceBounds(windowBounds: Rect) {
            if (windowBounds.width <= 0f || windowBounds.height <= 0f) return
            measuredTabsBounds = windowBounds.translate(-hostOrigin)
        }

        override fun onPreviewLayer(layer: GraphicsLayer, size: IntSize) {
            tabsLayer = layer
            tabsLayerSize = size
        }

        override fun onMaterialEndpoint(colors: GlassColors, appearance: GlassAppearance) {
            if (!motion.running) {
                tabsColors = colors
                tabsAppearance = appearance
            }
        }
    }
}

private class SonifySidebarPlacement {
    var width = 0
    var overlays by mutableStateOf(false)
}

@Composable
private fun SonifyTabSidebarContentPreview(
    layer: () -> GraphicsLayer?,
    endpointSize: () -> IntSize,
    bounds: () -> Rect,
    cornerRadius: () -> Float,
    progress: () -> Float,
) {
    val density = LocalDensity.current
    // baked（1:1 端点分辨率的静态 Offscreen FBO，无动态模糊与缩放）：
    // 把文本字形与矢量图标一次性光栅化到 GPU 纹理，供外层 rendered 承接逐帧变化的 0..4dp 高斯模糊与等比缩放，
    // 消除 OpenGL 缩放模糊期每帧 39 次 CPU 字形 Texture upload/release（省 ~2.5ms/帧），
    // 同时不抑制端点子树绘制，确保形变全程文字与图标实时清晰交叉淡化。
    val baked = rememberGraphicsLayer()
    val rendered = rememberGraphicsLayer()
    Box(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val source = layer()
                val endpoint = endpointSize()
                val padding = with(density) { 8.dp.roundToPx() }
                if (source != null && endpoint.width > 0 && endpoint.height > 0) {
                    val paddedSize = IntSize(endpoint.width + padding * 2, endpoint.height + padding * 2)
                    baked.clip = true
                    baked.compositingStrategy = CompositingStrategy.Offscreen
                    baked.record(size = paddedSize) {
                        translate(padding.toFloat(), padding.toFloat()) { drawLayer(source) }
                    }
                    rendered.clip = true
                    rendered.record(size = paddedSize) {
                        drawLayer(baked)
                    }
                }
                val clip = Path()
                onDrawWithContent {
                    if (source == null || endpoint.width <= 0 || endpoint.height <= 0) return@onDrawWithContent
                    val p = progress().coerceIn(0f, 1f)
                    if (p <= 0f) return@onDrawWithContent
                    val frame = bounds()
                    if (frame.width <= 0f || frame.height <= 0f) return@onDrawWithContent
                    val blur = (1f - p) * with(density) { 4.dp.toPx() }
                    rendered.alpha = p
                    rendered.renderEffect = if (blur > 0.01f) {
                        createAnimatedBlurComposeRenderEffect(blur, Shader.TileMode.DECAL)
                    } else {
                        null
                    }
                    val r = cornerRadius().coerceIn(0f, min(frame.width, frame.height) * 0.5f)
                    clip.rewind()
                    // 预览文本本身内缩且叠加 4dp 模糊淡出，外轮廓仍由 GlasmioSidebarMorphSurface 绘制；
                    // 改用标准 RoundRect 使 Skia OpenGL 走硬件解析 RRect 裁切，消除每帧 2 张 875x1290 CPU SW Mask 上传。
                    if (r > 0.5f) {
                        clip.addRoundRect(RoundRect(frame, CornerRadius(r, r)))
                    } else {
                        clip.addRect(frame)
                    }
                    clipPath(clip) {
                        translate(frame.left, frame.top) {
                            val s = frame.width / endpoint.width
                            scale(s, s, Offset.Zero) {
                                translate(-padding.toFloat(), -padding.toFloat()) { drawLayer(rendered) }
                            }
                        }
                    }
                }
            },
    )
}

/**
 * 1:1 复刻 Glasmio `GlasmioSidebarMorphSurface`，并增加零透明度半侧跳过绘制门禁：
 * 形变弹簧中段之后 `sidebarMaterialProgress` 已抵达 `0f` 或 `1f`（另一侧 alpha == 0），
 * 跳过不可见半侧的 8~10 层玻璃金字塔，同时采样共享 0.25× `extensionSource` 消除全屏 `1400×1000` 额外光栅化。
 */
@Composable
private fun SonifySidebarMorphSurface(
    backdrop: Backdrop,
    bounds: () -> Rect,
    cornerRadius: () -> Float,
    sidebarMaterialProgress: () -> Float,
    modifier: Modifier = Modifier,
    sidebarBackdrop: Backdrop = backdrop,
    tabsColors: GlassColors = LocalGlassColors.current,
    tabsAppearance: GlassAppearance = LocalGlassAppearance.current,
) {
    val density = LocalDensity.current
    val shadowOutsets = remember { LayerOutsets(64.dp, 64.dp, 64.dp, 64.dp) }
    val shape: () -> Shape = remember(density, cornerRadius) {
        {
            RoundedRectangle(with(density) { cornerRadius().coerceAtLeast(0f).toDp() })
        }
    }
    val sidebarColors = LocalGlassColors.current
    val sidebarAppearance = LocalGlassAppearance.current
    Layout(
        modifier = modifier.fillMaxSize(),
        content = {
            // 1:1 对齐 Glasmio GlasmioSidebarMorphSurface：顶栏导航玻璃与侧栏延展玻璃按 materialProgress
            // 连续平滑交叉淡化（仅在任一侧 alpha <= 0.001f 时跳过绘制），彻底消除中点硬切与终点映射闪现。
            Box(
                Modifier.graphicsLayer {
                    outsets = shadowOutsets
                },
            ) {
                CompositionLocalProvider(
                    LocalGlassColors provides tabsColors,
                    LocalGlassAppearance provides tabsAppearance,
                ) {
                    val materialContext = rememberGlassMaterialContext()
                    val innerShadows = rememberNavigationInnerShadows(tabsAppearance.usesBackdrop, renderScale = 0.5f)
                    Box(
                        Modifier
                            .matchParentSize()
                            .drawWithContent {
                                val tabsAlpha = 1f - sidebarMaterialProgress().coerceIn(0f, 1f)
                                if (tabsAlpha > 0.001f) {
                                    drawContent()
                                }
                            }
                            .graphicsLayer {
                                alpha = 1f - sidebarMaterialProgress().coerceIn(0f, 1f)
                                outsets = shadowOutsets
                            }
                            .navigationGlassBackground(
                                backdrop = backdrop,
                                shape = shape,
                                containerColor = tabsColors.container,
                                navigationMaterial = tabsAppearance.usesBackdrop,
                                innerShadows = innerShadows,
                                isDark = tabsColors.isDark,
                                appearance = tabsAppearance,
                                materialContext = materialContext,
                                material = NavigationGlassMaterial.RegularLarge,
                                shadowMaterial = NavigationGlassMaterial.RegularSmall,
                            ),
                    )
                }
                Box(
                    Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val sideAlpha = sidebarMaterialProgress().coerceIn(0f, 1f)
                            if (sideAlpha > 0.001f) {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            alpha = sidebarMaterialProgress().coerceIn(0f, 1f)
                        }
                        .then(
                            if (!sidebarAppearance.usesBackdrop) {
                                Modifier.drawWithContent {
                                    drawOutline(
                                        shape().createOutline(size, layoutDirection, this),
                                        sidebarColors.elevatedBackground,
                                    )
                                    drawContent()
                                }
                            } else {
                                Modifier.drawPlainBackdrop(
                                    backdrop = sidebarBackdrop,
                                    shape = shape,
                                    samplingScale = { _, _ -> 0.18f },
                                    effects = {
                                        sidebarGlass(
                                            sidebarBackdrop,
                                            sidebarColors.isDark,
                                            sidebarAppearance.resolvedGlassDiffusion,
                                        )
                                    },
                                )
                            },
                        ),
                )
            }
        },
    ) { measurables, constraints ->
        val frame = bounds()
        val width = frame.width.coerceAtLeast(0f).roundToInt()
        val height = frame.height.coerceAtLeast(0f).roundToInt()
        val layers = measurables.map { it.measure(Constraints.fixed(width, height)) }
        val viewportWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            constraints.constrainWidth(ceil(frame.right.coerceAtLeast(0f)).toInt())
        }
        val viewportHeight = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            constraints.constrainHeight(ceil(frame.bottom.coerceAtLeast(0f)).toInt())
        }
        layout(viewportWidth, viewportHeight) {
            val x = frame.left.roundToInt()
            val y = frame.top.roundToInt()
            layers.forEach { it.place(x, y) }
        }
    }
}

/**
 * 平板端 1:1 Glasmio Demo 自适应导航宿主（`GlasmioTabBar <-> GlasmioSidebar`）：
 * - 仅在 [enabled] = `true`（平板 `sw >= 600dp`）时启用；手机端直接透传 [content] 零开销；
 * - 顶部居中悬浮 `GlasmioTabBar` 胶囊，点击侧栏切换钮按 `_UITabMorphTransition` 两段弹簧丝滑变形为
 *   左侧 `GlasmioSidebar` 玻璃分栏（含 `crossBlurWhenMorphing` 与 `rememberSidebarBackgroundExtensionBackdrop`）；
 * - 展开侧栏时主页面与底部迷你播放器平滑右移分栏（剩余宽度 < 320dp 时自动降级为浮层覆写并带暗幕）；
 * - 全屏播放页位于本宿主之外，展开时自动覆盖双栏。
 */
@Composable
fun SonifyAdaptiveSidebarHost(
    state: SonifyAdaptiveSidebarState,
    enabled: Boolean,
    contentBackdrop: LayerBackdrop,
    topBar: @Composable (availableWidth: Dp) -> Unit,
    sidebar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    tabsBackdrop: Backdrop = contentBackdrop,
    activeCleanBackdrop: LayerBackdrop? = null,
    pageBackground: () -> Color = { Color.Transparent },
    fallbackRecordEpoch: () -> Int = { 0 },
    freezeExtensionBackdrop: () -> Boolean = { false },
    showTopBar: Boolean = true,
    hideSidebar: Boolean = !showTopBar,
    sidebarWidth: Dp = Dp.Unspecified,
    extendContentUnderSidebar: Boolean = true,
    occluded: () -> Boolean = { false },
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        LaunchedEffect(state) {
            state.insetReader = { 0 }
            state.morphingReader = { false }
            state.tabBarBounds.value = null
        }
        CompositionLocalProvider(
            LocalSonifyTopTabBarActive provides false,
            LocalSonifySidebarInsetPx provides { 0 },
            LocalSonifyStablePaneWidthDp provides Dp.Unspecified,
            LocalSonifySidebarMorphing provides { false },
            LocalSonifyFullPaneWidthPx provides 0,
        ) {
            Box(modifier.fillMaxSize(), content = content)
        }
        return
    }

    val open = !hideSidebar && state.sidebarExpanded
    val coordinator = remember(state) { SonifyAdaptiveSidebarCoordinator(open) }
    val native = coordinator.motion
    coordinator.usesTabMorph = showTopBar && !hideSidebar

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val direction = LocalLayoutDirection.current
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val availableWidthDp = if (viewport.width > 0) {
        with(density) { viewport.width.toDp().value }
    } else {
        configuration.screenWidthDp.toFloat()
    }
    val availableHeightDp = if (viewport.height > 0) {
        with(density) { viewport.height.toDp().value }
    } else {
        configuration.screenHeightDp.toFloat()
    }
    val resolvedSidebarWidth = if (sidebarWidth.isSpecified) {
        sidebarWidth
    } else {
        sonifyAdaptiveSidebarWidth(availableWidthDp, availableHeightDp)
    }
    val panePixels = with(density) { resolvedSidebarWidth.roundToPx() }.coerceIn(0, viewport.width)
    val sideFrame = if (direction == LayoutDirection.Ltr) {
        Rect(0f, 0f, panePixels.toFloat(), viewport.height.toFloat())
    } else {
        Rect((viewport.width - panePixels).toFloat(), 0f, viewport.width.toFloat(), viewport.height.toFloat())
    }
    val tabsFrame = coordinator.measuredTabsBounds
    LaunchedEffect(open, hideSidebar, tabsFrame, sideFrame, density.density) {
        if (hideSidebar) {
            native.snapTo(false)
        } else if (tabsFrame != null && sideFrame.width > 0f && sideFrame.height > 0f) {
            native.updateGeometry(tabsFrame, sideFrame, density.density)
            native.retarget(open)
        } else if (open && !native.expanded && sideFrame.width > 0f && sideFrame.height > 0f) {
            native.snapTo(true)
        }
    }
    LaunchedEffect(native.running) {
        if (!native.running) return@LaunchedEffect
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        var previous = 0L
        while (native.running) {
            withFrameNanos { now ->
                val dt = if (previous == 0L) 0f else (now - previous) / 1e9f / scale.coerceAtLeast(0.01f)
                previous = now
                native.advance(dt, scale == 0f)
            }
        }
    }

    val placement = remember { SonifySidebarPlacement() }
    val insetProvider: () -> Int = remember(native, placement) {
        {
            val p = native.contentInsetProgress
            if (placement.overlays) 0 else (placement.width * p).roundToInt()
        }
    }
    val morphingProvider: () -> Boolean = remember(native) { { native.running } }
    DisposableEffect(state, insetProvider, morphingProvider) {
        state.insetReader = insetProvider
        state.morphingReader = morphingProvider
        onDispose {
            state.insetReader = { 0 }
            state.morphingReader = { false }
            state.tabBarBounds.value = null
        }
    }

    val contentBoundsInWindow = remember(coordinator, insetProvider, direction, viewport) {
        {
            val origin = coordinator.hostOrigin
            val inset = insetProvider()
            if (direction == LayoutDirection.Ltr) {
                Rect(origin.x + inset, origin.y, origin.x + viewport.width, origin.y + viewport.height)
            } else {
                Rect(origin.x, origin.y, origin.x + viewport.width - inset, origin.y + viewport.height)
            }
        }
    }

    val hostCoordinatesHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val hostCoordinatesProvider = remember(hostCoordinatesHolder) { { hostCoordinatesHolder[0] } }
    val extensionSource = if (extendContentUnderSidebar) {
        rememberSonifyExtensionSourceBackdrop(
            fallback = contentBackdrop,
            activeCleanSource = activeCleanBackdrop,
            hostCoordinatesProvider = hostCoordinatesProvider,
            pageBackground = pageBackground,
            fallbackRecordEpoch = fallbackRecordEpoch,
            contentInsetPx = insetProvider,
            isLtr = direction == LayoutDirection.Ltr,
            freezeBackdrop = freezeExtensionBackdrop,
            isMorphing = morphingProvider,
        )
    } else {
        tabsBackdrop
    }
    val sidebarBackdrop = if (extendContentUnderSidebar) {
        rememberSidebarBackgroundExtensionBackdrop(
            source = extensionSource,
            contentBoundsInWindow = contentBoundsInWindow,
            consumerBoundsInWindow = { sideFrame.translate(coordinator.hostOrigin) },
            isLeftEdge = direction == LayoutDirection.Ltr,
        )
    } else {
        tabsBackdrop
    }
    val morphSidebarBackdrop = if (extendContentUnderSidebar) {
        rememberSidebarBackgroundExtensionBackdrop(
            source = extensionSource,
            contentBoundsInWindow = contentBoundsInWindow,
            consumerBoundsInWindow = { native.bounds.translate(coordinator.hostOrigin) },
            isLeftEdge = direction == LayoutDirection.Ltr,
        )
    } else {
        tabsBackdrop
    }
    // 变形动画期（native.running）保持原版 LocalGlassAppearance（绝不切 reduceTransparency = true），
    // 避免折叠圆钮 GlasmioIconButton 退化成直角方块及首尾帧全量着色器重建尖峰；
    // 隐藏侧栏底板仍传静态 morphHiddenSidebarBackdrop 省去后台冗余延展采样。
    val morphHiddenSidebarBackdrop = rememberCanvasBackdrop(LocalGlassColors.current.elevatedBackground)
    val baseGlassAppearance = LocalGlassAppearance.current

    val topBandTabsBackdrop = rememberSonifyTopBandBackdrop(
        fallback = contentBackdrop,
        activeCleanSource = activeCleanBackdrop,
        fallbackRecordEpoch = fallbackRecordEpoch,
    )

    var sidebarLayer by remember { mutableStateOf<GraphicsLayer?>(null) }
    var sidebarLayerSize by remember { mutableStateOf(IntSize.Zero) }
    val onSidebarContentPreview = remember {
        { layer: GraphicsLayer, size: IntSize ->
            sidebarLayer = layer
            sidebarLayerSize = size
        }
    }
    val focusManager = LocalFocusManager.current
    var sidebarHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (!open && sidebarHasFocus) focusManager.clearFocus()
    }

    val isOverlayTarget = viewport.width > 0 && (viewport.width - panePixels) < with(density) { 320.dp.roundToPx() }
    val stablePaneWidthDp = if (viewport.width > 0) {
        val targetInsetPx = if (open && !isOverlayTarget) panePixels else 0
        with(density) { (viewport.width - targetInsetPx).coerceAtLeast(1).toDp() }
    } else {
        Dp.Unspecified
    }
    val topTabBarActive = showTopBar && !(native.expanded && !native.running)
    val availableTopBarWidth = (availableWidthDp.dp - 156.dp).coerceIn(220.dp, 560.dp)

    CompositionLocalProvider(
        LocalSonifyTopTabBarActive provides topTabBarActive,
        LocalSonifySidebarInsetPx provides insetProvider,
        LocalSonifyStablePaneWidthDp provides stablePaneWidthDp,
        LocalSonifySidebarMorphing provides morphingProvider,
        LocalSonifyFullPaneWidthPx provides viewport.width,
    ) {
        Layout(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds()
                .testTag("SonifyAdaptiveSidebarHost")
                .onSizeChanged { viewport = it }
                .onGloballyPositioned {
                    hostCoordinatesHolder[0] = it
                    val pos = it.positionInWindow()
                    if (coordinator.hostOrigin != pos) {
                        coordinator.hostOrigin = pos
                    }
                },
            content = {
                // Child 0: Main body (NavPageVisual, full-window backdrop with content shifted by insetProvider)
                Box(Modifier.fillMaxSize(), content = content)

                // Child 1: Top-centered GlasmioTabBar capsule (kept mounted as morph endpoint even while hidden)
                // GlasmioTabBar 仅渲染左侧 sidebar.left 与右侧 magnifyingglass 两个图标（其余 Tab 为纯文字），
                // 不套 ProvideSonifyNavigationIcons，1:1 使用 Glasmio 原生 SFCompose 搜索图标与 17dp inkHeight。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 5.dp)
                        .height(48.dp)
                        // 仅在侧栏完全展开落定（!native.running）时跳过不可见的顶栏胶囊 9 层玻璃绘制；
                        // 形变期（native.running == true）全程保持正常绘制，确保双向模糊预览 100% 完整。
                        .drawWithContent {
                            if (!(native.expanded && !native.running)) {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            if (occluded() || !showTopBar) alpha = 0f
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!hideSidebar && (showTopBar || native.running)) {
                        GlasmioBackdropProvider(if (native.running) morphHiddenSidebarBackdrop else topBandTabsBackdrop) {
                            CompositionLocalProvider(
                                LocalGlasmioTabBarPresentation provides coordinator.tabPresentation,
                            ) {
                                topBar(availableTopBarWidth)
                            }
                        }
                    }
                }

                // Child 2: Scrim for overlay mode (when remaining width < 320dp)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.2f))
                        .graphicsLayer { alpha = native.contentInsetProgress }
                        .then(
                            if (open) {
                                Modifier.clickable(interactionSource = null, indication = null) {
                                    state.sidebarExpanded = false
                                }
                            } else {
                                Modifier.clearAndSetSemantics {}
                            },
                        ),
                )

                // Child 3: GlasmioSidebar column
                val blocked = native.running || native.expanded != open
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag("SonifyGlasmioSidebar")
                        .pointerInput(blocked) {
                            if (blocked) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .focusProperties { onEnter = { if (blocked) cancelFocusChange() } }
                        .onFocusChanged { sidebarHasFocus = it.hasFocus }
                        .focusGroup()
                        .then(
                            if (native.expanded && !blocked) Modifier else Modifier.clearAndSetSemantics {},
                        ),
                ) {
                    ProvideSonifyNavigationIcons {
                        SonifyGlasmioSidebar(
                            backdrop = if (native.running) morphHiddenSidebarBackdrop else sidebarBackdrop,
                            backgroundAlpha = { if (native.running) 0f else 1f },
                            pressResetKey = native.running to native.expanded,
                            onContentPreview = if (native.running) onSidebarContentPreview else null,
                            drawContentInPlace = !native.running,
                        ) {
                            sidebar()
                        }
                    }
                }

                // Child 4: Morph backplate + cross-blurring content previews
                Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                    if (!hideSidebar && native.running && !occluded()) {
                        SonifySidebarMorphSurface(
                            backdrop = extensionSource,
                            bounds = { native.bounds },
                            cornerRadius = { native.cornerRadius },
                            sidebarMaterialProgress = { native.materialProgress },
                            // 1:1 对齐 Glasmio Demo：形变全程挂载 morphSidebarBackdrop，
                            // 让右侧内容镜像随侧栏展开自然渐现，彻底消除动画结束瞬间突然闪现的跳变。
                            sidebarBackdrop = morphSidebarBackdrop,
                            tabsColors = coordinator.tabsColors ?: LocalGlassColors.current,
                            tabsAppearance = coordinator.tabsAppearance ?: baseGlassAppearance,
                        )
                        SonifyTabSidebarContentPreview(
                            layer = { coordinator.tabsLayer },
                            endpointSize = { coordinator.tabsLayerSize },
                            bounds = { native.bounds },
                            cornerRadius = { native.cornerRadius },
                            progress = { native.tabsPreviewProgress },
                        )
                        SonifyTabSidebarContentPreview(
                            layer = { sidebarLayer },
                            endpointSize = { sidebarLayerSize },
                            bounds = { native.bounds },
                            cornerRadius = { native.cornerRadius },
                            progress = { native.sidebarPreviewProgress },
                        )
                    }
                }

                BackHandler(open && placement.overlays) {
                    state.sidebarExpanded = false
                }
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val windowWidthDp = with(density) { width.toDp().value }
            val windowHeightDp = with(density) { height.toDp().value }
            val paneWidth = with(density) {
                (if (sidebarWidth.isSpecified) {
                    sidebarWidth
                } else {
                    sonifyAdaptiveSidebarWidth(windowWidthDp, windowHeightDp)
                }).roundToPx()
            }.coerceIn(0, width)
            val overlay = width - paneWidth < 320.dp.roundToPx()
            placement.width = paneWidth
            placement.overlays = overlay
            // 仅窄窗浮层模式需要按进度控制暗幕尺寸；平板常规分栏（overlay == false）不订阅
            // contentInsetProgress，避免宿主根 Layout 120Hz 每帧重测全部 5 棵子树。
            val p = if (overlay) native.contentInsetProgress else 0f

            val body = measurables[0].measure(Constraints.fixed(width, height))
            val topTabs = measurables[1].measure(
                Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = height),
            )
            val scrim = measurables[2].measure(Constraints.fixed(if (overlay && p > 0f) width else 0, height))
            val primary = measurables[3].measure(Constraints.fixed(paneWidth, height))
            val morph = measurables[4].measure(Constraints.fixed(width, height))
            layout(width, height) {
                body.placeRelative(0, 0)
                topTabs.placeRelative(0, 0)
                if (overlay && p > 0f) scrim.placeRelative(0, 0)
                if (native.expanded || native.running) primary.placeRelative(0, 0)
                morph.place(0, 0)
            }
        }
    }
}

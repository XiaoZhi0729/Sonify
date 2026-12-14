package yos.music.player.ui.navigation.cirro

import android.os.Trace
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import com.kyant.shapes.RoundedRectangularShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.atan2

private const val PageContentRevealFraction = 0.3f

internal class NavigationCallerVisibility {
    var owner: NavigationCallerSnapshot? by mutableStateOf(null)
    var coordinates: LayoutCoordinates? by mutableStateOf(null)
    var boundsInHost: Rect? by mutableStateOf(null)
    var visibleBoundsInHost: Rect? by mutableStateOf(null)

    fun updateCoordinates(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        owner?.let {
            boundsInHost = it.boundsInHost(coordinates)
            visibleBoundsInHost = it.visibleBoundsInHost(coordinates)
        }
    }
}

internal val LocalNavigationCallers =
    staticCompositionLocalOf<MutableMap<Any, NavigationCallerVisibility>?> { null }

/**
 * 1:1 移植自 Cirro (`com.nevoit.material.navigation.NavigationCaller`)。
 */
@Stable
class NavigationCaller internal constructor(
    internal val layer: GraphicsLayer,
    internal val corners: CirroCornerSpec,
    internal val backgroundColor: Color,
    internal val visibility: NavigationCallerVisibility,
    internal val enabled: Boolean,
    internal val sidebarMorphing: () -> Boolean = { false },
) {
    internal val morphClipShape: Shape = corners.shapeOverride
        ?: androidx.compose.foundation.shape.RoundedCornerShape(
            topStart = corners.topStart,
            topEnd = corners.topEnd,
            bottomEnd = corners.bottomEnd,
            bottomStart = corners.bottomStart,
        )
    internal var coordinates: LayoutCoordinates? = null
    internal var isCapturing by mutableStateOf(false)

    /** 当前卡片是否已被转场快照接管（原卡片隐身期间为 true，可供叠加按钮同步隐身防残影）。 */
    val isTakenOver: Boolean
        get() = visibility.owner != null

    /** 当前卡片是否处于抓拍或转场接管期（用于立刻抑制外层按压形变，防坐标与矩阵被污染）。 */
    val isBusy: Boolean
        get() = isTakenOver || isCapturing

    /**
     * 0ms 瞬时同步抓拍：直接将卡片当前离屏图层录制为独立显示列表，零 GPU 回读阻塞，
     * 保证点击卡片或并行切换时首帧立刻起跑；随后可由宿主异步调用 [NavigationCallerSnapshot.bakeStaticBitmap]
     * 将其固化为静态位图以抵御后续 Lazy 列表回收。
     */
    internal fun captureImmediate(
        host: LayoutCoordinates?,
        graphicsContext: GraphicsContext,
        density: Density,
        direction: LayoutDirection,
    ): NavigationCallerSnapshot? {
        if (!enabled) return null
        val source = coordinates?.takeIf { it.isAttached } ?: return null
        if (host?.isAttached != true || layer.size == IntSize.Zero) return null
        val rawBounds = host.localBoundingBoxOf(source, clipBounds = false)
        if (rawBounds.isEmpty) return null
        val unscaledSize = source.size.toSize().takeIf { it.width > 0f && it.height > 0f }
            ?: rawBounds.size
        val bounds = normalizeCallerCaptureBounds(rawBounds, unscaledSize)
        val recording = graphicsContext.createGraphicsLayer()
        // 卡片展开期间会把 sourceLayer 从小方卡等比放大至全屏（平板可达 2800x2800）。
        // 显式使用 Offscreen 在原生卡片尺寸一次性光栅化到 GPU 纹理，避免 Auto 模式下每帧
        // 放大重放 ShadowImage 路径与描边，消除转场期数十次巨型 CPU SW Mask 光栅化与上传。
        recording.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        recording.record(density, direction, layer.size) {
            drawLayer(layer)
        }
        return NavigationCallerSnapshot(this, bounds, unscaledSize, recording, graphicsContext, host)
    }

    internal suspend fun capture(
        host: LayoutCoordinates?,
        graphicsContext: GraphicsContext,
        density: Density,
        direction: LayoutDirection,
    ): NavigationCallerSnapshot? {
        if (!enabled) return null
        val source = coordinates?.takeIf { it.isAttached } ?: return null
        if (host?.isAttached != true || layer.size == IntSize.Zero) return null
        val rawBounds = host.localBoundingBoxOf(source, clipBounds = false)
        if (rawBounds.isEmpty) return null
        val unscaledSize = source.size.toSize().takeIf { it.width > 0f && it.height > 0f }
            ?: rawBounds.size
        val bounds = normalizeCallerCaptureBounds(rawBounds, unscaledSize)
        // 固化成静态 ImageBitmap 再录进独立 GraphicsLayer：防止父页退出组合后显示列表子图层失效。
        val image = layer.toImageBitmap()
        val recording = graphicsContext.createGraphicsLayer()
        recording.record(
            density,
            direction,
            IntSize(image.width, image.height),
        ) { drawImage(image) }
        return NavigationCallerSnapshot(this, bounds, unscaledSize, recording, graphicsContext, host)
    }
}

@Composable
fun rememberNavigationCaller(
    cornerRadius: Dp,
    backgroundColor: Color = Color.Transparent,
    key: Any,
): NavigationCaller {
    val corners = remember(cornerRadius) { CirroCornerSpec(cornerRadius) }
    return rememberNavigationCaller(corners = corners, backgroundColor = backgroundColor, key = key)
}

@Composable
fun rememberNavigationCaller(
    shape: RoundedRectangularShape,
    backgroundColor: Color = Color.Transparent,
    key: Any,
): NavigationCaller {
    val corners = remember(shape) { CirroCornerSpec(shape) }
    return rememberNavigationCaller(corners = corners, backgroundColor = backgroundColor, key = key)
}

@Composable
internal fun rememberNavigationCaller(
    corners: CirroCornerSpec,
    backgroundColor: Color,
    key: Any,
): NavigationCaller {
    val layer = rememberGraphicsLayer()
    val enabled = LocalContinuousTransitionsEnabled.current
    val callers = LocalNavigationCallers.current
    val sidebarMorphing = yos.music.player.ui.widgets.basic.LocalSonifySidebarMorphing.current
    // 父页被盖住离屏后重建时，必须继承原 key 对应的接管状态，否则返回期间原卡会闪现重影。
    val visibility = if (callers != null) {
        callers.getOrPut(key) { NavigationCallerVisibility() }
    } else {
        remember(key) { NavigationCallerVisibility() }
    }
    return remember(layer, corners, backgroundColor, visibility, enabled, sidebarMorphing) {
        NavigationCaller(layer, corners, backgroundColor, visibility, enabled, sidebarMorphing)
    }
}

private data class NavigationCallerCoordinatesElement(val caller: NavigationCaller) :
    ModifierNodeElement<NavigationCallerCoordinatesNode>() {
    override fun create() = NavigationCallerCoordinatesNode(caller)
    override fun update(node: NavigationCallerCoordinatesNode) = node.update(caller)
    override fun InspectorInfo.inspectableProperties() {
        name = "navigationCallerCoordinates"
    }
}

private class NavigationCallerCoordinatesNode(var caller: NavigationCaller) :
    Modifier.Node(), GlobalPositionAwareModifierNode, UnplacedAwareModifierNode {
    private var coordinates: LayoutCoordinates? = null

    fun update(caller: NavigationCaller) {
        val current = coordinates
        clear()
        this.caller = caller
        current?.takeIf { it.isAttached }?.let(::onGloballyPositioned)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        caller.coordinates = coordinates
        caller.visibility.updateCoordinates(coordinates)
    }

    // Lazy 列表/网格滑出视口后节点可能仍 attached，但已不再 place，必须及时清空坐标。
    override fun onUnplaced() = clear()
    override fun onDetach() = clear()

    private fun clear() {
        if (caller.visibility.coordinates === coordinates) {
            caller.visibility.coordinates = null
            caller.visibility.visibleBoundsInHost = null
        }
        if (caller.coordinates === coordinates) caller.coordinates = null
        coordinates = null
    }
}

/**
 * 1:1 移植自 Cirro `Modifier.navigationCaller(caller)`：
 * 录制卡片内容至独立 `GraphicsLayer`、应用 G3 连续曲率圆角遮罩，并在动画接管期间自动隐身原卡。
 */
fun Modifier.navigationCaller(caller: NavigationCaller): Modifier =
    then(NavigationCallerCoordinatesElement(caller))
        .graphicsLayer {
            // 1. 稳态/滚动/转场期：Offscreen + 预烘焙 G3 Alpha8 四角遮罩（cirroCornerMaskClipInLayer），
            //    保持 100% 真实 Apple G3 连续曲率平滑圆角且零 SW Path Mask 阻塞；
            // 2. 平板侧栏形变期（卡片逐帧跟手缩放）：临时切到 Auto + 硬件 Outline.setRoundRect，
            //    彻底避免 18~24 张卡片随 1px 尺寸变化每帧重建离屏 FBO 与重录 caller.layer，
            //    形变落定首帧无缝恢复 G3 连续圆角 Offscreen 缓存。
            val morphing = caller.visibility.owner == null && caller.sidebarMorphing()
            if (morphing) {
                compositingStrategy = CompositingStrategy.Auto
                clip = true
                shape = caller.morphClipShape
            } else if (caller.visibility.owner == null) {
                compositingStrategy = CompositingStrategy.Offscreen
                clip = false
                shape = RectangleShape
            } else {
                compositingStrategy = CompositingStrategy.Auto
                clip = false
                shape = RectangleShape
            }
        }
        .cirroCornerMaskClipInLayer(
            corners = caller.corners,
            enabled = { caller.visibility.owner == null && !caller.sidebarMorphing() },
        )
        .drawWithContent {
            val owner = caller.visibility.owner
            if (owner == null) {
                if (!caller.enabled || caller.sidebarMorphing()) {
                    drawContent()
                    return@drawWithContent
                }
                caller.layer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(caller.layer)
            }
        }
        .drawBehind {
            if (caller.backgroundColor.alpha > 0f) drawRect(caller.backgroundColor)
        }

private const val MinMotionFraction = -0.015f

internal fun boundedReturnDecay(progress: Float, startProgress: Float): Float =
    if (startProgress > 1e-4f) (progress / startProgress).coerceIn(0f, 1f) else 0f

internal fun boundedOpenDecay(progress: Float, startProgress: Float): Float {
    val remaining = 1f - startProgress
    return if (remaining > 1e-4f) ((1f - progress) / remaining).coerceIn(0f, 1f) else 0f
}

internal fun dampOpposingVelocityNearBoundary(
    value: Float,
    target: Float,
    velocity: Float,
    zone: Float = 0.15f,
): Float {
    if (zone <= 0f || !velocity.isFinite()) return 0f
    return when {
        target >= 1f && velocity < 0f && value < zone ->
            velocity * (value / zone).coerceIn(0f, 1f)
        target <= 0f && velocity > 0f && value > 1f - zone ->
            velocity * ((1f - value) / zone).coerceIn(0f, 1f)
        else -> velocity
    }
}

internal fun normalizeCallerCaptureBounds(rawBounds: Rect, unscaledSize: Size): Rect {
    if (rawBounds.isEmpty || unscaledSize.width <= 0f || unscaledSize.height <= 0f) return rawBounds
    val sx = rawBounds.width / unscaledSize.width
    val sy = rawBounds.height / unscaledSize.height
    if (!sx.isFinite() || !sy.isFinite() || sx <= 0f || sy <= 0f) return rawBounds
    val ratioDiff = abs(sx - sy) / maxOf(sx, sy)
    if (ratioDiff <= 0.005f) return rawBounds
    val uniformScale = (sx + sy) * 0.5f
    val halfW = unscaledSize.width * uniformScale * 0.5f
    val halfH = unscaledSize.height * uniformScale * 0.5f
    val center = rawBounds.center
    return Rect(
        left = center.x - halfW,
        top = center.y - halfH,
        right = center.x + halfW,
        bottom = center.y + halfH,
    )
}

/**
 * 纯几何连续性状态机（独立于 Android GraphicsLayer / LayoutCoordinates，便于 JVM 单测全量覆盖）。
 *
 * 核心不变量：
 * 1. 所有衰减权重严格钳制在 `[0, 1]`，任意贴边打断（如 `progress = 0.01` 早退或 `0.99` 早重开）
 *    绝不出现除法奇点爆炸；
 * 2. `beginReturn` / `enterFollow` / `resumeOpen` 每次切换模式前先采集当前真实四边
 *    （含 `presentation` 的实时缩放），使模式切换瞬间的 `(left, top, right, bottom)` 零跳变；
 * 3. 关闭回落时目标尺寸取实时卡片尺寸（回退 `unscaledSize`），消除底页 `0.92x` 缩放态抓拍导致的永久缩水。
 */
internal class NavigationCallerGeometry(
    val bounds: Rect,
    val unscaledSize: Size = bounds.size,
) {
    private var origin by mutableStateOf(bounds.topLeft)
    private var openBaseSize by mutableStateOf(bounds.size)
    private var openPosCorrection = Offset.Zero
    private var openPosStartProgress = 0f
    private var openWidthCorrection = 0f
    private var openWidthStartProgress = 0f
    private var openBottomCorrection = 0f
    private var openBottomStartProgress = 0f

    private var returnOrigin by mutableStateOf<Offset?>(null)
    private var returnTargetBaseSize = unscaledSize
    private var returnPosCorrection = Offset.Zero
    private var returnPosStartProgress = 1f
    private var returnWidthCorrection = 0f
    private var returnWidthStartProgress = 1f
    private var returnBottomCorrection = 0f
    private var returnBottomStartProgress = 1f

    private var followTargetBounds by mutableStateOf<Rect?>(null)
    private var followScaleProgress = 0f
    private var followClipProgress = 0f
    private var followWidthCorrection = 0f
    private var followBottomCorrection = 0f

    val isReturning: Boolean get() = returnOrigin != null
    val isFollowing: Boolean get() = followTargetBounds != null
    val frozenFollowTopLeft: Offset? get() = followTargetBounds?.topLeft

    fun animatedPosition(progress: Float, livePosition: Offset): Offset {
        val fraction = progress.coerceIn(MinMotionFraction, 1f)
        val anchor = returnOrigin
        if (anchor != null) {
            val posNow = followTargetBounds?.topLeft ?: livePosition
            val follow = posNow - anchor
            val decay = boundedReturnDecay(fraction, returnPosStartProgress)
            return origin * (1f - fraction) + follow + returnPosCorrection * decay
        }
        val decay = boundedOpenDecay(fraction, openPosStartProgress)
        return origin * (1f - fraction) + openPosCorrection * decay
    }

    fun revealWidth(pageSize: Size, scaleProgress: Float): Float {
        val s = scaleProgress.coerceIn(MinMotionFraction, 1f)
        val followBounds = followTargetBounds
        if (followBounds != null) {
            val decay = boundedReturnDecay(s, followScaleProgress)
            return (lerp(followBounds.width, pageSize.width, s) + followWidthCorrection * decay)
                .coerceAtLeast(1f)
        }
        if (returnOrigin != null) {
            val decay = boundedReturnDecay(s, returnWidthStartProgress)
            return (lerp(returnTargetBaseSize.width, pageSize.width, s) + returnWidthCorrection * decay)
                .coerceAtLeast(1f)
        }
        val decay = boundedOpenDecay(s, openWidthStartProgress)
        return (lerp(openBaseSize.width, pageSize.width, s) + openWidthCorrection * decay)
            .coerceAtLeast(1f)
    }

    fun revealBottom(pageSize: Size, clipProgress: Float, livePosition: Offset): Float {
        val c = clipProgress.coerceIn(0f, 1f)
        val followBounds = followTargetBounds
        if (followBounds != null) {
            val ideal = followBounds.top * (1f - c) + lerp(followBounds.height, pageSize.height, c)
            val decay = boundedReturnDecay(c, followClipProgress)
            return ideal + followBottomCorrection * decay
        }
        val anchor = returnOrigin
        if (anchor != null) {
            val followY = livePosition.y - anchor.y
            val ideal = anchor.y * (1f - c) + followY + lerp(returnTargetBaseSize.height, pageSize.height, c)
            val decay = boundedReturnDecay(c, returnBottomStartProgress)
            return ideal + returnBottomCorrection * decay
        }
        val ideal = origin.y * (1f - c) + lerp(openBaseSize.height, pageSize.height, c)
        val decay = boundedOpenDecay(c, openBottomStartProgress)
        return ideal + openBottomCorrection * decay
    }

    fun revealRect(
        pageSize: Size,
        progress: Float,
        scaleProgress: Float,
        clipProgress: Float,
        livePosition: Offset,
    ): Rect {
        val topLeft = animatedPosition(progress, livePosition)
        val width = revealWidth(pageSize, scaleProgress)
        val bottom = revealBottom(pageSize, clipProgress, livePosition)
        return Rect(
            left = topLeft.x,
            top = topLeft.y,
            right = topLeft.x + width,
            bottom = maxOf(bottom, topLeft.y + 1f),
        )
    }

    fun beginReturn(
        progress: Float,
        scaleProgress: Float,
        clipProgress: Float,
        pageSize: Size,
        livePosition: Offset,
        liveTargetSize: Size?,
    ) {
        if (returnOrigin != null) return
        val currentRect = revealRect(pageSize, progress, scaleProgress, clipProgress, livePosition)
        val targetSize = liveTargetSize?.takeIf { it.width > 0f && it.height > 0f } ?: unscaledSize
        val p0 = progress.coerceIn(0f, 1f)
        val s0 = scaleProgress.coerceIn(0f, 1f)
        val c0 = clipProgress.coerceIn(0f, 1f)

        origin = livePosition
        returnTargetBaseSize = targetSize
        returnPosStartProgress = p0
        returnPosCorrection = currentRect.topLeft - livePosition * (1f - p0)
        returnWidthStartProgress = s0
        returnWidthCorrection = currentRect.width - lerp(targetSize.width, pageSize.width, s0)
        returnBottomStartProgress = c0
        val idealBottom = livePosition.y * (1f - c0) + lerp(targetSize.height, pageSize.height, c0)
        returnBottomCorrection = currentRect.bottom - idealBottom

        openPosCorrection = Offset.Zero
        openPosStartProgress = 0f
        openWidthCorrection = 0f
        openWidthStartProgress = 0f
        openBottomCorrection = 0f
        openBottomStartProgress = 0f

        followTargetBounds = null
        followScaleProgress = 0f
        followClipProgress = 0f
        followWidthCorrection = 0f
        followBottomCorrection = 0f

        returnOrigin = livePosition
    }

    fun enterFollow(
        targetBounds: Rect,
        scaleProgress: Float,
        clipProgress: Float,
        pageSize: Size,
    ) {
        if (followTargetBounds != null || returnOrigin == null) return
        val currentWidth = revealWidth(pageSize, scaleProgress)
        val currentBottom = revealBottom(pageSize, clipProgress, targetBounds.topLeft)
        val s0 = scaleProgress.coerceIn(0f, 1f)
        val c0 = clipProgress.coerceIn(0f, 1f)

        followScaleProgress = s0
        followWidthCorrection = currentWidth - lerp(targetBounds.width, pageSize.width, s0)
        followClipProgress = c0
        val idealBottom = targetBounds.top * (1f - c0) + lerp(targetBounds.height, pageSize.height, c0)
        followBottomCorrection = currentBottom - idealBottom
        followTargetBounds = targetBounds
    }

    fun clearFollow() {
        followTargetBounds = null
        followScaleProgress = 0f
        followClipProgress = 0f
        followWidthCorrection = 0f
        followBottomCorrection = 0f
    }

    fun resumeOpen(
        progress: Float,
        scaleProgress: Float,
        clipProgress: Float,
        pageSize: Size,
        livePosition: Offset,
        liveTargetSize: Size?,
        presentation: NavigationCallerPresentation? = null,
    ) {
        if (returnOrigin == null) return
        val currentRect = revealRect(pageSize, progress, scaleProgress, clipProgress, livePosition)
        val renderedTopLeft = presentation?.position ?: currentRect.topLeft
        val renderedScaleX = presentation?.scaleX?.let { abs(it) }?.takeIf { it.isFinite() && it > 0.01f } ?: 1f
        val renderedScaleY = presentation?.scaleY?.let { abs(it) }?.takeIf { it.isFinite() && it > 0.01f } ?: 1f
        val renderedWidth = (currentRect.width * renderedScaleX).coerceAtLeast(1f)
        val renderedBottom = renderedTopLeft.y + (currentRect.height * renderedScaleY).coerceAtLeast(1f)

        val baseSize = liveTargetSize?.takeIf { it.width > 0f && it.height > 0f } ?: unscaledSize
        val p0 = progress.coerceIn(0f, 1f)
        val s0 = scaleProgress.coerceIn(0f, 1f)
        val c0 = clipProgress.coerceIn(0f, 1f)

        origin = livePosition
        openBaseSize = baseSize
        openPosStartProgress = p0
        openPosCorrection = renderedTopLeft - livePosition * (1f - p0)
        openWidthStartProgress = s0
        openWidthCorrection = renderedWidth - lerp(baseSize.width, pageSize.width, s0)
        openBottomStartProgress = c0
        val idealBottom = livePosition.y * (1f - c0) + lerp(baseSize.height, pageSize.height, c0)
        openBottomCorrection = renderedBottom - idealBottom

        returnOrigin = null
        returnPosCorrection = Offset.Zero
        returnPosStartProgress = 1f
        returnWidthCorrection = 0f
        returnWidthStartProgress = 1f
        returnBottomCorrection = 0f
        returnBottomStartProgress = 1f
        clearFollow()
    }
}

internal class NavigationCallerSnapshot(
    val caller: NavigationCaller,
    val bounds: Rect,
    val unscaledSize: Size,
    val layer: GraphicsLayer,
    private val graphicsContext: GraphicsContext,
    private val host: LayoutCoordinates,
) {
    internal val geometry = NavigationCallerGeometry(bounds, unscaledSize)
    private var following by mutableStateOf<NavigationCallerFollowing?>(null)
    private val callerToHost = Matrix()
    private var disposed = false
    private var bakedStaticBitmap = false

    internal val followsCaller: Boolean get() = following != null

    internal fun resolvedPageSize(pageSize: Size): Size =
        if (pageSize.width > 0f && pageSize.height > 0f) {
            pageSize
        } else if (host.isAttached && host.size.width > 0 && host.size.height > 0) {
            host.size.toSize()
        } else {
            bounds.size
        }

    internal fun boundsInHost(coordinates: LayoutCoordinates): Rect? =
        if (host.isAttached && coordinates.isAttached) {
            host.localBoundingBoxOf(coordinates, clipBounds = false)
        } else null

    private fun currentPosition(): Offset {
        val lastBounds = caller.visibility.boundsInHost
        geometry.frozenFollowTopLeft?.let { return it }
        return caller.visibility.coordinates?.let(::boundsInHost)?.topLeft
            ?: lastBounds?.topLeft
            ?: bounds.topLeft
    }

    private fun liveUnfrozenPosition(): Offset {
        val lastBounds = caller.visibility.boundsInHost
        return caller.visibility.coordinates?.let(::boundsInHost)?.topLeft
            ?: lastBounds?.topLeft
            ?: bounds.topLeft
    }

    private fun liveUnscaledSize(): Size =
        caller.visibility.coordinates?.takeIf { it.isAttached }?.size?.toSize()
            ?.takeIf { it.width > 0f && it.height > 0f }
            ?: unscaledSize

    /**
     * 后台异步将显示列表快照固化为静态位图：在展开弹簧落定后执行，不阻塞打开首帧与动画，
     * 同时确保源卡片后续被 Lazy 列表回收或父页离屏后快照依然永久有效。
     */
    internal suspend fun bakeStaticBitmap(density: Density, direction: LayoutDirection) {
        if (disposed || bakedStaticBitmap || caller.layer.size == IntSize.Zero) return
        val image = try {
            caller.layer.toImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return
        }
        if (disposed || image.width <= 0 || image.height <= 0) return
        layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
        layer.record(
            density,
            direction,
            IntSize(image.width, image.height),
        ) { drawImage(image) }
        bakedStaticBitmap = true
    }

    fun beginReturn(
        progress: Float,
        scaleProgress: Float = progress,
        clipProgress: Float = progress,
        pageSize: Size = Size.Zero,
    ) {
        geometry.beginReturn(
            progress = progress,
            scaleProgress = scaleProgress,
            clipProgress = clipProgress,
            pageSize = resolvedPageSize(pageSize),
            livePosition = liveUnfrozenPosition(),
            // 始终使用 1.0x 未缩放布局尺寸（对齐 Cirro-main 的 bounds.size），
            // 避免底页 0.92x 缩小态时发起返回导致终点缩水 8%、尾段提前截断跳变。
            liveTargetSize = liveUnscaledSize(),
        )
    }

    fun resumeOpen(
        progress: Float,
        scaleProgress: Float = progress,
        clipProgress: Float = progress,
        pageSize: Size = Size.Zero,
    ) {
        if (!geometry.isReturning) return
        val resolvedSize = resolvedPageSize(pageSize)
        val currentRect = geometry.revealRect(
            pageSize = resolvedSize,
            progress = progress,
            scaleProgress = scaleProgress,
            clipProgress = clipProgress,
            livePosition = currentPosition(),
        )
        val pres = presentation(currentRect.topLeft)
        geometry.resumeOpen(
            progress = progress,
            scaleProgress = scaleProgress,
            clipProgress = clipProgress,
            pageSize = resolvedSize,
            livePosition = liveUnfrozenPosition(),
            liveTargetSize = liveUnscaledSize(),
            presentation = pres,
        )
        following = null
    }

    fun takeOver() {
        caller.visibility.owner = this
        caller.visibility.coordinates?.takeIf { it.isAttached }?.let(caller.visibility::updateCoordinates)
    }

    fun release() {
        following = null
        geometry.clearFollow()
        if (caller.visibility.owner === this) caller.visibility.owner = null
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        release()
        graphicsContext.releaseGraphicsLayer(layer)
    }

    internal fun targetBounds(): Rect? =
        caller.visibility.coordinates?.takeIf { it.isAttached }?.let(::boundsInHost)

    internal fun visibleBoundsInHost(coordinates: LayoutCoordinates): Rect? {
        if (!host.isAttached || !coordinates.isAttached) return null
        return host.localBoundingBoxOf(coordinates, clipBounds = true)
            .intersect(Rect(Offset.Zero, host.size.toSize()))
            .takeUnless { it.isEmpty }
    }

    internal fun hasVisibleCaller(): Boolean {
        val coordinates = caller.visibility.coordinates?.takeIf { it.isAttached && host.isAttached }
            ?: return false
        return (caller.visibility.visibleBoundsInHost ?: visibleBoundsInHost(coordinates))?.isEmpty == false
    }

    internal fun followCaller(scaleProgress: Float, clipProgress: Float, pageSize: Size = Size.Zero) {
        if (following != null || !hasVisibleCaller() || !geometry.isReturning) return
        val coordinates = caller.visibility.coordinates?.takeIf { it.isAttached } ?: return
        val target = targetBounds()?.takeUnless { it.isEmpty } ?: return
        callerToHost.reset()
        host.transformFrom(coordinates, callerToHost)
        val inverse = Matrix(callerToHost.values.copyOf())
        inverse.invert()
        if (inverse.values.any { !it.isFinite() }) return
        Trace.beginSection("Navigation:followCaller")
        try {
            geometry.enterFollow(
                targetBounds = target,
                scaleProgress = scaleProgress,
                clipProgress = clipProgress,
                pageSize = resolvedPageSize(pageSize),
            )
            following = NavigationCallerFollowing(target, inverse)
        } finally {
            Trace.endSection()
        }
    }

    internal fun presentation(position: Offset): NavigationCallerPresentation? {
        val activeFollow = following ?: return null
        caller.visibility.coordinates?.takeIf { it.isAttached && host.isAttached }?.let {
            callerToHost.reset()
            host.transformFrom(it, callerToHost)
        }
        return navigationCallerPresentation(position, activeFollow.hostToCaller, callerToHost)
    }

    fun revealRect(
        size: Size,
        progress: Float,
        scaleProgress: Float,
        clipProgress: Float,
    ): Rect = geometry.revealRect(
        pageSize = resolvedPageSize(size),
        progress = progress,
        scaleProgress = scaleProgress,
        clipProgress = clipProgress,
        livePosition = currentPosition(),
    )
}

private class NavigationCallerFollowing(
    val bounds: Rect,
    val hostToCaller: Matrix,
)

internal class NavigationCallerPresentation(
    val position: Offset,
    val scaleX: Float,
    val scaleY: Float,
    val rotationZ: Float,
)

internal fun navigationCallerPresentation(
    position: Offset,
    hostToCaller: Matrix,
    callerToHost: Matrix,
): NavigationCallerPresentation {
    fun map(point: Offset) = callerToHost.map(hostToCaller.map(point))
    val origin = map(position)
    val horizontal = (map(position + Offset(1024f, 0f)) - origin) / 1024f
    val vertical = (map(position + Offset(0f, 1024f)) - origin) / 1024f
    val orientation = if (horizontal.x * vertical.y - horizontal.y * vertical.x < 0f) -1f else 1f
    val sx = horizontal.getDistance().takeIf { it.isFinite() && it > 0.01f } ?: 1f
    val sy = (vertical.getDistance() * orientation).takeIf { it.isFinite() && abs(it) > 0.01f } ?: 1f
    val rot = Math.toDegrees(atan2(horizontal.y, horizontal.x).toDouble()).toFloat()
        .takeIf { it.isFinite() } ?: 0f
    val safeOrigin = if (origin.x.isFinite() && origin.y.isFinite()) origin else position
    return NavigationCallerPresentation(safeOrigin, sx, sy, rot)
}

internal fun navigationCallerFrameSize(
    original: Size,
    target: Size,
    page: Size,
    progress: Float,
    followProgress: Float?,
): Size {
    val correction = if (followProgress != null && followProgress > 1e-4f) {
        (1f - followProgress) * (progress / followProgress).coerceIn(0f, 1f)
    } else 0f
    return Size(
        (lerp(target.width, page.width, progress) + (original.width - target.width) * correction).coerceAtLeast(1f),
        (lerp(target.height, page.height, progress) + (original.height - target.height) * correction).coerceAtLeast(1f),
    )
}

internal fun navigationCallerWithinFollowDistance(frame: Rect, target: Rect, distance: Float): Boolean =
    maxOf(
        abs(frame.left - target.left),
        abs(frame.top - target.top),
        abs(frame.right - target.right),
        abs(frame.bottom - target.bottom),
    ) <= minOf(target.width, target.height) * distance

private const val CallerRectClipBleedPx = 3f

@Immutable
internal data class CirroRectClipShape(
    val width: Float,
    val height: Float,
    val bleedPx: Float = 0f,
    val corners: CirroCornerRadii = CirroCornerRadii.Zero,
    val left: Float = 0f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = width.coerceAtLeast(0f)
        val h = height.coerceAtLeast(0f)
        if (w <= 0f || h <= 0f) return Outline.Rectangle(Rect.Zero)
        if (!corners.isZero) {
            return Outline.Rounded(
                RoundRect(
                    left = left,
                    top = 0f,
                    right = left + w,
                    bottom = h,
                    topLeftCornerRadius = CornerRadius(corners.topLeft),
                    topRightCornerRadius = CornerRadius(corners.topRight),
                    bottomRightCornerRadius = CornerRadius(corners.bottomRight),
                    bottomLeftCornerRadius = CornerRadius(corners.bottomLeft),
                )
            )
        }
        val b = bleedPx.coerceAtLeast(0f)
        return if (b > 0f) {
            Outline.Rectangle(Rect(left - b, -b, left + w + b, h + b))
        } else {
            Outline.Rectangle(Rect(left, 0f, left + w, h))
        }
    }
}

/**
 * 将「左右对称但不等角」（平板侧栏展开态 `topLeft == bottomLeft != topRight == bottomRight`）
 * 拆分为两层等角硬件 `Outline.setRoundRect` 的几何交集：
 * - LTR (`rL < rR`): `RoundRect(0, 0, W, H, rL) ∩ RoundRect(-rR, 0, W, H, rR)`
 * - RTL (`rR < rL`): `RoundRect(0, 0, W, H, rR) ∩ RoundRect(0, 0, W + rL, H, rL)`
 * 四个角曲率 100% 精确一致，同时每层均为 Android 硬件等角 RoundRect（0 CPU Path Mask 上传、0 SW Clip Mask）。
 */
internal fun splitSymmetricSideHardwareClip(
    width: Float,
    height: Float,
    corners: CirroCornerRadii,
): Pair<CirroRectClipShape, CirroRectClipShape?> {
    val eps = 0.25f
    val uniform = abs(corners.topLeft - corners.topRight) <= eps &&
        abs(corners.topLeft - corners.bottomRight) <= eps &&
        abs(corners.topLeft - corners.bottomLeft) <= eps
    if (uniform) {
        val r = corners.topLeft
        val uniformCorners = if (r <= 0.5f) CirroCornerRadii.Zero else CirroCornerRadii(r, r, r, r)
        return CirroRectClipShape(width = width, height = height, corners = uniformCorners) to null
    }
    val symmetricSides = abs(corners.topLeft - corners.bottomLeft) <= eps &&
        abs(corners.topRight - corners.bottomRight) <= eps
    if (symmetricSides) {
        val rL = corners.topLeft
        val rR = corners.topRight
        val rMax = maxOf(rL, rR)
        if (rL + rR <= width + eps && rMax * 2f <= height + eps) {
            return if (rL < rR) {
                val outerCorners = if (rL <= 0.5f) CirroCornerRadii.Zero else CirroCornerRadii(rL, rL, rL, rL)
                val innerCorners = CirroCornerRadii(rR, rR, rR, rR)
                CirroRectClipShape(width = width, height = height, corners = outerCorners) to
                    CirroRectClipShape(width = width + rR, height = height, corners = innerCorners, left = -rR)
            } else {
                val outerCorners = if (rR <= 0.5f) CirroCornerRadii.Zero else CirroCornerRadii(rR, rR, rR, rR)
                val innerCorners = CirroCornerRadii(rL, rL, rL, rL)
                CirroRectClipShape(width = width, height = height, corners = outerCorners) to
                    CirroRectClipShape(width = width + rL, height = height, corners = innerCorners, left = 0f)
            }
        }
    }
    return CirroRectClipShape(width = width, height = height, corners = corners) to null
}

/**
 * 在卡片转场全程对「位于 `scaleX = sx` 之下、保持固定 1.0x 比例」的页面内容启用硬件离屏缓存：
 * 详情页只需在首帧以 1.0x 录制进一张 GPU 纹理，其余展开/收起帧直接由外层 `graphicsLayer` 做单四边形 GPU 缩放与
 * 硬件 `Outline.Rounded` 裁切，彻底消除每帧分数缩放导致的 `AtlasTextOp` 字形重光栅化与封面纹理重复上传。
 */
internal fun shouldUseCallerContentOffscreen(
    isTransitioning: Boolean,
    contentAlpha: Float,
): Boolean = isTransitioning || contentAlpha < 0.999f

@Composable
internal fun rememberNavigationCallerTransition(
    source: NavigationCallerSnapshot,
    progress: State<Float>,
    scaleProgress: State<Float>,
    clipProgress: State<Float>,
    isTransitioning: State<Boolean>,
    pageCorners: CirroCornerSpec,
    returning: Boolean,
    gestureActive: Boolean,
    followDistance: Float,
    initialPageSize: IntSize = IntSize.Zero,
    underlayDriverProgress: State<Float>? = null,
): Modifier {
    val sourceLayer = source.layer
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    var measuredPageSize by remember { mutableStateOf(initialPageSize) }
    val pageSize = if (measuredPageSize != IntSize.Zero) measuredPageSize else initialPageSize
    val startCorners = remember(source, direction, density) {
        source.caller.corners.resolve(source.unscaledSize, direction, density)
    }
    val endCorners = remember(pageCorners, pageSize, direction, density) {
        pageCorners.resolve(pageSize.toSize(), direction, density)
    }
    val maximumRadiusPx = maxOf(startCorners.maxRadius, endCorners.maxRadius)

    val revealCorners: (Size) -> CirroCornerRadii = { rectSize ->
        val fraction = clipProgress.value.coerceIn(0f, 1f)
        if (!isTransitioning.value && fraction == 1f) {
            CirroCornerRadii.Zero
        } else {
            val maxHalf = (minOf(rectSize.width, rectSize.height) * 0.5f).coerceAtLeast(0f)
            CirroCornerRadii(
                topLeft = lerp(startCorners.topLeft, endCorners.topLeft, fraction).coerceIn(0f, maxHalf),
                topRight = lerp(startCorners.topRight, endCorners.topRight, fraction).coerceIn(0f, maxHalf),
                bottomRight = lerp(startCorners.bottomRight, endCorners.bottomRight, fraction).coerceIn(0f, maxHalf),
                bottomLeft = lerp(startCorners.bottomLeft, endCorners.bottomLeft, fraction).coerceIn(0f, maxHalf),
            )
        }
    }

    val revealFrame: (Size) -> Rect = { size ->
        source.revealRect(
            size = size,
            progress = progress.value,
            scaleProgress = scaleProgress.value,
            clipProgress = clipProgress.value,
        )
    }

    LaunchedEffect(source, returning, gestureActive, followDistance) {
        if (!returning || gestureActive || source.followsCaller) return@LaunchedEffect
        snapshotFlow {
            // 显式等待 beginReturn 完成（geometry.isReturning == true），彻底消除竞态漏触发。
            if (!source.geometry.isReturning || pageSize == IntSize.Zero) return@snapshotFlow false
            val target = source.targetBounds() ?: return@snapshotFlow false
            underlayDriverProgress?.value
            source.hasVisibleCaller() &&
                navigationCallerWithinFollowDistance(revealFrame(pageSize.toSize()), target, followDistance)
        }.first { it }
        source.followCaller(
            scaleProgress = scaleProgress.value,
            clipProgress = clipProgress.value.coerceIn(0f, 1f),
            pageSize = pageSize.toSize(),
        )
    }

    val useContentOffscreenState = remember(isTransitioning, progress) {
        derivedStateOf {
            val contentAlpha = (progress.value / PageContentRevealFraction).coerceIn(0f, 1f)
            shouldUseCallerContentOffscreen(isTransitioning.value, contentAlpha)
        }
    }

    return Modifier
        .onSizeChanged { newSize ->
            if (newSize != IntSize.Zero && newSize != measuredPageSize) {
                measuredPageSize = newSize
            }
        }
        .graphicsLayer {
            val active = isTransitioning.value || progress.value < 1f
            if (!active) {
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = 0f
                translationY = 0f
                scaleX = 1f
                scaleY = 1f
                rotationZ = 0f
                clip = false
                shape = RectangleShape
                return@graphicsLayer
            }
            // 订阅底页缩放进度：无论底页正从 0.92x 回弹至 1.0x，还是并行打开另一张卡片时反向缩回 0.92x，
            // 每帧都重算 presentation 矩阵与位置，确保尾段严丝合缝贴回原卡片。
            underlayDriverProgress?.value
            val frame = revealFrame(size)
            val presentation = source.presentation(frame.topLeft)
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = presentation?.position?.x ?: frame.left
            translationY = presentation?.position?.y ?: frame.top
            scaleX = presentation?.scaleX ?: 1f
            scaleY = presentation?.scaleY ?: 1f
            rotationZ = presentation?.rotationZ ?: 0f
            val shouldClip = active
            clip = shouldClip
            shape = if (shouldClip) {
                splitSymmetricSideHardwareClip(
                    width = frame.width,
                    height = frame.height,
                    corners = revealCorners(frame.size),
                ).first
            } else {
                RectangleShape
            }
        }
        .graphicsLayer {
            val active = isTransitioning.value || progress.value < 1f
            if (!active) {
                clip = false
                shape = RectangleShape
                return@graphicsLayer
            }
            underlayDriverProgress?.value
            val frame = revealFrame(size)
            val innerClip = splitSymmetricSideHardwareClip(
                width = frame.width,
                height = frame.height,
                corners = revealCorners(frame.size),
            ).second
            clip = innerClip != null
            shape = innerClip ?: RectangleShape
        }
        .drawWithContent {
            val fraction = progress.value.coerceIn(0f, 1f)
            if (!isTransitioning.value && fraction == 1f) {
                drawContent()
            } else {
                val frame = revealFrame(size)
                // 宽屏卡（如 2:1 编辑精选卡）展开时下方区域用卡片底色衬住，防止透明露底。
                if (source.caller.backgroundColor.alpha > 0f) {
                    drawRect(source.caller.backgroundColor, size = frame.size)
                }
                if (sourceLayer.size.width > 0) {
                    sourceLayer.pivotOffset = Offset.Zero
                    sourceLayer.scaleX = frame.width / sourceLayer.size.width
                    sourceLayer.scaleY = sourceLayer.scaleX
                    sourceLayer.translationX = 0f
                    sourceLayer.translationY = 0f
                    // 源图始终保持 alpha = 1f 垫底，避免双半透叠加透出底页。
                    sourceLayer.alpha = 1f
                    drawLayer(sourceLayer)
                }
                drawContent()
            }
        }
        .graphicsLayer {
            if (!isTransitioning.value && progress.value >= 1f) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = 1f
                scaleY = 1f
                translationX = 0f
                translationY = 0f
                return@graphicsLayer
            }
            val frame = revealFrame(size)
            transformOrigin = TransformOrigin(0f, 0f)
            val sx = if (size.width > 0f) frame.width / size.width else 1f
            scaleX = sx
            scaleY = sx
            translationX = 0f
            translationY = 0f
        }
        .graphicsLayer {
            alpha = (progress.value / PageContentRevealFraction).coerceIn(0f, 1f)
        }
        .graphicsLayer {
            // 将离屏缓存策略与逐帧变化的 alpha 分离，避免每帧 progress 读写触发 Offscreen 层属性块重执行。
            compositingStrategy = if (useContentOffscreenState.value) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
        }
}

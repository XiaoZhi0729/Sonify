package yos.music.player

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.shapes.RoundedRectangle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 播放壳与独立阴影层共用的几何状态接口。
 * 两者通过 [playerShellPlacement] 读取同一份布局几何，确保阴影与壳体逐帧对齐。
 */
@Stable
internal interface PlayerShellLayoutConfig {
    val progress: Float
    val shellLeftInsetPx: Float
    val shellRightInsetPx: Float
    val shellBottomInset: Float
    val shellHeightPx: Float
    val shellRadius: Float
}

/**
 * 播放壳与独立阴影层共用的测量与放置修饰符：
 * 将 `leftInset / rightInset / bottomInset / heightPx` 全部放在 Layout 阶段读取，
 * 避免 120Hz 展开/收起动画触发整棵壳重组。
 */
internal fun Modifier.playerShellPlacement(
    configState: State<PlayerShellLayoutConfig>,
): Modifier = layout { measurable, constraints ->
    val cfg = configState.value
    val totalWidth = if (constraints.hasBoundedWidth) {
        constraints.maxWidth
    } else {
        constraints.minWidth
    }
    val leftInsetPx = cfg.shellLeftInsetPx.roundToInt().coerceAtLeast(0)
    val rightInsetPx = cfg.shellRightInsetPx.roundToInt().coerceAtLeast(0)
    val innerWidth = (totalWidth - leftInsetPx - rightInsetPx).coerceAtLeast(0)
    val bottomInsetPx = cfg.shellBottomInset.roundToInt()
        .coerceIn(0, constraints.maxHeight)
    val maxInnerHeight = (constraints.maxHeight - bottomInsetPx).coerceAtLeast(0)
    val heightPx = cfg.shellHeightPx.roundToInt()
        .coerceIn(0, maxInnerHeight)
    val placeable = measurable.measure(
        Constraints.fixed(innerWidth, heightPx)
    )
    layout(
        totalWidth,
        (heightPx + bottomInsetPx)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
    ) {
        placeable.placeRelative(leftInsetPx, 0)
    }
}

/** 迷你条刚淡入就被向上拖动时，随展开进度平滑恢复不透明，全屏播放器始终可见。 */
internal fun miniPlayerLayerAlpha(visibility: Float, progress: Float): Float {
    val alpha = visibility.coerceIn(0f, 1f)
    return alpha + (1f - alpha) * smoothStep(0f, 0.10f, progress)
}

/** 画廊只下移一小段，搜索时继续移出屏幕。快速反向或展开时，位移随透明度收回。 */
internal fun miniPlayerExitOffset(
    alpha: Float,
    searchVisibility: Float,
    travel: Float,
    searchExtra: Float,
): Float {
    val hidden = 1f - alpha
    val searchHidden = (1f - searchVisibility).coerceIn(0f, hidden)
    return hidden * travel + searchHidden * searchExtra
}

/**
 * 计算迷你播放器阴影的有效不透明度：
 * - `progress` 在 `[0, 0.5]` 区间随 `smoothStep` 连续淡出，不再在动画起手瞬间被置 `null`；
 * - 画廊与搜索输入态退场/进场期间同步乘以 [miniAlpha]，避免退场裁切或落定闪现。
 */
internal fun resolvePlayerShellShadowAlpha(
    progress: Float,
    miniAlpha: Float,
    enabled: Boolean,
): Float {
    if (!enabled || progress >= 0.5f) return 0f
    return (1f - smoothStep(0f, 0.50f, progress)) * miniAlpha.coerceIn(0f, 1f)
}

@Immutable
internal data class NineSliceShadowMetrics(
    val margin: Int,
    val baseW: Int,
    val baseH: Int,
    val capX: Int,
    val capY: Int,
    val bmpW: Int,
    val bmpH: Int,
) {
    val sx0: Int get() = 0
    val sx1: Int get() = margin + capX
    val sx2: Int get() = margin + baseW - capX
    val sx3: Int get() = bmpW

    val sy0: Int get() = 0
    val sy1: Int get() = margin + capY
    val sy2: Int get() = margin + baseH - capY
    val sy3: Int get() = bmpH
}

internal fun computeNineSliceShadowMetrics(
    miniHeightPx: Float,
    blurPx: Float,
    offsetXPx: Float,
    offsetYPx: Float,
    cornerExtentPx: Float,
): NineSliceShadowMetrics {
    val margin = ceil(blurPx * 2f + max(abs(offsetXPx), abs(offsetYPx))).toInt().coerceAtLeast(1)
    val baseH = ceil(miniHeightPx).toInt().coerceAtLeast(4)
    val capX = ceil(cornerExtentPx).toInt().coerceAtLeast(1)
    val capY = minOf(ceil(cornerExtentPx).toInt(), (baseH - 2) / 2).coerceAtLeast(1)
    val baseW = (capX * 2 + ceil(blurPx * 2f).toInt() + 16).coerceAtLeast(capX * 2 + 16)
    return NineSliceShadowMetrics(
        margin = margin,
        baseW = baseW,
        baseH = baseH,
        capX = capX,
        capY = capY,
        bmpW = baseW + margin * 2,
        bmpH = baseH + margin * 2,
    )
}

internal class MiniPlayerShadowAtlas(
    val bitmap: ImageBitmap,
    val metrics: NineSliceShadowMetrics,
    val miniHeightPx: Float,
)

private val ShadowClearPaint = Paint().apply {
    blendMode = BlendMode.Clear
    isAntiAlias = true
}

@Immutable
private data class PlayerShellShadowSpec(
    val radius: Dp = 24.dp,
    val offset: DpOffset = DpOffset(0.dp, 4.dp),
    val color: Color = Color.Black.copy(alpha = 0.1f),
    val blendMode: BlendMode = DrawScope.DefaultBlendMode,
)

/** 迷你播放器九宫格外投影规格（沿用既定 24dp 扩散与 4dp 下移，避免随 Glasmio Shadow.Default 4dp/8dp 收缩，也避免 JVM 单测在 JDK 17 下加载 Glasmio 类）。 */
private val MiniPlayerShellShadow = PlayerShellShadowSpec()

@Suppress("DEPRECATION")
private fun Paint.applyShadowBlur(radius: Float) {
    asFrameworkPaint().maskFilter =
        if (radius > 0f) BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        else null
}

@Composable
internal fun rememberMiniPlayerShadowAtlas(
    miniPlayerHeightPx: Float,
): MiniPlayerShadowAtlas {
    val density = LocalDensity.current
    return remember(density.density, miniPlayerHeightPx) {
        val shadow = MiniPlayerShellShadow
        val blurPx = with(density) { shadow.radius.toPx() }
        val offsetXPx = with(density) { shadow.offset.x.toPx() }
        val offsetYPx = with(density) { shadow.offset.y.toPx() }
        val collapsedRadiusPx = (miniPlayerHeightPx / 2f - with(density) { 0.5.dp.toPx() })
            .coerceAtLeast(0f)
        val bakeShape: Shape = if (collapsedRadiusPx <= 0f) {
            RectangleShape
        } else {
            RoundedRectangle(with(density) { collapsedRadiusPx.toDp() })
        }
        val probeOutline = bakeShape.createOutline(
            Size(1000f, miniPlayerHeightPx.coerceAtLeast(4f)),
            LayoutDirection.Ltr,
            density,
        )
        val cornerExtentPx = if (probeOutline is Outline.Rounded) {
            probeOutline.roundRect.topLeftCornerRadius.x
        } else {
            collapsedRadiusPx * 1.6f
        }
        val metrics = computeNineSliceShadowMetrics(
            miniHeightPx = miniPlayerHeightPx,
            blurPx = blurPx,
            offsetXPx = offsetXPx,
            offsetYPx = offsetYPx,
            cornerExtentPx = cornerExtentPx,
        )
        val imageBitmap = ImageBitmap(
            width = metrics.bmpW,
            height = metrics.bmpH,
            config = ImageBitmapConfig.Argb8888,
            hasAlpha = true,
        )
        val canvas = Canvas(imageBitmap)
        val realOutline = bakeShape.createOutline(
            Size(metrics.baseW.toFloat(), metrics.baseH.toFloat()),
            LayoutDirection.Ltr,
            density,
        )
        val shadowPaint = Paint().apply {
            color = shadow.color
            isAntiAlias = true
            applyShadowBlur(blurPx)
        }
        canvas.save()
        canvas.translate(metrics.margin + offsetXPx, metrics.margin + offsetYPx)
        canvas.drawOutline(realOutline, shadowPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(metrics.margin.toFloat(), metrics.margin.toFloat())
        canvas.drawOutline(realOutline, ShadowClearPaint)
        canvas.restore()

        imageBitmap.prepareToDraw()
        MiniPlayerShadowAtlas(
            bitmap = imageBitmap,
            metrics = metrics,
            miniHeightPx = miniPlayerHeightPx,
        )
    }
}

/**
 * 独立的迷你播放器外投影层：
 * 1. 组合顺序位于底栏（[NavBottomVisual] / [CompactBottomNavigation]）之前、页面之后，
 *    使底栏始终高于阴影，不再被阴影压暗上半部分；
 * 2. 静止态复用 `GraphicsLayer` 缓存（与 `ShadowNode` 同参）；
 *    动画期间（拖拽、展开/收起、底栏滚动折叠）切换为预烘焙九宫格外投影，
 *    既避免每帧全屏量级的 `BlurMaskFilter` 离屏重录，又保证阴影平滑淡入淡出、不消失不闪现。
 */
@Composable
internal fun PlayerShellShadow(
    configState: State<PlayerShellLayoutConfig>,
    shapeProvider: () -> Shape,
    enabled: () -> Boolean,
    hasRadius: () -> Boolean,
    motionActive: () -> Boolean,
    bottomChromeProgress: () -> Float,
    miniTranslationY: () -> Float,
    miniAlpha: () -> Float,
    miniPlayerHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val atlas = rememberMiniPlayerShadowAtlas(miniPlayerHeightPx = miniPlayerHeightPx)
    Spacer(
        modifier = modifier
            .playerShellPlacement(configState)
            .then(
                PlayerShellShadowElement(
                    configState = configState,
                    shapeProvider = shapeProvider,
                    enabled = enabled,
                    hasRadius = hasRadius,
                    motionActive = motionActive,
                    bottomChromeProgress = bottomChromeProgress,
                    miniTranslationY = miniTranslationY,
                    miniAlpha = miniAlpha,
                    atlas = atlas,
                )
            )
    )
}

private class PlayerShellShadowElement(
    val configState: State<PlayerShellLayoutConfig>,
    val shapeProvider: () -> Shape,
    val enabled: () -> Boolean,
    val hasRadius: () -> Boolean,
    val motionActive: () -> Boolean,
    val bottomChromeProgress: () -> Float,
    val miniTranslationY: () -> Float,
    val miniAlpha: () -> Float,
    val atlas: MiniPlayerShadowAtlas,
) : ModifierNodeElement<PlayerShellShadowNode>() {

    override fun create(): PlayerShellShadowNode = PlayerShellShadowNode(
        configState = configState,
        shapeProvider = shapeProvider,
        enabled = enabled,
        hasRadius = hasRadius,
        motionActive = motionActive,
        bottomChromeProgress = bottomChromeProgress,
        miniTranslationY = miniTranslationY,
        miniAlpha = miniAlpha,
        atlas = atlas,
    )

    override fun update(node: PlayerShellShadowNode) {
        node.configState = configState
        node.shapeProvider = shapeProvider
        node.enabled = enabled
        node.hasRadius = hasRadius
        node.motionActive = motionActive
        node.bottomChromeProgress = bottomChromeProgress
        node.miniTranslationY = miniTranslationY
        node.miniAlpha = miniAlpha
        node.atlas = atlas
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "playerShellShadow"
        properties["atlas"] = atlas
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerShellShadowElement) return false
        if (configState != other.configState) return false
        if (shapeProvider != other.shapeProvider) return false
        if (enabled != other.enabled) return false
        if (hasRadius != other.hasRadius) return false
        if (motionActive != other.motionActive) return false
        if (bottomChromeProgress != other.bottomChromeProgress) return false
        if (miniTranslationY != other.miniTranslationY) return false
        if (miniAlpha != other.miniAlpha) return false
        if (atlas !== other.atlas) return false
        return true
    }

    override fun hashCode(): Int {
        var result = configState.hashCode()
        result = 31 * result + shapeProvider.hashCode()
        result = 31 * result + enabled.hashCode()
        result = 31 * result + hasRadius.hashCode()
        result = 31 * result + motionActive.hashCode()
        result = 31 * result + bottomChromeProgress.hashCode()
        result = 31 * result + miniTranslationY.hashCode()
        result = 31 * result + miniAlpha.hashCode()
        result = 31 * result + atlas.hashCode()
        return result
    }
}

private class PlayerShellShadowNode(
    var configState: State<PlayerShellLayoutConfig>,
    var shapeProvider: () -> Shape,
    var enabled: () -> Boolean,
    var hasRadius: () -> Boolean,
    var motionActive: () -> Boolean,
    var bottomChromeProgress: () -> Float,
    var miniTranslationY: () -> Float,
    var miniAlpha: () -> Float,
    var atlas: MiniPlayerShadowAtlas,
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var shadowLayer: GraphicsLayer? = null
    private val paint = Paint()
    private var prevOutline: Outline? = null
    private var prevShape: Shape? = null
    private var prevSize: Size = Size.Unspecified
    private var prevDensity = Float.NaN
    private var prevLayoutDirection: LayoutDirection? = null
    private var hasRecorded = false

    override fun ContentDrawScope.draw() {
        val cfg = configState.value
        val progress = cfg.progress
        val effectiveAlpha = resolvePlayerShellShadowAlpha(
            progress = progress,
            miniAlpha = miniAlpha(),
            enabled = enabled() && hasRadius(),
        )
        if (effectiveAlpha <= 0.001f || size.width <= 0f || size.height <= 0f) {
            return
        }

        val chromeP = bottomChromeProgress()
        val bottomChromeAnimating = chromeP > 0.001f && chromeP < 0.999f
        val m = atlas.metrics
        val canUseNineSlice = size.width >= m.capX * 2f && size.height >= m.capY * 2f
        val useNineSlice = canUseNineSlice && (
            motionActive() ||
                (bottomChromeAnimating && abs(size.height - atlas.miniHeightPx) <= 2f)
            )

        translate(left = 0f, top = miniTranslationY()) {
            if (useNineSlice) {
                drawNineSliceShadow(effectiveAlpha)
            } else {
                drawCachedLayerShadow(effectiveAlpha)
            }
        }
    }

    private fun DrawScope.drawNineSliceShadow(alpha: Float) {
        val m = atlas.metrics
        val wInt = size.width.roundToInt()
        val hInt = size.height.roundToInt()
        val dx0 = -m.margin
        val dx1 = m.capX
        val dx2 = wInt - m.capX
        val dx3 = wInt + m.margin
        val dy0 = -m.margin
        val dy1 = m.capY
        val dy2 = hInt - m.capY
        val dy3 = hInt + m.margin
        if (dx2 < dx1 || dy2 < dy1) return

        val bmp = atlas.bitmap
        drawPatch(bmp, m.sx0, m.sy0, m.sx1, m.sy1, dx0, dy0, dx1, dy1, alpha)
        drawPatch(bmp, m.sx1, m.sy0, m.sx2, m.sy1, dx1, dy0, dx2, dy1, alpha)
        drawPatch(bmp, m.sx2, m.sy0, m.sx3, m.sy1, dx2, dy0, dx3, dy1, alpha)

        drawPatch(bmp, m.sx0, m.sy1, m.sx1, m.sy2, dx0, dy1, dx1, dy2, alpha)
        drawPatch(bmp, m.sx2, m.sy1, m.sx3, m.sy2, dx2, dy1, dx3, dy2, alpha)

        drawPatch(bmp, m.sx0, m.sy2, m.sx1, m.sy3, dx0, dy2, dx1, dy3, alpha)
        drawPatch(bmp, m.sx1, m.sy2, m.sx2, m.sy3, dx1, dy2, dx2, dy3, alpha)
        drawPatch(bmp, m.sx2, m.sy2, m.sx3, m.sy3, dx2, dy2, dx3, dy3, alpha)
    }

    private fun DrawScope.drawPatch(
        bmp: ImageBitmap,
        sx0: Int,
        sy0: Int,
        sx1: Int,
        sy1: Int,
        dx0: Int,
        dy0: Int,
        dx1: Int,
        dy1: Int,
        alpha: Float,
    ) {
        val sw = sx1 - sx0
        val sh = sy1 - sy0
        val dw = dx1 - dx0
        val dh = dy1 - dy0
        if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0) return
        drawImage(
            image = bmp,
            srcOffset = IntOffset(sx0, sy0),
            srcSize = IntSize(sw, sh),
            dstOffset = IntOffset(dx0, dy0),
            dstSize = IntSize(dw, dh),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }

    private fun DrawScope.drawCachedLayerShadow(alpha: Float) {
        val layer = shadowLayer ?: return
        val shadow = MiniPlayerShellShadow
        val density: Density = this
        val radius = shadow.radius.toPx()
        val shape = shapeProvider()
        val outline = shape.createOutline(size, layoutDirection, density)

        layer.alpha = alpha
        layer.blendMode = shadow.blendMode

        val shapeUnchanged = if (outline is Outline.Generic) {
            prevShape == shape && prevSize == size
        } else {
            prevOutline == outline
        }
        val canReuse = hasRecorded &&
            shapeUnchanged &&
            prevDensity == density.density &&
            prevLayoutDirection == layoutDirection

        if (!canReuse) {
            val offsetX = shadow.offset.x.toPx()
            val offsetY = shadow.offset.y.toPx()
            val shadowSize = IntSize(
                ceil(size.width + radius * 4f + offsetX).toInt(),
                ceil(size.height + radius * 4f + offsetY).toInt(),
            )
            paint.color = shadow.color
            paint.applyShadowBlur(radius)

            layer.record(shadowSize) {
                translate(radius * 2f + offsetX, radius * 2f + offsetY) {
                    val canvas = drawContext.canvas
                    canvas.drawOutline(outline, paint)
                    canvas.translate(-offsetX, -offsetY)
                    canvas.drawOutline(outline, ShadowClearPaint)
                    canvas.translate(offsetX, offsetY)
                }
            }

            prevOutline = outline
            prevShape = shape
            prevSize = size
            prevDensity = density.density
            prevLayoutDirection = layoutDirection
            hasRecorded = true
        }

        translate(-radius * 2f, -radius * 2f) {
            drawLayer(layer)
        }
    }

    override fun onAttach() {
        val graphicsContext = requireGraphicsContext()
        shadowLayer = graphicsContext.createGraphicsLayer().apply {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }

    override fun onDetach() {
        val graphicsContext = requireGraphicsContext()
        shadowLayer?.let { layer ->
            graphicsContext.releaseGraphicsLayer(layer)
            shadowLayer = null
        }
        prevOutline = null
        hasRecorded = false
    }
}

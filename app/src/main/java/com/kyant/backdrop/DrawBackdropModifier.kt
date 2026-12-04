package com.kyant.backdrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightElement
import com.kyant.backdrop.internal.ShapeProvider
import com.kyant.backdrop.internal.recordLayer
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.InnerShadowElement
import com.kyant.backdrop.shadow.Shadow
import com.kyant.backdrop.shadow.ShadowElement

private val DefaultHighlight = { Highlight.Default }
private val DefaultShadow = { Shadow.Default }
private val DefaultOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = { it() }

/**
 * @deprecated 采样链路已回退到源库实现（每帧独立录制），视口裁剪不再被读取。
 *   保留类型只是为了让还在 provide / 取 current 的调用点继续编译，待一起清理。
 */
@Deprecated("视口裁剪优化已随降采样一起回退，不再生效")
class BackdropViewport

/** @see BackdropViewport */
@Deprecated("视口裁剪优化已随降采样一起回退，不再生效")
val LocalBackdropViewport = androidx.compose.runtime.staticCompositionLocalOf<BackdropViewport?> { null }

fun Modifier.drawPlainBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(
            if (layerBlock != null) {
                Modifier.graphicsLayer(layerBlock)
            } else {
                Modifier
            }
        )
        .then(
            DrawBackdropElement(
                backdrop = backdrop,
                shapeProvider = shapeProvider,
                effects = effects,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront
            )
        )
}

fun Modifier.drawBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    highlight: (() -> Highlight?)? = DefaultHighlight,
    shadow: (() -> Shadow?)? = DefaultShadow,
    innerShadow: (() -> InnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
    freezeSample: (() -> Boolean)? = null
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(
            if (layerBlock != null) {
                Modifier.graphicsLayer(layerBlock)
            } else {
                Modifier
            }
        )
        .then(
            if (innerShadow != null) {
                InnerShadowElement(
                    shapeProvider = shapeProvider,
                    shadow = innerShadow
                )
            } else {
                Modifier
            }
        )
        .then(
            if (shadow != null) {
                ShadowElement(
                    shapeProvider = shapeProvider,
                    shadow = shadow
                )
            } else {
                Modifier
            }
        )
        .then(
            if (highlight != null) {
                HighlightElement(
                    shapeProvider = shapeProvider,
                    highlight = highlight
                )
            } else {
                Modifier
            }
        )
        .then(
            DrawBackdropElement(
                backdrop = backdrop,
                shapeProvider = shapeProvider,
                effects = effects,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
                freezeSample = freezeSample
            )
        )
}

private class DrawBackdropElement(
    val backdrop: Backdrop,
    val shapeProvider: ShapeProvider,
    val effects: BackdropEffectScope.() -> Unit,
    val layerBlock: (GraphicsLayerScope.() -> Unit)?,
    val exportedBackdrop: LayerBackdrop?,
    val onDrawBehind: (DrawScope.() -> Unit)?,
    val onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    val onDrawSurface: (DrawScope.() -> Unit)?,
    val onDrawFront: (DrawScope.() -> Unit)?,
    val freezeSample: (() -> Boolean)? = null
) : ModifierNodeElement<DrawBackdropNode>() {

    override fun create(): DrawBackdropNode {
        return DrawBackdropNode(
            backdrop = backdrop,
            shapeProvider = shapeProvider,
            effects = effects,
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawBehind = onDrawBehind,
            onDrawBackdrop = onDrawBackdrop,
            onDrawSurface = onDrawSurface,
            onDrawFront = onDrawFront,
            freezeSample = freezeSample
        )
    }

    override fun update(node: DrawBackdropNode) {
        if (node.backdrop != backdrop) {
            node.resetCachedLayer()
        }
        node.backdrop = backdrop
        node.shapeProvider = shapeProvider
        node.effects = effects
        node.layerBlock = layerBlock
        if (node.exportedBackdrop != exportedBackdrop) {
            node.exportedBackdrop?.layerCoordinates = null
            node.exportedBackdrop = exportedBackdrop
        }
        node.onDrawBehind = onDrawBehind
        node.onDrawBackdrop = onDrawBackdrop
        node.onDrawSurface = onDrawSurface
        node.onDrawFront = onDrawFront
        node.freezeSample = freezeSample
        node.invalidateDrawCache()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawBackdrop"
        properties["backdrop"] = backdrop
        properties["shapeProvider"] = shapeProvider
        properties["effects"] = effects
        properties["layerBlock"] = layerBlock
        properties["exportedBackdrop"] = exportedBackdrop
        properties["onDrawBehind"] = onDrawBehind
        properties["onDrawSurface"] = onDrawSurface
        properties["onDrawFront"] = onDrawFront
        properties["freezeSample"] = freezeSample
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DrawBackdropElement) return false

        if (backdrop != other.backdrop) return false
        if (shapeProvider != other.shapeProvider) return false
        if (effects != other.effects) return false
        if (layerBlock != other.layerBlock) return false
        if (exportedBackdrop != other.exportedBackdrop) return false
        if (onDrawBehind != other.onDrawBehind) return false
        if (onDrawBackdrop != other.onDrawBackdrop) return false
        if (onDrawSurface != other.onDrawSurface) return false
        if (onDrawFront != other.onDrawFront) return false
        if (freezeSample != other.freezeSample) return false

        return true
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + shapeProvider.hashCode()
        result = 31 * result + effects.hashCode()
        result = 31 * result + (layerBlock?.hashCode() ?: 0)
        result = 31 * result + (exportedBackdrop?.hashCode() ?: 0)
        result = 31 * result + (onDrawBehind?.hashCode() ?: 0)
        result = 31 * result + onDrawBackdrop.hashCode()
        result = 31 * result + (onDrawSurface?.hashCode() ?: 0)
        result = 31 * result + (onDrawFront?.hashCode() ?: 0)
        result = 31 * result + (freezeSample?.hashCode() ?: 0)
        return result
    }
}

private class DrawBackdropNode(
    var backdrop: Backdrop,
    var shapeProvider: ShapeProvider,
    var effects: BackdropEffectScope.() -> Unit,
    var layerBlock: (GraphicsLayerScope.() -> Unit)?,
    var exportedBackdrop: LayerBackdrop?,
    var onDrawBehind: (DrawScope.() -> Unit)?,
    var onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    var onDrawSurface: (DrawScope.() -> Unit)?,
    var onDrawFront: (DrawScope.() -> Unit)?,
    var freezeSample: (() -> Boolean)? = null
) : LayoutModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode, ObserverModifierNode, Modifier.Node() {

    private val effectScope =
        object : BackdropEffectScopeImpl() {

            override val shape: Shape get() = shapeProvider.innerShape
        }

    private var graphicsLayer: GraphicsLayer? = null

    // 外形裁剪路径缓存：尺寸/圆角未变时不重建 Path
    private var clipPathCache: androidx.compose.ui.graphics.Path? = null
    private var clipPathRadius = Float.NaN
    private var clipPathW = Float.NaN
    private var clipPathH = Float.NaN

    private var layoutCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())

    private var padding by mutableFloatStateOf(0f)

    private var effectVersion = 0
    private var cachedBackdropVersion = -1
    private var cachedLayerW = -1f
    private var cachedLayerH = -1f
    private var cachedLayerPadding = Float.NaN
    private var cachedEffectVersion = -1
    private var cachedSampleTopLeft = androidx.compose.ui.geometry.Offset.Unspecified
    private var cachedSampleBottomRight = androidx.compose.ui.geometry.Offset.Unspecified
    private var hasCachedLayer = false

    fun resetCachedLayer() {
        hasCachedLayer = false
    }

    private val recordBackdropBlock: (DrawScope.() -> Unit) = {
        val canvas = drawContext.canvas
        val padding = padding
        val scale = effectScope.downsampleScale

        canvas.save()
        if (scale != 1f) {
            canvas.scale(scale, scale)
        }
        if (padding != 0f) {
            canvas.translate(padding, padding)
        }
        onDrawBackdrop {
            with(backdrop) {
                drawBackdrop(
                    density = effectScope,
                    coordinates = layoutCoordinates,
                    layerBlock = layerBlock
                )
            }
        }
        canvas.restore()
    }

    private fun DrawScope.drawDownsampledLayer(
        layer: GraphicsLayer,
        padding: Float,
        scale: Float
    ) {
        layer.topLeft = IntOffset.Zero
        if (padding == 0f && scale == 1f) {
            drawLayer(layer)
            return
        }
        val canvas = drawContext.canvas
        canvas.save()
        if (padding != 0f) {
            canvas.translate(-padding, -padding)
        }
        if (scale != 1f) {
            val invScale = 1f / scale
            canvas.scale(invScale, invScale)
        }
        drawLayer(layer)
        canvas.restore()
    }

    private val drawBackdropLayer: DrawScope.() -> Unit = drawBackdropLayer@{
        val layer = graphicsLayer
        val padding = padding
        val scale = effectScope.downsampleScale

        // 直采：既没有 RenderEffect（无模糊/折射运算）也没有 padding（不需要外扩），
        // 录进离屏缓冲再画出来就是纯粹白搬一次 —— 直接在当前 canvas 上采样
        if (layer == null || (padding == 0f && layer.renderEffect == null)) {
            val canvas = drawContext.canvas
            canvas.save()
            // 先按卡片边界裁剪，避免把整张源/烘焙层扫一遍
            canvas.clipRect(0f, 0f, size.width, size.height)
            onDrawBackdrop {
                with(backdrop) {
                    drawBackdrop(
                        density = effectScope,
                        coordinates = layoutCoordinates,
                        layerBlock = layerBlock
                    )
                }
            }
            canvas.restore()
            return@drawBackdropLayer
        }

        val frozen = freezeSample?.invoke() == true
        if (frozen && hasCachedLayer) {
            drawDownsampledLayer(layer, padding, scale)
            return@drawBackdropLayer
        }

        val version = backdrop.contentVersion
        val coords = layoutCoordinates
        val topLeft = backdrop.sampleBoundsTopLeft(coords)
        val bottomRight = backdrop.sampleBoundsBottomRight(coords, size)
        val canReuse = hasCachedLayer &&
            layerBlock == null &&
            cachedBackdropVersion == version &&
            cachedLayerW == size.width &&
            cachedLayerH == size.height &&
            cachedLayerPadding == padding &&
            cachedEffectVersion == effectVersion &&
            cachedSampleTopLeft == topLeft &&
            cachedSampleBottomRight == bottomRight

        if (!canReuse) {
            val fullW = size.width + padding * 2f
            val fullH = size.height + padding * 2f
            val targetW = kotlin.math.ceil(fullW * scale).toInt().coerceAtLeast(1)
            val targetH = kotlin.math.ceil(fullH * scale).toInt().coerceAtLeast(1)
            val recorded = recordLayer(
                this@DrawBackdropNode,
                layer,
                size = IntSize(targetW, targetH),
                block = recordBackdropBlock
            )
            if (recorded) {
                cachedBackdropVersion = version
                cachedLayerW = size.width
                cachedLayerH = size.height
                cachedLayerPadding = padding
                cachedEffectVersion = effectVersion
                cachedSampleTopLeft = topLeft
                cachedSampleBottomRight = bottomRight
                hasCachedLayer = true
            }
        }

        drawDownsampledLayer(layer, padding, scale)
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        // 改成在 draw 阶段按外形 clipPath：无额外合成层，也不强制离屏。
        return layout(placeable.width, placeable.height) {
            placeable.place(IntOffset.Zero)
        }
    }

    override fun ContentDrawScope.draw() {
        if (effectScope.update(this)) {
            updateEffects()
        }

        if (backdrop === com.kyant.backdrop.backdrops.emptyBackdrop() &&
            graphicsLayer == null &&
            padding == 0f &&
            onDrawBehind == null &&
            onDrawSurface == null &&
            onDrawFront == null
        ) {
            drawContent()
            return
        }

        val contentScope = this
        val outline = shapeProvider.shape.createOutline(size, layoutDirection, this)
        when (outline) {
            is androidx.compose.ui.graphics.Outline.Rectangle ->
                clipRect(outline.rect.left, outline.rect.top, outline.rect.right, outline.rect.bottom) {
                    contentScope.drawCardContents()
                }
            is androidx.compose.ui.graphics.Outline.Rounded -> {
                val rr = outline.roundRect
                // Path 重建不便宜：宽高/圆角未变时复用
                val w = size.width
                val h = size.height
                val radius = rr.topLeftCornerRadius.x
                var path = clipPathCache
                if (path == null || clipPathW != w || clipPathH != h || clipPathRadius != radius) {
                    path = androidx.compose.ui.graphics.Path().apply { addRoundRect(rr) }
                    clipPathCache = path
                    clipPathW = w
                    clipPathH = h
                    clipPathRadius = radius
                }
                clipPath(path) { contentScope.drawCardContents() }
            }
            is androidx.compose.ui.graphics.Outline.Generic ->
                clipPath(outline.path) { contentScope.drawCardContents() }
        }
    }

    private fun ContentDrawScope.drawCardContents() {
        onDrawBehind?.invoke(this)
        drawBackdropLayer()
        onDrawSurface?.invoke(this)
        drawContent()
        onDrawFront?.invoke(this)

        exportedBackdrop?.let { exported ->
            val recorded = recordLayer(this@DrawBackdropNode, exported.graphicsLayer) {
                onDrawBehind?.invoke(this)
                val layer = graphicsLayer
                if (layer != null && (padding != 0f || layer.renderEffect != null)) {
                    drawDownsampledLayer(layer, padding, effectScope.downsampleScale)
                } else {
                    drawBackdropLayer()
                }
                onDrawSurface?.invoke(this)
                onDrawFront?.invoke(this)
            }
            if (recorded) {
                exported.contentVersion++
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            if (backdrop.isCoordinatesDependent) {
                if (freezeSample?.invoke() == true && hasCachedLayer) {
                    return
                }
                layoutCoordinates = coordinates
            } else {
                if (layoutCoordinates != null) {
                    layoutCoordinates = null
                }
            }
            exportedBackdrop?.layerCoordinates = coordinates
        }
    }

    override fun onObservedReadsChanged() {
        invalidateDrawCache()
    }

    fun invalidateDrawCache() {
        observeEffects()
        invalidateDraw()
    }

    private fun observeEffects() {
        observeReads { updateEffects() }
    }

    private fun updateEffects() {
        if (!isRenderEffectSupported()) {
            graphicsLayer?.renderEffect = null
            padding = 0f
            return
        }

        effectScope.apply(effects)
        val effect = effectScope.renderEffect
        // 只有真要离屏运算（RenderEffect）或要外扩（padding）时才建层。
        // 折射关闭 / 共享烘焙模糊这类「直采」路径整条都不碰离屏缓冲，
        // 几十张课卡就省下几十个 GraphicsLayer 的创建与释放。
        if (effect != null || effectScope.padding != 0f) {
            obtainGraphicsLayer().renderEffect = effect
        } else {
            graphicsLayer?.renderEffect = null
        }
        padding = effectScope.padding
        effectVersion++
    }

    private fun obtainGraphicsLayer(): GraphicsLayer {
        return graphicsLayer
            ?: requireGraphicsContext().createGraphicsLayer().also { graphicsLayer = it }
    }

    override fun onAttach() {
        observeEffects()
    }

    override fun onDetach() {
        graphicsLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            graphicsLayer = null
        }

        effectScope.reset()
        layoutCoordinates = null
        exportedBackdrop?.layerCoordinates = null
        clipPathCache = null
        hasCachedLayer = false
    }
}

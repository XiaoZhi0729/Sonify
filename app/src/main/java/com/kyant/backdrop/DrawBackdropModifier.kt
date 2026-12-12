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
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize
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
    exportEnabled: (() -> Boolean)? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
    freezeSample: (() -> Boolean)? = null,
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
                exportEnabled = exportEnabled,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
                freezeSample = freezeSample,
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
    exportEnabled: (() -> Boolean)? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
    freezeSample: (() -> Boolean)? = null,
    cacheRenderedSurface: Boolean = false,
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
                exportEnabled = exportEnabled,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
                freezeSample = freezeSample,
                cacheRenderedSurface = cacheRenderedSurface,
            )
        )
}

private class DrawBackdropElement(
    val backdrop: Backdrop,
    val shapeProvider: ShapeProvider,
    val effects: BackdropEffectScope.() -> Unit,
    val layerBlock: (GraphicsLayerScope.() -> Unit)?,
    val exportedBackdrop: LayerBackdrop?,
    val exportEnabled: (() -> Boolean)? = null,
    val onDrawBehind: (DrawScope.() -> Unit)?,
    val onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    val onDrawSurface: (DrawScope.() -> Unit)?,
    val onDrawFront: (DrawScope.() -> Unit)?,
    val freezeSample: (() -> Boolean)? = null,
    val cacheRenderedSurface: Boolean = false,
) : ModifierNodeElement<DrawBackdropNode>() {

    override fun create(): DrawBackdropNode {
        return DrawBackdropNode(
            backdrop = backdrop,
            shapeProvider = shapeProvider,
            effects = effects,
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            exportEnabled = exportEnabled,
            onDrawBehind = onDrawBehind,
            onDrawBackdrop = onDrawBackdrop,
            onDrawSurface = onDrawSurface,
            onDrawFront = onDrawFront,
            freezeSample = freezeSample,
            cacheRenderedSurface = cacheRenderedSurface,
        )
    }

    override fun update(node: DrawBackdropNode) {
        if (node.backdrop != backdrop) {
            node.resetCachedLayer()
        }
        node.backdrop = backdrop
        node.syncCoordinatesForBackdrop()
        node.shapeProvider = shapeProvider
        node.effects = effects
        node.layerBlock = layerBlock
        if (node.exportedBackdrop != exportedBackdrop) {
            node.exportedBackdrop?.let {
                it.graphicsLayer.compositingStrategy =
                    androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                it.layerCoordinates = null
            }
            node.exportedBackdrop = exportedBackdrop
            node.resetCachedExport()
        }
        if (node.onDrawBehind != onDrawBehind ||
            node.onDrawSurface != onDrawSurface ||
            node.onDrawFront != onDrawFront ||
            node.cacheRenderedSurface != cacheRenderedSurface
        ) {
            node.resetCachedExport()
        }
        node.exportEnabled = exportEnabled
        node.onDrawBehind = onDrawBehind
        node.onDrawBackdrop = onDrawBackdrop
        node.onDrawSurface = onDrawSurface
        node.onDrawFront = onDrawFront
        node.freezeSample = freezeSample
        node.cacheRenderedSurface = cacheRenderedSurface
        node.invalidateDrawCache()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawBackdrop"
        properties["backdrop"] = backdrop
        properties["shapeProvider"] = shapeProvider
        properties["effects"] = effects
        properties["layerBlock"] = layerBlock
        properties["exportedBackdrop"] = exportedBackdrop
        properties["exportEnabled"] = exportEnabled
        properties["onDrawBehind"] = onDrawBehind
        properties["onDrawSurface"] = onDrawSurface
        properties["onDrawFront"] = onDrawFront
        properties["freezeSample"] = freezeSample
        properties["cacheRenderedSurface"] = cacheRenderedSurface
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DrawBackdropElement) return false

        if (backdrop != other.backdrop) return false
        if (shapeProvider != other.shapeProvider) return false
        if (effects != other.effects) return false
        if (layerBlock != other.layerBlock) return false
        if (exportedBackdrop != other.exportedBackdrop) return false
        if (exportEnabled != other.exportEnabled) return false
        if (onDrawBehind != other.onDrawBehind) return false
        if (onDrawBackdrop != other.onDrawBackdrop) return false
        if (onDrawSurface != other.onDrawSurface) return false
        if (onDrawFront != other.onDrawFront) return false
        if (freezeSample != other.freezeSample) return false
        if (cacheRenderedSurface != other.cacheRenderedSurface) return false

        return true
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + shapeProvider.hashCode()
        result = 31 * result + effects.hashCode()
        result = 31 * result + (layerBlock?.hashCode() ?: 0)
        result = 31 * result + (exportedBackdrop?.hashCode() ?: 0)
        result = 31 * result + (exportEnabled?.hashCode() ?: 0)
        result = 31 * result + (onDrawBehind?.hashCode() ?: 0)
        result = 31 * result + onDrawBackdrop.hashCode()
        result = 31 * result + (onDrawSurface?.hashCode() ?: 0)
        result = 31 * result + (onDrawFront?.hashCode() ?: 0)
        result = 31 * result + (freezeSample?.hashCode() ?: 0)
        result = 31 * result + cacheRenderedSurface.hashCode()
        return result
    }
}

internal fun shouldReuseFrozenBackdropSample(
    frozen: Boolean,
    hasCachedLayer: Boolean,
    cachedBackdropVersion: Int,
    currentBackdropVersion: Int,
): Boolean = frozen &&
    hasCachedLayer &&
    (cachedBackdropVersion == currentBackdropVersion || currentBackdropVersion == 0)

private class DrawBackdropNode(
    var backdrop: Backdrop,
    var shapeProvider: ShapeProvider,
    var effects: BackdropEffectScope.() -> Unit,
    var layerBlock: (GraphicsLayerScope.() -> Unit)?,
    var exportedBackdrop: LayerBackdrop?,
    var exportEnabled: (() -> Boolean)? = null,
    var onDrawBehind: (DrawScope.() -> Unit)?,
    var onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    var onDrawSurface: (DrawScope.() -> Unit)?,
    var onDrawFront: (DrawScope.() -> Unit)?,
    var freezeSample: (() -> Boolean)? = null,
    var cacheRenderedSurface: Boolean = false,
) : LayoutModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode, ObserverModifierNode, Modifier.Node() {

    private val effectScope =
        object : BackdropEffectScopeImpl() {

            override val shape: Shape get() = shapeProvider.innerShape

            override val sharedHazeBackdrop: com.kyant.backdrop.backdrops.SharedHazeBackdrop?
                get() = (backdrop as? LayerBackdrop)?.sharedHazeBackdrop
        }

    private var graphicsLayer: GraphicsLayer? = null
    private var secondaryGraphicsLayer: GraphicsLayer? = null
    private var cachedSurfaceLayer: GraphicsLayer? = null
    private var recordingScale: Float = 0.38f
    private var recordingPadding: Float = 0f
    private var recordingBackdrop: Backdrop? = null

    // 外形裁剪路径缓存：尺寸/圆角未变时不重建 Path
    private var clipPathCache: androidx.compose.ui.graphics.Path? = null
    private var clipPathRadius = Float.NaN
    private var clipPathW = Float.NaN
    private var clipPathH = Float.NaN

    private var layoutCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())
    private var lastAttachedCoordinates: LayoutCoordinates? = null

    private var padding by mutableFloatStateOf(0f)

    private var effectVersion = 0
    private var cachedBackdropVersion = -1
    private var cachedSecBackdrop: Backdrop? = null
    private var cachedSecBackdropVersion = -1
    private var cachedLayerW = -1f
    private var cachedLayerH = -1f
    private var cachedLayerPadding = Float.NaN
    private var cachedEffectVersion = -1
    private var cachedSampleTopLeft = androidx.compose.ui.geometry.Offset.Unspecified
    private var cachedSampleBottomRight = androidx.compose.ui.geometry.Offset.Unspecified
    private var hasCachedLayer = false
    private var hasFreshExport = false
    private var exportedBackdropVersion = -1
    private var exportedEffectVersion = -1
    private var hasCachedSurface = false
    private var cachedSurfaceBackdropVersion = -1
    private var cachedSurfaceSecBackdrop: Backdrop? = null
    private var cachedSurfaceSecBackdropVersion = -1
    private var cachedSurfaceEffectVersion = -1
    private var cachedSurfaceSampleTopLeft = androidx.compose.ui.geometry.Offset.Unspecified
    private var cachedSurfaceSampleBottomRight = androidx.compose.ui.geometry.Offset.Unspecified

    fun resetCachedLayer() {
        hasCachedLayer = false
        cachedBackdropVersion = -1
        cachedSecBackdrop = null
        cachedSecBackdropVersion = -1
        hasFreshExport = false
        exportedBackdropVersion = -1
        hasCachedSurface = false
        cachedSurfaceBackdropVersion = -1
        cachedSurfaceSecBackdrop = null
        cachedSurfaceSecBackdropVersion = -1
    }

    fun resetCachedExport() {
        hasFreshExport = false
        exportedBackdropVersion = -1
        hasCachedSurface = false
        cachedSurfaceBackdropVersion = -1
        cachedSurfaceSecBackdrop = null
        cachedSurfaceSecBackdropVersion = -1
    }

    private val recordBackdropBlock: (DrawScope.() -> Unit) = {
        val canvas = drawContext.canvas
        val pad = recordingPadding
        val scale = recordingScale
        val targetBackdrop = recordingBackdrop ?: backdrop

        canvas.save()
        if (scale != 1f) {
            canvas.scale(scale, scale)
        }
        if (pad != 0f) {
            canvas.translate(pad, pad)
        }
        onDrawBackdrop {
            with(targetBackdrop) {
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

    private fun DrawScope.prepareBackdropLayers() {
        val layer = graphicsLayer
        val secLayer = secondaryGraphicsLayer
        val secBackdrop = effectScope.secondaryBackdrop ?: backdrop
        val secActive = secLayer != null &&
            effectScope.secondaryAlpha > 0.001f &&
            (secLayer.renderEffect != null || effectScope.secondaryBackdrop != null)
        val padding = padding
        val scale = effectScope.downsampleScale
        val secScale = effectScope.secondaryDownsampleScale
        val secPad = effectScope.secondaryPadding

        if (layer == null || (padding == 0f && layer.renderEffect == null && !secActive)) {
            return
        }

        val version = backdrop.contentVersion
        val secVersion = secBackdrop.contentVersion
        val frozen = freezeSample?.invoke() == true
        if (shouldReuseFrozenBackdropSample(
                frozen = frozen,
                hasCachedLayer = hasCachedLayer,
                cachedBackdropVersion = cachedBackdropVersion,
                currentBackdropVersion = version,
            ) &&
            cachedEffectVersion == effectVersion &&
            cachedSecBackdrop === secBackdrop &&
            cachedSecBackdropVersion == secVersion
        ) {
            return
        }

        val coords = layoutCoordinates
        val topLeft = backdrop.sampleBoundsTopLeft(coords)
        val bottomRight = backdrop.sampleBoundsBottomRight(coords, size)
        val canReuse = hasCachedLayer &&
            layerBlock == null &&
            cachedBackdropVersion == version &&
            cachedSecBackdrop === secBackdrop &&
            cachedSecBackdropVersion == secVersion &&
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
            recordingBackdrop = backdrop
            recordingScale = scale
            recordingPadding = padding
            val recorded = recordLayer(
                this@DrawBackdropNode,
                layer,
                size = IntSize(targetW, targetH),
                block = recordBackdropBlock
            )
            val secRecorded = if (secActive) {
                val secFullW = size.width + secPad * 2f
                val secFullH = size.height + secPad * 2f
                val secW = kotlin.math.ceil(secFullW * secScale).toInt().coerceAtLeast(1)
                val secH = kotlin.math.ceil(secFullH * secScale).toInt().coerceAtLeast(1)
                recordingBackdrop = secBackdrop
                recordingScale = secScale
                recordingPadding = secPad
                recordLayer(
                    this@DrawBackdropNode,
                    secLayer!!,
                    size = IntSize(secW, secH),
                    block = recordBackdropBlock
                )
            } else {
                true
            }
            recordingBackdrop = null
            if (recorded && secRecorded) {
                cachedBackdropVersion = version
                cachedSecBackdrop = secBackdrop
                cachedSecBackdropVersion = secVersion
                cachedLayerW = size.width
                cachedLayerH = size.height
                cachedLayerPadding = padding
                cachedEffectVersion = effectVersion
                cachedSampleTopLeft = topLeft
                cachedSampleBottomRight = bottomRight
                hasCachedLayer = true
            }
        }
    }

    private fun DrawScope.drawPreparedBackdropLayers() {
        val layer = graphicsLayer
        val secLayer = secondaryGraphicsLayer
        val secActive = secLayer != null &&
            effectScope.secondaryAlpha > 0.001f &&
            (secLayer.renderEffect != null || effectScope.secondaryBackdrop != null)
        val padding = padding
        val scale = effectScope.downsampleScale
        val secScale = effectScope.secondaryDownsampleScale
        val secPad = effectScope.secondaryPadding

        // 直采：既没有 RenderEffect（无模糊/折射运算）也没有 padding（不需要外扩），
        // 录进离屏缓冲再画出来就是纯粹白搬一次 —— 直接在当前 canvas 上采样
        if (layer == null || (padding == 0f && layer.renderEffect == null && !secActive)) {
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
            return
        }

        drawDownsampledLayer(layer, padding, scale)
        if (secActive) {
            drawDownsampledLayer(secLayer!!, secPad, secScale)
        }
    }

    private val drawBackdropLayer: DrawScope.() -> Unit = {
        prepareBackdropLayers()
        drawPreparedBackdropLayers()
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
                    path = (path ?: androidx.compose.ui.graphics.Path()).apply {
                        rewind()
                        addRoundRect(rr)
                    }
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
        val exported = exportedBackdrop
        val shouldExport = exported != null && exportEnabled?.invoke() != false
        if (exported != null && !shouldExport) {
            exported.graphicsLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            hasFreshExport = false
        }

        // 将导出层切为 Offscreen 离屏纹理并先录再贴屏：
        // - 先在顶层 prepareBackdropLayers()，避免在 exported.record 内嵌套子 layer.record；
        // - 带有 RenderEffect 的层（如顶栏渐进模糊 20-tap AGSL、底栏双层柔雾玻璃）只光栅化一遍；
        // - 屏幕上贴图 + 下游玻璃控件（顶栏按钮、底栏按压放大镜）均直接复用该离屏纹理，不再重跑 RenderEffect。
        if (shouldExport && onDrawFront == null) {
            exported.graphicsLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            val targetSize = size.toIntSize()
            val currentVersion = backdrop.contentVersion
            val reuseFrozenExport = shouldReuseFrozenBackdropSample(
                frozen = freezeSample?.invoke() == true,
                hasCachedLayer = hasFreshExport && exported.contentVersion > 0,
                cachedBackdropVersion = exportedBackdropVersion,
                currentBackdropVersion = currentVersion,
            ) &&
                exportedEffectVersion == effectVersion &&
                exported.graphicsLayer.size == targetSize
            val canBlitExported = if (reuseFrozenExport) {
                true
            } else {
                prepareBackdropLayers()
                val recorded = recordLayer(this@DrawBackdropNode, exported.graphicsLayer, targetSize) {
                    onDrawBehind?.invoke(this)
                    drawPreparedBackdropLayers()
                    onDrawSurface?.invoke(this)
                }
                if (recorded) {
                    hasFreshExport = true
                    exportedBackdropVersion = currentVersion
                    exportedEffectVersion = effectVersion
                    exported.contentVersion++
                }
                recorded
            }
            if (canBlitExported) {
                drawLayer(exported.graphicsLayer)
            } else {
                onDrawBehind?.invoke(this)
                drawPreparedBackdropLayers()
                onDrawSurface?.invoke(this)
            }
            drawContent()
            return
        }

        // 静态/低频变动的独立玻璃卡（如主页私人电台）：把已执行完 RenderEffect 的最终表面固化到
        // 无 RenderEffect 的 Offscreen 持久层，背景未变化时每帧（含被顶/底栏条带采样时）只需单次贴图，
        // 避免 HWUI 反复重跑 vibrancy + blur + lens。
        val layer = graphicsLayer
        val secLayer = secondaryGraphicsLayer
        val secActive = secLayer != null &&
            effectScope.secondaryAlpha > 0.001f &&
            (secLayer.renderEffect != null || effectScope.secondaryBackdrop != null)
        val hasRenderEffectWork = layer != null && (padding != 0f || layer.renderEffect != null || secActive)
        if (cacheRenderedSurface && !shouldExport && onDrawFront == null && hasRenderEffectWork) {
            val surfaceLayer = obtainCachedSurfaceLayer()
            surfaceLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            surfaceLayer.renderEffect = null
            val targetSize = size.toIntSize()
            val version = backdrop.contentVersion
            val secBackdrop = effectScope.secondaryBackdrop ?: backdrop
            val secVersion = secBackdrop.contentVersion
            val frozen = freezeSample?.invoke() == true
            val coords = layoutCoordinates
            val topLeft = backdrop.sampleBoundsTopLeft(coords)
            val bottomRight = backdrop.sampleBoundsBottomRight(coords, size)
            val canReuseBaked = hasCachedSurface &&
                surfaceLayer.size == targetSize &&
                layerBlock == null &&
                cachedSurfaceEffectVersion == effectVersion &&
                (shouldReuseFrozenBackdropSample(frozen, true, cachedSurfaceBackdropVersion, version) ||
                    (cachedSurfaceBackdropVersion == version &&
                        cachedSurfaceSecBackdrop === secBackdrop &&
                        cachedSurfaceSecBackdropVersion == secVersion &&
                        cachedSurfaceSampleTopLeft == topLeft &&
                        cachedSurfaceSampleBottomRight == bottomRight))
            val canBlitBaked = if (canReuseBaked) {
                true
            } else {
                prepareBackdropLayers()
                val recorded = recordLayer(this@DrawBackdropNode, surfaceLayer, targetSize) {
                    onDrawBehind?.invoke(this)
                    drawPreparedBackdropLayers()
                    onDrawSurface?.invoke(this)
                }
                if (recorded) {
                    hasCachedSurface = true
                    cachedSurfaceBackdropVersion = version
                    cachedSurfaceSecBackdrop = secBackdrop
                    cachedSurfaceSecBackdropVersion = secVersion
                    cachedSurfaceEffectVersion = effectVersion
                    cachedSurfaceSampleTopLeft = topLeft
                    cachedSurfaceSampleBottomRight = bottomRight
                }
                recorded
            }
            if (canBlitBaked) {
                drawLayer(surfaceLayer)
            } else {
                onDrawBehind?.invoke(this)
                drawPreparedBackdropLayers()
                onDrawSurface?.invoke(this)
            }
            drawContent()
            return
        } else if (hasCachedSurface || cachedSurfaceLayer != null) {
            cachedSurfaceLayer?.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            hasCachedSurface = false
        }

        onDrawBehind?.invoke(this)
        drawBackdropLayer()
        onDrawSurface?.invoke(this)
        drawContent()
        onDrawFront?.invoke(this)

        if (shouldExport) {
            val currentVersion = backdrop.contentVersion
            if (shouldReuseFrozenBackdropSample(
                    frozen = freezeSample?.invoke() == true,
                    hasCachedLayer = hasFreshExport && exported.contentVersion > 0,
                    cachedBackdropVersion = exportedBackdropVersion,
                    currentBackdropVersion = currentVersion,
                ) &&
                exportedEffectVersion == effectVersion &&
                exported.graphicsLayer.size == size.toIntSize()
            ) {
                return
            }
            exported.graphicsLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            val recorded = recordLayer(this@DrawBackdropNode, exported.graphicsLayer) {
                onDrawBehind?.invoke(this)
                drawPreparedBackdropLayers()
                onDrawSurface?.invoke(this)
                onDrawFront?.invoke(this)
            }
            if (recorded) {
                hasFreshExport = true
                exportedBackdropVersion = currentVersion
                exportedEffectVersion = effectVersion
                exported.contentVersion++
            }
        }
    }

    fun syncCoordinatesForBackdrop() {
        if (backdrop.isCoordinatesDependent) {
            val current = layoutCoordinates
            if (current == null || !current.isAttached) {
                val restored = lastAttachedCoordinates?.takeIf { it.isAttached }
                    ?: if (isAttached) runCatching { requireLayoutCoordinates() }.getOrNull()?.takeIf { it.isAttached } else null
                if (restored != null) {
                    layoutCoordinates = restored
                }
            }
        } else if (layoutCoordinates != null) {
            layoutCoordinates = null
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            lastAttachedCoordinates = coordinates
            if (backdrop.isCoordinatesDependent) {
                if (shouldReuseFrozenBackdropSample(
                        frozen = freezeSample?.invoke() == true,
                        hasCachedLayer = hasCachedLayer,
                        cachedBackdropVersion = cachedBackdropVersion,
                        currentBackdropVersion = backdrop.contentVersion,
                    )
                ) {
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
            secondaryGraphicsLayer?.let { sec ->
                sec.renderEffect = null
                sec.alpha = 0f
                sec.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            }
            padding = 0f
            return
        }

        effectScope.apply(effects)
        val effect = effectScope.renderEffect
        val secEffect = effectScope.secondaryRenderEffect
        val secAlpha = effectScope.secondaryAlpha.coerceIn(0f, 1f)
        val hasSecondary = (secEffect != null || effectScope.secondaryBackdrop != null) && secAlpha > 0.001f

        // 只有真要离屏运算（RenderEffect）或要外扩（padding）时才建层。
        // 折射关闭 / 共享烘焙模糊这类「直采」路径整条都不碰离屏缓冲，
        // 几十张课卡就省下几十个 GraphicsLayer 的创建与释放。
        if (effect != null || hasSecondary || effectScope.padding != 0f) {
            val layer = obtainGraphicsLayer()
            layer.renderEffect = effect
            // RenderEffect 降采样层（底栏 453×72、迷你条 453×54、顶栏 522×190、圆钮 53×53）
            // 显式开启硬件持久层缓存（Offscreen），未重新录制时 HardwareUI 直接贴缓存纹理，
            // 避免静止/冻结帧每帧重放 1280×2772 backdrop 显示列表并重跑 AGSL 模糊折射。
            layer.compositingStrategy = if (effect != null || hasSecondary) {
                androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            } else {
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            }
        } else {
            graphicsLayer?.let { layer ->
                layer.renderEffect = null
                layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            }
        }

        if (hasSecondary) {
            val secLayer = obtainSecondaryGraphicsLayer()
            secLayer.renderEffect = secEffect
            secLayer.alpha = secAlpha
            secLayer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        } else {
            secondaryGraphicsLayer?.let { sec ->
                sec.renderEffect = null
                sec.alpha = 0f
                sec.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            }
        }

        padding = effectScope.padding
        effectVersion++
    }

    private fun obtainGraphicsLayer(): GraphicsLayer {
        return graphicsLayer
            ?: requireGraphicsContext().createGraphicsLayer().also { graphicsLayer = it }
    }

    private fun obtainSecondaryGraphicsLayer(): GraphicsLayer {
        return secondaryGraphicsLayer
            ?: requireGraphicsContext().createGraphicsLayer().also { secondaryGraphicsLayer = it }
    }

    private fun obtainCachedSurfaceLayer(): GraphicsLayer {
        return cachedSurfaceLayer
            ?: requireGraphicsContext().createGraphicsLayer().also { cachedSurfaceLayer = it }
    }

    override fun onAttach() {
        observeEffects()
    }

    override fun onDetach() {
        graphicsLayer?.let { layer ->
            requireGraphicsContext().releaseGraphicsLayer(layer)
            graphicsLayer = null
        }
        secondaryGraphicsLayer?.let { sec ->
            requireGraphicsContext().releaseGraphicsLayer(sec)
            secondaryGraphicsLayer = null
        }
        cachedSurfaceLayer?.let { baked ->
            requireGraphicsContext().releaseGraphicsLayer(baked)
            cachedSurfaceLayer = null
        }

        effectScope.reset()
        layoutCoordinates = null
        lastAttachedCoordinates = null
        exportedBackdrop?.let {
            it.graphicsLayer.compositingStrategy =
                androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
            it.layerCoordinates = null
        }
        clipPathCache = null
        hasCachedLayer = false
        cachedSecBackdrop = null
        cachedSecBackdropVersion = -1
        hasFreshExport = false
        exportedBackdropVersion = -1
        hasCachedSurface = false
        cachedSurfaceBackdropVersion = -1
        cachedSurfaceSecBackdrop = null
        cachedSurfaceSecBackdropVersion = -1
    }
}

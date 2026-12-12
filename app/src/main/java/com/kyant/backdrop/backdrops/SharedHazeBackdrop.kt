package com.kyant.backdrop.backdrops

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.effects.sigmaToAndroidBlurRadiusPx
import com.kyant.backdrop.internal.InverseLayerScope
import com.kyant.backdrop.internal.recordLayer
import com.kyant.backdrop.isRenderEffectSupported
import kotlin.math.abs
import kotlin.math.ceil

/**
 * 挂接在 [LayerBackdrop] 上的共享 `0.5×` 预模糊柔雾层。
 *
 * 供同一采样源下多个共处一块条带的双层液态玻璃控件（如底部的底栏 `LiquidBottomTabs`
 * 与迷你播放器 `PlayerShell`）复用同一趟 `BlurEffect`：
 * - 生产端对 [source] 裁剪后的离屏条带降采样并只执行 **1 次** `BlurEffect`，烘焙进
 *   `renderEffect == null` 的持久离屏层 [bakedLayer]；
 * - 消费端副层若与当前 [bakedSigmaPx] / [bakedScale] 一致，直接跳过各自的 6 趟金字塔模糊，
 *   仅在 1:1 采到的预模糊纹理上跑单趟 `lens(saturation)`，视觉完全无损、每帧直省 6 趟 `OpsTask`。
 */
@Stable
class SharedHazeBackdrop internal constructor(
    internal val source: LayerBackdrop,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    internal var bakedLayer: GraphicsLayer? by mutableStateOf(null)
        private set

    internal var bakedScale: Float by mutableFloatStateOf(0.5f)
        private set

    internal var bakedSigmaPx: Float by mutableFloatStateOf(0f)
        private set

    internal var recordedOffsetX: Float = 0f
        private set

    internal var recordedOffsetY: Float = 0f
        private set

    override var contentVersion: Int = 0
        internal set

    private var inverseLayerScope: InverseLayerScope? = null

    internal fun matches(sigmaPx: Float, downsampleScale: Float): Boolean {
        return bakedLayer != null &&
            isSharedHazeMatching(
                bakedSigmaPx = bakedSigmaPx,
                requestedSigmaPx = sigmaPx,
                bakedScale = bakedScale,
                requestedScale = downsampleScale,
            )
    }

    internal fun publish(
        layer: GraphicsLayer,
        scale: Float,
        sigmaPx: Float,
        offsetX: Float,
        offsetY: Float,
    ) {
        if (bakedLayer !== layer) bakedLayer = layer
        if (bakedScale != scale) bakedScale = scale
        if (abs(bakedSigmaPx - sigmaPx) >= 0.01f) bakedSigmaPx = sigmaPx
        recordedOffsetX = offsetX
        recordedOffsetY = offsetY
        contentVersion++
    }

    internal fun clear() {
        if (bakedLayer != null) bakedLayer = null
        if (bakedSigmaPx != 0f) bakedSigmaPx = 0f
        recordedOffsetX = 0f
        recordedOffsetY = 0f
    }

    override fun sampleBoundsTopLeft(coordinates: LayoutCoordinates?): androidx.compose.ui.geometry.Offset =
        source.sampleBoundsTopLeft(coordinates)

    override fun sampleBoundsBottomRight(
        coordinates: LayoutCoordinates?,
        size: androidx.compose.ui.geometry.Size,
    ): androidx.compose.ui.geometry.Offset =
        source.sampleBoundsBottomRight(coordinates, size)

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val coords = coordinates ?: return
        val layerCoords = source.layerCoordinates ?: return
        val baked = bakedLayer ?: return
        val scale = bakedScale
        withTransform({
            if (layerBlock != null) {
                with(obtainInverseLayerScope()) { inverseTransform(density, layerBlock) }
            }
            val offset = try {
                layerCoords.localPositionOf(coords)
            } catch (_: Exception) {
                coords.positionInWindow() - layerCoords.positionInWindow()
            }
            translate(-offset.x + recordedOffsetX, -offset.y + recordedOffsetY)
            if (scale != 1f) {
                scale(
                    scaleX = 1f / scale,
                    scaleY = 1f / scale,
                    pivot = androidx.compose.ui.geometry.Offset.Zero,
                )
            }
        }) {
            drawLayer(baked)
        }
    }

    private fun obtainInverseLayerScope(): InverseLayerScope {
        return inverseLayerScope?.apply { reset() }
            ?: InverseLayerScope().also { inverseLayerScope = it }
    }
}

internal fun isSharedHazeMatching(
    bakedSigmaPx: Float,
    requestedSigmaPx: Float,
    bakedScale: Float,
    requestedScale: Float,
): Boolean {
    if (bakedSigmaPx <= 0.001f || requestedSigmaPx <= 0.001f) return false
    return abs(bakedSigmaPx - requestedSigmaPx) < 0.5f &&
        abs(bakedScale - requestedScale) < 0.001f
}

/**
 * 挂在 `.layerBackdrop(source, ...)` **外侧**（之前），在每帧 [source] 录制完成后，
 * 将其条带按 [downsampleScale] 降采样并统一烘焙一份 [sigmaPx] 柔雾层挂到 `source.sharedHazeBackdrop`。
 */
fun Modifier.recordSharedHaze(
    source: LayerBackdrop,
    sigmaPx: DrawScope.() -> Float,
    downsampleScale: Float = 0.5f,
    enabled: (() -> Boolean)? = null,
): Modifier = this then SharedHazeRecorderElement(
    source = source,
    sigmaPx = sigmaPx,
    downsampleScale = downsampleScale,
    enabled = enabled,
)

private class SharedHazeRecorderElement(
    val source: LayerBackdrop,
    val sigmaPx: DrawScope.() -> Float,
    val downsampleScale: Float,
    val enabled: (() -> Boolean)?,
) : ModifierNodeElement<SharedHazeRecorderNode>() {

    override fun create(): SharedHazeRecorderNode =
        SharedHazeRecorderNode(source, sigmaPx, downsampleScale, enabled)

    override fun update(node: SharedHazeRecorderNode) {
        if (node.source !== source) {
            node.detachFromSource()
            node.source = source
            node.rebindSource()
        }
        node.sigmaPx = sigmaPx
        node.downsampleScale = downsampleScale
        node.enabled = enabled
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "recordSharedHaze"
        properties["source"] = source
        properties["downsampleScale"] = downsampleScale
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SharedHazeRecorderElement) return false
        if (source !== other.source) return false
        if (sigmaPx !== other.sigmaPx) return false
        if (downsampleScale != other.downsampleScale) return false
        if (enabled !== other.enabled) return false
        return true
    }

    override fun hashCode(): Int {
        var result = source.hashCode()
        result = 31 * result + sigmaPx.hashCode()
        result = 31 * result + downsampleScale.hashCode()
        result = 31 * result + (enabled?.hashCode() ?: 0)
        return result
    }
}

private class SharedHazeRecorderNode(
    var source: LayerBackdrop,
    var sigmaPx: DrawScope.() -> Float,
    var downsampleScale: Float,
    var enabled: (() -> Boolean)?,
) : DrawModifierNode, Modifier.Node() {

    private var sharedHaze: SharedHazeBackdrop = SharedHazeBackdrop(source)
    private var blurLayer: GraphicsLayer? = null
    private var bakedLayer: GraphicsLayer? = null

    private var hasBaked = false
    private var bakedSourceVersion = -1
    private var bakedW = 0
    private var bakedH = 0
    private var bakedSigmaPx = Float.NaN
    private var bakedScale = Float.NaN
    private var bakedOffsetX = Float.NaN
    private var bakedOffsetY = Float.NaN
    private var lastBlurRadiusPx = Float.NaN

    fun detachFromSource() {
        sharedHaze.clear()
        if (source.sharedHazeBackdrop === sharedHaze) {
            source.sharedHazeBackdrop = null
        }
        hasBaked = false
        bakedSourceVersion = -1
    }

    fun rebindSource() {
        sharedHaze = SharedHazeBackdrop(source)
        hasBaked = false
        bakedSourceVersion = -1
    }

    private fun disableOutput() {
        sharedHaze.clear()
        if (source.sharedHazeBackdrop === sharedHaze) {
            source.sharedHazeBackdrop = null
        }
        blurLayer?.compositingStrategy = CompositingStrategy.Auto
        bakedLayer?.compositingStrategy = CompositingStrategy.Auto
        hasBaked = false
        bakedSourceVersion = -1
    }

    override fun ContentDrawScope.draw() {
        // 先执行内层 .layerBackdrop(source, ...)，确保 source.graphicsLayer 已是本帧最新内容。
        drawContent()

        if (!isRenderEffectSupported() || enabled?.invoke() == false) {
            disableOutput()
            return
        }

        val sigma = sigmaPx(this)
        val scale = downsampleScale
        if (sigma <= 0.001f || scale <= 0.001f) {
            disableOutput()
            return
        }

        val srcVersion = source.contentVersion
        if (srcVersion <= 0) return

        val srcLayer = source.graphicsLayer
        val srcSize = srcLayer.size
        if (srcSize.width <= 0 || srcSize.height <= 0) return

        val targetW = ceil(srcSize.width * scale).toInt().coerceAtLeast(1)
        val targetH = ceil(srcSize.height * scale).toInt().coerceAtLeast(1)
        val offsetX = source.recordedOffsetX
        val offsetY = source.recordedOffsetY

        val canReuse = hasBaked &&
            bakedSourceVersion == srcVersion &&
            bakedW == targetW &&
            bakedH == targetH &&
            abs(bakedSigmaPx - sigma) < 0.01f &&
            bakedScale == scale &&
            bakedOffsetX == offsetX &&
            bakedOffsetY == offsetY

        if (canReuse) {
            if (source.sharedHazeBackdrop !== sharedHaze) {
                source.sharedHazeBackdrop = sharedHaze
            }
            return
        }

        val blur = blurLayer ?: return
        val baked = bakedLayer ?: return
        val targetSize = IntSize(targetW, targetH)

        val blurRadiusPx = sigmaToAndroidBlurRadiusPx(sigma * scale).coerceAtMost(100f)
        if (lastBlurRadiusPx != blurRadiusPx) {
            lastBlurRadiusPx = blurRadiusPx
            blur.renderEffect = BlurEffect(
                renderEffect = null,
                radiusX = blurRadiusPx,
                radiusY = blurRadiusPx,
                edgeTreatment = TileMode.Clamp,
            )
        }
        blur.compositingStrategy = CompositingStrategy.Offscreen
        baked.compositingStrategy = CompositingStrategy.Offscreen
        baked.renderEffect = null

        val step1 = recordLayer(this@SharedHazeRecorderNode, blur, targetSize) {
            val canvas = drawContext.canvas
            canvas.save()
            if (scale != 1f) {
                canvas.scale(scale, scale)
            }
            drawLayer(srcLayer)
            canvas.restore()
        }
        if (!step1) return

        val step2 = recordLayer(this@SharedHazeRecorderNode, baked, targetSize) {
            drawLayer(blur)
        }
        if (!step2) return

        hasBaked = true
        bakedSourceVersion = srcVersion
        bakedW = targetW
        bakedH = targetH
        bakedSigmaPx = sigma
        bakedScale = scale
        bakedOffsetX = offsetX
        bakedOffsetY = offsetY

        sharedHaze.publish(
            layer = baked,
            scale = scale,
            sigmaPx = sigma,
            offsetX = offsetX,
            offsetY = offsetY,
        )
        if (source.sharedHazeBackdrop !== sharedHaze) {
            source.sharedHazeBackdrop = sharedHaze
        }
    }

    override fun onAttach() {
        val ctx = requireGraphicsContext()
        blurLayer = ctx.createGraphicsLayer()
        bakedLayer = ctx.createGraphicsLayer()
        hasBaked = false
        lastBlurRadiusPx = Float.NaN
    }

    override fun onDetach() {
        detachFromSource()
        val ctx = requireGraphicsContext()
        blurLayer?.let {
            ctx.releaseGraphicsLayer(it)
            blurLayer = null
        }
        bakedLayer?.let {
            ctx.releaseGraphicsLayer(it)
            bakedLayer = null
        }
        lastBlurRadiusPx = Float.NaN
    }
}

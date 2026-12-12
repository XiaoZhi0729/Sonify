package com.kyant.backdrop.backdrops

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.internal.recordLayer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * @param recordKey 被录制内容的指纹（壁纸 bitmap / 缩放 / 偏移 / 亮度 / 主题色等）。
 *   传了它且值没变时，说明这一帧录出来的内容和上一帧逐像素相同，可以整段跳过 ——
 *   滑动课表时壁纸是静止的，每帧重录一次全屏层纯属白烧。
 *   传 null（默认）保持原行为：每帧录制。
 *   注意：指纹必须覆盖所有能改变被录制内容的因素，否则会用到过期采样。
 * @param mustRecord draw 阶段强制录制谓词。返回 true 时即使 recordKey 未变也重录。
 *   用于「结构稳定但滚动/动画仍在改像素」的主内容 liquidGlass：谓词里读 ScrollState/Animatable，
 *   不进组合，滚动帧只多一次比较。引用须 remember 稳定，否则每次重组 update→markNeedsRecord，跳过失效。
 */
fun Modifier.layerBackdrop(
    backdrop: LayerBackdrop,
    recordKey: Any? = null,
    mustRecord: (() -> Boolean)? = null,
    enabled: (() -> Boolean)? = null,
    clipRect: (DrawScope.() -> Rect?)? = null
): Modifier =
    this then LayerBackdropElement(backdrop, recordKey, mustRecord, enabled, clipRect)

private class LayerBackdropElement(
    val backdrop: LayerBackdrop,
    val recordKey: Any? = null,
    val mustRecord: (() -> Boolean)? = null,
    val enabled: (() -> Boolean)? = null,
    val clipRect: (DrawScope.() -> Rect?)? = null
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode {
        return LayerBackdropNode(backdrop, recordKey, mustRecord, enabled, clipRect)
    }

    override fun update(node: LayerBackdropNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.graphicsLayer.compositingStrategy = CompositingStrategy.Auto
            node.backdrop.recordedOffsetX = 0f
            node.backdrop.recordedOffsetY = 0f
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
        }
        node.recordKey = recordKey
        node.mustRecord = mustRecord
        node.enabled = enabled
        node.clipRect = clipRect
        node.markNeedsRecord()
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false

        if (backdrop != other.backdrop) return false
        if (recordKey != other.recordKey) return false
        // mustRecord / enabled / clipRect 按引用比较：remember 出来的稳定 lambda 才能让 equals 为 true
        if (mustRecord !== other.mustRecord) return false
        if (enabled !== other.enabled) return false
        if (clipRect !== other.clipRect) return false

        return true
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + (recordKey?.hashCode() ?: 0)
        result = 31 * result + (mustRecord?.hashCode() ?: 0)
        result = 31 * result + (enabled?.hashCode() ?: 0)
        result = 31 * result + (clipRect?.hashCode() ?: 0)
        return result
    }
}

private var activeParentRecordDepth = 0

internal data class CroppedBackdropStrip(
    val offsetX: Float,
    val offsetY: Float,
    val width: Int,
    val height: Int,
)

/**
 * 将 `clipRect` 规整到节点 `[0..fullSize]` 像素网格内的离屏条带区域。
 * 规整到整数边界后：
 * - 离屏条带本身与屏幕 1:1 像素对齐，保持 0.5x 柔雾盒式降采样零闪烁；
 * - 下游通过 `translate(-offset + recordedOffset)` 采样时与未裁剪路径完全逐像素等价。
 */
internal fun computeCroppedBackdropStrip(
    clip: Rect,
    fullSize: Size,
): CroppedBackdropStrip? {
    if (fullSize.width <= 0f || fullSize.height <= 0f) return null
    val left = floor(clip.left).coerceIn(0f, fullSize.width)
    val top = floor(clip.top).coerceIn(0f, fullSize.height)
    val right = ceil(clip.right).coerceIn(left, fullSize.width)
    val bottom = ceil(clip.bottom).coerceIn(top, fullSize.height)
    val stripW = (right - left).roundToInt()
    val stripH = (bottom - top).roundToInt()
    if (stripW <= 0 || stripH <= 0) return null
    return CroppedBackdropStrip(
        offsetX = left,
        offsetY = top,
        width = stripW,
        height = stripH,
    )
}

internal enum class LayerBackdropRecordDecision {
    /** 跳过录制（禁用、无需重录，或已在父级录制二遍中由首遍录完的嵌套层）。 */
    SKIP_RECORD,

    /** 单遍直出：录制进 layer 后直接 drawLayer 上屏，不屏蔽子树里的嵌套 layerBackdrop。 */
    RECORD_AND_BLIT,

    /** 双遍路径：先画屏幕（让子 RenderNode 与嵌套 layerBackdrop 正常录制），再录进 layer。 */
    DRAW_FIRST_THEN_RECORD,
}

internal fun decideLayerBackdropDraw(
    enabled: Boolean,
    shouldRecord: Boolean,
    contentOnlyCapture: Boolean,
    hasClipRect: Boolean,
    activeParentRecordDepth: Int,
    hasRecordedBefore: Boolean,
): LayerBackdropRecordDecision {
    if (!enabled || !shouldRecord) return LayerBackdropRecordDecision.SKIP_RECORD
    // 只有已录制过的嵌套层才在父级二遍录制时跳过重录；从未录过（contentVersion == 0）
    // 必须放行录制，避免内层 graphicsLayer 永久保持空白。
    if (activeParentRecordDepth > 0 && hasRecordedBefore) {
        return LayerBackdropRecordDecision.SKIP_RECORD
    }
    return if (contentOnlyCapture && !hasClipRect) {
        LayerBackdropRecordDecision.RECORD_AND_BLIT
    } else {
        LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD
    }
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop,
    var recordKey: Any? = null,
    var mustRecord: (() -> Boolean)? = null,
    var enabled: (() -> Boolean)? = null,
    var clipRect: (DrawScope.() -> Rect?)? = null
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var needsRecord = true
    private var recordedW = 0
    private var recordedH = 0
    private var lastAttachedCoordinates: LayoutCoordinates? = null

    fun markNeedsRecord() { needsRecord = true }

    private fun syncLayerCoordinates(coordinates: LayoutCoordinates) {
        val prev = backdrop.layerCoordinates
        // LayoutCoordinates 通常按实例比较 equals。位置/尺寸未变时不要换实例，
        // 否则下游读 layerCoordinates 的 draw 节点会被无意义地整批 invalidate。
        val changed = prev == null ||
            prev.isAttached != coordinates.isAttached ||
            prev.positionInWindow() != coordinates.positionInWindow() ||
            prev.size != coordinates.size
        if (changed) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun ContentDrawScope.draw() {
        val isEnabled = enabled?.invoke() != false
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        val force = if (isEnabled) mustRecord?.invoke() == true else false
        val shouldRecord = isEnabled &&
            (recordKey == null || force || needsRecord || recordedW != w || recordedH != h)
        if (isEnabled) {
            lastAttachedCoordinates?.takeIf { it.isAttached }?.let { syncLayerCoordinates(it) }
        }
        val clip = if (shouldRecord) clipRect?.invoke(this@draw) else null

        val decision = decideLayerBackdropDraw(
            enabled = isEnabled,
            shouldRecord = shouldRecord,
            contentOnlyCapture = backdrop.contentOnlyCapture,
            hasClipRect = clip != null,
            activeParentRecordDepth = activeParentRecordDepth,
            hasRecordedBefore = backdrop.contentVersion > 0,
        )

        when (decision) {
            LayerBackdropRecordDecision.SKIP_RECORD -> {
                if (backdrop.contentOnlyCapture) {
                    backdrop.onDraw(this@draw)
                } else {
                    drawContent()
                }
            }

            LayerBackdropRecordDecision.RECORD_AND_BLIT -> {
                // 单遍直出只会遍历子树一次，不递增 activeParentRecordDepth，
                // 让子树中的嵌套 layerBackdrop（如 LiquidSwitch 的 trackBackdrop）在本次遍历中完成录制。
                backdrop.graphicsLayer.compositingStrategy = CompositingStrategy.Auto
                val recorded = recordLayer(this@LayerBackdropNode, backdrop.graphicsLayer) {
                    backdrop.onDraw(this@draw)
                }
                if (recorded) {
                    backdrop.recordedOffsetX = 0f
                    backdrop.recordedOffsetY = 0f
                    needsRecord = false
                    recordedW = w
                    recordedH = h
                    backdrop.contentVersion++
                    drawLayer(backdrop.graphicsLayer)
                } else {
                    backdrop.onDraw(this@draw)
                }
            }

            LayerBackdropRecordDecision.DRAW_FIRST_THEN_RECORD -> {
                // 对齐上游 AndroidLiquidGlass 2.0.0：双遍路径必须先正常画屏、再录制离屏层。
                // 否则子级 RenderNode（如 MainActivity 的 page graphicsLayer / NavHost / clip）
                // 会在父级录制期（depth > 0）被首次构建并标记 clean，嵌套 layerBackdrop 被跳过后，
                // 第二遍画屏直接回放已 clean 的 RenderNode，导致内层 graphicsLayer 永久为空。
                if (backdrop.contentOnlyCapture) {
                    backdrop.onDraw(this@draw)
                } else {
                    drawContent()
                }
                val strip = if (clip != null) computeCroppedBackdropStrip(clip, size) else null
                val fullSize = size
                // 有裁剪条带（顶栏 200dp / 底栏 ~180dp）时，将背景层缩小并切为 Offscreen 离屏条带：
                // HWUI 只光栅化该条带 1 遍，所有顶/底玻璃层（Sharp + Haze + 渐进模糊）采样时
                // 只需单次纹理贴图，避免每帧重复回放整页 1280×2772 LazyColumn DisplayList 5~7 遍。
                backdrop.graphicsLayer.compositingStrategy = if (strip != null) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
                activeParentRecordDepth++
                val recorded = try {
                    if (strip != null) {
                        recordLayer(
                            this@LayerBackdropNode,
                            backdrop.graphicsLayer,
                            size = IntSize(strip.width, strip.height),
                        ) {
                            // 恢复 fullSize，保证 onDraw 内的全屏底色 / tripleCanvasBrush 及子内容
                            // 仍按完整页面尺寸绘制，再由平移 + 裁剪把目标条带精确落进离屏纹理。
                            val stripSize = this@draw.drawContext.size
                            this@draw.drawContext.size = fullSize
                            try {
                                val canvas = this@draw.drawContext.canvas
                                canvas.save()
                                canvas.clipRect(
                                    0f,
                                    0f,
                                    strip.width.toFloat(),
                                    strip.height.toFloat(),
                                )
                                canvas.translate(-strip.offsetX, -strip.offsetY)
                                try {
                                    backdrop.onDraw(this@draw)
                                } finally {
                                    canvas.restore()
                                }
                            } finally {
                                this@draw.drawContext.size = stripSize
                            }
                        }
                    } else {
                        recordLayer(this@LayerBackdropNode, backdrop.graphicsLayer) {
                            backdrop.onDraw(this@draw)
                        }
                    }
                } finally {
                    activeParentRecordDepth--
                }
                if (recorded) {
                    backdrop.recordedOffsetX = strip?.offsetX ?: 0f
                    backdrop.recordedOffsetY = strip?.offsetY ?: 0f
                    needsRecord = false
                    recordedW = w
                    recordedH = h
                    backdrop.contentVersion++
                }
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            lastAttachedCoordinates = coordinates
            if (enabled?.invoke() == false && backdrop.layerCoordinates != null) {
                return
            }
            syncLayerCoordinates(coordinates)
        }
    }

    override fun onDetach() {
        lastAttachedCoordinates = null
        backdrop.graphicsLayer.compositingStrategy = CompositingStrategy.Auto
        backdrop.recordedOffsetX = 0f
        backdrop.recordedOffsetY = 0f
        backdrop.layerCoordinates = null
    }
}

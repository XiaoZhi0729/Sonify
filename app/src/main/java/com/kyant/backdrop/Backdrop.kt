package com.kyant.backdrop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density

interface Backdrop {

    val isCoordinatesDependent: Boolean

    /**
     * **已烘焙**的模糊源层：模糊结果在预渲染时就固化进这张层，
     * 采样侧 drawLayer 时不再有任何模糊运算。
     *
     * 非 null 时实现应当在 [drawBackdrop] 里画它，而不是原始源层。
     */
    val blurredLayer: GraphicsLayer? get() = null

    /**
     * 源内容版本号。
     * 保留仅为兼容：采样链路已回退到源库实现（每帧独立录制），不再用它做跳过判断。
     */
    val contentVersion: Int get() = 0

    /**
     * 采样缓存键的左上角坐标（默认回退窗口坐标）。
     * [com.kyant.backdrop.backdrops.LayerBackdrop] 等源层可覆盖为「相对源层坐标系」的坐标，
     * 使容器整体平移/缩放（如 Mochi 容器变形、预测性返回）时无损命中离屏模糊/折射缓存。
     */
    fun sampleBoundsTopLeft(coordinates: LayoutCoordinates?): Offset =
        if (isCoordinatesDependent) {
            coordinates?.takeIf { it.isAttached }?.positionInWindow() ?: Offset.Unspecified
        } else {
            Offset.Zero
        }

    /**
     * 采样缓存键的右下角坐标（与 [sampleBoundsTopLeft] 配对，用于感知相对缩放变化）。
     */
    fun sampleBoundsBottomRight(coordinates: LayoutCoordinates?, size: Size): Offset =
        if (isCoordinatesDependent) {
            val topLeft = coordinates?.takeIf { it.isAttached }?.positionInWindow()
                ?: return Offset.Unspecified
            Offset(topLeft.x + size.width, topLeft.y + size.height)
        } else {
            Offset.Zero
        }

    fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)? = null
    )
}

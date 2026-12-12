package com.kyant.backdrop

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.backdrops.SharedHazeBackdrop

// 离屏模糊缓冲的降采样比例。模糊/折射在低分辨率缓冲上运算后放大回原尺寸，
// 可显著降低 GPU 采样成本（成本按 1/scale² 下降）。0.42f 为固定降采样。
internal const val DOWNSAMPLE_SCALE = 0.42f

sealed interface BackdropEffectScope : Density, RuntimeShaderCache {

    val size: Size

    /**
     * 当前离屏模糊缓冲的降采样比例。
     *
     * 默认 0.38f（约 14.4% 像素面积），可在 effects 块内按需覆盖（如顶栏渐进模糊设为 1f 以保持 0 模糊尾部锐利）。
     */
    var downsampleScale: Float

    val layoutDirection: LayoutDirection

    val shape: Shape

    var padding: Float

    var renderEffect: RenderEffect?

    /** 副柔雾层 RenderEffect（用于 iOS 27 双层朦胧：清晰主层 + 降采样大模糊副层叠画，规避 createBlendModeEffect 闪烁与裁剪丢模糊） */
    var secondaryRenderEffect: RenderEffect?

    /** 副柔雾层离屏降采样比例（默认 0.5f，精确 1:2 盒式降采样避免非整数抽样跳变闪烁） */
    var secondaryDownsampleScale: Float

    /** 副柔雾层独立外扩采样区（px），让大半径高斯模糊能采到控件外真实像素，避免边界 1px 拉伸闪烁 */
    var secondaryPadding: Float

    /** 副柔雾层叠画透明度（0f = 关闭副层，0.72f = 28% 清晰 + 72% 柔雾） */
    var secondaryAlpha: Float

    /** 副柔雾层独立采样源（非空时覆盖默认 backdrop，如共享预模糊柔雾层） */
    var secondaryBackdrop: Backdrop?

    /** 当前主 backdrop 挂接的共享预模糊柔雾源（由 DrawBackdropNode 提供，读取会自动登记 observeReads） */
    val sharedHazeBackdrop: SharedHazeBackdrop?

    /** lens() 产生的 RuntimeShader，供 ImageShader 直采折射路径复用 */
    var lensShader: RuntimeShader?

    /** 全分辨率直采用的折射参数（屏幕像素） */
    var lensRefractionHeight: Float
    var lensRefractionAmount: Float
    var lensCornerRadii: FloatArray?
}

internal abstract class BackdropEffectScopeImpl : BackdropEffectScope, RuntimeShaderCache {

    override var density: Float = 1f
    override var fontScale: Float = 1f
    override var size: Size = Size.Unspecified
    override var layoutDirection: LayoutDirection = LayoutDirection.Ltr
    override var padding: Float = 0f
    override var renderEffect: RenderEffect? = null
    override var secondaryRenderEffect: RenderEffect? = null
    override var secondaryDownsampleScale: Float = 0.5f
    override var secondaryPadding: Float = 0f
    override var secondaryAlpha: Float = 0f
    override var secondaryBackdrop: Backdrop? = null
    override val sharedHazeBackdrop: SharedHazeBackdrop? get() = null
    override var lensShader: RuntimeShader? = null
    override var lensRefractionHeight: Float = 0f
    override var lensRefractionAmount: Float = 0f
    override var lensCornerRadii: FloatArray? = null
    override var downsampleScale: Float = 0.38f

    private val runtimeShaderCache = RuntimeShaderCacheImpl()

    override fun obtainRuntimeShader(key: String, string: String): RuntimeShader {
        return runtimeShaderCache.obtainRuntimeShader(key, string)
    }

    fun update(scope: DrawScope): Boolean {
        val newDensity = scope.density
        val newFontScale = scope.fontScale
        val newSize = scope.size
        val newLayoutDirection = scope.layoutDirection

        val changed = newDensity != density ||
                newFontScale != fontScale ||
                newSize != size ||
                newLayoutDirection != layoutDirection

        if (changed) {
            density = newDensity
            fontScale = newFontScale
            size = newSize
            layoutDirection = newLayoutDirection
        }

        return changed
    }

    fun apply(effects: BackdropEffectScope.() -> Unit) {
        downsampleScale = 0.38f
        padding = 0f
        renderEffect = null
        secondaryRenderEffect = null
        secondaryDownsampleScale = 0.5f
        secondaryPadding = 0f
        secondaryAlpha = 0f
        secondaryBackdrop = null
        lensShader = null
        lensRefractionHeight = 0f
        lensRefractionAmount = 0f
        lensCornerRadii = null
        effects()
    }

    fun reset() {
        downsampleScale = 0.38f
        density = 1f
        fontScale = 1f
        size = Size.Unspecified
        layoutDirection = LayoutDirection.Ltr
        padding = 0f
        renderEffect = null
        secondaryRenderEffect = null
        secondaryDownsampleScale = 0.5f
        secondaryPadding = 0f
        secondaryAlpha = 0f
        secondaryBackdrop = null
        lensShader = null
        lensRefractionHeight = 0f
        lensRefractionAmount = 0f
        lensCornerRadii = null
        runtimeShaderCache.clear()
    }
}

package com.kyant.backdrop.effects

import android.os.Build
import androidx.annotation.FloatRange
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.internal.ColorFilterEffect
import com.kyant.backdrop.internal.chain
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported

/**
 * 双层柔雾液态玻璃（对标 iOS 27 / prism_ui 的 `0dp 清晰底层 + 15.6dp 大柔雾` 叠影）：
 *
 * 采用「两张独立标准直线 `GraphicsLayer` 叠画」而非 `createBlendModeEffect`：
 * - **主层（[sharpDownsampleScale]，默认 0.75f）**：`colorControls(saturation) → lens`（无模糊，保留锐利轮廓与边缘同步折射）；
 * - **副层（[hazeDownsampleScale]，默认 0.38f，叠画透明度 [hazeMix]）**：`BlurEffect(Clamp) → colorControls(saturation) → lens`（仅占 14% 像素面积，大模糊极轻且零闪烁）；
 * - 两层均保持 `padding = 0f`（`TileMode.Clamp`），彻底避免大模糊半径触发负偏移裁剪丢模糊、以及跨块 `RuntimeShader` 采样闪烁。
 */
fun BackdropEffectScope.dualLayerLiquidGlass(
    @FloatRange(from = 0.0) hazeSigmaPx: Float,
    @FloatRange(from = 0.0, to = 1.0) hazeMix: Float,
    saturation: Float = 1f,
    refractionHeightPx: Float = 0f,
    refractionAmountPx: Float = 0f,
    chromaticAberration: Boolean = false,
    enableBlur: Boolean = true,
    enableLens: Boolean = true,
    sharpDownsampleScale: Float = 0.75f,
    hazeDownsampleScale: Float = 0.5f,
) {
    if (!isRenderEffectSupported()) return

    val mix = hazeMix.coerceIn(0f, 1f)
    val hasHaze = enableBlur && mix > 0.001f && hazeSigmaPx > 0.001f
    val hasLens = enableLens &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        isRuntimeShaderSupported() &&
        refractionHeightPx > 0.01f &&
        refractionAmountPx > 0.01f

    // 1. 主层（清晰 + 提鲜 + 折射），padding 始终保持 0f
    //    当启用 lens 时把 saturation 融合进折射 AGSL，省去独立 ColorFilterEffect 的整张离屏渲染 pass。
    downsampleScale = sharpDownsampleScale
    if (hasLens) {
        lens(
            refractionHeight = refractionHeightPx,
            refractionAmount = refractionAmountPx,
            chromaticAberration = chromaticAberration,
            saturation = saturation,
        )
    } else if (saturation != 1f) {
        colorControls(saturation = saturation)
    }

    // 2. 副层（大半径柔雾 + 同饱和度 + 同几何折射，以 alpha = mix 叠在主层上方）
    // - 使用 0.5f（精确 1:2 盒式降采样）避免 0.38f 非整数抽样导致滚动时文字/高光跳变闪烁；
    // - 给副层加独立外扩采样区 secPad（最多 20dp），让大半径模糊采到控件上下左右真实像素，
    //   彻底消除 Clamp 边界 1px 拉伸导致的整体明暗闪动。
    if (!hasHaze) {
        secondaryRenderEffect = null
        secondaryBackdrop = null
        secondaryPadding = 0f
        secondaryAlpha = 0f
        return
    }

    // 若主背景已提供同 sigma + 同 0.5x 比例的共享预模糊柔雾条带（如底栏 + 迷你播放器共用 navBackdrop），
    // 直接采该预模糊层并只跑单趟 lens(saturation)，省去重复的 6 趟金字塔 BlurEffect。
    val sharedHaze = sharedHazeBackdrop?.takeIf { it.matches(hazeSigmaPx, hazeDownsampleScale) }
    if (sharedHaze != null) {
        var secEffect: RenderEffect? = null
        if (hasLens) {
            secEffect = createLensRenderEffect(
                refractionHeight = refractionHeightPx,
                refractionAmount = refractionAmountPx,
                scale = hazeDownsampleScale,
                shaderKeyPrefix = "Haze",
                paddingOverride = 0f,
                chromaticAberration = chromaticAberration,
                saturation = saturation,
            )
        }
        if (secEffect == null && saturation != 1f) {
            secEffect = ColorFilterEffect(null, colorControlsColorFilter(saturation = saturation))
        }
        secondaryBackdrop = sharedHaze
        secondaryDownsampleScale = hazeDownsampleScale
        secondaryPadding = 0f
        secondaryRenderEffect = secEffect
        secondaryAlpha = mix
        return
    }

    val secPad = (hazeSigmaPx * 1.25f).coerceAtMost(20f * density)
    val sigmaBufferPx = hazeSigmaPx * hazeDownsampleScale
    val blurRadiusPx = sigmaToAndroidBlurRadiusPx(sigmaBufferPx).coerceAtMost(100f)
    var secEffect: RenderEffect = BlurEffect(
        renderEffect = null,
        radiusX = blurRadiusPx,
        radiusY = blurRadiusPx,
        edgeTreatment = TileMode.Clamp
    )
    if (hasLens) {
        val secLens = createLensRenderEffect(
            refractionHeight = refractionHeightPx,
            refractionAmount = refractionAmountPx,
            scale = hazeDownsampleScale,
            shaderKeyPrefix = "Haze",
            paddingOverride = secPad,
            chromaticAberration = chromaticAberration,
            saturation = saturation,
        )
        if (secLens != null) {
            secEffect = secEffect.chain(secLens)
        } else if (saturation != 1f) {
            secEffect = ColorFilterEffect(secEffect, colorControlsColorFilter(saturation = saturation))
        }
    } else if (saturation != 1f) {
        secEffect = ColorFilterEffect(secEffect, colorControlsColorFilter(saturation = saturation))
    }

    secondaryBackdrop = null
    secondaryDownsampleScale = hazeDownsampleScale
    secondaryPadding = secPad
    secondaryRenderEffect = secEffect
    secondaryAlpha = mix
}

internal fun sigmaToAndroidBlurRadiusPx(sigmaPx: Float): Float {
    // Skia SkBlurMask::ConvertRadiusToSigma: sigma = 0.57735f * radius + 0.5f
    return ((sigmaPx - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
}

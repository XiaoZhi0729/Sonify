package yos.music.player.ui.widgets.liquid

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.effects.dualLayerLiquidGlass

/**
 * iOS 27 / prism_ui 1:1 液态玻璃材质配方常量与效果链封装。
 *
 * 参数对齐 `prism_ui` 的 `LiquidGlassStyle.pill`（实测 iOS 27 药丸/底栏）：
 * - 主清晰层（`0.75f`）：无模糊 + 高饱和提鲜 + 折射（保留 28% 锐利轮廓与边缘弯曲）
 * - 副柔雾层（`0.38f`，`alpha = 0.72`）：`sigma 15.6dp` 大模糊 + 同饱和提鲜 + 同参数折射
 * - 中性玻璃面纱（在 `onDrawSurface` 绘制）：浅色 `#F4F4F4 @ 57.6%`（`0x93F4F4F4`）、深色 `#1C1C1E @ 48%`
 */
object Ios27GlassMaterial {
    const val SHARP_DOWNSAMPLE_SCALE = 0.75f
    const val HAZE_DOWNSAMPLE_SCALE = 0.5f

    const val HAZE_SIGMA_DP = 15.6f
    const val HAZE_MIX = 0.72f
    const val HAZE_MIX_MAX = 0.90f

    const val SATURATION_LIGHT = 2.1f
    const val SATURATION_DARK = 1.925f

    val TintLight = Color(0x93F4F4F4)
    val TintDark = Color(0x7A1C1C1E)

    fun defaultTint(isDark: Boolean): Color = if (isDark) TintDark else TintLight
}

/**
 * 挂接稳定的双层柔雾 iOS 27 液态玻璃效果链（零 `createBlendModeEffect`、零 `padding > 0`、零闪烁）。
 */
fun BackdropEffectScope.ios27LiquidGlassEffects(
    isDark: Boolean,
    blurScale: Float = 1f,
    opticWeight: Float = 1f,
    refractionHeightPx: Float = 0f,
    refractionAmountPx: Float = 0f,
    chromaticAberration: Boolean = false,
    enableBlur: Boolean = true,
    enableLens: Boolean = true,
) {
    val weight = opticWeight.coerceIn(0f, 1f)
    if (weight <= 0.001f) return

    val clampedScale = blurScale.coerceIn(0f, 2f)
    val hazeMix = if (clampedScale <= 0.001f) {
        0f
    } else if (clampedScale <= 1f) {
        Ios27GlassMaterial.HAZE_MIX * clampedScale
    } else {
        Ios27GlassMaterial.HAZE_MIX +
            (Ios27GlassMaterial.HAZE_MIX_MAX - Ios27GlassMaterial.HAZE_MIX) * (clampedScale - 1f)
    } * weight

    val hazeSigmaPx = (Ios27GlassMaterial.HAZE_SIGMA_DP * clampedScale).dp.toPx() * weight
    val targetSaturation = if (isDark) {
        Ios27GlassMaterial.SATURATION_DARK
    } else {
        Ios27GlassMaterial.SATURATION_LIGHT
    }

    dualLayerLiquidGlass(
        hazeSigmaPx = hazeSigmaPx,
        hazeMix = hazeMix,
        saturation = 1f + (targetSaturation - 1f) * weight,
        refractionHeightPx = refractionHeightPx * weight,
        refractionAmountPx = refractionAmountPx * weight,
        chromaticAberration = chromaticAberration,
        enableBlur = enableBlur,
        enableLens = enableLens,
        sharpDownsampleScale = Ios27GlassMaterial.SHARP_DOWNSAMPLE_SCALE,
        hazeDownsampleScale = Ios27GlassMaterial.HAZE_DOWNSAMPLE_SCALE,
    )
}

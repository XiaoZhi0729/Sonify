package yos.music.player.liquidmenu

import androidx.compose.ui.graphics.Color
import yos.music.player.liquidmenu.DefaultGlassDiffusion
import yos.music.player.liquidmenu.normalizeGlassDiffusion

internal data class GlassDiffusionFillWeights(
    val darken: Float,
    val lighten: Float,
    val normal: Float,
)

private fun lowerDiffusionFactor(diffusion: Float): Float =
    (2f * normalizeGlassDiffusion(diffusion)).coerceIn(0f, 1f)

private fun upperDiffusionFactor(diffusion: Float): Float =
    ((normalizeGlassDiffusion(diffusion) - 0.5f) * 2f).coerceIn(0f, 1f)

private fun regularMinMaxScale(diffusion: Float): Float {
    val d = normalizeGlassDiffusion(diffusion)
    return if (d < 0.5f) 0.75f + 0.25f * lowerDiffusionFactor(d) else 1f
}

internal fun regularGlassDiffusionFillWeights(
    darkFraction: Float,
    fillOpacity: Float,
    diffusion: Float = DefaultGlassDiffusion,
): GlassDiffusionFillWeights {
    val d = normalizeGlassDiffusion(diffusion)
    val dark = darkFraction.coerceIn(0f, 1f)
    val opacity = fillOpacity.coerceIn(0f, 1f)
    val minMax = 0.9f * regularMinMaxScale(d) * opacity
    val normalBase = if (d < 0.5f) {
        0.5f * lowerDiffusionFactor(d)
    } else {
        0.5f + 0.5f * upperDiffusionFactor(d)
    }
    return GlassDiffusionFillWeights(
        darken = minMax * dark,
        lighten = minMax * (1f - dark),
        normal = normalBase * opacity,
    )
}

internal fun regularGlassDiffusionFaceFill(
    isDark: Boolean,
    diffusion: Float = DefaultGlassDiffusion,
): Color {
    val d = normalizeGlassDiffusion(diffusion)
    return if (isDark) {
        if (d <= 0.5f) {
            Color.White.copy(alpha = 0f)
        } else {
            val t = upperDiffusionFactor(d)
            Color(red = 0.125f, green = 0.125f, blue = 0.125f, alpha = 0.5f * t)
        }
    } else if (d < 0.5f) {
        Color.White.copy(alpha = 0.2f * lowerDiffusionFactor(d))
    } else {
        val t = upperDiffusionFactor(d)
        Color.White.copy(alpha = 0.2f + (0.5f - 0.2f) * t)
    }
}

internal fun regularGlassDiffusionRollOff(
    baseRollOff: Float,
    minimumDimension: Float = Float.NaN,
    diffusion: Float = DefaultGlassDiffusion,
): Float {
    if (baseRollOff <= 0f) return 0f
    val d = normalizeGlassDiffusion(diffusion)
    if (d >= 0.5f) return baseRollOff
    val clearRollOff = if (minimumDimension.isFinite()) {
        val sizeT = ((minimumDimension - 64f) / 40f).coerceIn(0f, 1f)
        0.4f + (0.55f - 0.4f) * sizeT
    } else if (baseRollOff > 0.5f) {
        0.55f
    } else {
        0.4f
    }
    val u = lowerDiffusionFactor(d)
    return clearRollOff + (baseRollOff - clearRollOff) * u
}

internal fun clearGlassDiffusionBlurRadius(
    baseRadius: Float,
    diffusion: Float = DefaultGlassDiffusion,
): Float {
    val radius = baseRadius.takeIf { it.isFinite() && it > 0f } ?: 0f
    val d = normalizeGlassDiffusion(diffusion)
    return if (d < 0.5f) radius * lowerDiffusionFactor(d) else radius
}

internal fun clearGlassDiffusionFillRadius(
    density: Float,
    diffusion: Float = DefaultGlassDiffusion,
): Float {
    val d = normalizeGlassDiffusion(diffusion)
    return if (d > 0.5f) 8f * density else 0f
}

internal fun clearGlassDiffusionFillWeights(
    fillOpacity: Float,
    diffusion: Float = DefaultGlassDiffusion,
): GlassDiffusionFillWeights {
    val d = normalizeGlassDiffusion(diffusion)
    val normal = if (d > 0.5f) fillOpacity.coerceIn(0f, 1f) * upperDiffusionFactor(d) else 0f
    return GlassDiffusionFillWeights(darken = 0f, lighten = 0f, normal = normal)
}

internal fun sidebarGlassDiffusionWeights(
    isDark: Boolean,
    diffusion: Float = DefaultGlassDiffusion,
): GlassDiffusionFillWeights {
    val d = normalizeGlassDiffusion(diffusion)
    val minMax = 0.9f * regularMinMaxScale(d)
    val normal = if (d < 0.5f) {
        0.25f + (0.5f - 0.25f) * lowerDiffusionFactor(d)
    } else {
        0.5f + 0.5f * upperDiffusionFactor(d)
    }
    return GlassDiffusionFillWeights(
        darken = if (isDark) minMax else 0f,
        lighten = if (isDark) 0f else minMax,
        normal = normal,
    )
}

internal fun sidebarGlassDiffusionBlack(
    isDark: Boolean,
    diffusion: Float = DefaultGlassDiffusion,
): Float {
    if (!isDark) return 0.4f
    val d = normalizeGlassDiffusion(diffusion)
    return if (d < 0.5f) 0.1f else 0.1f + (0.15f - 0.1f) * upperDiffusionFactor(d)
}

internal fun sidebarGlassDiffusionFaceFill(
    isDark: Boolean,
    diffusion: Float = DefaultGlassDiffusion,
): Color {
    val d = normalizeGlassDiffusion(diffusion)
    return if (isDark) {
        Color(0f, 0f, 0f, alpha = if (d < 0.5f) 0f else 0.5f * upperDiffusionFactor(d))
    } else {
        Color(1f, 1f, 1f, alpha = if (d < 0.5f) 0.2f else 0.2f + (0.5f - 0.2f) * upperDiffusionFactor(d))
    }
}

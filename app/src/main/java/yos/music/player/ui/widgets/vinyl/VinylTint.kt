package yos.music.player.ui.widgets.vinyl

import kotlin.math.roundToInt

internal object VinylTint {
    fun apply(
        pixels: IntArray,
        color: Int,
        adjustment: VinylAdjustment,
        strength: Float = 0.25f,
    ) {
        require(strength in 0f..1f)
        val tintRed = ((color ushr 16) and 255).toFloat()
        val tintGreen = ((color ushr 8) and 255).toFloat()
        val tintBlue = (color and 255).toFloat()
        val tintLuminance = 0.3f * tintRed + 0.59f * tintGreen + 0.11f * tintBlue
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val alpha = pixel ushr 24
            if (alpha == 0) continue
            val red = (((pixel ushr 16) and 255) + adjustment.red).coerceIn(0f, 255f)
            val green = (((pixel ushr 8) and 255) + adjustment.green).coerceIn(0f, 255f)
            val blue = ((pixel and 255) + adjustment.blue).coerceIn(0f, 255f)
            val luminance = 0.3f * red + 0.59f * green + 0.11f * blue
            val shift = luminance - tintLuminance
            var blendedRed = tintRed + shift
            var blendedGreen = tintGreen + shift
            var blendedBlue = tintBlue + shift
            val low = minOf(blendedRed, blendedGreen, blendedBlue)
            val high = maxOf(blendedRed, blendedGreen, blendedBlue)
            // 保留原始黑胶沟槽明度，仅借用封面色调与饱和度；越界时等比压缩回合法色域。
            val scale = when {
                low < 0f -> luminance / (luminance - low)
                high > 255f -> (255f - luminance) / (high - luminance)
                else -> 1f
            }
            blendedRed = luminance + (blendedRed - luminance) * scale
            blendedGreen = luminance + (blendedGreen - luminance) * scale
            blendedBlue = luminance + (blendedBlue - luminance) * scale
            val outRed = (red + (blendedRed - red) * strength).roundToInt().coerceIn(0, 255)
            val outGreen = (green + (blendedGreen - green) * strength).roundToInt().coerceIn(0, 255)
            val outBlue = (blue + (blendedBlue - blue) * strength).roundToInt().coerceIn(0, 255)
            pixels[index] = (alpha shl 24) or (outRed shl 16) or (outGreen shl 8) or outBlue
        }
    }
}

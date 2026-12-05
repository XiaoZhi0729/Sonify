package yos.music.player.ui.widgets.effects.progressiveblur

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 推荐大卡纵向渐进模糊纯 JVM 像素路径单元测试。
 */
class RecommendCardBlurTest {

    @Test
    fun verticalPyramidBlurPreservesSharpTopAndSmoothsBottomEdges() {
        val w = 110
        val h = 148
        val blurStartY = h * RecommendCardBlurBaker.BLUR_START_FRACTION
        val blurEndY = h * RecommendCardBlurBaker.BLUR_END_FRACTION
        val dark = 0xFF182838.toInt()
        val light = 0xFFE8ECEF.toInt()

        val original = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < w / 2) light else dark
        }
        val pixels = original.copyOf()

        applyVerticalSmoothPyramidBlurPixels(
            pixels = pixels,
            widthPx = w,
            heightPx = h,
            blurStartY = blurStartY,
            blurEndY = blurEndY,
            maxBlurRadiusPx = 34f,
            blurPower = RecommendCardBlurBaker.BLUR_POWER
        )

        // 1. 顶部未起雾区域必须与原图逐像素完全一致
        val sharpLimitY = (blurStartY - 1f).toInt()
        for (y in 0 until sharpLimitY) {
            for (x in 0 until w) {
                val i = y * w + x
                assertEquals("sharp top pixel modified at ($x,$y)", original[i], pixels[i])
            }
        }

        // 2. 底部文字区中心高反差垂直分界线必须被明显平滑
        val yBottom = (h * 0.90f).toInt()
        val midX = w / 2
        val rawJump = abs(((original[yBottom * w + midX] ushr 16) and 0xFF) - ((original[yBottom * w + midX - 1] ushr 16) and 0xFF))
        val blurredJump = abs(((pixels[yBottom * w + midX] ushr 16) and 0xFF) - ((pixels[yBottom * w + midX - 1] ushr 16) and 0xFF))
        assertTrue("expected bottom edge gradient to drop sharply (raw=$rawJump, blurred=$blurredJump)", blurredJump < rawJump / 4)

        // 3. 纵向过渡区邻接像素差应平滑连续，无整数台阶跳变
        val sampleX = midX - 4
        for (y in sharpLimitY + 1 until h) {
            val lumaA = (pixels[(y - 1) * w + sampleX] ushr 16) and 0xFF
            val lumaB = (pixels[y * w + sampleX] ushr 16) and 0xFF
            assertTrue("vertical blur transition jump too large at y=$y: ${abs(lumaB - lumaA)}", abs(lumaB - lumaA) <= 24)
        }
    }

    @Test
    fun verticalPyramidBlurHandlesDegenerateDimensionsSafely() {
        val cases = listOf(0 to 0, 1 to 1, 7 to 13, 33 to 45)
        for ((w, h) in cases) {
            val pixels = IntArray((w * h).coerceAtLeast(0)) { 0xFF336699.toInt() }
            applyVerticalSmoothPyramidBlurPixels(
                pixels = pixels,
                widthPx = w,
                heightPx = h,
                blurStartY = h * 0.44f,
                blurEndY = h * 0.78f,
                maxBlurRadiusPx = 34f,
                blurPower = 1.25f
            )
            for (c in pixels) {
                assertEquals("constant color drifted for ${w}x${h}", 0xFF336699.toInt(), c)
            }
        }
    }
}

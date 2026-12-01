package yos.music.player.ui.pages.library.artists

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * API < 33 回退渐进模糊引擎单元测试（纯 JVM 像素路径，不依赖 Android Bitmap/GPU）。
 */
class ArtistHeroReflectionFallbackBlurTest {

    @Test
    fun boxBlurSeparablePreservesConstantColorWithoutDriftOrEdgeDarkening() {
        val radii = intArrayOf(1, 2, 4, 8, 15)
        val constant = 0xFF7B9AC4.toInt()
        val w = 47
        val h = 39
        for (radius in radii) {
            for (passes in 1..3) {
                val pixels = IntArray(w * h) { constant }
                val scratch = IntArray(w * h)
                boxBlurSeparable(pixels, scratch, w, h, radius, passes)
                for (i in pixels.indices) {
                    assertEquals(
                        "constant color drifted at idx=$i (radius=$radius, passes=$passes)",
                        constant,
                        pixels[i]
                    )
                }
            }
        }
    }

    @Test
    fun continuousPyramidLodIsMonotonicAndSmoothWithoutStaircaseJumps() {
        val radii = FloatArray(SmoothPyramidLevels.size) { SmoothPyramidLevels[it].effectiveBlurRadiusPx }
        val maxBlur = 320f
        assertEquals(0f, continuousPyramidLod(0f, maxBlur, radii), 0.0001f)
        assertEquals(0f, continuousPyramidLod(-0.25f, maxBlur, radii), 0.0001f)
        assertEquals(
            SmoothPyramidLevels.lastIndex.toFloat(),
            continuousPyramidLod(1f, maxBlur, radii),
            0.0001f
        )

        var prev = continuousPyramidLod(0f, maxBlur, radii)
        val steps = 500
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val lod = continuousPyramidLod(t, maxBlur, radii)
            assertTrue("LOD decreased at t=$t: $prev -> $lod", lod >= prev)
            assertTrue("LOD jumped discontinuously at t=$t: ${lod - prev}", lod - prev < 0.25f)
            prev = lod
        }
    }

    @Test
    fun applySmoothPyramidBlurPixelsKeepsCenterSharpSmoothsEdgesAndAvoidsSeams() {
        val w = 160
        val photoH = 40
        val bandH = 40
        val total = photoH + bandH
        val dark = 0xFF182838.toInt()
        val light = 0xFFE8ECEF.toInt()

        val original = IntArray(w * total) { idx ->
            val x = idx % w
            if (x in 20 until 80) light else dark
        }
        val pixels = original.copyOf()

        applySmoothPyramidBlurPixels(
            pixels = pixels,
            widthPx = w,
            photoHeightPx = photoH,
            bandHeightPx = bandH,
            maxBlurRadiusPx = 64f,
            extendSides = true
        )

        // 1. 中心锐利区（t == 0）必须保持逐像素完全一致
        val layout = resolveArtistHeroHorizontalLayout(w, photoH, extendSides = true)
        val blurStartY = artistReflectionBlurStartPx(photoH).toInt()
        for (y in 0 until blurStartY - 1) {
            for (x in (layout.leftBlurStartPx.toInt() + 1) until layout.rightBlurStartPx.toInt()) {
                val i = y * w + x
                assertEquals("center sharp pixel modified at ($x,$y)", original[i], pixels[i])
            }
        }

        // 2. 外侧模糊区（x=20 处的高反差垂直边界）应被明显平滑，跨边界梯度显著下降
        val yOuter = 10
        val rawJump = abs(((original[yOuter * w + 20] ushr 16) and 0xFF) - ((original[yOuter * w + 19] ushr 16) and 0xFF))
        val blurredJump = abs(((pixels[yOuter * w + 20] ushr 16) and 0xFF) - ((pixels[yOuter * w + 19] ushr 16) and 0xFF))
        assertTrue("expected outer edge gradient to drop sharply (raw=$rawJump, blurred=$blurredJump)", blurredJump < rawJump / 4)

        // 3. 底部倒影区在中心垂直边界（x=80, y=75）也应被明显平滑
        val yBottom = 75
        val bottomBlurredJump = abs(((pixels[yBottom * w + 80] ushr 16) and 0xFF) - ((pixels[yBottom * w + 79] ushr 16) and 0xFF))
        assertTrue("expected bottom edge gradient to drop sharply (raw=$rawJump, blurred=$bottomBlurredJump)", bottomBlurredJump < rawJump / 4)

        // 4. 水平与 2D 左下角过渡邻接像素差应平滑连续，无整数层级硬台阶跳变
        for (x in 1 until layout.leftBlurStartPx.toInt()) {
            val lumaA = (pixels[yOuter * w + x - 1] ushr 16) and 0xFF
            val lumaB = (pixels[yOuter * w + x] ushr 16) and 0xFF
            assertTrue("horizontal transition jump too large at x=$x: ${abs(lumaB - lumaA)}", abs(lumaB - lumaA) <= 28)
        }
        val cornerX = 15
        for (y in blurStartY until total) {
            val lumaA = (pixels[(y - 1) * w + cornerX] ushr 16) and 0xFF
            val lumaB = (pixels[y * w + cornerX] ushr 16) and 0xFF
            assertTrue("2D corner vertical transition jump too large at y=$y: ${abs(lumaB - lumaA)}", abs(lumaB - lumaA) <= 28)
        }
    }

    @Test
    fun applySmoothPyramidBlurPixelsHandlesOddAndDegenerateDimensionsSafely() {
        val cases = listOf(
            Triple(1, 1, 0),
            Triple(3, 3, 2),
            Triple(15, 10, 7),
            Triple(97, 30, 23)
        )
        for ((w, photoH, bandH) in cases) {
            val total = photoH + bandH
            val pixels = IntArray(w * total) { idx ->
                val v = (idx * 37) and 0xFF
                (0xFF shl 24) or (v shl 16) or (((v + 60) and 0xFF) shl 8) or ((v + 120) and 0xFF)
            }
            applySmoothPyramidBlurPixels(
                pixels = pixels,
                widthPx = w,
                photoHeightPx = photoH,
                bandHeightPx = bandH,
                maxBlurRadiusPx = 48f,
                extendSides = true
            )
            for (p in pixels) {
                assertEquals("alpha must remain opaque 0xFF for ${w}x$total", 0xFF, (p ushr 24) and 0xFF)
            }
        }

        // maxBlurRadiusPx = 0f 应原样返回而不修改像素
        val zeroPixels = IntArray(20 * 16) { 0xFF123456.toInt() }
        val expected = zeroPixels.copyOf()
        applySmoothPyramidBlurPixels(zeroPixels, 20, 10, 6, maxBlurRadiusPx = 0f, extendSides = false)
        assertTrue(expected.contentEquals(zeroPixels))
    }
}

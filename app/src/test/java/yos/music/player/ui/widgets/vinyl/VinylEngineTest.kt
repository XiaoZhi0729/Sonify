package yos.music.player.ui.widgets.vinyl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.libraries.NowPlayingCoverStyle
import yos.music.player.data.libraries.coverStyleFlagsFor
import yos.music.player.data.libraries.resolveNowPlayingCoverStyle
import java.io.File

class VinylEngineTest {

    private fun loadBundledCatalog(): List<VinylRecord> {
        val candidates = listOf(
            File("src/main/assets/vinyl/catalog.json"),
            File("app/src/main/assets/vinyl/catalog.json"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not locate assets/vinyl/catalog.json from ${File(".").absolutePath}")
        return parseVinylCatalog(file.readText(Charsets.UTF_8))
    }

    @Test
    fun catalogParsesAllBundledVinylAssetsAndContainsObsidianFallback() {
        val records = loadBundledCatalog()
        assertEquals(60, records.size)
        assertTrue(records.any { it.file == "obsidian-black.webp" })
        assertTrue(records.any { it.monochrome })
        assertTrue(records.any { !it.monochrome })

        val assetsDir = listOf(
            File("src/main/assets/vinyl"),
            File("app/src/main/assets/vinyl"),
        ).first { it.isDirectory }
        for (record in records) {
            assertTrue("Missing texture asset ${record.file}", File(assetsDir, record.file).isFile)
        }
    }

    @Test
    fun matcherIsDeterministicAndHonorsMonochromeAndChromaticCovers() {
        val records = loadBundledCatalog()

        // 纯黑白灰封面应锁定 monochrome 唱片且不做色偏微调
        val grayCover = mapOf(
            0xFF181818.toInt() to 600,
            0xFF888888.toInt() to 250,
            0xFFEAEAEA.toInt() to 150,
        )
        val grayMatchA = VinylMatcher.match(grayCover, records, primaryColor = 0xFF181818.toInt())
        val grayMatchB = VinylMatcher.match(grayCover, records, primaryColor = 0xFF181818.toInt())
        assertNotNull(grayMatchA)
        assertEquals(grayMatchA!!.record.file, grayMatchB!!.record.file)
        assertTrue(grayMatchA.record.monochrome)
        assertEquals(VinylAdjustment(0f, 0f, 0f), grayMatchA.adjustment)

        // 鲜艳暖红封面应匹配彩色唱片，且 RGB 微调严格落在 [-10, 10]
        val redCover = mapOf(
            0xFFC82828.toInt() to 750,
            0xFF5A1014.toInt() to 250,
        )
        val redMatch = VinylMatcher.match(redCover, records, primaryColor = 0xFFC82828.toInt())
        assertNotNull(redMatch)
        assertFalse(redMatch!!.record.monochrome)
        assertTrue(redMatch.adjustment.red in -10f..10f)
        assertTrue(redMatch.adjustment.green in -10f..10f)
        assertTrue(redMatch.adjustment.blue in -10f..10f)
    }

    @Test
    fun tintPreservesTransparencyAndStaysInRgbGamut() {
        val pixels = intArrayOf(
            0x00123456,          // 完全透明，必须原样保留
            0xFF101010.toInt(),  // 暗部
            0xFF808080.toInt(),  // 中灰
            0xFFF0F0F0.toInt(),  // 高光
        )
        VinylTint.apply(
            pixels = pixels,
            color = 0xFFE64A19.toInt(),
            adjustment = VinylAdjustment(4f, -2f, -3f),
            strength = 0.25f,
        )
        assertEquals(0, pixels[0] ushr 24)
        assertEquals(0xFF, pixels[1] ushr 24)
        assertEquals(0xFF, pixels[2] ushr 24)
        assertEquals(0xFF, pixels[3] ushr 24)

        // 明度顺序应保持：暗部 < 中灰 < 高光
        fun luma(argb: Int): Float =
            0.3f * ((argb ushr 16) and 255) +
                0.59f * ((argb ushr 8) and 255) +
                0.11f * (argb and 255)
        assertTrue(luma(pixels[1]) < luma(pixels[2]))
        assertTrue(luma(pixels[2]) < luma(pixels[3]))
    }

    @Test
    fun rotationPhysicsSmoothlySpinsUpAndCoastsToStopWithoutResettingAngle() {
        var angle = 45f
        var velocity = 0f

        // 播放 1.5 秒（90 帧 @ 60fps）：应平滑加速接近 18°/s，且角度持续递增
        repeat(90) {
            val step = stepVinylRotation(angle, velocity, playing = true, dtSec = 1f / 60f)
            assertFalse(step.settledStopped)
            assertTrue(step.velocityDegPerSec >= velocity)
            angle = step.angleDeg
            velocity = step.velocityDegPerSec
        }
        assertTrue("Expected velocity near 18 deg/s, was $velocity", velocity > 17.5f)
        val angleAtPause = angle

        // 暂停滑停：在 2 秒内应平滑减速并触发 settledStopped=true，角度继续前进一点且绝不归零
        var stopped = false
        repeat(120) {
            val step = stepVinylRotation(angle, velocity, playing = false, dtSec = 1f / 60f)
            assertTrue(step.velocityDegPerSec <= velocity)
            angle = step.angleDeg
            velocity = step.velocityDegPerSec
            if (step.settledStopped) {
                stopped = true
                return@repeat
            }
        }
        assertTrue("Vinyl should settle to a complete stop after pausing", stopped)
        assertEquals(0f, velocity, 0.0001f)
        val coastDelta = ((angle - angleAtPause) + 360f) % 360f
        assertTrue("Expected subtle coasting inertia (0.5°..10°), was $coastDelta", coastDelta in 0.5f..10f)
    }

    @Test
    fun coverStyleFlagsStayMutuallyExclusiveAndBackwardsCompatible() {
        assertEquals(NowPlayingCoverStyle.Card, resolveNowPlayingCoverStyle(fullScreen = false, vinyl = false))
        assertEquals(NowPlayingCoverStyle.FullScreen, resolveNowPlayingCoverStyle(fullScreen = true, vinyl = false))
        assertEquals(NowPlayingCoverStyle.Vinyl, resolveNowPlayingCoverStyle(fullScreen = false, vinyl = true))
        assertEquals(NowPlayingCoverStyle.Vinyl, resolveNowPlayingCoverStyle(fullScreen = true, vinyl = true))

        assertEquals(false to false, coverStyleFlagsFor(NowPlayingCoverStyle.Card))
        assertEquals(true to false, coverStyleFlagsFor(NowPlayingCoverStyle.FullScreen))
        assertEquals(false to true, coverStyleFlagsFor(NowPlayingCoverStyle.Vinyl))
    }
}

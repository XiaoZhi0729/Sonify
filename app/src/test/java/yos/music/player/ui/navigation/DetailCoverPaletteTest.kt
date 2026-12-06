package yos.music.player.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import me.tatarka.google.material.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailCoverPaletteTest {

    private fun solidPixels(argb: Int, size: Int = 32): IntArray =
        IntArray(size * size) { argb }

    private fun splitTopBottomPixels(topArgb: Int, bottomArgb: Int, size: Int = 40): IntArray {
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val color = if (y < size / 4) topArgb else bottomArgb
            for (x in 0 until size) {
                pixels[y * size + x] = color
            }
        }
        return pixels
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun darkCoverForcesDarkPageEvenInLightMode() {
        val seed = extractDetailPaletteSeed(solidPixels(0xFF1A2847.toInt()), 32, 32)
        assertNotNull(seed)
        assertTrue(seed!!.isCoverDark)

        val colors = resolveDetailColors(seed, isAppDark = false)
        assertTrue(colors.isDarkPage)
        assertEquals(Color.White, colors.contentColor)
        assertTrue("Primary contrast >= 7:1", contrastRatio(colors.contentColor, colors.bgColor) >= 7.0f)
        assertTrue("Secondary contrast >= 4.5:1", contrastRatio(colors.secondaryTextColor, colors.bgColor) >= 4.5f)
        assertTrue("Play pill contrast >= 7:1", contrastRatio(colors.playPillFg, colors.playPillBg) >= 7.0f)
    }

    @Test
    fun brightCoverAdaptsToLightAndDarkAppTheme() {
        val seed = extractDetailPaletteSeed(solidPixels(0xFFF6C8D8.toInt()), 32, 32)
        assertNotNull(seed)
        assertFalse(seed!!.isCoverDark)

        val lightPage = resolveDetailColors(seed, isAppDark = false)
        assertFalse(lightPage.isDarkPage)
        assertTrue(lightPage.bgColor.luminance() > 0.6f)
        assertTrue("Light primary contrast >= 7:1", contrastRatio(lightPage.contentColor, lightPage.bgColor) >= 7.0f)
        assertTrue("Light secondary contrast >= 4.5:1", contrastRatio(lightPage.secondaryTextColor, lightPage.bgColor) >= 4.5f)
        assertTrue("Light play pill contrast >= 7:1", contrastRatio(lightPage.playPillFg, lightPage.playPillBg) >= 7.0f)

        val darkPage = resolveDetailColors(seed, isAppDark = true)
        assertTrue("Dark app mode keeps bright covers dark", darkPage.isDarkPage)
        assertTrue(darkPage.bgColor.luminance() < 0.15f)
        assertTrue("Dark primary contrast >= 7:1", contrastRatio(darkPage.contentColor, darkPage.bgColor) >= 7.0f)
        assertTrue("Dark secondary contrast >= 4.5:1", contrastRatio(darkPage.secondaryTextColor, darkPage.bgColor) >= 4.5f)
    }

    @Test
    fun grayscaleCoverFallsBackToPureNeutralWithoutBlueTint() {
        val whiteSeed = extractDetailPaletteSeed(solidPixels(0xFFF2F2F2.toInt()), 32, 32)
        assertNotNull(whiteSeed)
        assertTrue(whiteSeed!!.isNeutral)
        assertFalse(whiteSeed.isCoverDark)

        val lightColors = resolveDetailColors(whiteSeed, isAppDark = false)
        val lightArgb = lightColors.bgColor.toArgb()
        assertEquals("Neutral light R==G", (lightArgb ushr 16) and 0xFF, (lightArgb ushr 8) and 0xFF)
        assertEquals("Neutral light G==B", (lightArgb ushr 8) and 0xFF, lightArgb and 0xFF)
        assertTrue(
            "Neutral bg must stay below chromatic cutoff",
            Hct.fromInt(lightArgb).chroma < 5.0
        )

        val blackSeed = extractDetailPaletteSeed(solidPixels(0xFF181818.toInt()), 32, 32)
        assertNotNull(blackSeed)
        assertTrue(blackSeed!!.isNeutral)
        assertTrue(blackSeed.isCoverDark)

        val darkColors = resolveDetailColors(blackSeed, isAppDark = false)
        assertTrue(darkColors.isDarkPage)
        val darkArgb = darkColors.bgColor.toArgb()
        assertEquals("Neutral dark R==G", (darkArgb ushr 16) and 0xFF, (darkArgb ushr 8) and 0xFF)
        assertEquals("Neutral dark G==B", (darkArgb ushr 8) and 0xFF, darkArgb and 0xFF)
        assertTrue(
            "Neutral dark bg must stay below chromatic cutoff",
            Hct.fromInt(darkArgb).chroma < 5.0
        )
    }

    @Test
    fun neonWarmCoverCapsChromaAndPreservesContrast() {
        val seed = extractDetailPaletteSeed(solidPixels(0xFFFF2A00.toInt()), 32, 32)
        assertNotNull(seed)
        val lightColors = resolveDetailColors(seed, isAppDark = false)
        val darkColors = resolveDetailColors(seed, isAppDark = true)

        assertTrue(
            "Dark background chroma should be softly capped",
            Hct.fromInt(darkColors.bgColor.toArgb()).chroma <= 30.0
        )
        assertTrue(contrastRatio(lightColors.contentColor, lightColors.bgColor) >= 7.0f)
        assertTrue(contrastRatio(darkColors.contentColor, darkColors.bgColor) >= 7.0f)
    }

    @Test
    fun statusBarIconsFollowCoverTopBeforeScrollAndPageBgAfterScroll() {
        val pixels = splitTopBottomPixels(
            topArgb = 0xFFFAFAFA.toInt(),
            bottomArgb = 0xFF141824.toInt(),
        )
        val seed = extractDetailPaletteSeed(pixels, 40, 40)
        assertNotNull(seed)
        assertTrue(seed!!.isCoverDark)
        assertTrue((seed.topLuminance ?: 0.0) > 0.8)

        // 未滚过 Hero：封面顶部很亮 → 状态栏用深色图标
        assertTrue(
            resolveDetailStatusBarDarkIcons(
                seed = seed,
                isDarkPage = true,
                scrolledPastHero = false,
                isAppDark = false,
            )
        )
        // 滚过 Hero 后：露出深色页面底色 → 状态栏翻为白色图标
        assertFalse(
            resolveDetailStatusBarDarkIcons(
                seed = seed,
                isDarkPage = true,
                scrolledPastHero = true,
                isAppDark = false,
            )
        )
    }

    @Test
    fun identityFallbackSeedIsDeterministicAndReadable() {
        val a = detailIdentitySeed("empty-playlist-42", isAppDark = false)
        val b = detailIdentitySeed("empty-playlist-42", isAppDark = false)
        assertEquals(a, b)
        val colors = resolveDetailColors(a, isAppDark = false)
        assertTrue(contrastRatio(colors.contentColor, colors.bgColor) >= 7.0f)
    }

    @Test
    fun brightCoverInDarkModeSoftlyDimsAndLiftsDarkBaseWhilePreservingContrast() {
        val whiteSeed = extractDetailPaletteSeed(solidPixels(0xFFFAFAFA.toInt()), 32, 32)!!
        val darkSeed = extractDetailPaletteSeed(solidPixels(0xFF1A2233.toInt()), 32, 32)!!

        // 浅色模式与暗封面零干预
        assertEquals(0f, computeBrightCoverInDarkFactor(whiteSeed, isDarkPage = false), 0.0001f)
        assertEquals(0f, computeBrightCoverInDarkFactor(darkSeed, isDarkPage = true), 0.0001f)

        // 深色模式遇纯白封面：柔和压光（<= 20%）并微抬中性深灰底，严格保持 R==G==B 与高对比度
        val factor = computeBrightCoverInDarkFactor(whiteSeed, isDarkPage = true)
        assertTrue("Bright white cover in dark mode should activate darkroom factor", factor > 0.85f)
        val dimAlpha = computeHeroCoverDimAlpha(factor)
        assertTrue("Dim alpha stays subtle (0.15..0.20)", dimAlpha in 0.15f..0.205f)

        val darkNeutral = resolveDetailColors(whiteSeed, isAppDark = true)
        val darkBlackNeutral = resolveDetailColors(
            extractDetailPaletteSeed(solidPixels(0xFF141414.toInt()), 32, 32)!!,
            isAppDark = true,
        )
        assertTrue(
            "Bright white cover in dark mode should lift charcoal base above pitch black",
            darkNeutral.bgColor.luminance() > darkBlackNeutral.bgColor.luminance(),
        )
        val argb = darkNeutral.bgColor.toArgb()
        assertEquals((argb ushr 16) and 0xFF, (argb ushr 8) and 0xFF)
        assertEquals((argb ushr 8) and 0xFF, argb and 0xFF)
        assertTrue("Lifted neutral dark contrast >= 7:1", contrastRatio(darkNeutral.contentColor, darkNeutral.bgColor) >= 7.0f)

        // 顶部中等亮度的封面经 20% 压光后状态栏自动切回白色图标
        val midTopSeed = DetailPaletteSeed(
            seedArgb = 0xFFBBBBBB.toInt(),
            coverAverageTone = 80.0,
            isCoverDark = false,
            topLuminance = 0.48,
            isNeutral = true,
        )
        assertTrue(
            resolveDetailStatusBarDarkIcons(midTopSeed, isDarkPage = true, scrolledPastHero = false, isAppDark = true, coverDimAlpha = 0f),
        )
        assertFalse(
            resolveDetailStatusBarDarkIcons(midTopSeed, isDarkPage = true, scrolledPastHero = false, isAppDark = true, coverDimAlpha = 0.20f),
        )
    }

    @Test
    fun artistArtworkColorsDarkensBrightPortraitsInDarkModeWithoutTouchingDarkOrLightMode() {
        val whiteRgb = 0xFFFAFAFA.toInt()
        val pastelPinkRgb = 0xFFF7C6D9.toInt()
        val deepNavyRgb = 0xFF18243E.toInt()

        // 浅色模式：原样保留
        assertEquals(Color(whiteRgb), ArtistArtworkColors.fromRgb(whiteRgb, isDark = false).accent)
        assertEquals(0f, computeArtistBrightInDarkFactor(whiteRgb, isDark = false), 0.0001f)

        // 深色模式 + 深色写真：原样保留，不触发柔光暗房
        assertEquals(Color(deepNavyRgb), ArtistArtworkColors.fromRgb(deepNavyRgb, isDark = true).accent)
        assertEquals(0f, computeArtistBrightInDarkFactor(deepNavyRgb, isDark = true), 0.0001f)

        // 深色模式 + 纯白写真：落成严格中性深炭灰（R==G==B）且白字高对比度
        val darkWhite = ArtistArtworkColors.fromRgb(whiteRgb, isDark = true)
        assertEquals(Color.White, darkWhite.content)
        assertTrue(darkWhite.accent.luminance() < 0.10f)
        val wArgb = darkWhite.accent.toArgb()
        assertEquals((wArgb ushr 16) and 0xFF, (wArgb ushr 8) and 0xFF)
        assertEquals((wArgb ushr 8) and 0xFF, wArgb and 0xFF)
        assertTrue("Dark artist white-portrait contrast >= 7:1", contrastRatio(darkWhite.content, darkWhite.accent) >= 7.0f)
        assertTrue(computeArtistBrightInDarkFactor(whiteRgb, isDark = true) > 0.9f)

        // 深色模式 + 浅彩色写真：同色系暗底、高对比度
        val darkPink = ArtistArtworkColors.fromRgb(pastelPinkRgb, isDark = true)
        assertEquals(Color.White, darkPink.content)
        assertTrue(darkPink.accent.luminance() < 0.10f)
        assertTrue("Dark artist pastel-portrait contrast >= 7:1", contrastRatio(darkPink.content, darkPink.accent) >= 7.0f)
    }

    @Test
    fun detailPaletteCacheHandlesConcurrentLoadsAndNonBlockingStateReads() = runBlocking {
        val seeds = (0 until 24).map { idx ->
            val key = "test:concurrent-palette:$idx"
            val seed = DetailPaletteSeed(
                seedArgb = (0xFF shl 24) or ((idx * 11) shl 16) or ((idx * 7) shl 8) or (idx * 5),
                coverAverageTone = 35.0 + idx,
                isCoverDark = idx < 10,
                topLuminance = 0.25,
                isNeutral = false,
            )
            key to seed
        }
        val loaded = seeds.map { (key, seed) ->
            async {
                DetailPaletteCache.load(key) { seed }
            }
        }.awaitAll()

        seeds.forEachIndexed { idx, (key, expected) ->
            assertEquals(expected, loaded[idx])
            assertEquals(expected, DetailPaletteCache.peek(key))
            assertEquals(expected, DetailPaletteCache.state(key).value)
        }
    }
}

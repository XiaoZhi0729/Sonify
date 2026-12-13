package yos.music.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import me.tatarka.google.material.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MonetThemeEngineTest {

    private fun contrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    @Test
    fun accentColorSource_fromIdAndAvailableSources() {
        assertEquals(AccentColorSource.Manual, AccentColorSource.fromId("manual"))
        assertEquals(AccentColorSource.Wallpaper, AccentColorSource.fromId("wallpaper"))
        assertEquals(AccentColorSource.Cover, AccentColorSource.fromId("cover"))
        assertEquals(AccentColorSource.Manual, AccentColorSource.fromId("unknown"))

        assertEquals(
            listOf(AccentColorSource.Manual, AccentColorSource.Cover),
            AccentColorSource.availableSources(sdkInt = 30),
        )
        assertEquals(
            listOf(AccentColorSource.Manual, AccentColorSource.Wallpaper, AccentColorSource.Cover),
            AccentColorSource.availableSources(sdkInt = 31),
        )
    }

    @Test
    fun extractCoverMonetSeed_handlesEmptyTransparentChromaticAndGrayscale() {
        assertNull(MonetThemeEngine.extractCoverMonetSeed(IntArray(0)))
        assertNull(MonetThemeEngine.extractCoverMonetSeed(IntArray(16) { 0x00FF0000 }))

        // Chromatic cover (dominant teal + minor gray)
        val chromatic = IntArray(64) { i ->
            if (i < 48) 0xFF009688.toInt() else 0xFFCCCCCC.toInt()
        }
        val chromaticSeed = MonetThemeEngine.extractCoverMonetSeed(chromatic)
        assertNotNull(chromaticSeed)
        val chromaticHct = Hct.fromInt(chromaticSeed!!)
        assertTrue("Expected chromatic seed, got chroma=${chromaticHct.chroma}", chromaticHct.chroma >= 20.0)

        // Pure grayscale cover still produces a valid neutral seed
        val grayscale = IntArray(64) { 0xFF4A4A4A.toInt() }
        val graySeed = MonetThemeEngine.extractCoverMonetSeed(grayscale)
        assertNotNull(graySeed)
        val grayHct = Hct.fromInt(graySeed!!)
        assertTrue("Expected neutral seed, got chroma=${grayHct.chroma}", grayHct.chroma < 8.0)
    }

    @Test
    fun resolveCoverAccent_preservesHueAndEnsuresReadableContrast() {
        val rawSeed = 0xFF1A237E.toInt() // very dark indigo
        val seedHue = Hct.fromInt(rawSeed).hue

        val lightAccent = MonetThemeEngine.resolveCoverAccent(rawSeed, darkTheme = false)
        val darkAccent = MonetThemeEngine.resolveCoverAccent(rawSeed, darkTheme = true)

        val lightHct = Hct.fromInt(lightAccent.toArgb())
        val darkHct = Hct.fromInt(darkAccent.toArgb())

        assertTrue("Light accent tone should be rich for white bg: ${lightHct.tone}", lightHct.tone in 40.0..48.0)
        assertTrue("Dark accent tone should be luminous for dark bg: ${darkHct.tone}", darkHct.tone in 68.0..76.0)
        assertTrue("Hue should remain close to seed", abs(lightHct.hue - seedHue) < 12.0)
        assertTrue("Light accent should have readable contrast on white", contrastRatio(lightAccent, Color.White) >= 4.5f)
        assertTrue("Dark accent should have readable contrast on dark surface", contrastRatio(darkAccent, Color.Black) >= 4.5f)
    }

    @Test
    fun resolveMonetSurfaces_lightAndDarkMaintainHierarchyAndContrast() {
        val seed = Color(0xFF007AFF)

        val light = MonetThemeEngine.resolveMonetSurfaces(seed, darkTheme = false)
        assertTrue(
            "Light mode text/bg contrast must be high: ${contrastRatio(light.onBackground, light.background)}",
            contrastRatio(light.onBackground, light.background) >= 12.0f,
        )
        assertTrue(
            "Light mode primary text on capsule contrast must be high: ${contrastRatio(light.onSurface, light.onSecondary)}",
            contrastRatio(light.onSurface, light.onSecondary) >= 11.0f,
        )
        assertTrue(
            "Light mode secondary text on capsule must meet WCAG AA: ${contrastRatio(light.onSurfaceVariant, light.onSecondary)}",
            contrastRatio(light.onSurfaceVariant, light.onSecondary) >= 4.5f,
        )
        assertTrue(
            "Light mode backdrop header text must meet WCAG AA: ${contrastRatio(light.outline, light.secondary)}",
            contrastRatio(light.outline, light.secondary) >= 4.5f,
        )
        assertTrue(
            "Light mode MD3 canvas (secondary Tone 97) should be brighter than tinted pastel capsules (onSecondary Tone 90)",
            light.secondary.luminance() > light.onSecondary.luminance(),
        )
        assertTrue(
            "Light mode background tint should stay restrained (Chroma <= 11)",
            Hct.fromInt(light.background.toArgb()).chroma <= 11.0,
        )
        assertTrue(
            "Light mode capsule (onSecondary) should carry visible MD3 Monet chroma (>= 12)",
            Hct.fromInt(light.onSecondary.toArgb()).chroma >= 12.0,
        )

        val dark = MonetThemeEngine.resolveMonetSurfaces(seed, darkTheme = true)
        assertTrue(
            "Dark mode text/bg contrast must be high: ${contrastRatio(dark.onBackground, dark.background)}",
            contrastRatio(dark.onBackground, dark.background) >= 12.0f,
        )
        assertTrue(
            "Dark mode primary text on capsule contrast must be high (WCAG AAA+): ${contrastRatio(dark.onSurface, dark.onSecondary)}",
            contrastRatio(dark.onSurface, dark.onSecondary) >= 10.0f,
        )
        assertTrue(
            "Dark mode secondary text on capsule must meet WCAG AA: ${contrastRatio(dark.onSurfaceVariant, dark.onSecondary)}",
            contrastRatio(dark.onSurfaceVariant, dark.onSecondary) >= 4.5f,
        )
        assertTrue(
            "Dark mode backdrop header text must meet WCAG AA: ${contrastRatio(dark.outline, dark.secondary)}",
            contrastRatio(dark.outline, dark.secondary) >= 4.5f,
        )
        assertTrue(
            "Dark mode elevated MD3 capsules (onSecondary Tone 22) should be brighter than canvas (secondary Tone 10)",
            dark.onSecondary.luminance() > dark.secondary.luminance(),
        )
        assertTrue(
            "Dark mode background tint should stay restrained (Chroma <= 11)",
            Hct.fromInt(dark.background.toArgb()).chroma <= 11.0,
        )
        assertTrue(
            "Dark mode capsule (onSecondary) should carry visible MD3 Monet chroma (>= 12)",
            Hct.fromInt(dark.onSecondary.toArgb()).chroma >= 12.0,
        )
    }

    private fun assertAchromatic(color: Color) {
        val argb = color.toArgb()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        assertTrue(
            "Expected achromatic gray, got ${AppAccentColors.formatHex(color)} (spread=$spread)",
            spread <= 1,
        )
    }

    @Test
    fun resolveMonetSurfaces_neutralSeedStaysAchromatic() {
        val neutralSeed = Color(0xFF808080)
        val light = MonetThemeEngine.resolveMonetSurfaces(neutralSeed, darkTheme = false)
        val dark = MonetThemeEngine.resolveMonetSurfaces(neutralSeed, darkTheme = true)

        listOf(light, dark).forEach { palette ->
            assertAchromatic(palette.background)
            assertAchromatic(palette.secondary)
            assertAchromatic(palette.onSecondary)
            assertAchromatic(palette.onSurfaceVariant)
            assertAchromatic(palette.surfaceVariant)
            assertAchromatic(palette.surfaceContainerLowest)
            assertAchromatic(palette.surfaceContainerLow)
            assertAchromatic(palette.surfaceContainer)
            assertAchromatic(palette.surfaceContainerHigh)
            assertAchromatic(palette.surfaceContainerHighest)
            assertAchromatic(palette.outline)
            assertAchromatic(palette.outlineVariant)
            assertAchromatic(palette.primaryContainer)
            assertAchromatic(palette.secondaryContainer)
        }
    }

    @Test
    fun extractCoverMonetSeed_stridedLargeArrayAndCachingAreConsistent() {
        // 512x512 large pixel buffer triggers strided downsampling (<= 4096 pixels)
        val largePixels = IntArray(512 * 512) { i ->
            if (i % 4 != 0) 0xFF2E7D32.toInt() else 0xFFEEEEEE.toInt()
        }
        val seed = MonetThemeEngine.extractCoverMonetSeed(largePixels)
        assertNotNull(seed)
        val accentFirst = MonetThemeEngine.resolveCoverAccent(seed!!, darkTheme = false)
        val accentSecond = MonetThemeEngine.resolveCoverAccent(seed, darkTheme = false)
        assertEquals(accentFirst, accentSecond)

        val surfaceFirst = MonetThemeEngine.resolveMonetSurfaces(accentFirst, darkTheme = true)
        val surfaceSecond = MonetThemeEngine.resolveMonetSurfaces(accentFirst, darkTheme = true)
        assertEquals(surfaceFirst, surfaceSecond)
    }
}

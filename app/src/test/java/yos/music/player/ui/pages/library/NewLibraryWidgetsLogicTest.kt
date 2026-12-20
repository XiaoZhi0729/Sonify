package yos.music.player.ui.pages.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class NewLibraryWidgetsLogicTest {

    private fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun compositeOver(foreground: Color, background: Color): Color {
        val a = foreground.alpha
        return Color(
            red = foreground.red * a + background.red * (1f - a),
            green = foreground.green * a + background.green * (1f - a),
            blue = foreground.blue * a + background.blue * (1f - a),
            alpha = 1f
        )
    }

    @Test
    fun `resolveFmWidgetPalette varies across distinct hues in light and dark modes`() {
        val hues = listOf(20f, 140f, 260f)
        for (isDark in listOf(false, true)) {
            val palettes = hues.map { resolveFmWidgetPalette(it, isDark) }
            assertNotEquals(palettes[0].bgStart, palettes[1].bgStart)
            assertNotEquals(palettes[1].bgStart, palettes[2].bgStart)
            assertNotEquals(palettes[0].bgEnd, palettes[1].bgEnd)
            assertNotEquals(palettes[0].glow, palettes[1].glow)
        }
    }

    @Test
    fun `resolveFmWidgetPalette adapts luminance and meets WCAG contrast across all hues`() {
        for (step in 0 until 12) {
            val hue = step * 30f
            val light = resolveFmWidgetPalette(hue, isDark = false)
            val dark = resolveFmWidgetPalette(hue, isDark = true)

            assertTrue("Light bgStart should be bright for hue=$hue", light.bgStart.luminance() > 0.70f)
            assertTrue("Light bgEnd should be bright for hue=$hue", light.bgEnd.luminance() > 0.65f)
            assertTrue("Light primaryText should be dark for hue=$hue", light.primaryText.luminance() < 0.08f)

            assertTrue("Dark bgStart should be dark for hue=$hue", dark.bgStart.luminance() < 0.08f)
            assertTrue("Dark bgEnd should be dark for hue=$hue", dark.bgEnd.luminance() < 0.06f)
            assertEquals(Color.White, dark.primaryText)

            assertTrue(
                "Light primary contrast < 7.0 at hue=$hue",
                contrastRatio(light.primaryText, light.bgStart) >= 7.0f &&
                    contrastRatio(light.primaryText, light.bgEnd) >= 7.0f
            )
            assertTrue(
                "Dark primary contrast < 7.0 at hue=$hue",
                contrastRatio(dark.primaryText, dark.bgStart) >= 7.0f &&
                    contrastRatio(dark.primaryText, dark.bgEnd) >= 7.0f
            )

            val lightSecondaryOnEnd = compositeOver(light.secondaryText, light.bgEnd)
            val darkSecondaryOnStart = compositeOver(dark.secondaryText, dark.bgStart)
            assertTrue(
                "Light secondary contrast < 4.5 at hue=$hue",
                contrastRatio(lightSecondaryOnEnd, light.bgEnd) >= 4.5f
            )
            assertTrue(
                "Dark secondary contrast < 4.5 at hue=$hue",
                contrastRatio(darkSecondaryOnStart, dark.bgStart) >= 4.5f
            )
        }
    }

    @Test
    fun `resolveFmWidgetPalette null hue provides high contrast fallbacks`() {
        val light = resolveFmWidgetPalette(hue = null, isDark = false)
        val dark = resolveFmWidgetPalette(hue = null, isDark = true)

        assertTrue(light.bgStart.luminance() > 0.70f)
        assertTrue(dark.bgStart.luminance() < 0.08f)
        assertTrue(contrastRatio(light.primaryText, light.bgStart) >= 7.0f)
        assertTrue(contrastRatio(light.primaryText, light.bgEnd) >= 7.0f)
        assertTrue(contrastRatio(dark.primaryText, dark.bgStart) >= 7.0f)
        assertTrue(contrastRatio(dark.primaryText, dark.bgEnd) >= 7.0f)
    }

    @Test
    fun `DailyRecommendPaging computes pageCount and pageRange accurately`() {
        assertEquals(0, DailyRecommendPaging.pageCount(0))
        assertEquals(1, DailyRecommendPaging.pageCount(1))
        assertEquals(1, DailyRecommendPaging.pageCount(3))
        assertEquals(2, DailyRecommendPaging.pageCount(4))
        assertEquals(2, DailyRecommendPaging.pageCount(6))
        assertEquals(3, DailyRecommendPaging.pageCount(7))
        assertEquals(7, DailyRecommendPaging.pageCount(20))

        assertEquals(IntRange.EMPTY, DailyRecommendPaging.pageRange(0, 0))
        assertEquals(IntRange.EMPTY, DailyRecommendPaging.pageRange(7, -1))
        assertEquals(IntRange.EMPTY, DailyRecommendPaging.pageRange(7, 3))
        assertEquals(0 until 3, DailyRecommendPaging.pageRange(7, 0))
        assertEquals(3 until 6, DailyRecommendPaging.pageRange(7, 1))
        assertEquals(6 until 7, DailyRecommendPaging.pageRange(7, 2))
    }

    @Test
    fun `DailyRecommendPaging resolveSwipeTarget handles drags, flicks, and bounds`() {
        // Swipe UP past drag threshold advances
        assertEquals(
            1,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 0,
                pageCount = 4,
                netDragYPx = -50f,
                velocityYPxPerSec = 0f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        // Swipe DOWN past drag threshold returns
        assertEquals(
            1,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 2,
                pageCount = 4,
                netDragYPx = 50f,
                velocityYPxPerSec = 0f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        // Fast upward flick with small drag advances
        assertEquals(
            2,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 1,
                pageCount = 4,
                netDragYPx = -12f,
                velocityYPxPerSec = -650f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        // Sub-threshold drag stays on current page
        assertEquals(
            1,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 1,
                pageCount = 4,
                netDragYPx = -15f,
                velocityYPxPerSec = -100f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        // Clamped at bounds
        assertEquals(
            0,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 0,
                pageCount = 4,
                netDragYPx = 120f,
                velocityYPxPerSec = 900f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        assertEquals(
            3,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 3,
                pageCount = 4,
                netDragYPx = -120f,
                velocityYPxPerSec = -900f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
        // Single page always stays 0
        assertEquals(
            0,
            DailyRecommendPaging.resolveSwipeTarget(
                currentPage = 0,
                pageCount = 1,
                netDragYPx = -120f,
                velocityYPxPerSec = -900f,
                dragThresholdPx = 40f,
                velocityThresholdPxPerSec = 500f
            )
        )
    }

    @Test
    fun `resolveHeroRailLayout chooses one-up, two-plus-one, and inline three-up tiers`() {
        val phone = resolveHeroRailLayout(390.dp, cardCount = 3)
        assertEquals(HeroRailLayoutMode.OneUpPager, phone.mode)
        assertEquals(1, phone.cardsPerPage)
        assertEquals(3, phone.pageCount)
        assertTrue(phone.usesPager)

        val portraitSidebar = resolveHeroRailLayout(520.dp, cardCount = 3)
        assertEquals(HeroRailLayoutMode.OneUpPager, portraitSidebar.mode)
        assertEquals(3, portraitSidebar.pageCount)

        val tabletSidebarLower = resolveHeroRailLayout(600.dp, cardCount = 3)
        assertEquals(HeroRailLayoutMode.TwoUpPager, tabletSidebarLower.mode)
        assertEquals(2, tabletSidebarLower.cardsPerPage)
        assertEquals(2, tabletSidebarLower.pageCount)
        assertTrue(tabletSidebarLower.usesPager)

        val tabletSidebarUpper = resolveHeroRailLayout(979.dp, cardCount = 3)
        assertEquals(HeroRailLayoutMode.TwoUpPager, tabletSidebarUpper.mode)
        assertEquals(2, tabletSidebarUpper.pageCount)

        val tabletFull = resolveHeroRailLayout(980.dp, cardCount = 3)
        assertEquals(HeroRailLayoutMode.InlineRow, tabletFull.mode)
        assertEquals(3, tabletFull.cardsPerPage)
        assertEquals(1, tabletFull.pageCount)
        assertFalse(tabletFull.usesPager)

        val twoCardsWide = resolveHeroRailLayout(700.dp, cardCount = 2)
        assertEquals(HeroRailLayoutMode.InlineRow, twoCardsWide.mode)
        assertEquals(1, twoCardsWide.pageCount)
        assertFalse(twoCardsWide.usesPager)
    }

    @Test
    fun `resolveHeroCardWidth computes exact card widths across row sizes`() {
        // 390dp phone, 1 card: 390 - 40 = 350dp
        assertEquals(350f, resolveHeroCardWidth(390.dp, cardsInRow = 1).value, 0.01f)
        // 740dp tablet pane with sidebar, Page 1 (2 cards): (740 - 40 - 14) / 2 = 343dp
        assertEquals(343f, resolveHeroCardWidth(740.dp, cardsInRow = 2).value, 0.01f)
        // 740dp tablet pane with sidebar, Page 2 (3rd full-width card): 740 - 40 = 700dp
        assertEquals(700f, resolveHeroCardWidth(740.dp, cardsInRow = 1).value, 0.01f)
        // 980dp full landscape, 3 cards: (980 - 40 - 28) / 3 = 304dp
        assertEquals(304f, resolveHeroCardWidth(980.dp, cardsInRow = 3).value, 0.01f)
    }

    @Test
    fun `DailyRecommendPaging resolves multi-column counts and page ranges accurately`() {
        // Phone / 2-up / 3-up standard cards stay 1 column
        assertEquals(1, DailyRecommendPaging.resolveColumns(cardWidthDp = 350f, isCompactPhone = false))
        assertEquals(1, DailyRecommendPaging.resolveColumns(cardWidthDp = 460f, isCompactPhone = false))

        // Medium full-width 3rd card (e.g. 648dp - 700dp) -> 2 columns (6 items/page)
        assertEquals(2, DailyRecommendPaging.resolveColumns(cardWidthDp = 540f, isCompactPhone = false))
        assertEquals(2, DailyRecommendPaging.resolveColumns(cardWidthDp = 648f, isCompactPhone = false))
        assertEquals(2, DailyRecommendPaging.resolveColumns(cardWidthDp = 700f, isCompactPhone = false))

        // Large full-width 3rd card (>= ~730dp) -> 3 columns (9 items/page), capped at 3
        assertEquals(3, DailyRecommendPaging.resolveColumns(cardWidthDp = 735f, isCompactPhone = false))
        assertEquals(3, DailyRecommendPaging.resolveColumns(cardWidthDp = 860f, isCompactPhone = false))
        assertEquals(3, DailyRecommendPaging.resolveColumns(cardWidthDp = 1200f, isCompactPhone = false))

        // Multi-column pageCount and pageRange
        assertEquals(6, DailyRecommendPaging.pageSize(columns = 2))
        assertEquals(9, DailyRecommendPaging.pageSize(columns = 3))

        assertEquals(4, DailyRecommendPaging.pageCount(totalSongs = 20, columns = 2))
        assertEquals(0 until 6, DailyRecommendPaging.pageRange(totalSongs = 20, page = 0, columns = 2))
        assertEquals(6 until 12, DailyRecommendPaging.pageRange(totalSongs = 20, page = 1, columns = 2))
        assertEquals(18 until 20, DailyRecommendPaging.pageRange(totalSongs = 20, page = 3, columns = 2))
        assertEquals(IntRange.EMPTY, DailyRecommendPaging.pageRange(totalSongs = 20, page = 4, columns = 2))

        assertEquals(3, DailyRecommendPaging.pageCount(totalSongs = 20, columns = 3))
        assertEquals(0 until 9, DailyRecommendPaging.pageRange(totalSongs = 20, page = 0, columns = 3))
        assertEquals(9 until 18, DailyRecommendPaging.pageRange(totalSongs = 20, page = 1, columns = 3))
        assertEquals(18 until 20, DailyRecommendPaging.pageRange(totalSongs = 20, page = 2, columns = 3))
    }
}

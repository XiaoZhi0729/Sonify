package yos.music.player.ui.pages.settings.performance.userinterface

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorSectionLayoutTest {
    private fun rowSpan(layout: ThemeColorGridLayout): Float {
        return layout.swatchSize.value * layout.columns +
            layout.horizontalGap.value * (layout.columns - 1)
    }

    @Test
    fun portraitTabletDisplaysAllSwatchesInSingleRowFillingFullWidth() {
        val width = 540.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(12, layout.columns)
        assertTrue(layout.swatchSize >= 38.dp)
        assertTrue(layout.horizontalGap >= 6.dp)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }

    @Test
    fun wideContainerDisplaysAllSwatchesInSingleRowFillingFullWidth() {
        val width = 620.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(12, layout.columns)
        assertEquals(44.dp, layout.swatchSize)
        assertTrue(layout.horizontalGap >= 6.dp)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }

    @Test
    fun ultraWideContainerGrowsSwatchUpToCapAndFillsFullWidth() {
        val width = 1140.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(12, layout.columns)
        assertEquals(60.dp, layout.swatchSize)
        assertTrue(layout.horizontalGap < layout.swatchSize)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }

    @Test
    fun portraitPhoneKeepsDefaultSwatchSizeAndTwoBalancedRowsOfSix() {
        val width = 300.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(6, layout.columns)
        assertEquals(44.dp, layout.swatchSize)
        assertEquals(7.2f, layout.horizontalGap.value, 0.05f)
        assertEquals(10.dp, layout.verticalGap)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }

    @Test
    fun foldableWidthBalancesTwoRowsWithoutEmptyMargins() {
        val width = 450.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(6, layout.columns)
        assertTrue(layout.swatchSize > 44.dp)
        assertTrue(layout.swatchSize <= 60.dp)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }

    @Test
    fun narrowPhoneBalancesThreeRowsOfFourInsteadOfFiveAndTwo() {
        val width = 260.dp
        val layout = resolveThemeColorGridLayout(
            availableWidth = width,
            totalCount = 12,
        )
        assertEquals(4, layout.columns)
        assertEquals(width.value, rowSpan(layout), 0.05f)
    }
}

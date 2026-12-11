package yos.music.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundOrientationSwapTest {

    @Test
    fun nearSquareFoldableStationaryDoesNotSwapDimensions() {
        // Physical edge-to-edge 2076x2152 (w < h), while configuration subtracts status/nav bars
        // leaving 2076x2002 (cfgW > cfgH -> configLandscape = true).
        assertFalse(
            shouldSwapBackgroundDimensions(
                rawW = 2076,
                rawH = 2152,
                cfgWPx = 2076f,
                cfgHPx = 2002f,
                configLandscape = true,
            ),
        )
        // Reverse stationary portrait case where bars narrow width slightly.
        assertFalse(
            shouldSwapBackgroundDimensions(
                rawW = 2152,
                rawH = 2076,
                cfgWPx = 2002f,
                cfgHPx = 2076f,
                configLandscape = false,
            ),
        )
    }

    @Test
    fun genuineNinetyDegreeRotationSwapsStaleParentDimensions() {
        // Phone rotating portrait (1280x2772) -> landscape (2650x1280).
        assertTrue(
            shouldSwapBackgroundDimensions(
                rawW = 1280,
                rawH = 2772,
                cfgWPx = 2650f,
                cfgHPx = 1280f,
                configLandscape = true,
            ),
        )
        // Tablet rotating landscape (2800x2000) -> portrait (2000x2680).
        assertTrue(
            shouldSwapBackgroundDimensions(
                rawW = 2800,
                rawH = 2000,
                cfgWPx = 2000f,
                cfgHPx = 2680f,
                configLandscape = false,
            ),
        )
    }

    @Test
    fun matchingOrientationOrInvalidSizesNeverSwap() {
        assertFalse(
            shouldSwapBackgroundDimensions(
                rawW = 2800,
                rawH = 2000,
                cfgWPx = 2800f,
                cfgHPx = 1900f,
                configLandscape = true,
            ),
        )
        assertFalse(
            shouldSwapBackgroundDimensions(
                rawW = 0,
                rawH = 2000,
                cfgWPx = 2800f,
                cfgHPx = 1900f,
                configLandscape = true,
            ),
        )
    }
}

package yos.music.player.ui.widgets.dropdown

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SonifyLiquidMenuViewportTest {

    @Test
    fun bottomOverlayTakesPriorityOverSmallerSystemNavBar() {
        val viewport = computeSonifyMenuSafeViewport(
            windowSize = IntSize(1080, 2400),
            safeLeft = 0,
            safeTop = 96,
            safeRight = 0,
            safeBottom = 72,
            bottomOverlayPx = 360,
            edgeInsetPx = 30,
        )
        assertEquals(30, viewport.left)
        assertEquals(126, viewport.top)
        assertEquals(1050, viewport.right)
        assertEquals(2400 - 360 - 30, viewport.bottom)
    }

    @Test
    fun systemNavBarOrImeTakesPriorityWhenLargerThanBottomOverlay() {
        val viewport = computeSonifyMenuSafeViewport(
            windowSize = IntSize(1080, 2400),
            safeLeft = 0,
            safeTop = 96,
            safeRight = 0,
            safeBottom = 820,
            bottomOverlayPx = 360,
            edgeInsetPx = 30,
        )
        assertEquals(2400 - 820 - 30, viewport.bottom)
    }

    @Test
    fun tinyWindowNeverProducesInvertedOrEmptyViewport() {
        val viewport = computeSonifyMenuSafeViewport(
            windowSize = IntSize(40, 40),
            safeLeft = 30,
            safeTop = 30,
            safeRight = 30,
            safeBottom = 30,
            bottomOverlayPx = 200,
            edgeInsetPx = 20,
        )
        assertTrue(viewport.width >= 1)
        assertTrue(viewport.height >= 1)
        assertTrue(viewport.left < viewport.right)
        assertTrue(viewport.top < viewport.bottom)
    }
}

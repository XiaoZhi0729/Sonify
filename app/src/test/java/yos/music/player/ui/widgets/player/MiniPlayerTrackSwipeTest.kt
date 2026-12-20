package yos.music.player.ui.widgets.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerTrackSwipeTest {
    @Test
    fun swipeDirectionUsesVelocityOrHalfTheActualTitleViewport() {
        assertEquals(0, miniPlayerSwipeDirection(-99f, 200, 0f))
        assertEquals(1, miniPlayerSwipeDirection(-100f, 200, 0f))
        assertEquals(-1, miniPlayerSwipeDirection(100f, 200, 0f))
        assertEquals(0, miniPlayerSwipeDirection(-149f, 300, 0f))
        assertEquals(1, miniPlayerSwipeDirection(-150f, 300, 0f))
        assertEquals(1, miniPlayerSwipeDirection(-5f, 200, -500f))
        assertEquals(-1, miniPlayerSwipeDirection(5f, 200, 500f))
        assertEquals(-1, miniPlayerSwipeDirection(-120f, 200, 600f))
        assertEquals(0, miniPlayerSwipeDirection(-50f, 0, -800f))
    }

    @Test
    fun releaseVelocityFractionConvertsAndClampsSafely() {
        assertEquals(0f, swipeReleaseVelocityFraction(-1000f, 0), 0f)
        assertEquals(-3f, swipeReleaseVelocityFraction(-600f, 200), 0.0001f)
        assertEquals(2.5f, swipeReleaseVelocityFraction(500f, 200), 0.0001f)
        assertEquals(-8f, swipeReleaseVelocityFraction(-5000f, 200), 0f)
        assertEquals(8f, swipeReleaseVelocityFraction(5000f, 200), 0f)
    }

    @Test
    fun boundaryResistanceKeepsNeighborsExactAndSoftensEmptyEdges() {
        assertEquals(-0.6f, applySwipeBoundaryResistance(-0.6f, hasPrev = true, hasNext = true), 0f)
        assertEquals(0.6f, applySwipeBoundaryResistance(0.6f, hasPrev = true, hasNext = true), 0f)
        assertEquals(-1f, applySwipeBoundaryResistance(-1.5f, hasPrev = true, hasNext = true), 0f)

        val dampedNext = applySwipeBoundaryResistance(-1.0f, hasPrev = true, hasNext = false)
        val dampedPrev = applySwipeBoundaryResistance(1.0f, hasPrev = false, hasNext = true)
        assertTrue(dampedNext < 0f && dampedNext > -0.28f)
        assertEquals(-dampedNext, dampedPrev, 0.0001f)

        assertTrue(applySwipeBoundaryResistance(-10f, hasPrev = false, hasNext = false) > -0.28f)
        assertTrue(applySwipeBoundaryResistance(10f, hasPrev = false, hasNext = false) < 0.28f)
    }
}

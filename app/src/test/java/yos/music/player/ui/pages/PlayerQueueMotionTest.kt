package yos.music.player.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerQueueMotionTest {

    @Test
    fun snapTarget_revealsHistoryWhenPulledPastQuarterThreshold() {
        val target = playerQueueSnapTarget(
            coverTop = 120f,
            coverHeight = 86f,
            viewportHeight = 600f,
            scrollDirection = -1,
            hasHistory = true,
            canPinUpcoming = true,
            historyHeight = 400f,
        )
        assertEquals(400f, target!!, 0.001f)
    }

    @Test
    fun snapTarget_returnsToHeaderWhenPulledLessThanThresholdOrNoHistory() {
        val belowThreshold = playerQueueSnapTarget(
            coverTop = 60f,
            coverHeight = 86f,
            viewportHeight = 600f,
            scrollDirection = -1,
            hasHistory = true,
            canPinUpcoming = true,
            historyHeight = 400f,
        )
        assertEquals(0f, belowThreshold!!, 0.001f)

        val noHistory = playerQueueSnapTarget(
            coverTop = 250f,
            coverHeight = 86f,
            viewportHeight = 600f,
            scrollDirection = -1,
            hasHistory = false,
            canPinUpcoming = true,
            historyHeight = 400f,
        )
        assertEquals(0f, noHistory!!, 0.001f)
    }

    @Test
    fun snapTarget_collapsesHeaderOnUpwardScrollWhenPinAllowed() {
        val collapsed = playerQueueSnapTarget(
            coverTop = -24f,
            coverHeight = 86f,
            viewportHeight = 600f,
            scrollDirection = 1,
            hasHistory = false,
            canPinUpcoming = true,
        )
        assertEquals(-86f, collapsed!!, 0.001f)

        val cannotPin = playerQueueSnapTarget(
            coverTop = -24f,
            coverHeight = 86f,
            viewportHeight = 600f,
            scrollDirection = 1,
            hasHistory = false,
            canPinUpcoming = false,
        )
        assertEquals(0f, cannotPin!!, 0.001f)
    }

    @Test
    fun snapTarget_returnsNullOutsideHeaderRange() {
        assertNull(
            playerQueueSnapTarget(
                coverTop = -120f,
                coverHeight = 86f,
                viewportHeight = 600f,
                scrollDirection = 1,
                hasHistory = true,
                canPinUpcoming = true,
            ),
        )
    }

    @Test
    fun tailHeight_supportsCollapsingHeaderWhenUpcomingScrolls() {
        val tail = playerQueueTailHeight(
            viewportHeight = 600f,
            contentHeight = 580f,
            rowHeight = 56f,
            bottomContentPadding = 44f,
            coverHeight = 86f,
            keepHeaderCollapsed = false,
        )
        assertEquals(106f, tail, 0.001f)
    }

    @Test
    fun autoplaySectionIndex_mapsRelativeToUpcomingRows() {
        assertEquals(
            2,
            playerQueueAutoplaySectionIndex(
                currentQueueIndex = 3,
                autoplayQueueIndex = 6,
                displayedCount = 8,
                inlineCurrent = true,
            ),
        )
        assertEquals(
            8,
            playerQueueAutoplaySectionIndex(
                currentQueueIndex = 3,
                autoplayQueueIndex = -1,
                displayedCount = 8,
                inlineCurrent = true,
            ),
        )
    }

    @Test
    fun rowPlacement_interpolatesSurvivorsAndFadesEnteringOrExitingRows() {
        val survivor = queueRowPlacement(
            before = QueueRowPlacement(top = 100f, opacity = 1f),
            after = QueueRowPlacement(top = 200f, opacity = 1f),
            progress = 0.5f,
        )
        assertEquals(150f, survivor.top, 0.001f)
        assertEquals(1f, survivor.opacity, 0.001f)

        val entering = queueRowPlacement(
            before = null,
            after = QueueRowPlacement(top = 240f, opacity = 1f),
            progress = 0.25f,
        )
        assertEquals(240f, entering.top, 0.001f)
        assertEquals(0.25f, entering.opacity, 0.001f)

        val exiting = queueRowPlacement(
            before = QueueRowPlacement(top = 80f, opacity = 1f),
            after = null,
            progress = 0.75f,
        )
        assertEquals(80f, exiting.top, 0.001f)
        assertEquals(0.25f, exiting.opacity, 0.001f)
    }

    @Test
    fun artworkTarget_clampsOffscreenEdgesAndFadesProportionally() {
        val atRest = computeQueueArtworkTarget(headerTop = 0f, headerHeight = 70f, viewportHeight = 600f)
        assertEquals(0f, atRest.topOffset, 0.001f)
        assertEquals(1f, atRest.opacity, 0.001f)

        val halfCollapsed = computeQueueArtworkTarget(headerTop = -35f, headerHeight = 70f, viewportHeight = 600f)
        assertEquals(-35f, halfCollapsed.topOffset, 0.001f)
        assertEquals(0.5f, halfCollapsed.opacity, 0.001f)

        val fullyOffTop = computeQueueArtworkTarget(headerTop = -200f, headerHeight = 70f, viewportHeight = 600f)
        assertEquals(-70f, fullyOffTop.topOffset, 0.001f)
        assertEquals(0f, fullyOffTop.opacity, 0.001f)
    }
}

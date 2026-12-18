package yos.music.player.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBottomDockGeometryTest {
    @Test
    fun threeControlsAlignWithPhoneTransportCenters() {
        val screenWidth = 393f
        val pageInset = 26f
        val geometry = geometry(width = screenWidth - 2f * pageInset, itemCount = 3)
        val expectedTransportCenters = listOf(93.75f, 196.5f, 299.25f)

        expectedTransportCenters.forEachIndexed { index, expected ->
            assertEquals(
                expected,
                pageInset + geometry.firstCenter + geometry.centerSpacing * index,
                0.001f,
            )
        }
    }

    @Test
    fun fourControlsKeepPageEdgeAlignmentOnTypicalPhone() {
        val width = 393f - 2f * 26f
        val geometry = geometry(width = width, itemCount = 4)

        assertEquals(18f, geometry.firstCenter, 0.001f)
        assertEquals(width - 18f, geometry.firstCenter + 3f * geometry.centerSpacing, 0.001f)
        assertEquals(140f, geometry.outputMaxWidth, 0.001f)
    }

    @Test
    fun widePlayersKeepAuxiliaryControlsTogetherAndCentered() {
        for (itemCount in listOf(3, 4, 5)) {
            val geometry = geometry(width = 1024f, itemCount = itemCount)
            val lastCenter = geometry.firstCenter + geometry.centerSpacing * (itemCount - 1)

            assertEquals(102.75f, geometry.centerSpacing, 0.001f)
            assertEquals(1024f, geometry.firstCenter + lastCenter, 0.001f)
        }
    }

    @Test
    fun longDeviceLabelLeavesGapToBothNeighborsOnNarrowPhone() {
        val geometry = geometry(width = 268f, itemCount = 4)
        val outputCenter = geometry.firstCenter + 2f * geometry.centerSpacing
        val previousButtonRight = geometry.firstCenter + geometry.centerSpacing + 18f
        val nextButtonLeft = geometry.firstCenter + 3f * geometry.centerSpacing - 18f
        val labelLeft = outputCenter - geometry.outputMaxWidth / 2f
        val labelRight = outputCenter + geometry.outputMaxWidth / 2f

        assertTrue(geometry.outputMaxWidth < 140f)
        assertTrue(labelLeft - previousButtonRight >= 8f - 0.001f)
        assertTrue(nextButtonLeft - labelRight >= 8f - 0.001f)
    }

    @Test
    fun twoControlsKeepOutputLabelWithinTheLeadingEdge() {
        val geometry = geometry(width = 341f, itemCount = 2)

        assertTrue(geometry.firstCenter - geometry.outputMaxWidth / 2f >= 0f)
    }

    @Test
    fun emptyAndSingleControlLayoutsHaveNoArtificialSpacing() {
        assertEquals(PlayerBottomDockGeometry(0f, 0f, 0f), geometry(width = 341f, itemCount = 0))
        assertEquals(
            PlayerBottomDockGeometry(40f, 0f, 80f),
            geometry(width = 80f, itemCount = 1),
        )
    }

    @Test
    fun extremelyNarrowAndInvalidInputsStayFiniteAndNonNegative() {
        for (width in listOf(0f, 1f, 20f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            for (itemCount in listOf(-1, 0, 1, 3, 4)) {
                val geometry = geometry(width = width, itemCount = itemCount)
                listOf(geometry.firstCenter, geometry.centerSpacing, geometry.outputMaxWidth).forEach {
                    assertTrue("width=$width count=$itemCount value=$it", it.isFinite() && it >= 0f)
                }
            }
        }
    }

    private fun geometry(width: Float, itemCount: Int) = playerBottomDockGeometry(
        width = width,
        itemCount = itemCount,
        itemSize = 36f,
        preferredCenterSpacing = 102.75f,
        outputPreferredMaxWidth = 140f,
        minimumGap = 8f,
    )
}

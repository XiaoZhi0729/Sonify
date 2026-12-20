package yos.music.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomChromeGeometryTest {
    @Test
    fun widePhoneMiniBarThinsAroundItsFixedBottomEdge() {
        val compact = bottomChromeCompactHeight(62.dp, phone = true, landscape = true)
        assertEquals(50.dp, compact)
        assertEquals(62.dp, bottomChromeCompactHeight(62.dp, phone = false, landscape = true))
        assertEquals(43.dp, bottomChromeCompactHeight(43.dp, phone = true, landscape = false))
        fun mini(progress: Float) = bottomChromeMiniRect(
            width = 850f,
            height = 393f,
            expandedNavigationWidth = 237f,
            expandedNavigationHeight = 58f,
            navigationInset = 24f,
            miniHeight = 62f,
            split = true,
            gap = 5f,
            compactGap = 8f,
            progress = progress,
            compactHeight = compact.value,
        )
        assertEquals(62f, mini(0f).height, .001f)
        assertEquals(56f, mini(.5f).height, .001f)
        assertEquals(50f, mini(1f).height, .001f)
        assertEquals(mini(0f).bottom, mini(1f).bottom, .001f)
        assertEquals(850f * .035f + compact.value + 8f, mini(1f).left, .001f)
    }

    @Test
    fun tabletChromeStaysExpandedWhilePhoneLandscapeRetainsThePhonePolicy() {
        assertTrue(supportsCompactBottomChrome(393))
        assertTrue(supportsCompactBottomChrome(599))
        assertFalse(supportsCompactBottomChrome(600))
        assertFalse(supportsCompactBottomChrome(800))
    }

    @Test
    fun theMiniKeepsItsOriginalEndpointAndJoinsBothCompactButtonsOnPhoneAndSplit() {
        fun rect(split: Boolean, p: Float, width: Float = 400f) = bottomChromeMiniRect(
            width = width,
            height = 800f,
            expandedNavigationWidth = width * .93f * (if (split) .30f else 1f),
            expandedNavigationHeight = 58f,
            navigationInset = 24f,
            miniHeight = 43f,
            split = split,
            gap = 5f,
            compactGap = 8f,
            progress = p,
        )
        val phone = rect(false, 0f)
        assertEquals(14f, phone.left, .001f)
        assertEquals(713f, phone.bottom, .001f)
        val split = rect(true, 0f)
        assertEquals(14f, split.left, .001f)
        assertEquals(259.4f, split.right, .001f)
        assertEquals(776f, split.bottom, .001f)
        for (isSplit in listOf(false, true)) {
            val compact = rect(isSplit, 1f)
            assertEquals(65f, compact.left, .001f)
            assertEquals(335f, compact.right, .001f)
            assertEquals(776f, compact.bottom, .001f)
            for (p in listOf(.1f, .5f, .9f, .4f)) {
                val frame = rect(isSplit, p)
                assertEquals(43f, frame.height, .001f)
                assertTrue(frame.width > 0f)
                assertTrue(
                    "Subpixel interpolation must stay between the two endpoints: $frame",
                    frame.bottom >= rect(isSplit, 0f).bottom - .001f && frame.bottom <= compact.bottom + .001f
                )
            }
            val resized = rect(isSplit, .5f, 900f)
            assertTrue(resized.width > rect(isSplit, .5f).width)
        }
        assertTrue(rect(false, 1f, 70f).width >= 1f)
    }

    @Test
    fun portraitDemoBottomBarAlignsCompactMiniWithCenteredCircles() {
        val edgeInset = (58f - 43f) / 2f // 7.5
        val expanded = bottomChromeMiniRect(
            width = 400f,
            height = 800f,
            expandedNavigationWidth = 372f,
            expandedNavigationHeight = 58f,
            navigationInset = 24f,
            miniHeight = 43f,
            split = false,
            gap = 5f,
            compactGap = 8f,
            progress = 0f,
            compactEdgeInset = edgeInset,
        )
        assertEquals(14f, expanded.left, .001f)
        assertEquals(386f, expanded.right, .001f)
        assertEquals(713f, expanded.bottom, .001f)

        val compact = bottomChromeMiniRect(
            width = 400f,
            height = 800f,
            expandedNavigationWidth = 372f,
            expandedNavigationHeight = 58f,
            navigationInset = 24f,
            miniHeight = 43f,
            split = false,
            gap = 5f,
            compactGap = 8f,
            progress = 1f,
            compactEdgeInset = edgeInset,
        )
        // Left circle [21.5, 64.5], gap 8 -> mini left 72.5; right mirror -> 327.5
        assertEquals(72.5f, compact.left, .001f)
        assertEquals(327.5f, compact.right, .001f)
        assertEquals(768.5f, compact.bottom, .001f)
        assertEquals(43f, compact.height, .001f)
    }

    @Test
    fun phoneLandscapeStacksCenteredMiniAboveHorizontalBar() {
        val expanded = bottomChromeMiniRect(
            width = 850f,
            height = 393f,
            expandedNavigationWidth = 520f,
            expandedNavigationHeight = 46f,
            navigationInset = 24f,
            miniHeight = 43f,
            split = false,
            gap = 5f,
            compactGap = 8f,
            progress = 0f,
            compactHeight = 43f,
        )
        assertEquals(165f, expanded.left, .001f)
        assertEquals(685f, expanded.right, .001f)
        assertEquals(318f, expanded.bottom, .001f)
        assertEquals(43f, expanded.height, .001f)
    }

    @Test
    fun tabletSidebarPushShiftsAndCentersMiniWithinRightPane() {
        assertTrue(isTabletNavigationMode(600))
        assertTrue(isTabletNavigationMode(800))
        assertFalse(isTabletNavigationMode(411))

        val shifted = bottomChromeMiniRect(
            width = 1200f,
            height = 800f,
            expandedNavigationWidth = 0f,
            expandedNavigationHeight = 0f,
            navigationInset = 24f,
            miniHeight = 62f,
            split = false,
            gap = 5f,
            compactGap = 8f,
            progress = 0f,
            bottomBarVisibility = 0f,
            contentStartInset = 320f,
            miniMaxWidth = 680f,
        )
        // Right pane [320, 1200] (width 880), centered 680 -> [420, 1100]
        assertEquals(420f, shifted.left, .001f)
        assertEquals(1100f, shifted.right, .001f)
        assertEquals(776f, shifted.bottom, .001f)
        assertEquals(62f, shifted.height, .001f)
    }

    @Test
    fun playerSinkOffsetAndDetachTrackProgressAndClearance() {
        val barHeight = 246f
        val extraClearance = 48f
        assertEquals(294f, bottomBarPlayerSinkTravelPx(barHeight, extraClearance), 0.001f)
        assertEquals(0f, bottomBarPlayerSinkTravelPx(-10f, -5f), 0.001f)

        assertEquals(0f, bottomBarPlayerSinkOffsetPx(0f, barHeight, extraClearance), 0.001f)
        assertEquals(0f, bottomBarPlayerSinkOffsetPx(-0.25f, barHeight, extraClearance), 0.001f)
        assertEquals(147f, bottomBarPlayerSinkOffsetPx(0.5f, barHeight, extraClearance), 0.001f)
        assertEquals(294f, bottomBarPlayerSinkOffsetPx(1f, barHeight, extraClearance), 0.001f)
        assertEquals(294f, bottomBarPlayerSinkOffsetPx(1.5f, barHeight, extraClearance), 0.001f)

        // Detach threshold: barHeight + 2dp (e.g. 6px) -> 252px
        assertTrue(shouldPlaceSinkingBottomBar(slidePx = 0, barHeightPx = 246, detachClearancePx = 6, occluded = false))
        assertTrue(shouldPlaceSinkingBottomBar(slidePx = 251, barHeightPx = 246, detachClearancePx = 6, occluded = false))
        assertFalse(shouldPlaceSinkingBottomBar(slidePx = 252, barHeightPx = 246, detachClearancePx = 6, occluded = false))
        assertFalse(shouldPlaceSinkingBottomBar(slidePx = 294, barHeightPx = 246, detachClearancePx = 6, occluded = false))
        assertFalse(shouldPlaceSinkingBottomBar(slidePx = 0, barHeightPx = 246, detachClearancePx = 6, occluded = true))
        assertTrue(shouldPlaceSinkingBottomBar(slidePx = 10, barHeightPx = 0, detachClearancePx = 6, occluded = false))
        assertFalse(shouldPlaceSinkingBottomBar(slidePx = 0, barHeightPx = 0, detachClearancePx = 6, occluded = true))
    }

    @Test
    fun bottomScrimFadesLinearlyWithPlayerProgress() {
        assertEquals(1f, bottomScrimPlayerAlpha(-0.2f), 0.001f)
        assertEquals(1f, bottomScrimPlayerAlpha(0f), 0.001f)
        assertEquals(0.5f, bottomScrimPlayerAlpha(0.5f), 0.001f)
        assertEquals(0f, bottomScrimPlayerAlpha(1f), 0.001f)
        assertEquals(0f, bottomScrimPlayerAlpha(1.3f), 0.001f)
    }
}

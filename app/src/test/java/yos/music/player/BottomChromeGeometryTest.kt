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
}

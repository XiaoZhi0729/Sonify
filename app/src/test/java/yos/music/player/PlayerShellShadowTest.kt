package yos.music.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerShellShadowTest {

    @Test
    fun shadowAlphaFadesSmoothlyAcrossCollapseAndExpand() {
        assertEquals(1f, resolvePlayerShellShadowAlpha(progress = 0f, miniAlpha = 1f, enabled = true), 0.001f)

        var previous = 1f
        var p = 0.05f
        while (p < 0.5f) {
            val alpha = resolvePlayerShellShadowAlpha(progress = p, miniAlpha = 1f, enabled = true)
            assertTrue("shadow vanished prematurely at progress=$p", alpha > 0f)
            assertTrue("shadow alpha did not decrease monotonically at p=$p", alpha <= previous + 0.001f)
            previous = alpha
            p += 0.05f
        }

        assertEquals(0f, resolvePlayerShellShadowAlpha(progress = 0.5f, miniAlpha = 1f, enabled = true), 0.001f)
        assertEquals(0f, resolvePlayerShellShadowAlpha(progress = 1f, miniAlpha = 1f, enabled = true), 0.001f)
        assertEquals(0f, resolvePlayerShellShadowAlpha(progress = 0f, miniAlpha = 1f, enabled = false), 0.001f)
    }

    @Test
    fun shadowAlphaFollowsMiniPlayerWithoutHardCut() {
        assertEquals(0f, resolvePlayerShellShadowAlpha(progress = 0f, miniAlpha = 0f, enabled = true), 0.001f)
        assertEquals(0.4f, resolvePlayerShellShadowAlpha(progress = 0f, miniAlpha = 0.4f, enabled = true), 0.001f)
        assertEquals(0.99f, resolvePlayerShellShadowAlpha(progress = 0f, miniAlpha = 0.99f, enabled = true), 0.001f)
    }

    @Test
    fun galleryFadesOverShortTravelAndSearchStillSlidesOffscreen() {
        fun offset(alpha: Float, search: Float) = miniPlayerExitOffset(alpha, search, 12f, 128f)
        assertEquals(0f, offset(1f, 1f), 0.001f)
        assertEquals(6f, offset(0.5f, 1f), 0.001f)
        assertEquals(12f, offset(0f, 1f), 0.001f)
        assertEquals(70f, offset(0.5f, 0.5f), 0.001f)
        assertEquals(140f, offset(0f, 0f), 0.001f)
        assertEquals(0f, offset(1f, 0.2f), 0.001f)
    }

    @Test
    fun expandingDuringFadeHandsVisibilityBackToPlayer() {
        assertEquals(0f, miniPlayerLayerAlpha(0f, 0f), 0.001f)
        assertEquals(0.3f, miniPlayerLayerAlpha(0.3f, 0f), 0.001f)
        assertEquals(0.5f, miniPlayerLayerAlpha(0f, 0.05f), 0.001f)
        assertEquals(0.65f, miniPlayerLayerAlpha(0.3f, 0.05f), 0.001f)
        assertEquals(1f, miniPlayerLayerAlpha(0f, 0.1f), 0.001f)
        var previous = 0f
        for (frame in 0..100) {
            val t = frame / 100f
            val alpha = miniPlayerLayerAlpha(t, t * 0.1f)
            assertTrue("frame $frame, alpha $alpha", alpha >= previous && alpha - previous < 0.025f)
            previous = alpha
        }
        assertEquals(1f, miniPlayerLayerAlpha(0f, 1f), 0.001f)
    }

    @Test
    fun nineSliceMetricsAreValidAcrossHeightsAndDensities() {
        for (density in listOf(1f, 2f, 3f, 3.5f)) {
            for (heightDp in listOf(43f, 50f, 62f)) {
                val miniHeightPx = heightDp * density
                val blurPx = 24f * density
                val offsetYPx = 4f * density
                val cornerPx = (heightDp / 2f - 0.5f) * density
                val m = computeNineSliceShadowMetrics(
                    miniHeightPx = miniHeightPx,
                    blurPx = blurPx,
                    offsetXPx = 0f,
                    offsetYPx = offsetYPx,
                    cornerExtentPx = cornerPx,
                )
                assertTrue("sx bounds invalid for $heightDp@$density: $m", m.sx0 < m.sx1 && m.sx1 < m.sx2 && m.sx2 < m.sx3)
                assertTrue("sy bounds invalid for $heightDp@$density: $m", m.sy0 < m.sy1 && m.sy1 < m.sy2 && m.sy2 < m.sy3)
                assertTrue("margin too small for blur+offset: $m", m.margin >= blurPx * 2f + offsetYPx - 1f)
            }
        }
    }
}

package yos.music.player.ui.pages.library

import com.kyant.backdrop.shouldReuseFrozenBackdropSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.ui.widgets.dropdown.isTitleBarMenuCoordsReady
import kotlin.math.pow

class DetailHeroTransitionLogicTest {

    @Test
    fun heroIsNotScrolledOutBeforeFirstLazyListMeasureAtTop() {
        assertFalse(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = true,
                heroItemOffset = null,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 0,
            )
        )
        assertTrue(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = true,
                heroItemOffset = null,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 3,
            )
        )
    }

    @Test
    fun heroScrolledOutTracksMeasuredViewportOffsetAndEviction() {
        assertFalse(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = false,
                heroItemOffset = 0,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 0,
            )
        )
        assertFalse(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = false,
                heroItemOffset = -999,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 0,
            )
        )
        assertTrue(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = false,
                heroItemOffset = -1000,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 0,
            )
        )
        assertTrue(
            isDetailHeroScrolledOut(
                visibleItemsEmpty = false,
                heroItemOffset = null,
                heroHeightPx = 1000f,
                firstVisibleItemIndex = 1,
            )
        )
    }

    @Test
    fun titleBackdropRecordsInitialFrameFreezesAndAllowsSingleRefreshOnHeroArrival() {
        // Frame 1: contentVersion=0 < minRequired=1 -> must record
        assertTrue(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = false,
                isTransitioning = true,
                backdropContentVersion = 0,
                minRequiredContentVersion = 1,
            )
        )
        // Frame 2..N: already recorded -> frozen during transition
        assertFalse(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = false,
                isTransitioning = true,
                backdropContentVersion = 1,
                minRequiredContentVersion = 1,
            )
        )
        // Mid-transition cover/bake arrives -> bumps minRequired to 2 -> single refresh frame
        assertTrue(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = false,
                isTransitioning = true,
                backdropContentVersion = 1,
                minRequiredContentVersion = 2,
            )
        )
        // Next frame after refresh -> frozen again
        assertFalse(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = false,
                isTransitioning = true,
                backdropContentVersion = 2,
                minRequiredContentVersion = 2,
            )
        )
        // Settled or dropdown menu expanded -> always enabled
        assertTrue(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = false,
                isTransitioning = false,
                backdropContentVersion = 2,
                minRequiredContentVersion = 2,
            )
        )
        assertTrue(
            shouldEnableDetailTitleBackdrop(
                needsFullBackdrop = true,
                isTransitioning = true,
                backdropContentVersion = 2,
                minRequiredContentVersion = 2,
            )
        )
    }

    @Test
    fun frozenBackdropSampleReusesSameVersionAndWakesOnNewBackdropVersion() {
        assertTrue(
            shouldReuseFrozenBackdropSample(
                frozen = true,
                hasCachedLayer = true,
                cachedBackdropVersion = 31,
                currentBackdropVersion = 31,
            )
        )
        // When titleBackdrop legitimately re-records (31 -> 62), glass must re-sample once
        assertFalse(
            shouldReuseFrozenBackdropSample(
                frozen = true,
                hasCachedLayer = true,
                cachedBackdropVersion = 31,
                currentBackdropVersion = 62,
            )
        )
        // Never reuse if no cached layer exists yet
        assertFalse(
            shouldReuseFrozenBackdropSample(
                frozen = true,
                hasCachedLayer = false,
                cachedBackdropVersion = 31,
                currentBackdropVersion = 31,
            )
        )
        // Static backdrop without version counter still reuses when frozen
        assertTrue(
            shouldReuseFrozenBackdropSample(
                frozen = true,
                hasCachedLayer = true,
                cachedBackdropVersion = 0,
                currentBackdropVersion = 0,
            )
        )
        assertFalse(
            shouldReuseFrozenBackdropSample(
                frozen = false,
                hasCachedLayer = true,
                cachedBackdropVersion = 31,
                currentBackdropVersion = 31,
            )
        )
    }

    @Test
    fun titleBarMenuDoesNotFreezeBeforeRelativeOrPopupCoordsReady() {
        assertFalse(
            isTitleBarMenuCoordsReady(
                useRelativeCoords = true,
                relTopPx = Float.NaN,
                relRightDeltaPx = -48f,
                slotTopPx = 0f,
            )
        )
        assertFalse(
            isTitleBarMenuCoordsReady(
                useRelativeCoords = true,
                relTopPx = 120f,
                relRightDeltaPx = Float.NaN,
                slotTopPx = 0f,
            )
        )
        assertTrue(
            isTitleBarMenuCoordsReady(
                useRelativeCoords = true,
                relTopPx = 120f,
                relRightDeltaPx = -48f,
                slotTopPx = 0f,
            )
        )
        assertFalse(
            isTitleBarMenuCoordsReady(
                useRelativeCoords = false,
                relTopPx = Float.NaN,
                relRightDeltaPx = Float.NaN,
                slotTopPx = 0f,
            )
        )
        assertTrue(
            isTitleBarMenuCoordsReady(
                useRelativeCoords = false,
                relTopPx = Float.NaN,
                relRightDeltaPx = Float.NaN,
                slotTopPx = 120f,
            )
        )
    }

    @Test
    fun reflectionSolidFadeMatchesApplyReflectionFadeComplement() {
        val power = CollectionReflectionFadePower
        for (i in 0..16) {
            val t = i / 16f
            val solidBgAlpha = evaluateReflectionSolidFadeAlpha(t, power)
            val bakedImageAlpha = (1f - t.pow(power)).coerceIn(0f, 1f)
            assertEquals(1f, solidBgAlpha + bakedImageAlpha, 1e-5f)
        }
        assertEquals(0f, evaluateReflectionSolidFadeAlpha(-0.5f, power), 1e-6f)
        assertEquals(1f, evaluateReflectionSolidFadeAlpha(1.5f, power), 1e-6f)
    }
}

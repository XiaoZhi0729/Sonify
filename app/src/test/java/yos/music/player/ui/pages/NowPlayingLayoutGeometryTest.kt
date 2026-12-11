package yos.music.player.ui.pages

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.libraries.NowPlayingLyricLayoutStyle
import yos.music.player.ui.widgets.lyricBottomFadeRangeForVisibleEnd

class NowPlayingLayoutGeometryTest {

    @Test
    fun lyricLayoutStyleParsesKnownValuesAndFallsBackToTopHeader() {
        assertEquals(
            NowPlayingLyricLayoutStyle.TopHeader,
            NowPlayingLyricLayoutStyle.fromStorage("top_header")
        )
        assertEquals(
            NowPlayingLyricLayoutStyle.BottomHeader,
            NowPlayingLyricLayoutStyle.fromStorage("bottom_header")
        )
        assertEquals(
            NowPlayingLyricLayoutStyle.TopHeader,
            NowPlayingLyricLayoutStyle.fromStorage(null)
        )
        assertEquals(
            NowPlayingLyricLayoutStyle.TopHeader,
            NowPlayingLyricLayoutStyle.fromStorage("unknown_value")
        )
    }

    @Test
    fun volumeBarHiddenShiftAndCoverShiftOnlyApplyWhenHiddenOutsideListenTogether() {
        assertEquals(0.dp, volumeBarHiddenShift(showVolumeBar = true, inListenTogetherRoom = false))
        assertEquals(0.dp, volumeBarHiddenShift(showVolumeBar = true, inListenTogetherRoom = true))
        assertEquals(0.dp, volumeBarHiddenShift(showVolumeBar = false, inListenTogetherRoom = true))
        assertEquals(
            VolumeBarHiddenShiftAmount,
            volumeBarHiddenShift(showVolumeBar = false, inListenTogetherRoom = false)
        )
        assertTrue(
            "Hidden shift should stay below compact volume slot height to preserve lower breathing room",
            VolumeBarHiddenShiftAmount < VolumeSliderSlotHeight,
        )
        assertEquals(0.dp, coverVolumeHiddenShift(showVolumeBar = true, inListenTogetherRoom = false))
        assertEquals(0.dp, coverVolumeHiddenShift(showVolumeBar = false, inListenTogetherRoom = true))
        val coverShift = coverVolumeHiddenShift(showVolumeBar = false, inListenTogetherRoom = false)
        assertTrue(
            "Cover should shift down proportionally with controls ($coverShift)",
            coverShift > 0.dp && coverShift < VolumeBarHiddenShiftAmount,
        )
    }

    @Test
    fun topAndBottomPlayingBarVisibilityAreMutuallyExclusiveAcrossAllPagesAndStates() {
        val pages = listOf(
            NowPlayingPage.Album,
            NowPlayingPage.Lyric,
            NowPlayingPage.PlayingList,
            NowPlayingPage.Comment,
        )
        for (bottomLayout in listOf(false, true)) {
            for (page in pages) {
                for (barWarm in listOf(false, true)) {
                    for (showMiniPlayer in listOf(false, true)) {
                        for (coverLayerActive in listOf(false, true)) {
                            val topVisible = resolveTopPlayingBarVisibility(
                                page = page,
                                bottomHeaderLyricLayout = bottomLayout,
                                barWarm = barWarm,
                                showMiniPlayer = showMiniPlayer,
                                coverLayerActive = coverLayerActive,
                            )
                            val bottomVisible = resolveBottomPlayingBarVisibility(
                                page = page,
                                bottomHeaderLyricLayout = bottomLayout,
                                barWarm = barWarm,
                                showMiniPlayer = showMiniPlayer,
                                coverLayerActive = coverLayerActive,
                            )
                            assertFalse(
                                "top and bottom bars must never be visible together " +
                                    "(bottomLayout=$bottomLayout page=$page warm=$barWarm mini=$showMiniPlayer layer=$coverLayerActive)",
                                topVisible && bottomVisible,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun bottomHeaderLayoutActivatesBottomBarAcrossLyricQueueAndCommentPages() {
        for (subPage in listOf(
            NowPlayingPage.Lyric,
            NowPlayingPage.PlayingList,
            NowPlayingPage.Comment,
        )) {
            assertTrue("Expected bottom bar on $subPage", isBottomPlayingBarPage(subPage, bottomHeaderLyricLayout = true))
            assertFalse("Expected no top bar on $subPage", isTopPlayingBarPage(subPage, bottomHeaderLyricLayout = true))

            assertFalse("Expected no bottom bar in classic mode on $subPage", isBottomPlayingBarPage(subPage, bottomHeaderLyricLayout = false))
            assertTrue("Expected top bar in classic mode on $subPage", isTopPlayingBarPage(subPage, bottomHeaderLyricLayout = false))
        }

        assertFalse(isBottomPlayingBarPage(NowPlayingPage.Album, bottomHeaderLyricLayout = true))
        assertFalse(isTopPlayingBarPage(NowPlayingPage.Album, bottomHeaderLyricLayout = true))
    }

    @Test
    fun topAndBottomHeaderVisibleEndExpandWhenVolumeBarIsHiddenAndProduceValidFadeRange() {
        val visibleWithVolume = bottomHeaderLyricVisibleEndFraction(
            screenHeightDp = 880f,
            statusBarTopDp = 40f,
            navBarBottomDp = 24f,
            bandHeightDp = 328f,
            contentShiftDp = 21.5f,
            volumeHiddenShiftDp = 0f,
        )
        val visibleWithoutVolume = bottomHeaderLyricVisibleEndFraction(
            screenHeightDp = 880f,
            statusBarTopDp = 40f,
            navBarBottomDp = 24f,
            bandHeightDp = 328f,
            contentShiftDp = 21.5f,
            volumeHiddenShiftDp = VolumeBarHiddenShiftAmount.value,
        )
        val topHeaderWithVolume = topHeaderLyricVisibleEndFraction(
            screenHeightDp = 880f,
            statusBarTopDp = 40f,
            navBarBottomDp = 24f,
            bandHeightDp = 328f,
            contentShiftDp = 21.5f,
            volumeHiddenShiftDp = 0f,
        )
        val topHeaderWithoutVolume = topHeaderLyricVisibleEndFraction(
            screenHeightDp = 880f,
            statusBarTopDp = 40f,
            navBarBottomDp = 24f,
            bandHeightDp = 328f,
            contentShiftDp = 21.5f,
            volumeHiddenShiftDp = VolumeBarHiddenShiftAmount.value,
        )

        assertTrue(
            "Hiding volume bar should grant more BottomHeader lyric height ($visibleWithoutVolume vs $visibleWithVolume)",
            visibleWithoutVolume > visibleWithVolume + 0.025f,
        )
        assertTrue(
            "Hiding volume bar should grant more TopHeader lyric height ($topHeaderWithoutVolume vs $topHeaderWithVolume)",
            topHeaderWithoutVolume > topHeaderWithVolume + 0.025f,
        )

        for (end in listOf(visibleWithVolume, visibleWithoutVolume, topHeaderWithVolume, topHeaderWithoutVolume, 0.20f, 0.95f)) {
            val (fadeStart, fadeEnd) = lyricBottomFadeRangeForVisibleEnd(end)
            assertTrue("fadeStart=$fadeStart must be < fadeEnd=$fadeEnd", fadeStart < fadeEnd)
            assertTrue("fadeEnd=$fadeEnd must stay within [0.35, 0.85]", fadeEnd in 0.35f..0.85f)
        }
    }
}

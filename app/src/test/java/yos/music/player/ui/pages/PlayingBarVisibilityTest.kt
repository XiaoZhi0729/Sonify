package yos.music.player.ui.pages

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayingBarVisibilityTest {

    @Test
    fun albumPageNeverShowsPlayingBarWhenSheetIsOpenEvenIfBarWarmTrue() {
        assertFalse(
            resolvePlayingBarVisibility(
                page = NowPlayingPage.Album,
                barWarm = true,
                showMiniPlayer = false,
                coverLayerActive = false,
            )
        )
    }

    @Test
    fun albumPageNeverShowsPlayingBarWhileCoverLayerActiveEvenIfBarWarmTrue() {
        assertFalse(
            resolvePlayingBarVisibility(
                page = NowPlayingPage.Album,
                barWarm = true,
                showMiniPlayer = true,
                coverLayerActive = true,
            )
        )
    }

    @Test
    fun albumPageAllowsInvisibleWarmupOnlyWhenFullyCollapsedAndIdle() {
        assertTrue(
            resolvePlayingBarVisibility(
                page = NowPlayingPage.Album,
                barWarm = true,
                showMiniPlayer = true,
                coverLayerActive = false,
            )
        )
        assertFalse(
            resolvePlayingBarVisibility(
                page = NowPlayingPage.Album,
                barWarm = false,
                showMiniPlayer = true,
                coverLayerActive = false,
            )
        )
    }

    @Test
    fun barPagesAlwaysShowPlayingBar() {
        val barPages = listOf(
            NowPlayingPage.Lyric,
            NowPlayingPage.PlayingList,
            NowPlayingPage.Comment,
        )
        for (page in barPages) {
            assertTrue(
                resolvePlayingBarVisibility(
                    page = page,
                    barWarm = false,
                    showMiniPlayer = false,
                    coverLayerActive = false,
                )
            )
            assertTrue(
                resolvePlayingBarVisibility(
                    page = page,
                    barWarm = false,
                    showMiniPlayer = true,
                    coverLayerActive = true,
                )
            )
        }
    }

    @Test
    fun warmupRunsOnlyOnceOnCollapsedIdleAlbumPage() {
        assertTrue(
            canWarmPlayingBar(
                showMiniPlayer = true,
                coverLayerActive = false,
                page = NowPlayingPage.Album,
                alreadyWarmed = false,
            )
        )
        assertFalse(
            canWarmPlayingBar(
                showMiniPlayer = true,
                coverLayerActive = false,
                page = NowPlayingPage.Album,
                alreadyWarmed = true,
            )
        )
        assertFalse(
            canWarmPlayingBar(
                showMiniPlayer = false,
                coverLayerActive = false,
                page = NowPlayingPage.Album,
                alreadyWarmed = false,
            )
        )
        assertFalse(
            canWarmPlayingBar(
                showMiniPlayer = true,
                coverLayerActive = true,
                page = NowPlayingPage.Album,
                alreadyWarmed = false,
            )
        )
        assertFalse(
            canWarmPlayingBar(
                showMiniPlayer = true,
                coverLayerActive = false,
                page = NowPlayingPage.Lyric,
                alreadyWarmed = false,
            )
        )
    }
}

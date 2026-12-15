package yos.music.player.ui.pages

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.neoruaa.glasmio.glass.render.backdrops.conditionalLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import yos.music.player.R
import yos.music.player.data.libraries.MusicLibrary.toYosMediaItem
import yos.music.player.data.libraries.defaultArtistsName
import yos.music.player.data.libraries.defaultTitle
import yos.music.player.ui.pages.library.MusicList
import yos.music.player.ui.theme.YosMusicTheme
import yos.music.player.ui.widgets.basic.LocalTitlePageGlasmioBackdrop

class NowPlayingMetadataTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val hasLongClick = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    @Test
    fun copiesFullTitleAndArtistLineAndTapsTheArtistUnderTheFinger() {
        val copy = compose.activity.getString(R.string.nowplaying_copy_action)
        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)!!
        val artistClicks = mutableListOf<String>()
        compose.setContent {
            YosMusicTheme(darkTheme = true) {
                NowPlayingMetadata(
                    track = track("one"),
                    page = NowPlayingPage.Album,
                    onArtistClick = { artistClicks.add(it) },
                    modifier = Modifier.padding(20.dp).width(190.dp),
                    marqueeEnabled = false,
                )
            }
        }

        val titleNode = compose.onNode(hasText(SongTitle) and hasLongClick)
        val artistNode = compose.onNode(hasText(Artists) and hasLongClick)
        val layoutResults = mutableListOf<TextLayoutResult>()
        artistNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layoutResults) }
        val secondArtist = layoutResults.single().getBoundingBox(Artists.indexOf("Jin")).center
        artistNode.performTouchInput { click(secondArtist) }
        compose.runOnIdle { assertEquals(listOf("Jin"), artistClicks) }
        compose.onNodeWithText(copy).assertDoesNotExist()

        val previousClip = compose.runOnIdle { clipboard.primaryClip }
        try {
            titleNode.performTouchInput { longClick() }
            compose.onNodeWithText(copy).performClick()
            compose.waitUntil(5_000) { clipboard.primaryClip?.getItemAt(0)?.text?.toString() == SongTitle }
            awaitPopupClosed(copy)

            artistNode.performTouchInput { longClick(secondArtist) }
            compose.onNodeWithText(copy).performClick()
            compose.waitUntil(5_000) { clipboard.primaryClip?.getItemAt(0)?.text?.toString() == Artists }
            awaitPopupClosed(copy)
            compose.runOnIdle { assertEquals(listOf("Jin"), artistClicks) }
        } finally {
            compose.runOnIdle {
                if (previousClip == null) clipboard.clearPrimaryClip()
                else clipboard.setPrimaryClip(previousClip)
            }
        }
    }

    @Test
    fun changingTrackOrPageClosesPopoverAndPlaceholderHasNoCopyAction() {
        val currentTrack = mutableStateOf(track("one"))
        val page = mutableStateOf(NowPlayingPage.Album)
        val copy = compose.activity.getString(R.string.nowplaying_copy_action)
        compose.setContent {
            YosMusicTheme(darkTheme = true) {
                NowPlayingMetadata(
                    track = currentTrack.value,
                    page = page.value,
                    onArtistClick = {},
                    modifier = Modifier.padding(20.dp).width(190.dp),
                    marqueeEnabled = false,
                )
            }
        }

        val titleNode = compose.onNode(hasText(SongTitle) and hasLongClick)
        titleNode.performTouchInput { longClick() }
        compose.onNodeWithText(copy).assertExists()
        compose.runOnIdle { currentTrack.value = track("two") }
        awaitPopupClosed(copy)

        titleNode.performTouchInput { longClick() }
        compose.onNodeWithText(copy).assertExists()
        compose.runOnIdle { page.value = NowPlayingPage.Lyric }
        awaitPopupClosed(copy)

        compose.runOnIdle { currentTrack.value = track("empty", title = null, artists = null) }
        compose.onNode(hasText(defaultTitle) and hasLongClick).assertDoesNotExist()
        compose.onNode(hasText(defaultArtistsName) and hasLongClick).assertDoesNotExist()
        compose.onNodeWithText(defaultTitle).performTouchInput { longClick() }
        compose.onNodeWithText(copy).assertDoesNotExist()
    }

    @Test
    fun verticalDragThroughTitleUsesTheParentDragGesture() {
        var distance = 0f
        val copy = compose.activity.getString(R.string.nowplaying_copy_action)
        compose.setContent {
            YosMusicTheme(darkTheme = true) {
                Box(
                    Modifier.fillMaxSize().draggable(
                        state = rememberDraggableState { distance += it },
                        orientation = Orientation.Vertical,
                    ),
                ) {
                    NowPlayingMetadata(
                        track = track("one"),
                        page = NowPlayingPage.Album,
                        onArtistClick = {},
                        modifier = Modifier.padding(20.dp).width(190.dp),
                        marqueeEnabled = false,
                    )
                }
            }
        }

        compose.onNode(hasText(SongTitle) and hasLongClick).performTouchInput {
            swipe(center, center + Offset(0f, 96.dp.toPx()))
        }
        compose.runOnIdle { assertTrue(distance > 0f) }
        compose.onNodeWithText(copy).assertDoesNotExist()
    }

    @Test
    fun marqueeKeepsMovingWhileCopyPopoverIsOpen() {
        val copy = compose.activity.getString(R.string.nowplaying_copy_action)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            YosMusicTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color.Black).padding(20.dp)) {
                    NowPlayingMetadata(
                        track = track("one"),
                        page = NowPlayingPage.Album,
                        onArtistClick = {},
                        modifier = Modifier.width(190.dp),
                        titleModifier = Modifier.testTag("marquee"),
                    )
                }
            }
        }

        compose.mainClock.advanceTimeBy(2_500)
        compose.onNode(hasText(SongTitle) and hasLongClick).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(copy).assertExists()
        val marquee = compose.onNodeWithTag("marquee", useUnmergedTree = true)
        val earlier = marquee.captureToImage().toPixelMap()
        compose.mainClock.advanceTimeBy(350)
        val later = marquee.captureToImage().toPixelMap()
        assertTrue((0 until earlier.height).any { y ->
            (0 until earlier.width).any { x -> earlier[x, y] != later[x, y] }
        })
    }

    @Test
    fun songListNamesCopyOnlyOnLongPressAndPopoverInkFollowsBackdrop() {
        val copy = compose.activity.getString(R.string.nowplaying_copy_action)
        val backdropColor = mutableStateOf(Color.Black)
        val currentTrack = track("one")
        var plays = 0
        var rowLongPresses = 0

        compose.setContent {
            YosMusicTheme(darkTheme = false) {
                val backdrop = rememberLayerBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.matchParentSize()
                            .conditionalLayerBackdrop(backdrop, captureEnabled = true, reuseContent = true)
                            .trackBackdropPosition(backdrop)
                            .background(backdropColor.value),
                    )
                    CompositionLocalProvider(LocalTitlePageGlasmioBackdrop provides backdrop) {
                        Box(Modifier.padding(top = 60.dp)) {
                            MusicList(
                                music = currentTrack,
                                onLongClick = { rowLongPresses++ },
                                enableSwipeRight = false,
                                showFavoriteStar = false,
                                itemClick = { plays++ },
                            )
                        }
                    }
                }
            }
        }

        val title = compose.onNode(hasText(SongTitle) and hasLongClick)
        title.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, plays) }

        title.performTouchInput { longClick() }
        compose.waitUntil(5_000) { textLuminance(copy) > 0.8f && textLuminance(SongTitle, inPopup = true) > 0.8f }
        compose.runOnIdle {
            assertEquals(1, plays)
            assertEquals(0, rowLongPresses)
            backdropColor.value = Color.White
        }
        compose.waitUntil(5_000) { textLuminance(copy) < 0.2f && textLuminance(SongTitle, inPopup = true) < 0.2f }
    }

    private fun awaitPopupClosed(copy: String) {
        compose.waitUntil(5_000) { compose.onAllNodesWithText(copy).fetchSemanticsNodes().isEmpty() }
    }

    private fun textLuminance(text: String, inPopup: Boolean = false): Float {
        val matcher = if (inPopup) hasText(text) and !hasLongClick else hasText(text)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(matcher).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color.luminance()
    }

    private fun track(id: String, title: String? = SongTitle, artists: String? = Artists) =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artists).build())
            .build()
            .toYosMediaItem()

    private companion object {
        const val SongTitle = "A very long song title that extends beyond the visible text in the player"
        const val Artists = "Ari、Jin"
    }
}

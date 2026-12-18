package yos.music.player.code.utils.player.automix

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.junit.Assert.*
import org.junit.Test

class AutoMixMediaItemTest {
    private fun item(id: String) = MediaItem.Builder().setMediaId(id).build()

    @Test
    fun lyricTitlesAndOtherMetadataKeepThePlaybackIdentity() {
        val original = item("song")
        val lyric = original.buildUpon().setMediaMetadata(
            MediaMetadata.Builder().setTitle("A lyric line").setArtist("Artist - Song").build(),
        ).build()
        assertNotEquals(original, lyric)
        assertTrue(original.hasSameAutoMixContent(lyric))
        assertTrue(lyric.hasSameAutoMixContent(original))
        assertFalse(original.hasSameAutoMixContent(null))
    }

    @Test
    fun playbackConfigurationChangesInvalidateTheIdentity() {
        val original = item("song")
        val changes = listOf(
            original.buildUpon().setMediaId("another-song").build(),
            original.buildUpon().setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(1_000L).build(),
            ).build(),
            original.buildUpon().setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(2_000L).build(),
            ).build(),
            original.buildUpon().setRequestMetadata(
                MediaItem.RequestMetadata.Builder().setSearchQuery("another request").build(),
            ).build(),
        )
        for (changed in changes) assertFalse(original.hasSameAutoMixContent(changed))
    }

    @Test
    fun queueComparisonAllowsMetadataAndRejectsChangesBeyondTheMixPair() {
        val original = listOf(item("current"), item("next"), item("later-a"), item("later-b"))
        val lyrics = original.mapIndexed { index, item ->
            item.buildUpon().setMediaMetadata(MediaMetadata.Builder().setTitle("Title $index").build()).build()
        }
        assertTrue(original.hasSameAutoMixQueue(lyrics.size, lyrics::get))
        val changedQueues = listOf(
            original + item("added"),
            original.dropLast(1),
            listOf(original[0], original[1], original[3], original[2]),
            original.dropLast(1) + item("changed-later"),
        )
        for (changed in changedQueues) assertFalse(original.hasSameAutoMixQueue(changed.size, changed::get))
    }
}

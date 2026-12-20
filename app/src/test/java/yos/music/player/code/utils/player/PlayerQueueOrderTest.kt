package yos.music.player.code.utils.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import yos.music.player.data.libraries.YosMediaItem

class PlayerQueueOrderTest {

    private fun fakeSong(id: String, title: String = id): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = id,
        mimeType = "audio/mpeg",
        title = title,
        writer = null,
        compilation = null,
        composer = null,
        artists = "Artist",
        album = "Album",
        albumArtists = null,
        thumb = null,
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = null,
        addDate = null,
        duration = 180_000L,
        modifiedDate = null,
        cdTrackNumber = null,
    )

    @Test
    fun buildQueueDisplayEntries_preservesStableKeysAcrossShuffleAndDuplicates() {
        val items = listOf(fakeSong("a"), fakeSong("b"), fakeSong("a"))
        val shuffled = buildQueueDisplayEntries(items, listOf(2, 0, 1))
        assertEquals(listOf("media:a#1", "media:a#0", "media:b#0"), shuffled.map { it.key })
        assertEquals(listOf(2, 0, 1), shuffled.map { it.rawIndex })
    }

    @Test
    fun buildQueueDisplayEntries_fallsBackToSequentialWhenOrderInvalid() {
        val items = listOf(fakeSong("a"), fakeSong("b"))
        val fallback = buildQueueDisplayEntries(items, listOf(0, 0))
        assertEquals(listOf(0, 1), fallback.map { it.rawIndex })
    }

    @Test
    fun reorderShuffleOrder_movesEntryCleanly() {
        val reordered = reorderShuffleOrder(listOf(3, 0, 2, 1), fromDisplayIndex = 1, toDisplayIndex = 3)
        assertArrayEquals(intArrayOf(3, 2, 1, 0), reordered)
        assertNull(reorderShuffleOrder(listOf(3, 0, 2, 1), fromDisplayIndex = 2, toDisplayIndex = 2))
        assertNull(reorderShuffleOrder(listOf(3, 0), fromDisplayIndex = 0, toDisplayIndex = 5))
    }

    @Test
    fun repairAutoplayStartKey_advancesToNextSurvivingAutoplayTrackWhenRemoved() {
        val prev = listOf("a#0", "b#0", "auto1#0", "auto2#0", "auto3#0")
        val afterRemovingStart = listOf("a#0", "b#0", "auto2#0", "auto3#0")
        assertEquals("auto2#0", repairAutoplayStartKey("auto1#0", prev, afterRemovingStart))

        val afterRemovingAllAuto = listOf("a#0", "b#0")
        assertNull(repairAutoplayStartKey("auto1#0", prev, afterRemovingAllAuto))

        assertEquals("auto1#0", repairAutoplayStartKey("auto1#0", prev, prev))
    }
}

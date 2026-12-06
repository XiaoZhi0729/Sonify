package yos.music.player.ui.pages.settings.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import yos.music.player.data.objects.CachedSongs

class CacheDetailStateTest {

    private val songA = CachedSongs.CachedSong(
        hash = "aaaa1111bbbb2222",
        title = "晴天",
        artist = "周杰伦",
        thumb = null,
        sizeBytes = 12_000_000L,
    )
    private val songB = CachedSongs.CachedSong(
        hash = "bbbb2222cccc3333",
        title = "Blue Bird",
        artist = "Ikimonogakari",
        thumb = null,
        sizeBytes = 4_500_000L,
    )
    private val songC = CachedSongs.CachedSong(
        hash = "cccc3333dddd4444",
        title = null,
        artist = null,
        thumb = null,
        sizeBytes = 25_000_000L,
    )
    private val sample = listOf(songA, songB, songC)

    @Test
    fun sortModes_orderDeterministically() {
        val desc = filterAndSortCachedSongs(sample, "", CacheSortMode.SIZE_DESC, "未知歌曲")
        assertEquals(listOf(songC.hash, songA.hash, songB.hash), desc.map { it.hash })

        val asc = filterAndSortCachedSongs(sample, "", CacheSortMode.SIZE_ASC, "未知歌曲")
        assertEquals(listOf(songB.hash, songA.hash, songC.hash), asc.map { it.hash })

        val byName = filterAndSortCachedSongs(sample, "", CacheSortMode.NAME_ASC, "未知歌曲")
        assertEquals(songB.hash, byName.first().hash)
    }

    @Test
    fun filter_matchesTitleArtistAndHashPrefixCaseInsensitively() {
        val byTitle = filterAndSortCachedSongs(sample, "blue", CacheSortMode.SIZE_DESC, "未知歌曲")
        assertEquals(listOf(songB.hash), byTitle.map { it.hash })

        val byArtist = filterAndSortCachedSongs(sample, "周杰伦", CacheSortMode.SIZE_DESC, "未知歌曲")
        assertEquals(listOf(songA.hash), byArtist.map { it.hash })

        val byHash = filterAndSortCachedSongs(sample, "CCCC33", CacheSortMode.SIZE_DESC, "未知歌曲")
        assertEquals(listOf(songC.hash), byHash.map { it.hash })

        val noMatch = filterAndSortCachedSongs(sample, "不存在的歌曲", CacheSortMode.SIZE_DESC, "未知歌曲")
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun selectionSummary_tracksCountBytesAndVisibleSelectAllAcrossFilter() {
        val empty = computeSelectionSummary(sample, sample, emptySet())
        assertEquals(0, empty.selectedCount)
        assertEquals(0L, empty.selectedBytes)
        assertFalse(empty.allVisibleSelected)

        // 筛选只剩 songB 且已勾选 songB 和 songA：可见列表已全选，总计数与体积包含全部已选项
        val filtered = listOf(songB)
        val summary = computeSelectionSummary(
            allSongs = sample,
            visibleSongs = filtered,
            selectedHashes = setOf(songA.hash, songB.hash),
        )
        assertEquals(2, summary.selectedCount)
        assertEquals(songA.sizeBytes + songB.sizeBytes, summary.selectedBytes)
        assertTrue(summary.allVisibleSelected)

        // 可见列表为全部 3 首时，仅选 2 首不算全选
        val partial = computeSelectionSummary(
            allSongs = sample,
            visibleSongs = sample,
            selectedHashes = setOf(songA.hash, songB.hash),
        )
        assertFalse(partial.allVisibleSelected)
    }
}

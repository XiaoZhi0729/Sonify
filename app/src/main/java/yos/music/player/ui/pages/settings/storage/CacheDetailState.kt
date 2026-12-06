package yos.music.player.ui.pages.settings.storage

import yos.music.player.data.objects.CachedSongs
import java.util.Locale

internal enum class CacheSortMode {
    SIZE_DESC,
    SIZE_ASC,
    NAME_ASC,
}

internal data class CacheSelectionSummary(
    val selectedCount: Int,
    val selectedBytes: Long,
    val allVisibleSelected: Boolean,
)

internal fun filterAndSortCachedSongs(
    songs: List<CachedSongs.CachedSong>,
    query: String,
    sortMode: CacheSortMode,
    unknownFallback: String,
): List<CachedSongs.CachedSong> {
    val trimmed = query.trim()
    val filtered = if (trimmed.isEmpty()) {
        songs
    } else {
        songs.filter { song ->
            song.title?.contains(trimmed, ignoreCase = true) == true ||
                song.artist?.contains(trimmed, ignoreCase = true) == true ||
                song.hash.startsWith(trimmed, ignoreCase = true)
        }
    }

    fun sortTitle(song: CachedSongs.CachedSong): String =
        (song.title?.takeIf { it.isNotBlank() } ?: "$unknownFallback · ${song.hash.take(8)}")
            .lowercase(Locale.getDefault())

    return when (sortMode) {
        CacheSortMode.SIZE_DESC -> filtered.sortedWith(
            compareByDescending<CachedSongs.CachedSong> { it.sizeBytes }
                .thenBy { sortTitle(it) }
                .thenBy { it.hash }
        )

        CacheSortMode.SIZE_ASC -> filtered.sortedWith(
            compareBy<CachedSongs.CachedSong> { it.sizeBytes }
                .thenBy { sortTitle(it) }
                .thenBy { it.hash }
        )

        CacheSortMode.NAME_ASC -> filtered.sortedWith(
            compareBy<CachedSongs.CachedSong> { sortTitle(it) }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.hash }
        )
    }
}

internal fun computeSelectionSummary(
    allSongs: List<CachedSongs.CachedSong>,
    visibleSongs: List<CachedSongs.CachedSong>,
    selectedHashes: Set<String>,
): CacheSelectionSummary {
    if (selectedHashes.isEmpty()) {
        return CacheSelectionSummary(
            selectedCount = 0,
            selectedBytes = 0L,
            allVisibleSelected = false,
        )
    }
    var count = 0
    var bytes = 0L
    allSongs.forEach { song ->
        if (song.hash in selectedHashes) {
            count += 1
            bytes += song.sizeBytes
        }
    }
    val allVisibleSelected = visibleSongs.isNotEmpty() && visibleSongs.all { it.hash in selectedHashes }
    return CacheSelectionSummary(
        selectedCount = count,
        selectedBytes = bytes,
        allVisibleSelected = allVisibleSelected,
    )
}

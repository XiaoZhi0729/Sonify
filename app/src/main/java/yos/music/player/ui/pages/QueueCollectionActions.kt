package yos.music.player.ui.pages

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import yos.music.player.data.libraries.PlayListLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.KugouSyncCoordinator
import yos.music.player.data.repositories.FavoriteRepository
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.PendingPlaylistStore
import yos.music.player.native.KugouApiService
import yos.music.player.ui.widgets.basic.kugouHash

/**
 * 播放队列集合操作（对标 MeiloX QueueCollectionMenu）：
 * - 将当前队列批量加入「喜欢」（兼容在线酷狗与本地收藏）；
 * - 将当前队列存为新歌单（在线且已登录走云端新建 + PendingPlaylistStore 同步；本地/未登录存为本地歌单）。
 */
internal object QueueCollectionActions {

    data class BatchOutcome(
        val savedCount: Int,
        val totalCount: Int,
    )

    suspend fun likeAllQueueTracks(tracks: List<YosMediaItem>): BatchOutcome = withContext(Dispatchers.IO) {
        val unique = tracks.distinctBy { it.mediaId ?: it.uri?.toString() ?: System.identityHashCode(it) }
        var liked = 0
        for (track in unique) {
            if (FavoriteRepository.isFavorite(track)) {
                liked++
                continue
            }
            val res = FavoriteRepository.addFavorite(track)
            if (res.isSuccess) liked++
        }
        BatchOutcome(savedCount = liked, totalCount = unique.size)
    }

    suspend fun saveQueueAsPlaylist(
        name: String,
        tracks: List<YosMediaItem>,
    ): Result<BatchOutcome> = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("歌单名称不能为空"))
        }
        val unique = tracks.distinctBy { it.mediaId ?: it.uri?.toString() ?: System.identityHashCode(it) }
        if (unique.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("当前队列为空"))
        }
        val onlineTracks = unique.filter { !it.kugouHash().isNullOrBlank() }
        if (KugouApiService.isLoggedIn() && onlineTracks.isNotEmpty()) {
            val created = KugouRepository.createMyPlaylist(trimmed)
                .getOrElse { return@withContext Result.failure(it) }
            val pending = PendingPlaylistStore.registerCreated(
                name = created.name.ifBlank { trimmed },
            )
            var added = 0
            for (song in onlineTracks) {
                val hash = song.kugouHash() ?: continue
                val res = PendingPlaylistStore.addSong(
                    localId = pending.localId,
                    title = song.title.orEmpty(),
                    hash = hash,
                    artist = song.artists.orEmpty(),
                    coverUrl = song.thumb?.toString().orEmpty(),
                )
                if (res.isSuccess) added++
            }
            KugouSyncCoordinator.notifyPlaylistsChanged()
            Result.success(BatchOutcome(savedCount = added, totalCount = onlineTracks.size))
        } else {
            val localPlaylist = withContext(Dispatchers.Main) {
                PlayListLibrary.createAndReturn(trimmed)
            } ?: return@withContext Result.failure(IllegalStateException("创建本地歌单失败"))
            var added = 0
            withContext(Dispatchers.Main) {
                for (song in unique) {
                    if (PlayListLibrary.addMusicIfAbsent(localPlaylist.listID, song)) {
                        added++
                    }
                }
            }
            Result.success(BatchOutcome(savedCount = added, totalCount = unique.size))
        }
    }
}

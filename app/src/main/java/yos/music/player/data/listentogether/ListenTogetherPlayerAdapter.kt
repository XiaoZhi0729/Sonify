package yos.music.player.data.listentogether

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import yos.music.player.code.MediaController
import yos.music.player.code.utils.player.FadeExo.fadePause
import yos.music.player.code.utils.player.FadeExo.fadePlay
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.CacheSongIndex
import yos.music.player.data.objects.MediaViewModelObject
import yos.music.player.data.objects.PlaybackBlockState

/**
 * 一起听会话与 Sonify [MediaController] 之间的双向桥接适配器。
 *
 * 职责：
 * 1. 把房间同步指令（换歌/暂停/恢复/纠偏 seek）落到 Media3，并用 [suppressRoomNotifyUntilMs]
 *    抑制内部下发引起的异步回声回调；
 * 2. 提供真实的平台播放状态、位置、就绪态与入房前现场快照/恢复；
 * 3. 在晚到的元数据富化完成后，安全回写当前播放曲目的标题/歌手/封面/时长。
 */
object ListenTogetherPlayerAdapter : ListenTogetherPlayerPort {

    private const val SUPPRESS_GRACE_MS = 650L

    @Volatile
    private var suppressDepth: Int = 0

    @Volatile
    private var suppressUntilElapsedMs: Long = 0L

    /** 房间同步内部操作期间返回 true，避免播放器异步回调产生自激上报或误判听众脱离。 */
    fun isRoomNotifySuppressed(): Boolean =
        suppressDepth > 0 || SystemClock.elapsedRealtime() < suppressUntilElapsedMs

    /** 在房间同步保护窗口内执行播放器操作（如听众恢复播放前的无感对齐 seek），避免误触发脱离态。 */
    fun <T> runWithSuppressedRoomNotify(block: () -> T): T = withSuppressedRoomNotify(block)

    private inline fun <T> withSuppressedRoomNotify(block: () -> T): T {
        suppressDepth += 1
        suppressUntilElapsedMs = SystemClock.elapsedRealtime() + SUPPRESS_GRACE_MS
        return try {
            block()
        } finally {
            suppressUntilElapsedMs = SystemClock.elapsedRealtime() + SUPPRESS_GRACE_MS
            suppressDepth = (suppressDepth - 1).coerceAtLeast(0)
        }
    }

    override fun currentMediaItem(): YosMediaItem? = MediaController.musicPlaying.value

    override fun currentQueue(): List<YosMediaItem> =
        MediaController.playingMusicList.value.orEmpty()

    override fun platformIsPlaying(): Boolean {
        val c = MediaController.mediaControl
        return if (c != null) {
            runCatching { c.isPlaying }.getOrDefault(MediaViewModelObject.isPlaying.value)
        } else {
            MediaViewModelObject.isPlaying.value
        }
    }

    override fun platformPositionMs(): Long {
        val c = MediaController.mediaControl ?: return 0L
        return runCatching { c.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
    }

    override fun isPlaybackReady(): Boolean {
        val c = MediaController.mediaControl ?: return false
        return runCatching { c.playbackState == Player.STATE_READY }.getOrDefault(false)
    }

    override fun hasPlaybackError(): Boolean {
        if (PlaybackBlockState.block != null) return true
        val c = MediaController.mediaControl ?: return false
        return runCatching { c.playerError != null }.getOrDefault(false)
    }

    override fun playModeForRoom(): Int {
        if (MediaViewModelObject.shuffleModeEnabled.value) return 3
        return when (MediaViewModelObject.repeatMode.intValue) {
            Player.REPEAT_MODE_ONE -> 2
            else -> 1
        }
    }

    override fun capturePlaybackSnapshot(): PreRoomPlaybackSnapshot? {
        val current = currentMediaItem() ?: return null
        val queue = currentQueue()
        if (queue.isEmpty()) return null
        return PreRoomPlaybackSnapshot(
            currentSong = current,
            queue = queue.toList(),
            positionMs = platformPositionMs(),
            playing = platformIsPlaying(),
            shuffleModeEnabled = MediaViewModelObject.shuffleModeEnabled.value,
            repeatMode = MediaViewModelObject.repeatMode.intValue,
        )
    }

    override suspend fun restorePlaybackSnapshot(snapshot: PreRoomPlaybackSnapshot) {
        withSuppressedRoomNotify {
            MediaController.prepare(
                music = snapshot.currentSong,
                thisMusicList = snapshot.queue,
                position = snapshot.positionMs,
                shuffleModeEnabled = snapshot.shuffleModeEnabled,
                repeatMode = snapshot.repeatMode,
                play = snapshot.playing,
                bypassRoomGuard = true,
            )
        }
    }

    override suspend fun playRoomMediaItem(item: YosMediaItem) {
        withSuppressedRoomNotify {
            MediaController.prepare(
                music = item,
                thisMusicList = listOf(item),
                position = 0L,
                shuffleModeEnabled = false,
                repeatMode = Player.REPEAT_MODE_OFF,
                play = true,
                fmQueue = false,
                bypassRoomGuard = true,
            )
        }
    }

    override suspend fun pauseFromRoom() {
        withContext(Dispatchers.Main) {
            withSuppressedRoomNotify {
                MediaController.mediaControl?.fadePause()
            }
        }
    }

    override suspend fun resumeFromRoom() {
        withContext(Dispatchers.Main) {
            withSuppressedRoomNotify {
                val c = MediaController.mediaControl ?: return@withSuppressedRoomNotify
                if (c.playbackState == Player.STATE_IDLE || c.playbackState == Player.STATE_ENDED) {
                    c.prepare()
                }
                c.fadePlay()
            }
        }
    }

    override suspend fun seekFromRoom(positionMs: Long) {
        withContext(Dispatchers.Main) {
            withSuppressedRoomNotify {
                MediaController.mediaControl?.seekTo(positionMs.coerceAtLeast(0L))
            }
        }
    }

    override fun patchCurrentSongMetadata(song: RoomSong) {
        patchRecentSongMetadata(song)
        val cur = MediaController.musicPlaying.value ?: return
        val curRoom = cur.toRoomSong()
        if (curRoom.hash.isEmpty() || !song.sameAs(curRoom)) return

        val normalizedCover = normalizeListenCoverUrl(song.coverUrl)
        val titleEmpty = cur.title.isNullOrBlank() || cur.title == UNKNOWN_ROOM_SONG_TITLE
        val artistEmpty = cur.artists.isNullOrBlank() || cur.artists == UNKNOWN_ROOM_ARTIST_NAME
        val thumbEmpty = cur.thumb == null || cur.thumb.toString().isBlank()
        val durationEmpty = cur.duration <= 0L
        val artistIdEmpty = cur.artistId == null || cur.artistId <= 0L
        val albumIdEmpty = cur.albumId == null || cur.albumId <= 0L

        val nextTitle = if (titleEmpty && song.name.isNotBlank()) song.displayName else cur.title
        val nextArtist = if (artistEmpty && song.singer.isNotBlank()) song.singer else cur.artists
        val nextThumb = if (thumbEmpty && normalizedCover.isNotBlank()) Uri.parse(normalizedCover) else cur.thumb
        val nextDuration = if (durationEmpty && song.durationSeconds > 0) song.durationSeconds * 1000L else cur.duration
        val nextArtistId = if (artistIdEmpty) song.artistId.toLongOrNull() ?: cur.artistId else cur.artistId
        val nextAlbumId = if (albumIdEmpty) song.albumId.toLongOrNull() ?: cur.albumId else cur.albumId

        val patched = cur.copy(
            title = nextTitle,
            artists = nextArtist,
            author = nextArtist,
            thumb = nextThumb,
            duration = nextDuration,
            artistId = nextArtistId,
            albumId = nextAlbumId,
        )
        if (patched == cur) return

        MediaController.musicPlaying.value = patched
        MediaController.appContext?.let {
            yos.music.player.widget.SonifyWidgetUpdater.requestSync(it)
        }
        if (patched.thumb != null &&
            (MediaViewModelObject.bitmap.value == null || MediaViewModelObject.bitmap.value.toString().isBlank())
        ) {
            MediaViewModelObject.bitmap.value = patched.thumb
        }
        MusicLibrary.patchRecentlyPlayedMetadata(patched)
        CacheSongIndex.record(patched)
        val list = MediaController.playingMusicList.value
        if (list != null) {
            val idx = list.indexOfFirst { it.mediaId != null && it.mediaId == cur.mediaId }
            if (idx >= 0) {
                val updated = list.toMutableList()
                updated[idx] = patched
                MediaController.playingMusicList.value = updated
            }
        }
    }

    override fun patchRecentSongMetadata(song: RoomSong) {
        if (song.hash.isBlank()) return
        val normalizedCover = normalizeListenCoverUrl(song.coverUrl)
        if (normalizedCover.isBlank() && song.name.isBlank()) return
        val candidate = song.copy(coverUrl = normalizedCover).toPlayableYosMediaItem()
        MusicLibrary.patchRecentlyPlayedMetadata(candidate)
        if (normalizedCover.isNotBlank()) {
            CacheSongIndex.record(candidate)
        }
    }
}

package yos.music.player.ui.widgets.lyricshare

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.libraries.artistsName

internal val LocalLyricsShareHost = staticCompositionLocalOf<LyricsShareHostState?> { null }

/** 长按瞬间播放器歌词列表里的真实排版快照，用于让弹出浮窗与原歌词 100% 保持同版式。 */
@Immutable
internal data class LyricsShareSourceStyle(
    val mainStyle: TextStyle,
    val translationStyle: TextStyle,
    val phoneticStyle: TextStyle,
    val textColor: Color,
    val showTranslation: Boolean,
    val showPhonetic: Boolean,
    val isRightAligned: Boolean,
    val sourceContentWidthPx: Float,
)

@Immutable
internal data class LyricsShareRequest(
    val songId: String,
    val lyrics: SyncedLyrics,
    val initialLine: ISyncedLine,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    /** 长按歌词行在窗口中的起始矩形，驱动 Apple Music 风格的飞入弹窗动效；菜单入口打开时为 null。 */
    val sourceBoundsInWindow: Rect? = null,
    /** 长按歌词行在播放器里的真实排版样式，飞入过程中通过交叉淡入淡出过渡到弹窗卡片版式。 */
    val sourceStyle: LyricsShareSourceStyle? = null,
)

@Stable
internal class LyricsShareHostState {
    var activeRequest by mutableStateOf<LyricsShareRequest?>(null)
        private set

    fun openFromLine(
        lyrics: SyncedLyrics,
        line: ISyncedLine,
        song: YosMediaItem?,
        artworkUri: Uri?,
        sourceBoundsInWindow: Rect? = null,
        sourceStyle: LyricsShareSourceStyle? = null,
    ) {
        if (line.shareText().isBlank()) return
        activeRequest = LyricsShareRequest(
            songId = song?.mediaId.orEmpty(),
            lyrics = lyrics,
            initialLine = line,
            title = song?.title.orEmpty(),
            artist = song?.artistsName.orEmpty(),
            artworkUri = artworkUri,
            sourceBoundsInWindow = sourceBoundsInWindow,
            sourceStyle = sourceStyle,
        )
    }

    fun openAtPosition(
        lyrics: SyncedLyrics,
        positionMs: Int,
        song: YosMediaItem?,
        artworkUri: Uri?,
    ): Boolean {
        val target = lyricsShareLineAtPosition(lyrics, positionMs) ?: return false
        openFromLine(
            lyrics = lyrics,
            line = target,
            song = song,
            artworkUri = artworkUri,
            sourceBoundsInWindow = null,
            sourceStyle = null,
        )
        return true
    }

    fun dismiss() {
        activeRequest = null
    }
}

@Composable
internal fun rememberLyricsShareHostState(): LyricsShareHostState = remember { LyricsShareHostState() }

@Composable
internal fun LyricsShareHost(
    state: LyricsShareHostState,
    currentSongId: String?,
) {
    // 切歌时若当前分享面板已对应旧曲目，自动收起，防止导出错位曲目信息。
    LaunchedEffect(currentSongId) {
        val active = state.activeRequest ?: return@LaunchedEffect
        if (!currentSongId.isNullOrEmpty() && active.songId.isNotEmpty() && active.songId != currentSongId) {
            state.dismiss()
        }
    }

    state.activeRequest?.let { request ->
        LyricsShareDialog(
            request = request,
            onDismiss = state::dismiss,
        )
    }
}

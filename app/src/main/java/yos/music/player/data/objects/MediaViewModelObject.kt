package yos.music.player.data.objects

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import yos.music.player.code.utils.lrc.LyricEntry

enum class TransitionDisplayMode {
    SMOOTH,
    SMART,
    AUTOMIX,
}

@Stable
object MediaViewModelObject {
    val lrcEntries: MutableState<List<LyricEntry>> = mutableStateOf(listOf())
    /** 富格式歌词模型（如 TTML 原生解析结果，保留和声/逐字音译/精确起止）；非富格式时为 null。 */
    val syncedLyrics: MutableState<SyncedLyrics?> = mutableStateOf(null)
    val lyricMediaId: MutableState<String?> = mutableStateOf(null)
    val lyricLoading: MutableState<Boolean> = mutableStateOf(false)
    val otherSideForLines = mutableStateListOf<Boolean>()

    // var mainLyricLines = mutableStateListOf<AnnotatedString>()

    val bitmap: MutableState<Uri?> = mutableStateOf(null)

    val isPlaying: MutableState<Boolean> = mutableStateOf(false)

    /** Media3 真实播放状态（IDLE/BUFFERING/READY/ENDED）；用于区分「已出声推进」与「缓冲卡住」。 */
    val playbackState = mutableIntStateOf(androidx.media3.common.Player.STATE_IDLE)

    // Media3 播放模式的唯一 Compose 状态源；由 Player.Listener 从真实播放器回流更新。
    val shuffleModeEnabled: MutableState<Boolean> = mutableStateOf(false)
    val repeatMode = mutableIntStateOf(androidx.media3.common.Player.REPEAT_MODE_OFF)

    val bitrate = mutableIntStateOf(0)
    val samplingRate = mutableIntStateOf(0)
    val isDolby = mutableStateOf(false)
    val activeTransitionMode: MutableState<TransitionDisplayMode?> = mutableStateOf(null)

    // val songSort = mutableStateOf(SettingData.getString("yos_player_song_sort", "MUSIC_TITLE"))
    // val enableDescending = mutableStateOf(SettingData.get("yos_player_enable_descending", false))
}
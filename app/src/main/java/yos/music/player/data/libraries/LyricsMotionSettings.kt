package yos.music.player.data.libraries

import com.funny.data_saver.core.DataSaverInterface
import com.funny.data_saver.core.mutableDataSaverStateOf
import com.mocharealm.accompanist.lyrics.ui.motion.LyricsMotionStyle

/** Stable on-disk values stay independent of enum names and ordering. */
internal class LyricsMotionSettings(saver: DataSaverInterface) {
    private val storedStyle = mutableDataSaverStateOf(
        dataSaverInterface = saver,
        key = "settings_lyrics_motion_style",
        initialValue = "lyrics_x",
        async = false,
    )

    var style: LyricsMotionStyle
        get() = when (storedStyle.value) {
            "kasumi" -> LyricsMotionStyle.KASUMI
            "lyrics_x" -> LyricsMotionStyle.LYRICS_X
            else -> LyricsMotionStyle.LYRICS_X
        }
        set(value) {
            storedStyle.value = when (value) {
                LyricsMotionStyle.KASUMI -> "kasumi"
                LyricsMotionStyle.LYRICS_X -> "lyrics_x"
            }
        }

    fun reset() {
        style = LyricsMotionStyle.LYRICS_X
    }
}

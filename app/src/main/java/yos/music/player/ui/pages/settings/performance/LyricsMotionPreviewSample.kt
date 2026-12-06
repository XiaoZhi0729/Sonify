package yos.music.player.ui.pages.settings.performance

import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable

/** Original fixed 24s sample, built once. The silent 8.5–14 s gap exercises interlude expansion. */
internal val lyricsMotionPreviewSyncedLyrics: SyncedLyrics = SyncedLyrics(
    lines = listOf(
        previewLine(
            0, 2_000, "Sing the morning light to you", "bǎ chén guāng chàng gěi nǐ",
            "把" to 250, "晨光" to 700, "唱" to 1_050, "给" to 1_350, "你" to 2_000,
        ),
        previewLine(
            2_000, 4_000, "Hear the breeze around the corner", null,
            "听" to 2_300, "风" to 2_750, "穿过" to 3_350, "街角" to 4_000,
        ),
        previewLine(
            4_000, 6_500, "Along the rainlit street\nSing our wishes to the clouds", null,
            "沿着" to 4_200, "雨后" to 4_400, "路面\n" to 4_850,
            "把" to 5_050, "心愿" to 5_550, "唱给" to 6_000, "云朵" to 6_500,
        ),
        previewLine(
            6_500, 8_500, "Let every heartbeat echo", null,
            "让" to 6_700, "心跳" to 6_950, "慢慢" to 7_300, "回响" to 8_500,
        ),
        previewLine(
            14_000, 16_000, "Starlight rests upon our fingers", null,
            "星光" to 14_450, "在" to 14_650, "指尖" to 15_200, "停留" to 16_000,
        ),
        previewLine(
            16_000, 18_300, "A step, a beat, we carry on", "yí bù yì pāi bù tíng",
            "一步" to 16_550, "一拍" to 17_100, "不停" to 18_300,
        ),
        previewLine(
            18_300, 20_500, "Gently light the day ahead", null,
            "把" to 18_550, "明天" to 19_150, "轻轻" to 19_650, "点亮" to 20_500,
        ),
        previewLine(
            20_500, 23_000, "Together, we move forward", null,
            "和" to 20_750, "你" to 21_000, "一起" to 21_600, "向前" to 23_000,
        ),
    ),
)

private fun previewLine(
    start: Int,
    end: Int,
    translation: String,
    phonetic: String?,
    vararg words: Pair<String, Int>,
): KaraokeLine.MainKaraokeLine {
    var cursor = start
    val syllables = words.map { (word, wordEnd) ->
        KaraokeSyllable(word, cursor, wordEnd).also { cursor = wordEnd }
    }
    return KaraokeLine.MainKaraokeLine(
        syllables = syllables,
        translation = translation,
        alignment = KaraokeAlignment.Start,
        start = start,
        end = end,
        phonetic = phonetic,
        languageTag = "zh-Hans",
    )
}

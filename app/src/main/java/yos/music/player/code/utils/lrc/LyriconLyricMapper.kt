package yos.music.player.code.utils.lrc

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import kotlin.math.roundToLong

/** Converts Sonify's shared lyric model to Lyricon's structured timeline. */
object LyriconLyricMapper {

    fun map(entries: List<LyricEntry>, songDurationMs: Long = 0L): List<RichLyricLine> =
        entries.mapIndexedNotNull { index, entry ->
            val text = entry.mainLyric.joinToString("") { it.second }.trim()
            if (text.isEmpty()) return@mapIndexedNotNull null

            val begin = entry.startTime.toMillis()
            val ownEnd = entry.mainLyric.lastOrNull()?.first?.toMillis() ?: begin
            val nextBegin = entries.asSequence().drop(index + 1)
                .map { it.startTime.toMillis() }
                .firstOrNull { it > begin }
            val end = when {
                ownEnd > begin -> ownEnd
                nextBegin != null -> nextBegin
                songDurationMs > begin -> songDurationMs
                else -> begin + FALLBACK_LINE_DURATION_MS
            }

            RichLyricLine(
                begin = begin,
                end = end,
                text = text,
                translation = entry.translation?.trim()?.takeIf { it.isNotEmpty() },
                roma = entry.romanization?.trim()?.takeIf { it.isNotEmpty() },
                words = entry.toWords()
            )
        }

    /**
     * mainLyric stores (word end time, text), preceded by a line-start anchor and followed by an
     * optional empty end anchor. Plain line lyrics have only two elements and must not become a
     * single synthetic word.
     */
    private fun LyricEntry.toWords(): List<LyricWord> {
        if (mainLyric.size < 3) return emptyList()
        return mainLyric.indices.drop(1).mapNotNull { index ->
            val text = mainLyric[index].second
            if (text.isEmpty()) return@mapNotNull null
            val begin = mainLyric[index - 1].first.toMillis()
            val end = mainLyric[index].first.toMillis()
            if (end <= begin) return@mapNotNull null
            LyricWord(text = text, begin = begin, end = end)
        }
    }

    private fun Float.toMillis(): Long = roundToLong().coerceAtLeast(0L)

    private const val FALLBACK_LINE_DURATION_MS = 5_000L
}

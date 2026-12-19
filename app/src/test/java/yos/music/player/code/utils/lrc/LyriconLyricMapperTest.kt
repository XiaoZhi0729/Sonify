package yos.music.player.code.utils.lrc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyriconLyricMapperTest {

    @Test
    fun `plain lines use next line as end and preserve translation`() {
        val lines = LyriconLyricMapper.map(
            listOf(
                LyricEntry(
                    mainLyric = listOf(1_000f to "", 1_000f to "first"),
                    translation = "第一行",
                    romanization = "di yi hang",
                ),
                LyricEntry(mainLyric = listOf(2_500f to "", 2_500f to "second")),
            )
        )

        assertEquals(2, lines.size)
        assertEquals(1_000L, lines[0].begin)
        assertEquals(2_500L, lines[0].end)
        assertEquals("第一行", lines[0].translation)
        assertEquals("di yi hang", lines[0].roma)
        assertTrue(lines[0].words.orEmpty().isEmpty())
        assertEquals(7_500L, lines[1].end)
    }

    @Test
    fun `word timings convert end anchors to begin and end pairs`() {
        val line = LyriconLyricMapper.map(
            listOf(
                LyricEntry(
                    mainLyric = listOf(
                        4_000f to "",
                        4_700f to "编",
                        4_900f to "曲",
                        5_200f to "",
                    )
                )
            )
        ).single()

        assertEquals(5_200L, line.end)
        assertEquals(2, line.words.orEmpty().size)
        assertEquals("编", line.words.orEmpty()[0].text)
        assertEquals(4_000L, line.words.orEmpty()[0].begin)
        assertEquals(4_700L, line.words.orEmpty()[0].end)
        assertEquals("曲", line.words.orEmpty()[1].text)
        assertEquals(4_700L, line.words.orEmpty()[1].begin)
        assertEquals(4_900L, line.words.orEmpty()[1].end)
    }

    @Test
    fun `blank lines and invalid words are omitted and explicit line end is preserved`() {
        val lines = LyriconLyricMapper.map(
            entries = listOf(
                LyricEntry(mainLyric = listOf(0f to "", 0f to "   ")),
                LyricEntry(
                    mainLyric = listOf(
                        1_000f to "",
                        1_000f to "bad",
                        2_000f to "ok",
                        3_000f to "",
                    )
                ),
            ),
            songDurationMs = 8_000L,
        )

        assertEquals(1, lines.size)
        assertEquals(3_000L, lines[0].end)
        assertEquals(1, lines[0].words.orEmpty().size)
        assertEquals("ok", lines[0].words.orEmpty().single().text)
    }
}

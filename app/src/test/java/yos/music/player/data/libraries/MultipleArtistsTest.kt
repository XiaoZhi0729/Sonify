package yos.music.player.data.libraries

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class MultipleArtistsTest {
    @Test
    fun `empty names and whitespace keep their existing result`() {
        listOf("", " ", "\t\n", " Solo Artist ", "\u00a0歌手\u3000").forEach { text ->
            assertEquals(listOf(text.trim()), text.toMultipleArtists())
        }
    }

    @Test
    fun `all separators keep empty entries and trim each artist`() {
        for (delimiter in listOf("、", "/", "&", ";", "；", ",")) {
            assertEquals(
                listOf("", "歌手甲", "", "Artist B", ""),
                "$delimiter 歌手甲 $delimiter$delimiter Artist B $delimiter".toMultipleArtists(),
            )
        }
    }

    @Test
    fun `most frequent separator wins and ties keep the original priority`() {
        assertEquals(listOf("A/B", "C", "D"), "A/B、C、D".toMultipleArtists())
        assertEquals(listOf("A、B", "C", "D"), "A、B/C/D".toMultipleArtists())
        val delimiters = listOf("、", "/", "&", ";", "；", ",")
        for (first in delimiters.indices) {
            for (second in first + 1 until delimiters.size) {
                val text = "A${delimiters[second]}B${delimiters[first]}C"
                assertEquals(listOf("A${delimiters[second]}B", "C"), text.toMultipleArtists())
            }
        }
    }

    @Test
    fun `random mixed artist names match the previous implementation`() {
        val random = Random(0x534f4e49)
        val alphabet = "甲乙Ab09、/&;；, \t\n\u00a0\u3000\uD83C\uDFB5"
        repeat(10_000) {
            val text = buildString {
                repeat(random.nextInt(0, 160)) {
                    append(alphabet[random.nextInt(alphabet.length)])
                }
            }
            assertEquals("input=$text", previousSplit(text), text.toMultipleArtists())
        }
    }

    // Differential oracle: retain the exact original delimiter selection and split behavior.
    private fun previousSplit(text: String): List<String> {
        val delimiters = listOf("、", "/", "&", ";", "；", ",")
        var mostFrequentDelimiter: String? = null
        var maxCount = 0
        for (delimiter in delimiters) {
            val count = text.split(delimiter).size - 1
            if (count > maxCount) {
                maxCount = count
                mostFrequentDelimiter = delimiter
            }
        }
        return mostFrequentDelimiter?.let { delimiter ->
            text.split(delimiter).map { it.trim() }
        } ?: listOf(text.trim())
    }
}

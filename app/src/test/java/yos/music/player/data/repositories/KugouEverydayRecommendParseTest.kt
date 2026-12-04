package yos.music.player.data.repositories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouEverydayRecommendParseTest {

    @Test
    fun `parses valid everyday recommend song_list`() {
        val result = parseEverydayRecommendResult(
            root = mapOf(
                "status" to 1,
                "error_code" to 0,
                "data" to mapOf(
                    "song_list" to listOf(
                        mapOf(
                            "hash" to "abcdef1234567890",
                            "songname" to "晴天",
                            "author_name" to "周杰伦",
                            "album_name" to "叶惠美",
                            "timelength" to 269000L,
                            "sizable_cover" to "http://imge.kugou.com/stdmusic/{size}/cover.jpg"
                        )
                    )
                )
            )
        )

        assertTrue(result.isSuccess)
        val songs = result.getOrThrow()
        assertEquals(1, songs.size)
        assertEquals("abcdef1234567890", songs[0].hash)
        assertEquals("晴天", songs[0].name)
        assertEquals("周杰伦", songs[0].author)
        assertEquals("https://imge.kugou.com/stdmusic/400/cover.jpg", songs[0].artworkUrl)
    }

    @Test
    fun `returns failure instead of empty when status is 0 or error_code is non-zero`() {
        val statusZero = parseEverydayRecommendResult(
            root = mapOf(
                "status" to 0,
                "error_code" to 20028,
                "error_msg" to "本次请求需要验证"
            )
        )
        assertTrue(statusZero.isFailure)
        assertTrue(statusZero.exceptionOrNull()?.message?.contains("20028") == true)

        val nonZeroError = parseEverydayRecommendResult(
            root = mapOf(
                "status" to 1,
                "error_code" to 20018,
                "data" to emptyMap<String, Any?>()
            )
        )
        assertTrue(nonZeroError.isFailure)
        assertTrue(nonZeroError.exceptionOrNull()?.message?.contains("20018") == true)
    }

    @Test
    fun `returns empty list only when status is 1 and song_list is legitimately empty`() {
        val result = parseEverydayRecommendResult(
            root = mapOf(
                "status" to 1,
                "error_code" to 0,
                "data" to mapOf("song_list" to emptyList<Any>())
            )
        )

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }
}

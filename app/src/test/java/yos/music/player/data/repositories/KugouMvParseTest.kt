package yos.music.player.data.repositories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouMvParseTest {

    @Test
    fun parseMvSearchMaps_extractsFieldsCleansHighlightsAndBuildsHdCover() {
        val raw = listOf(
            mapOf(
                "MvID" to 11039165,
                "MvHash" to "6dc1d2b93f02ccb4b911658dc18ab011",
                "MvName" to "<em>爱</em>怎么了",
                "FileName" to "JJhn - 爱怎么了 - 歌词版",
                "SingerName" to "<em>JJ</em>hn",
                "Remark" to "歌词版",
                "Duration" to 241,
                "Pic" to "20231209042547320527.jpg",
                "MixSongID" to "501438103",
                "PublishDate" to "2023-02-25 00:00:00"
            ),
            // 重复 hash 应去重
            mapOf(
                "MvID" to 11039165,
                "MvHash" to "6DC1D2B93F02CCB4B911658DC18AB011",
                "MvName" to "重复项",
                "SingerName" to "JJhn",
                "Duration" to 241
            ),
            // 仅 FileName 且带 "歌手 - " 前缀，应自动剥离前缀
            mapOf(
                "MvID" to 2761,
                "MvHash" to "8EB3790B71337A1639D1219CDC0C6B1A",
                "MvName" to "",
                "FileName" to "周杰伦 - 发如雪",
                "SingerName" to "周杰伦",
                "Duration" to 299,
                "Pic" to ""
            )
        )

        val parsed = parseMvSearchMaps(raw)
        assertEquals(2, parsed.size)

        val first = parsed[0]
        assertEquals(11039165L, first.mvId)
        assertEquals("6DC1D2B93F02CCB4B911658DC18AB011", first.mvHash)
        assertEquals("爱怎么了 (歌词版)", first.title)
        assertEquals("JJhn", first.artist)
        assertEquals(241, first.durationSec)
        assertEquals(
            "http://imge.kugou.com/mvhdpic/400/20231209/20231209042547320527.jpg",
            first.coverUrl
        )
        assertEquals("501438103", first.mixSongId)

        val second = parsed[1]
        assertEquals("发如雪", second.title)
        assertEquals(
            "http://imge.kugou.com/mvpic/8e/b3/8eb3790b71337a1639d1219cdc0c6b1a.jpg",
            second.coverUrl
        )
    }

    @Test
    fun parseMobileCdnMvMaps_normalizesTemplateCoverUrl() {
        val raw = listOf(
            mapOf(
                "hash" to "43134e65d1d99f41597e57b121e65fbf",
                "filename" to "美人鱼",
                "singername" to "林俊杰",
                "duration" to 246,
                "imgurl" to "http://imge.kugou.com/mvhdpic/{size}/20201111/20201111223952355746.jpg"
            )
        )

        val parsed = parseMobileCdnMvMaps(raw)
        assertEquals(1, parsed.size)
        assertEquals("43134E65D1D99F41597E57B121E65FBF", parsed[0].mvHash)
        assertEquals("美人鱼", parsed[0].title)
        assertEquals("林俊杰", parsed[0].artist)
        assertEquals(246, parsed[0].durationSec)
        assertEquals(
            "http://imge.kugou.com/mvhdpic/400/20201111/20201111223952355746.jpg",
            parsed[0].coverUrl
        )
    }

    @Test
    fun parseVideoDetailMap_extractsSortedQualityLadderAndFallbackAttemptOrder() {
        val detailMap = mapOf(
            "video_id" to 2761,
            "video_name" to "发如雪",
            "author_name" to "周杰伦",
            "hdpic" to "http://imge.kugou.com/mvhdpic/{size}/20201111/20201111235021166465.jpg",
            "audio_timelength" to "299000",
            "fhd_hash" to "D4A57AAE67A8868EC8B98EDE6D790878",
            "fhd_filesize" to "148530841",
            "hd_hash" to "16C7A88DE612BD1137CB1A24D6A21D9B",
            "hd_filesize" to "80567372",
            "hd_height" to "720",
            "qhd_hash" to "8EB3790B71337A1639D1219CDC0C6B1A",
            "qhd_filesize" to "42750234",
            "ld_hash" to "6195FF8A2B556677726C8B13F9DBDB78"
        )

        val detail = parseVideoDetailMap(detailMap)
        assertNotNull(detail)
        detail!!
        assertEquals(4, detail.qualities.size)
        assertEquals(
            listOf(
                MvQualityTier.FHD_1080P,
                MvQualityTier.HD_720P,
                MvQualityTier.QHD_540P,
                MvQualityTier.LD_270P
            ),
            detail.qualities.map { it.tier }
        )
        assertEquals(299_000L, detail.durationMs)

        // 默认优先 720P → 1080P → 540P → 270P
        val defaultOrder = buildQualityAttemptOrder(detail.qualities, preferredTier = null)
        assertEquals(MvQualityTier.HD_720P, defaultOrder.first().tier)
        assertEquals(MvQualityTier.FHD_1080P, defaultOrder[1].tier)

        // 指定 1080P 时优先 1080P，失败则按 720P → 540P → 270P 逐级降级
        val preferredOrder = buildQualityAttemptOrder(detail.qualities, preferredTier = MvQualityTier.FHD_1080P)
        assertEquals(
            listOf(
                MvQualityTier.FHD_1080P,
                MvQualityTier.HD_720P,
                MvQualityTier.QHD_540P,
                MvQualityTier.LD_270P
            ),
            preferredOrder.map { it.tier }
        )
    }

    @Test
    fun parseVideoUrlDataMap_extractsPrimaryAndBackupUrls() {
        val data = mapOf(
            "8eb3790b71337a1639d1219cdc0c6b1a" to mapOf(
                "downurl" to "http://fsmvpc.tx.kugou.com/main.mp4",
                "backupdownurl" to listOf(
                    "http://fsmvpc.kugou.com/backup1.mp4",
                    "http://fsmvpc.tx.kugou.com/main.mp4"
                ),
                "filesize" to "42750234"
            )
        )

        val playUrl = parseVideoUrlDataMap(data, "8EB3790B71337A1639D1219CDC0C6B1A")
        assertNotNull(playUrl)
        assertEquals("http://fsmvpc.tx.kugou.com/main.mp4", playUrl!!.primaryUrl)
        assertEquals(listOf("http://fsmvpc.kugou.com/backup1.mp4"), playUrl.backupUrls)
        assertEquals(2, playUrl.allUrls.size)
        assertEquals(42750234L, playUrl.fileSize)

        assertNull(parseVideoUrlDataMap(emptyMap(), "abc"))
    }

    @Test
    fun parseAudioMvEntryMap_extractsH264QualitiesAndAuthors() {
        val entry = mapOf(
            "video_id" to 2761,
            "title" to "发如雪",
            "authors" to listOf(mapOf("author_name" to "周杰伦")),
            "thumb" to "http://imge.kugou.com/mvthumb/{size}/77/ff/abc.jpg",
            "h264" to mapOf(
                "fhd_hash" to "D4A57AAE67A8868EC8B98EDE6D790878",
                "qhd_hash" to "8EB3790B71337A1639D1219CDC0C6B1A"
            )
        )

        val parsed = parseAudioMvEntryMap(entry)
        assertNotNull(parsed)
        assertEquals("周杰伦", parsed!!.artist)
        assertEquals(2, parsed.qualities.size)
        assertTrue(parsed.coverUrl!!.contains("/400/"))
    }

    @Test
    fun formatDuration_matchesAppleMusicMinutesSecondsFormat() {
        assertEquals("", formatMvDuration(0))
        assertEquals("", formatMvDuration(-5))
        assertEquals("0:45", formatMvDuration(45))
        assertEquals("3:02", formatMvDuration(182))
        assertEquals("75:08", formatMvDuration(75 * 60 + 8))

        assertEquals("1:24", formatMvPlaybackTime(84_000L))
        assertEquals("-1:38", formatMvPlaybackTime(98_000L, remaining = true))
        assertEquals("0:00", formatMvPlaybackTime(0L, remaining = true))
    }
}

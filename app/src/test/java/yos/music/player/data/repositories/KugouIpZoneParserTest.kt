package yos.music.player.data.repositories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编辑精选专区（`/ip/zone`、`/ip/zone/home`、`/ip`、`/ip/playlist`）解析单测。
 *
 * 走纯 Map 入参的 `internal` 解析器，不依赖 Android `org.json` 桩。
 */
class KugouIpZoneParserTest {

    @Test
    fun extractsIpIdFromEncodedSpecialLink() {
        val link = "https://miniapp.kugou.com/node/v2?type=1&id=230&path=%2Findex.html%3FisHideTitleBar%3D1%26ip_id%3D87641"
        assertEquals(87641L, extractIpIdFromSpecialLink(link))
        assertEquals(0L, extractIpIdFromSpecialLink("https://activity.kugou.com/youngZone/v-fdc6d642/index.html"))
        assertEquals(0L, extractIpIdFromSpecialLink(null))
    }

    @Test
    fun parsesIpZonesWithIpIdFallbackDeduplicationAndHttpsNormalization() {
        val payload = mapOf(
            "status" to 1,
            "data" to mapOf(
                "list" to listOf(
                    mapOf(
                        "id" to 603,
                        "name" to "DJ",
                        "icon" to "http://imgessl.kugou.com/quickentry/20230704/dj.jpg",
                        "special_link" to "https://miniapp.kugou.com/node/v2?type=1&id=230&path=%2Findex.html%3FisHideTitleBar%3D1%26ip_id%3D87641"
                    ),
                    mapOf(
                        "id" to 603,
                        "name" to "DJ Duplicate",
                        "icon" to "https://imgessl.kugou.com/dup.jpg"
                    ),
                    mapOf(
                        "id" to 21,
                        "name" to "Hi-Res专区",
                        "icon" to "https://imgessl.kugou.com/quickentry/20220310/hires.jpg",
                        "special_link" to ""
                    ),
                    mapOf(
                        "id" to 599,
                        "name" to "车载",
                        "ip_id" to 87963,
                        "icon" to "https://imgessl.kugou.com/quickentry/20230704/car.jpg"
                    ),
                    mapOf(
                        "id" to 0,
                        "name" to "InvalidId"
                    )
                )
            )
        )

        val zones = parseIpZones(payload)
        assertEquals(3, zones.size)

        assertEquals(603L, zones[0].id)
        assertEquals(87641L, zones[0].ipId)
        assertEquals("DJ", zones[0].name)
        assertEquals("https://imgessl.kugou.com/quickentry/20230704/dj.jpg", zones[0].iconUrl)

        assertEquals(21L, zones[1].id)
        assertEquals(0L, zones[1].ipId)
        assertEquals("Hi-Res专区", zones[1].name)

        assertEquals(599L, zones[2].id)
        assertEquals(87963L, zones[2].ipId)
    }

    @Test
    fun parsesIpZoneHomeAcrossResourceTypesAndHandlesGlobalSpecailIdTypo() {
        val capturedIdentities = mutableListOf<Triple<String, Long, Long>>()
        val payload = mapOf(
            "status" to 1,
            "data" to mapOf(
                "zone" to mapOf(
                    "id" to 21,
                    "name" to "Hi-Res专区",
                    "summary" to "探索高解析音质，升级听觉体验！"
                ),
                "module" to listOf(
                    mapOf(
                        "module_id" to 3181,
                        "items" to listOf(
                            mapOf("resource_type" to 1, "resource_name" to "H5 Banner", "resource_id" to "https://example.com"),
                            mapOf("resource_type" to 8, "resource_name" to "MV", "resource_id" to "MVHASH")
                        )
                    ),
                    mapOf(
                        "module_id" to 3179,
                        "items" to listOf(
                            mapOf(
                                "resource_type" to 2,
                                "resource_name" to "有你在",
                                "resource_icon" to "https://img.kugou.com/song.jpg",
                                "extend" to mapOf(
                                    "hash" to "5F2EE87373002B8CBA8BFA92FBFC9739",
                                    "singername" to "时代少年团",
                                    "duration" to 200228,
                                    "album_audio_id" to 569521539,
                                    "album" to mapOf(
                                        "album_id" to 137656168,
                                        "album_name" to "叁重楼",
                                        "sizable_cover" to "http://imge.kugou.com/stdmusic/{size}/20250211/cover.jpg"
                                    )
                                )
                            ),
                            mapOf(
                                "resource_type" to 3,
                                "resource_name" to "试音美学",
                                "resource_id" to "7187177",
                                "resource_icon" to "https://imgessl.kugou.com/pl.jpg",
                                "extend" to mapOf(
                                    "global_specailid" to "collection_3_1326447095_108_0"
                                )
                            ),
                            mapOf(
                                "resource_type" to 4,
                                "resource_name" to "青春照相馆",
                                "resource_id" to "8307460",
                                "resource_icon" to "https://imgessl.kugou.com/album.jpg",
                                "extend" to mapOf(
                                    "singer_name" to "玩具船长",
                                    "publish_time_friendly" to "2016-11-08"
                                )
                            ),
                            mapOf(
                                "resource_type" to 5,
                                "resource_name" to "许嵩",
                                "resource_id" to "6539",
                                "resource_icon" to "http://singerimg.kugou.com/avatar.jpg"
                            )
                        )
                    )
                )
            )
        )

        val home = parseIpZoneHome(payload) { hash, albumId, mixsongId ->
            capturedIdentities.add(Triple(hash, albumId, mixsongId))
        }

        assertEquals("Hi-Res专区", home.name)
        assertEquals("探索高解析音质，升级听觉体验！", home.summary)

        assertEquals(1, home.songs.size)
        assertEquals("5F2EE87373002B8CBA8BFA92FBFC9739", home.songs[0].hash)
        assertEquals("有你在", home.songs[0].name)
        assertEquals("时代少年团", home.songs[0].author)
        assertEquals(200228L, home.songs[0].duration)
        assertEquals("https://imge.kugou.com/stdmusic/400/20250211/cover.jpg", home.songs[0].artworkUrl)
        assertEquals(listOf(Triple("5F2EE87373002B8CBA8BFA92FBFC9739", 137656168L, 569521539L)), capturedIdentities)

        assertEquals(1, home.playlists.size)
        assertEquals("collection_3_1326447095_108_0", home.playlists[0].globalCollectionId)
        assertEquals(7187177L, home.playlists[0].specialId)

        assertEquals(1, home.albums.size)
        assertEquals("8307460", home.albums[0].albumId)
        assertEquals("玩具船长", home.albums[0].singerName)
        assertEquals("2016-11-08", home.albums[0].publishTime)

        assertEquals(1, home.artists.size)
        assertEquals("6539", home.artists[0].singerId)
        assertEquals("https://singerimg.kugou.com/avatar.jpg", home.artists[0].avatarUrl)
    }

    @Test
    fun parsesIpAudiosAlbumsArtistsAndPlaylists() {
        var recordedPerformers: List<KugouPerformer> = emptyList()
        val audiosPayload = mapOf(
            "status" to 1,
            "data" to listOf(
                mapOf(
                    "base" to mapOf(
                        "album_audio_id" to 31829503,
                        "album_id" to 939081,
                        "songname" to "朋友的酒 (DJ小鱼儿版)",
                        "author_name" to "李晓杰、DJ小鱼儿"
                    ),
                    "audio_info" to mapOf(
                        "hash" to "3FEA8F83407F26E432ECD7EE10E9D318",
                        "timelength" to 383268
                    ),
                    "album_info" to mapOf(
                        "cover" to "http://imge.kugou.com/stdmusic/{size}/20240529/cover.jpg"
                    ),
                    "authors" to listOf(
                        mapOf("base" to mapOf("author_id" to 1797, "author_name" to "李晓杰"))
                    )
                )
            )
        )

        val songs = parseIpAudios(audiosPayload) { _, _, _, performers ->
            recordedPerformers = performers
        }
        assertEquals(1, songs.size)
        assertEquals("3FEA8F83407F26E432ECD7EE10E9D318", songs[0].hash)
        assertEquals(383268L, songs[0].duration)
        assertEquals("https://imge.kugou.com/stdmusic/400/20240529/cover.jpg", songs[0].artworkUrl)
        assertEquals(listOf(KugouPerformer("李晓杰", 1797L)), recordedPerformers)

        val albumsPayload = mapOf(
            "data" to listOf(
                mapOf(
                    "base" to mapOf(
                        "album_id" to 91310880,
                        "album_name" to "美丽的神话 (DJ阿福 Remix)",
                        "author_name" to "DJ阿福",
                        "cover" to "http://imge.kugou.com/stdmusic/{size}/20240411/a.jpg",
                        "publish_date" to "2024-04-09"
                    )
                )
            )
        )
        val albums = parseIpAlbums(albumsPayload)
        assertEquals(1, albums.size)
        assertEquals("91310880", albums[0].albumId)
        assertEquals("DJ阿福", albums[0].singerName)
        assertEquals("https://imge.kugou.com/stdmusic/400/20240411/a.jpg", albums[0].coverUrl)

        val artistsPayload = mapOf(
            "data" to listOf(
                mapOf(
                    "base" to mapOf(
                        "author_id" to 719271,
                        "author_name" to "巴扎黑",
                        "avatar" to "http://singerimg.kugou.com/uploadpic/softhead/{size}/20250319/a.jpg"
                    )
                )
            )
        )
        val artists = parseIpArtists(artistsPayload)
        assertEquals(1, artists.size)
        assertEquals("719271", artists[0].singerId)
        assertEquals("巴扎黑", artists[0].name)
        assertEquals("https://singerimg.kugou.com/uploadpic/softhead/400/20250319/a.jpg", artists[0].avatarUrl)

        val playlistsPayload = mapOf(
            "data" to mapOf(
                "info" to listOf(
                    mapOf(
                        "name" to "燥就完了！",
                        "global_collection_id" to "collection_3_509005479_38_0",
                        "list_create_listid" to 38,
                        "count" to 32,
                        "pic" to "http://imge.kugou.com/soft/collection/{size}/20240201/p.jpg"
                    )
                )
            )
        )
        val playlists = parseIpPlaylists(playlistsPayload)
        assertEquals(1, playlists.size)
        assertEquals("collection_3_509005479_38_0", playlists[0].globalCollectionId)
        assertEquals(38L, playlists[0].specialId)
        assertEquals(32, playlists[0].songCount)
        assertEquals("https://imge.kugou.com/soft/collection/400/20240201/p.jpg", playlists[0].cover)
        assertNotNull(playlists[0].cover)
        assertTrue(playlists[0].cover!!.startsWith("https://"))
    }

    @Test
    fun returnsEmptyListsOnMissingPayload() {
        assertTrue(parseIpZones(emptyMap()).isEmpty())
        assertTrue(parseIpAudios(emptyMap()).isEmpty())
        assertTrue(parseIpAlbums(emptyMap()).isEmpty())
        assertTrue(parseIpArtists(emptyMap()).isEmpty())
        assertTrue(parseIpPlaylists(emptyMap()).isEmpty())
        val emptyHome = parseIpZoneHome(emptyMap())
        assertEquals("", emptyHome.name)
        assertTrue(emptyHome.songs.isEmpty())
        assertNull(emptyHome.playlists.firstOrNull())
    }
}

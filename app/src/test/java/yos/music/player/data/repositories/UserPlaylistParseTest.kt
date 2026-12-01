package yos.music.player.data.repositories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「我的在线歌单」（`/user/playlist`）响应解析兼容单测。
 *
 * 覆盖：
 * - `data.info` / `data.list` / `data.special_list` / `data.playlists` / `data` 直接为数组 / `data.list.info` 嵌套
 * - 空列表语义（`info: null`、`info: ""`、`total: 0`、`data: {}`、`status: 1` 且 `data: null`）
 * - 真正缺失列表字段或业务失败时返回 null
 * - JSON `null` / `"null"` 伪值不污染 `listid`/`gid`/`name`/封面，且正确回退到备用键
 */
class UserPlaylistParseTest {

    @Test
    fun parsesStandardDataInfoWithFallbacksAndFlags() {
        val payload = parseUserPlaylistsResponse(
            mapOf(
                "status" to 1,
                "error_code" to 0,
                "data" to mapOf(
                    "total" to 2,
                    "info" to listOf(
                        mapOf(
                            "listid" to 101,
                            "global_collection_id" to "collection_3_100_101_5",
                            "name" to "我喜欢",
                            "sizable_cover" to "http://img.kugou.com/{size}/a.jpg",
                            "count" to 25,
                            "is_def" to 2,
                            "type" to 0,
                            "source" to 1,
                            "is_edit" to 1,
                            "is_custom_pic" to "true",
                            "list_ver" to 5
                        ),
                        mapOf(
                            "listid" to null,
                            "list_id" to "202",
                            "global_collection_id" to "null",
                            "gid" to "collection_3_99_202_1",
                            "name" to "",
                            "specialname" to "收藏歌单",
                            "sizable_cover" to "null",
                            "pic" to "http://img.kugou.com/b.jpg",
                            "songcount" to "18",
                            "type" to "1",
                            "source" to "1",
                            "list_create_userid" to 99,
                            "list_create_gid" to "collection_3_99_202_0",
                            "is_edit" to "0",
                            "is_custom_pic" to 0
                        )
                    )
                )
            )
        )

        assertNotNull(payload)
        assertEquals(2, payload!!.total)
        assertEquals(2, payload.rawItemCount)
        assertEquals(2, payload.entries.size)

        val first = payload.entries[0]
        assertEquals("101", first.listid)
        assertEquals("collection_3_100_101_5", first.gid)
        assertEquals("我喜欢", first.name)
        assertEquals("https://img.kugou.com/400/a.jpg", first.coverUrl)
        assertEquals(25, first.songCount)
        assertEquals(2, first.isDef)
        assertEquals(true, first.isEdit)
        assertTrue(first.isCustomPic)
        assertEquals(5, first.listVer)

        val second = payload.entries[1]
        assertEquals("202", second.listid)
        assertEquals("collection_3_99_202_1", second.gid)
        assertEquals("收藏歌单", second.name)
        assertEquals("https://img.kugou.com/b.jpg", second.coverUrl)
        assertEquals(18, second.songCount)
        assertEquals("99", second.listCreateUserid)
        assertEquals("collection_3_99_202_0", second.listCreateGid)
        assertEquals(false, second.isEdit)
        assertFalse(second.isCustomPic)
    }

    @Test
    fun parsesDataAsTopLevelArrayAndAlternateContainerKeys() {
        val asArray = parseUserPlaylistsResponse(
            mapOf(
                "status" to 1,
                "total_count" to 1,
                "data" to listOf(
                    mapOf("id" to 77, "title" to "数组根节点", "song_count" to 3)
                )
            )
        )
        assertNotNull(asArray)
        assertEquals(1, asArray!!.total)
        assertEquals("77", asArray.entries.single().listid)
        assertEquals("数组根节点", asArray.entries.single().name)
        assertEquals(3, asArray.entries.single().songCount)

        val nestedList = parseUserPlaylistsResponse(
            mapOf(
                "status" to 1,
                "data" to mapOf(
                    "list" to mapOf(
                        "info" to listOf(mapOf("listid" to "88", "name" to "二级嵌套"))
                    )
                )
            )
        )
        assertNotNull(nestedList)
        assertEquals("88", nestedList!!.entries.single().listid)

        val playlistsKey = parseUserPlaylistsResponse(
            mapOf(
                "status" to 1,
                "data" to mapOf(
                    "playlists" to listOf(mapOf("listid" to "99", "name" to "备用键名"))
                )
            )
        )
        assertNotNull(playlistsKey)
        assertEquals("99", playlistsKey!!.entries.single().listid)
    }

    @Test
    fun treatsValidEmptyResponsesAsEmptyListInsteadOfMissingField() {
        val nullInfo = parseUserPlaylistsResponse(
            mapOf("status" to 1, "data" to mapOf("info" to null, "total" to 0))
        )
        assertNotNull(nullInfo)
        assertTrue(nullInfo!!.entries.isEmpty())
        assertEquals(0, nullInfo.total)

        val emptyStringInfo = parseUserPlaylistsResponse(
            mapOf("status" to 1, "data" to mapOf("info" to ""))
        )
        assertNotNull(emptyStringInfo)
        assertTrue(emptyStringInfo!!.entries.isEmpty())

        val zeroTotalOnly = parseUserPlaylistsResponse(
            mapOf("status" to 1, "data" to mapOf("count" to 0))
        )
        assertNotNull(zeroTotalOnly)
        assertTrue(zeroTotalOnly!!.entries.isEmpty())

        val emptyDataObj = parseUserPlaylistsResponse(
            mapOf("status" to 1, "data" to emptyMap<String, Any?>())
        )
        assertNotNull(emptyDataObj)
        assertTrue(emptyDataObj!!.entries.isEmpty())

        val successNullData = parseUserPlaylistsResponse(
            mapOf("status" to 1, "error_code" to 0, "data" to null)
        )
        assertNotNull(successNullData)
        assertTrue(successNullData!!.entries.isEmpty())
    }

    @Test
    fun returnsNullOnMissingListFieldOrBusinessFailure() {
        assertNull(
            parseUserPlaylistsResponse(
                mapOf("data" to mapOf("id" to "42"))
            )
        )
        assertNull(
            parseUserPlaylistsResponse(
                mapOf("status" to 0, "data" to mapOf("info" to emptyList<Any>()))
            )
        )
        assertNull(
            parseUserPlaylistsResponse(
                mapOf("status" to 1, "error_code" to 20028, "data" to emptyMap<String, Any?>())
            )
        )
    }
}

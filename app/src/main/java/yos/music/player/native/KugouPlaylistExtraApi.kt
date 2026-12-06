package yos.music.player.native

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 歌单扩展与高级管理接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/playlist/tags`、`/playlist/similar`、`/playlist/effect`、`/import/playlist`、`/songlist/add`
 * - 直连补充（`.so` 缺失）：`/playlist/update`、`/playlist/pic`、`/playlist/pic/upload`、
 *   `/playlist/sort`、`/playlist/tracks/sort`、`/playlist/share/official`
 */

data class KugouPlaylistPicItem(
    val listid: Long,
    val type: Int = 0,
    val pic: String,
)

data class KugouPlaylistSortItem(
    val listid: Long,
    val type: Int = 0,
    val sort: Int,
)

data class KugouTrackSortItem(
    val fileid: Long,
    val sort: Int,
)

// ==================== 1. 本地 .so 已内置接口 ====================

/** 获取歌单分类标签（GET /playlist/tags）。 */
suspend fun KugouApiService.getPlaylistTags(): Result<JSONObject> =
    localGetJson("/playlist/tags")

/** 获取相似歌单（GET /playlist/similar，多个 global_collection_id 用逗号分隔）。 */
suspend fun KugouApiService.getSimilarPlaylists(ids: String): Result<JSONObject> =
    localGetJson("/playlist/similar", mapOf("ids" to ids))

/** 获取音效歌单列表（GET /playlist/effect）。 */
suspend fun KugouApiService.getEffectPlaylists(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/playlist/effect",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
)

/**
 * 导入外部歌单（POST /import/playlist）。
 *
 * 支持 `operation`: `"add_task"`、`"submit_img"`、`"task_count"`、`"query_task_status"`、`"query_task"`。
 */
suspend fun KugouApiService.importPlaylist(
    operation: String,
    params: Map<String, Any?> = emptyMap(),
): Result<JSONObject> {
    val body = JSONObject().apply {
        put("operation", operation)
        params.forEach { (k, v) -> if (v != null) put(k, v) }
    }
    val query = buildMap {
        put("operation", operation)
        params.forEach { (k, v) -> if (v != null) put(k, v.toString()) }
    }
    return localPostJson("/import/playlist", params = query, bodyJson = body.toString())
}

/** 新增歌单（本地 Rust `/songlist/add` 路由）。 */
suspend fun KugouApiService.addSonglist(
    name: String,
    isPri: Int = 0,
): Result<JSONObject> = localGetJson(
    "/songlist/add",
    mapOf("name" to name, "is_pri" to isPri.toString()),
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
)

// ==================== 2. 直连补充：歌单高级管理（`.so` 缺失） ====================

/**
 * 修改我的歌单信息（名称/排序/标签/简介/封面），走 `cloudlist.service.kugou.com/v1/modify_list`。
 *
 * @param pic 自定义封面，格式为 `custom/<FileName>`（`FileName` 由 [uploadPlaylistPic] 返回）
 */
suspend fun KugouApiService.updatePlaylist(
    listid: Long,
    totalVer: Long = 0L,
    type: Int = 0,
    name: String? = null,
    sort: Int = 0,
    tags: String = "",
    intro: String = "",
    pic: String? = null,
): Result<JSONObject> {
    val payload = JSONObject()
        .put("total_ver", totalVer)
        .put("listid", listid)
        .put("type", type)
        .put("sort", sort)
        .put("tags", tags)
        .put("intro", intro)
    if (!name.isNullOrEmpty()) payload.put("name", name)
    if (!pic.isNullOrEmpty()) payload.put("pic", pic)
    return KugouUpstreamClient.cloudRequest("/v1/modify_list", payload)
}

/**
 * 修改我的歌单封面（自建/收藏歌单），走 `cloudlist.service.kugou.com/v1/modify_list_pic`。
 *
 * `pic` 若传入完整封面 URL，自动截取末段并补齐 `stdmusic/` 前缀。
 */
suspend fun KugouApiService.updatePlaylistPic(
    items: List<KugouPlaylistPicItem>,
    totalVer: Long = 0L,
): Result<JSONObject> {
    if (items.isEmpty()) {
        return Result.failure(IllegalArgumentException("items must not be empty"))
    }
    val arr = JSONArray()
    items.forEach { item ->
        val cover = if (item.pic.startsWith("stdmusic/")) {
            item.pic
        } else {
            "stdmusic/${item.pic.substringAfterLast('/')}"
        }
        arr.put(
            JSONObject()
                .put("listid", item.listid)
                .put("type", item.type)
                .put("pic", cover)
        )
    }
    val payload = JSONObject()
        .put("total_ver", totalVer)
        .put("data", arr)
    return KugouUpstreamClient.cloudRequest("/v1/modify_list_pic", payload)
}

/**
 * 上传自定义歌单封面图片到酷狗图床（`http://imgphp.kugou.com/imageupload/stream.php`）。
 *
 * 返回 JSON 含 `FileName`（拼成 `custom/<FileName>` 后传给 [updatePlaylist]）。
 */
suspend fun KugouApiService.uploadPlaylistPic(
    imageBytes: ByteArray,
    extendName: String = ".jpg",
    type: String = "custom",
): Result<JSONObject> {
    if (!isSupportedImageBytes(imageBytes)) {
        return Result.failure(IllegalArgumentException("不支持的图片格式（仅支持 PNG/JPEG/GIF/BMP/WEBP）"))
    }
    val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val md5 = KugouUpstreamClient.md5Hex("${dateStr}hewry678WEK23D")
    val query = mapOf(
        "type" to type,
        "extendName" to extendName,
        "md5" to md5,
        "jsonResponse" to "1",
    )
    return KugouUpstreamClient.postRawBytes(
        url = "http://imgphp.kugou.com/imageupload/stream.php",
        params = query,
        bytes = imageBytes,
    ).mapCatching { body ->
        if (body.optBoolean("IsSuccess", false)) {
            JSONObject()
                .put("status", 1)
                .put("FileName", body.opt("FileName"))
        } else {
            throw IOException(body.optString("Message").ifBlank { "上传失败" })
        }
    }
}

/**
 * 对「我的歌单」列表排序（自建 `type=0` / 收藏 `type=1` 分别编号），走 `cloudlist.service.kugou.com/v1/modify_list_sort`。
 */
suspend fun KugouApiService.sortPlaylists(
    items: List<KugouPlaylistSortItem>,
    totalVer: Long = 0L,
): Result<JSONObject> {
    if (items.isEmpty()) {
        return Result.failure(IllegalArgumentException("items must not be empty"))
    }
    val arr = JSONArray()
    items.forEach { item ->
        arr.put(
            JSONObject()
                .put("listid", item.listid)
                .put("type", item.type)
                .put("sort", item.sort)
        )
    }
    val payload = JSONObject()
        .put("total_ver", totalVer)
        .put("data", arr)
    return KugouUpstreamClient.cloudRequest("/v1/modify_list_sort", payload)
}

/**
 * 对歌单内歌曲排序（支持「我喜欢」歌单），走 `cloudlist.service.kugou.com/v1/modify_song_sort`。
 */
suspend fun KugouApiService.sortPlaylistTracks(
    listid: Long,
    items: List<KugouTrackSortItem>,
    listVer: Long = 0L,
    type: Int = 0,
): Result<JSONObject> {
    if (items.isEmpty()) {
        return Result.failure(IllegalArgumentException("items must not be empty"))
    }
    val arr = JSONArray()
    items.forEach { item ->
        arr.put(
            JSONObject()
                .put("fileid", item.fileid)
                .put("sort", item.sort)
        )
    }
    val payload = JSONObject()
        .put("listid", listid)
        .put("list_ver", listVer)
        .put("type", type)
        .put("data", arr)
    return KugouUpstreamClient.cloudRequest("/v1/modify_song_sort", payload)
}

/**
 * 获取歌单官方短链分享（`http://t.service.kugou.com/app`）。
 *
 * @param id `global_specialid`（全局歌单 ID）
 * @param type `1`=自建歌单，`0`=收藏/外部歌单
 */
suspend fun KugouApiService.sharePlaylistOfficial(
    id: String,
    type: Int = 1,
): Result<JSONObject> {
    if (id.isBlank()) {
        return Result.failure(IllegalArgumentException("歌单 id 不得为空"))
    }
    val uid = KugouUpstreamClient.currentIdentity().userid
    val isType1 = type == 1
    val specialid = if (isType1) "-2147483648" else "0"
    val cType = if (isType1) "0" else "1"
    val link = "https://activity.kugou.com/share/v-a00a45b0/index.html" +
        "?u=$uid" +
        "&h1=143298444507010930495471534764048014549" +
        "&h2=406dd14b2efd5e51affd6da64c84d0f6" +
        "&specialid=$specialid" +
        "&global_specialid=$id" +
        "&cType=$cType"
    val md5 = KugouUpstreamClient.md5Hex("kgclientshare${KugouUpstreamClient.md5Hex(link)}")
    return KugouUpstreamClient.requestJson(
        urlPath = "/app",
        method = "GET",
        baseUrl = "http://t.service.kugou.com",
        params = mapOf(
            "caller" to "mlist",
            "url" to link,
            "cmid" to "5",
            "md5" to md5,
        ),
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        clearDefaultHeaders = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android9-1070-10597-18-0-Share-wifi",
            "KG-THash" to KugouUpstreamClient.randomAlnum(7, lowerOnly = true),
        ),
    )
}

internal fun isSupportedImageBytes(buf: ByteArray): Boolean {
    if (buf.size < 12) return false
    val b0 = buf[0].toInt() and 0xFF
    val b1 = buf[1].toInt() and 0xFF
    val b2 = buf[2].toInt() and 0xFF
    val b3 = buf[3].toInt() and 0xFF
    if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true // PNG
    if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true // JPEG
    if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true // GIF
    if (b0 == 0x42 && b1 == 0x4D) return true // BMP
    return b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
        buf[8].toInt() == 'W'.code && buf[9].toInt() == 'E'.code &&
        buf[10].toInt() == 'B'.code && buf[11].toInt() == 'P'.code
}

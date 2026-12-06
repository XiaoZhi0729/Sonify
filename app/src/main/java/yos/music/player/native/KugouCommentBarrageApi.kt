package yos.music.player.native

import org.json.JSONArray
import org.json.JSONObject

/**
 * 评论扩展与歌曲/视频弹幕接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/comment/count`、`/comment/music/classify`、`/comment/music/hotword`、
 *   `/comment/playlist`、`/comment/playlist/send`、`/comment/album`、`/comment/album/send`、
 *   `/video/barrage`、`/video/barrage/send`
 * - 直连补充（`.so` 缺失）：`/song/barrage`、`/song/barrage/send`
 */

private const val SONG_BARRAGE_CODE = "articulossong"

// ==================== 1. 本地 .so 已内置接口 ====================

/** 获取歌曲/评论区评论数量（GET /comment/count）。 */
suspend fun KugouApiService.getCommentCount(
    hash: String? = null,
    specialId: String? = null,
): Result<JSONObject> = localGetJson(
    "/comment/count",
    buildMap {
        if (!hash.isNullOrBlank()) put("hash", hash.lowercase())
        if (!specialId.isNullOrBlank()) put("special_id", specialId)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 按分类标签获取歌曲评论（GET /comment/music/classify）。 */
suspend fun KugouApiService.getMusicCommentsByClassify(
    mixsongid: String,
    typeId: String,
    page: Int = 1,
    pageSize: Int = 30,
    sort: Int = 1,
): Result<JSONObject> = localGetJson(
    "/comment/music/classify",
    mapOf(
        "mixsongid" to mixsongid,
        "type_id" to typeId,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
        "sort" to sort.toString(),
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 按热词获取歌曲评论（GET /comment/music/hotword）。 */
suspend fun KugouApiService.getMusicCommentsByHotword(
    mixsongid: String,
    hotWord: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/comment/music/hotword",
    mapOf(
        "mixsongid" to mixsongid,
        "hot_word" to hotWord,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 获取歌单评论列表（GET /comment/playlist）。 */
suspend fun KugouApiService.getPlaylistComments(
    id: String,
    page: Int = 1,
    pageSize: Int = 30,
    showClassify: Int = 1,
    showHotwordList: Int = 1,
): Result<JSONObject> = localGetJson(
    "/comment/playlist",
    mapOf(
        "id" to id,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
        "show_classify" to showClassify.toString(),
        "show_hotword_list" to showHotwordList.toString(),
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 发送歌单评论（GET /comment/playlist/send，只发送一次不重试）。 */
suspend fun KugouApiService.sendPlaylistComment(
    id: String,
    content: String,
    name: String? = null,
): Result<JSONObject> = localGetJson(
    "/comment/playlist/send",
    buildMap {
        put("id", id)
        put("content", content)
        if (!name.isNullOrBlank()) put("name", name)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
    redactLog = true,
)

/** 获取专辑评论列表（GET /comment/album）。 */
suspend fun KugouApiService.getAlbumComments(
    id: String,
    page: Int = 1,
    pageSize: Int = 30,
    showClassify: Int = 1,
    showHotwordList: Int = 1,
): Result<JSONObject> = localGetJson(
    "/comment/album",
    mapOf(
        "id" to id,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
        "show_classify" to showClassify.toString(),
        "show_hotword_list" to showHotwordList.toString(),
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 发送专辑评论（GET /comment/album/send，只发送一次不重试）。 */
suspend fun KugouApiService.sendAlbumComment(
    id: String,
    content: String,
    name: String? = null,
): Result<JSONObject> = localGetJson(
    "/comment/album/send",
    buildMap {
        put("id", id)
        put("content", content)
        if (!name.isNullOrBlank()) put("name", name)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
    redactLog = true,
)

/** 获取 MV 视频弹幕（GET /video/barrage，[videoId] 与 [hash] 至少传一个）。 */
suspend fun KugouApiService.getVideoBarrage(
    videoId: String? = null,
    hash: String? = null,
    page: Int = 1,
    pageSize: Int = 20,
): Result<JSONObject> = localGetJson(
    "/video/barrage",
    buildMap {
        if (!videoId.isNullOrBlank()) put("video_id", videoId)
        if (!hash.isNullOrBlank()) put("hash", hash.lowercase())
        put("page", page.toString())
        put("pagesize", pageSize.toString())
    },
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 发送 MV 视频弹幕（GET /video/barrage/send，只发送一次不重试）。 */
suspend fun KugouApiService.sendVideoBarrage(
    content: String,
    videoId: String? = null,
    hash: String? = null,
    name: String? = null,
): Result<JSONObject> = localGetJson(
    "/video/barrage/send",
    buildMap {
        put("content", content)
        if (!videoId.isNullOrBlank()) put("video_id", videoId)
        if (!hash.isNullOrBlank()) put("hash", hash.lowercase())
        if (!name.isNullOrBlank()) put("name", name)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
    redactLog = true,
)

// ==================== 2. 直连补充：歌曲弹幕（`.so` 缺失） ====================

/**
 * 获取歌曲弹幕（直连 `m.comment.service.kugou.com`，对应 `/song/barrage`）。
 *
 * [specialId] 与 [hash] 至少传入一个。
 */
suspend fun KugouApiService.getSongBarrage(
    specialId: String? = null,
    hash: String? = null,
    mixsongid: String? = null,
    name: String? = null,
    page: Int = 1,
    pageSize: Int = 20,
): Result<JSONObject> {
    if (specialId.isNullOrBlank() && hash.isNullOrBlank()) {
        return Result.failure(IllegalArgumentException("specialId 和 hash 至少需要传入一个"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val params = buildMap<String, Any?> {
        put("r", "comments/getCommentWithLike")
        put("code", SONG_BARRAGE_CODE)
        if (!specialId.isNullOrBlank()) {
            put("childrenid", specialId)
        } else if (!hash.isNullOrBlank()) {
            put("extdata", hash.lowercase())
        }
        if (!name.isNullOrBlank()) put("childrenname", name)
        if (!mixsongid.isNullOrBlank()) put("mixsongid", mixsongid)
        put("p", page)
        put("pagesize", pageSize)
        put("kugouid", id.userid)
        put("ver", 6)
        put("clienttoken", id.token)
        put("appid", KugouUpstreamClient.LITE_APP_ID)
        put("clientver", KugouUpstreamClient.LITE_CLIENT_VER)
        put("mid", id.mid)
        put("clienttime", clientTime)
        put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        put("uuid", "-")
        put("dfid", id.dfid)
    }
    return KugouUpstreamClient.requestJson(
        urlPath = "/index.php",
        method = "GET",
        params = params,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf("x-router" to "m.comment.service.kugou.com"),
    )
}

/**
 * 发送歌曲弹幕（直连 `m.comment.service.kugou.com`，对应 `/song/barrage/send`）。
 *
 * 若仅传入 [hash] 未传 [specialId]，自动先查一页弹幕解析 `childrenid`。
 */
suspend fun KugouApiService.sendSongBarrage(
    content: String,
    specialId: String? = null,
    hash: String? = null,
    mixsongid: String? = null,
    name: String? = null,
): Result<JSONObject> {
    if (content.isBlank()) {
        return Result.failure(IllegalArgumentException("content 不能为空"))
    }
    var resolvedId = specialId?.takeIf { it.isNotBlank() }
    var resolvedName = name?.takeIf { it.isNotBlank() }
    if (resolvedId == null) {
        if (hash.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("specialId 和 hash 至少需要传入一个"))
        }
        val lookup = getSongBarrage(hash = hash, mixsongid = mixsongid, page = 1, pageSize = 1)
            .getOrElse { return Result.failure(it) }
        val first = lookup.optJSONArray("list")?.optJSONObject(0)
        resolvedId = lookup.optString("childrenid").ifEmpty {
            first?.optString("special_child_id").orEmpty()
        }.takeIf { it.isNotBlank() }
        if (resolvedName == null) {
            resolvedName = first?.optString("special_child_name")?.ifEmpty {
                first.optString("song_show_text")
            }?.takeIf { it.isNotBlank() }
        }
    }
    if (resolvedId == null) {
        return Result.failure(IllegalStateException("无法根据 hash 解析歌曲弹幕 special_id"))
    }

    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val contentObj = JSONObject()
        .put("content", content)
        .put("images", JSONArray())
    if (!mixsongid.isNullOrBlank()) contentObj.put("album_audio_id", mixsongid)
    val body = JSONObject().put("data", contentObj).toString()

    val params = buildMap<String, Any?> {
        put("r", "commentsv3/add")
        put("code", SONG_BARRAGE_CODE)
        put("childrenid", resolvedId)
        if (!resolvedName.isNullOrBlank()) put("childrenname", resolvedName)
        put("kugouid", id.userid)
        put("ver", 6)
        put("clienttoken", id.token)
        put("appid", KugouUpstreamClient.LITE_APP_ID)
        put("clientver", KugouUpstreamClient.LITE_CLIENT_VER)
        put("mid", id.mid)
        put("clienttime", clientTime)
        put("key", KugouUpstreamClient.signParamsKey("$clientTime${id.mid}$body", lite = true))
        put("uuid", "-")
        put("dfid", id.dfid)
    }
    return KugouUpstreamClient.requestJson(
        urlPath = "/index.php",
        method = "POST",
        params = params,
        body = body,
        contentType = "application/json; charset=UTF-8",
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf("x-router" to "m.comment.service.kugou.com"),
    )
}

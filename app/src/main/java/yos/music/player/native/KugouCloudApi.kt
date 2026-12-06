package yos.music.player.native

import org.json.JSONArray
import org.json.JSONObject

/**
 * 酷狗个人音乐云盘接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/user/cloud`、`/user/cloud/url`、`/user/cloud/del`、`/user/cloud/upload`
 * - 直连补充（`.so` 缺失）：`/user/cloud/match`
 */

/** 获取用户云盘歌曲列表（GET /user/cloud）。 */
suspend fun KugouApiService.getUserCloud(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/user/cloud",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 获取用户云盘歌曲播放 URL（GET /user/cloud/url）。 */
suspend fun KugouApiService.getUserCloudUrl(
    hash: String,
    albumAudioId: Long = 0L,
    audioId: Long = 0L,
    name: String = "",
): Result<JSONObject> = localGetJson(
    "/user/cloud/url",
    buildMap {
        put("hash", hash.lowercase())
        if (albumAudioId > 0L) put("album_audio_id", albumAudioId.toString())
        if (audioId > 0L) put("audio_id", audioId.toString())
        if (name.isNotEmpty()) put("name", name)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 删除用户云盘音乐（GET /user/cloud/del，支持多个 fileid/kv_id 逗号分隔）。 */
suspend fun KugouApiService.deleteUserCloud(
    fileids: String,
    albumAudioIds: String? = null,
): Result<JSONObject> = localGetJson(
    "/user/cloud/del",
    buildMap {
        put("fileids", fileids)
        if (!albumAudioIds.isNullOrBlank()) put("album_audio_ids", albumAudioIds)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
)

/** 上传音频文件到用户云盘（POST /user/cloud/upload，二进制请求体）。 */
suspend fun KugouApiService.uploadUserCloud(
    audioBytes: ByteArray,
    fileName: String,
    songName: String? = null,
    authorName: String? = null,
    extendName: String? = null,
    bitrate: Int? = null,
    timeLenSec: Int? = null,
    autoMatch: Boolean = true,
): Result<JSONObject> {
    if (audioBytes.isEmpty()) {
        return Result.failure(IllegalArgumentException("音频文件为空"))
    }
    val params = buildMap {
        put("filename", fileName)
        if (!songName.isNullOrBlank()) {
            put("songname", songName)
            put("name", songName)
        }
        if (!authorName.isNullOrBlank()) put("author_name", authorName)
        if (!extendName.isNullOrBlank()) put("extendname", extendName)
        if (bitrate != null) put("bitrate", bitrate.toString())
        if (timeLenSec != null) put("timelen", timeLenSec.toString())
        put("auto_match", if (autoMatch) "1" else "0")
    }
    return localPostBinary(
        path = "/user/cloud/upload",
        params = params,
        bytes = audioBytes,
    )
}

/**
 * 云盘上传前曲库匹配（直连 `kmr.service.kugou.com/v2/album_audio/audio`，对应 `/user/cloud/match`）。
 *
 * 可传入 [hashes] 或原始音频字节 [audioBytes]（自动计算 MD5）。
 */
suspend fun KugouApiService.matchUserCloud(
    hashes: List<String> = emptyList(),
    albumAudioIds: List<String> = emptyList(),
    audioBytes: ByteArray? = null,
): Result<JSONObject> {
    val resolvedHashes = hashes.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toMutableList()
    if (resolvedHashes.isEmpty() && audioBytes != null && audioBytes.isNotEmpty()) {
        resolvedHashes += KugouUpstreamClient.md5Hex(audioBytes).lowercase()
    }
    if (resolvedHashes.isEmpty()) {
        return Result.failure(IllegalArgumentException("请传入 hash 或音频文件数据"))
    }

    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val dataArray = JSONArray()
    resolvedHashes.forEachIndexed { idx, h ->
        val item = JSONObject().put("hash", h)
        val mixId = albumAudioIds.getOrNull(idx) ?: albumAudioIds.firstOrNull()
        if (!mixId.isNullOrBlank() && (mixId.toLongOrNull() ?: 0L) > 0L) {
            item.put("album_audio_id", mixId)
        }
        dataArray.put(item)
    }

    val body = JSONObject()
        .put("appid", KugouUpstreamClient.LITE_APP_ID)
        .put("clienttime", clientTime)
        .put("clientver", KugouUpstreamClient.LITE_CLIENT_VER)
        .put("data", dataArray)
        .put("dfid", id.dfid)
        .put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        .put("mid", id.mid)
        .put("show_privilege", 0)
        .put("show_author_alias", 0)
        .put("show_rel_album_audio_info", 0)
        .put("show_remarks", 0)
        .toString()

    return KugouUpstreamClient.requestJson(
        urlPath = "/v2/album_audio/audio",
        method = "POST",
        baseUrl = "http://kmr.service.kugou.com",
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "x-router" to "kmr.service.kugou.com",
            "Content-Type" to "application/json",
        ),
    )
}

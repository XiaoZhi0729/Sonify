package yos.music.player.native

import org.json.JSONObject

/**
 * 搜索、专辑、歌曲音频关联、歌手、写真图片、MV 收藏、Auth 取流接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置（23 个）：
 *   `/search/complex`、`/search/default`、`/search/mixed`、`/search/audiobook`、
 *   `/album`、`/album/shop`、`/privilege/lite`、`/krm/audio`、
 *   `/audio/accompany/matching`、`/audio/ktv/total`、`/audio/related`、`/favorite/count`、
 *   `/song/ranking`、`/song/ranking/filter`、`/artist/lists`、`/singer/list`、
 *   `/artist/follow/newsongs`、`/artist/videos`、`/artist/honour`、
 *   `/images`、`/images/audio`、`/video/privilege`、`/extras/pcm-process`
 * - 直连补充（`.so` 缺失，6 个）：
 *   `/artist/audios/new`、`/mv/collect`、`/mv/collect/del`、
 *   `/song/auth`、`/song/url/auth`、`/song/url/auth/merge`
 */

// ==================== 1. 本地 .so 已内置接口 ====================

/** 综合搜索（GET /search/complex）。 */
suspend fun KugouApiService.searchComplex(
    keywords: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/search/complex",
    mapOf("keywords" to keywords, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取默认搜索关键词（GET /search/default）。 */
suspend fun KugouApiService.getSearchDefault(): Result<JSONObject> =
    localGetJson("/search/default")

/** 混合综合搜索（GET /search/mixed）。 */
suspend fun KugouApiService.searchMixed(
    keyword: String,
    cursor: Int = 0,
    isCorrection: Int = 1,
): Result<JSONObject> = localGetJson(
    "/search/mixed",
    mapOf(
        "keyword" to keyword,
        "cursor" to cursor.toString(),
        "iscorrection" to isCorrection.toString(),
    ),
)

/** 有声书搜索（GET /search/audiobook）。 */
suspend fun KugouApiService.searchAudiobook(
    keyword: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/search/audiobook",
    mapOf("keyword" to keyword, "keywords" to keyword, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 批量获取专辑信息（GET /album，多个 albumId 逗号分隔）。 */
suspend fun KugouApiService.getAlbumsInfo(
    albumIds: String,
    fields: String = "",
): Result<JSONObject> = localGetJson(
    "/album",
    buildMap {
        put("album_id", albumIds)
        if (fields.isNotEmpty()) put("fields", fields)
    },
)

/** 获取唱片店分类数据（GET /album/shop）。 */
suspend fun KugouApiService.getAlbumShop(): Result<JSONObject> =
    localGetJson("/album/shop")

/** 获取歌曲权益与音质详情（GET /privilege/lite）。 */
suspend fun KugouApiService.getPrivilegeLite(
    hashes: String,
    albumIds: String = "",
    qualities: String = "128,320,flac,high,viper_tape,viper_clear,viper_atmos",
): Result<JSONObject> = localGetJson(
    "/privilege/lite",
    buildMap {
        put("hash", hashes)
        if (albumIds.isNotEmpty()) put("album_id", albumIds)
        put("qualities", qualities)
    },
    bypassCache = true,
)

/** 根据 `album_audio_id` 批量获取歌手/专辑/歌曲信息（GET /krm/audio）。 */
suspend fun KugouApiService.getKrmAudioInfo(
    albumAudioIds: String,
    fields: String = "base",
): Result<JSONObject> = localGetJson(
    "/krm/audio",
    mapOf("album_audio_id" to albumAudioIds, "fields" to fields),
)

/** 获取歌曲最佳匹配伴奏信息（GET /audio/accompany/matching）。 */
suspend fun KugouApiService.getAudioAccompanyMatching(
    hash: String,
    fileName: String = "",
    mixId: Long = 0L,
): Result<JSONObject> = localGetJson(
    "/audio/accompany/matching",
    mapOf(
        "hash" to hash.lowercase(),
        "fileName" to fileName,
        "mixId" to mixId.toString(),
    ),
)

/** 获取歌曲 K 歌作品总数（GET /audio/ktv/total）。 */
suspend fun KugouApiService.getAudioKtvTotal(
    songId: Long,
    singerName: String,
    songHash: String,
): Result<JSONObject> = localGetJson(
    "/audio/ktv/total",
    mapOf(
        "songId" to songId.toString(),
        "singerName" to singerName,
        "songHash" to songHash.lowercase(),
    ),
)

/** 获取更多音乐版本/相关版本（GET /audio/related）。 */
suspend fun KugouApiService.getAudioRelated(
    albumAudioId: Long,
    page: Int = 1,
    pageSize: Int = 30,
    sort: String = "all",
    type: Int = 0,
    showType: Int = 0,
    showDetail: Int = 1,
): Result<JSONObject> = localGetJson(
    "/audio/related",
    mapOf(
        "album_audio_id" to albumAudioId.toString(),
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
        "sort" to sort,
        "type" to type.toString(),
        "show_type" to showType.toString(),
        "show_detail" to showDetail.toString(),
    ),
)

/** 批量查询歌曲收藏人数（GET /favorite/count，多个 mixsongid 逗号分隔）。 */
suspend fun KugouApiService.getFavoriteCount(mixsongIds: String): Result<JSONObject> =
    localGetJson("/favorite/count", mapOf("mixsongids" to mixsongIds))

/** 获取歌曲成绩单总览（GET /song/ranking）。 */
suspend fun KugouApiService.getSongRanking(albumAudioId: String): Result<JSONObject> =
    localGetJson("/song/ranking", mapOf("album_audio_id" to albumAudioId))

/** 获取歌曲成绩单详情筛选（GET /song/ranking/filter）。 */
suspend fun KugouApiService.getSongRankingFilter(
    albumAudioId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/song/ranking/filter",
    mapOf(
        "album_audio_id" to albumAudioId,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 获取歌手分类列表（GET /artist/lists）。 */
suspend fun KugouApiService.getArtistLists(
    type: Int = 0,
    sexTypes: Int = 0,
    musician: Int = 0,
    hotSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/artist/lists",
    mapOf(
        "type" to type.toString(),
        "sextypes" to sexTypes.toString(),
        "musician" to musician.toString(),
        "hotsize" to hotSize.toString(),
    ),
)

/** 获取全量歌手列表（GET /singer/list）。 */
suspend fun KugouApiService.getSingerList(
    type: Int = 0,
    sexType: Int = 0,
    hotSize: Int = 200,
): Result<JSONObject> = localGetJson(
    "/singer/list",
    mapOf(
        "type" to type.toString(),
        "sextype" to sexType.toString(),
        "hotsize" to hotSize.toString(),
    ),
)

/** 获取关注歌手的新歌动态（GET /artist/follow/newsongs）。 */
suspend fun KugouApiService.getFollowedArtistsNewSongs(
    lastAlbumId: Long = 0L,
    pageSize: Int = 30,
    optSort: Int = 1,
): Result<JSONObject> = localGetJson(
    "/artist/follow/newsongs",
    mapOf(
        "last_album_id" to lastAlbumId.toString(),
        "pagesize" to pageSize.toString(),
        "opt_sort" to optSort.toString(),
    ),
    bypassCache = true,
)

/** 获取歌手 MV 列表（GET /artist/videos，tag: all/official/live/fan/artist）。 */
suspend fun KugouApiService.getArtistVideos(
    artistId: String,
    tag: String = "all",
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/artist/videos",
    mapOf(
        "id" to artistId,
        "tag" to tag,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 获取歌手荣誉详情（GET /artist/honour）。 */
suspend fun KugouApiService.getArtistHonour(
    artistId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/artist/honour",
    mapOf("id" to artistId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取歌手与专辑写真图片（GET /images）。 */
suspend fun KugouApiService.getImages(
    hashes: String,
    albumIds: String = "",
    albumAudioIds: String = "",
    count: Int = 5,
): Result<JSONObject> = localGetJson(
    "/images",
    buildMap {
        put("hash", hashes)
        if (albumIds.isNotEmpty()) put("album_id", albumIds)
        if (albumAudioIds.isNotEmpty()) put("album_audio_id", albumAudioIds)
        put("count", count.toString())
    },
)

/** 获取歌曲对应歌手写真图片（GET /images/audio）。 */
suspend fun KugouApiService.getAudioImages(
    hashes: String,
    audioIds: String = "",
    albumAudioIds: String = "",
    fileNames: String = "",
    count: Int = 5,
): Result<JSONObject> = localGetJson(
    "/images/audio",
    buildMap {
        put("hash", hashes)
        if (audioIds.isNotEmpty()) put("audio_id", audioIds)
        if (albumAudioIds.isNotEmpty()) put("album_audio_id", albumAudioIds)
        if (fileNames.isNotEmpty()) put("filename", fileNames)
        put("count", count.toString())
    },
)

/** 获取视频特权信息（GET /video/privilege）。 */
suspend fun KugouApiService.getVideoPrivilege(hashes: String): Result<JSONObject> =
    localGetJson("/video/privilege", mapOf("hash" to hashes))

/** 本地 Rust 扩展 PCM 预处理（POST /extras/pcm-process）。 */
suspend fun KugouApiService.processExtrasPcm(
    pcmBytes: ByteArray,
    params: Map<String, String> = emptyMap(),
): Result<JSONObject> = localPostBinary("/extras/pcm-process", params, pcmBytes)

// ==================== 2. 直连补充（`.so` 缺失） ====================

/**
 * 获取歌手单曲新版接口（支持多作者列表，pagesize 上限 100，`/artist/audios/new`）。
 *
 * @param sort `"hot"`=最热(1)，`"new"`=最新(2)
 */
suspend fun KugouApiService.getArtistAudiosNew(
    artistId: String,
    sort: String = "new",
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = KugouUpstreamClient.requestJson(
    urlPath = "/openapi/kmr/v2/audio_group/author",
    method = "GET",
    params = mapOf(
        "author_id" to artistId,
        "area_code" to "all",
        "sort" to if (sort == "hot") 1 else 2,
        "page" to page,
        "pagesize" to pageSize.coerceAtMost(100),
        "replace_api_version" to 1,
        "mvdata_need" to 1,
        "show_audio_honor" to 1,
        "show_audio_tag" to 1,
        "replace_need" to 1,
    ),
    signMode = KugouSignMode.ANDROID_LITE,
    extraHeaders = mapOf("kg-tid" to "36"),
)

/** 收藏 MV（`collectservice.kugou.com/v1/collect`，对应 `/mv/collect`）。 */
suspend fun KugouApiService.collectMv(mvId: Long): Result<JSONObject> {
    val payload = JSONObject()
        .put("ctype", 2)
        .put("data", org.json.JSONArray().put(JSONObject().put("obj_id", mvId)))
    return KugouUpstreamClient.collectRequest("/v1/collect", payload, uaSuffix = "MV/Care-wifi")
}

/** 取消收藏 MV（`collectservice.kugou.com/v1/cancel_collect`，对应 `/mv/collect/del`）。 */
suspend fun KugouApiService.uncollectMv(mvId: Long): Result<JSONObject> {
    val payload = JSONObject()
        .put("ctype", 2)
        .put("data", org.json.JSONArray().put(JSONObject().put("obj_id", mvId)))
    return KugouUpstreamClient.collectRequest("/v1/cancel_collect", payload, uaSuffix = "MV/UnCare-wifi")
}

/** 获取歌曲播放 Auth 凭据（`/song/auth` -> `trackercdngz.kugou.com/v1/authorization`）。 */
suspend fun KugouApiService.getSongAuth(
    hash: String,
    albumAudioId: Long = 0L,
    auth: String = "",
): Result<JSONObject> = KugouUpstreamClient.requestJson(
    urlPath = "/v1/authorization",
    method = "GET",
    baseUrl = "http://gateway.kugou.com",
    params = mapOf(
        "authorization" to auth,
        "module_id" to 51,
        "album_audio_id" to albumAudioId,
        "clientver" to "11561",
        "hash" to hash.lowercase(),
    ),
    signMode = KugouSignMode.ANDROID_LITE,
    extraHeaders = mapOf("x-router" to "trackercdngz.kugou.com"),
)

/** 获取音乐 URL（Auth 版，`/tracker/v5/url`，对应 `/song/url/auth`）。 */
suspend fun KugouApiService.getSongUrlWithAuth(
    hash: String,
    auth: String,
    openTime: Long,
    quality: String = "128",
    albumId: Long = 0L,
    albumAudioId: Long = 0L,
    ppageId: String = "356753938,823673182,967485191",
): Result<JSONObject> {
    val magicSet = setOf("piano", "acappella", "subwoofer", "ancient", "dj", "surnay")
    val resolvedQuality = if (quality in magicSet) "magic_$quality" else quality
    return KugouUpstreamClient.requestJson(
        urlPath = "/tracker/v5/url",
        method = "GET",
        params = mapOf(
            "album_id" to albumId,
            "area_code" to 1,
            "module" to "",
            "hash" to hash.lowercase(),
            "need_m" to 0,
            "ssa_flag" to "is_fromtrack",
            "version" to 11430,
            "open_time" to openTime,
            "ptype" to 0,
            "need_ogg" to 1,
            "page_id" to 967177915,
            "auth" to auth,
            "mtype" to 0,
            "quality" to resolvedQuality,
            "album_audio_id" to albumAudioId,
            "behavior" to "play",
            "pid" to 411,
            "module_id" to 51,
            "cmd" to 26,
            "ppage_id" to ppageId,
            "clientver" to 11561,
            "pidversion" to 3001,
            "cdnBackup" to 1,
        ),
        signMode = KugouSignMode.ANDROID_LITE,
        encryptKey = true,
    )
}

/** 获取音乐 URL（Auth 聚合版：先拿 auth/open_time 再取播放地址，对应 `/song/url/auth/merge`）。 */
suspend fun KugouApiService.getSongUrlAuthMerged(
    hash: String,
    albumAudioId: Long = 0L,
    albumId: Long = 0L,
    quality: String = "128",
    ppageId: String = "356753938,823673182,967485191",
    initialAuth: String = "",
): Result<JSONObject> {
    val authRes = getSongAuth(hash = hash, albumAudioId = albumAudioId, auth = initialAuth)
        .getOrElse { return Result.failure(it) }
    val data = authRes.optJSONObject("data")
    val auth = data?.optString("auth").orEmpty()
    val openTime = data?.optLong("open_time", 0L) ?: 0L
    if (auth.isEmpty() && openTime == 0L) {
        return Result.failure(IllegalStateException("获取 auth 和 open_time 失败"))
    }
    return getSongUrlWithAuth(
        hash = hash,
        auth = auth,
        openTime = openTime,
        quality = quality,
        albumId = albumId,
        albumAudioId = albumAudioId,
        ppageId = ppageId,
    )
}

package yos.music.player.native

import org.json.JSONArray
import org.json.JSONObject

/**
 * 发现页、AI 推荐、AI 免费听、概念版发现卡片、每日/榜单/主题/FM/乐库接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置（26 个）：
 *   `/ai/recommend`、`/brush`、`/home/discover`、`/everyday/recommend`、`/everyday/history`、
 *   `/everyday/style/recommend`、`/everyday/friend`、`/top/card`、`/top/ip`、`/lastest/songs/listen`、
 *   `/rank/info`、`/rank/top`、`/rank/vol`、`/theme/music`、`/theme/music/detail`、
 *   `/theme/playlist`、`/theme/playlist/track`、`/ip/dateil`、`/pc/diantai`、
 *   `/yueku`、`/yueku/banner`、`/yueku/fm`、`/fm/class`、`/fm/image`、`/fm/recommend`、`/fm/songs`
 * - 直连补充（`.so` 缺失，15 个）：
 *   `/discovery/card/recommend`、`/discovery/card/single`、`/discovery/card/tag`、
 *   `/discovery/card/channel`、`/discovery/card/longaudio`、`/discovery/card/lab`、
 *   `/newsong/recommend`、`/ai/free/config`、`/ai/free/copywriting`、`/ai/free/scene`、
 *   `/ai/free/scene/song`、`/ai/free/recommend`、`/ai/free/radio/song`、`/ai/recommend/song`、`/sidedt`
 */

// ==================== 1. 本地 .so 已内置接口 ====================

/** AI 相似推荐（GET /ai/recommend，多个 album_audio_id 逗号分隔）。 */
suspend fun KugouApiService.getAiRecommend(albumAudioIds: String): Result<JSONObject> =
    localGetJson("/ai/recommend", mapOf("album_audio_id" to albumAudioIds))

/** 刷刷推荐流（GET /brush）。 */
suspend fun KugouApiService.getBrushSongs(
    mode: String = "normal",
    songPoolId: Int = 0,
): Result<JSONObject> = localGetJson(
    "/brush",
    mapOf("mode" to mode, "song_pool_id" to songPoolId.toString()),
    bypassCache = true,
)

/** 首页刷歌推荐（GET /home/discover）。 */
suspend fun KugouApiService.getHomeDiscover(
    recallType: String = "song",
    pageSize: Int = 4,
    todayPlayNum: Int = 0,
    support: String = "only_song",
): Result<JSONObject> = localGetJson(
    "/home/discover",
    mapOf(
        "recall_type" to recallType,
        "pagesize" to pageSize.toString(),
        "today_play_num" to todayPlayNum.toString(),
        "support" to support,
    ),
    bypassCache = true,
)

/** 每日推荐（GET /everyday/recommend）。 */
suspend fun KugouApiService.getEverydayRecommend(platform: String = "ios"): Result<JSONObject> =
    localGetJson("/everyday/recommend", mapOf("platform" to platform), bypassCache = true)

/** 历史推荐（GET /everyday/history，[mode]=list/song）。 */
suspend fun KugouApiService.getEverydayHistory(
    mode: String = "list",
    date: String? = null,
    historyName: String? = null,
    platform: String = "ios",
): Result<JSONObject> = localGetJson(
    "/everyday/history",
    buildMap {
        put("mode", mode)
        put("platform", platform)
        if (!date.isNullOrBlank()) put("date", date)
        if (!historyName.isNullOrBlank()) put("history_name", historyName)
    },
    bypassCache = true,
)

/** 风格推荐（GET /everyday/style/recommend）。 */
suspend fun KugouApiService.getEverydayStyleRecommend(
    tagIds: String = "",
    platform: String = "ios",
): Result<JSONObject> = localGetJson(
    "/everyday/style/recommend",
    mapOf("tagids" to tagIds, "platform" to platform),
)

/** 好友歌单推荐（GET /everyday/friend）。 */
suspend fun KugouApiService.getEverydayFriendRecommend(): Result<JSONObject> =
    localGetJson("/everyday/friend")

/** 热门好歌卡片推荐（GET /top/card，cardId: 1=精选好歌, 2=经典怀旧, 3=热门好歌, 4=小众宝藏, 6=VIP专属）。 */
suspend fun KugouApiService.getTopCard(cardId: Int = 1): Result<JSONObject> =
    localGetJson("/top/card", mapOf("card_id" to cardId.toString()))

/** 编辑精选 IP（GET /top/ip）。 */
suspend fun KugouApiService.getTopIp(): Result<JSONObject> =
    localGetJson("/top/ip")

/** 获取跨端继续播放队列（GET /lastest/songs/listen）。 */
suspend fun KugouApiService.getLatestSongsListen(pageSize: Int = 30): Result<JSONObject> =
    localGetJson(
        "/lastest/songs/listen",
        mapOf("pagesize" to pageSize.toString()),
        bypassCache = true,
        allowNonOkBizJson = true,
    )

/** 获取排行榜详情（GET /rank/info）。 */
suspend fun KugouApiService.getRankInfo(
    rankId: String,
    rankCid: Int = 0,
    albumImg: Int = 1,
    zone: String = "",
): Result<JSONObject> = localGetJson(
    "/rank/info",
    buildMap {
        put("rankid", rankId)
        put("rank_cid", rankCid.toString())
        put("album_img", albumImg.toString())
        if (zone.isNotEmpty()) put("zone", zone)
    },
)

/** 获取排行榜推荐列表（GET /rank/top）。 */
suspend fun KugouApiService.getRankTop(): Result<JSONObject> =
    localGetJson("/rank/top")

/** 获取排行榜往期期数列表（GET /rank/vol）。 */
suspend fun KugouApiService.getRankVol(
    rankId: String,
    rankCid: Int = 0,
): Result<JSONObject> = localGetJson(
    "/rank/vol",
    mapOf("rankid" to rankId, "rank_cid" to rankCid.toString()),
)

/** 获取主题音乐（GET /theme/music）。 */
suspend fun KugouApiService.getThemeMusic(ids: String): Result<JSONObject> =
    localGetJson("/theme/music", mapOf("ids" to ids))

/** 获取主题音乐详情（GET /theme/music/detail）。 */
suspend fun KugouApiService.getThemeMusicDetail(id: String): Result<JSONObject> =
    localGetJson("/theme/music/detail", mapOf("id" to id))

/** 获取主题歌单列表（GET /theme/playlist）。 */
suspend fun KugouApiService.getThemePlaylists(): Result<JSONObject> =
    localGetJson("/theme/playlist")

/** 获取主题歌单所有歌曲（GET /theme/playlist/track）。 */
suspend fun KugouApiService.getThemePlaylistTracks(themeId: String): Result<JSONObject> =
    localGetJson("/theme/playlist/track", mapOf("theme_id" to themeId))

/** 获取 IP 详情（GET /ip/dateil，保留本地 Rust 路由原拼写，多个 id 逗号分隔）。 */
suspend fun KugouApiService.getIpDetail(id: String): Result<JSONObject> =
    localGetJson("/ip/dateil", mapOf("id" to id))

/** 获取电台 Banner（GET /pc/diantai）。 */
suspend fun KugouApiService.getPcDiantaiBanner(): Result<JSONObject> =
    localGetJson("/pc/diantai")

/** 获取安卓乐库内容（GET /yueku）。 */
suspend fun KugouApiService.getYueku(): Result<JSONObject> =
    localGetJson("/yueku")

/** 获取乐库 Banner（GET /yueku/banner）。 */
suspend fun KugouApiService.getYuekuBanner(): Result<JSONObject> =
    localGetJson("/yueku/banner")

/** 获取乐库电台（GET /yueku/fm）。 */
suspend fun KugouApiService.getYuekuFm(): Result<JSONObject> =
    localGetJson("/yueku/fm")

/** 获取分类电台（GET /fm/class）。 */
suspend fun KugouApiService.getFmClass(): Result<JSONObject> =
    localGetJson("/fm/class")

/** 获取电台封面图（GET /fm/image，多个 fmid 逗号分隔）。 */
suspend fun KugouApiService.getFmImage(fmIds: String): Result<JSONObject> =
    localGetJson("/fm/image", mapOf("fmid" to fmIds))

/** 获取推荐电台列表（GET /fm/recommend）。 */
suspend fun KugouApiService.getFmRecommend(): Result<JSONObject> =
    localGetJson("/fm/recommend")

/** 获取电台歌曲列表（GET /fm/songs）。 */
suspend fun KugouApiService.getFmSongs(
    fmId: String,
    fmType: String = "2",
    offset: Int = -1,
    size: Int = 20,
): Result<JSONObject> = localGetJson(
    "/fm/songs",
    mapOf(
        "fmid" to fmId,
        "type" to fmType,
        "offset" to offset.toString(),
        "size" to size.toString(),
    ),
    bypassCache = true,
)

// ==================== 2. 直连补充：发现卡片、概念新歌、AI 免费听（`.so` 缺失） ====================

private val CARD_MODULES = mapOf(
    3001 to "y_song_module_1",
    3004 to "y_song_module_4",
    3005 to "y_song_module_5",
    3006 to "y_song_module_6",
    3007 to "y_song_module_7",
    3014 to "y_song_module_14",
    3032 to "y_song_module_32",
    3101 to "y_hot",
    3102 to "y_tag",
    3103 to "y_style",
    3104 to "y_channel",
    3105 to "y_longaudio",
    3106 to "y_lab",
    3107 to "y_aisong",
)

private val DEFAULT_DISCOVERY_CARDS = listOf(
    3007, 3032, 3014, 3104, 3101, 3001, 3006, 3102, 3004, 3005, 3103, 3105, 3106, 3107,
)

private data class CardSubRequest(
    val path: String,
    val method: String,
    val signedQuery: LinkedHashMap<String, Any?>,
    val body: String,
    val module: String,
    val fullUrl: String,
)

private fun buildDiscoverySubRequest(
    cardId: Int,
    id: KugouUpstreamClient.UpstreamIdentity,
    clientTime: Long,
    sourceMixsong: String = "",
    tagId: String = "",
    uInfo: String = "",
    pageSize: Int? = null,
    page: Int = 1,
    biIndex: String = "0",
    label: String = "",
    albumPlaylistJson: JSONArray = JSONArray(),
): CardSubRequest {
    val module = CARD_MODULES[cardId] ?: throw IllegalArgumentException("未知卡片 ID: $cardId")
    val common = linkedMapOf<String, Any?>(
        "area_code" to "1",
        "mid" to id.mid,
        "userid" to (id.userid.ifEmpty { "0" }),
        "uuid" to "-",
        "platform" to "android",
        "token" to id.token,
        "dfid" to id.dfid,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "clienttime" to clientTime.toString(),
    )

    val query = LinkedHashMap<String, Any?>(common)
    var method = "POST"
    val path: String
    var body = ""

    when (cardId) {
        3103 -> {
            query["ver"] = "v2"
            query["module_id"] = "1"
            body = JSONObject()
                .put("source_mixsong", sourceMixsong)
                .put("tagid", tagId)
                .put("u_info", uInfo)
                .toString()
            path = "/youth/v1/song/tag_card_recommend"
        }
        3104 -> {
            query["bi_index"] = biIndex
            query["label"] = label
            body = JSONObject()
                .put("uuid", "-")
                .put("platform", "android")
                .put("clientver", KugouUpstreamClient.CONCEPT_CLIENT_VER.toInt())
                .put("dfid", id.dfid)
                .put("clienttime", clientTime)
                .put("vip_flags", 3)
                .put("action", "login")
                .put("userid", id.userid.toLongOrNull() ?: 0L)
                .put("vip_type", 6)
                .put("playlist_ver", 2)
                .put("area_code", "1")
                .put("u_info", uInfo)
                .put("appid", KugouUpstreamClient.LITE_APP_ID)
                .put("mid", id.mid)
                .put("m_type", 1)
                .toString()
            path = "/youth/api/channel/v3/get_featured_channel"
        }
        3105 -> {
            query["module_id"] = "1"
            query["card_id"] = "3105"
            body = JSONObject().put("album_playlist", albumPlaylistJson).toString()
            path = "/youth/v1/song/longaudio_recommend"
        }
        3106 -> {
            query["module_id"] = "1"
            query["card_id"] = "3105"
            method = "GET"
            path = "/youth/v1/song/lab_feature_list"
        }
        3107 -> {
            body = JSONObject()
                .put("page", page)
                .put("pagesize", pageSize ?: 6)
                .put("source", 1)
                .toString()
            path = "/concepts/v1/ai/recommend_song"
        }
        else -> {
            val defaultSize = if (cardId == 3004 || cardId == 3006) 10 else 30
            query["ver"] = "v2"
            query["module_id"] = "1"
            query["card_id"] = cardId.toString()
            query["pagesize"] = (pageSize ?: defaultSize).toString()
            body = JSONObject()
                .put("source_mixsong", sourceMixsong)
                .put("tagid", tagId)
                .put("u_info", uInfo)
                .toString()
            path = "/youth/v1/song/single_card_recommend"
        }
    }

    val sig = KugouUpstreamClient.signatureConceptAndroidParams(query, body)
    query["signature"] = sig
    val qs = query.entries.joinToString("&") { (k, v) ->
        "$k=${java.net.URLEncoder.encode(v?.toString().orEmpty(), "UTF-8")}"
    }
    val fullUrl = "${KugouUpstreamClient.GATEWAY_BASE}$path?$qs"
    return CardSubRequest(path, method, query, body, module, fullUrl)
}

/** 概念版发现页推荐卡片批量代理（`/discovery/card/recommend`）。 */
suspend fun KugouApiService.getDiscoveryCardRecommend(
    cards: List<Int> = DEFAULT_DISCOVERY_CARDS,
    endpoint: String = "youth_recommend",
    cardSize: Int = 3,
    sourceMixsong: String = "",
    tagId: String = "",
    uInfo: String = "",
    biIndex: String = "0",
    label: String = "",
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val requestsArr = JSONArray()
    for (cid in cards) {
        val sub = buildDiscoverySubRequest(
            cardId = cid,
            id = id,
            clientTime = clientTime,
            sourceMixsong = sourceMixsong,
            tagId = tagId,
            uInfo = uInfo,
            biIndex = biIndex,
            label = label,
        )
        requestsArr.put(
            JSONObject()
                .put("url", sub.fullUrl)
                .put("body", sub.body)
                .put("method", sub.method)
                .put("headers", "")
                .put("module", sub.module)
        )
    }
    val body = JSONObject().put("requests", requestsArr).toString()
    val topParams = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "mid" to id.mid,
        "uuid" to "-",
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "clienttime" to clientTime,
        "token" to id.token,
        "userid" to (id.userid.ifEmpty { "0" }),
    )
    if (endpoint == "youth_recommend") {
        topParams["card_size"] = cardSize.toString()
        topParams["card_rank"] = cards.joinToString(",")
    }
    topParams["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(topParams, body)
    return KugouUpstreamClient.requestJson(
        urlPath = "/card/v1/pxy/$endpoint",
        method = "POST",
        params = topParams,
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-DiscoveryCard-wifi",
        ),
    )
}

/** 概念版发现页单卡片直连（`/discovery/card/single`）。 */
suspend fun KugouApiService.getDiscoveryCardSingle(
    cardId: Int,
    sourceMixsong: String = "",
    tagId: String = "",
    uInfo: String = "",
    pageSize: Int? = null,
    page: Int = 1,
    biIndex: String = "0",
    label: String = "",
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val sub = buildDiscoverySubRequest(
        cardId = cardId,
        id = id,
        clientTime = System.currentTimeMillis() / 1000,
        sourceMixsong = sourceMixsong,
        tagId = tagId,
        uInfo = uInfo,
        pageSize = pageSize,
        page = page,
        biIndex = biIndex,
        label = label,
    )
    return KugouUpstreamClient.requestJson(
        urlPath = sub.path,
        method = sub.method,
        params = sub.signedQuery,
        body = sub.body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-DiscoveryCard-wifi",
        ),
    )
}

/** 发现页：曲风盲盒·随机心动（`/discovery/card/tag`）。 */
suspend fun KugouApiService.getDiscoveryCardTag(
    tagId: String = "",
    sourceMixsong: String = "",
    uInfo: String = "",
): Result<JSONObject> = getDiscoveryCardSingle(3103, sourceMixsong = sourceMixsong, tagId = tagId, uInfo = uInfo)

/** 发现页：频道推荐（`/discovery/card/channel`）。 */
suspend fun KugouApiService.getDiscoveryCardChannel(
    biIndex: String = "0",
    label: String = "",
    uInfo: String = "",
): Result<JSONObject> = getDiscoveryCardSingle(3104, biIndex = biIndex, label = label, uInfo = uInfo)

/** 发现页：长音频推荐卡片（`/discovery/card/longaudio`）。 */
suspend fun KugouApiService.getDiscoveryCardLongAudio(): Result<JSONObject> =
    getDiscoveryCardSingle(3105)

/** 发现页：概念实验室卡片（`/discovery/card/lab`）。 */
suspend fun KugouApiService.getDiscoveryCardLab(): Result<JSONObject> =
    getDiscoveryCardSingle(3106)

/** 概念新歌速递（POST `/newsong/api/v1/recommend/index_v3`，对应 `/newsong/recommend`）。 */
suspend fun KugouApiService.getNewSongRecommend(
    refreshType: Int = 1,
    sinceId: String = "0",
    session: String? = null,
    userType: Int = 0,
    hasCache: Int = 0,
    needSubscribed: Int = 1,
    languageIds: String? = null,
    tagIds: String? = null,
    historyBody: String = "",
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val query = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "mid" to id.mid,
        "uuid" to "-",
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "clienttime" to System.currentTimeMillis() / 1000,
        "plat" to "1070",
        "version" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "from" to "all_tab",
        "apiver" to 3,
        "refresh_type" to refreshType,
        "since_id" to sinceId,
        "user_type" to userType,
        "has_cache" to hasCache,
        "need_subscribed" to needSubscribed,
        "encoding" to 1,
        "area_code" to "1",
    )
    if (id.token.isNotEmpty()) query["token"] = id.token
    if (id.userid.isNotEmpty() && id.userid != "0") query["userid"] = id.userid
    if (!session.isNullOrBlank()) query["session"] = session
    if (!languageIds.isNullOrBlank()) query["language_ids"] = languageIds
    if (!tagIds.isNullOrBlank()) query["tag_ids"] = tagIds
    query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, historyBody)
    return KugouUpstreamClient.requestJson(
        urlPath = "/newsong/api/v1/recommend/index_v3",
        method = "POST",
        params = query,
        body = historyBody,
        contentType = "text/plain; charset=utf-8",
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
    )
}

// ---------- AI 免费听（7 个端点） ----------

private suspend fun aiFreeRequest(
    path: String,
    method: String = "GET",
    uaSuffix: String,
    body: String = "",
    clientTime: Long = System.currentTimeMillis() / 1000,
    extraQuery: Map<String, Any?> = emptyMap(),
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val query = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "mid" to id.mid,
        "uuid" to "-",
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "clienttime" to clientTime,
    )
    extraQuery.forEach { (k, v) -> if (v != null) query[k] = v }
    query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, body)
    return KugouUpstreamClient.requestJson(
        urlPath = path,
        method = method,
        params = query,
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-$uaSuffix",
        ),
    )
}

/** AI 免费听 - 页面配置（`/ai/free/config`）。 */
suspend fun KugouApiService.getAiFreeConfig(): Result<JSONObject> =
    aiFreeRequest("/concepts/v1/ai/free_tab_config", "GET", "FreeTabConfigProtocol")

/** AI 免费听 - 写歌提示文案列表（`/ai/free/copywriting`）。 */
suspend fun KugouApiService.getAiFreeCopywriting(): Result<JSONObject> =
    aiFreeRequest("/concepts/v1/ai/copywriting_list", "GET", "AICopywritingList")

/** AI 免费听 - 场景配置列表（`/ai/free/scene`）。 */
suspend fun KugouApiService.getAiFreeScenes(): Result<JSONObject> =
    aiFreeRequest("/concepts/v1/scene_radio/config", "GET", "GetSceneRadioConfigProtocol")

/** AI 免费听 - 场景电台取歌（`/ai/free/scene/song`，[tagId] 为正整数）。 */
suspend fun KugouApiService.getAiFreeSceneSongs(
    tagId: Int,
    pageSize: Int = 5,
): Result<JSONObject> {
    if (tagId <= 0) {
        return Result.failure(IllegalArgumentException("tagId 必须是正整数；红心/小众Radio 请改用 getAiFreeRadioSongs"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val body = JSONObject()
        .put("recall_type", "song")
        .put("pagesize", pageSize)
        .put("filter_list", JSONArray())
        .toString()
    return aiFreeRequest(
        path = "/concepts/v1/scene/concept_scene_song",
        method = "POST",
        uaSuffix = "GetSceneRadioRecommendProtocol",
        body = body,
        extraQuery = mapOf(
            "tagid" to tagId.toString(),
            "userid" to id.userid.ifEmpty { "0" },
            "token" to id.token,
        ),
    )
}

/** AI 免费听 - 推荐歌曲列表（`/ai/free/recommend`）。 */
suspend fun KugouApiService.getAiFreeRecommendSongs(
    page: Int = 1,
    pageSize: Int = 6,
    source: Int = 2,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val bodyObj = JSONObject()
        .put("page", page)
        .put("pagesize", pageSize)
        .put("source", if (source == 1) 1 else 2)
    if (source != 1) {
        bodyObj.put("userid", id.userid.toLongOrNull() ?: 0L)
        bodyObj.put("apiver", 2)
    }
    return aiFreeRequest(
        path = "/concepts/v1/ai/recommend_song",
        method = "POST",
        uaSuffix = "AIRecommendSong",
        body = bodyObj.toString(),
    )
}

/** AI 免费听 - 旧路由兼容入口（`/ai/recommend/song`）。 */
suspend fun KugouApiService.getAiRecommendSongsLegacy(
    page: Int = 1,
    pageSize: Int = 30,
    source: Int = 2,
): Result<JSONObject> = getAiFreeRecommendSongs(page = page, pageSize = pageSize, source = source)

/**
 * AI 免费听 - 红心Radio / 小众Radio 取歌（`/ai/free/radio/song`）。
 *
 * @param mode `"normal"`=红心Radio，`"small"`=小众Radio
 * @param action `"login"` 首次拉取，`"play"` 切歌补歌
 */
suspend fun KugouApiService.getAiFreeRadioSongs(
    mode: String = "normal",
    action: String = "login",
    remainSongCnt: Int = 0,
    hash: String? = null,
    songId: String? = null,
    playTimeSec: Int? = null,
    curMark: String? = null,
    isOverplay: Boolean = false,
    vipType: Int = 0,
    songPoolId: Int = 0,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val key = KugouUpstreamClient.md5Hex(
        "${KugouUpstreamClient.LITE_APP_ID}${KugouUpstreamClient.ANDROID_LITE_SALT}${KugouUpstreamClient.CONCEPT_CLIENT_VER}$clientTime"
    )
    val bodyObj = JSONObject()
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("appid", KugouUpstreamClient.LITE_APP_ID)
        .put("clienttime", clientTime.toString())
        .put("mid", id.mid)
        .put("action", action)
        .put("recommend_source_locked", 0)
        .put("song_pool_id", songPoolId)
        .put("callerid", 0)
        .put("m_type", 0)
        .put("platform", "android")
        .put("area_code", "1")
        .put("mode", mode)
        .put("playlist_ver", 2)
        .put("vip_type", vipType)
        .put("vip_flags", 0)
        .put("remain_songcnt", remainSongCnt)
        .put("clientver", KugouUpstreamClient.CONCEPT_CLIENT_VER)
        .put("key", key)
        .put("fakem", "ca981cfc583a4c37f28d2d49000013c16a0a")
    if (id.token.isNotEmpty()) bodyObj.put("token", id.token)
    if (!hash.isNullOrBlank()) bodyObj.put("hash", hash.lowercase())
    if (!songId.isNullOrBlank()) bodyObj.put("songid", songId)
    if (playTimeSec != null) bodyObj.put("playtime", playTimeSec)
    if (!curMark.isNullOrBlank()) bodyObj.put("cur_mark", curMark)
    if (isOverplay) bodyObj.put("is_overplay", 1)
    return aiFreeRequest(
        path = "/persnfm.service/v2/personal_recommend",
        method = "POST",
        uaSuffix = "b",
        body = bodyObj.toString(),
        clientTime = clientTime,
    )
}

/**
 * 模拟行为指纹二次验证（`/sidedt`，生成 sid/edt 后提交 `/verify/user/info`）。
 */
suspend fun KugouApiService.submitSimulatedVerify(eventId: String): Result<JSONObject> {
    val sid = KugouUpstreamClient.randomAlnum(24)
    val edt = KugouUpstreamClient.randomAlnum(32)
    return localGetJson(
        "/verify/user/info",
        mapOf(
            "eventid" to eventId,
            "v_type" to "1",
            "verifycode" to "",
            "sid" to sid,
            "edt" to edt,
        ),
        bypassCache = true,
        allowNonOkBizJson = true,
        retryCount = 0,
    )
}

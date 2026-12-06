package yos.music.player.native

import org.json.JSONArray
import org.json.JSONObject

/**
 * 概念版频道、动态、联合会员、听歌排行/历史云同步与组队 VIP 接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/youth/channel/all`、`/youth/channel/detail`、`/youth/channel/similar`、
 *   `/youth/channel/amway`、`/youth/channel/song`、`/youth/channel/song/detail`、`/youth/channel/sub`、
 *   `/youth/dynamic`、`/youth/dynamic/recent`、`/youth/union/vip`、`/youth/user/song`
 * - 直连补充（`.so` 缺失）：`/youth/channel/song/list`、`/youth/listen/level/rank`、
 *   `/youth/listen/rank`、`/youth/listen/rank/total`、`/youth/playhistory/get`、
 *   `/youth/playhistory/upload`、`/user/batch/union/vipinfo`、`/user/batch/union/vipinfo/v1`、
 *   `/team/history`、`/team/join`、`/team/my`、`/team/my/info`、`/team/my/status`、`/team/period/info`
 */

data class YouthPlayHistoryItem(
    val mxid: Long,
    val ot: Long = System.currentTimeMillis() / 1000,
    val pc: Int = 1,
    val op: Int = 1,
)

// ==================== 1. 本地 .so 已内置接口 ====================

/** 概念版 - 获取所有频道列表（GET /youth/channel/all）。 */
suspend fun KugouApiService.getYouthChannels(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/youth/channel/all",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 概念版 - 获取频道详情（GET /youth/channel/detail，多个 global_collection_id 逗号分隔）。 */
suspend fun KugouApiService.getYouthChannelDetail(globalCollectionIds: String): Result<JSONObject> =
    localGetJson("/youth/channel/detail", mapOf("global_collection_id" to globalCollectionIds))

/** 概念版 - 获取相似频道（GET /youth/channel/similar）。 */
suspend fun KugouApiService.getYouthSimilarChannels(
    channelId: String,
    vipType: Int = 0,
): Result<JSONObject> = localGetJson(
    "/youth/channel/similar",
    mapOf("channel_id" to channelId, "vip_type" to vipType.toString()),
)

/** 概念版 - 获取频道安利（GET /youth/channel/amway）。 */
suspend fun KugouApiService.getYouthChannelAmway(globalCollectionId: String): Result<JSONObject> =
    localGetJson("/youth/channel/amway", mapOf("global_collection_id" to globalCollectionId))

/** 概念版 - 获取频道音乐故事歌曲列表（GET /youth/channel/song）。 */
suspend fun KugouApiService.getYouthChannelSongs(
    globalCollectionId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/youth/channel/song",
    mapOf(
        "global_collection_id" to globalCollectionId,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 概念版 - 获取频道音乐故事详情（GET /youth/channel/song/detail）。 */
suspend fun KugouApiService.getYouthChannelSongDetail(
    globalCollectionId: String,
    fileid: String,
): Result<JSONObject> = localGetJson(
    "/youth/channel/song/detail",
    mapOf("global_collection_id" to globalCollectionId, "fileid" to fileid),
)

/** 概念版 - 订阅/取消订阅频道（GET /youth/channel/sub，[subscribe]=true 订阅，false 取消）。 */
suspend fun KugouApiService.subscribeYouthChannel(
    globalCollectionId: String,
    subscribe: Boolean = true,
): Result<JSONObject> = localGetJson(
    "/youth/channel/sub",
    mapOf(
        "global_collection_id" to globalCollectionId,
        "t" to if (subscribe) "1" else "0",
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
)

/** 概念版 - 获取动态（GET /youth/dynamic）。 */
suspend fun KugouApiService.getYouthDynamic(): Result<JSONObject> =
    localGetJson("/youth/dynamic", bypassCache = true, allowNonOkBizJson = true)

/** 概念版 - 获取最常访问动态（GET /youth/dynamic/recent）。 */
suspend fun KugouApiService.getYouthRecentDynamic(): Result<JSONObject> =
    localGetJson("/youth/dynamic/recent", bypassCache = true, allowNonOkBizJson = true)

/** 概念版 - 领取/查询联合 VIP 状态（GET /youth/union/vip）。 */
suspend fun KugouApiService.claimYouthUnionVip(): Result<JSONObject> =
    localGetJson("/youth/union/vip", bypassCache = true, allowNonOkBizJson = true, retryCount = 0)

/** 概念版 - 获取用户公开的音乐（GET /youth/user/song）。 */
suspend fun KugouApiService.getYouthUserPublicSongs(
    userid: String,
    type: Int = 0,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/youth/user/song",
    mapOf(
        "userid" to userid,
        "type" to type.toString(),
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

// ==================== 2. 直连补充（`.so` 缺失） ====================

/** 概念版 - 频道歌单歌曲列表（GET `youth.kugou.com/api/channel/v1/channel_get_song_list`）。 */
suspend fun KugouApiService.getYouthChannelSongList(
    globalCollectionId: String,
    page: Int = 1,
    pageSize: Int = 20,
): Result<JSONObject> = KugouUpstreamClient.requestJson(
    urlPath = "/api/channel/v1/channel_get_song_list",
    method = "GET",
    baseUrl = "https://youth.kugou.com",
    params = mapOf(
        "global_collection_id" to globalCollectionId,
        "pagesize" to pageSize,
        "page" to page,
        "types" to 2,
        "is_filter" to 0,
        "apiver" to 3,
    ),
    signMode = KugouSignMode.ANDROID_LITE,
)

/**
 * 概念版听歌等级榜（全球年榜 `rankType=2` / 省月榜 `3` / 市周榜 `4` + 经验倍率）。
 */
suspend fun KugouApiService.getYouthListenLevelRank(
    rankType: Int = 2,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    if (id.token.isBlank() || id.userid.isBlank() || id.userid == "0") {
        return Result.failure(IllegalStateException("听歌等级榜需要登录态"))
    }
    val clientTimeMs = System.currentTimeMillis().toString()
    val plainPayload = JSONObject()
        .put("token", id.token)
        .put("page", page)
        .put("page_size", pageSize)
        .put("rank_type", rankType)
        .put("busi_type", "concept")
        .put("get_type", 3)
        .toString()
    val aes = KugouUpstreamClient.aesCbcEncryptRandom(plainPayload)
    val p = KugouUpstreamClient.h5ConceptRsaEncryptHex(
        JSONObject().put("clienttime", clientTimeMs).put("key", aes.key).toString()
    )
    val body = JSONObject()
        .put("userid", id.userid)
        .put("p", p)
        .put("params", aes.hex)
        .toString()
    val query = linkedMapOf<String, Any?>(
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "mid" to id.mid,
        "uuid" to "-",
        "dfid" to id.dfid,
        "userid" to id.userid,
        "token" to id.token,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "clienttime" to clientTimeMs,
        "srcappid" to KugouUpstreamClient.SRC_APP_ID,
    )
    query["signature"] = KugouUpstreamClient.signatureWebParams(query, body)
    return KugouUpstreamClient.requestJson(
        urlPath = "/v1/youth/get_rank_list",
        method = "POST",
        baseUrl = "https://userinfoservice.kugou.com",
        params = query,
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-mobileCallProtocol-wifi",
            "x-router" to "userinfoservice.kugou.com",
            "KG-THash" to "26c94b9",
            "KG-Rec" to "1",
            "KG-RC" to "1",
            "KG-RFB" to "0",
            "KG-FAKE" to id.userid,
            "KG-CLIENTTIMEMS" to clientTimeMs,
        ),
    )
}

/** 概念版听歌排行（v3：`type=0` 最近一周榜 / `1` 累计总榜）。 */
suspend fun KugouApiService.getYouthListenRank(type: Int = 0): Result<JSONObject> =
    postYouthListenV3("/v3/get_list", type)

/** 概念版听歌排行总数与三张封面（v3）。 */
suspend fun KugouApiService.getYouthListenRankTotal(): Result<JSONObject> =
    postYouthListenV3("/v3/get_listen_total", 1)

private suspend fun postYouthListenV3(path: String, listType: Int): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    if (id.token.isBlank() || id.userid.isBlank() || id.userid == "0") {
        return Result.failure(IllegalStateException("概念版听歌排行需要登录态"))
    }
    val uid = id.userid.toLongOrNull() ?: 0L
    val clientTime = System.currentTimeMillis() / 1000
    val p = KugouUpstreamClient.rsaRawHex(
        JSONObject().put("clienttime", clientTime).put("token", id.token).toString(),
        lite = true,
    ).uppercase()
    val body = JSONObject()
        .put("userid", uid)
        .put("t_userid", uid)
        .put("p", p)
        .put("area_code", "1")
        .put("list_type", listType)
        .put("cover", 2)
        .put("concept", "1")
        .toString()
    val query = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "mid" to id.mid,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "plat" to 1070,
        "clienttime" to clientTime,
        "uuid" to "-",
    )
    query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, body)
    return KugouUpstreamClient.requestJson(
        urlPath = path,
        method = "POST",
        baseUrl = "https://listenservice.kugou.com",
        params = query,
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-RecentPlayRankProtocol",
            "KG-RC" to "1",
            "KG-Rec" to "1",
            "KG-FAKE" to id.userid,
        ),
    )
}

/** 概念版听歌历史云同步拉取（GET `/playhistory/youth/v1/get_songs`）。 */
suspend fun KugouApiService.getYouthPlayHistory(
    type: Int = 1,
    bp: String? = null,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    if (id.token.isBlank() || id.userid.isBlank() || id.userid == "0") {
        return Result.failure(IllegalStateException("概念版听歌历史拉取需要登录态"))
    }
    val query = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "mid" to id.mid,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "type" to type,
        "clienttime" to System.currentTimeMillis() / 1000,
        "userid" to (id.userid.toLongOrNull() ?: 0L),
        "uuid" to "-",
        "token" to id.token,
    )
    if (!bp.isNullOrBlank()) query["bp"] = bp
    query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, "")
    return KugouUpstreamClient.requestJson(
        urlPath = "/playhistory/youth/v1/get_songs",
        method = "GET",
        params = query,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-HistoryCloudGetSongsProtocol",
        ),
    )
}

/** 概念版听歌历史云同步上传（POST `/playhistory/youth/v1/upload_songs`，自动分批每批最多 100 首）。 */
suspend fun KugouApiService.uploadYouthPlayHistory(
    songs: List<YouthPlayHistoryItem>,
    type: Int = 1,
): Result<JSONObject> {
    if (songs.isEmpty()) return Result.failure(IllegalArgumentException("songs 不能为空"))
    val id = KugouUpstreamClient.currentIdentity()
    if (id.token.isBlank() || id.userid.isBlank() || id.userid == "0") {
        return Result.failure(IllegalStateException("概念版听歌历史上传需要登录态"))
    }
    val uid = id.userid.toLongOrNull() ?: 0L
    var lastResult: Result<JSONObject> = Result.success(JSONObject())
    for (chunk in songs.chunked(100)) {
        val arr = JSONArray()
        chunk.forEach { s ->
            arr.put(
                JSONObject()
                    .put("mxid", s.mxid)
                    .put("ot", s.ot)
                    .put("pc", s.pc)
                    .put("op", s.op)
            )
        }
        val body = JSONObject()
            .put("songs", arr)
            .put("userid", uid)
            .put("token", id.token)
            .put("type", type)
            .toString()
        val query = linkedMapOf<String, Any?>(
            "dfid" to id.dfid,
            "appid" to KugouUpstreamClient.LITE_APP_ID,
            "mid" to id.mid,
            "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
            "clienttime" to System.currentTimeMillis() / 1000,
            "uuid" to "-",
        )
        query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, body)
        lastResult = KugouUpstreamClient.requestJson(
            urlPath = "/playhistory/youth/v1/upload_songs",
            method = "POST",
            params = query,
            body = body,
            signMode = KugouSignMode.NONE,
            clearDefaultParams = true,
            extraHeaders = mapOf(
                "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-HistoryCloudUploadSongsProtocol",
            ),
        )
        if (lastResult.isFailure) return lastResult
        val bodyJson = lastResult.getOrNull()
        if (bodyJson != null && bodyJson.optInt("status", 1) == 0) return lastResult
    }
    return lastResult
}

/** 批量查询概念版会员产品 v2（POST `https://kugouvip.kugou.com/v2/batch_union_vipinfo`）。 */
suspend fun KugouApiService.getBatchUnionVipInfo(
    userIds: List<Long>,
    busiType: String = "concept",
    getType: String = "2",
): Result<JSONObject> {
    val cleanIds = userIds.filter { it > 0 }.distinct().take(20)
    if (cleanIds.isEmpty()) {
        return Result.success(
            JSONObject().put("status", 1).put("error_code", 0).put("data", JSONObject().put("busi_vip", JSONObject()))
        )
    }
    val id = KugouUpstreamClient.currentIdentity()
    val body = JSONObject()
        .put("get_type", getType)
        .put("busi_type", busiType)
        .put("useridlist", JSONArray(cleanIds))
        .put("clientappid", KugouUpstreamClient.LITE_APP_ID)
    if ((id.userid.toLongOrNull() ?: 0L) > 0L) body.put("kugouid", id.userid)
    if (id.token.isNotEmpty()) body.put("clienttoken", id.token)
    return KugouUpstreamClient.requestJson(
        urlPath = "/v2/batch_union_vipinfo",
        method = "POST",
        baseUrl = "https://kugouvip.kugou.com",
        body = body.toString(),
        signMode = KugouSignMode.ANDROID_LITE,
    )
}

/** 概念版会员结构查询 v1（含 `svip_level`/`svip_score`，POST `/kugouvip/v1/batch_union_vipinfo`）。 */
suspend fun KugouApiService.getBatchUnionVipInfoV1(
    userIds: List<Long> = emptyList(),
    productType: String = "svip",
    busiType: String = "concept",
    getType: Int = 3,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val selfId = id.userid.toLongOrNull() ?: 0L
    val cleanIds = (if (userIds.isEmpty() && selfId > 0L) listOf(selfId) else userIds)
        .filter { it > 0 }.distinct().take(20)
    if (cleanIds.isEmpty()) {
        return Result.failure(IllegalArgumentException("useridlist 为空"))
    }
    val body = JSONObject()
        .put("product_type", productType)
        .put("busi_type", busiType)
        .put("useridlist", JSONArray(cleanIds))
        .put("get_type", getType)
        .toString()
    val query = linkedMapOf<String, Any?>(
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.CONCEPT_CLIENT_VER,
        "mid" to id.mid,
        "uuid" to "-",
        "dfid" to id.dfid,
        "kugouid" to id.userid,
        "clienttoken" to id.token,
        "clientappid" to KugouUpstreamClient.LITE_APP_ID,
        "srcappid" to KugouUpstreamClient.SRC_APP_ID,
        "clienttime" to System.currentTimeMillis() / 1000,
    )
    query["signature"] = KugouUpstreamClient.signatureConceptAndroidParams(query, body)
    return KugouUpstreamClient.requestJson(
        urlPath = "/kugouvip/v1/batch_union_vipinfo",
        method = "POST",
        params = query,
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android16-1070-${KugouUpstreamClient.CONCEPT_CLIENT_VER}-130-0-mobileCallProtocol-wifi",
            "KG-FAKE" to id.userid,
        ),
    )
}

// ---------- 组队领取 VIP 活动（6 个直连端点） ----------

private fun buildH5TeamToken(rawToken: String): String =
    "h5" + KugouUpstreamClient.rsaRawHex("moc.uoguk.59::$rawToken", lite = true).uppercase()

private suspend fun teamRequest(
    path: String,
    method: String = "GET",
    extraQuery: Map<String, Any?> = emptyMap(),
    bodyJson: String = "",
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val query = linkedMapOf<String, Any?>(
        "srcappid" to KugouUpstreamClient.SRC_APP_ID,
        "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
        "clienttime" to System.currentTimeMillis(),
        "mid" to id.mid,
        "uuid" to "-",
        "dfid" to id.dfid,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "userid" to (id.userid.toLongOrNull() ?: 0L),
        "token" to buildH5TeamToken(id.token),
    )
    extraQuery.forEach { (k, v) -> if (v != null) query[k] = v }
    query["signature"] = KugouUpstreamClient.signatureWebParams(query, bodyJson)
    return KugouUpstreamClient.requestJson(
        urlPath = path,
        method = method,
        params = query,
        body = bodyJson,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
    )
}

/** 获取本期组队领 VIP 活动信息（`/team/period/info`）。 */
suspend fun KugouApiService.getVipTeamPeriodInfo(): Result<JSONObject> =
    teamRequest("/youth/v1/ut/get_period_info")

/** 获取用户组队状态（`/team/my/status`）。 */
suspend fun KugouApiService.getVipTeamMyStatus(periodId: String): Result<JSONObject> =
    teamRequest("/youth/v1/ut/get_user_status", extraQuery = mapOf("period_id" to periodId))

/** 获取用户自己的队伍信息（`/team/my/info`）。 */
suspend fun KugouApiService.getVipTeamMyInfo(periodId: String): Result<JSONObject> =
    teamRequest("/youth/v1/ut/get_my_team_info", extraQuery = mapOf("period_id" to periodId))

/** 创建自己的组队队伍（`/team/my`）。 */
suspend fun KugouApiService.createVipTeam(periodId: String): Result<JSONObject> =
    teamRequest(
        path = "/youth/v1/ut/create_team",
        method = "POST",
        bodyJson = JSONObject().put("period_id", periodId).toString(),
    )

/** 加入组队队伍（`/team/join`）。 */
suspend fun KugouApiService.joinVipTeam(teamCode: String): Result<JSONObject> =
    teamRequest(
        path = "/youth/v1/ut/join_team",
        method = "POST",
        bodyJson = JSONObject().put("team_code", teamCode).toString(),
    )

/** 获取历史组队记录（`/team/history`）。 */
suspend fun KugouApiService.getVipTeamHistory(
    page: Int = 1,
    pageSize: Int = 10,
): Result<JSONObject> =
    teamRequest(
        path = "/youth/v1/ut/get_team_record",
        extraQuery = mapOf("page" to page, "page_size" to pageSize),
    )

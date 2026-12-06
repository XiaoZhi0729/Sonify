package yos.music.player.native

import org.json.JSONObject

/**
 * 场景音乐、有声听书、曲谱、耳机与汽车音效接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置（27 个）：
 *   `/scene/lists`、`/scene/lists/v2`、`/scene/module`、`/scene/module/info`、`/scene/music`、
 *   `/scene/audio/list`、`/scene/collection/list`、`/scene/video/list`、
 *   `/longaudio/tag/list`、`/longaudio/album/list`、`/longaudio/album/detail`、
 *   `/longaudio/album/audios`、`/longaudio/daily/recommend`、`/longaudio/week/recommend`、
 *   `/longaudio/rank/recommend`、`/longaudio/vip/recommend`、
 *   `/sheet/explore`、`/sheet/rank`、`/sheet/tags`、`/sheet/detail`、`/sheet/song`、`/sheet/collection`、
 *   `/effects/brand`、`/effects/brand/detail`、`/effects/match`、`/effects/artist`、`/get/model`
 * - 直连补充（`.so` 缺失，4 个）：
 *   `/longaudio/search`、`/effects/car/brand`、`/effects/car/brand/lists`、`/get/mode/info`
 */

// ==================== 1. 场景音乐（.so 已内置） ====================

/** 获取场景音乐首页列表（GET /scene/lists）。 */
suspend fun KugouApiService.getSceneLists(): Result<JSONObject> =
    localGetJson("/scene/lists")

/** 获取场景音乐列表 v2（GET /scene/lists/v2，sort: rec/hot/new）。 */
suspend fun KugouApiService.getSceneListsV2(
    sceneId: String,
    sort: String = "rec",
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/scene/lists/v2",
    mapOf(
        "id" to sceneId,
        "sort" to sort,
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 获取场景音乐模块详情（GET /scene/module）。 */
suspend fun KugouApiService.getSceneModule(sceneId: String): Result<JSONObject> =
    localGetJson("/scene/module", mapOf("id" to sceneId))

/** 获取场景音乐模块 Tag 信息（GET /scene/module/info）。 */
suspend fun KugouApiService.getSceneModuleInfo(
    sceneId: String,
    moduleId: String,
): Result<JSONObject> = localGetJson(
    "/scene/module/info",
    mapOf("id" to sceneId, "module_id" to moduleId),
)

/** 获取场景推荐音乐（GET /scene/music）。 */
suspend fun KugouApiService.getSceneMusic(
    sceneId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/scene/music",
    mapOf("id" to sceneId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取场景音乐音频列表（GET /scene/audio/list）。 */
suspend fun KugouApiService.getSceneAudioList(
    sceneId: String,
    moduleId: String,
    tag: String = "",
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/scene/audio/list",
    buildMap {
        put("id", sceneId)
        put("module_id", moduleId)
        if (tag.isNotEmpty()) put("tag", tag)
        put("page", page.toString())
        put("pagesize", pageSize.toString())
    },
)

/** 获取场景音乐歌单列表（GET /scene/collection/list）。 */
suspend fun KugouApiService.getSceneCollectionList(
    tagId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/scene/collection/list",
    mapOf("tag_id" to tagId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取场景音乐视频列表（GET /scene/video/list）。 */
suspend fun KugouApiService.getSceneVideoList(
    tagId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/scene/video/list",
    mapOf("tag_id" to tagId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

// ==================== 2. 长音频 / 听书（.so 8 个 + 直连 1 个） ====================

/** 获取听书分类标签树（GET /longaudio/tag/list）。 */
suspend fun KugouApiService.getLongAudioTags(): Result<JSONObject> =
    localGetJson("/longaudio/tag/list")

/** 获取听书免费/分类专辑列表（GET /longaudio/album/list）。 */
suspend fun KugouApiService.getLongAudioAlbumList(
    tagId: Int = 906,
    gender: Int = 0,
    status: Int = 0,
    sort: Int = 0,
    page: Int = 1,
    pageSize: Int = 20,
): Result<JSONObject> = localGetJson(
    "/longaudio/album/list",
    mapOf(
        "tag_id" to tagId.toString(),
        "gender" to gender.toString(),
        "status" to status.toString(),
        "sort" to sort.toString(),
        "page" to page.toString(),
        "page_size" to pageSize.toString(),
    ),
)

/** 获取听书专辑详情（GET /longaudio/album/detail，多个 albumId 逗号分隔）。 */
suspend fun KugouApiService.getLongAudioAlbumDetail(albumIds: String): Result<JSONObject> =
    localGetJson("/longaudio/album/detail", mapOf("album_id" to albumIds))

/** 获取听书专辑音频章节列表（GET /longaudio/album/audios）。 */
suspend fun KugouApiService.getLongAudioAlbumAudios(
    albumId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/longaudio/album/audios",
    mapOf("album_id" to albumId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取听书每日推荐（GET /longaudio/daily/recommend）。 */
suspend fun KugouApiService.getLongAudioDailyRecommend(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/longaudio/daily/recommend",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取听书每周新书推荐（GET /longaudio/week/recommend）。 */
suspend fun KugouApiService.getLongAudioWeekRecommend(): Result<JSONObject> =
    localGetJson("/longaudio/week/recommend")

/** 获取听书排行榜推荐（GET /longaudio/rank/recommend）。 */
suspend fun KugouApiService.getLongAudioRankRecommend(): Result<JSONObject> =
    localGetJson("/longaudio/rank/recommend")

/** 获取听书 VIP 精选推荐（GET /longaudio/vip/recommend）。 */
suspend fun KugouApiService.getLongAudioVipRecommend(): Result<JSONObject> =
    localGetJson("/longaudio/vip/recommend")

/** 听书搜索（直连标准版综合搜索 `/complexsearch/v4/search/song`，对应 `/longaudio/search`）。 */
suspend fun KugouApiService.searchLongAudio(
    keyword: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    return KugouUpstreamClient.requestJson(
        urlPath = "/complexsearch/v4/search/song",
        method = "GET",
        params = mapOf(
            "area_code" to 1,
            "albumhide" to 1,
            "com_user_type" to 0,
            "privilegefilter" to 0,
            "dopicfull" to 1,
            "filter" to 12,
            "platform" to "AndroidFilter",
            "tag" to "em",
            "recver" to 2,
            "iscorrection" to 1,
            "search_ability" to 223,
            "sec_aggre" to 1,
            "sec_aggre_bitmap" to 0,
            "mode_ability" to 1,
            "nocollect" to 1,
            "user_type" to 0,
            "userid" to id.userid.ifEmpty { "0" },
            "keyword" to keyword,
            "page" to page.coerceAtLeast(1),
            "pagesize" to pageSize.coerceAtLeast(1),
            "clientver" to 20789,
        ),
        signMode = KugouSignMode.ANDROID_STANDARD,
    )
}

// ==================== 3. 曲谱（.so 已内置 6 个） ====================

/** 获取曲谱广场推荐（GET /sheet/explore）。 */
suspend fun KugouApiService.exploreSheets(
    instruments: Int = 1,
    level: Int = 0,
    tagId: Int = 0,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/sheet/explore",
    mapOf(
        "instruments" to instruments.toString(),
        "level" to level.toString(),
        "tagid" to tagId.toString(),
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 获取曲谱排行榜（GET /sheet/rank）。 */
suspend fun KugouApiService.getSheetRank(
    instruments: Int = 1,
    level: Int = 0,
    tagId: Int = 0,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/sheet/rank",
    mapOf(
        "instruments" to instruments.toString(),
        "level" to level.toString(),
        "tagid" to tagId.toString(),
        "page" to page.toString(),
        "pagesize" to pageSize.toString(),
    ),
)

/** 获取曲谱标签列表（GET /sheet/tags）。 */
suspend fun KugouApiService.getSheetTags(): Result<JSONObject> =
    localGetJson("/sheet/tags")

/** 获取曲谱详情（GET /sheet/detail）。 */
suspend fun KugouApiService.getSheetDetail(id: String): Result<JSONObject> =
    localGetJson("/sheet/detail", mapOf("id" to id))

/** 获取单曲关联曲谱（GET /sheet/song）。 */
suspend fun KugouApiService.getSongSheets(
    albumAudioId: String,
    instruments: Int = 1,
    level: Int = 0,
): Result<JSONObject> = localGetJson(
    "/sheet/song",
    mapOf(
        "album_audio_id" to albumAudioId,
        "instruments" to instruments.toString(),
        "level" to level.toString(),
    ),
)

/** 获取曲谱广场首页合集配置（GET /sheet/collection）。 */
suspend fun KugouApiService.getSheetCollection(position: Int = 2): Result<JSONObject> =
    localGetJson("/sheet/collection", mapOf("position" to position.toString()))

// ==================== 4. 音效与设备适配（.so 5 个 + 直连 3 个） ====================

/** 获取耳机品牌列表（GET /effects/brand）。 */
suspend fun KugouApiService.getEffectsBrands(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/effects/brand",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取耳机品牌下型号与音效列表（GET /effects/brand/detail）。 */
suspend fun KugouApiService.getEffectsBrandDetail(
    brandId: String,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/effects/brand/detail",
    mapOf("brand_id" to brandId, "page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取通用耳机音效匹配（GET /effects/match）。 */
suspend fun KugouApiService.getEffectsMatch(): Result<JSONObject> =
    localGetJson("/effects/match")

/** 获取明星音效列表（GET /effects/artist）。 */
suspend fun KugouApiService.getEffectsArtist(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/effects/artist",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
)

/** 获取社区音效列表（GET /get/model）。 */
suspend fun KugouApiService.getCommunitySoundModels(
    page: Int = 1,
    pageSize: Int = 30,
    sort: Int = 2,
): Result<JSONObject> = localGetJson(
    "/get/model",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString(), "sort" to sort.toString()),
)

/** 获取汽车音效品牌列表（直连 `mobilecdngz.kugou.com/api/v5/car_sound/get_brand`，对应 `/effects/car/brand`）。 */
suspend fun KugouApiService.getEffectsCarBrands(): Result<JSONObject> =
    KugouUpstreamClient.requestJson(
        urlPath = "/api/v5/car_sound/get_brand",
        method = "GET",
        baseUrl = "http://mobilecdngz.kugou.com",
        signMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams = true,
    )

/** 获取汽车品牌车型音效列表（直连 `mobilecdngz.kugou.com/api/v3/sound/list`，对应 `/effects/car/brand/lists`）。 */
suspend fun KugouApiService.getEffectsCarBrandLists(
    relId: Int = 0,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = KugouUpstreamClient.requestJson(
    urlPath = "/api/v3/sound/list",
    method = "GET",
    baseUrl = "http://mobilecdngz.kugou.com",
    params = mapOf(
        "plat" to 2,
        "version" to 12460,
        "apiver" to 2,
        "sort" to 1,
        "pagesize" to pageSize,
        "page" to page,
        "classify" to 5,
        "rel_id" to relId,
    ),
    signMode = KugouSignMode.ANDROID_LITE,
    clearDefaultParams = true,
)

/** 获取耳机型号音效详情（直连 `mobileservice.kugou.com/api/v5/earphone/get_model_info`，对应 `/get/mode/info`）。 */
suspend fun KugouApiService.getSoundModelInfo(
    modelId: Long,
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = KugouUpstreamClient.requestJson(
    urlPath = "/api/v5/earphone/get_model_info",
    method = "GET",
    baseUrl = "http://mobileservice.kugou.com",
    params = mapOf(
        "model_id" to modelId,
        "req_src" to "collection",
        "earphone_vip" to 1,
        "sound_ver" to 2,
        "key" to KugouUpstreamClient.signParamsKey(System.currentTimeMillis().toString(), lite = true),
        "page" to page,
        "pagesize" to pageSize,
    ),
    signMode = KugouSignMode.ANDROID_LITE,
)

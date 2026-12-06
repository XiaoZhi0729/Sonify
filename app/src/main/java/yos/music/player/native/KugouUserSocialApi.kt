package yos.music.player.native

import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 用户资产、听歌历史、资料与社交接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/user/history`、`/user/listen`、`/user/purchased/albums`、
 *   `/user/purchased/songs`、`/user/video/collect`、`/user/video/love`、`/user/follow/message`
 * - 直连补充（`.so` 缺失）：`/user/update`、`/user/update/avatar`、`/user/follow/add`、
 *   `/user/follow/del`、`/user/fans`、`/user/friends`、`/user/visitors`、`/user/preference`、
 *   `/user/preference/update`、`/user/verify`、`/user/info`、`/user/follow/chat`
 * - 桥接已有直连实现：`/blacklist`、`/blacklist/list`（委托给 [KugouBlacklistApi]）
 */

// ==================== 1. 本地 .so 已内置接口 ====================

/** 获取用户最近听歌历史（GET /user/history，可选增量断点 [bp]）。 */
suspend fun KugouApiService.getUserHistory(bp: String? = null): Result<JSONObject> =
    localGetJson(
        "/user/history",
        buildMap { if (!bp.isNullOrBlank()) put("bp", bp) },
        bypassCache = true,
        allowNonOkBizJson = true,
    )

/** 获取用户听歌历史排行（GET /user/listen，[type]=0 周榜 / 1 总榜）。 */
suspend fun KugouApiService.getUserListenRank(type: Int = 0): Result<JSONObject> =
    localGetJson(
        "/user/listen",
        mapOf("type" to type.toString()),
        bypassCache = true,
        allowNonOkBizJson = true,
    )

/** 获取用户已购专辑（GET /user/purchased/albums）。 */
suspend fun KugouApiService.getPurchasedAlbums(
    page: Int = 1,
    pageSize: Int = 15,
): Result<JSONObject> = localGetJson(
    "/user/purchased/albums",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 获取用户已购单曲（GET /user/purchased/songs）。 */
suspend fun KugouApiService.getPurchasedSongs(
    page: Int = 1,
    pageSize: Int = 50,
): Result<JSONObject> = localGetJson(
    "/user/purchased/songs",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 获取用户收藏的视频（GET /user/video/collect）。 */
suspend fun KugouApiService.getUserCollectedVideos(
    page: Int = 1,
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/user/video/collect",
    mapOf("page" to page.toString(), "pagesize" to pageSize.toString()),
    bypassCache = true,
    allowNonOkBizJson = true,
)

/** 获取用户喜欢的视频（GET /user/video/love）。 */
suspend fun KugouApiService.getUserLovedVideos(pageSize: Int = 30): Result<JSONObject> =
    localGetJson(
        "/user/video/love",
        mapOf("pagesize" to pageSize.toString()),
        bypassCache = true,
        allowNonOkBizJson = true,
    )

/**
 * 获取私信会话历史（GET /user/follow/message）。
 *
 * [tag] 与 [targetUserId] 二选一；传 [targetUserId] 时由服务端拼装 `chat:<target>_<self>`。
 */
suspend fun KugouApiService.getFollowMessages(
    targetUserId: String? = null,
    tag: String? = null,
    maxId: String = "0",
    pageSize: Int = 30,
): Result<JSONObject> = localGetJson(
    "/user/follow/message",
    buildMap {
        if (!tag.isNullOrBlank()) put("tag", tag)
        if (!targetUserId.isNullOrBlank()) put("id", targetUserId)
        put("maxid", maxId)
        put("pagesize", pageSize.toString())
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    redactLog = true,
)

// ==================== 2. 直连补充：资料、社交、偏好、黑名单 ====================

/** 获取用户详细信息（`relation.user.kugou.com/v1/get_my_userinfo`）。 */
suspend fun KugouApiService.getUserInfo(): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis()
    val p = KugouUpstreamClient.rsaRawHex(
        JSONObject().put("clienttime", clientTime).put("token", id.token).toString(),
        lite = true,
    ).uppercase()
    val body = JSONObject()
        .put("p", p)
        .put("appid", KugouUpstreamClient.LITE_APP_ID)
        .put("mid", id.mid)
        .put("clientver", KugouUpstreamClient.LITE_CLIENT_VER)
        .put("source", 0)
        .put("clienttime", clientTime)
        .put("uuid", "-")
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = "/v1/get_my_userinfo",
        method = "POST",
        baseUrl = "http://relation.user.kugou.com",
        body = body,
        extraHeaders = mapOf("Host" to "relation.user.kugou.com"),
    )
}

/** 获取用户 Auth（`trackercdngz.kugou.com` 经网关 `/v1/user_verify`）。 */
suspend fun KugouApiService.getUserVerifyAuth(): Result<JSONObject> =
    KugouUpstreamClient.requestJson(
        urlPath = "/v1/user_verify",
        method = "GET",
        baseUrl = "http://gateway.kugou.com",
        params = mapOf("module_id" to 51),
        signMode = KugouSignMode.ANDROID_LITE,
        extraHeaders = mapOf("x-router" to "trackercdngz.kugou.com"),
    )

/**
 * 修改个人资料（`http://update.user.kugou.com/v1/update_userinfo`）。
 *
 * `fields` 支持：`nickname`、`sex`、`birthday`、`photo`、`province`、`city`、`memo`、`signature`、`tags`。
 * 其中 `signature`/`tags`/`birthday` 允许传空字符串清空。
 */
suspend fun KugouApiService.updateUserProfile(fields: Map<String, String?>): Result<JSONObject> {
    val allowed = setOf("nickname", "sex", "birthday", "photo", "province", "city", "memo", "signature", "tags")
    val nullable = setOf("signature", "tags", "birthday")
    val dataObj = JSONObject()
    for (k in allowed) {
        val v = fields[k] ?: continue
        if (v.isEmpty() && k !in nullable) continue
        dataObj.put(k, v)
    }
    if (dataObj.length() == 0) {
        return Result.failure(IllegalArgumentException("至少需要提供一个待修改字段"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val p = KugouUpstreamClient.rsaRawHex(
        """{"clienttime":$clientTime,"token":${JSONObject.quote(id.token)}}""",
        lite = true,
    ).uppercase()
    val body = JSONObject()
        .put("clienttime", clientTime)
        .put("appid", KugouUpstreamClient.LITE_APP_ID.toInt())
        .put("clientver", KugouUpstreamClient.LITE_CLIENT_VER.toInt())
        .put("mid", id.mid)
        .put("uuid", "-")
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        .put("p", p)
        .put("data", dataObj)
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = "/v1/update_userinfo",
        method = "POST",
        baseUrl = "http://update.user.kugou.com",
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
    )
}

/**
 * 修改用户头像（先 multipart 上传到图床，再写入 `photo` 字段）。
 */
suspend fun KugouApiService.updateUserAvatar(
    imageBytes: ByteArray,
    fileName: String = "avatar.jpg",
): Result<JSONObject> {
    if (!isSupportedImageBytes(imageBytes)) {
        return Result.failure(IllegalArgumentException("图片数据无效（需为 JPEG/PNG/GIF/BMP/WEBP）"))
    }
    val ymd = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val md5 = KugouUpstreamClient.md5Hex("${ymd}hewry678WEK23D")
    val uploadRes = KugouUpstreamClient.postMultipartFile(
        url = "http://imgphp.kugou.com/imageupload/post.php",
        fieldName = "file",
        fileName = fileName,
        bytes = imageBytes,
        extraFormFields = mapOf("type" to "kugouicon", "md5" to md5),
    ).getOrElse { return Result.failure(it) }

    val uploadedName = uploadRes.optJSONArray("FileName")?.optString(0).orEmpty()
        .ifEmpty { uploadRes.optString("FileName") }
    if (!uploadRes.optBoolean("IsSuccess", false) || uploadedName.isEmpty()) {
        val msg = uploadRes.optJSONArray("Message")?.optString(0) ?: "图床上传失败"
        return Result.failure(IOException(msg))
    }
    return updateUserProfile(mapOf("photo" to uploadedName)).map { res ->
        res.put("photo", uploadedName)
        res.put("pic", "http://c1.kgimg.com/v2/kugouicon/$uploadedName")
        res
    }
}

/** 获取用户粉丝列表（POST `relationuser.kugou.com/v2/fans_list`）。 */
suspend fun KugouApiService.getUserFans(): Result<JSONObject> =
    postRelationList("/v2/fans_list")

/** 获取用户好友列表（POST `relationuser.kugou.com/v1/friends_list`）。 */
suspend fun KugouApiService.getUserFriends(): Result<JSONObject> =
    postRelationList("/v1/friends_list")

private suspend fun postRelationList(path: String): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val p = KugouUpstreamClient.rsaRawHex(
        """{"clienttime":$clientTime,"token":${JSONObject.quote(id.token)}}""",
        lite = true,
    ).uppercase()
    val body = JSONObject()
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("dfid", id.dfid)
        .put("plat", 1)
        .put("nickimg", 1)
        .put("appid", KugouUpstreamClient.LITE_APP_ID.toInt())
        .put("clientver", KugouUpstreamClient.LITE_CLIENT_VER.toInt())
        .put("mid", id.mid)
        .put("clienttime", clientTime)
        .put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        .put("p", p)
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = path,
        method = "POST",
        baseUrl = "https://relationuser.kugou.com",
        params = mapOf("dfid" to id.dfid),
        body = body,
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
    )
}

/** 关注用户（`relation.user.kugou.com` 经网关 `/v2/follow`）。 */
suspend fun KugouApiService.followUser(
    targetUserId: Long,
    source: Int = 0,
): Result<JSONObject> = postFollowAction(
    path = "/v2/follow",
    router = "relation.user.kugou.com",
    targetUserId = targetUserId,
    source = source,
)

/** 取消关注用户（`relationuser.kugou.com` 经网关 `/v1/unfollow`）。 */
suspend fun KugouApiService.unfollowUser(
    targetUserId: Long,
    source: Int = 0,
): Result<JSONObject> = postFollowAction(
    path = "/v1/unfollow",
    router = "relationuser.kugou.com",
    targetUserId = targetUserId,
    source = source,
)

private suspend fun postFollowAction(
    path: String,
    router: String,
    targetUserId: Long,
    source: Int,
): Result<JSONObject> {
    if (targetUserId <= 0L) {
        return Result.failure(IllegalArgumentException("缺少目标用户 tuid"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val p = KugouUpstreamClient.rsaRawHex(
        """{"clienttime":$clientTime,"token":${JSONObject.quote(id.token)},"t_userid":$targetUserId}""",
        lite = true,
    ).uppercase()
    val body = JSONObject()
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("source", source)
        .put("clienttime", clientTime)
        .put("mid", id.mid)
        .put("key", KugouUpstreamClient.signParamsKey(clientTime.toString(), lite = true))
        .put("dfid", id.dfid)
        .put("clientver", KugouUpstreamClient.LITE_CLIENT_VER.toInt())
        .put("appid", KugouUpstreamClient.LITE_APP_ID.toInt())
        .put("p", p)
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = path,
        method = "POST",
        params = mapOf("dfid" to id.dfid),
        body = body,
        contentType = "text/plain; charset=ISO-8859-1",
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "x-router" to router,
            "User-Agent" to "Android15-AndroidPhone-${KugouUpstreamClient.LITE_CLIENT_VER}-201-0-User-wifi",
            "KG-FAKE" to id.userid,
            "KG-FAKE-TYPE" to "0,0",
            "KG-FAKE-SUBTYPE" to "0,0",
            "KG-RFB" to "0",
        ),
    )
}

/** 获取访客列表（POST `http://usercenter.kugou.com/v2/get_visitors`）。 */
suspend fun KugouApiService.getUserVisitors(
    targetUserId: Long? = null,
    page: Int = 1,
    busiType: String? = null,
): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val selfUid = id.userid.toLongOrNull() ?: 0L
    val tUid = targetUserId ?: selfUid
    val clientTime = System.currentTimeMillis() / 1000
    val clientVer = "10672"
    val p = KugouUpstreamClient.rsaRawHex(
        """{"clienttime":$clientTime,"token":${JSONObject.quote(id.token)},"t_userid":$tUid}""",
        lite = true,
    ).uppercase()
    val dataObj = JSONObject()
        .put("userid", selfUid)
        .put("t_userid", tUid)
        .put("p", p)
        .put("page", page)
    if (!busiType.isNullOrBlank()) dataObj.put("busi_type", busiType)
    val bodyStr = dataObj.toString()
    val query = linkedMapOf<String, Any?>(
        "dfid" to id.dfid,
        "plat" to "1",
        "clienttime" to clientTime.toString(),
        "mid" to id.mid,
        "uuid" to "-",
        "clientver" to clientVer,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
    )
    query["signature"] = KugouUpstreamClient.signatureAndroidParams(query, bodyStr, lite = true)
    return KugouUpstreamClient.requestJson(
        urlPath = "/v2/get_visitors",
        method = "POST",
        baseUrl = "http://usercenter.kugou.com",
        params = query,
        body = bodyStr,
        contentType = "text/plain; charset=ISO-8859-1",
        signMode = KugouSignMode.NONE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android15-1070-$clientVer-201-0-User-wifi",
            "KG-RC" to "1",
            "KG-Rec" to "1",
            "KG-THash" to "3980f3c",
        ),
    )
}

/** 获取用户听歌偏好设置（`/userpreferservice/v1/get_user_conf`）。 */
suspend fun KugouApiService.getUserPreference(): Result<JSONObject> {
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val strG2 = KugouUpstreamClient.randomAlnum(16, lowerOnly = true)
    val p = KugouUpstreamClient.rsaPkcs1Hex(
        JSONObject().put("key", strG2).put("clienttime", clientTime.toString()).toString(),
        lite = true,
    )
    val encryptedParams = KugouUpstreamClient.aesCbcEncryptRandom(
        JSONObject().put("token", id.token).toString(),
        fixedKey = strG2,
    ).hex
    val body = JSONObject()
        .put("plat", 1)
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("p", p)
        .put("params", encryptedParams)
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = "/userpreferservice/v1/get_user_conf",
        method = "POST",
        params = mapOf(
            "appid" to KugouUpstreamClient.LITE_APP_ID,
            "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
            "clienttime" to clientTime,
            "mid" to id.mid,
            "dfid" to id.dfid,
            "uuid" to "-",
        ),
        body = body,
        signMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android15-1070-${KugouUpstreamClient.LITE_CLIENT_VER}-201-0-get_user_conf-wifi",
            "KG-Rec" to "1",
            "KG-RC" to "1",
        ),
    )
}

/** 更新用户听歌偏好设置（`/userpreferservice/v1/update_user_conf`）。 */
suspend fun KugouApiService.updateUserPreference(fields: Map<String, Any?>): Result<JSONObject> {
    val allowed = listOf(
        "mode", "gender", "age", "lang", "style", "song_lang",
        "stylerec_taglist", "wish_taglist", "inactive_taglist", "inactive_singerlist",
    )
    val dataObj = JSONObject()
    for (k in allowed) {
        val v = fields[k] ?: continue
        dataObj.put(k, v.toString())
    }
    if (dataObj.length() == 0) {
        return Result.failure(IllegalArgumentException("至少需要提供一个偏好字段"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val clientTime = System.currentTimeMillis() / 1000
    val strG2 = KugouUpstreamClient.randomAlnum(16, lowerOnly = true)
    val p = KugouUpstreamClient.rsaPkcs1Hex(
        JSONObject().put("key", strG2).put("clienttime", clientTime.toString()).toString(),
        lite = true,
    )
    val encryptedParams = KugouUpstreamClient.aesCbcEncryptRandom(
        JSONObject().put("token", id.token).toString(),
        fixedKey = strG2,
    ).hex
    val body = JSONObject()
        .put("plat", 1)
        .put("userid", id.userid.toLongOrNull() ?: 0L)
        .put("p", p)
        .put("data", dataObj)
        .put("params", encryptedParams)
        .toString()
    return KugouUpstreamClient.requestJson(
        urlPath = "/userpreferservice/v1/update_user_conf",
        method = "POST",
        params = mapOf(
            "appid" to KugouUpstreamClient.LITE_APP_ID,
            "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
            "clienttime" to clientTime,
            "mid" to id.mid,
            "dfid" to id.dfid,
            "uuid" to "-",
        ),
        body = body,
        signMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams = true,
        extraHeaders = mapOf(
            "User-Agent" to "Android15-1070-${KugouUpstreamClient.LITE_CLIENT_VER}-201-0-update_user_conf-wifi",
            "KG-Rec" to "1",
            "KG-RC" to "1",
        ),
    )
}

/**
 * 发送私信（`msg.mobile.kugou.com` 经网关 `/v1/chat/send`，对应 `/user/follow/chat`）。
 *
 * 支持文本 (`msgtype=201`)、已有 BSS URL 图片 (`msgtype=202`)、本地字节图片自动上传 BSS (`imageBytes != null`)、表情 (`msgtype=205`)。
 */
suspend fun KugouApiService.sendFollowChat(
    targetUserId: Long? = null,
    tag: String? = null,
    alert: String = "",
    msgType: Int = 201,
    nickname: String = "",
    imageUrl: String? = null,
    imageBytes: ByteArray? = null,
    extendName: String = "jpg",
    isOriginal: Boolean = false,
    thumbUrl: String? = null,
    source: Int = 0,
    groupId: Long? = null,
): Result<JSONObject> {
    if (tag.isNullOrBlank() && (targetUserId == null || targetUserId <= 0L)) {
        return Result.failure(IllegalArgumentException("targetUserId 与 tag 至少需要传一个"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val messageObj = JSONObject()
        .put("msgtype", msgType)
        .put("alert", alert)
        .put("nickname", nickname)
        .put("source", source)
        .put("follow_source", 0)
        .put("nt", "")
    if (groupId != null) messageObj.put("groupid", groupId)

    when (msgType) {
        201 -> if (alert.isEmpty()) return Result.failure(IllegalArgumentException("文本消息缺少 alert 内容"))
        202 -> {
            if (alert.isEmpty()) messageObj.put("alert", "[图片]")
            val resolvedUrl = if (!imageUrl.isNullOrBlank()) {
                imageUrl
            } else {
                val bytes = imageBytes ?: return Result.failure(IllegalArgumentException("图片消息需要提供 imageUrl 或 imageBytes"))
                uploadChatImageToBss(bytes, extendName, isOriginal, id)
                    .getOrElse { return Result.failure(it) }
            }
            messageObj.put("url", resolvedUrl)
            messageObj.put("isOriginal", isOriginal)
        }
        205 -> {
            if (alert.isEmpty()) messageObj.put("alert", "[表情]")
            if (imageUrl.isNullOrBlank() || thumbUrl.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("表情消息需要提供 imageUrl 与 thumbUrl"))
            }
            messageObj.put("url", imageUrl)
            messageObj.put("thumbUrl", thumbUrl)
        }
        else -> {
            if (!imageUrl.isNullOrBlank()) messageObj.put("url", imageUrl)
            if (!thumbUrl.isNullOrBlank()) messageObj.put("thumbUrl", thumbUrl)
        }
    }

    val bodyObj = if (!tag.isNullOrBlank()) {
        JSONObject().put("tag", tag)
    } else {
        JSONObject().put("tuid", targetUserId)
    }
    bodyObj.put("message", messageObj)
    val escapedBody = bodyObj.toString().replace("/", "\\/")
    return KugouUpstreamClient.requestJson(
        urlPath = "/v1/chat/send",
        method = "POST",
        body = escapedBody,
        contentType = "text/plain; charset=UTF-8",
        signMode = KugouSignMode.ANDROID_LITE,
        extraHeaders = mapOf(
            "x-router" to "msg.mobile.kugou.com",
            "User-Agent" to "Android15-AndroidPhone-${KugouUpstreamClient.LITE_CLIENT_VER}-201-0-ChatSend-wifi",
        ),
    )
}

private suspend fun uploadChatImageToBss(
    bytes: ByteArray,
    extendName: String,
    isOriginal: Boolean,
    id: KugouUpstreamClient.UpstreamIdentity,
): Result<String> {
    val bucket = "imagemsg"
    val buVerifyCode = KugouUpstreamClient.md5Hex("${KugouUpstreamClient.LITE_APP_ID}${bucket}b8a37aa141c842f9")
    val authRes = KugouUpstreamClient.requestJson(
        urlPath = "/v1/upload/auth",
        method = "GET",
        baseUrl = "https://encounter.kugou.com",
        params = mapOf(
            "bucket" to bucket,
            "filename" to "",
            "method" to "POST",
            "loginType" to if (id.token.isNotEmpty()) 1 else 0,
            "buVerifyCode" to buVerifyCode,
            "extranet" to 1,
            "userid" to id.userid,
            "token" to id.token,
            "version" to KugouUpstreamClient.LITE_CLIENT_VER,
            "dfid" to id.dfid,
            "mid" to id.mid,
            "uuid" to "-",
            "appid" to KugouUpstreamClient.LITE_APP_ID,
            "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
            "clienttime" to System.currentTimeMillis() / 1000,
        ),
        signMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams = true,
        extraHeaders = mapOf("x-router" to "bsstrackercdngz.kugou.com", "Host" to "gateway.kugou.com"),
    ).getOrElse { return Result.failure(it) }

    val auth = authRes.optJSONObject("data")?.optString("authorization").orEmpty()
    if (auth.isEmpty()) return Result.failure(IOException("获取聊天图片上传授权失败"))

    val uploadParams = linkedMapOf<String, Any?>(
        "bucket" to bucket,
        "authorization" to auth,
        "extendname" to extendName.trimStart('.'),
        "userid" to id.userid,
        "token" to id.token,
        "dfid" to id.dfid,
        "mid" to id.mid,
        "appid" to KugouUpstreamClient.LITE_APP_ID,
        "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
        "body_empty" to 1,
    )
    uploadParams["signature"] = KugouUpstreamClient.signatureAndroidParams(uploadParams, "", lite = true)
    val stringParams = uploadParams.mapValues { it.value.toString() }
    val upRes = KugouUpstreamClient.postRawBytes(
        url = "https://bssul.service.kugou.com/v3/upload",
        params = stringParams,
        bytes = bytes,
        extraHeaders = mapOf(
            "Authorization" to auth,
            "User-Agent" to "Android15-AndroidPhone-${KugouUpstreamClient.LITE_CLIENT_VER}-201-0-UploadImageChatMsg-wifi",
        ),
    ).getOrElse { return Result.failure(it) }

    val data = upRes.optJSONObject("data")
    val bucketName = data?.optString("x-bss-bucket").orEmpty()
    val filename = data?.optString("x-bss-filename").orEmpty()
    if (bucketName.isEmpty() || filename.isEmpty()) {
        return Result.failure(IOException("聊天图片上传失败"))
    }
    val host = if (isOriginal) "bssdlbig.kugou.com" else "bssdl.kugou.com"
    return Result.success("http://$bucketName.$host/$filename")
}

/** 桥接 `/blacklist`：标记或取消歌曲「不感兴趣」（委托给 [KugouBlacklistApi]）。 */
suspend fun KugouApiService.editBlacklistSong(
    hash: String,
    name: String,
    mixSongId: Long,
    marked: Boolean,
): Result<Unit> = KugouBlacklistApi.setNotInterested(hash = hash, name = name, mixSongId = mixSongId, marked = marked)

/** 桥接 `/blacklist/list`：拉取内容黑名单歌曲 hash 集合（委托给 [KugouBlacklistApi]）。 */
suspend fun KugouApiService.getBlacklistSongs(): Result<Set<String>> = KugouBlacklistApi.fetchMarkedHashes()

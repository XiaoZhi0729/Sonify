package yos.music.player.native

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.IOException

/**
 * 登录与设备管理扩展接口（对应 `KugouApiService`）：
 * - 本地 `.so` 已内置：`/login`、`/login/openplat`、`/login/wx/create`、`/login/wx/check`、
 *   `/login/device`、`/login/device/kick`
 * - 直连补充（`.so` 缺失）：`/login/qr/authorize`、`/login/qq`、`/login/qq/qr/create`、`/login/qq/qr/check`
 */

data class KugouQqQrSession(
    val qrBase64: String,
    val qrsig: String,
    val ptqrtoken: Int,
    val ptLoginSig: String,
    val ptOpenloginData: String,
    val xloginUrl: String,
    val cookie: String,
)

// ==================== 1. 本地 .so 已内置接口 ====================

/** 用户名密码登录（GET /login）。 */
suspend fun KugouApiService.loginByUsername(
    username: String,
    password: String,
    code: String = "",
): Result<JSONObject> = localGetJson(
    "/login",
    buildMap {
        put("username", username)
        put("password", password)
        if (code.isNotEmpty()) put("code", code)
    },
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
    redactLog = true,
)

/** 微信开放平台 code 登录（GET /login/openplat）。 */
suspend fun KugouApiService.loginByOpenplat(code: String): Result<JSONObject> =
    localGetJson(
        "/login/openplat",
        mapOf("code" to code),
        bypassCache = true,
        allowNonOkBizJson = true,
        retryCount = 0,
    )

/** 生成微信扫码登录二维码（GET /login/wx/create）。 */
suspend fun KugouApiService.createWxLoginQr(): Result<JSONObject> =
    localGetJson(
        "/login/wx/create",
        bypassCache = true,
        allowNonOkBizJson = true,
        retryCount = 1,
    )

/** 检测微信二维码扫码状态（GET /login/wx/check）。 */
suspend fun KugouApiService.checkWxLoginQr(uuid: String): Result<JSONObject> =
    localGetJson(
        "/login/wx/check",
        mapOf("uuid" to uuid),
        bypassCache = true,
        allowNonOkBizJson = true,
        retryCount = 0,
    )

/** 获取当前账号已登录设备列表（GET /login/device）。 */
suspend fun KugouApiService.getLoginDevices(): Result<JSONObject> =
    localGetJson(
        "/login/device",
        bypassCache = true,
        allowNonOkBizJson = true,
    )

/** 踢出指定登录设备（GET /login/device/kick）。 */
suspend fun KugouApiService.kickLoginDevice(
    tMid: String,
    t: String,
    tAppid: String,
    tClientver: String,
): Result<JSONObject> = localGetJson(
    "/login/device/kick",
    mapOf(
        "t_mid" to tMid,
        "t" to t,
        "t_appid" to tAppid,
        "t_clientver" to tClientver,
    ),
    bypassCache = true,
    allowNonOkBizJson = true,
    retryCount = 0,
)

// ==================== 2. 直连补充（`.so` 缺失） ====================

/**
 * 使用当前已登录账号授权另一个端上的登录二维码（`/v2/scan` -> `/v2/authorize`）。
 */
suspend fun KugouApiService.authorizeLoginQr(
    qrcode: String,
    plat: Int = 1,
    appid: String = KugouUpstreamClient.LITE_APP_ID,
): Result<JSONObject> {
    if (qrcode.isBlank() || !Regex("^[\\w-]+$").matches(qrcode)) {
        return Result.failure(IllegalArgumentException("缺少有效的 qrcode 参数"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    if (id.token.isBlank() || id.userid.isBlank() || id.userid == "0") {
        return Result.failure(IllegalStateException("需要已登录账号的 token 和 userid"))
    }
    val body = JSONObject()
        .put("plat", if (plat == 2) 2 else 1)
        .put("userid", id.userid)
        .put("token", id.token)
        .put("qrcode", qrcode)
        .put("type", 1)
        .toString()
    val query = mapOf(
        "appid" to appid,
        "srcappid" to KugouUpstreamClient.SRC_APP_ID,
        "clientver" to KugouUpstreamClient.LITE_CLIENT_VER,
    )
    val scanRes = KugouUpstreamClient.requestJson(
        urlPath = "/v2/scan",
        method = "POST",
        baseUrl = "https://login-user.kugou.com",
        params = query,
        body = body,
        signMode = KugouSignMode.WEB,
    ).getOrElse { return Result.failure(it) }

    val scanData = scanRes.optJSONObject("data")
    if (scanRes.optInt("status", 0) != 1 || scanData?.optString("userid") != id.userid) {
        return Result.success(scanRes)
    }

    return KugouUpstreamClient.requestJson(
        urlPath = "/v2/authorize",
        method = "POST",
        baseUrl = "https://login-user.kugou.com",
        params = query,
        body = body,
        signMode = KugouSignMode.WEB,
    )
}

/**
 * QQ 授权登录（使用已拿到的 [openId] + [accessToken] 换取酷狗账号凭据）。
 */
suspend fun KugouApiService.loginByQqOpenId(
    openId: String,
    accessToken: String,
): Result<JSONObject> {
    if (openId.isBlank() || accessToken.isBlank()) {
        return Result.failure(IllegalArgumentException("缺少 openid 或 access_token"))
    }
    val id = KugouUpstreamClient.currentIdentity()
    val dateNow = System.currentTimeMillis()
    val enc = KugouUpstreamClient.aesCbcEncryptRandom(
        JSONObject().put("access_token", accessToken).toString(),
    )
    val pk = KugouUpstreamClient.rsaRawHex(
        JSONObject().put("clienttime_ms", dateNow).put("key", enc.key).toString(),
        lite = true,
    ).uppercase()
    val t2 = KugouUpstreamClient.aesCbcEncryptHex(
        "${id.guid}|0f607264fc6318a92b9e13c65db7cd3c|${id.mac}|${id.dev}|$dateNow".toByteArray(Charsets.UTF_8),
        KugouUpstreamClient.LITE_T2_KEY,
        KugouUpstreamClient.LITE_T2_IV,
    )
    val t1 = KugouUpstreamClient.aesCbcEncryptHex(
        "|$dateNow".toByteArray(Charsets.UTF_8),
        KugouUpstreamClient.LITE_T1_KEY,
        KugouUpstreamClient.LITE_T1_IV,
    )
    val body = JSONObject()
        .put("dev", id.dev)
        .put("force_login", 1)
        .put("partnerid", 1)
        .put("clienttime_ms", dateNow)
        .put("t1", t1)
        .put("t2", t2)
        .put("t3", "MCwwLDAsMCwwLDAsMCwwLDA=")
        .put("third_appid", KugouUpstreamClient.QQ_LITE_APP_ID)
        .put("openid", openId)
        .put("params", enc.hex)
        .put("pk", pk)
        .toString()

    return KugouUpstreamClient.requestJson(
        urlPath = "/v6/login_by_openplat",
        method = "POST",
        body = body,
        signMode = KugouSignMode.ANDROID_LITE,
        extraHeaders = mapOf("x-router" to "login.user.kugou.com"),
    ).map { resp ->
        if (resp.optInt("status", 0) == 1) {
            val data = resp.optJSONObject("data")
            val secu = data?.optString("secu_params").orEmpty()
            if (secu.isNotEmpty()) {
                val plain = runCatching { KugouUpstreamClient.aesCbcDecryptHex(secu, enc.key) }.getOrNull()
                if (!plain.isNullOrBlank()) {
                    val decoded = runCatching { JSONObject(plain) }.getOrNull()
                    if (decoded != null) {
                        decoded.keys().forEach { k -> data?.put(k, decoded.opt(k)) }
                    } else {
                        data?.put("token", plain)
                    }
                }
            }
        }
        resp
    }
}

/**
 * 生成 QQ 扫码登录二维码（返回 Base64 PNG + 轮询所需会话状态）。
 */
suspend fun KugouApiService.createQqQrLoginSession(): Result<KugouQqQrSession> = withContext(Dispatchers.IO) {
    try {
        val clientId = KugouUpstreamClient.QQ_LITE_APP_ID
        val timeSec = System.currentTimeMillis() / 1000
        val sign = KugouUpstreamClient.md5Hex("fe4a24d80fcf253a00676a808f62c2c6_$timeSec")
        val ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        val authUrl = "https://openmobile.qq.com/oauth2.0/m_authorize".toHttpUrl().newBuilder()
            .addQueryParameter("cancel_display", "1")
            .addQueryParameter("sdkp", "a")
            .addQueryParameter("display", "mobile")
            .addQueryParameter("format", "json")
            .addQueryParameter("sign", sign)
            .addQueryParameter("sdkv", "3.5.11.lite")
            .addQueryParameter("response_type", "token")
            .addQueryParameter("status_os", "11")
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("switch", "1")
            .addQueryParameter("status_version", "30")
            .addQueryParameter("show_download_ui", "true")
            .addQueryParameter("pf", "openmobile_android")
            .addQueryParameter("scope", "all")
            .addQueryParameter("compat_v", "1")
            .addQueryParameter("status_machine", "MEIZU+18+Pro")
            .addQueryParameter("style", "qr")
            .addQueryParameter("time", timeSec.toString())
            .addQueryParameter("redirect_uri", "auth://tauth.qq.com/")
            .build()

        val http = KugouUpstreamClient.httpClient
        val (_, authHtml) = http.newCall(
            Request.Builder().url(authUrl).get()
                .header("User-Agent", ua)
                .header("Referer", "https://xui.ptlogin2.qq.com/")
                .build()
        ).awaitResponseBody()

        val srcMatch = Regex("""src = "([^"]+)"""").find(authHtml)
            ?: return@withContext Result.failure(IOException("m_authorize 响应异常，未找到 xlogin 地址"))
        val xloginUrl = Regex("""\\x([0-9A-Fa-f]{2})""").replace(srcMatch.groupValues[1]) {
            it.groupValues[1].toInt(16).toChar().toString()
        }
        val xloginQuery = xloginUrl.substringAfter('?', "")
        val ptOpenloginData = java.net.URLEncoder.encode(xloginQuery, "UTF-8")

        val cookieJar = linkedMapOf<String, String>()
        http.newCall(
            Request.Builder().url(xloginUrl).get()
                .header("User-Agent", ua)
                .header("Referer", "https://xui.ptlogin2.qq.com/")
                .build()
        ).execute().use { resp ->
            collectSetCookies(resp.headers("Set-Cookie"), cookieJar)
        }
        val ptLoginSig = cookieJar["pt_login_sig"].orEmpty()

        val qrUrl = "https://xui.ptlogin2.qq.com/ssl/ptqrshow".toHttpUrl().newBuilder()
            .addQueryParameter("s", "8")
            .addQueryParameter("e", "0")
            .addQueryParameter("appid", "716027609")
            .addQueryParameter("type", "0")
            .addQueryParameter("t", Math.random().toString())
            .addQueryParameter("daid", "381")
            .addQueryParameter("pt_3rd_aid", clientId)
            .build()
        val qrBytes: ByteArray
        http.newCall(
            Request.Builder().url(qrUrl).get()
                .header("User-Agent", ua)
                .header("Referer", xloginUrl)
                .header("Cookie", cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" })
                .build()
        ).execute().use { resp ->
            collectSetCookies(resp.headers("Set-Cookie"), cookieJar)
            qrBytes = resp.body?.bytes() ?: ByteArray(0)
        }
        val qrsig = cookieJar["qrsig"].orEmpty()
        if (qrsig.isEmpty() || qrBytes.isEmpty()) {
            return@withContext Result.failure(IOException("未获取到 QQ 二维码或 qrsig"))
        }

        Result.success(
            KugouQqQrSession(
                qrBase64 = qrBytes.toByteString().base64(),
                qrsig = qrsig,
                ptqrtoken = hash33(qrsig),
                ptLoginSig = ptLoginSig,
                ptOpenloginData = ptOpenloginData,
                xloginUrl = xloginUrl,
                cookie = cookieJar.entries.joinToString("; ") { "${it.key}=${it.value}" },
            )
        )
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * 轮询 QQ 二维码扫码状态并在确认后自动换取酷狗登录结果（`/login/qq/qr/check`）。
 */
suspend fun KugouApiService.checkQqQrLoginSession(session: KugouQqQrSession): Result<JSONObject> =
    withContext(Dispatchers.IO) {
        try {
            val clientId = KugouUpstreamClient.QQ_LITE_APP_ID
            val ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            val pollUrl = "https://xui.ptlogin2.qq.com/ssl/ptqrlogin".toHttpUrl().newBuilder()
                .addQueryParameter("u1", "http://connect.qq.com")
                .addQueryParameter("from_ui", "1")
                .addQueryParameter("type", "1")
                .addQueryParameter("ptlang", "2052")
                .addQueryParameter("ptqrtoken", session.ptqrtoken.toString())
                .addQueryParameter("daid", "381")
                .addQueryParameter("aid", "716027609")
                .addQueryParameter("pt_3rd_aid", clientId)
                .addQueryParameter("pt_openlogin_data", session.ptOpenloginData)
                .addQueryParameter("device", "2")
                .addQueryParameter("ptopt", "1")
                .addQueryParameter("pt_uistyle", "35")
                .addQueryParameter("jsver", "v1.36.0")
                .addQueryParameter("login_sig", session.ptLoginSig)
                .addQueryParameter("r", Math.random().toString())
                .build()

            val cookieMap = linkedMapOf<String, String>()
            session.cookie.split(';').forEach { part ->
                val kv = part.trim()
                val idx = kv.indexOf('=')
                if (idx > 0) cookieMap[kv.substring(0, idx)] = kv.substring(idx + 1)
            }
            if (session.ptLoginSig.isNotEmpty() && !cookieMap.containsKey("pt_login_sig")) {
                cookieMap["pt_login_sig"] = session.ptLoginSig
            }

            val http = KugouUpstreamClient.httpClient
            val pollBody: String
            http.newCall(
                Request.Builder().url(pollUrl).get()
                    .header("User-Agent", ua)
                    .header("Referer", session.xloginUrl.ifEmpty { "https://xui.ptlogin2.qq.com/" })
                    .header("Cookie", cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" })
                    .build()
            ).execute().use { resp ->
                collectSetCookies(resp.headers("Set-Cookie"), cookieMap)
                pollBody = resp.body?.string().orEmpty()
            }

            val cbMatch = Regex("""ptuiCB\((.+)\)""").find(pollBody)
                ?: return@withContext Result.failure(IOException("ptqrlogin 响应解析失败"))
            val parts = Regex("""'([^']*)'""").findAll(cbMatch.groupValues[1]).map { it.groupValues[1] }.toList()
            val code = parts.getOrNull(0).orEmpty()
            val jumpUrl = parts.getOrNull(2).orEmpty()
            val msg = parts.getOrNull(4).orEmpty()

            when (code) {
                "66" -> return@withContext Result.success(JSONObject().put("status", "wait").put("msg", "等待扫码"))
                "65" -> return@withContext Result.success(JSONObject().put("status", "expired").put("msg", "二维码已失效"))
                "0" -> {
                    val noRedirectClient = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
                    var currentUrl = if (jumpUrl.startsWith("http")) jumpUrl else "https://$jumpUrl"
                    var openId = extractUrlParam(currentUrl, "openid")
                    var accessToken = extractUrlParam(currentUrl, "access_token")
                    val cookieStr = cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
                    var hops = 0
                    while ((openId.isEmpty() || accessToken.isEmpty()) && hops < 10) {
                        hops++
                        noRedirectClient.newCall(
                            Request.Builder().url(currentUrl).get()
                                .header("User-Agent", ua)
                                .header("Referer", session.xloginUrl.ifEmpty { "https://xui.ptlogin2.qq.com/" })
                                .header("Cookie", cookieStr)
                                .build()
                        ).execute().use { resp ->
                            val loc = resp.header("Location")
                            openId = openId.ifEmpty { extractUrlParam(currentUrl, "openid") }
                            accessToken = accessToken.ifEmpty { extractUrlParam(currentUrl, "access_token") }
                            if (openId.isNotEmpty() && accessToken.isNotEmpty()) return@use
                            if (loc.isNullOrEmpty()) {
                                val text = resp.body?.string().orEmpty()
                                openId = openId.ifEmpty { Regex("""openid["']?[:=]["']?([^&"'\s]+)""").find(text)?.groupValues?.get(1).orEmpty() }
                                accessToken = accessToken.ifEmpty { Regex("""access_token["']?[:=]["']?([^&"'\s]+)""").find(text)?.groupValues?.get(1).orEmpty() }
                                hops = 10
                            } else {
                                currentUrl = if (loc.startsWith("http") || !loc.contains("://")) {
                                    if (loc.startsWith("http")) loc else currentUrl.toHttpUrl().resolve(loc)?.toString() ?: loc
                                } else {
                                    loc
                                }
                                openId = openId.ifEmpty { extractUrlParam(currentUrl, "openid") }
                                accessToken = accessToken.ifEmpty { extractUrlParam(currentUrl, "access_token") }
                                if (!currentUrl.startsWith("http")) hops = 10
                            }
                        }
                    }
                    if (openId.isEmpty() || accessToken.isEmpty()) {
                        return@withContext Result.failure(IOException("QQ 登录成功但未解析到 openid/access_token"))
                    }
                    loginByQqOpenId(openId = openId, accessToken = accessToken)
                }
                else -> Result.success(JSONObject().put("status", code).put("msg", msg))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

private fun hash33(str: String): Int {
    var e = 0
    for (ch in str) {
        e += (e shl 5) + ch.code
    }
    return 0x7fffffff and e
}

private fun collectSetCookies(headers: List<String>, jar: MutableMap<String, String>) {
    for (h in headers) {
        val kv = h.substringBefore(';')
        val idx = kv.indexOf('=')
        if (idx > 0) {
            jar[kv.substring(0, idx).trim()] = kv.substring(idx + 1).trim()
        }
    }
}

private fun extractUrlParam(url: String, key: String): String =
    Regex("""$key=([^&#]+)""").find(url)?.groupValues?.get(1).orEmpty()

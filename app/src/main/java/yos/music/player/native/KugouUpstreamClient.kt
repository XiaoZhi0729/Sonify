package yos.music.player.native

import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 酷狗上游请求签名模式（对齐 `KuGouMusicApi` `util/request.js` + `util/helper.js`）。
 */
internal enum class KugouSignMode {
    /** 概念版 Android 签名（appid=3116, clientver=11440, lite 盐） */
    ANDROID_LITE,
    /** 标准版 Android 签名（appid=1005, clientver=20489, 标准版盐） */
    ANDROID_STANDARD,
    /** 概念版新版发现/AI/历史同步固定签名（appid=3116, clientver=11621, lite 盐） */
    CONCEPT_11621,
    /** Web / H5 签名（盐 NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt） */
    WEB,
    /** 设备注册签名（盐 1014） */
    REGISTER,
    /** 不附加 signature */
    NONE,
}

/**
 * 酷狗直连身份与加密协议引擎。
 *
 * 用于补充 `libkugou_server.so` 未编译进的酷狗接口（如歌单改名/排序/封面、概念版发现卡片、
 * AI 免费听、听歌排行与云同步、组队 VIP、弹幕、个人资料与社交等）。
 * 身份与 `KugouApiService` / `filesDir/device_info.json` 保持同源，避免风控将直连识别为新设备。
 */
internal object KugouUpstreamClient {
    private const val TAG = "KugouUpstreamClient"

    const val GATEWAY_BASE = "https://gateway.kugou.com"
    const val DEFAULT_UA = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"

    const val STD_APP_ID = "1005"
    const val STD_CLIENT_VER = "20489"
    const val LITE_APP_ID = "3116"
    const val LITE_CLIENT_VER = "11440"
    const val CONCEPT_CLIENT_VER = "11621"
    const val SRC_APP_ID = "2919"

    const val WX_APP_ID = "wx79f2c4418704b4f8"
    const val WX_LITE_APP_ID = "wx72b795aca60ad321"
    const val QQ_APP_ID = "205141"
    const val QQ_LITE_APP_ID = "101706348"

    const val ANDROID_STD_SALT = "OIlwieks28dk2k092lksi2UIkp"
    const val ANDROID_LITE_SALT = "LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"
    const val WEB_SALT = "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"
    const val REGISTER_SALT = "1014"
    const val SIGN_PARAMS_SALT = "R6snCXJgbCaj9WFRJKefTMIFp0ey6Gza"
    const val SIGN_CLOUD_KEY_SALT = "ebd1ac3134c880bda6a2194537843caa0162e2e7"
    const val SIGN_KEY_LITE_SALT = "185672dd44712f60bb1736df5a377e82"
    const val SIGN_KEY_STD_SALT = "57ae12eb6890223e355ccfcb74edf70d"

    const val LITE_T1_KEY = "5e4ef500e9597fe004bd09a46d8add98"
    const val LITE_T1_IV = "04bd09a46d8add98"
    const val LITE_T2_KEY = "fd14b35e3f81af3817a20ae7adae7020"
    const val LITE_T2_IV = "17a20ae7adae7020"

    const val PUBLIC_RSA_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDIAG7QOELSYoIJvTFJhMpe1s/gbjDJX51HBNnEl5HX" +
            "qTW6lQ7LC8jr9fWZTwusknp+sVGzwd40MwP6U5yDE27M/X1+UR4tvOGOqp94TJtQ1EPnWGWXngpe" +
            "IW5GxoQGao1rmYWAu6oi1z9XkChrsUdC6DJE5E221wf/4WLFxwAtRQIDAQAB"

    const val PUBLIC_LITE_RSA_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDECi0Np2UR87scwrvTr72L6oO01rBbbBPriSDFPxr3" +
            "Z5syug0O24QyQO8bg27+0+4kBzTBTBOZ/WWU0WryL1JSXRTXLgFVxtzIY41Pe7lPOgsfTCn5kZcv" +
            "KhYKJesKnnJDNr5/abvTGf+rHG3YRwsCHcQ08/q6ifSioBszvb3QiwIDAQAB"

    private const val H5_CONCEPT_RSA_MODULUS_HEX =
        "B1B1EC76A1BBDBF0D18E8CD9A87E53FA3881E2F004C67C9DDA2CA677DBEFA3D61" +
            "DF8463FE12D84FF4B4699E02C9D41CAB917F5A8FB9E35580C4BDF97763A0420A4" +
            "76295D763EE10174E6F9EBF7DF8A77BA5B20CDA4EE705DEF5BBA3C88567B9656E" +
            "52C9CD5CD95CA735FF2D25F762B133273EEEB7B4F3EA8B6DA29040F3B67CD"

    private val random = SecureRandom()
    internal val gson = Gson()

    data class UpstreamIdentity(
        val dfid: String = "-",
        val mid: String = "-",
        val guid: String = "-",
        val dev: String = "",
        val mac: String = "02:00:00:00:00:00",
        val token: String = "",
        val userid: String = "0",
        val vipToken: String = "",
    )

    private val stdKey: RSAPublicKey by lazy { parsePublicKey(PUBLIC_RSA_KEY_B64) }
    private val liteKey: RSAPublicKey by lazy { parsePublicKey(PUBLIC_LITE_RSA_KEY_B64) }
    private val h5ConceptKey: RSAPublicKey by lazy {
        val mod = BigInteger(H5_CONCEPT_RSA_MODULUS_HEX, 16)
        val exp = BigInteger("10001", 16)
        KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(mod, exp)) as RSAPublicKey
    }

    internal val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** 供单测覆盖网关 BaseURL 或切换 MockWebServer。 */
    @Volatile
    internal var baseUrlOverride: String? = null

    /** 供单测注入模拟设备与登录身份。 */
    @Volatile
    internal var identityOverride: (() -> UpstreamIdentity)? = null

    fun currentIdentity(): UpstreamIdentity {
        identityOverride?.let { return it() }
        val auth = KugouApiService.authSnapshot()
        val devInfo = readDeviceInfo()
        return UpstreamIdentity(
            dfid = devInfo.dfid,
            mid = devInfo.mid,
            guid = devInfo.guid,
            dev = devInfo.dev,
            mac = devInfo.mac,
            token = auth.token.orEmpty(),
            userid = auth.userid ?: "0",
            vipToken = auth.vipToken.orEmpty(),
        )
    }

    private data class DeviceInfo(
        val dfid: String,
        val mid: String,
        val guid: String,
        val dev: String,
        val mac: String,
    )

    private fun readDeviceInfo(): DeviceInfo {
        return try {
            val dir = KugouApiService.appFilesDir ?: return DeviceInfo("-", "-", "-", "", "02:00:00:00:00:00")
            val file = File(dir, "device_info.json")
            if (!file.exists()) return DeviceInfo("-", "-", "-", "", "02:00:00:00:00:00")
            val json = JSONObject(file.readText())
            val guid = json.optString("guid").ifEmpty { "-" }
            val rawMid = json.optString("mid")
            val mid = if (rawMid.isNotEmpty()) rawMid else if (guid != "-") calculateMid(guid) else "-"
            val dfid = json.optString("dfid").ifEmpty { "-" }
            val dev = json.optString("dev").ifEmpty { json.optString("KUGOU_API_DEV") }
            val mac = json.optString("mac").ifEmpty { "02:00:00:00:00:00" }
            DeviceInfo(dfid = dfid, mid = mid, guid = guid, dev = dev, mac = mac)
        } catch (e: Exception) {
            Log.w(TAG, "readDeviceInfo failed", e)
            DeviceInfo("-", "-", "-", "", "02:00:00:00:00:00")
        }
    }

    private fun parsePublicKey(b64: String): RSAPublicKey {
        val der = b64.decodeBase64()?.toByteArray()
            ?: throw IllegalArgumentException("Invalid Base64 RSA public key")
        return KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der)) as RSAPublicKey
    }

    // ==================== 哈希与基础工具 ====================

    fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        return digest.toLowerHex()
    }

    fun md5Hex(value: String): String = md5Hex(value.toByteArray(Charsets.UTF_8))

    fun sha1Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return digest.toLowerHex()
    }

    fun calculateMid(guid: String): String = BigInteger(md5Hex(guid), 16).toString(10)

    fun randomAlnum(length: Int, lowerOnly: Boolean = false): String {
        val chars = if (lowerOnly) {
            "0123456789abcdefghijklmnopqrstuvwxyz"
        } else {
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        }
        return buildString(length) {
            repeat(length) { append(chars[random.nextInt(chars.length)]) }
        }
    }

    fun ByteArray.toLowerHex(): String = buildString(size * 2) {
        for (b in this@toLowerHex) append("%02x".format(b))
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length: ${clean.length}" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    // ==================== 签名算法（对齐 util/helper.js） ====================

    fun signatureAndroidParams(
        params: Map<String, Any?>,
        body: String = "",
        lite: Boolean = true,
    ): String {
        val salt = if (lite) ANDROID_LITE_SALT else ANDROID_STD_SALT
        val joined = params.entries
            .sortedBy { it.key }
            .joinToString("") { (k, v) -> "$k=${stringifyParamValue(v)}" }
        return md5Hex(salt + joined + body + salt)
    }

    fun signatureConceptAndroidParams(params: Map<String, Any?>, body: String = ""): String =
        signatureAndroidParams(params, body, lite = true)

    fun signatureWebParams(params: Map<String, Any?>, body: String = ""): String {
        val joined = params.entries
            .sortedBy { it.key }
            .joinToString("") { (k, v) -> "$k=${stringifyParamValue(v)}" }
        return md5Hex(WEB_SALT + joined + body + WEB_SALT)
    }

    fun signatureRegisterParams(params: Map<String, Any?>): String {
        val joined = params.values.map { stringifyParamValue(it) }.sorted().joinToString("")
        return md5Hex(REGISTER_SALT + joined + REGISTER_SALT)
    }

    fun signParams(params: Map<String, Any?>, body: String = ""): String {
        val joined = params.entries
            .sortedBy { it.key }
            .joinToString("") { (k, v) -> "$k${stringifyParamValue(v)}" }
        return md5Hex(joined + body + SIGN_PARAMS_SALT)
    }

    fun signKey(
        hash: String,
        mid: String,
        userid: String = "0",
        appid: String = LITE_APP_ID,
        lite: Boolean = true,
    ): String {
        val salt = if (lite) SIGN_KEY_LITE_SALT else SIGN_KEY_STD_SALT
        return md5Hex("$hash$salt$appid$mid${userid.ifEmpty { "0" }}")
    }

    fun signCloudKey(hash: String, pid: String): String =
        md5Hex("musicclound$hash$pid$SIGN_CLOUD_KEY_SALT")

    fun signParamsKey(
        data: String,
        appid: String? = null,
        clientver: String? = null,
        lite: Boolean = true,
    ): String {
        val salt = if (lite) ANDROID_LITE_SALT else ANDROID_STD_SALT
        val usedAppId = appid ?: if (lite) LITE_APP_ID else STD_APP_ID
        val usedClientVer = clientver ?: if (lite) LITE_CLIENT_VER else STD_CLIENT_VER
        return md5Hex("$usedAppId$salt$usedClientVer$data")
    }

    private fun stringifyParamValue(value: Any?): String = when (value) {
        null -> ""
        is JSONObject, is JSONArray -> value.toString()
        else -> value.toString()
    }

    // ==================== AES / RSA 加解密（对齐 util/crypto.js） ====================

    data class AesEncryptResult(val hex: String, val key: String)

    fun aesCbcEncryptHex(plain: ByteArray, key: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
        )
        return cipher.doFinal(plain).toLowerHex()
    }

    fun aesCbcEncryptRandom(plain: String, fixedKey: String? = null): AesEncryptResult {
        val tempKey = fixedKey ?: randomAlnum(16, lowerOnly = true)
        val derived = md5Hex(tempKey)
        val key = derived.substring(0, 32)
        val iv = key.substring(key.length - 16)
        val hex = aesCbcEncryptHex(plain.toByteArray(Charsets.UTF_8), key, iv)
        return AesEncryptResult(hex = hex, key = tempKey)
    }

    fun aesCbcDecryptHex(cipherHex: String, key: String, iv: String? = null): String {
        val actualKey = if (iv == null) md5Hex(key).substring(0, 32) else key
        val actualIv = iv ?: actualKey.substring(actualKey.length - 16)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(actualKey.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(actualIv.toByteArray(Charsets.UTF_8)),
        )
        return String(cipher.doFinal(hexToBytes(cipherHex)), Charsets.UTF_8)
    }

    data class PlaylistAesResult(val key: String, val base64: String, val rawBytes: ByteArray)

    fun playlistAesEncrypt(plain: String): PlaylistAesResult {
        val key = randomAlnum(6, lowerOnly = true)
        val hash = md5Hex(key)
        val aesKey = hash.substring(0, 16)
        val aesIv = hash.substring(16, 32)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
        )
        val raw = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val b64 = raw.toByteString().base64()
        return PlaylistAesResult(key = key, base64 = b64, rawBytes = raw)
    }

    fun playlistAesDecrypt(rawBytes: ByteArray, key: String): String {
        val hash = md5Hex(key)
        val aesKey = hash.substring(0, 16)
        val aesIv = hash.substring(16, 32)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
        )
        return String(cipher.doFinal(rawBytes), Charsets.UTF_8)
    }

    fun rsaRawHex(plain: String, lite: Boolean = true): String {
        val pub = if (lite) liteKey else stdKey
        val modLen = (pub.modulus.bitLength() + 7) / 8
        val data = plain.toByteArray(Charsets.UTF_8)
        require(data.size <= modLen) { "RSA plaintext too long: ${data.size} > $modLen" }
        val padded = ByteArray(modLen).also { data.copyInto(it) }
        val encrypted = BigInteger(1, padded).modPow(pub.publicExponent, pub.modulus).toByteArray()
        val out = ByteArray(modLen)
        val copyLen = minOf(encrypted.size, modLen)
        System.arraycopy(encrypted, encrypted.size - copyLen, out, modLen - copyLen, copyLen)
        return out.toLowerHex()
    }

    fun rsaPkcs1Hex(plain: String, lite: Boolean = true): String {
        val pub = if (lite) liteKey else stdKey
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, pub)
        return cipher.doFinal(plain.toByteArray(Charsets.UTF_8)).toLowerHex()
    }

    /**
     * 概念版 H5 页面 kg-rsa 自定义块布局加密（1024-bit，输出 256 位小写 hex）。
     */
    fun h5ConceptRsaEncryptHex(plain: String): String {
        val data = plain.toByteArray(Charsets.UTF_8)
        require(data.size <= 117) { "Data length exceeds RSA-1024 block (117 bytes): ${data.size}" }
        val block = ByteArray(128)
        for (i in data.indices) {
            block[data.size - 1 - i] = data[i]
        }
        for (i in data.size + 1 until 126) {
            block[i] = (random.nextInt(255) + 1).toByte()
        }
        block[data.size] = 0x00
        block[126] = 0x02
        block[127] = 0x00
        block.reverse()
        val encrypted = BigInteger(1, block)
            .modPow(h5ConceptKey.publicExponent, h5ConceptKey.modulus)
            .toByteArray()
        val out = ByteArray(128)
        val copyLen = minOf(encrypted.size, 128)
        System.arraycopy(encrypted, encrypted.size - copyLen, out, 128 - copyLen, copyLen)
        return out.toLowerHex()
    }

    // ==================== 统一 HTTP 执行器 ====================

    private fun resolveBaseUrl(baseUrl: String): String =
        baseUrlOverride ?: baseUrl

    suspend fun requestJson(
        urlPath: String,
        method: String = "GET",
        baseUrl: String = GATEWAY_BASE,
        params: Map<String, Any?> = emptyMap(),
        body: String = "",
        contentType: String = "application/json; charset=utf-8",
        signMode: KugouSignMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams: Boolean = false,
        clearDefaultHeaders: Boolean = false,
        encryptKey: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap(),
        clientTimeSec: Long = System.currentTimeMillis() / 1000,
    ): Result<JSONObject> = requestRaw(
        urlPath = urlPath,
        method = method,
        baseUrl = baseUrl,
        params = params,
        body = body,
        contentType = contentType,
        signMode = signMode,
        clearDefaultParams = clearDefaultParams,
        clearDefaultHeaders = clearDefaultHeaders,
        encryptKey = encryptKey,
        extraHeaders = extraHeaders,
        clientTimeSec = clientTimeSec,
    ).mapCatching { (code, respBody) ->
        parseUpstreamJson(urlPath, code, respBody).getOrThrow()
    }

    /**
     * 纯文本版本（方便 JVM 单测在不依赖 org.json 的情况下验证完整网络与签名链路）。
     */
    suspend fun requestRaw(
        urlPath: String,
        method: String = "GET",
        baseUrl: String = GATEWAY_BASE,
        params: Map<String, Any?> = emptyMap(),
        body: String = "",
        contentType: String = "application/json; charset=utf-8",
        signMode: KugouSignMode = KugouSignMode.ANDROID_LITE,
        clearDefaultParams: Boolean = false,
        clearDefaultHeaders: Boolean = false,
        encryptKey: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap(),
        clientTimeSec: Long = System.currentTimeMillis() / 1000,
    ): Result<Pair<Int, String>> = withContext(Dispatchers.IO) {
        try {
            val id = currentIdentity()
            val mergedParams = linkedMapOf<String, String>()
            if (!clearDefaultParams) {
                val useStd = signMode == KugouSignMode.ANDROID_STANDARD
                val appId = if (useStd) STD_APP_ID else LITE_APP_ID
                val clientVer = when (signMode) {
                    KugouSignMode.ANDROID_STANDARD -> STD_CLIENT_VER
                    KugouSignMode.CONCEPT_11621 -> CONCEPT_CLIENT_VER
                    else -> LITE_CLIENT_VER
                }
                mergedParams["dfid"] = id.dfid
                mergedParams["mid"] = id.mid
                mergedParams["uuid"] = "-"
                mergedParams["appid"] = appId
                mergedParams["clientver"] = clientVer
                mergedParams["clienttime"] = clientTimeSec.toString()
                if (id.token.isNotEmpty()) mergedParams["token"] = id.token
                if (id.userid.isNotEmpty() && id.userid != "0") mergedParams["userid"] = id.userid
            }
            params.forEach { (k, v) ->
                if (v != null) mergedParams[k] = stringifyParamValue(v)
            }
            if (encryptKey) {
                val hash = mergedParams["hash"].orEmpty()
                val mid = mergedParams["mid"] ?: id.mid
                val uid = mergedParams["userid"] ?: id.userid
                val appId = mergedParams["appid"] ?: LITE_APP_ID
                mergedParams["key"] = signKey(hash, mid, uid, appId, lite = signMode != KugouSignMode.ANDROID_STANDARD)
            }
            if (!mergedParams.containsKey("signature")) {
                when (signMode) {
                    KugouSignMode.ANDROID_LITE -> mergedParams["signature"] = signatureAndroidParams(mergedParams, body, lite = true)
                    KugouSignMode.ANDROID_STANDARD -> mergedParams["signature"] = signatureAndroidParams(mergedParams, body, lite = false)
                    KugouSignMode.CONCEPT_11621 -> mergedParams["signature"] = signatureConceptAndroidParams(mergedParams, body)
                    KugouSignMode.WEB -> mergedParams["signature"] = signatureWebParams(mergedParams, body)
                    KugouSignMode.REGISTER -> mergedParams["signature"] = signatureRegisterParams(mergedParams)
                    KugouSignMode.NONE -> Unit
                }
            }

            val fullBase = resolveBaseUrl(baseUrl).trimEnd('/')
            val relPath = if (urlPath.startsWith("http://") || urlPath.startsWith("https://")) {
                urlPath
            } else {
                "$fullBase/${urlPath.trimStart('/')}"
            }
            val urlBuilder = relPath.toHttpUrl().newBuilder()
            mergedParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

            val rb = Request.Builder().url(urlBuilder.build())
            if (method.equals("POST", ignoreCase = true)) {
                rb.post(body.toRequestBody(contentType.toMediaType()))
            } else {
                rb.get()
            }

            if (!clearDefaultHeaders) {
                rb.header("User-Agent", DEFAULT_UA)
                rb.header("dfid", id.dfid)
                rb.header("mid", id.mid)
                rb.header("clienttime", mergedParams["clienttime"] ?: clientTimeSec.toString())
                rb.header("kg-rc", "1")
                rb.header("kg-thash", "5d816a0")
                rb.header("kg-rec", "1")
                rb.header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
            }
            if (id.token.isNotEmpty() || (id.userid.isNotEmpty() && id.userid != "0")) {
                rb.header(
                    "Cookie",
                    "KUGOU_API_PLATFORM=lite; token=${id.token}; userid=${id.userid}; dfid=${id.dfid}"
                )
            } else {
                rb.header("Cookie", "KUGOU_API_PLATFORM=lite; dfid=${id.dfid}")
            }
            extraHeaders.forEach { (k, v) -> rb.header(k, v) }

            val (code, respBody) = httpClient.newCall(rb.build()).awaitResponseBody()
            Result.success(code to respBody)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "requestRaw $urlPath failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * 云歌单加密服务请求（`cloudlist.service.kugou.com`，对齐 `util/request.js::createCloudRequest`）。
     */
    suspend fun cloudRequest(
        urlPath: String,
        payload: JSONObject,
        lite: Boolean = true,
        baseUrl: String = GATEWAY_BASE,
    ): Result<JSONObject> = cloudRequestRaw(
        urlPath = urlPath,
        payloadJson = payload.toString(),
        lite = lite,
        baseUrl = baseUrl,
    ).mapCatching { (code, text) ->
        parseUpstreamJson(urlPath, code, text).getOrThrow()
    }

    suspend fun cloudRequestRaw(
        urlPath: String,
        payloadJson: String,
        lite: Boolean = true,
        baseUrl: String = GATEWAY_BASE,
        aesKeyOverride: String? = null,
    ): Result<Pair<Int, String>> = withContext(Dispatchers.IO) {
        try {
            val id = currentIdentity()
            val uid = id.userid.toLongOrNull() ?: 0L
            val aes = aesKeyOverride ?: randomAlnum(6, lowerOnly = false)
            val md5 = md5Hex(aes)
            val aesKey = md5.substring(0, 16)
            val aesIv = md5.substring(16, 32)
            val clientTime = System.currentTimeMillis() / 1000
            val appId = if (lite) LITE_APP_ID else STD_APP_ID
            val clientVer = if (lite) LITE_CLIENT_VER else STD_CLIENT_VER
            val appKey = if (lite) ANDROID_LITE_SALT else ANDROID_STD_SALT
            val key = md5Hex("$appId$appKey$clientVer$clientTime").lowercase()

            val portraitJson = gson.toJson(
                linkedMapOf("aes" to aes, "uid" to uid, "token" to id.token)
            )
            val portrait = rsaPkcs1Hex(portraitJson, lite = lite).uppercase()

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
            )
            val encryptedBody = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))

            val fullBase = resolveBaseUrl(baseUrl).trimEnd('/')
            val url = "$fullBase/${urlPath.trimStart('/')}".toHttpUrl().newBuilder()
                .addQueryParameter("appid", appId)
                .addQueryParameter("clientver", clientVer)
                .addQueryParameter("mid", id.mid)
                .addQueryParameter("clienttime", clientTime.toString())
                .addQueryParameter("key", key)
                .addQueryParameter("dfid", id.dfid)
                .addQueryParameter("p", portrait)
                .build()

            val req = Request.Builder()
                .url(url)
                .post(encryptedBody.toRequestBody("application/json;charset=utf-8".toMediaType()))
                .header("x-router", "cloudlist.service.kugou.com")
                .header("dfid", id.dfid)
                .header("clienttime", clientTime.toString())
                .header("mid", id.mid)
                .header("kg-rc", "1")
                .header("kg-thash", "5d816a0")
                .header("kg-rec", "1")
                .header("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.bytes() ?: ByteArray(0)
                val decrypted = runCatching {
                    val dec = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    dec.init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
                        IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
                    )
                    String(dec.doFinal(raw), Charsets.UTF_8)
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: String(raw, Charsets.UTF_8)
                Result.success(resp.code to decrypted)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "cloudRequestRaw $urlPath failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * `collectservice.kugou.com` 加密收藏/取消收藏请求（用于 MV 收藏等）。
     */
    suspend fun collectRequest(
        urlPath: String,
        payload: JSONObject,
        uaSuffix: String = "MV/Care-wifi",
        baseUrl: String = "https://collectservice.kugou.com",
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val id = currentIdentity()
            val clientTime = System.currentTimeMillis() / 1000
            val uid = id.userid.toLongOrNull() ?: 0L
            val aes = playlistAesEncrypt(payload.toString())
            val pPlain = JSONObject()
                .put("aes", aes.key)
                .put("uid", uid)
                .put("token", id.token)
                .toString()
            val p = rsaPkcs1Hex(pPlain, lite = true).uppercase()
            val fullBase = resolveBaseUrl(baseUrl).trimEnd('/')
            val url = "$fullBase/${urlPath.trimStart('/')}".toHttpUrl().newBuilder()
                .addQueryParameter("clienttime", clientTime.toString())
                .addQueryParameter("mid", id.mid)
                .addQueryParameter("key", signParamsKey(clientTime.toString(), lite = true))
                .addQueryParameter("dfid", id.dfid)
                .addQueryParameter("clientver", LITE_CLIENT_VER)
                .addQueryParameter("appid", LITE_APP_ID)
                .addQueryParameter("p", p)
                .build()

            val req = Request.Builder()
                .url(url)
                .post(aes.rawBytes.toRequestBody("application/json".toMediaType()))
                .header("User-Agent", "Android9-1070-$LITE_CLIENT_VER-18-0-$uaSuffix")
                .header("KG-THash", randomAlnum(7, lowerOnly = true))
                .header("Cookie", "KUGOU_API_PLATFORM=lite; token=${id.token}; userid=${id.userid}")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.bytes() ?: ByteArray(0)
                val decrypted = runCatching { playlistAesDecrypt(raw, aes.key) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: String(raw, Charsets.UTF_8)
                parseUpstreamJson(urlPath, resp.code, decrypted)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "collectRequest $urlPath failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * 原始二进制上传（如自定义歌单封面 `http://imgphp.kugou.com/imageupload/stream.php`）。
     */
    suspend fun postRawBytes(
        url: String,
        params: Map<String, String>,
        bytes: ByteArray,
        contentType: String = "application/octet-stream",
        extraHeaders: Map<String, String> = emptyMap(),
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val resolved = if (baseUrlOverride != null && url.startsWith("http")) {
                val parsed = url.toHttpUrl()
                "${baseUrlOverride!!.trimEnd('/')}${parsed.encodedPath}"
            } else {
                url
            }
            val urlBuilder = resolved.toHttpUrl().newBuilder()
            params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            val rb = Request.Builder()
                .url(urlBuilder.build())
                .post(bytes.toRequestBody(contentType.toMediaType()))
            extraHeaders.forEach { (k, v) -> rb.header(k, v) }
            val (code, body) = httpClient.newCall(rb.build()).awaitResponseBody()
            parseUpstreamJson(url, code, body)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Multipart 图片上传（如用户头像上传 `http://upload.user.kugou.com/v2/upload`）。
     */
    suspend fun postMultipartFile(
        url: String,
        fieldName: String,
        fileName: String,
        bytes: ByteArray,
        mediaType: String = "image/jpeg",
        extraFormFields: Map<String, String> = emptyMap(),
        queryParams: Map<String, String> = emptyMap(),
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val resolved = if (baseUrlOverride != null && url.startsWith("http")) {
                val parsed = url.toHttpUrl()
                "${baseUrlOverride!!.trimEnd('/')}${parsed.encodedPath}"
            } else {
                url
            }
            val urlBuilder = resolved.toHttpUrl().newBuilder()
            queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            extraFormFields.forEach { (k, v) -> mb.addFormDataPart(k, v) }
            mb.addFormDataPart(fieldName, fileName, bytes.toRequestBody(mediaType.toMediaType()))
            val req = Request.Builder().url(urlBuilder.build()).post(mb.build()).build()
            val (code, body) = httpClient.newCall(req).awaitResponseBody()
            parseUpstreamJson(url, code, body)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseUpstreamJson(path: String, code: Int, body: String): Result<JSONObject> {
        val json = if (body.isNotEmpty()) runCatching { JSONObject(body) }.getOrNull() else null
        if (json != null && (json.has("error_code") || json.has("errcode") || json.has("status") || json.has("IsSuccess"))) {
            return Result.success(json)
        }
        if (code !in 200..299) {
            return Result.failure(IOException("$path HTTP $code: ${body.take(200)}"))
        }
        if (body.isEmpty()) {
            return Result.failure(IOException("$path empty response body"))
        }
        return if (json != null) {
            Result.success(json)
        } else {
            Result.failure(IOException("$path invalid JSON body: ${body.take(120)}"))
        }
    }
}

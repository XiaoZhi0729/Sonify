package yos.music.player.native

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class KugouUpstreamCryptoAndClientTest {
    private lateinit var server: MockWebServer
    private val gson = Gson()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        KugouUpstreamClient.baseUrlOverride = server.url("/").toString().trimEnd('/')
        KugouUpstreamClient.identityOverride = {
            KugouUpstreamClient.UpstreamIdentity(
                dfid = "dfid-test-001",
                mid = "12345678901234567890",
                guid = "550e8400-e29b-41d4-a716-446655440000",
                dev = "TESTDEV",
                mac = "02:00:00:00:00:00",
                token = "tok-abc-123",
                userid = "888888",
            )
        }
    }

    @After
    fun tearDown() {
        KugouUpstreamClient.baseUrlOverride = null
        KugouUpstreamClient.identityOverride = null
        server.shutdown()
    }

    @Test
    fun midCalculationMatchesMd5BigIntDecimal() {
        val guid = "550e8400-e29b-41d4-a716-446655440000"
        val mid = KugouUpstreamClient.calculateMid(guid)
        val expected = java.math.BigInteger(KugouUpstreamClient.md5Hex(guid), 16).toString(10)
        assertEquals(expected, mid)
        assertTrue(mid.all { it.isDigit() })
    }

    @Test
    fun signaturesMatchReferenceAlgorithms() {
        val params = mapOf("b" to "2", "a" to "1")
        val liteExpected = KugouUpstreamClient.md5Hex(
            "LnT6xpN3khm36zse0QzvmgTZ3waWdRSAa=1b=2{\"k\":1}LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"
        )
        assertEquals(
            liteExpected,
            KugouUpstreamClient.signatureAndroidParams(params, "{\"k\":1}", lite = true),
        )

        val stdExpected = KugouUpstreamClient.md5Hex(
            "OIlwieks28dk2k092lksi2UIkpa=1b=2{\"k\":1}OIlwieks28dk2k092lksi2UIkp"
        )
        assertEquals(
            stdExpected,
            KugouUpstreamClient.signatureAndroidParams(params, "{\"k\":1}", lite = false),
        )

        val webExpected = KugouUpstreamClient.md5Hex(
            "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwta=1b=2bodyNVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"
        )
        assertEquals(webExpected, KugouUpstreamClient.signatureWebParams(params, "body"))

        val regExpected = KugouUpstreamClient.md5Hex("1014121014")
        assertEquals(regExpected, KugouUpstreamClient.signatureRegisterParams(params))

        assertEquals(
            KugouUpstreamClient.md5Hex("musiccloundhash12320026ebd1ac3134c880bda6a2194537843caa0162e2e7"),
            KugouUpstreamClient.signCloudKey("hash123", "20026"),
        )
    }

    @Test
    fun aesAndPlaylistAesRoundtrip() {
        val plain = "{\"listid\":42,\"name\":\"测试歌单\"}"
        val enc = KugouUpstreamClient.aesCbcEncryptRandom(plain)
        assertEquals(16, enc.key.length)
        assertEquals(plain, KugouUpstreamClient.aesCbcDecryptHex(enc.hex, enc.key))

        val pl = KugouUpstreamClient.playlistAesEncrypt(plain)
        assertEquals(6, pl.key.length)
        assertEquals(plain, KugouUpstreamClient.playlistAesDecrypt(pl.rawBytes, pl.key))
    }

    @Test
    fun rsaVariantsProduceExpectedModulusHexLengths() {
        val payload = "{\"clienttime\":1700000000,\"token\":\"abc\"}"
        val rawLite = KugouUpstreamClient.rsaRawHex(payload, lite = true)
        val rawStd = KugouUpstreamClient.rsaRawHex(payload, lite = false)
        val pkcs1Lite = KugouUpstreamClient.rsaPkcs1Hex(payload, lite = true)
        val h5Hex = KugouUpstreamClient.h5ConceptRsaEncryptHex("{\"clienttime\":\"1700000000\",\"key\":\"0123456789abcdef\"}")

        assertEquals(256, rawLite.length)
        assertEquals(256, rawStd.length)
        assertEquals(256, pkcs1Lite.length)
        assertEquals(256, h5Hex.length)
        assertTrue(h5Hex.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun cloudRequestRawEncryptsBodyAndDecryptsResponseViaMockServer() = runBlocking {
        val aesKeySeed = "AbCdEf"
        val md5 = KugouUpstreamClient.md5Hex(aesKeySeed)
        val aesKey = md5.substring(0, 16)
        val aesIv = md5.substring(16, 32)
        val responseJson = "{\"status\":1,\"error_code\":0,\"data\":{\"listid\":999}}"

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
        )
        val encryptedResp = cipher.doFinal(responseJson.toByteArray(Charsets.UTF_8))

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(encryptedResp))
        )

        val payloadJson = gson.toJson(mapOf("total_ver" to 10L, "listid" to 999L, "name" to "新名字"))
        val res = KugouUpstreamClient.cloudRequestRaw(
            urlPath = "/v1/modify_list",
            payloadJson = payloadJson,
            lite = true,
            aesKeyOverride = aesKeySeed,
        )
        assertTrue(res.isSuccess)
        val (code, text) = res.getOrThrow()
        assertEquals(200, code)
        assertEquals(responseJson, text)

        val recorded = server.takeRequest()
        assertEquals("/v1/modify_list", recorded.requestUrl?.encodedPath)
        assertEquals("cloudlist.service.kugou.com", recorded.getHeader("x-router"))
        assertEquals("3116", recorded.requestUrl?.queryParameter("appid"))
        assertEquals("11440", recorded.requestUrl?.queryParameter("clientver"))
        assertEquals("dfid-test-001", recorded.requestUrl?.queryParameter("dfid"))
        assertEquals(256, recorded.requestUrl?.queryParameter("p")?.length)

        // 解密客户端发送的 AES-CBC 请求体并校验明文
        val dec = Cipher.getInstance("AES/CBC/PKCS5Padding")
        dec.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKey.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(aesIv.toByteArray(Charsets.UTF_8)),
        )
        val sentPlain = String(dec.doFinal(recorded.body.readByteArray()), Charsets.UTF_8)
        val sentObj = JsonParser.parseString(sentPlain).asJsonObject
        assertEquals(999L, sentObj.get("listid").asLong)
        assertEquals("新名字", sentObj.get("name").asString)
    }

    @Test
    fun requestRawAttachesExpectedConceptSignatureAndHeaders() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"status\":1,\"data\":{\"ok\":true}}")
        )
        val res = KugouUpstreamClient.requestRaw(
            urlPath = "/concepts/v1/ai/free_tab_config",
            method = "GET",
            signMode = KugouSignMode.CONCEPT_11621,
            clientTimeSec = 1700000000L,
        )
        assertTrue(res.isSuccess)
        val recorded = server.takeRequest()
        val url = recorded.requestUrl!!
        assertEquals("3116", url.queryParameter("appid"))
        assertEquals("11621", url.queryParameter("clientver"))
        assertEquals("1700000000", url.queryParameter("clienttime"))
        assertEquals("888888", url.queryParameter("userid"))
        assertNotNull(url.queryParameter("signature"))
        assertEquals(32, url.queryParameter("signature")!!.length)
        assertTrue(recorded.getHeader("Cookie")?.contains("KUGOU_API_PLATFORM=lite") == true)
    }

    @Test
    fun imageMagicByteValidationAcceptsValidAndRejectsInvalid() {
        val fakePng = ByteArray(16)
        fakePng[0] = 0x89.toByte()
        fakePng[1] = 0x50
        fakePng[2] = 0x4E
        fakePng[3] = 0x47
        assertTrue(isSupportedImageBytes(fakePng))

        val bad = "not-an-image".toByteArray()
        assertFalse(isSupportedImageBytes(bad))
    }
}

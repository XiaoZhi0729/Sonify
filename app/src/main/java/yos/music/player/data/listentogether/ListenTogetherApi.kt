package yos.music.player.data.listentogether

import com.google.gson.Gson
import yos.music.player.native.KugouApiService
import java.util.concurrent.atomic.AtomicInteger

/** 一起听业务异常（code=0 表示网络/协议级失败）。 */
class ListenTogetherApiError(
    override val message: String,
    val code: Int = 0,
    val payload: Any? = null,
) : Exception(message)

/** 已验证错误码 → 中文文案（20002 在房间域为「群组不存在」，鉴权失败为 51002）。 */
fun listenTogetherErrorMessage(code: Int): String = when (code) {
    51002 -> "请先登录后再使用一起听"
    20003 -> "房间音乐配置不完整"
    20006 -> "账号当前已有未结束的一起听会话"
    55004 -> "已达到房间创建上限，请先管理已有房间"
    55006 -> "房间不存在或已解散"
    else -> if (code > 0) "一起听服务暂不可用（$code）" else "一起听服务暂不可用"
}

private val CHINESE_CHAR_REGEX = Regex("[\u4e00-\u9fa5]")

/** 转为可直接展示给用户的中文错误文案。 */
fun listenTogetherErrorText(error: ListenTogetherApiError): String {
    val msg = error.message.trim()
    if (msg.isNotEmpty() && CHINESE_CHAR_REGEX.containsMatchIn(msg)) return msg
    return listenTogetherErrorMessage(error.code)
}

/** 解散类错误判定：55006 / 20005，或 20002 且文案表明房间不存在。 */
fun isDissolvedRoomError(error: Throwable): Boolean {
    if (error !is ListenTogetherApiError) return false
    if (error.code == 55006 || error.code == 20005) return true
    if (error.code == 20002) {
        val hints = listOf("群组不存在", "已解散", "房间不存在")
        if (hints.any { error.message.contains(it) }) return true
        val raw = error.payload?.toString().orEmpty()
        if (hints.any { raw.contains(it) }) return true
    }
    return false
}

/** 20006 会话冲突判定（join/create 收到后查会话恢复）。 */
fun isSessionConflictError(error: Throwable): Boolean =
    error is ListenTogetherApiError && error.code == 20006

/** 业务成功判定（HTTP 200 ≠ 成功：status == 0 或 error_code != 0 均抛业务异常）。 */
fun ensureListenTogetherSuccess(payload: Any?): Map<String, Any?>? {
    val rec = asRecord(parseJsonValue(payload)) ?: return null
    val code = readInt(rec, listOf("error_code", "errcode", "err_code"), 0)
    val status = readInt(rec, listOf("status"), 1)
    if (status != 0 && code == 0) return rec
    val msg = readString(rec, listOf("error_msg", "error", "msg"))
    throw ListenTogetherApiError(
        message = msg.ifEmpty { listenTogetherErrorMessage(code) },
        code = code,
        payload = rec,
    )
}

private val requestSequence = AtomicInteger(0)

/** 防缓存时间戳：毫秒 + 3 位递增序列号。 */
fun buildCacheBustingTimestamp(
    nowMs: Long = System.currentTimeMillis(),
    seq: Int? = null,
): String {
    val s = (seq ?: requestSequence.incrementAndGet()) % 1000
    val safeSeq = if (s < 0) s + 1000 else s
    return "$nowMs${safeSeq.toString().padStart(3, '0')}"
}

/** 一起听接口契约（不含聊天，聚焦广场/房管/同步播放/点歌）。 */
interface ListenTogetherApi {
    suspend fun gentingSquare(page: Int = 1, pageSize: Int = 20): Map<String, Any?>?
    suspend fun recommendRooms(page: Int = 1, pageSize: Int = 20): Map<String, Any?>?
    suspend fun roomHistory(lastId: Int = 0): Map<String, Any?>?
    suspend fun createdRooms(): Map<String, Any?>?

    suspend fun createMusicRoom(
        roomName: String,
        backgroundUrl: String = "",
        roomPrivacy: Int = 2,
        capacity: Int = 5,
    ): Map<String, Any?>?

    suspend fun joinRoom(roomId: String): Map<String, Any?>?
    suspend fun roomStatus(roomId: String = ""): Map<String, Any?>?
    suspend fun roomState(roomId: String): Map<String, Any?>?
    suspend fun heartbeat(roomId: String): Map<String, Any?>?
    suspend fun leaveRoom(roomId: String): Map<String, Any?>?
    suspend fun dismissRoom(roomId: String): Map<String, Any?>?

    suspend fun roomDetail(roomId: String): Map<String, Any?>?
    suspend fun members(roomId: String, page: Int = 1, pageSize: Int = 100): Map<String, Any?>?
    suspend fun initializeRoom(
        roomId: String,
        audios: List<Map<String, Any>>,
        progressInfo: Map<String, Any>? = null,
    ): Map<String, Any?>?

    suspend fun syncPlayer(roomId: String): Map<String, Any?>?
    suspend fun playlist(roomId: String, cursorAudio: Map<String, Any>? = null): Map<String, Any?>?
    suspend fun recentPlaylist(roomId: String): Map<String, Any?>?
    suspend fun playbackUrl(roomId: String, hash: String, mixSongId: String): Map<String, Any?>?
    suspend fun switchSong(
        roomId: String,
        hash: String,
        mixSongId: String,
        listVersion: String,
        isAuto: Boolean = false,
    ): Map<String, Any?>?

    suspend fun playerOperation(
        roomId: String,
        action: Int,
        playMode: Int = 1,
        progressSec: Int = 0,
        playing: Boolean = true,
    ): Map<String, Any?>?

    suspend fun orderSong(roomId: String, hash: String, mixSongId: String): Map<String, Any?>?
    suspend fun songOrderList(roomId: String): Map<String, Any?>?
    suspend fun removeSong(
        roomId: String,
        hash: String,
        mixSongId: String,
        orderUserId: String,
    ): Map<String, Any?>?

    suspend fun musicAdd(
        roomId: String,
        audios: List<Map<String, Any>>,
        listVersion: String,
        orderUserId: String? = null,
        progressInfo: Map<String, Any>? = null,
    ): Map<String, Any?>?

    /** 房间聊天发送消息（/listen/together/chat operation=send）。 */
    suspend fun chatSend(
        roomId: String,
        message: String,
        nickname: String = "",
        img: String = "",
        msgType: Int = 801,
        biz: Int = 1009,
    ): Map<String, Any?>? = null

    /** 房间聊天历史消息（/listen/together/chat operation=history）。 */
    suspend fun chatHistory(
        roomId: String,
        maxId: String = "0",
        pageSize: Int = 20,
        biz: Int = 1009,
    ): Map<String, Any?>? = null
}

/** 默认实现：直连本地 Rust KugouApiService。 */
class KugouListenTogetherApi(
    private val serviceProvider: () -> KugouApiService = { KugouApiService.getInstance() },
) : ListenTogetherApi {

    companion object {
        private const val ENDPOINT_ROOM = "/listen/together/room"
        private const val ENDPOINT_MUSIC = "/listen/together/music"
        private const val ENDPOINT_STUDY = "/listen/together/study"
        private const val ENDPOINT_DISCOVERY = "/listen/together/discovery"
        private const val ENDPOINT_CHAT = "/listen/together/chat"
        private const val BIZ_MUSIC_ROOM = 1009
        private val gson = Gson()
    }

    private suspend fun call(
        endpoint: String,
        operation: String,
        body: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?>? {
        val bodyJson = gson.toJson(body)
        val result = serviceProvider().postListenTogether(
            path = endpoint,
            operation = operation,
            timestamp = buildCacheBustingTimestamp(),
            bodyJson = bodyJson,
        )
        val (httpCode, rawBody) = result.getOrElse { err ->
            val msg = err.message?.trim().orEmpty()
            throw ListenTogetherApiError(
                message = msg.ifEmpty { "一起听网络请求失败" },
                code = 0,
                payload = err,
            )
        }
        val parsed = parseJsonValue(rawBody)
        if (parsed is Map<*, *>) {
            return ensureListenTogetherSuccess(parsed)
        }
        if (httpCode !in 200..299) {
            throw ListenTogetherApiError("一起听服务请求失败（HTTP $httpCode）", 0, rawBody)
        }
        return null
    }

    override suspend fun gentingSquare(page: Int, pageSize: Int): Map<String, Any?>? =
        call(
            ENDPOINT_DISCOVERY,
            "genting_square",
            mapOf("page" to page, "pagesize" to pageSize, "order_type" to 1),
        )

    override suspend fun recommendRooms(page: Int, pageSize: Int): Map<String, Any?>? =
        call(
            ENDPOINT_MUSIC,
            "list",
            mapOf("page" to page, "pagesize" to pageSize, "loop_pick" to 0, "tags" to ""),
        )

    override suspend fun roomHistory(lastId: Int): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "history", mapOf("last_id" to lastId))

    override suspend fun createdRooms(): Map<String, Any?>? =
        call(ENDPOINT_STUDY, "created_rooms")

    override suspend fun createMusicRoom(
        roomName: String,
        backgroundUrl: String,
        roomPrivacy: Int,
        capacity: Int,
    ): Map<String, Any?>? = call(
        ENDPOINT_ROOM,
        "create",
        buildMap {
            put("biz", BIZ_MUSIC_ROOM)
            put("introduction", roomName.trim())
            put("room_privacy", roomPrivacy)
            put("capacity", capacity)
            if (backgroundUrl.isNotEmpty()) put("background_url", backgroundUrl)
        },
    )

    override suspend fun joinRoom(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "join", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun roomStatus(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "status", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun roomState(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "state", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun heartbeat(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "heartbeat", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun leaveRoom(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "leave", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun dismissRoom(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_ROOM, "dismiss", mapOf("room_id" to roomId, "biz" to BIZ_MUSIC_ROOM))

    override suspend fun roomDetail(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "detail", mapOf("room_id" to roomId))

    override suspend fun members(roomId: String, page: Int, pageSize: Int): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "members", mapOf("room_id" to roomId, "page" to page, "pagesize" to pageSize))

    override suspend fun initializeRoom(
        roomId: String,
        audios: List<Map<String, Any>>,
        progressInfo: Map<String, Any>?,
    ): Map<String, Any?>? = call(
        ENDPOINT_MUSIC,
        "initialize",
        buildMap {
            put("room_id", roomId)
            put("sendall", 1)
            put("audios", audios.take(50))
            if (progressInfo != null) put("progress_info", progressInfo)
        },
    )

    override suspend fun syncPlayer(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "sync_player", mapOf("room_id" to roomId))

    override suspend fun playlist(roomId: String, cursorAudio: Map<String, Any>?): Map<String, Any?>? =
        call(
            ENDPOINT_MUSIC,
            "playlist",
            buildMap {
                put("room_id", roomId)
                put("pagesize", PLAYLIST_PAGE_SIZE)
                if (cursorAudio != null) put("audio", cursorAudio)
            },
        )

    override suspend fun recentPlaylist(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "recent_playlist", mapOf("room_id" to roomId))

    override suspend fun playbackUrl(roomId: String, hash: String, mixSongId: String): Map<String, Any?>? =
        call(
            ENDPOINT_MUSIC,
            "playback_url",
            mapOf("room_id" to roomId, "hash" to hash, "mixsongid" to mixSongId),
        )

    override suspend fun switchSong(
        roomId: String,
        hash: String,
        mixSongId: String,
        listVersion: String,
        isAuto: Boolean,
    ): Map<String, Any?>? = call(
        ENDPOINT_MUSIC,
        "switch_song",
        mapOf(
            "room_id" to roomId,
            "act_type" to 1,
            "list_version" to listVersion,
            "is_auto" to if (isAuto) 1 else 0,
            "hash" to hash,
            "mixsongid" to mixSongId,
        ),
    )

    override suspend fun playerOperation(
        roomId: String,
        action: Int,
        playMode: Int,
        progressSec: Int,
        playing: Boolean,
    ): Map<String, Any?>? = call(
        ENDPOINT_MUSIC,
        "player_operation",
        buildMap {
            put("room_id", roomId)
            put("action", action)
            if (action == 1) put("play_mode", playMode)
            if (action == 2) put("progress", progressSec)
            if (action == 3) put("pause", if (playing) 1 else 2)
        },
    )

    override suspend fun orderSong(roomId: String, hash: String, mixSongId: String): Map<String, Any?>? =
        call(
            ENDPOINT_MUSIC,
            "order_song",
            mapOf("room_id" to roomId, "hash" to hash, "mixsongid" to mixSongId),
        )

    override suspend fun songOrderList(roomId: String): Map<String, Any?>? =
        call(ENDPOINT_MUSIC, "song_order_list", mapOf("room_id" to roomId))

    override suspend fun removeSong(
        roomId: String,
        hash: String,
        mixSongId: String,
        orderUserId: String,
    ): Map<String, Any?>? = call(
        ENDPOINT_MUSIC,
        "remove_song",
        mapOf(
            "room_id" to roomId,
            "hash" to hash,
            "mixsongid" to mixSongId,
            "order_userid" to orderUserId,
        ),
    )

    override suspend fun musicAdd(
        roomId: String,
        audios: List<Map<String, Any>>,
        listVersion: String,
        orderUserId: String?,
        progressInfo: Map<String, Any>?,
    ): Map<String, Any?>? {
        val hasRequester = !orderUserId.isNullOrEmpty()
        return call(
            ENDPOINT_MUSIC,
            "music_add",
            buildMap {
                put("room_id", roomId)
                put("action", if (hasRequester) 4 else 1)
                put("list_version", listVersion)
                put("sendall", 1)
                put("audios", audios.take(50))
                if (progressInfo != null) put("progress_info", progressInfo)
                if (hasRequester) {
                    put("order_userid", orderUserId!!)
                    put("source", 1)
                }
            },
        )
    }

    override suspend fun chatSend(
        roomId: String,
        message: String,
        nickname: String,
        img: String,
        msgType: Int,
        biz: Int,
    ): Map<String, Any?>? = call(
        ENDPOINT_CHAT,
        "send",
        mapOf(
            "biz" to biz,
            "groupid" to roomId,
            "room_id" to roomId,
            "msgtype" to msgType,
            "nickname" to nickname,
            "img" to img,
            "alert" to message,
            "message" to message,
        ),
    )

    override suspend fun chatHistory(
        roomId: String,
        maxId: String,
        pageSize: Int,
        biz: Int,
    ): Map<String, Any?>? = call(
        ENDPOINT_CHAT,
        "history",
        mapOf(
            "biz" to biz,
            "groupid" to roomId,
            "room_id" to roomId,
            "maxid" to maxId,
            "pagesize" to pageSize.toString(),
        ),
    )
}

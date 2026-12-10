package yos.music.player.data.listentogether

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.net.URLDecoder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// ===========================================================================
// 通用防御式 JSON 读取与纯函数逻辑（无 Android 依赖，可直接 JVM 单测）
// ===========================================================================

const val UNKNOWN_ROOM_SONG_TITLE = "未知歌曲"
const val UNKNOWN_ROOM_ARTIST_NAME = "未知歌手"

/** 把 Gson JsonElement 转为纯 Kotlin Map/List/基础类型。 */
fun jsonElementToAny(el: JsonElement?): Any? {
    if (el == null || el.isJsonNull) return null
    return when {
        el.isJsonPrimitive -> {
            val p: JsonPrimitive = el.asJsonPrimitive
            when {
                p.isBoolean -> p.asBoolean
                p.isNumber -> {
                    val raw = p.asString
                    if (raw.contains('.') || raw.contains('e', ignoreCase = true)) {
                        p.asDouble
                    } else {
                        runCatching { p.asLong }.getOrElse { p.asDouble }
                    }
                }
                else -> p.asString
            }
        }
        el.isJsonObject -> {
            val obj: JsonObject = el.asJsonObject
            val map = LinkedHashMap<String, Any?>()
            for ((k, v) in obj.entrySet()) {
                map[k] = jsonElementToAny(v)
            }
            map
        }
        el.isJsonArray -> {
            val arr: JsonArray = el.asJsonArray
            val list = ArrayList<Any?>(arr.size())
            for (item in arr) {
                list.add(jsonElementToAny(item))
            }
            list
        }
        else -> null
    }
}

/** 把 JSON 字符串解析为纯 Kotlin 对象；不是 JSON 字符串或解析失败时原样返回。 */
fun parseJsonValue(v: Any?): Any? {
    if (v is String) {
        val s = v.trim()
        if (s.isEmpty()) return v
        if (!s.startsWith('{') && !s.startsWith('[')) return v
        return runCatching { jsonElementToAny(JsonParser.parseString(s)) }.getOrDefault(v)
    }
    return v
}

/** 转为 Map<String, Any?>（失败返回 null）。 */
fun asRecord(v: Any?): Map<String, Any?>? {
    val map = v as? Map<*, *> ?: return null
    val out = LinkedHashMap<String, Any?>(map.size)
    for ((k, value) in map) {
        if (k != null) out[k.toString()] = value
    }
    return out
}

/** 递归解开 data 包裹层（最多 5 层），中间的 JSON 字符串也解析。 */
fun unwrapListenPayload(payload: Any?): Any? {
    var value = parseJsonValue(payload)
    repeat(5) {
        val rec = asRecord(value) ?: return value
        if (!rec.containsKey("data")) return value
        value = parseJsonValue(rec["data"])
    }
    return value
}

/** 多候选 key 读取字符串（String/Number 均接受，去首尾空格）。 */
fun readString(rec: Map<*, *>, keys: List<String>): String {
    for (k in keys) {
        val v = rec[k]
        if (v is String && v.trim().isNotEmpty()) return v.trim()
        if (v is Number) {
            val d = v.toDouble()
            return if (d == floor(d) && !d.isInfinite() && !d.isNaN()) {
                v.toLong().toString()
            } else {
                v.toString()
            }
        }
    }
    return ""
}

/**
 * 封面 URL 归一化：
 * 1. http → https
 * 2. `{size}` 替换为具体尺寸
 * 3. 旧域名 c1.kgimg.com → imge.kugou.com
 */
fun normalizeListenCoverUrl(url: String?, size: Int = 400): String {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    var cover = if (raw.startsWith("http://")) "https://${raw.removePrefix("http://")}" else raw
    if (cover.contains("{size}")) {
        cover = cover.replace("{size}", size.toString())
    }
    return cover.replaceFirst("c1.kgimg.com", "imge.kugou.com")
}

/** 多候选 key 读取 Int（可解析数字字符串也接受）。 */
fun readInt(rec: Map<*, *>, keys: List<String>, fallback: Int = 0): Int =
    readOptionalInt(rec, keys) ?: fallback

/** 多候选 key 读取 Long（支持 13 位时间戳）。 */
fun readLong(rec: Map<*, *>, keys: List<String>, fallback: Long = 0L): Long {
    for (k in keys) {
        val v = rec[k]
        if (v is Number) return v.toLong()
        if (v is String && v.trim().isNotEmpty()) {
            v.trim().toLongOrNull()?.let { return it }
            v.trim().toDoubleOrNull()?.let { return it.toLong() }
        }
    }
    return fallback
}

/** 多候选 key 读取 Int，全部缺失/非法返回 null（区分「0」与「缺失」）。 */
fun readOptionalInt(rec: Map<*, *>, keys: List<String>): Int? {
    for (k in keys) {
        if (!rec.containsKey(k)) continue
        val v = rec[k]
        if (v is Number) return v.toInt()
        if (v is String && v.trim().isNotEmpty()) {
            v.trim().toIntOrNull()?.let { return it }
            v.trim().toDoubleOrNull()?.let { return it.toInt() }
        }
    }
    return null
}

/** 多候选 key 读取布尔（0/1、"0"/"1"、Boolean 均接受）。 */
fun readBool(rec: Map<*, *>, fallback: Boolean, keys: List<String>): Boolean {
    for (k in keys) {
        when (val v = rec[k]) {
            is Boolean -> return v
            is Number -> if (v.toInt() == 0) return false else if (v.toInt() == 1) return true
            "0" -> return false
            "1" -> return true
        }
    }
    return fallback
}

private val EXTRACT_LIST_KEYS = listOf(
    "list",
    "songs",
    "song_info",
    "song_infos",
    "songs_info",
    "audios",
    "items",
    "members",
    "member_list",
    "user_list",
    "audio_list",
    "music_list",
    "rooms",
    "room_list",
    "messages",
    "msg_list",
    "infos",
)

private val EXTRACT_NESTED_KEYS = listOf("info", "room_info", "member_info")

/** 从 payload 中提取对象数组。 */
fun extractList(payload: Any?): List<Map<String, Any?>> {
    val data = unwrapListenPayload(payload)
    if (data is List<*>) {
        return data.mapNotNull { asRecord(it) }
    }
    val rec = asRecord(data) ?: return emptyList()
    for (k in EXTRACT_LIST_KEYS) {
        val parsed = parseJsonValue(rec[k])
        if (parsed is List<*>) {
            return parsed.mapNotNull { asRecord(it) }
        }
    }
    for (k in EXTRACT_NESTED_KEYS) {
        if (!rec.containsKey(k)) continue
        val nested = extractList(rec[k])
        if (nested.isNotEmpty()) return nested
    }
    return emptyList()
}

private val ROOM_ID_KEYS = listOf("groupid", "group_id", "room_id", "roomid")

/** 从 payload 任意深度提取房间号。 */
fun extractRoomId(payload: Any?, depth: Int = 0): String {
    if (depth > 6 || payload == null) return ""
    if (depth == 0 && (payload is String || payload is Number)) {
        return payload.toString().trim()
    }
    val rec = asRecord(payload)
    if (rec != null) {
        val direct = readString(rec, ROOM_ID_KEYS)
        if (direct.isNotEmpty()) return direct
        for (v in rec.values) {
            if (v is Map<*, *> || v is List<*>) {
                val nested = extractRoomId(v, depth + 1)
                if (nested.isNotEmpty()) return nested
            }
        }
    } else if (payload is List<*>) {
        for (item in payload) {
            if (item is Map<*, *> || item is List<*>) {
                val nested = extractRoomId(item, depth + 1)
                if (nested.isNotEmpty()) return nested
            }
        }
    }
    return ""
}

/** 从 payload 任意深度读取指定 key 的第一个非空字符串（支持字符串数组）。 */
fun readNestedString(payload: Any?, key: String, depth: Int = 0): String {
    if (depth > 6 || payload == null) return ""
    when (payload) {
        is Map<*, *> -> {
            val v = payload[key]
            if (v is String && v.trim().isNotEmpty()) return v.trim()
            if (v is Number) return v.toLong().toString()
            if (v is List<*>) {
                for (item in v) {
                    if (item is String && item.trim().isNotEmpty()) return item.trim()
                    if (item is Number) return item.toLong().toString()
                }
            }
            for (child in payload.values) {
                val nested = readNestedString(child, key, depth + 1)
                if (nested.isNotEmpty()) return nested
            }
        }
        is List<*> -> {
            for (item in payload) {
                val nested = readNestedString(item, key, depth + 1)
                if (nested.isNotEmpty()) return nested
            }
        }
    }
    return ""
}

/** 收集 payload 任意深度 key 为 [key] 的全部非空字符串值（含字符串数组）。 */
fun collectNestedStringValues(payload: Any?, key: String, depth: Int = 0): List<String> {
    if (depth > 6 || payload == null) return emptyList()
    val out = ArrayList<String>()
    when (payload) {
        is Map<*, *> -> {
            val v = payload[key]
            if (v is String && v.trim().isNotEmpty()) out.add(v.trim())
            if (v is List<*>) {
                for (item in v) {
                    if (item is String && item.trim().isNotEmpty()) out.add(item.trim())
                }
            }
            for (child in payload.values) {
                out.addAll(collectNestedStringValues(child, key, depth + 1))
            }
        }
        is List<*> -> {
            for (item in payload) {
                out.addAll(collectNestedStringValues(item, key, depth + 1))
            }
        }
    }
    return out
}

/** 从 payload 任意深度读取指定 key 的第一个正整数。 */
fun readNestedInt(payload: Any?, key: String, depth: Int = 0): Int {
    if (depth > 6 || payload == null) return 0
    when (payload) {
        is Map<*, *> -> {
            val v = payload[key]
            if (v is Number && v.toInt() > 0) return v.toInt()
            if (v is String) {
                v.trim().toIntOrNull()?.takeIf { it > 0 }?.let { return it }
            }
            for (child in payload.values) {
                val n = readNestedInt(child, key, depth + 1)
                if (n > 0) return n
            }
        }
        is List<*> -> {
            for (item in payload) {
                val n = readNestedInt(item, key, depth + 1)
                if (n > 0) return n
            }
        }
    }
    return 0
}

/** 任意深度查找布尔 flag（room_state / is_owner 等）：1 / "1" / true 视为真。 */
fun readNestedFlag(payload: Any?, key: String, depth: Int = 0): Boolean {
    if (depth > 6 || payload == null) return false
    when (payload) {
        is Map<*, *> -> {
            if (payload.containsKey(key)) {
                val v = payload[key]
                return v == 1 || v == 1L || v == "1" || v == true
            }
            for (child in payload.values) {
                if (readNestedFlag(child, key, depth + 1)) return true
            }
        }
        is List<*> -> {
            for (item in payload) {
                if (readNestedFlag(item, key, depth + 1)) return true
            }
        }
    }
    return false
}

/** 房间域 room_state 明确判定为已关闭/解散（存在 room_state 字段且值不为 1）。 */
fun isRoomStateDissolved(payload: Map<String, Any?>?): Boolean {
    if (payload == null) return false
    val hasStateKey = readNestedString(payload, "room_state").isNotEmpty()
    if (!hasStateKey) return false
    return readNestedInt(payload, "room_state") != 1
}

/** 房间域 room_state 明确判定为存活（room_state == 1）。 */
fun isRoomStateAlive(payload: Map<String, Any?>?): Boolean {
    if (payload == null) return false
    return readNestedInt(payload, "room_state") == 1
}

/** 秒/毫秒归一：>10000 视为毫秒，否则按秒转毫秒。 */
fun toMs(raw: Long): Long = if (raw > 10000L) raw else raw * 1000L

private val KUGOU_PRIVATE_AUDIO_EXT =
    Regex("""\.(?:kgs|kgm|kgma|kgg|vpr)(?=$|[/?#&])""", RegexOption.IGNORE_CASE)

/** 判断是否为酷狗私有加密音频格式地址（含 URL 编码变体）。 */
fun isKugouPrivateAudioUrl(url: String): Boolean {
    val normalized = url.trim()
    if (normalized.isEmpty()) return false
    if (KUGOU_PRIVATE_AUDIO_EXT.containsMatchIn(normalized)) return true
    return runCatching {
        KUGOU_PRIVATE_AUDIO_EXT.containsMatchIn(URLDecoder.decode(normalized, "UTF-8"))
    }.getOrDefault(false)
}

/** 从房间授权候选 URL 中挑出第一条本机可解码的 HTTP(S) 地址。 */
fun pickPlayableRoomAudioUrl(urls: List<String>): String {
    for (url in urls) {
        val trimmed = url.trim()
        if ((trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
            !isKugouPrivateAudioUrl(trimmed)
        ) {
            return trimmed
        }
    }
    return ""
}

// ===========================================================================
// 领域模型
// ===========================================================================

/** 广场/我的房间列表中的众乐房摘要。 */
data class MusicRoomBrief(
    val roomId: String,
    val name: String,
    val notice: String,
    val backgroundUrl: String,
    val currentSongCover: String,
    val memberCount: Int,
    val capacity: Int,
    val ownerId: String,
    val ownerName: String,
    val currentSongName: String,
    val currentArtistName: String,
    val closed: Boolean,
) {
    /** 卡片缩略图：优先当前播放歌曲封面，缺失回落房间背景图。 */
    val thumbnailUrl: String
        get() = if (currentSongCover.isNotEmpty()) currentSongCover else backgroundUrl

    companion object {
        fun fromJson(json: Map<String, Any?>): MusicRoomBrief {
            val base = LinkedHashMap<String, Any?>()
            asRecord(parseJsonValue(json["room_info"]))?.let { base.putAll(it) }
            asRecord(parseJsonValue(json["base_info"]))?.let { base.putAll(it) }
            base.putAll(json)

            val owner = LinkedHashMap<String, Any?>()
            owner.putAll(base)
            asRecord(json["user_info"])?.let { owner.putAll(it) }
            asRecord(json["owner_info"])?.let { owner.putAll(it) }
            asRecord(base["user_info"])?.let { owner.putAll(it) }
            asRecord(base["owner_info"])?.let { owner.putAll(it) }

            val song = LinkedHashMap<String, Any?>()
            asRecord(base["current_audio"])?.let { song.putAll(it) }
            asRecord(base["audio"])?.let { song.putAll(it) }
            asRecord(base["song_info"])?.let { song.putAll(it) }
            asRecord(json["current_audio"])?.let { song.putAll(it) }
            asRecord(json["audio"])?.let { song.putAll(it) }
            asRecord(json["song_info"])?.let { song.putAll(it) }

            val album = LinkedHashMap<String, Any?>()
            asRecord(song["album_info"])?.let { album.putAll(it) }
            asRecord(song["album"])?.let { album.putAll(it) }

            val songCover = readString(album, listOf("sizable_cover", "album_sizable_cover", "cover", "img"))
            val songCoverFallback = readString(song, listOf("sizable_cover", "cover", "img", "cover_url"))
            val hidden = readOptionalInt(base, listOf("is_hide"))
            val roomStatus = readOptionalInt(base, listOf("room_status"))
            val rawName = readString(base, listOf("room_name", "room_theme", "name"))
            val rawOwnerName = readString(owner, listOf("nick_name", "nickname", "owner_name"))
            val resolvedOwnerName = rawOwnerName.ifEmpty { "房主" }

            return MusicRoomBrief(
                roomId = readString(base, listOf("room_id", "roomid", "groupid", "id")),
                name = rawName.ifEmpty { "${resolvedOwnerName}的众乐房" },
                notice = readString(base, listOf("room_notice", "notice")),
                backgroundUrl = normalizeListenCoverUrl(
                    readString(base, listOf("bg_img", "background_url", "room_bg", "pic", "cover", "img"))
                ),
                currentSongCover = normalizeListenCoverUrl(
                    songCover.ifEmpty { songCoverFallback }
                ),
                memberCount = readOptionalInt(
                    base,
                    listOf("member_count", "online_count", "online_user_count", "all_user_count", "member_num")
                ) ?: 0,
                capacity = readOptionalInt(base, listOf("member_limit", "capacity")) ?: 0,
                ownerId = readString(owner, listOf("userid", "owner_id", "uid")),
                ownerName = resolvedOwnerName,
                currentSongName = readString(song, listOf("song_name", "songname", "audio_name")),
                currentArtistName = readString(song, listOf("author_name", "singer_name", "singername")),
                closed = when {
                    hidden != null -> hidden == 1
                    roomStatus != null -> roomStatus == 0
                    else -> false
                },
            )
        }

        fun byRoomId(roomId: String): MusicRoomBrief = MusicRoomBrief(
            roomId = roomId,
            name = "一起听房间",
            notice = "",
            backgroundUrl = "",
            currentSongCover = "",
            memberCount = 0,
            capacity = 0,
            ownerId = "",
            ownerName = "房主",
            currentSongName = "",
            currentArtistName = "",
            closed = false,
        )
    }
}

private fun isGenericRoomOwnerName(name: String): Boolean =
    name.isBlank() || name.trim() == "房主"

private fun isGenericRoomTitle(name: String): Boolean {
    val t = name.trim()
    return t.isEmpty() || t == "房主的众乐房" || t == "一起听房间"
}

/**
 * 合并房间摘要（详情接口字段残缺时回退到广场卡片摘要与成员列表，绝不把已拿到的真实房主名/封面/歌曲覆盖成「房主」或空值）。
 */
fun mergeRoomBriefPreferRicher(
    primary: MusicRoomBrief,
    fallback: MusicRoomBrief?,
    members: List<RoomMember> = emptyList(),
): MusicRoomBrief {
    val resolvedOwnerId = primary.ownerId
        .ifEmpty { fallback?.ownerId.orEmpty() }
        .ifEmpty { members.firstOrNull()?.userId.orEmpty() }

    val ownerMember = members.firstOrNull { resolvedOwnerId.isNotEmpty() && it.userId == resolvedOwnerId }
        ?: members.firstOrNull()

    val resolvedOwnerName = when {
        !isGenericRoomOwnerName(primary.ownerName) -> primary.ownerName
        fallback != null && !isGenericRoomOwnerName(fallback.ownerName) -> fallback.ownerName
        ownerMember != null && !isGenericRoomOwnerName(ownerMember.nickname) -> ownerMember.nickname
        else -> "房主"
    }

    val resolvedName = when {
        !isGenericRoomTitle(primary.name) -> primary.name
        fallback != null && !isGenericRoomTitle(fallback.name) -> fallback.name
        !isGenericRoomOwnerName(resolvedOwnerName) -> "${resolvedOwnerName}的众乐房"
        else -> primary.name.ifEmpty { fallback?.name.orEmpty().ifEmpty { "一起听房间" } }
    }

    return primary.copy(
        roomId = primary.roomId.ifEmpty { fallback?.roomId.orEmpty() },
        name = resolvedName,
        notice = primary.notice.ifEmpty { fallback?.notice.orEmpty() },
        backgroundUrl = primary.backgroundUrl.ifEmpty { fallback?.backgroundUrl.orEmpty() },
        currentSongCover = primary.currentSongCover.ifEmpty { fallback?.currentSongCover.orEmpty() },
        memberCount = maxOf(primary.memberCount, fallback?.memberCount ?: 0, members.size),
        capacity = if (primary.capacity > 0) primary.capacity else (fallback?.capacity ?: 0),
        ownerId = resolvedOwnerId,
        ownerName = resolvedOwnerName,
        currentSongName = primary.currentSongName.ifEmpty { fallback?.currentSongName.orEmpty() },
        currentArtistName = primary.currentArtistName.ifEmpty { fallback?.currentArtistName.orEmpty() },
    )
}

/**
 * 「我的房间」多源合并：created > detailed > history；去重、归属过滤并剔除已解散房间。
 */
fun mergeMyRooms(
    created: List<MusicRoomBrief>,
    detailed: List<MusicRoomBrief>,
    history: List<MusicRoomBrief>,
    selfUserId: String,
): List<MusicRoomBrief> {
    fun ownedBySelf(b: MusicRoomBrief): Boolean =
        selfUserId.isEmpty() || b.ownerId == selfUserId

    val byId = LinkedHashMap<String, MusicRoomBrief>()
    fun put(b: MusicRoomBrief, overwrite: Boolean) {
        if (b.roomId.isEmpty() || b.closed) return
        if (!overwrite && byId.containsKey(b.roomId)) return
        byId[b.roomId] = b
    }

    history.filter(::ownedBySelf).forEach { put(it, overwrite = false) }
    detailed.filter(::ownedBySelf).forEach { put(it, overwrite = true) }
    created.forEach { put(it, overwrite = true) }
    return byId.values.toList()
}

private val ROOM_SONG_FILE_EXT_PATTERN =
    Regex("""\.(mp3|flac|wav|ape|m4a|ogg|aac|wma|opus)$""", RegexOption.IGNORE_CASE)

/** 众乐房内歌曲。 */
data class RoomSong(
    val hash: String,
    val originalHash: String = "",
    val mixSongId: String = "",
    val name: String = "",
    val singer: String = "",
    val durationSeconds: Int = 0,
    val coverUrl: String = "",
    val orderUserId: String = "",
    val artistId: String = "",
    val albumId: String = "",
) {
    /** 剥离音频扩展名后缀的展示歌名。 */
    val displayName: String
        get() = name.replaceFirst(ROOM_SONG_FILE_EXT_PATTERN, "").ifBlank { UNKNOWN_ROOM_SONG_TITLE }

    val displaySinger: String
        get() = singer.ifBlank { UNKNOWN_ROOM_ARTIST_NAME }

    /** hash / originalHash / mixSongId 全键比对。 */
    fun sameAs(other: RoomSong): Boolean {
        val myHashes = buildSet {
            if (hash.isNotEmpty()) add(hash.lowercase())
            if (originalHash.isNotEmpty()) add(originalHash.lowercase())
        }
        val otherHashes = buildSet {
            if (other.hash.isNotEmpty()) add(other.hash.lowercase())
            if (other.originalHash.isNotEmpty()) add(other.originalHash.lowercase())
        }
        if (myHashes.any { it in otherHashes }) return true
        if (mixSongId.isNotEmpty() && mixSongId != "0" && mixSongId == other.mixSongId) return true
        return false
    }

    /** 是否对应远端快照正在播放的曲目。 */
    fun matchesRemote(remote: PlayerSyncState): Boolean {
        val remoteHash = remote.hash.lowercase()
        if (remoteHash.isNotEmpty() &&
            (hash.lowercase() == remoteHash ||
                (originalHash.isNotEmpty() && originalHash.lowercase() == remoteHash))
        ) {
            return true
        }
        return mixSongId.isNotEmpty() &&
            mixSongId != "0" &&
            remote.mixSongId.isNotEmpty() &&
            mixSongId == remote.mixSongId
    }

    fun toUploadAudioMap(): Map<String, Any> = linkedMapOf(
        "hash" to (if (originalHash.isNotEmpty()) originalHash else hash),
        "mixsongid" to mixSongId,
    )

    companion object {
        fun fromJson(json: Map<String, Any?>): RoomSong {
            val hash = readString(json, listOf("hash", "file_hash", "audio_hash"))
            val original = readString(json, listOf("genting_hash", "original_hash"))
            val rawDur = readLong(json, listOf("duration", "time_length", "timelength"))
            val durationSec = if (rawDur > 10000L) (rawDur / 1000L).toInt() else rawDur.toInt()
            return RoomSong(
                hash = hash.ifEmpty { original },
                originalHash = original,
                mixSongId = readString(
                    json,
                    listOf("mixsongid", "mixSongId", "mix_song_id", "album_audio_id", "genting_album_audio_id", "audio_id")
                ),
                name = readString(json, listOf("songname", "song_name", "filename", "name", "title")),
                singer = readString(json, listOf("singername", "singer_name", "singername_str", "singer")),
                durationSeconds = durationSec.coerceAtLeast(0),
                coverUrl = normalizeListenCoverUrl(
                    readString(
                        json,
                        listOf("img", "cover", "cover_url", "album_img", "album_sizable_cover", "sizable_cover")
                    )
                ),
                orderUserId = readString(json, listOf("order_userid", "userid")),
                artistId = readString(json, listOf("artist_id", "author_id", "singer_id", "singerid")),
                albumId = readString(json, listOf("album_id", "albumid", "albumId")),
            )
        }
    }
}

fun isUsefulRoomSongName(name: String): Boolean {
    val s = name.trim()
    if (s.isEmpty() || s == UNKNOWN_ROOM_SONG_TITLE) return false
    return !ROOM_SONG_FILE_EXT_PATTERN.containsMatchIn(s)
}

fun isUsefulRoomSongCover(url: String): Boolean = url.trim().isNotEmpty()

fun roomSongMetadataScore(s: RoomSong): Int =
    (if (isUsefulRoomSongName(s.name)) 2 else 0) +
        (if (s.singer.isNotEmpty()) 2 else 0) +
        (if (isUsefulRoomSongCover(s.coverUrl)) 3 else 0) +
        (if (s.durationSeconds > 0) 1 else 0) +
        (if (s.artistId.isNotEmpty()) 1 else 0) +
        (if (s.albumId.isNotEmpty()) 1 else 0)

/** 择优合并同一首歌的两条房间条目（身份字段缓存优先，展示字段评分择优）。 */
fun mergeRoomSongPreferRicher(cached: RoomSong, incoming: RoomSong): RoomSong {
    val incomingRicher = roomSongMetadataScore(incoming) > roomSongMetadataScore(cached)
    val rich = if (incomingRicher) incoming else cached
    val lean = if (incomingRicher) cached else incoming
    fun pick(of: (RoomSong) -> String, useful: (String) -> Boolean): String {
        val r = of(rich)
        if (useful(r)) return r
        val l = of(lean)
        return if (useful(l)) l else ""
    }
    return RoomSong(
        hash = cached.hash.ifEmpty { incoming.hash },
        originalHash = cached.originalHash.ifEmpty { incoming.originalHash },
        mixSongId = if (cached.mixSongId.isNotEmpty() && cached.mixSongId != "0") {
            cached.mixSongId
        } else {
            incoming.mixSongId
        },
        name = pick({ it.name }, ::isUsefulRoomSongName),
        singer = pick({ it.singer }) { it.trim().isNotEmpty() },
        durationSeconds = if (rich.durationSeconds > 0) rich.durationSeconds else lean.durationSeconds,
        coverUrl = pick({ it.coverUrl }, ::isUsefulRoomSongCover),
        orderUserId = cached.orderUserId.ifEmpty { incoming.orderUserId },
        artistId = cached.artistId.ifEmpty { incoming.artistId },
        albumId = cached.albumId.ifEmpty { incoming.albumId },
    )
}

/** 房间成员。 */
data class RoomMember(
    val userId: String,
    val nickname: String,
    val avatar: String,
    val studyStatus: Int = 0,
) {
    companion object {
        fun fromJson(json: Map<String, Any?>): RoomMember {
            val merged = LinkedHashMap<String, Any?>()
            asRecord(json["user_info"])?.let { merged.putAll(it) }
            asRecord(json["member_info"])?.let { merged.putAll(it) }
            merged.putAll(json)
            val nick = readString(merged, listOf("nick_name", "nickname", "username", "user_name", "name"))
            return RoomMember(
                userId = readString(merged, listOf("userid", "user_id", "uid", "id")),
                nickname = nick.ifEmpty { "房间成员" },
                avatar = normalizeListenCoverUrl(
                    readString(merged, listOf("user_pic", "avatar", "headimg", "head_img", "img", "pic"))
                ),
                studyStatus = readInt(merged, listOf("study_status")),
            )
        }
    }
}

/** 点歌请求条目。 */
data class OrderSongEntry(
    val song: RoomSong,
    val orderUserId: String,
    val orderNickname: String,
) {
    companion object {
        fun fromJson(json: Map<String, Any?>): OrderSongEntry {
            val songRec = asRecord(json["song_info"]) ?: json
            val userRec = asRecord(json["user_info"]) ?: emptyMap()
            val nick = readString(userRec, listOf("nick_name", "nickname", "name"))
            return OrderSongEntry(
                song = RoomSong.fromJson(songRec),
                orderUserId = readString(userRec, listOf("userid", "user_id", "uid")),
                orderNickname = nick.ifEmpty { "房间成员" },
            )
        }
    }
}

/** sync_player 返回的远端播放快照。 */
data class PlayerSyncState(
    val hash: String,
    val originalHash: String,
    val mixSongId: String,
    val isPlaying: Boolean,
    val progressMs: Long,
    val durationMs: Long,
    val listVersion: String,
    val updatedAtMs: Long,
) {
    companion object {
        fun fromJson(json: Map<String, Any?>, nowMs: Long = System.currentTimeMillis()): PlayerSyncState {
            val data = asRecord(json["data"]) ?: json
            val progressInfo = asRecord(parseJsonValue(data["progress_info"])) ?: emptyMap()
            val merged = LinkedHashMap<String, Any?>()
            asRecord(data["audio"])?.let { merged.putAll(it) }
            asRecord(data["current_audio"])?.let { merged.putAll(it) }
            asRecord(data["song"])?.let { merged.putAll(it) }
            merged.putAll(progressInfo)
            merged.putAll(data)

            val hash = readString(merged, listOf("hash", "file_hash", "audio_hash", "cur_song"))
            val original = readString(merged, listOf("genting_hash", "original_hash"))

            val stateStr = readString(merged, listOf("play_status", "playstate", "state", "status")).lowercase()
            val pausedByState = stateStr == "pause" || stateStr == "paused" || stateStr == "0"
            val pauseRaw = data["pause"] ?: merged["pause"]
            val playing = when {
                pauseRaw is Number -> pauseRaw.toInt() == 1
                pauseRaw is String && pauseRaw.trim().isNotEmpty() -> pauseRaw.trim() == "1"
                stateStr.isNotEmpty() -> !pausedByState
                else -> readBool(merged, true, listOf("is_playing", "isplay", "playing"))
            }

            val rawTs = readLong(data, listOf("timestamp", "server_timestamp", "server_time", "update_time"))
            val normTs = if (rawTs > 0L && rawTs < 10_000_000_000L) rawTs * 1000L else rawTs
            val updatedAt = if (normTs > 0L && abs(nowMs - normTs) <= 60_000L) normTs else nowMs

            val progress = readLong(
                merged,
                listOf("progress", "play_progress", "current_time", "current_position", "position", "play_pos", "play_time", "pos", "offset")
            )
            val duration = readLong(merged, listOf("duration_ms", "total_time_ms", "duration"))

            return PlayerSyncState(
                hash = hash.ifEmpty { original },
                originalHash = original,
                mixSongId = readString(merged, listOf("mixsongid", "mix_song_id", "album_audio_id", "audio_id")),
                isPlaying = playing,
                progressMs = if (progress > 0L) toMs(progress) else 0L,
                durationMs = if (duration > 0L) toMs(duration) else 0L,
                listVersion = readNestedString(json, "list_version"),
                updatedAtMs = updatedAt,
            )
        }
    }
}

// ===========================================================================
// 同步决策、进度投影、富化排序与成员兜底（纯函数，全单测覆盖）
// ===========================================================================

const val HEARTBEAT_INTERVAL_MS = 55_000L
const val FAST_POLL_INTERVAL_MS = 5_000L
const val SLOW_POLL_INTERVAL_MS = 15_000L

const val PLAYING_SYNC_DRIFT_TOLERANCE_MS = 8_000L
const val PAUSED_SYNC_DRIFT_TOLERANCE_MS = 1_500L
const val FORCE_SYNC_DRIFT_TOLERANCE_MS = 750L
const val SEEK_LATENCY_LEAD_CAP_MS = 10_000L
const val SEEK_LATENCY_SAMPLE_MIN_MS = 250L
const val SEEK_IDEMPOTENT_WINDOW_MS = 2_000L
const val OWNER_CONTROL_GRACE_MS = 3_000L
const val PLAYBACK_RETRY_BACKOFF_MS = 30_000L
const val PLAYLIST_CURSOR_BACKOFF_MS = 60_000L
const val PLAYLIST_LOAD_RETRY_BACKOFF_MS = 10_000L
const val APPLY_REMOTE_STALE_TIMEOUT_MS = 20_000L
const val PLAYLIST_MAX_PAGES = 20
const val PLAYLIST_PAGE_SIZE = 50

enum class SyncAction { NONE, SWITCH_SONG, SEEK, RESUME, PAUSE }

data class SyncDecision(
    val action: SyncAction,
    val targetHash: String? = null,
    val targetPositionMs: Long? = null,
)

enum class FollowLoadAction { PLAY, PAUSE, NONE }

enum class OwnerPlayRejection { HANDLED_BY_ROOM, NO_ROOM, NOT_IN_ROOM }

data class FollowTarget(
    val song: RoomSong,
    val fromPlaylist: Boolean,
)

data class SplitEnrichedResult(
    val pending: RoomSong?,
    val playlist: List<RoomSong>,
    val extra: List<RoomSong>,
)

/** 远端位置投影：播放中按 updatedAt 按整秒推进，暂停保持不变。 */
fun projectRemotePosition(remote: PlayerSyncState, nowMs: Long): Long {
    if (!remote.isPlaying) return remote.progressMs
    val elapsedSec = floor((nowMs - remote.updatedAtMs) / 1000.0).toLong()
    return remote.progressMs + if (elapsedSec > 0L) elapsedSec * 1000L else 0L
}

fun buildSeekKey(roomId: String, hash: String, updatedAtMs: Long, positionMs: Long): String =
    "$roomId:${hash.lowercase()}:$updatedAtMs:$positionMs"

fun shouldApplyRemoteSeek(
    targetMs: Long,
    playbackReady: Boolean,
    seekKey: String,
    lastSeekKey: String?,
    nowMs: Long,
    lastSeekAtMs: Long,
    idempotentWindowMs: Long = SEEK_IDEMPOTENT_WINDOW_MS,
): Boolean {
    if (targetMs <= 0L) return false
    if (!playbackReady) return false
    if (seekKey == lastSeekKey && nowMs - lastSeekAtMs < idempotentWindowMs) return false
    return true
}

fun seekLatencyLeadMs(ewmaMs: Long): Long = ewmaMs.coerceIn(0L, SEEK_LATENCY_LEAD_CAP_MS)

fun updateSeekLatencyEwma(currentMs: Long, elapsedMs: Long): Long {
    if (elapsedMs < SEEK_LATENCY_SAMPLE_MIN_MS) return currentMs
    if (currentMs <= 0L) return elapsedMs
    return (currentMs * 0.7 + elapsedMs * 0.3).roundToInt().toLong()
}

fun shouldReapplyAfterApply(applied: PlayerSyncState, latest: PlayerSyncState?): Boolean {
    if (latest == null || latest.hash.isEmpty()) return false
    if (latest.updatedAtMs > applied.updatedAtMs) return true
    return !latest.hash.equals(applied.hash, ignoreCase = true)
}

fun shouldReloadUnavailableRoomSource(
    remotePlaying: Boolean,
    sameSong: Boolean,
    hasPlaybackError: Boolean,
    nowMs: Long,
    retryAfterMs: Long,
): Boolean {
    if (!remotePlaying || !sameSong || !hasPlaybackError) return false
    return nowMs >= retryAfterMs
}

fun decideSync(
    localHash: String?,
    localMixSongId: String? = null,
    localPlaying: Boolean,
    localPositionMs: Long,
    remote: PlayerSyncState,
    nowMs: Long,
    guestLocallyPaused: Boolean = false,
    force: Boolean = false,
): SyncDecision {
    if (remote.hash.isEmpty()) return SyncDecision(SyncAction.NONE)
    val sameHash = !localHash.isNullOrEmpty() && localHash.equals(remote.hash, ignoreCase = true)
    val sameMix = !localMixSongId.isNullOrEmpty() &&
        remote.mixSongId.isNotEmpty() &&
        localMixSongId == remote.mixSongId
    if (!sameHash && !sameMix) {
        return SyncDecision(SyncAction.SWITCH_SONG, targetHash = remote.hash)
    }
    if (guestLocallyPaused && remote.isPlaying && !localPlaying) {
        return SyncDecision(SyncAction.NONE)
    }
    if (remote.isPlaying && !localPlaying) return SyncDecision(SyncAction.RESUME)
    if (!remote.isPlaying && localPlaying) return SyncDecision(SyncAction.PAUSE)

    if (remote.isPlaying && localPlaying) {
        val projected = projectRemotePosition(remote, nowMs)
        val tolerance = if (force) FORCE_SYNC_DRIFT_TOLERANCE_MS else PLAYING_SYNC_DRIFT_TOLERANCE_MS
        if (abs(projected - localPositionMs) > tolerance) {
            return SyncDecision(SyncAction.SEEK, targetPositionMs = projected)
        }
    }
    if (!remote.isPlaying && !localPlaying) {
        val tolerance = if (force) FORCE_SYNC_DRIFT_TOLERANCE_MS else PAUSED_SYNC_DRIFT_TOLERANCE_MS
        if (abs(remote.progressMs - localPositionMs) > tolerance) {
            return SyncDecision(SyncAction.SEEK, targetPositionMs = remote.progressMs)
        }
    }
    return SyncDecision(SyncAction.NONE)
}

fun shouldOwnerFollowRemotePlaying(localHasSong: Boolean): Boolean = !localHasSong

fun resolveFollowLoadPlayback(
    startPaused: Boolean,
    latestIsPlaying: Boolean?,
    localPlaying: Boolean,
): FollowLoadAction {
    if (startPaused) return FollowLoadAction.PAUSE
    if (latestIsPlaying != null) {
        if (latestIsPlaying && !localPlaying) return FollowLoadAction.PLAY
        if (!latestIsPlaying && localPlaying) return FollowLoadAction.PAUSE
        return FollowLoadAction.NONE
    }
    return FollowLoadAction.NONE
}

fun shouldPromptGuestPlay(
    inRoom: Boolean,
    isOwner: Boolean,
    isTakeoverTarget: Boolean,
): Boolean = inRoom && !isOwner && !isTakeoverTarget

fun resolveFollowTarget(
    playlist: List<RoomSong>,
    remote: PlayerSyncState,
): FollowTarget {
    val hit = playlist.firstOrNull { it.matchesRemote(remote) }
    if (hit != null) return FollowTarget(song = hit, fromPlaylist = true)
    return FollowTarget(
        song = RoomSong(
            hash = remote.hash,
            originalHash = remote.originalHash,
            mixSongId = remote.mixSongId,
        ),
        fromPlaylist = false,
    )
}

fun splitEnriched(
    enriched: List<RoomSong>,
    hasPending: Boolean,
    extraCount: Int = 0,
): SplitEnrichedResult {
    if (enriched.isEmpty()) return SplitEnrichedResult(null, emptyList(), emptyList())
    val extraN = extraCount.coerceIn(0, enriched.size)
    val start = if (hasPending) 1 else 0
    val end = enriched.size - extraN
    return SplitEnrichedResult(
        pending = if (hasPending) enriched.first() else null,
        playlist = if (start >= end) emptyList() else enriched.subList(start, end),
        extra = if (extraN == 0) emptyList() else enriched.subList(enriched.size - extraN, enriched.size),
    )
}

fun prioritizeCurrentForEnrichment(songs: List<RoomSong>, currentHash: String?): List<RoomSong> {
    val id = currentHash?.lowercase()
    if (id.isNullOrEmpty()) return songs
    fun isCurrent(s: RoomSong): Boolean =
        s.hash.lowercase() == id || (s.originalHash.isNotEmpty() && s.originalHash.lowercase() == id)
    val current = songs.filter(::isCurrent)
    if (current.isEmpty()) return songs
    return current + songs.filterNot(::isCurrent)
}

fun ensureSelfInMembers(
    members: List<RoomMember>,
    selfUserId: String,
    nickname: String = "",
    avatar: String = "",
    ownerUserId: String = "",
    ownerName: String = "",
    ownerAvatar: String = "",
): List<RoomMember> {
    var next = members
    if (ownerUserId.isNotEmpty() &&
        ownerUserId != selfUserId &&
        next.none { it.userId == ownerUserId }
    ) {
        next = listOf(
            RoomMember(
                userId = ownerUserId,
                nickname = ownerName.ifEmpty { "房主" },
                avatar = ownerAvatar,
            )
        ) + next
    }
    if (selfUserId.isEmpty() || next.any { it.userId == selfUserId }) return next
    return listOf(
        RoomMember(
            userId = selfUserId,
            nickname = nickname.ifEmpty { "我" },
            avatar = avatar,
        )
    ) + next
}

fun backfillOwnerAvatar(
    members: List<RoomMember>,
    ownerUserId: String,
    ownerAvatar: String,
): List<RoomMember> {
    if (ownerUserId.isEmpty() || ownerAvatar.isEmpty()) return members
    val idx = members.indexOfFirst { it.userId == ownerUserId }
    if (idx < 0 || members[idx].avatar == ownerAvatar) return members
    val next = members.toMutableList()
    next[idx] = next[idx].copy(avatar = ownerAvatar)
    return next
}

/** 歌手检索词归一：多歌手取首位，提升酷狗搜索命中率。 */
fun enrichSearchArtist(artist: String): String {
    val trimmed = artist.trim()
    if (trimmed.isEmpty() || trimmed == UNKNOWN_ROOM_ARTIST_NAME) return ""
    return trimmed.split('、', '/', '&', ',', '，').firstOrNull()?.trim().orEmpty()
}

/** 元数据富化尝试记账（每首最多尝试 3 次，失败退还，拿到封面销账）。 */
class MetadataAttemptTracker(private val maxAttempts: Int = 3) {
    private val counts = HashMap<String, Int>()

    fun isExhausted(hash: String): Boolean = (counts[hash.lowercase()] ?: 0) >= maxAttempts

    fun bump(hash: String) {
        val k = hash.lowercase()
        counts[k] = (counts[k] ?: 0) + 1
    }

    fun refund(hash: String) {
        val k = hash.lowercase()
        val n = counts[k] ?: 0
        if (n <= 1) counts.remove(k) else counts[k] = n - 1
    }

    fun settle(hash: String) {
        counts.remove(hash.lowercase())
    }

    fun reset() {
        counts.clear()
    }
}

package yos.music.player.data.repositories

import android.net.Uri
import android.util.Log
import com.google.gson.annotations.SerializedName
import com.tencent.mmkv.MMKV
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import yos.music.player.code.utils.lrc.YosLrcFactory
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.native.KugouApiService
import yos.music.player.native.PlaybackRecoveryBudget
import yos.music.player.native.KugouBlacklistApi
import yos.music.player.native.toPlainAny

/**
 * 酷狗在线音乐仓库（第一阶段最小实现）。
 *
 * 整理自 POC 期间的临时 HTTP 调用（PocDebugScreen），正式业务链：
 *   搜索 → YosMediaItem → 现有 MediaController → Media3 播放。
 *
 * 字段解析均按真机实测结构，双写兼容 PascalCase / lowercase
 * （与 md3Music Dart kugou_models.dart 同款策略）。
 * 传输层复用 [KugouApiService]（Kotlin → Rust 本地 HTTP server），不改动 Rust/.so/Media3。
 */

/** 在线搜索结果（领域模型）。duration 单位毫秒；artworkUrl 已替换 {size} 占位符。
 * albumId 供收藏添加协议使用（name|hash|albumId|mixsongid，md3Music 已验证）。 */
data class KugouSearchSong(
    val hash: String,
    val mid: String,
    val name: String,
    val author: String,
    val duration: Long,
    val artworkUrl: String?,
    val albumId: Long = 0
)

/**
 * 播放链接解析结果：url + 服务端回写的实际音质（请求档位不可用时可能低于请求档）。
 * [quality] 可空：缺字段或值不可识别时为 null（= 不知道），**不再默认等于请求档**——
 * 那会让一次完全无证据的解析被下游当成"请求档已确认"，是假 Hi-Res 的另一条来源。
 */
data class KugouResolvedPlayUrl(
    val url: String,
    val quality: String?
)

/** 歌词搜索结果：歌曲 + 命中的歌词片段（作副标题展示）。 */
data class KugouLyricSearchResult(
    val song: KugouSearchSong,
    val lyricFragment: String?
)

/** 歌单搜索结果（specialid/gcid 双 id：详情打开优先 gcid，对齐上游 KugouPlaylistBrief）。
 *  globalCollectionId 是**字符串**集合串（`collection_3_<uid>_<listid>_<ver>`，真机样本见
 *  /user/playlist 原文），不能声明为 Long：optLong 对不可解析串退回 0 → 恒为 null →
 *  调用点落到数字 specialid → 详情页拿 specialid 请求 /playlist/track/all
 *  得到 502 `{"error_code":20010,"errmsg":"get other listfile fail"}`。 */
data class KugouPlaylistBrief(
    val specialId: Long,
    val globalCollectionId: String?,
    val name: String,
    val cover: String?,
    val songCount: Int
)

/** 我的在线歌单（领域模型）。字段按 /user/playlist 真机实测：name/count/pic/listid/global_collection_id。
 * isDef 真机实测：1=默认收藏，2=系统「我喜欢」（定位收藏歌单的唯一可靠标识，不按名称判断）。
 * [source] 是「来源」标记：2=收藏的专辑（由 /playlist/add type=1&source=2 创建），
 * 这类条目归「资料库›专辑」页，不进「我的在线歌单」。
 * [listCreateListid] 创建时传入的 list_create_listid（收藏专辑时=albumId），是 albumId 的首选来源。 */
data class KugouPlaylist(
    @SerializedName("listid") val listid: String,
    @SerializedName("gid") val gid: String,
    @SerializedName("name") val name: String,
    @SerializedName("coverUrl") val coverUrl: String,
    @SerializedName("songCount") val songCount: Int,
    @SerializedName("isDef") val isDef: Int = 0,
    @SerializedName("type") val type: Int = 0,
    @SerializedName("source") val source: Int = 0,
    @SerializedName("listCreateListid") val listCreateListid: String = "",
    @SerializedName("specialId") val specialId: String = "",
    @SerializedName("listCreateUserid") val listCreateUserid: String = "",
    @SerializedName("listCreateGid") val listCreateGid: String = "",
    @SerializedName("isEdit") val isEdit: Boolean? = null,
    /** `is_custom_pic=1`：用户在这个歌单上自定义过封面，服务端 `pic` 是用户选的图
     *  （路径 `/custom/{size}/`），必须原样保留；`0` 是服务端自动生成的封面（`/stdmusic/{size}/`），
     *  按「最新添加歌曲的封面」重建。 */
    @SerializedName("isCustomPic") val isCustomPic: Boolean = false,
    /** `list_ver`：服务端歌单版本号，加删歌/重排序都会变，用作封面缓存的失效依据。 */
    @SerializedName("listVer") val listVer: Int = 0
) {
    val isCollectedPlaylist: Boolean get() = type == 1 && (source == 1 || source == 3)
    /** The original source gid is separate from this account's listid (the delete target). */
    val sourceGid: String get() = if (!isCollectedPlaylist) gid else
        listCreateGid
    val canEditTracks: Boolean get() = type != 1 && !isCollectedPlaylist && source != 2 &&
        (isEdit ?: (type == 0 && (source == 0 || source == 1)))
    /** 封面是否由「歌单内最新添加歌曲」决定：仅自己创建的歌单与系统歌单（我喜欢/默认收藏）。
     *  收藏的他人歌单（[isCollectedPlaylist]）与收藏的专辑（source==2）沿用服务端封面。 */
    val usesTrackCover: Boolean get() = !isCollectedPlaylist && source != 2
}

/** 精选歌单（/top/playlist 实测：data.special_list[]；封面 imgurl/flexible_cover 含 {size}）。
 *  globalCollectionId 是取歌唯一 ID（specialId 仅展示/标识，不可用于 /playlist/track/all/new，
 *  实测把 specialid 当 listid 会得到 20017）。 */
data class KugouRecommendPlaylist(
    val specialId: String,
    val globalCollectionId: String,
    val name: String,
    val artworkUrl: String,
    /** null means the list response did not provide a trustworthy total. */
    val songCount: Int?,
    val intro: String? = null
)

/** Read the first usable integer without conflating missing with zero. */
internal fun parseOptionalInt(values: Map<String, Any?>, vararg keys: String): Int? {
    for (key in keys) {
        val raw = values[key] ?: continue
        val value = when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        }
        if (value != null) return value
    }
    return null
}

private fun JSONObject.optionalValue(key: String): Any? =
    if (!has(key) || isNull(key)) null else opt(key)

private fun JSONObject.toFieldMap(): Map<String, Any?> =
    keys().asSequence().associateWith { key -> optionalValue(key) }

private fun Any?.asStringMap(): Map<String, Any?>? = when (this) {
    is JSONObject -> toFieldMap()
    is Map<*, *> -> entries.mapNotNull { (k, v) ->
        (k as? String)?.let { key -> key to v }
    }.toMap()
    else -> null
}

private fun Any?.asObjectList(): List<Map<String, Any?>> = when (this) {
    is JSONArray -> (0 until length()).mapNotNull { i -> optJSONObject(i)?.toFieldMap() }
    is Iterable<*> -> mapNotNull { it.asStringMap() }
    else -> emptyList()
}

private fun Map<String, Any?>.fieldText(key: String): String {
    val raw = this[key] ?: return ""
    if (raw === JSONObject.NULL) return ""
    return raw.toString()
}

private fun Map<String, Any?>.fieldLong(key: String, fallback: Long = -1L): Long {
    val raw = this[key] ?: return fallback
    return when (raw) {
        is Number -> raw.toLong()
        is String -> raw.trim().toLongOrNull() ?: fallback
        else -> fallback
    }
}

private fun parsePerformerFields(
    list: List<Map<String, Any?>>,
    nameKeys: List<String>,
    idKeys: List<String>,
    nameTransform: (String) -> String = { it }
): List<KugouPerformer> {
    if (list.isEmpty()) return emptyList()
    val candidates = ArrayList<Pair<String, Long>>(list.size)
    for (obj in list) {
        val name = nameKeys.firstNotNullOfOrNull {
            obj.fieldText(it).takeIf { s -> s.isNotEmpty() }?.let(nameTransform)
        } ?: continue
        val id = idKeys.firstNotNullOfOrNull { obj.fieldLong(it, 0L).takeIf { v -> v > 0 } } ?: 0L
        candidates.add(name to id)
    }
    return mergePerformers(candidates)
}

internal fun parseKmrSongFields(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl,
    onIdentity: (hash: String, albumId: Long, mixsongId: Long, performers: List<KugouPerformer>) -> Unit = { _, _, _, _ -> }
): KugouNewSong? {
    val transParam = fields["trans_param"].asStringMap()
    val audioInfo = fields["audio_info"].asStringMap()
    val audioTransParam = audioInfo?.get("trans_param").asStringMap()
    val albumInfo = fields["album_info"].asStringMap()
    val hash = fields.fieldText("hash")
        .ifEmpty { fields.fieldText("FileHash") }
        .ifEmpty { fields.fieldText("Hash128") }
        .ifEmpty { transParam?.fieldText("ogg_128_hash").orEmpty() }
        .ifEmpty { audioInfo?.fieldText("hash").orEmpty() }
    if (hash.isEmpty()) return null

    val singerInfoList = fields["singerinfo"].asObjectList()
    val authorsList = fields["authors"].asObjectList()
    val performers = parsePerformerFields(
        singerInfoList,
        nameKeys = listOf("name"),
        idKeys = listOf("id")
    ).ifEmpty {
        parsePerformerFields(
            authorsList,
            nameKeys = listOf("author_name", "name"),
            idKeys = listOf("author_id", "id")
        )
    }

    var author = fields.fieldText("author_name")
        .ifEmpty { fields.fieldText("SingerName") }
        .ifEmpty { fields.fieldText("artist_name") }
        .ifEmpty { fields.fieldText("singername") }
    if (author.isEmpty() && authorsList.isNotEmpty()) {
        author = authorsList.mapNotNull { a ->
            a.fieldText("author_name").takeIf { it.isNotEmpty() }
        }.joinToString("、")
    }
    if (author.isEmpty() && singerInfoList.isNotEmpty()) {
        author = singerInfoList.mapNotNull { a ->
            a.fieldText("name").takeIf { it.isNotEmpty() }
        }.joinToString("、")
    }

    // /artist/audios 条目歌名只在 audio_name（含后缀），/top/card/youth 走 ori_audio_name
    val baseName = fields.fieldText("songname")
        .ifEmpty { fields.fieldText("SongName") }
        .ifEmpty { fields.fieldText("name") }
        .ifEmpty { fields.fieldText("filename") }
        .ifEmpty { fields.fieldText("audio_name") }
        .ifEmpty { fields.fieldText("ori_song_name") }
        .ifEmpty { fields.fieldText("OriSongName") }
    val oriAudioName = fields.fieldText("ori_audio_name")
    val rawName = if (baseName.isNotEmpty()) {
        baseName
    } else if (oriAudioName.isNotEmpty()) {
        val suffix = fields.fieldText("suffix_audio_name").trim()
        when {
            suffix.isEmpty() -> oriAudioName
            suffix.startsWith("(") || suffix.startsWith("（") -> "$oriAudioName$suffix"
            else -> "$oriAudioName $suffix"
        }
    } else {
        ""
    }
    var title = rawName
    val sepIdx = rawName.indexOf(" - ")
    if (sepIdx > 0) {
        val rest = rawName.substring(sepIdx + 3)
        if (rest.isNotBlank()) {
            if (author.isEmpty()) author = rawName.substring(0, sepIdx)
            title = rest
        }
    }

    val albumName = fields.fieldText("album_name")
        .ifEmpty { fields.fieldText("albumname") }
        .ifEmpty { albumInfo?.fieldText("album_name").orEmpty() }
        .takeIf { it.isNotEmpty() }

    val rawDuration = sequenceOf(
        fields.fieldLong("timelength", -1L),
        fields.fieldLong("duration", -1L),
        fields.fieldLong("time_length", -1L),
        audioInfo?.fieldLong("timelength", -1L) ?: -1L,
        audioInfo?.fieldLong("timelength_128", -1L) ?: -1L,
        audioInfo?.fieldLong("duration", -1L) ?: -1L,
        audioInfo?.fieldLong("duration_128", -1L) ?: -1L
    ).firstOrNull { it >= 0 } ?: 0L
    val durationMs = if (rawDuration > 10000) rawDuration else rawDuration * 1000

    // 官方专辑封面优先于 pic/cover_pic：/top/card/youth 的 pic 常为随机竖屏配图
    val artwork = fields.fieldText("album_sizable_cover")
        .ifEmpty { fields.fieldText("sizable_cover") }
        .ifEmpty { fields.fieldText("Image") }
        .ifEmpty { fields.fieldText("ImgUrl") }
        .ifEmpty { fields.fieldText("img") }
        .ifEmpty { albumInfo?.fieldText("sizable_cover").orEmpty() }
        .ifEmpty { audioTransParam?.fieldText("union_cover").orEmpty() }
        .ifEmpty { transParam?.fieldText("union_cover").orEmpty() }
        .ifEmpty { albumInfo?.fieldText("cover").orEmpty() }
        .ifEmpty { fields.fieldText("pic") }
        .ifEmpty { fields.fieldText("cover") }

    val baseInfo = fields["base"].asStringMap()
    val kmrMixsongId = sequenceOf(
        fields.fieldLong("mixsongid", 0L),
        fields.fieldLong("MixSongID", 0L),
        fields.fieldLong("album_audio_id", 0L),
        fields.fieldLong("AlbumAudioID", 0L),
        fields.fieldLong("add_mixsongid", 0L),
        baseInfo?.fieldLong("album_audio_id", 0L) ?: 0L,
        baseInfo?.fieldLong("mixsongid", 0L) ?: 0L,
        audioInfo?.fieldLong("album_audio_id", 0L) ?: 0L
    ).firstOrNull { it > 0 } ?: 0L
    val kmrAlbumId = sequenceOf(
        albumInfo?.fieldLong("album_id", 0L) ?: 0L,
        baseInfo?.fieldLong("album_id", 0L) ?: 0L,
        fields.fieldLong("album_id", 0L),
        fields.fieldLong("AlbumID", 0L)
    ).firstOrNull { it > 0 } ?: 0L
    onIdentity(hash, kmrAlbumId, kmrMixsongId, performers)

    val recommendInfo = fields.fieldText("rec_info")
        .replace(Regex("\\s+"), " ")
        .trim()
        .takeIf { it.isNotEmpty() }
    val recommenderName = fields.fieldText("nick_name")
        .trim()
        .takeIf { it.isNotEmpty() }
    val recommenderAvatarUrl = artworkResolver(fields.fieldText("user_pic").trim())
    val channelName = fields.fieldText("channel_name")
        .trim()
        .takeIf { it.isNotEmpty() }

    return KugouNewSong(
        hash = hash,
        name = title,
        author = author,
        albumName = albumName,
        durationMs = durationMs,
        artworkUrl = artworkResolver(artwork),
        recommendInfo = recommendInfo,
        recommenderName = recommenderName,
        recommenderAvatarUrl = recommenderAvatarUrl,
        channelName = channelName
    )
}

/**
 * `/recommend/songs` 响应解析（纯函数、JVM 可测）：
 * 校验 `status` / `error_code`，避免上游把业务失败包在 HTTP 200 里时被静默当成「今日推荐为空」。
 */
internal fun parseEverydayRecommendResult(
    root: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl,
    onIdentity: (hash: String, albumId: Long, mixsongId: Long, performers: List<KugouPerformer>) -> Unit = { _, _, _, _ -> }
): Result<List<KugouNewSong>> {
    val status = parseOptionalInt(root, "status")
    val errorCode = parseOptionalInt(root, "error_code", "errcode") ?: 0
    if (status == 0 || errorCode != 0) {
        val msg = listOf("error_msg", "errmsg", "error", "msg")
            .firstNotNullOfOrNull { key -> root.fieldText(key).takeIf { it.isNotBlank() } }
        val detail = buildString {
            append("/recommend/songs upstream failed")
            if (status == 0) append(" status=0")
            if (errorCode != 0) append(" error_code=").append(errorCode)
            if (!msg.isNullOrBlank()) append(": ").append(msg.take(160))
        }
        return Result.failure(IOException(detail))
    }

    val rawData = root["data"]
    val dataMap = rawData.asStringMap()
    val rawItems: Any? = when {
        rawData is JSONArray || rawData is Iterable<*> -> rawData
        dataMap != null -> dataMap["song_list"]
            ?: dataMap["songs"]
            ?: dataMap["list"]
            ?: dataMap["info"]
        else -> null
    } ?: (root["song_list"] ?: root["songs"] ?: root["list"] ?: root["info"])

    val songs = rawItems.asObjectList().mapNotNull { item ->
        runCatching { parseKmrSongFields(item, artworkResolver, onIdentity) }.getOrNull()
    }
    return Result.success(songs)
}

/**
 * 酷狗图片 URL（封面 / 头像 / 艺人图）归一化，对齐 Dart `_resolveArtworkUri`：
 *  - 空串视为无图（返回 null）
 *  - `{size}` 占位符替换为 400
 *  - 统一升级为 https：自建歌单封面实测大量位于 c1.kgimg.com，而应用网络安全配置
 *    仅对 kugou.com / kgimg.com 放行明文 HTTP，http 的 kgimg.com 封面会被系统拦截
 *    导致封面显示占位图；实测 imge.kugou.com / c1.kgimg.com 的 https 均 200。
 *
 * 抽成顶层 internal 函数供头像解析（[KugouProfileRepository]）复用，行为与原
 * `KugouRepository.resolveArtworkUrl` 完全一致。
 */
internal fun normalizeKugouImageUrl(raw: String?): String? =
    raw?.takeIf { it.isNotEmpty() }
        ?.replace("{size}", "400")
        ?.let { if (it.startsWith("http://")) "https://" + it.removePrefix("http://") else it }

/**
 * 歌曲自带的一位歌手（酷狗 singerinfo[]/authors[] 条目）。id 可精确直达艺人页，
 * 无需按名搜歌手——按名搜索不做繁简/译名归一化，「高橋洋子」这类原名会稳定搜空。
 */
data class KugouPerformer(val name: String, val id: Long)

/** 合并多个来源的 (name,id)：忽略空名/id≤0，按名去重（保序，首个优先）。 */
internal fun mergePerformers(candidates: List<Pair<String, Long>>): List<KugouPerformer> {
    val out = ArrayList<KugouPerformer>(candidates.size)
    val seen = HashSet<String>()
    for ((rawName, id) in candidates) {
        val name = rawName.trim()
        if (name.isEmpty() || id <= 0) continue
        if (seen.add(name.lowercase())) out.add(KugouPerformer(name, id))
    }
    return out
}

/**
 * 从 singerinfo/authors 数组提取歌手 id 列表（多 key 兜底，逐条目忽略坏数据）。
 *
 * [nameTransform] 在进 [mergePerformers] 之前整形名字，默认恒等。搜索接口会给命中关键词
 * 注入 `<em>` 高亮（见 [stripSearchHighlight]），调用方需传剥离器——否则登记进侧表的是
 * `"<em>Sienna Spiro</em>"`，而 [matchPerformerId] 是 trim 后精确相等，反向查找会静默落空。
 */
internal fun parsePerformerArray(
    array: JSONArray?,
    nameKeys: List<String>,
    idKeys: List<String>,
    nameTransform: (String) -> String = { it }
): List<KugouPerformer> {
    if (array == null || array.length() == 0) return emptyList()
    val candidates = ArrayList<Pair<String, Long>>(array.length())
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val name = nameKeys.firstNotNullOfOrNull {
            obj.optString(it, "").takeIf { s -> s.isNotEmpty() }?.let(nameTransform)
        } ?: continue
        val id = idKeys.firstNotNullOfOrNull { obj.optLong(it, 0L).takeIf { v -> v > 0 } } ?: 0L
        candidates.add(name to id)
    }
    return mergePerformers(candidates)
}

/**
 * 按歌手名反查 id（忽略大小写/首尾空白）；无精确命中返回 null，
 * 由调用方回落按名搜索（行为不劣化）。多歌手「点谁跳谁」即在此逐个匹配。
 */
internal fun matchPerformerId(performers: List<KugouPerformer>, name: String): Long? {
    val target = name.trim()
    if (target.isEmpty()) return null
    return performers.firstOrNull { it.name.equals(target, ignoreCase = true) }?.id
}

/**
 * 逐候选歌曲的歌手列表，返回**首个**精确命中 [name] 的 id（保序，靠前的歌曲优先）。
 * 供「歌曲搜索反查 singerid」的兜底路径使用；匹配规则复用 [matchPerformerId]。
 */
internal fun selectArtistIdForName(
    performerLists: List<List<KugouPerformer>>,
    name: String
): Long? = performerLists.firstNotNullOfOrNull { matchPerformerId(it, name) }

internal fun parseRecommendPlaylist(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String?
): KugouRecommendPlaylist? {
    fun text(key: String): String = fields[key]?.toString().orEmpty()
    val gcid = text("global_collection_id")
    val name = text("specialname").ifEmpty { text("name") }
    if (gcid.isEmpty() || name.isEmpty()) return null
    return KugouRecommendPlaylist(
        specialId = text("specialid").ifEmpty { text("special_id") },
        globalCollectionId = gcid,
        name = name,
        artworkUrl = artworkResolver(text("imgurl").ifEmpty { text("flexible_cover") }) ?: "",
        songCount = parseOptionalInt(fields, "songcount", "song_count", "count"),
        intro = text("intro").takeIf { it.isNotEmpty() }
    )
}

/** Parse the /top/playlist payload independently of the network service. */
internal fun parseRecommendPlaylists(
    json: JSONObject,
    artworkResolver: (String?) -> String?
): List<KugouRecommendPlaylist> {
    val data = json.optJSONObject("data") ?: json
    val arr = data.optJSONArray("special_list")
        ?: data.optJSONArray("list")
        ?: data.optJSONArray("plist")
        ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        runCatching { parseRecommendPlaylist(arr.getJSONObject(i).toFieldMap(), artworkResolver) }.getOrNull()
    }
}

private val SEARCH_HIGHLIGHT_REGEX = Regex("</?em[^>]*>", RegexOption.IGNORE_CASE)

/** 酷狗搜索接口会给命中关键词包 <em> 高亮标签，落模型前剥掉，避免 UI 直出。 */
internal fun stripSearchHighlight(s: String): String =
    s.replace(SEARCH_HIGHLIGHT_REGEX, "")

/** /search/special 响应里承载歌单数组的字段（多形态兜底）；无则返回 null。 */
internal fun specialPlaylistListArray(json: JSONObject): JSONArray? {
    val data = json.optJSONObject("data") ?: json
    return data.optJSONArray("info")
        ?: data.optJSONArray("list")
        ?: data.optJSONArray("specials")
}

/**
 * 单条歌单搜索结果解析（纯函数，Map 入参——对齐 [parseRecommendPlaylist] 的 JVM 可测约定；
 * org.json 在单元测试里是 android.jar 桩，无法直接构造，故拆出本函数专供单测）。
 *
 * 关键：`global_collection_id` 是**字符串**集合串（`collection_3_<uid>_<listid>_<ver>`），
 * 必须按字符串原样取——历史上它被声明为 Long 并用 optLong 解析，非数字串退化成 0 →
 * 恒为 null，调用点落到数字 specialid，详情页于是拿 specialid 请求 /playlist/track/all
 * → 502 `20010 "get other listfile fail"`。
 */
internal fun parseSpecialPlaylist(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String?
): KugouPlaylistBrief? {
    fun text(key: String): String = fields[key]?.toString().orEmpty()
    val specialId = (fields["specialid"] as? Number)?.toLong()
        ?: text("specialid").toLongOrNull()
        ?: (fields["id"] as? Number)?.toLong()
        ?: text("id").toLongOrNull()
        ?: 0L
    if (specialId == 0L) return null
    val name = stripSearchHighlight(text("specialname").ifEmpty { text("name") })
    val gcid = text("global_collection_id").ifEmpty { text("gid") }.takeIf { it.isNotEmpty() }
    return KugouPlaylistBrief(
        specialId = specialId,
        globalCollectionId = gcid,
        name = name,
        cover = artworkResolver(
            text("imgurl").ifEmpty { text("sizable_cover").ifEmpty { text("img") } }
        ),
        songCount = parseOptionalInt(fields, "songcount", "song_count", "count") ?: 0
    )
}

/**
 * 歌单搜索结果解析（`/search/special`）。落地在 [parseSpecialPlaylist] 上，
 * 逐条目忽略坏数据；响应缺列表字段时回空列表（由调用方判「缺列表」）。
 */
internal fun parseSpecialPlaylists(
    json: JSONObject,
    artworkResolver: (String?) -> String?
): List<KugouPlaylistBrief> {
    val list = specialPlaylistListArray(json) ?: return emptyList()
    return (0 until list.length()).mapNotNull { i ->
        runCatching {
            parseSpecialPlaylist(list.getJSONObject(i).toFieldMap(), artworkResolver)
        }.getOrNull()
    }
}

/** 歌单内歌曲（领域模型）。字段按 /playlist/track/all/new 真机实测：
 *  hash、name（可能为"歌手 - 歌名.mp3"形式）、singerinfo[].name、timelen（毫秒）、
 *  album 系双写、封面在 trans_param.union_cover（含 {size} 占位符）。
 *  fileId/mixsongId/albumId 真机实测存在，供收藏增删协议使用（fileid 删除优先，hash 兜底）。
 *  sort/collecttime 实测存在：sort 是服务端手动排列位置（0 = 最新/最上），显示顺序以它为准
 *  （见 [PlaylistTrackOrder]）；collecttime 是收藏时间（unix 秒），仅作并列次键。 */
// @SerializedName 冻结缓存 JSON 键名：Gson 反射用运行时字段名，release 混淆后写成 a/b/c，
// 与 debug（原名）及跨版本互相读不出，字段整体为 null（2026-10-13 启动崩溃循环根因之一）
data class KugouPlaylistTrack(
    @SerializedName("hash") val hash: String,
    @SerializedName("name") val name: String,
    @SerializedName("artist") val artist: String,
    @SerializedName("album") val album: String?,
    @SerializedName("durationMs") val durationMs: Long,
    @SerializedName("coverUrl") val coverUrl: String?,
    @SerializedName("fileId") val fileId: Long = 0,
    @SerializedName("mixsongId") val mixsongId: Long = 0,
    @SerializedName("albumId") val albumId: Long = 0,
    @SerializedName("sort") val sortOrder: Int = PLAYLIST_SORT_MISSING,
    @SerializedName("collecttime") val collectTime: Long = 0
)

/** 在线歌词结果：LRC（行级）+ KRC（逐字，可能为 null）+ 翻译/音译。 */
data class KugouLyrics(
    val lrc: String,
    val krc: String?,
    val translation: String? = null,
    val romanization: String? = null,
    /** KRC 子请求重试后仍失败。此时 krc/translation 可能残缺，调用方不应把结果落盘。 */
    val krcFetchFailed: Boolean = false
)

/** Normalized fields from one provider lyric response. */
data class KugouLyricResponse(
    val lrc: String? = null,
    val krc: String? = null,
    val translation: String? = null
)

internal fun parseKugouLyricFields(
    fields: Map<String, String?>,
    krcResponse: Boolean
): KugouLyricResponse {
    fun firstText(vararg names: String): String? = names.asSequence()
        .mapNotNull { fields[it] }
        .firstOrNull { it.isNotBlank() }

    val translation = firstText("translated_content", "trans", "lrcContentChi")
    return if (krcResponse) {
        KugouLyricResponse(
            krc = firstText("decodeKrcContent", "decoded_krc_content", "krcContent", "decodeContent"),
            translation = translation
        )
    } else {
        KugouLyricResponse(
            lrc = firstText("decodeContent", "decoded_content", "lrcContent", "content", "lyrics"),
            translation = translation
        )
    }
}

internal fun parseKugouLyricResponse(json: JSONObject, krcResponse: Boolean): KugouLyricResponse {
    val data = json.optJSONObject("data") ?: json
    val fields = buildMap {
        listOf(
            "decodeContent", "decoded_content", "lrcContent", "content", "lyrics",
            "decodeKrcContent", "decoded_krc_content", "krcContent",
            "translated_content", "trans", "lrcContentChi"
        ).forEach { key -> put(key, data.optString(key, "")) }
    }
    return parseKugouLyricFields(fields, krcResponse)
}

/** 排行榜单（/rank/list 实测字段：rankid/rankname/imgurl/songcount）。 */
data class KugouRank(val rankId: String, val name: String, val coverUrl: String, val songCount: Int)

/** 榜单歌曲（/rank/audio 已被 Rust 扁平化；duration 实测秒）。 */
data class KugouRankSong(
    val hash: String,
    val name: String,
    val author: String,
    val albumName: String?,
    val durationSec: Long,
    val artworkUrl: String?
)

/** 新歌（/top/song 实测：data 为 KMR 原始歌曲数组，顶层 hash/songname/author_name/
 * album_name/timelength(ms)/album_sizable_cover，与 /rank/audio 同构但字段位置不同）。
 * durationMs 已归一化为毫秒；artworkUrl 已替换 {size} 占位符。 */
// @SerializedName 冻结缓存 JSON 键名（同 KugouPlaylistTrack，防混淆键名跨版本漂移）
data class KugouNewSong(
    @SerializedName("hash") val hash: String,
    @SerializedName("name") val name: String,
    @SerializedName("author") val author: String,
    @SerializedName("albumName") val albumName: String?,
    @SerializedName("durationMs") val durationMs: Long,
    @SerializedName("artworkUrl") val artworkUrl: String?,
    @SerializedName("recommendInfo") val recommendInfo: String? = null,
    @SerializedName("recommenderName") val recommenderName: String? = null,
    @SerializedName("recommenderAvatarUrl") val recommenderAvatarUrl: String? = null,
    @SerializedName("channelName") val channelName: String? = null
)

/** 艺人歌曲单页：rawCount 是原始数组长度，包含被解析过滤的条目和重复歌曲。 */
data class ArtistAudioPage(
    val songs: List<KugouNewSong>,
    val rawCount: Int
)

/** 艺人专辑单页：rawCount 同上，用于判定是否已到末页。 */
data class ArtistAlbumPage(
    val albums: List<KugouNewAlbum>,
    val rawCount: Int
)

/** 新专辑（/top/album 实测：data 按地区分 chn/eur/jpn/kor 数组，
 * 每项 albumid/albumname/singername/imgurl/{size}/songcount/publishtime）。 */
data class KugouNewAlbum(
    val albumId: String,
    val name: String,
    val singerName: String,
    val coverUrl: String,
    val songCount: Int,
    val publishTime: String?
)

/** 专辑作者（多歌手/合辑专辑的作者逐项给出；每项可点击进对应艺人页）。 */
data class AlbumArtist(
    val id: String,
    val name: String
)

/** 在线专辑详情（/album/detail 实测：data 为数组取第一个；
 * album_id/album_name/author_name/sizable_cover/{size}/intro/publish_date/authors[]）。
 * 用于在线专辑详情页头部元数据；歌曲列表由 /album/songs 另行拉取。
 * [artists] 为逐项作者（来自 authors[]，缺失时按枚举分隔符拆 author_name），
 * [artistName]/[artistId] 保留为「展示用整串 / 首位作者 id」的兼容字段。 */
data class KugouAlbumDetail(
    val albumId: String,
    val name: String,
    val artistName: String,
    val coverUrl: String,
    val intro: String?,
    val publishDate: String?,
    val songCount: Int,
    val artistId: String?,
    val artists: List<AlbumArtist> = emptyList()
)

/** 歌手搜索条目（/search/artist 实测 data 直接为数组：singerid/singername/sizable_avatar|imgurl|avatar）。 */
data class KugouArtistBrief(
    val singerId: String,
    val name: String,
    val avatarUrl: String?
)

/** 歌手详情（/artist/detail 实测 data 数组取第一个；字段族 singername|author_name /
 * intro|description|desc / sizable_avatar|imgurl|img|pic|avatar_url / songcount|song_count /
 * albumcount|album_count / 关注态 is_follow|isfollow|followed）。对齐 Dart KugouArtistDetail。 */
data class KugouArtistDetailData(
    val artistId: String,
    val name: String,
    val avatarUrl: String?,
    val intro: String?,
    val songCount: Int,
    val albumCount: Int,
    val isFollowed: Boolean
)

/** 编辑精选专区条目（`/ip/zone` → `/v1/zone/index`）。`ipId > 0` 时走 `/ip` & `/ip/playlist`，`<= 0` 时走 `/ip/zone/home`。 */
data class KugouIpZone(
    val id: Long,
    val ipId: Long,
    val name: String,
    val iconUrl: String?,
    val summary: String = ""
)

/** 编辑精选专区详情聚合（`/ip/zone/home?id=`）。 */
data class KugouIpZoneHomeData(
    val name: String,
    val summary: String,
    val songs: List<KugouSearchSong>,
    val playlists: List<KugouPlaylistBrief>,
    val albums: List<KugouNewAlbum>,
    val artists: List<KugouArtistBrief>
)

private fun parseQueryParams(query: String): Map<String, String> {
    if (query.isEmpty()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (part in query.split('&')) {
        if (part.isEmpty()) continue
        val eq = part.indexOf('=')
        val rawKey = if (eq >= 0) part.substring(0, eq) else part
        val rawVal = if (eq >= 0) part.substring(eq + 1) else ""
        val key = runCatching { java.net.URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey)
        val value = runCatching { java.net.URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
        if (key.isNotEmpty()) out[key] = value
    }
    return out
}

/** 从 `special_link` 中提取 `path` 参数内的 `ip_id`（酷狗 miniapp 链接格式）。 */
internal fun extractIpIdFromSpecialLink(specialLink: String?): Long {
    if (specialLink.isNullOrBlank()) return 0L
    val outerQuery = specialLink.substringAfter('?', "")
    val outerParams = parseQueryParams(outerQuery)
    val pathValue = outerParams["path"] ?: return 0L
    val innerQuery = pathValue.substringAfter('?', pathValue)
    val innerParams = parseQueryParams(innerQuery)
    return innerParams["ip_id"]?.trim()?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
}

/** 解析 `/ip/zone` 列表（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpZones(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl
): List<KugouIpZone> {
    val data = fields["data"].asStringMap() ?: fields
    val rawList = data["list"].asObjectList().ifEmpty { data["info"].asObjectList() }
    if (rawList.isEmpty()) return emptyList()
    val seenIds = HashSet<Long>(rawList.size)
    val out = ArrayList<KugouIpZone>(rawList.size)
    for (item in rawList) {
        val id = item.fieldLong("id", 0L)
        val rawName = item.fieldText("name").ifEmpty { item.fieldText("title") }.trim()
        val name = rawName.replace("专区", "").trim().ifEmpty { rawName }
        if (id <= 0L || name.isEmpty() || !seenIds.add(id)) continue
        val ipId = item.fieldLong("ip_id", 0L).let {
            if (it > 0L) it else extractIpIdFromSpecialLink(item.fieldText("special_link"))
        }
        val rawIcon = item.fieldText("icon")
            .ifEmpty { item.fieldText("img_url") }
            .ifEmpty { item.fieldText("img") }
        out.add(
            KugouIpZone(
                id = id,
                ipId = ipId,
                name = name,
                iconUrl = artworkResolver(rawIcon),
                summary = item.fieldText("summary").trim()
            )
        )
    }
    return out
}

/** 解析 `/ip/zone/home` 专区详情（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpZoneHome(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl,
    onSongIdentity: (hash: String, albumId: Long, mixsongId: Long) -> Unit = { _, _, _ -> }
): KugouIpZoneHomeData {
    val data = fields["data"].asStringMap() ?: fields
    val zone = data["zone"].asStringMap()
    val zoneName = zone?.fieldText("name").orEmpty().trim()
    val zoneSummary = zone?.fieldText("summary").orEmpty().trim()
        .ifEmpty { zone?.fieldText("share_summary").orEmpty().trim() }

    val songs = ArrayList<KugouSearchSong>()
    val playlists = ArrayList<KugouPlaylistBrief>()
    val albums = ArrayList<KugouNewAlbum>()
    val artists = ArrayList<KugouArtistBrief>()

    val seenSongHashes = HashSet<String>()
    val seenPlaylistKeys = HashSet<String>()
    val seenAlbumIds = HashSet<String>()
    val seenArtistIds = HashSet<String>()

    for (module in data["module"].asObjectList()) {
        for (item in module["items"].asObjectList()) {
            val resourceType = (item["resource_type"] as? Number)?.toInt()
                ?: item.fieldText("resource_type").toIntOrNull()
                ?: 0
            val extend = item["extend"].asStringMap() ?: emptyMap()
            val resourceName = item.fieldText("resource_name").trim()
            val resourceId = item.fieldText("resource_id").trim()
            val resourceCover = item.fieldText("resource_size_icon")
                .ifEmpty { item.fieldText("resource_icon") }

            when (resourceType) {
                2 -> {
                    val hash = extend.fieldText("hash").trim()
                    if (hash.isEmpty() || !seenSongHashes.add(hash.lowercase())) continue
                    val songName = resourceName.ifEmpty { extend.fieldText("songname").trim() }
                    if (songName.isEmpty()) continue
                    val author = extend.fieldText("singername")
                        .ifEmpty { extend.fieldText("author_name") }
                        .trim()
                    val durationMs = extend.fieldLong("duration", 0L).coerceAtLeast(0L)
                    val albumMap = extend["album"].asStringMap()
                    val albumId = albumMap?.fieldLong("album_id", 0L)?.coerceAtLeast(0L) ?: 0L
                    val mixsongId = extend.fieldLong("album_audio_id", 0L).coerceAtLeast(0L)
                    val rawCover = albumMap?.fieldText("sizable_cover").orEmpty()
                        .ifEmpty { resourceCover }
                    onSongIdentity(hash, albumId, mixsongId)
                    songs.add(
                        KugouSearchSong(
                            hash = hash,
                            mid = if (mixsongId > 0L) mixsongId.toString() else "",
                            name = songName,
                            author = author,
                            duration = durationMs,
                            artworkUrl = artworkResolver(rawCover),
                            albumId = albumId
                        )
                    )
                }

                3 -> {
                    // 上游同时存在 global_specialid 与拼写错误的 global_specailid
                    val gcid = extend.fieldText("global_specialid")
                        .ifEmpty { extend.fieldText("global_specailid") }
                        .ifEmpty { item.fieldText("global_collection_id") }
                        .trim()
                        .takeIf { it.isNotEmpty() }
                    val specialId = resourceId.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                    val dedupKey = gcid ?: if (specialId > 0L) specialId.toString() else ""
                    if (resourceName.isEmpty() || dedupKey.isEmpty() || !seenPlaylistKeys.add(dedupKey)) continue
                    playlists.add(
                        KugouPlaylistBrief(
                            specialId = specialId,
                            globalCollectionId = gcid,
                            name = resourceName,
                            cover = artworkResolver(resourceCover),
                            songCount = 0
                        )
                    )
                }

                4 -> {
                    if (resourceId.isEmpty() || resourceName.isEmpty() || !seenAlbumIds.add(resourceId)) continue
                    albums.add(
                        KugouNewAlbum(
                            albumId = resourceId,
                            name = resourceName,
                            singerName = extend.fieldText("singer_name").trim(),
                            coverUrl = artworkResolver(resourceCover) ?: "",
                            songCount = 0,
                            publishTime = extend.fieldText("publish_time_friendly").trim().takeIf { it.isNotEmpty() }
                        )
                    )
                }

                5 -> {
                    if (resourceId.isEmpty() || resourceName.isEmpty() || !seenArtistIds.add(resourceId)) continue
                    artists.add(
                        KugouArtistBrief(
                            singerId = resourceId,
                            name = resourceName,
                            avatarUrl = artworkResolver(item.fieldText("resource_icon"))
                        )
                    )
                }
            }
        }
    }

    return KugouIpZoneHomeData(
        name = zoneName,
        summary = zoneSummary,
        songs = songs,
        playlists = playlists,
        albums = albums,
        artists = artists
    )
}

/** 解析 `/ip?type=audios` 歌曲列表（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpAudios(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl,
    onIdentity: (hash: String, albumId: Long, mixsongId: Long, performers: List<KugouPerformer>) -> Unit = { _, _, _, _ -> }
): List<KugouSearchSong> {
    val rawList = fields["data"].asObjectList()
    if (rawList.isEmpty()) return emptyList()
    val out = ArrayList<KugouSearchSong>(rawList.size)
    for (item in rawList) {
        val base = item["base"].asStringMap() ?: item
        val audioInfo = item["audio_info"].asStringMap() ?: emptyMap()
        val albumInfo = item["album_info"].asStringMap()
        val hash = audioInfo.fieldText("hash").ifEmpty { base.fieldText("hash") }.trim()
        if (hash.isEmpty()) continue
        val name = base.fieldText("songname").ifEmpty { base.fieldText("name") }.trim()
        val author = base.fieldText("author_name").ifEmpty { base.fieldText("singername") }.trim()
        val durationMs = audioInfo.fieldLong("timelength", 0L).coerceAtLeast(0L)
        val albumId = base.fieldLong("album_id", 0L).coerceAtLeast(0L)
        val mixsongId = base.fieldLong("album_audio_id", 0L).coerceAtLeast(0L)
        val rawCover = albumInfo?.fieldText("cover").orEmpty().ifEmpty { base.fieldText("cover") }
        val authorItems = item["authors"].asObjectList().mapNotNull { it["base"].asStringMap() ?: it }
        val performers = parsePerformerFields(
            authorItems,
            nameKeys = listOf("author_name", "name"),
            idKeys = listOf("author_id", "id")
        )
        onIdentity(hash, albumId, mixsongId, performers)
        out.add(
            KugouSearchSong(
                hash = hash,
                mid = if (mixsongId > 0L) mixsongId.toString() else "",
                name = name,
                author = author,
                duration = durationMs,
                artworkUrl = artworkResolver(rawCover),
                albumId = albumId
            )
        )
    }
    return out
}

/** 解析 `/ip?type=albums` 专辑列表（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpAlbums(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl
): List<KugouNewAlbum> {
    val rawList = fields["data"].asObjectList()
    if (rawList.isEmpty()) return emptyList()
    val out = ArrayList<KugouNewAlbum>(rawList.size)
    for (item in rawList) {
        val base = item["base"].asStringMap() ?: item
        val albumId = base.fieldText("album_id").trim()
        val name = base.fieldText("album_name").ifEmpty { base.fieldText("name") }.trim()
        if (albumId.isEmpty() || name.isEmpty()) continue
        val singerName = base.fieldText("author_name").ifEmpty { base.fieldText("singername") }.trim()
        val rawCover = base.fieldText("cover").ifEmpty { base.fieldText("sizable_cover") }
        out.add(
            KugouNewAlbum(
                albumId = albumId,
                name = name,
                singerName = singerName,
                coverUrl = artworkResolver(rawCover) ?: "",
                songCount = 0,
                publishTime = base.fieldText("publish_date").trim().takeIf { it.isNotEmpty() }
            )
        )
    }
    return out
}

/** 解析 `/ip?type=author_list` 歌手列表（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpArtists(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl
): List<KugouArtistBrief> {
    val rawList = fields["data"].asObjectList()
    if (rawList.isEmpty()) return emptyList()
    val out = ArrayList<KugouArtistBrief>(rawList.size)
    for (item in rawList) {
        val base = item["base"].asStringMap() ?: item
        val singerId = base.fieldText("author_id").ifEmpty { base.fieldText("singerid") }.trim()
        val name = base.fieldText("author_name").ifEmpty { base.fieldText("singername") }.trim()
        if (singerId.isEmpty() || name.isEmpty()) continue
        val rawAvatar = base.fieldText("avatar").ifEmpty { base.fieldText("imgurl") }
        out.add(
            KugouArtistBrief(
                singerId = singerId,
                name = name,
                avatarUrl = artworkResolver(rawAvatar)
            )
        )
    }
    return out
}

/** 解析 `/ip/playlist` 歌单列表（纯 Map 入参，便于 JVM 单测）。 */
internal fun parseIpPlaylists(
    fields: Map<String, Any?>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl
): List<KugouPlaylistBrief> {
    val data = fields["data"].asStringMap() ?: fields
    val rawList = data["info"].asObjectList().ifEmpty { data["list"].asObjectList() }
    if (rawList.isEmpty()) return emptyList()
    val out = ArrayList<KugouPlaylistBrief>(rawList.size)
    for (item in rawList) {
        val gcid = item.fieldText("global_collection_id")
            .ifEmpty { item.fieldText("list_create_gid") }
            .trim()
            .takeIf { it.isNotEmpty() }
        val specialId = item.fieldLong("specialid", 0L).takeIf { it > 0L }
            ?: item.fieldLong("list_create_listid", 0L).takeIf { it > 0L }
            ?: 0L
        val name = item.fieldText("name").ifEmpty { item.fieldText("specialname") }.trim()
        if (name.isEmpty() || (gcid == null && specialId <= 0L)) continue
        val rawCover = item.fieldText("pic")
            .ifEmpty { item.fieldText("imgurl") }
            .ifEmpty { item.fieldText("cover") }
        out.add(
            KugouPlaylistBrief(
                specialId = specialId,
                globalCollectionId = gcid,
                name = name,
                cover = artworkResolver(rawCover),
                songCount = parseOptionalInt(item, "count", "songcount", "song_count") ?: 0
            )
        )
    }
    return out
}

object KugouRepository {

    private const val TAG = "KugouRepository"

    /**
     * 上游拒播异常（非播放器 bug）：酷狗 /song/url 未发放可用音源。
     * [userReason] 面向用户的简明原因（依实际字段判定，不泛化）；
     * 异常 message 携带完整诊断字段（status/priv_status/pay_block_tpl/cpy_map），供日志记录。
     */
    class KugouPlayBlockedException(val userReason: String, fullDetail: String) : IOException(fullDetail)

    /**
     * **某一档**拿不到音源（不是"整曲被封"）。
     *
     * 与 [KugouPlayBlockedException] 分开，因为它决定两件用户可见的事：
     *  1. 降档链继续往下试（[resolvePlayUrlWithFallback] 视其为普通失败）；
     *  2. **不写负缓存、不写可播性表、不置灰**——只有确凿拒播才允许产生结论。
     * 判读见 [interpretSongUrlBody]。
     */
    class KugouTierUnavailableException(detail: String) : IOException(detail)

    /** 队列占位符 URI scheme：入队时无真实 URL，由 KugouResolvingDataSource 在播放前惰性解析。 */
    const val PLACEHOLDER_SCHEME = "kugou"

    /** 在线歌曲队列占位符 URI：kugou://song/<hash>（真实 CDN URL 由数据源在 open() 时解析）。 */
    fun placeholderUri(hash: String): Uri = Uri.parse("$PLACEHOLDER_SCHEME://song/${hash.lowercase()}")

    /**
     * 队列/播放器必须拿到带可播 URI 的条目。
     *
     * 列表页的在线行来自 [toDisplayMediaItem]，那是**纯展示**条目（`uri = null`）：点播放时
     * 页面会用 [toQueueMediaItem] 另行构建可播条目。但右键菜单的「下一首」拿到的是展示条目，
     * 原样送进 Media3 队列会得到没有 localConfiguration 的 MediaItem——播到它时 ExoPlayer
     * 走 FileDataSource 报 ENOENT，被跳歌兜底当成网络异常跳过；同时队列快照里有它、
     * 播放器时间线里没有，索引从此错位（点第 N 首播第 N+1 首）。
     */
    fun YosMediaItem.withPlayableUri(): YosMediaItem {
        // 旧版序列化把 null 写成字面量 "null"，读回来是 Uri.parse("null")：
        // 它不是 null，但既不能播（FileDataSource ENOENT）也没法判定为缺失。
        val current = uri?.toString()
        if (!current.isNullOrBlank() && current != "null") return this
        val id = mediaId ?: return this
        if (!id.startsWith("kugou-online-")) return this
        val hash = id.removePrefix("kugou-online-").lowercase()
        if (hash.isEmpty()) return this
        return copy(uri = placeholderUri(hash))
    }

    /** 封面 URL 归一化。实现见顶层 [normalizeKugouImageUrl]（头像解析共用同一口径）。 */
    private fun resolveArtworkUrl(raw: String?): String? = normalizeKugouImageUrl(raw)

    /** 关键词搜索在线歌曲。对应 Rust GET /search（type=song）。 */
    suspend fun searchSongs(keyword: String, page: Int = 1, pageSize: Int = 20): Result<List<KugouSearchSong>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().searchSongs(keyword, page, pageSize).fold(
                    onSuccess = { json ->
                        // 实测结构：{ status, data: { total, lists: [ {...} ] } }
                        val data = json.optJSONObject("data") ?: json
                        val list = data.optJSONArray("lists")
                            ?: data.optJSONArray("songs")
                            ?: data.optJSONArray("info")
                        if (list == null) {
                            return@fold Result.failure<List<KugouSearchSong>>(
                                IllegalStateException("搜索响应缺少歌曲列表")
                            )
                        }
                        val songs = (0 until list.length()).mapNotNull { i ->
                            runCatching { parseSearchSong(list.getJSONObject(i)) }.getOrNull()
                        }.filter { it.hash.isNotEmpty() }
                        Result.success(songs)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "searchSongs exception", e)
                Result.failure(e)
            }
        }

    /** /search 歌曲条目解析（song 与 lyric 两类响应同构）；顺带登记收藏协议所需歌曲身份。 */
    private fun parseSearchSong(song: JSONObject): KugouSearchSong? {
        val name = stripSearchHighlight(
            song.optString("SongName")
                .ifEmpty { song.optString("songname") }
        )
        val author = stripSearchHighlight(
            song.optString("SingerName")
                .ifEmpty { song.optString("singername") }
        )
        val hash = song.optString("FileHash")
            .ifEmpty { song.optString("hash") }
        // /search 的 Duration 实测单位为秒
        val durationSec = song.optLong("Duration", song.optLong("duration", 0))
        // 封面实测字段：顶层 Image，备用 trans_param.union_cover
        //（对齐 Dart KugouSongDetail.fromJson 取链；AlbumImage 实测为空不可用）
        val artwork = resolveArtworkUrl(
            song.optString("Image", "").ifEmpty {
                song.optJSONObject("trans_param")?.optString("union_cover", "") ?: ""
            }
        )
        // AlbumID 实测为 PascalCase（收藏添加协议需要）
        val albumId = song.optLong("AlbumID", song.optLong("album_id", 0))
        val mixSongIdStr = sequenceOf(
            song.optString("MixSongID"),
            song.optString("mixsongid"),
            song.optString("album_audio_id"),
            song.optString("AlbumAudioID"),
            song.optString("add_mixsongid"),
            song.optString("mid")
        ).firstOrNull { it.isNotBlank() && it != "0" }.orEmpty()
        val searchSong = KugouSearchSong(
            hash = hash,
            mid = mixSongIdStr,
            name = name,
            author = author,
            duration = durationSec * 1000,
            artworkUrl = artwork,
            albumId = albumId
        )
        // 顺带登记歌曲身份（收藏添加协议需 albumId/mixsongid）
        registerSongIdentity(hash, albumId, searchSong.mid.toLongOrNull() ?: 0, 0)
        // 歌曲自带歌手（Singers[]，真机样本见 LunaYaba/.fetch/poc_search.json）：搜索路径此前
        // 不登记，导致从搜索页播放的歌点歌手名只能退化到 /search/artist 按名搜索，而该接口对
        // 译名/新歌手稳定零命中（如 SIENNA SPIRO 返回 data:null）→ 误报「未找到该歌手」。
        // 名字先剥 <em> 高亮，否则登记的是 "<em>xxx</em>"，反查会精确相等落空。
        registerPerformers(
            hash,
            parsePerformerArray(
                song.optJSONArray("Singers"),
                nameKeys = listOf("name"),
                idKeys = listOf("id"),
                nameTransform = { stripSearchHighlight(it) }
            )
        )
        return searchSong
    }

    /** 歌词搜索。对应 Rust GET /search?type=lyric（complexsearch /v1/search/lyric），结果带匹配片段。 */
    suspend fun searchLyricSongs(keyword: String, page: Int = 1, pageSize: Int = 20): Result<List<KugouLyricSearchResult>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().searchSongs(keyword, page, pageSize, type = "lyric").fold(
                    onSuccess = { json ->
                        val data = json.optJSONObject("data") ?: json
                        val list = data.optJSONArray("lists")
                            ?: data.optJSONArray("songs")
                            ?: data.optJSONArray("info")
                        if (list == null) {
                            return@fold Result.failure<List<KugouLyricSearchResult>>(
                                IllegalStateException("歌词搜索响应缺少列表")
                            )
                        }
                        val results = (0 until list.length()).mapNotNull { i ->
                            runCatching {
                                val obj = list.getJSONObject(i)
                                parseSearchSong(obj)?.let { song ->
                                    KugouLyricSearchResult(
                                        song = song,
                                        lyricFragment = stripSearchHighlight(obj.optString("Lyric")).ifEmpty { null }
                                    )
                                }
                            }.getOrNull()
                        }.filter { it.song.hash.isNotEmpty() }
                        Result.success(results)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "searchLyricSongs exception", e)
                Result.failure(e)
            }
        }

    /** 热搜榜。对应 Rust GET /search/hot（msearch /api/v3/search/hot_tab）。 */
    suspend fun getHotSearch(): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().searchHot().fold(
                onSuccess = { json ->
                    val data = json.opt("data") ?: json
                    val list = when (data) {
                        is JSONArray -> data
                        is JSONObject -> data.optJSONArray("list") ?: data.optJSONArray("info")
                        else -> null
                    }
                    val words = list?.let { arr ->
                        (0 until arr.length()).mapNotNull { i ->
                            runCatching {
                                when (val e = arr.get(i)) {
                                    is String -> e
                                    is JSONObject -> listOf("searchword", "keyword", "name")
                                        .firstNotNullOfOrNull { key -> e.optString(key).ifEmpty { null } }
                                    else -> null
                                }
                            }.getOrNull()
                        }.filter { it.isNotBlank() }
                    } ?: emptyList()
                    Result.success(words)
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getHotSearch exception", e)
            Result.failure(e)
        }
    }

    /**
     * 搜索联想。对应 Rust GET /search/suggest（searchtip /v2/getSearchTip）。
     * data[].RecordDatas[].HintInfo 为字符串或 {HintWords} 双形态（对齐上游解析）。
     */
    suspend fun getSearchSuggest(keywords: String): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().searchSuggest(keywords).fold(
                onSuccess = { json ->
                    val data = json.opt("data")
                    val words = mutableListOf<String>()
                    when (data) {
                        is JSONArray -> {
                            for (i in 0 until data.length()) {
                                val category = data.optJSONObject(i) ?: continue
                                val records = category.optJSONArray("RecordDatas") ?: continue
                                for (j in 0 until records.length()) {
                                    val record = records.optJSONObject(j) ?: continue
                                    when (val hint = record.opt("HintInfo")) {
                                        is String -> if (hint.isNotBlank()) words.add(hint)
                                        is JSONObject ->
                                            listOf("HintWords", "keyword")
                                                .firstNotNullOfOrNull { key -> hint.optString(key).ifEmpty { null } }
                                                ?.let { if (it.isNotBlank()) words.add(it) }
                                    }
                                }
                            }
                        }

                        is JSONObject -> {
                            val list = data.optJSONArray("list") ?: data.optJSONArray("info")
                            list?.let { arr ->
                                for (i in 0 until arr.length()) {
                                    when (val e = arr.get(i)) {
                                        is String -> if (e.isNotBlank()) words.add(e)
                                        is JSONObject -> listOf("keyword", "searchword", "name")
                                            .firstNotNullOfOrNull { key -> e.optString(key).ifEmpty { null } }
                                            ?.let { if (it.isNotBlank()) words.add(it) }
                                    }
                                }
                            }
                        }
                    }
                    Result.success(words.distinct())
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getSearchSuggest exception", e)
            Result.failure(e)
        }
    }

    /** 专辑搜索。对应 Rust GET /search/album（msearchcdn /api/v3/search/singer 同族），字段同族 /top/album。 */
    suspend fun searchAlbums(keyword: String, page: Int = 1, pageSize: Int = 20): Result<List<KugouNewAlbum>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().searchAlbums(keyword, page, pageSize).fold(
                    onSuccess = { json ->
                        val data = json.optJSONObject("data") ?: json
                        val list = data.optJSONArray("info")
                            ?: data.optJSONArray("list")
                            ?: data.optJSONArray("albums")
                        if (list == null) {
                            return@fold Result.failure<List<KugouNewAlbum>>(
                                IllegalStateException("专辑搜索响应缺少列表")
                            )
                        }
                        val albums = (0 until list.length()).mapNotNull { i ->
                            runCatching {
                                val a = list.getJSONObject(i)
                                val albumId = a.optString("albumid", a.optString("album_id"))
                                val name = stripSearchHighlight(
                                    a.optString("albumname", a.optString("album_name"))
                                )
                                if (albumId.isEmpty() || name.isEmpty()) return@runCatching null
                                KugouNewAlbum(
                                    albumId = albumId,
                                    name = name,
                                    singerName = stripSearchHighlight(
                                        a.optString("singername", a.optString("author_name", ""))
                                    ),
                                    coverUrl = resolveArtworkUrl(
                                        a.optString("imgurl", a.optString("sizable_cover", ""))
                                    ) ?: "",
                                    songCount = a.optInt("songcount", a.optInt("song_count", 0)),
                                    publishTime = a.optString("publishtime", a.optString("publish_date", ""))
                                        .takeIf { it.isNotEmpty() }
                                )
                            }.getOrNull()
                        }
                        Result.success(albums)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "searchAlbums exception", e)
                Result.failure(e)
            }
        }

    /** 艺人专辑分页（供「专辑」大全页滚动加载）。真实上游路由已按 author_id 归属查询。 */
    suspend fun getArtistAlbumPage(
        artistId: String,
        artistName: String,
        page: Int = 1,
        pageSize: Int = 30
    ): Result<ArtistAlbumPage> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getArtistAlbums(artistId, page, pageSize).fold(
                onSuccess = { json ->
                    val data = json.optJSONObject("data") ?: json
                    val list = data.optJSONArray("list")
                        ?: data.optJSONArray("albums")
                        ?: data.optJSONArray("info")
                        // kmr /kmr/v1/author/albums 的 data 直接是专辑数组（无 list 包裹）
                        ?: json.optJSONArray("data")
                        ?: return@fold Result.failure<ArtistAlbumPage>(
                            IllegalStateException("艺人专辑响应缺少列表")
                        )
                    val albums = (0 until list.length()).mapNotNull { index ->
                        runCatching {
                            val item = list.getJSONObject(index)
                            val albumId = item.optString("albumid")
                                .ifEmpty { item.optString("album_id") }
                                .ifEmpty { item.optString("AlbumID") }
                                .ifEmpty { item.optString("id") }
                            val name = stripSearchHighlight(
                                item.optString("albumname")
                                    .ifEmpty { item.optString("album_name") }
                                    .ifEmpty { item.optString("AlbumName") }
                                    .ifEmpty { item.optString("name") }
                            )
                            if (albumId.isEmpty() || name.isEmpty()) return@runCatching null
                            KugouNewAlbum(
                                albumId = albumId,
                                name = name,
                                singerName = stripSearchHighlight(
                                    item.optString("singername")
                                        .ifEmpty { item.optString("author_name") }
                                        .ifEmpty { artistName }
                                ),
                                coverUrl = resolveArtworkUrl(
                                    item.optString("imgurl")
                                        .ifEmpty { item.optString("sizable_cover") }
                                        .ifEmpty { item.optString("img") }
                                        .ifEmpty { item.optString("pic") }
                                ) ?: "",
                                songCount = item.optInt("songcount", item.optInt("song_count", 0)),
                                publishTime = item.optString("publishtime")
                                    .ifEmpty { item.optString("publish_date") }
                                    .takeIf { it.isNotEmpty() }
                            )
                        }.getOrNull()
                    }
                    Result.success(ArtistAlbumPage(albums, list.length()))
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getArtistAlbumPage exception", e)
            Result.failure(e)
        }
    }

    /** 艺人专辑。真实上游路由已按 author_id 归属查询，不做搜索候选或逐张详情验证。 */
    suspend fun getVerifiedArtistAlbums(
        artistId: String,
        artistName: String
    ): Result<List<KugouNewAlbum>> = getArtistAlbumPage(artistId, artistName).map { it.albums }


    /** 歌单搜索。对应 Rust GET /search/special（mobilecdnbj /api/v3/search/special）。 */
    suspend fun searchSpecials(keyword: String, page: Int = 1, pageSize: Int = 20): Result<List<KugouPlaylistBrief>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().searchSpecial(keyword, page, pageSize).fold(
                    onSuccess = { json ->
                        val playlists = parseSpecialPlaylists(json, ::resolveArtworkUrl)
                        if (playlists.isEmpty() && specialPlaylistListArray(json) == null) {
                            return@fold Result.failure<List<KugouPlaylistBrief>>(
                                IllegalStateException("歌单搜索响应缺少列表")
                            )
                        }
                        // 证据链：gcid 是否为 collection_ 串决定了详情页 /playlist/track/all
                        // 会不会回 502/20010；下次复现可直接从 logcat 自证。
                        Log.d(TAG, "/search/special gcid sample: ${playlists.firstOrNull()?.globalCollectionId}")
                        Result.success(playlists)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "searchSpecials exception", e)
                Result.failure(e)
            }
        }

    // ---------- 排行榜（Discovery；协议对齐 md3Music KugouRankList / getRankAudio） ----------

    /**
     * 排行榜列表（对齐 Dart getRankList → KugouRankList.fromJson）。
     * GET /rank/list?withsong=1 → data.info[]，双写兼容 rankid|id、rankname|name、
     * imgurl|img_9|banner_9；封面经 [resolveArtworkUrl] 替换 {size} 并升级 https。
     */
    suspend fun getRankList(): Result<List<KugouRank>> = withContext(Dispatchers.IO) {
        try {
            val json = KugouApiService.getInstance().getRankList().getOrNull()
                ?: return@withContext Result.failure(IOException("/rank/list 请求失败"))
            val data = json.optJSONObject("data") ?: json
            val arr = data.optJSONArray("info")
                ?: data.optJSONArray("list")
                ?: data.optJSONArray("ranks")
                ?: return@withContext Result.success(emptyList())
            val list = (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val r = arr.getJSONObject(i)
                    val id = r.optString("rankid", r.optString("id", r.optString("rank_id")))
                    val name = r.optString("rankname", r.optString("name"))
                    if (id.isEmpty() || name.isEmpty()) return@runCatching null
                    KugouRank(
                        rankId = id,
                        name = name,
                        coverUrl = resolveArtworkUrl(
                            r.optString("imgurl", r.optString("img_9", r.optString("banner_9")))
                        ) ?: "",
                        // 实测 /rank/list 无 songcount/song_count 字段（239KB 响应中 0 次出现），
                        // 真实总数在每个榜单项的 extra.resp.all_total（如 TOP500→500）
                        songCount = r.optInt("songcount", r.optInt("song_count",
                            r.optJSONObject("extra")?.optJSONObject("resp")?.optInt("all_total", 0) ?: 0))
                    )
                }.getOrNull()
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 榜单全部歌曲（对齐 Dart getRankSongs：分页循环拉全量，batch 30、
     * 上限 100 页防异常翻页；末页不足一页即停）。
     */
    suspend fun getRankSongs(rankId: String): Result<List<KugouRankSong>> = withContext(Dispatchers.IO) {
        try {
            val api = KugouApiService.getInstance()
            val all = mutableListOf<KugouRankSong>()
            for (page in 1..100) {
                val json = api.getRankAudio(rankId, page = page, pageSize = 30).getOrNull()
                    ?: return@withContext if (all.isEmpty()) {
                        Result.failure(IOException("/rank/audio 请求失败"))
                    } else {
                        Result.success(all)
                    }
                val pageSongs = parseRankSongs(json)
                all.addAll(pageSongs)
                if (pageSongs.size < 30) break
            }
            Log.d(TAG, "getRankSongs rankId=$rankId parsed=${all.size}")
            Result.success(all)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 榜单歌曲单页解析（对齐 Dart KugouSongDetail.fromJson 完整字段链）。
     *  实测 /rank/audio 的 data.songlist[] 为 kmr 原始嵌套结构（顶层有 songname，
     *  Rust 的扁平化判断因此短路原样透传）：hash 在 audio_info.hash / trans_param.ogg_128_hash，
     *  封面在 trans_param.union_cover / album_info.sizable_cover，duration 在 audio_info.duration。 */
    private fun parseRankSongs(json: JSONObject): List<KugouRankSong> {
        val data = json.optJSONObject("data") ?: json
        val arr = data.optJSONArray("songlist")
            ?: data.optJSONArray("list")
            ?: data.optJSONArray("songs")
            ?: data.optJSONArray("info")
            ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val s = arr.getJSONObject(i)
                val transParam = s.optJSONObject("trans_param")
                val audioInfo = s.optJSONObject("audio_info")
                val albumInfo = s.optJSONObject("album_info")
                // hash：对齐 Dart 完整链（含嵌套兑底）
                val hash = s.optString("hash").ifEmpty { s.optString("FileHash") }
                    .ifEmpty { s.optString("Hash128") }
                    .ifEmpty { s.optString("SQFileHash") }
                    .ifEmpty { s.optString("HQFileHash") }
                    .ifEmpty { transParam?.optString("ogg_128_hash") ?: "" }
                    .ifEmpty { audioInfo?.optString("hash") ?: "" }
                if (hash.isEmpty()) return@runCatching null
                // 歌手：author_name 优先（本接口实测顶层存在），SingerName/artist_name/singername 兑底
                val performers = parsePerformerArray(
                    s.optJSONArray("singerinfo"),
                    nameKeys = listOf("name"),
                    idKeys = listOf("id")
                ).ifEmpty {
                    parsePerformerArray(
                        s.optJSONArray("authors"),
                        nameKeys = listOf("author_name", "name"),
                        idKeys = listOf("author_id", "id")
                    )
                }
                var author = s.optString("author_name")
                    .ifEmpty { s.optString("SingerName") }
                    .ifEmpty { s.optString("artist_name") }
                    .ifEmpty { s.optString("singername") }
                if (author.isEmpty()) {
                    val si = s.optJSONArray("singerinfo")
                    if (si != null && si.length() > 0) {
                        author = (0 until si.length()).mapNotNull { j ->
                            si.optJSONObject(j)?.optString("name")?.takeIf { it.isNotEmpty() }
                        }.joinToString("、")
                    }
                }
                // 歌名：songname 优先（对齐 Dart toSong：仅含 " - " 时剥前缀，歌手缺失时从文件名提取）
                val rawName = s.optString("songname")
                    .ifEmpty { s.optString("SongName") }
                    .ifEmpty { s.optString("name") }
                    .ifEmpty { s.optString("ori_audio_name") }
                    .ifEmpty { s.optString("FileName") }
                    .ifEmpty { s.optString("filename") }
                    .ifEmpty { s.optJSONObject("base")?.optString("audio_name") ?: "" }
                var title = rawName
                val sepIdx = rawName.indexOf(" - ")
                if (sepIdx > 0) {
                    val rest = rawName.substring(sepIdx + 3)
                    if (rest.isNotBlank()) {
                        if (author.isEmpty()) author = rawName.substring(0, sepIdx)
                        title = rest
                    }
                }
                // 专辑名：含 album_info.album_name 嵌套兑底
                val albumName = s.optString("album_name")
                    .ifEmpty { s.optString("AlbumName") }
                    .ifEmpty { s.optString("albumname") }
                    .ifEmpty { s.optJSONObject("albuminfo")?.optString("name") ?: "" }
                    .ifEmpty { albumInfo?.optString("album_name") ?: "" }
                    .takeIf { it.isNotEmpty() }
                // duration：对齐 Dart _normalizeDuration（原始值 > 10000 视为毫秒，除以 1000）；
                // 实测 kmr 嵌套结构无顶层 duration/audio_info.duration，毫秒时长在
                // audio_info.duration_128/320/flac/high（对齐 Dart 闭包兑底顺序）
                val rawDuration = sequenceOf(
                    s.optLong("time_length", -1L),
                    s.optLong("HQDuration", -1L),
                    s.optLong("Duration", -1L),
                    s.optLong("duration", -1L),
                    audioInfo?.optLong("duration", -1L) ?: -1L,
                    s.optLong("SuperDuration", -1L),
                    s.optLong("timelength", -1L),
                    audioInfo?.optLong("duration_flac", -1L) ?: -1L,
                    audioInfo?.optLong("duration_320", -1L) ?: -1L,
                    audioInfo?.optLong("duration_high", -1L) ?: -1L,
                    audioInfo?.optLong("duration_128", -1L) ?: -1L
                ).firstOrNull { it >= 0 } ?: 0L
                val durationSec = if (rawDuration > 10000) rawDuration / 1000 else rawDuration
                // 封面：含 trans_param.union_cover / album_info.sizable_cover 嵌套兑底
                val artwork = s.optString("sizable_cover")
                    .ifEmpty { s.optString("Image") }
                    .ifEmpty { s.optString("ImgUrl") }
                    .ifEmpty { s.optString("img") }
                    .ifEmpty { s.optString("pic") }
                    .ifEmpty { s.optString("cover") }
                    .ifEmpty { transParam?.optString("union_cover") ?: "" }
                    .ifEmpty { albumInfo?.optString("sizable_cover") ?: "" }
                    .ifEmpty { albumInfo?.optString("cover") ?: "" }
                // 榜单路径此前从不登记身份：播放历史上报按 hash 查 mixsongid 会查不到，
                // 导致 mxid=0 静默跳过（听歌时长不记账）。与 KMR 段（:1303-1310）同款多字段兜底。
                val mixsongId = sequenceOf(
                    s.optLong("mixsongid", 0L),
                    s.optLong("MixSongID", 0L),
                    s.optLong("album_audio_id", 0L)
                ).firstOrNull { it > 0 } ?: 0L
                val albumId = albumInfo?.optLong("album_id", 0L)?.takeIf { it > 0 }
                    ?: s.optLong("album_id", 0L)
                registerSongIdentity(hash, albumId, mixsongId, 0)
                registerPerformers(hash, performers)
                KugouRankSong(
                    hash = hash,
                    name = title,
                    author = author,
                    albumName = albumName,
                    durationSec = durationSec,
                    artworkUrl = resolveArtworkUrl(artwork)
                )
            }.getOrNull()
        }
    }

    /** 榜单歌曲 → 队列用 [YosMediaItem]（占位符 URI，真实 URL 由播放器惰性解析；duration 秒→毫秒）。 */
    fun toQueueMediaItem(song: KugouRankSong): YosMediaItem = buildQueueItem(
        hash = song.hash,
        title = song.name,
        artist = song.author,
        album = song.albumName,
        durationMs = song.durationSec * 1000,
        artworkUrl = song.artworkUrl
    )

    /** 榜单歌曲 → 仅展示用 [YosMediaItem]（uri 为空，复用 MusicList Item 视觉规范）。 */
    fun toDisplayMediaItem(song: KugouRankSong): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = "kugou-online-${song.hash.lowercase()}",
        mimeType = "audio/mpeg",
        title = song.name,
        writer = null,
        compilation = null,
        composer = null,
        artists = song.author,
        album = song.albumName,
        albumArtists = null,
        thumb = song.artworkUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = song.author,
        addDate = null,
        duration = song.durationSec * 1000,
        modifiedDate = null,
        cdTrackNumber = null
    )

    // ---------- 新歌 / 新专辑 / 在线专辑（Discovery 第二阶段） ----------

    /**
     * 新歌速递（Discovery「新歌」横向 Section）。对齐 Dart getTopSong（纯 API 封装，无 UI 消费）。
     * GET /top/song?page= → data 直接是 KMR 原始歌曲数组（与 /rank/audio 同构），
     * 单页 30 首、total 顶层声明；第一版只取首页，不做分页/查看全部。
     */
    suspend fun getTopSongs(page: Int = 1, pageSize: Int = 30): Result<List<KugouNewSong>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getTopSong(page).fold(
                    onSuccess = { json ->
                        Result.success(parseTopSongs(json))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getTopSongs exception", e)
                Result.failure(e)
            }
        }

    /**
     * 新专辑推荐（Discovery「新专辑」横向 Section）。对齐 Dart getTopAlbum。
     * GET /top/album?page= → data 按地区分 chn/eur/jpn/kor，扁平合并为单一列表。
     */
    suspend fun getTopAlbums(page: Int = 1, pageSize: Int = 30): Result<List<KugouNewAlbum>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getTopAlbum(page).fold(
                    onSuccess = { json ->
                        Result.success(parseTopAlbums(json))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getTopAlbums exception", e)
                Result.failure(e)
            }
        }

    /**
     * 在线专辑详情（头部元数据）。GET /album/detail?album_id= → data 为数组取第一个。
     * songCount 真机实测 /album/detail 无 songcount 字段，返回 0；详情页以实际加载歌曲数为准。
     */
    suspend fun getAlbumDetail(albumId: String): Result<KugouAlbumDetail> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getAlbumDetail(albumId).fold(
                onSuccess = { json ->
                    val item = json.optJSONArray("data")?.optJSONObject(0)
                        ?: return@fold Result.failure<KugouAlbumDetail>(
                            IllegalStateException("专辑详情响应为空")
                        )
                    val id = item.optString("album_id", item.optString("albumid", albumId))
                    val name = stripSearchHighlight(
                        item.optString("album_name", item.optString("albumname", ""))
                    )
                    val rawArtist = stripSearchHighlight(
                        item.optString("author_name", item.optString("singername", ""))
                    )
                    // 逐项作者：优先 authors[]（含 author_id，可精确进艺人页）；
                    // 缺失时按枚举分隔符拆 author_name（合辑/多歌手会拼成一整串）。
                    val parsedAuthors = item.optJSONArray("authors")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i ->
                            val a = arr.optJSONObject(i) ?: return@mapNotNull null
                            val n = stripSearchHighlight(a.optString("author_name")).trim()
                                .takeIf { it.isNotEmpty() }
                                ?: return@mapNotNull null
                            AlbumArtist(a.optString("author_id").trim(), n)
                        }
                    }.orEmpty()
                    val artists = parsedAuthors.ifEmpty {
                        splitArtistNames(rawArtist).map { AlbumArtist("", it) }
                    }
                    val artist = artists.firstOrNull()?.name ?: rawArtist
                    val artistId = artists.firstOrNull()?.id?.takeIf { it.isNotEmpty() }
                    val cover = item.optString("sizable_cover", item.optString("imgurl", ""))
                    Result.success(
                        KugouAlbumDetail(
                            albumId = id,
                            name = name,
                            artistName = artist,
                            coverUrl = resolveArtworkUrl(cover) ?: "",
                            intro = item.optString("intro", "").takeIf { it.isNotEmpty() },
                            publishDate = item.optString("publish_date", item.optString("publishtime", ""))
                                .takeIf { it.isNotEmpty() },
                            songCount = item.optInt("songcount", item.optInt("song_count", 0)),
                            artistId = artistId,
                            artists = artists
                        )
                    )
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getAlbumDetail exception", e)
            Result.failure(e)
        }
    }

    /**
     * 把「A、B、C」这类拼接作者串按枚举分隔符拆成逐个作者。
     * 只按中文顿号/逗号与半角逗号/分号拆，不拆 `&` 和 `/`（避免误伤 "Simon & Garfunkel"
     * 这类本身含符号的乐队名）；去重去空。
     */
    private fun splitArtistNames(raw: String): List<String> =
        raw.split('、', '，', ',', '；', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /**
     * 在线专辑全量歌曲（分页拉取）。GET /album/songs?album_id=&page=&pagesize=
     * → data.songs[] 扁平结构，duration 实测毫秒；末页不足 30 即停，上限 100 页防异常翻页。
     */
    suspend fun getAlbumSongs(albumId: String): Result<List<KugouNewSong>> = withContext(Dispatchers.IO) {
        try {
            val api = KugouApiService.getInstance()
            val all = mutableListOf<KugouNewSong>()
            for (page in 1..100) {
                val json = api.getAlbumSongs(albumId, page = page, pageSize = 30).getOrNull()
                    ?: return@withContext if (all.isEmpty()) {
                        Result.failure(IOException("/album/songs 请求失败"))
                    } else {
                        Result.success(all)
                    }
                val pageSongs = parseAlbumSongs(json, fallbackAlbumId = albumId.toLongOrNull() ?: 0L)
                all.addAll(pageSongs)
                if (pageSongs.size < 30) break
            }
            Log.d(TAG, "getAlbumSongs albumId=$albumId parsed=${all.size}")
            Result.success(all)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** /top/song 单页解析：data 直接是数组（区别于 /rank/audio 的 data.songlist）。
     *  每项为 KMR 原始结构，顶层 hash/songname/author_name/album_name/timelength(ms)/
     *  album_sizable_cover；duration > 10000 视为毫秒，否则视为秒换算。 */
    private fun parseTopSongs(json: JSONObject): List<KugouNewSong> {
        val data = json.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            runCatching {
                val s = data.getJSONObject(i)
                val transParam = s.optJSONObject("trans_param")
                val audioInfo = s.optJSONObject("audio_info")
                val albumInfo = s.optJSONObject("album_info")
                val hash = s.optString("hash").ifEmpty { s.optString("FileHash") }
                    .ifEmpty { s.optString("Hash128") }
                    .ifEmpty { transParam?.optString("ogg_128_hash") ?: "" }
                    .ifEmpty { audioInfo?.optString("hash") ?: "" }
                if (hash.isEmpty()) return@runCatching null

                val performers = parsePerformerArray(
                    s.optJSONArray("singerinfo"),
                    nameKeys = listOf("name"),
                    idKeys = listOf("id")
                ).ifEmpty {
                    parsePerformerArray(
                        s.optJSONArray("authors"),
                        nameKeys = listOf("author_name", "name"),
                        idKeys = listOf("author_id", "id")
                    )
                }
                var author = s.optString("author_name")
                    .ifEmpty { s.optString("SingerName") }
                    .ifEmpty { s.optString("artist_name") }
                    .ifEmpty { s.optString("singername") }
                if (author.isEmpty()) {
                    val authors = s.optJSONArray("authors")
                    if (authors != null && authors.length() > 0) {
                        author = (0 until authors.length()).mapNotNull { j ->
                            authors.optJSONObject(j)?.optString("author_name")?.takeIf { it.isNotEmpty() }
                        }.joinToString("、")
                    }
                }
                if (author.isEmpty()) {
                    val si = s.optJSONArray("singerinfo")
                    if (si != null && si.length() > 0) {
                        author = (0 until si.length()).mapNotNull { j ->
                            si.optJSONObject(j)?.optString("name")?.takeIf { it.isNotEmpty() }
                        }.joinToString("、")
                    }
                }

                val rawName = s.optString("songname").ifEmpty { s.optString("SongName") }
                    .ifEmpty { s.optString("name") }
                    .ifEmpty { s.optString("filename") }
                var title = rawName
                val sepIdx = rawName.indexOf(" - ")
                if (sepIdx > 0) {
                    val rest = rawName.substring(sepIdx + 3)
                    if (rest.isNotBlank()) {
                        if (author.isEmpty()) author = rawName.substring(0, sepIdx)
                        title = rest
                    }
                }

                val albumName = s.optString("album_name").ifEmpty { s.optString("albumname") }
                    .ifEmpty { albumInfo?.optString("album_name") ?: "" }
                    .takeIf { it.isNotEmpty() }

                val rawDuration = sequenceOf(
                    s.optLong("timelength", -1L),
                    s.optLong("duration", -1L),
                    s.optLong("time_length", -1L),
                    audioInfo?.optLong("duration", -1L) ?: -1L,
                    audioInfo?.optLong("duration_128", -1L) ?: -1L,
                    audioInfo?.optLong("duration_320", -1L) ?: -1L
                ).firstOrNull { it >= 0 } ?: 0L
                val durationMs = if (rawDuration > 10000) rawDuration else rawDuration * 1000

                val artwork = s.optString("album_sizable_cover")
                    .ifEmpty { s.optString("sizable_cover") }
                    .ifEmpty { s.optString("Image") }
                    .ifEmpty { s.optString("ImgUrl") }
                    .ifEmpty { s.optString("img") }
                    .ifEmpty { s.optString("pic") }
                    .ifEmpty { s.optString("cover") }
                    .ifEmpty { transParam?.optString("union_cover") ?: "" }
                    .ifEmpty { albumInfo?.optString("sizable_cover") ?: "" }
                    .ifEmpty { albumInfo?.optString("cover") ?: "" }

                val topMixsongId = sequenceOf(
                    s.optLong("mixsongid", 0L),
                    s.optLong("MixSongID", 0L),
                    s.optLong("album_audio_id", 0L),
                    s.optLong("AlbumAudioID", 0L),
                    s.optLong("add_mixsongid", 0L),
                    s.optJSONObject("base")?.optLong("album_audio_id", 0L) ?: 0L,
                    audioInfo?.optLong("album_audio_id", 0L) ?: 0L
                ).firstOrNull { it > 0L } ?: 0L
                val topAlbumId = sequenceOf(
                    albumInfo?.optLong("album_id", 0L) ?: 0L,
                    s.optLong("album_id", 0L),
                    s.optLong("AlbumID", 0L)
                ).firstOrNull { it > 0L } ?: 0L
                if (topAlbumId > 0L || topMixsongId > 0L) {
                    registerSongIdentity(hash, topAlbumId, topMixsongId, 0L)
                }
                registerPerformers(hash, performers)
                KugouNewSong(
                    hash = hash,
                    name = title,
                    author = author,
                    albumName = albumName,
                    durationMs = durationMs,
                    artworkUrl = resolveArtworkUrl(artwork)
                )
            }.getOrNull()
        }
    }

    /** /top/album 单页解析：扁平合并 chn/eur/jpn/kor 四个地区数组。 */
    private fun parseTopAlbums(json: JSONObject): List<KugouNewAlbum> {
        val data = json.optJSONObject("data") ?: json
        val result = mutableListOf<KugouNewAlbum>()
        for (region in listOf("chn", "eur", "jpn", "kor")) {
            val arr = data.optJSONArray(region) ?: continue
            for (i in 0 until arr.length()) {
                runCatching {
                    val a = arr.getJSONObject(i)
                    val albumId = a.optString("albumid", a.optString("album_id"))
                    val name = stripSearchHighlight(
                        a.optString("albumname", a.optString("album_name"))
                    )
                    if (albumId.isEmpty() || name.isEmpty()) return@runCatching
                    val singer = stripSearchHighlight(
                        a.optString("singername", a.optString("author_name", ""))
                    )
                    val cover = a.optString("imgurl", a.optString("sizable_cover", ""))
                    result.add(
                        KugouNewAlbum(
                            albumId = albumId,
                            name = name,
                            singerName = singer,
                            coverUrl = resolveArtworkUrl(cover) ?: "",
                            songCount = a.optInt("songcount", a.optInt("song_count", 0)),
                            publishTime = a.optString("publishtime", a.optString("publish_date", ""))
                                .takeIf { it.isNotEmpty() }
                        )
                    )
                }.getOrNull()
            }
        }
        return result
    }

    /** /album/songs 单页解析：data.songs[] 已被 Rust 重塑为扁平结构，duration 实测毫秒。 */
    private fun parseAlbumSongs(json: JSONObject, fallbackAlbumId: Long = 0L): List<KugouNewSong> {
        val data = json.optJSONObject("data") ?: json
        val arr = data.optJSONArray("songs")
            ?: data.optJSONArray("list")
            ?: data.optJSONArray("info")
            ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val s = arr.getJSONObject(i)
                val hash = s.optString("hash").ifEmpty { s.optString("hash_128") }
                if (hash.isEmpty()) return@runCatching null

                val performers = parsePerformerArray(
                    s.optJSONArray("singerinfo"),
                    nameKeys = listOf("name"),
                    idKeys = listOf("id")
                ).ifEmpty {
                    parsePerformerArray(
                        s.optJSONArray("authors"),
                        nameKeys = listOf("author_name", "name"),
                        idKeys = listOf("author_id", "id")
                    )
                }
                var author = s.optString("author_name", s.optString("singername", ""))
                if (author.isEmpty()) {
                    val si = s.optJSONArray("singerinfo")
                    if (si != null && si.length() > 0) {
                        author = (0 until si.length()).mapNotNull { j ->
                            si.optJSONObject(j)?.optString("name")?.takeIf { it.isNotEmpty() }
                        }.joinToString("、")
                    }
                }

                val rawName = s.optString("songname", s.optString("name", ""))
                var title = rawName
                val sepIdx = rawName.indexOf(" - ")
                if (sepIdx > 0) {
                    val rest = rawName.substring(sepIdx + 3)
                    if (rest.isNotBlank()) {
                        if (author.isEmpty()) author = rawName.substring(0, sepIdx)
                        title = rest
                    }
                }

                val rawDuration = s.optLong("duration", 0L)
                val durationMs = if (rawDuration > 10000) rawDuration else rawDuration * 1000

                val artwork = s.optString("cover")
                    .ifEmpty { s.optString("sizable_cover") }
                    .ifEmpty { s.optString("img") }
                    .ifEmpty { s.optString("pic") }

                val albumIdNum = sequenceOf(
                    s.optLong("album_id", 0L),
                    s.optLong("AlbumID", 0L),
                    s.optJSONObject("album_info")?.optLong("album_id", 0L) ?: 0L,
                    s.optJSONObject("base")?.optLong("album_id", 0L) ?: 0L,
                    fallbackAlbumId
                ).firstOrNull { it > 0L } ?: 0L
                val mixsongId = sequenceOf(
                    s.optLong("mixsongid", 0L),
                    s.optLong("MixSongID", 0L),
                    s.optLong("album_audio_id", 0L),
                    s.optLong("AlbumAudioID", 0L),
                    s.optLong("add_mixsongid", 0L),
                    s.optJSONObject("base")?.optLong("album_audio_id", 0L) ?: 0L,
                    s.optJSONObject("audio_info")?.optLong("album_audio_id", 0L) ?: 0L
                ).firstOrNull { it > 0L } ?: 0L
                if (albumIdNum > 0L || mixsongId > 0L) {
                    registerSongIdentity(hash, albumIdNum, mixsongId, 0L)
                }
                registerPerformers(hash, performers)
                KugouNewSong(
                    hash = hash,
                    name = title,
                    author = author,
                    albumName = s.optString("album_name", "").takeIf { it.isNotEmpty() },
                    durationMs = durationMs,
                    artworkUrl = resolveArtworkUrl(artwork)
                )
            }.getOrNull()
        }
    }

    /**
     * 通用 KMR 歌曲数组提取：每日推荐 /personal/fm /artist/audios 的 data 形态不一
     * （对象包 song_list/songs/list/info，或直接为数组），统一在此归一。
     */
    private fun extractSongArray(json: JSONObject): JSONArray? {
        when (val data = json.opt("data")) {
            is JSONArray -> return data
            is JSONObject -> return data.optJSONArray("song_list")
                ?: data.optJSONArray("songs")
                ?: data.optJSONArray("list")
                ?: data.optJSONArray("info")
        }
        return json.optJSONArray("song_list")
            ?: json.optJSONArray("songs")
            ?: json.optJSONArray("list")
            ?: json.optJSONArray("info")
    }

    /**
     * 通用歌曲条目解析（/recommend/songs、/personal/fm、/artist/audios、/top/card/youth 共用），
     * 字段族与 /top/song 同构但键位不定，全部做宽容回退；duration > 10000 视为毫秒。
     */
    private fun parseKmrSongItem(s: JSONObject): KugouNewSong? =
        parseKmrSongFields(
            fields = s.toFieldMap(),
            artworkResolver = ::resolveArtworkUrl
        ) { hash, albumId, mixsongId, performers ->
            // KMR 字段族（FM/每日推荐/艺人歌曲/卡片推荐等）顺带登记身份：播放历史上报要按 hash 查 mixsongid
            registerSongIdentity(hash, albumId, mixsongId, 0)
            registerPerformers(hash, performers)
        }

    /** 通用歌曲列表解析：提取数组 → 逐项宽容解析，过滤无 hash 条目。 */
    private fun parseSongDetailList(json: JSONObject): List<KugouNewSong> {
        val arr = extractSongArray(json) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching { parseKmrSongItem(arr.getJSONObject(i)) }.getOrNull()
        }
    }

    const val CARD_ID_VIP_RECOMMEND = 3006
    const val CARD_ID_NICHE_TREASURE = 3004

    /** 解析 `/top/card/youth` 响应列表（与 [parseSongDetailList] 同构，暴露给单测复用）。 */
    internal fun parseTopCardYouthSongs(json: JSONObject): List<KugouNewSong> =
        parseSongDetailList(json)

    /**
     * 概念版卡片推荐（/top/card/youth）：支持 VIP 专属推荐（3006）、小众宝藏佳作（3004）等。
     */
    suspend fun getTopCardYouthSongs(
        cardId: Int,
        pageSize: Int = 30,
        tagId: String? = null
    ): Result<List<KugouNewSong>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getTopCardYouth(cardId, pageSize, tagId).fold(
                onSuccess = { json -> Result.success(parseTopCardYouthSongs(json)) },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getTopCardYouthSongs(cardId=$cardId) exception", e)
            Result.failure(e)
        }
    }

    /** VIP 专属推荐（Discovery 顶部「VIP专属推荐」；`/top/card/youth?card_id=3006`）。 */
    suspend fun getVipRecommendSongs(pageSize: Int = 30): Result<List<KugouNewSong>> =
        getTopCardYouthSongs(CARD_ID_VIP_RECOMMEND, pageSize)

    /** 小众宝藏佳作（Discovery「小众宝藏佳作」Music Story；`/top/card/youth?card_id=3004`）。 */
    suspend fun getNicheTreasureSongs(pageSize: Int = 30): Result<List<KugouNewSong>> =
        getTopCardYouthSongs(CARD_ID_NICHE_TREASURE, pageSize)

    /**
     * 每日推荐歌曲（Discovery「每日推荐」；对齐 Dart getRecommendDaily）。
     * GET /recommend/songs → data.song_list[]（KMR 歌曲字段族，结构不定走通用解析）。
     * userid 经 authHeader() cookie 带入；未登录 Rust 侧回退 userid=0 的通用推荐。
     */
    suspend fun getEverydayRecommendSongs(): Result<List<KugouNewSong>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getRecommendDailySongs().fold(
                onSuccess = { json ->
                    parseEverydayRecommendResult(
                        root = json.toFieldMap(),
                        artworkResolver = ::resolveArtworkUrl
                    ) { hash, albumId, mixsongId, performers ->
                        registerSongIdentity(hash, albumId, mixsongId, 0)
                        registerPerformers(hash, performers)
                    }
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getEverydayRecommendSongs exception", e)
            Result.failure(e)
        }
    }

    /**
     * 私人FM 歌曲列表（Discovery「私人电台」；对齐 Dart getPersonalFm）。
     * GET /personal/fm → data.song_list[]；需登录（未登录上游返回错误，UI 侧先做登录门控）。
     */
    suspend fun getPersonalFmSongs(
        mode: String = "normal",
        hash: String = "",
        songId: String = ""
    ): Result<List<KugouNewSong>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getPersonalFm(mode = mode, hash = hash, songId = songId).fold(
                onSuccess = { json ->
                    val songs = parseSongDetailList(json)
                    if (songs.isEmpty()) {
                        Result.failure(IOException("私人FM 未返回歌曲（可能未登录或无可用推荐）"))
                    } else {
                        Result.success(songs)
                    }
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getPersonalFmSongs exception", e)
            Result.failure(e)
        }
    }

    /** 新歌 → 队列用 [YosMediaItem]（占位符 URI，真实 URL 由播放器惰性解析）。 */
    fun toQueueMediaItem(song: KugouNewSong): YosMediaItem = buildQueueItem(
        hash = song.hash,
        title = song.name,
        artist = song.author,
        album = song.albumName,
        durationMs = song.durationMs,
        artworkUrl = song.artworkUrl
    )

    internal fun onlineMediaId(hash: String): String = "kugou-online-${hash.lowercase()}"

    /** 新歌 → 仅展示用 [YosMediaItem]（uri 为空，复用 MusicList Item 视觉规范）。 */
    fun toDisplayMediaItem(song: KugouNewSong): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = onlineMediaId(song.hash),
        mimeType = "audio/mpeg",
        title = song.name,
        writer = null,
        compilation = null,
        composer = null,
        artists = song.author,
        album = song.albumName,
        albumArtists = null,
        thumb = song.artworkUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = song.author,
        addDate = null,
        duration = song.durationMs,
        modifiedDate = null,
        cdTrackNumber = null
    )

    // ---------- 云端收藏（酷狗系统「我喜欢」，协议对齐 md3Music FavoritesProvider） ----------

    /** 云端收藏状态：hash 集合（小写）。Compose State，UI 直接读取重组，不发网络请求。 */
    val favoriteHashes = mutableStateOf<Set<String>>(emptySet())

    /** 歌曲身份：hash(小写) → 收藏协议所需 albumId/mixsongId/fileId。 */
    data class SongIdentity(val albumId: Long, val mixsongId: Long, val fileId: Long)

    private val songIdentity = ConcurrentHashMap<String, SongIdentity>()

    // 身份表持久化：播放历史上报（mxid=mixsongId）也要查这张表，而内存表在进程重启后
    // 为空——恢复队列的第一首歌会查不到身份。落 MMKV（值 "albumId|mixsongId|fileId"），
    // 读侧内存 miss 再回源。量级只有用户实际播过的歌，无需淘汰。
    private val songIdentityStore by lazy {
        runCatching { MMKV.mmkvWithID("kugou_song_identity") }.getOrNull()
    }

    /** 解析时顺带登记歌曲身份；非零字段优先，避免后续解析覆盖已有信息。 */
    fun registerSongIdentity(hash: String, albumId: Long, mixsongId: Long, fileId: Long) {
        if (hash.isEmpty()) return
        val key = hash.lowercase()
        val old = songIdentityFor(key)
        val merged = SongIdentity(
            albumId = if (albumId > 0) albumId else old?.albumId ?: 0,
            mixsongId = if (mixsongId > 0) mixsongId else old?.mixsongId ?: 0,
            fileId = if (fileId > 0) fileId else old?.fileId ?: 0
        )
        songIdentity[key] = merged
        runCatching {
            songIdentityStore?.encode(key, "${merged.albumId}|${merged.mixsongId}|${merged.fileId}")
        }
    }

    /** 查询歌曲收藏协议身份（albumId/mixsongId/fileId，解析时登记）。内存 miss 回源 MMKV。 */
    fun songIdentityFor(hash: String): SongIdentity? {
        val key = hash.lowercase()
        songIdentity[key]?.let { return it }
        val persisted = runCatching {
            songIdentityStore?.decodeString(key)?.takeIf { it.isNotEmpty() }
        }.getOrNull() ?: return null
        val parts = persisted.split("|")
        if (parts.size != 3) return null
        val identity = SongIdentity(
            albumId = parts[0].toLongOrNull() ?: 0,
            mixsongId = parts[1].toLongOrNull() ?: 0,
            fileId = parts[2].toLongOrNull() ?: 0
        )
        if (identity.albumId <= 0 && identity.mixsongId <= 0 && identity.fileId <= 0) return null
        songIdentity[key] = identity
        return identity
    }

    // ---------- 歌手 id 侧表（播放页点歌手名 → 艺人页精确直达） ----------
    // 与 songIdentity 同构：解析歌曲时把 hash → 自带的歌手列表落 MMKV，点击时按
    // 「正在播放歌的 hash + 点中的歌手名」反查 id。这里绝不能再退化回按名搜索——酷狗
    // 歌手搜索不做繁简/译名归一化，歌曲里存的原名（如「高橋洋子」）会稳定搜空，
    // 造成「歌手明明在却报未找到」。key=hash 小写，值用 org.json 数组
    // [{"n":name,"i":id},...]（多歌手全部登记，逐名可跳）。

    private val performerTable = ConcurrentHashMap<String, List<KugouPerformer>>()

    private val performerStore by lazy {
        runCatching { MMKV.mmkvWithID("kugou_performer") }.getOrNull()
    }

    /** 解析时顺带登记歌曲自带歌手；空列表不写（避免后续空解析覆盖已有信息）。 */
    fun registerPerformers(hash: String, performers: List<KugouPerformer>) {
        if (hash.isEmpty() || performers.isEmpty()) return
        val key = hash.lowercase()
        performerTable[key] = performers
        runCatching {
            val arr = JSONArray()
            performers.forEach { arr.put(JSONObject().put("n", it.name).put("i", it.id)) }
            performerStore?.encode(key, arr.toString())
        }
    }

    /** 按 hash + 歌手名反查 singerid；内存 miss 回源 MMKV。查不到返回 null（调用方回落按名搜索）。 */
    fun performerIdFor(hash: String, artistName: String): Long? {
        val performers = performersFor(hash) ?: return null
        return matchPerformerId(performers, artistName)
    }

    private fun performersFor(hash: String): List<KugouPerformer>? {
        if (hash.isEmpty()) return null
        val key = hash.lowercase()
        performerTable[key]?.let { return it }
        val persisted = runCatching {
            performerStore?.decodeString(key)?.takeIf { it.isNotEmpty() }
        }.getOrNull() ?: return null
        val parsed = runCatching {
            val arr = JSONArray(persisted)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("n", "")
                val id = obj.optLong("i", 0L)
                if (name.isEmpty() || id <= 0) null else KugouPerformer(name, id)
            }
        }.getOrNull() ?: return null
        if (parsed.isEmpty()) return null
        performerTable[key] = parsed
        return parsed
    }

    private var myFavoritePlaylist: KugouPlaylist? = null

    /**
     * 同步判断某歌单 ID 是否为当前账号的系统「我喜欢」歌单（is_def == 2）。
     * 只读进程内缓存，绝不在 UI 重组时发网络请求。
     */
    fun isMyFavoritePlaylistId(playlistId: String?): Boolean {
        val id = playlistId?.takeIf { it.isNotBlank() } ?: return false
        val fav = myFavoritePlaylist ?: return false
        return fav.listid == id || fav.gid == id
    }

    /** 定位系统「我喜欢」歌单：仅认 is_def == 2（真机实测标识），不按名称判断，避免同名普通歌单误匹配。 */
    suspend fun findMyFavoritePlaylist(): KugouPlaylist? {
        myFavoritePlaylist?.let { return it }
        val list = getMyPlaylists().getOrNull() ?: return null
        return list.firstOrNull { it.isDef == 2 }?.also { myFavoritePlaylist = it }
    }

    private var systemPlaylistIds: Set<String>? = null

    /**
     * 定位所有系统歌单（is_def != 0：「默认收藏」=1、「我喜欢」=2）的归一化 id（listid 优先，空则 gid）。
     * 仅按 is_def 判定，不按名称（酷狗可能返回同名普通歌单）。系统歌单服务端返回顺序与普通歌单不同，
     * 取歌后需统一反转（见 [getPlaylistSongs]）；「默认收藏」对老资历用户也可能是其收藏歌单，故一并反转。
     * 结果进程内缓存（系统歌单 id 恒为 1/2，跨账号亦稳定）；拉取失败返回空集且不缓存，不阻断正常加载。
     */
    suspend fun findSystemPlaylistIds(): Set<String> {
        systemPlaylistIds?.let { return it }
        val list = getMyPlaylists().getOrNull() ?: return emptySet()
        return list.filter { it.isDef != 0 }
            .map { it.listid.ifEmpty { it.gid } }
            .toSet()
            .also { systemPlaylistIds = it }
    }

    /**
     * 同步云端收藏状态：定位「我喜欢」→ 分页拉全量歌曲 → hash 集合灌入 [favoriteHashes]。
     * App 启动/登录态恢复后调用一次；同步时会顺带登记 fileid 等身份（供后续删除使用）。
     */
    suspend fun syncKugouFavorites(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                favoriteHashes.value = emptySet()
                return@withContext Result.failure<Int>(IllegalStateException("未登录酷狗账号"))
            }
            val fav = findMyFavoritePlaylist()
                ?: return@withContext Result.failure<Int>(IllegalStateException("未找到系统「我喜欢」歌单（is_def=2）"))
            val listid = fav.listid.ifEmpty { fav.gid }
            val tracks = getPlaylistSongs(listid).getOrElse { return@withContext Result.failure<Int>(it) }
            favoriteHashes.value = tracks.map { it.hash.lowercase() }.toSet()
            Log.d(TAG, "云端收藏同步完成 count=${tracks.size}")
            Result.success(tracks.size)
        } catch (e: Exception) {
            Log.e(TAG, "syncKugouFavorites exception", e)
            Result.failure(e)
        }
    }

    /** 本地乐观更新/回滚收藏集合（服务端调用由调用方编排）。 */
    fun setFavoriteLocal(hash: String, favorite: Boolean) {
        val key = hash.lowercase()
        val now = favoriteHashes.value
        favoriteHashes.value = if (favorite) now + key else now - key
    }

    /**
     * 云端添加收藏（纯服务端调用，不改状态）。
     * 严格复用 md3Music 协议：data = "歌名|hash|albumId|mixsongid" → /playlist/tracks/add。
     */
    private suspend fun writablePlaylist(
        requestedListid: String, auth: yos.music.player.native.AuthSnapshot
    ): String {
        requirePlaylistAuth(auth)
        require(requestedListid.isNotBlank()) { "缺少账号 listid" }
        // Unbound local entries belong to PendingPlaylistStore; never send local ids or source gids upstream.
        require(!requestedListid.startsWith("local_")) { "歌单仍在创建，请通过挂起歌单入口操作" }
        val entry = getAllUserPlaylistEntries(auth).getOrThrow().firstOrNull { it.listid == requestedListid }
            ?: throw IllegalArgumentException("当前账号中不存在该歌单")
        require(entry.canEditTracks) { "该歌单不可编辑歌曲" }
        requirePlaylistAuth(auth)
        return entry.listid
    }

    suspend fun cloudAddFavorite(hash: String, title: String, artist: String = ""): Result<Unit> =
        writePlaylistTracks(null, title, hash, null, favorite = true, artist = artist)

    /** All track writes share the ownership/editability check, including the system favorite entry. */
    suspend fun cloudRemoveFavorite(hash: String): Result<Unit> =
        writePlaylistTracks(null, "", hash, songIdentityFor(hash)?.fileId ?: 0, favorite = true)

    suspend fun addTracksToPlaylist(
        listid: String,
        title: String,
        hash: String,
        artist: String = "",
    ): Result<Unit> = writePlaylistTracks(listid, title, hash, null, artist = artist)

    suspend fun removeTrackFromPlaylist(listid: String, fileId: Long, hash: String): Result<Unit> =
        writePlaylistTracks(listid, "", hash, fileId)

    private data class ResolvedPlaylistTrackIdentity(
        val hash: String,
        val albumId: Long,
        val mixsongId: Long,
    )

    private suspend fun resolveTrackIdentityForPlaylistAdd(
        api: KugouApiService,
        hash: String,
        title: String,
        artist: String,
    ): ResolvedPlaylistTrackIdentity {
        val existing = songIdentityFor(hash)
        var resolvedHash = hash
        var resolvedAlbumId = existing?.albumId ?: 0L
        var resolvedMixsongId = existing?.mixsongId ?: 0L

        if (resolvedAlbumId > 0L && resolvedMixsongId > 0L) {
            return ResolvedPlaylistTrackIdentity(resolvedHash, resolvedAlbumId, resolvedMixsongId)
        }

        // /playlist/tracks/add 在 albumId/mixsongId 缺失时，酷狗服务端会仅按 hash 反查默认曲目；
        // 当同一音频 hash 被冷门 UGC/二创复用时，服务端会把整条记录绑定到错误曲目（歌名/歌手/封面全部错乱）。
        // 先用 /audio?hash= 补齐并校验歌名；若歌名不匹配或仍缺 mixsongId，再按「歌名 + 歌手」搜索官方条目校准。
        var detailTitleMismatch = false
        val detailJson = runCatching { api.getSongDetailByHash(hash).getOrNull() }.getOrNull()
        val detailItem = detailJson?.let { root ->
            when (val data = root.opt("data")) {
                is JSONArray -> data.optJSONObject(0)
                is JSONObject -> data
                else -> root
            }
        }
        if (detailItem != null) {
            val detailTitle = extractAudioDetailTitle(detailItem)
            val detailAlbumId = extractAudioDetailLong(detailItem, listOf("album_id", "AlbumID"))
            val detailMixsongId = extractAudioDetailLong(
                detailItem,
                listOf("album_audio_id", "AlbumAudioID", "MixSongID", "mixsongid", "add_mixsongid")
            )
            if (titlesLikelySameTrack(title, detailTitle)) {
                if (detailAlbumId > 0L && resolvedAlbumId <= 0L) resolvedAlbumId = detailAlbumId
                if (detailMixsongId > 0L && resolvedMixsongId <= 0L) resolvedMixsongId = detailMixsongId
            } else {
                detailTitleMismatch = true
                Log.w(
                    TAG,
                    "playlist add hash=$hash title mismatch: expected='$title', audioDetail='$detailTitle'"
                )
            }
        }

        if ((resolvedMixsongId <= 0L || detailTitleMismatch) && title.isNotBlank()) {
            val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ").trim()
            val searchCandidates = runCatching {
                api.searchSongs(query, page = 1, pageSize = 10).getOrNull()?.let { json ->
                    val data = json.optJSONObject("data") ?: json
                    val list = data.optJSONArray("lists")
                        ?: data.optJSONArray("songs")
                        ?: data.optJSONArray("info")
                    if (list == null) {
                        emptyList()
                    } else {
                        (0 until list.length()).mapNotNull { i ->
                            runCatching { parseSearchSong(list.getJSONObject(i)) }.getOrNull()
                        }
                    }
                }.orEmpty()
            }.getOrDefault(emptyList())

            val sameHashMatch = searchCandidates.firstOrNull { cand ->
                cand.hash.equals(hash, ignoreCase = true) &&
                    titlesLikelySameTrack(title, cand.name) &&
                    (cand.mid.toLongOrNull() ?: 0L) > 0L
            }
            val officialMatch = sameHashMatch ?: searchCandidates.firstOrNull { cand ->
                titlesLikelySameTrack(title, cand.name) &&
                    artistsLikelySameTrack(artist, cand.author) &&
                    (cand.mid.toLongOrNull() ?: 0L) > 0L
            }
            if (officialMatch != null) {
                val candMix = officialMatch.mid.toLongOrNull() ?: 0L
                val candAlbum = officialMatch.albumId
                if (sameHashMatch != null) {
                    if (candAlbum > 0L) resolvedAlbumId = candAlbum
                    if (candMix > 0L) resolvedMixsongId = candMix
                } else if (detailTitleMismatch || resolvedMixsongId <= 0L) {
                    // 原 hash 在酷狗侧已被错误曲目占用，优先写入同曲目的官方 hash + albumId + mixsongId
                    resolvedHash = officialMatch.hash
                    if (candAlbum > 0L) resolvedAlbumId = candAlbum
                    if (candMix > 0L) resolvedMixsongId = candMix
                }
            }
        }

        if (resolvedAlbumId > 0L || resolvedMixsongId > 0L) {
            registerSongIdentity(resolvedHash, resolvedAlbumId, resolvedMixsongId, 0L)
        }
        return ResolvedPlaylistTrackIdentity(resolvedHash, resolvedAlbumId, resolvedMixsongId)
    }

    private fun extractAudioDetailViews(item: JSONObject): List<JSONObject> = buildList {
        add(item)
        listOf("base", "audio_info", "audio", "song_info", "album_info").forEach { key ->
            item.optJSONObject(key)?.let { add(it) }
        }
    }

    private fun extractAudioDetailTitle(item: JSONObject): String {
        val views = extractAudioDetailViews(item)
        val keys = listOf("songname", "SongName", "audio_name", "ori_audio_name", "name", "filename")
        for (key in keys) {
            for (view in views) {
                val raw = view.optString(key, "").trim()
                if (raw.isNotEmpty()) {
                    val sepIdx = raw.indexOf(" - ")
                    return if (sepIdx > 0 && raw.substring(sepIdx + 3).isNotBlank()) {
                        raw.substring(sepIdx + 3).trim()
                    } else {
                        raw
                    }
                }
            }
        }
        return ""
    }

    private fun extractAudioDetailLong(item: JSONObject, keys: List<String>): Long {
        val views = extractAudioDetailViews(item)
        for (key in keys) {
            for (view in views) {
                val v = view.opt(key) ?: continue
                val n = when (v) {
                    is Number -> v.toLong()
                    is String -> v.trim().toLongOrNull() ?: 0L
                    else -> 0L
                }
                if (n > 0L) return n
            }
        }
        return 0L
    }

    private suspend fun writePlaylistTracks(
        listid: String?,
        title: String,
        hash: String,
        removeFileId: Long?,
        favorite: Boolean = false,
        artist: String = "",
    ): Result<Unit> {
        val auth = KugouApiService.authSnapshot()
        return try {
            requirePlaylistAuth(auth)
            val requested = if (favorite) getAllUserPlaylistEntries(auth).getOrThrow()
                .firstOrNull { it.isDef == 2 && !it.isCollectedPlaylist }?.listid
                ?: throw IllegalStateException("未找到系统「我喜欢」歌单") else listid.orEmpty()
            val target = writablePlaylist(requested, auth)
            val api = KugouApiService.getInstance()
            val result = if (removeFileId != null) {
                api.deletePlaylistTracks(target, if (removeFileId > 0) removeFileId.toString() else hash, auth)
            } else {
                val resolved = resolveTrackIdentityForPlaylistAdd(api, hash, title, artist)
                val safeTitle = sanitizePlaylistTrackTitle(title)
                api.addPlaylistTracks(
                    target,
                    "$safeTitle|${resolved.hash}|${resolved.albumId}|${resolved.mixsongId}",
                    auth
                ).also { addRes ->
                    if (favorite && addRes.isSuccess && !resolved.hash.equals(hash, ignoreCase = true)) {
                        setFavoriteLocal(resolved.hash, true)
                    }
                }
            }
            requirePlaylistAuth(auth)
            requirePlaylistBusiness(result.getOrThrow())
            Result.success(Unit)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * 「不感兴趣」：写入/移除酷狗内容黑名单（relationuser /v1/edit_list_items，歌曲桶 source=3）。
     * 仅上报服务端，客户端不做本地过滤——推荐场景的排除由服务端完成（同 md3Music）。
     */
    suspend fun setNotInterested(hash: String, name: String, marked: Boolean): Result<Unit> {
        val mixSongId = songIdentityFor(hash)?.mixsongId ?: 0L
        return KugouBlacklistApi.setNotInterested(hash, name, mixSongId, marked)
    }

    /** 搜索结果 → 队列用 [YosMediaItem]（uri 为占位符，真实 URL 由播放器惰性解析）。 */
    fun toQueueMediaItem(song: KugouSearchSong): YosMediaItem = buildQueueItem(
        hash = song.hash,
        title = song.name,
        artist = song.author,
        album = null,
        durationMs = song.duration,
        artworkUrl = song.artworkUrl
    )

    /** 歌单歌曲 → 队列用 [YosMediaItem]（uri 为占位符，真实 URL 由播放器惰性解析）。 */
    fun toQueueMediaItem(track: KugouPlaylistTrack): YosMediaItem = buildQueueItem(
        hash = track.hash,
        title = track.name,
        artist = track.artist,
        album = track.album,
        durationMs = track.durationMs,
        artworkUrl = track.coverUrl
    )

    /**
     * 在线歌曲 → 队列用 [YosMediaItem] 的统一构建。
     * mediaId 保持 kugou-online-<hash>（歌词钩子依赖该前缀），thumb 保留真实封面 URL，
     * uri 为占位符——ExoPlayer 播到该曲时才经数据源解析真实 CDN URL。
     */
    private fun buildQueueItem(
        hash: String,
        title: String,
        artist: String,
        album: String?,
        durationMs: Long,
        artworkUrl: String?
    ): YosMediaItem = YosMediaItem(
        uri = placeholderUri(hash),
        mediaId = onlineMediaId(hash),
        mimeType = "audio/mpeg",
        title = title,
        writer = null,
        compilation = null,
        composer = null,
        artists = artist,
        album = album,
        albumArtists = null,
        thumb = artworkUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = artist,
        addDate = null,
        duration = durationMs,
        modifiedDate = null,
        cdTrackNumber = null
    )

    // ---------- 惰性 URL 解析（运行周期内内存缓存） ----------

    private data class CachedUrl(
        /** 缓存键对应的**请求**档位拿到的 URL。 */
        val url: String,
        /** 服务端回写的实际档位（null = 未知）。键是"想要什么"，这里是"实际拿到什么"，
         *  两者可以不同：降级链在低档精确命中时，会把 FLAC 流记在 high 的键下。 */
        val stamped: String?,
        val resolvedAt: Long
    )

    private val urlCache = ConcurrentHashMap<String, CachedUrl>()

    /** 缓存写入唯一入口：禁止任何调用点自行构造 [CachedUrl]，防止又漏掉 stamped。 */
    private fun putCached(hash: String, requested: String, resolved: KugouResolvedPlayUrl) {
        urlCache["${hash.lowercase()}:$requested"] =
            CachedUrl(resolved.url, resolved.quality, System.currentTimeMillis())
        scheduleUrlCachePersist()
    }

    // ---------- URL 缓存持久化（跨重启） ----------
    // 内存 urlCache 重启即失忆，导致重启后第一首仍要走一次 /song/url。这里把仍在 TTL 内
    // 的条目落 MMKV：30 分钟内重启可直接复用地址；即便地址偶有失效，音频字节缓存命中时
    // 根本不会回源（双保险）。失败/认证冷却等瞬态态不落盘。

    private const val URL_CACHE_PERSIST_KEY = "entries"
    private const val MAX_PERSIST_ENTRIES = 300

    private val urlCacheStore by lazy {
        runCatching { MMKV.mmkvWithID("kugou_url_cache") }.getOrNull()
    }

    private val urlCachePersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var urlCachePersistScheduled = false

    @Volatile
    private var urlCachePreloaded = false

    /** 合并落盘：高频繁跳歌时最多 1.5s 写一次，避免每次解析都阻塞写 MMKV。 */
    private fun scheduleUrlCachePersist() {
        if (urlCachePersistScheduled) return
        urlCachePersistScheduled = true
        urlCachePersistScope.launch {
            delay(1500)
            urlCachePersistScheduled = false
            persistUrlCacheNow()
        }
    }

    private fun persistUrlCacheNow() {
        runCatching {
            val now = System.currentTimeMillis()
            val live = urlCache.entries
                .asSequence()
                .filter { now - it.value.resolvedAt < URL_CACHE_TTL_MS }
                .sortedByDescending { it.value.resolvedAt }
                .take(MAX_PERSIST_ENTRIES)
            val arr = JSONArray()
            live.forEach { (key, v) ->
                arr.put(
                    JSONObject()
                        .put("k", key)
                        .put("u", v.url)
                        .put("s", v.stamped ?: "")
                        .put("t", v.resolvedAt)
                )
            }
            urlCacheStore?.encode(URL_CACHE_PERSIST_KEY, arr.toString())
        }
    }

    /**
     * 冷启动预热：把上次进程仍在 TTL 内的解析地址读回内存（过期条目直接丢弃），
     * 由 [yos.music.player.YosBasicApplication.onCreate] 在主线程、任何组合之前调用。
     */
    fun preloadUrlCache() {
        if (urlCachePreloaded) return
        urlCachePreloaded = true
        runCatching {
            val raw = urlCacheStore?.decodeString(URL_CACHE_PERSIST_KEY)?.takeIf { it.isNotEmpty() } ?: return
            val arr = JSONArray(raw)
            val now = System.currentTimeMillis()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val key = o.optString("k")
                val url = o.optString("u")
                val at = o.optLong("t")
                if (key.isEmpty() || url.isEmpty()) continue
                if (now - at >= URL_CACHE_TTL_MS) continue
                urlCache[key] = CachedUrl(url, o.optString("s").takeIf { it.isNotEmpty() }, at)
            }
        }
    }

    /**
     * 测试专用：直接向 URL 缓存植入一条带真实档位的条目（等价于一次已完成的解析）。
     * 只给单测用，让"命中缓存上报的是真实档而非键档位"这条断言（A1）能在 JVM 里验证。
     */
    internal fun seedCachedUrlForTest(hash: String, requested: String, url: String, stamped: String?) {
        urlCache["${hash.lowercase()}:$requested"] =
            CachedUrl(url, KugouQuality.parse(stamped), System.currentTimeMillis())
    }

    internal fun seedAuthCooldownForTest() {
        val version = KugouApiService.authVersion()
        authCooldown.confirm(PlaybackRequestPurpose.PLAYBACK, version, version, AUTH_INVALID_COOLDOWN_MS)
    }

    /** 测试专用：读一条缓存项携带的实际档位（null 且无该键 = 条目不存在）。 */
    internal fun stampedOfCachedUrl(hash: String, requested: String): String? =
        urlCache["${hash.lowercase()}:$requested"]?.stamped

    /** 测试专用：覆盖登录态检查，避免纯 JVM 单测因未初始化 Android/MMKV 报未登录。 */
    @Volatile
    internal var isLoggedInOverrideForTest: (() -> Boolean)? = null

    /** 测试专用：清空音质相关内存态，保证用例之间不互相污染。 */
    internal fun resetQualityStateForTest() {
        urlCache.clear()
        failedCache.clear()
        factByHash.clear()
        pendingByHash.clear()
        authCooldown.clear()
        isLoggedInOverrideForTest = null
        // 能力表由解析结果回写，不一起清会让用例之间互相污染
        SongQualityCapabilityStore.clearForTest()
    }

    /** 解析失败负缓存：酷狗拒播（如 status=3 版权/付费拦截）的 hash 短期内必然继续失败，
     * 窗口内快速失败，避免重试/点击反复请求 Rust 与酷狗。 */
    private data class FailedResolve(val failedAt: Long, val reason: String, val authVersion: Long)

    private val failedCache = ConcurrentHashMap<String, FailedResolve>()

    /** URL 缓存有效期：酷狗 CDN URL 实测可存活数小时，30 分钟 TTL 留足安全余量。 */
    private const val URL_CACHE_TTL_MS = 30 * 60 * 1000L

    /** 负缓存有效期：30 秒。历史上是 2 分钟，且用户显式切音质不清它——
     *  于是"刚切过一次失败的 Hi-Res 再点一次"会直接命中负缓存抛错，把用户操作变成跳歌。
     *  缩短窗口 + [prepareForExplicitSwitch] 在显式意图时作废，两头一起堵。 */
    private const val FAIL_CACHE_TTL_MS = 30 * 1000L

    private const val AUTH_INVALID_COOLDOWN_MS = 30 * 1000L
    private val authCooldown = PlaybackAuthCooldown(System::currentTimeMillis)

    fun isAuthInvalidWindow(): Boolean = authCooldown.isActive(KugouApiService.authVersion())

    /**
     * 解析整链的全局截止。没有它，弱网下"逐档试探 × 单档 3 次重试 × readTimeout 15s"
     * 的乘积就是分钟级阻塞（真机实测 92s）。10s 给弱网正常解析（实测 5~8s）留了余量，
     * 超时后走 lastGood 兜底而非直接判死；观察一段时间后再决定是否收紧。
     */
    private const val RESOLVE_TOTAL_TIMEOUT_MS = 10_000L

    /**
     * 阻塞式解析播放 URL，供 Media3 数据源在加载线程调用（底层本就是阻塞 OkHttp）。
     * [quality]/[intentSource] 为本次解析的**意图**及其来源，由
     * [QualityIntentResolver.resolve] 产出（与 UI 同一源头）。
     * 运行周期内内存缓存命中直接复用，避免重播/回跳同一首时重复请求 /song/url；
     * 解析失败抛 [KugouPlayBlockedException]/[IOException]，由播放器的失败跳过逻辑接管；
     * **只有确凿拒播**（[KugouPlayBlockedException]）的 hash 进入负缓存，超时/网络等瞬时
     * 失败不写（缓存它会把可播的歌关 30 秒禁闭，见下方失败分支注释）。
     * 结果写进 [factOf]：意图与**实际**档位分开存，实际档位取服务端回写值，
     * 可能低于请求档（上游对不可用高档常静默发放低档链接）。
     *
     * 「已缓存更高音源优先」：本会话内该曲某条仍在 TTL 内的缓存 URL 实际档位高于
     * 本次意图时，直接用它（不重请也不谎报）。注意：用户**显式**切低档时这些高缓存
     * 会先被 [prepareForExplicitSwitch] 丢掉——显式意图优先于被动复用（否则省流量的
     * 设置会在 30 分钟内被静默推翻）。
     */
    internal data class ResolvedPlayUrlResult(val url: String, val fromCache: Boolean)

    /**
     * 淘汰指向失效 CDN 地址的缓存项（如跨重启预热的签名链接已过期或切网被 CDN 拒流）。
     * 仅按 `(hash, url)` 精确移除，不动音质事实与负缓存；返回是否确实移除了至少一条缓存。
     */
    internal fun evictCachedUrl(hash: String, url: String): Boolean {
        val lower = hash.lowercase()
        var removed = false
        for (q in KugouQuality.ALL) {
            val key = "$lower:$q"
            val existing = urlCache[key]
            if (existing != null && existing.url == url) {
                if (urlCache.remove(key, existing)) {
                    removed = true
                }
            }
        }
        if (removed) {
            scheduleUrlCachePersist()
        }
        return removed
    }

    fun resolvePlayUrlBlocking(
        hash: String,
        quality: String,
        intentSource: IntentSource = IntentSource.WIFI_PREF,
        purpose: PlaybackRequestPurpose = PlaybackRequestPurpose.PLAYBACK
    ): String = resolvePlayUrlDetailedBlocking(hash, quality, intentSource, purpose).url

    internal fun resolvePlayUrlDetailedBlocking(
        hash: String,
        quality: String,
        intentSource: IntentSource = IntentSource.WIFI_PREF,
        purpose: PlaybackRequestPurpose = PlaybackRequestPurpose.PLAYBACK
    ): ResolvedPlayUrlResult {
        val lower = hash.lowercase()
        val loggedIn = isLoggedInOverrideForTest?.invoke() ?: KugouApiService.isLoggedIn()
        if (!loggedIn) {
            QualityTrace.log("RESOLVE", "path" to "not_logged_in", "hash" to lower, "intent" to quality)
            throw KugouNotLoggedInException("未登录酷狗账号")
        }
        val key = "$lower:$quality"
        urlCache[key]?.takeIf { isFreshUrl(it) }
            ?.let {
                // 命中缓存上报的是缓存项自带的实际档位（可能为未知），绝不拿键当事实
                rememberResolvedQuality(hash, quality, intentSource, it.stamped)
                QualityTrace.log(
                    "RESOLVE", "path" to "cache_hit", "hash" to lower,
                    "intent" to quality, "stamped" to it.stamped
                )
                return ResolvedPlayUrlResult(it.url, fromCache = true)
            }
        if (isAuthInvalidWindow()) {
            val cached = findHighestCachedUrl(hash)
            if (cached != null) {
                rememberResolvedQuality(hash, quality, intentSource, cached.stamped)
                return ResolvedPlayUrlResult(cached.url, fromCache = true)
            }
            QualityTrace.log("RESOLVE", "path" to "auth_cooldown", "hash" to lower, "intent" to quality)
            throw KugouAuthInvalidException("当前凭据已被拒绝，等待重试")
        }
        failedCache[key]?.takeIf {
            it.authVersion == KugouApiService.authVersion() &&
                System.currentTimeMillis() - it.failedAt < FAIL_CACHE_TTL_MS
        }
            ?.let { failed ->
                // 负缓存命中，但本会话仍有可用的已解析音源时不抛——切音质永不把正在播的歌变成跳歌
                val lastGood = findHighestCachedUrl(hash)
                if (lastGood != null) {
                    rememberResolvedQuality(hash, quality, intentSource, lastGood.stamped)
                    QualityTrace.log(
                        "RESOLVE", "path" to "failcache_salvage", "hash" to lower,
                        "intent" to quality, "stamped" to lastGood.stamped
                    )
                    return ResolvedPlayUrlResult(lastGood.url, fromCache = true)
                }
                throw KugouPlayBlockedException(failed.reason, "负缓存命中 hash=$hash: ${failed.reason}")
            }
        // 「已缓存更高音源优先」：以缓存项的**实际**档位判定，而不是拿键猜
        findHighestCachedUrl(hash)?.takeIf {
            it.stamped != null && KugouQuality.rank(it.stamped) > KugouQuality.rank(quality)
        }?.let { cached ->
            rememberResolvedQuality(hash, quality, intentSource, cached.stamped)
            QualityTrace.log(
                "RESOLVE", "path" to "sticky_higher", "hash" to lower,
                "intent" to quality, "stamped" to cached.stamped
            )
            return ResolvedPlayUrlResult(cached.url, fromCache = true)
        }
        val resolveStartedAt = System.currentTimeMillis()
        // 整链全局截止：降档链(≤5档) × 每档重试 × 单次 OkHttp readTimeout(15s) 的乘积
        // 在弱网下可达分钟级（真机实测 92s），整段时间 Loader 线程阻塞、播放器停在 BUFFERING。
        // 超时不算"曲目被拒"也不算"取消"：在 runBlocking 内捕获落回 Result.failure，
        // 由下方 lastGood 兜底接管（本会话解析成功过则续播，从未成功则走跳歌，与解析失败同义）。
        val recoveryBudget = PlaybackRecoveryBudget()
        val result = runBlocking {
            try {
                kotlinx.coroutines.withTimeout(RESOLVE_TOTAL_TIMEOUT_MS) {
                    resolvePlayUrlWithFallback(hash, quality, recoveryBudget)
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                QualityTrace.log(
                    "RESOLVE", "path" to "timeout", "hash" to lower,
                    "cost" to (System.currentTimeMillis() - resolveStartedAt)
                )
                Result.failure(e)
            }
        }
        if (recoveryBudget.currentAuthVersion != KugouApiService.authVersion()) {
            throw kotlinx.coroutines.CancellationException("认证状态已变化，丢弃旧解析结果")
        }
        if (result.isFailure) {
            // 切歌取消（ExoPlayer 中断 Loader 线程）不是解析失败的证据：原样抛回，
            // 不写负缓存——写进去会让 30s 内快速切回同一首在负缓存里直接跳歌。
            // 超时（TimeoutCancellationException）不算取消，仍走下面 lastGood 兜底。
            val firstCause = result.exceptionOrNull()
            if (firstCause is InterruptedException ||
                (firstCause is kotlinx.coroutines.CancellationException &&
                        firstCause !is kotlinx.coroutines.TimeoutCancellationException)
            ) throw firstCause
            // 兜底：整链失败但本会话曾解析成功过（任一档位 URL 仍在缓存期）时，
            // 直接复用最后可用的 URL——切音质永不把"正在播的歌"变成跳歌；
            // 只有从未成功解析过的歌才抛错走 onPlayerError 跳歌路径。
            val lastGood = findHighestCachedUrl(hash)
            if (lastGood != null) {
                rememberResolvedQuality(hash, quality, intentSource, lastGood.stamped)
                QualityTrace.log(
                    "RESOLVE", "path" to "fallback_lastgood", "hash" to lower,
                    "intent" to quality, "stamped" to lastGood.stamped
                )
                return ResolvedPlayUrlResult(lastGood.url, fromCache = true)
            }
            val cause = result.exceptionOrNull()
            if (KugouUpstreamError.hasAuthInvalidCause(cause)) {
                if (authCooldown.confirm(
                        purpose, recoveryBudget.currentAuthVersion,
                        KugouApiService.authVersion(), AUTH_INVALID_COOLDOWN_MS
                    )
                ) {
                    YosDiagnostics.log(
                        "AUTH_INVALID", "hash" to lower,
                        "cooldown" to AUTH_INVALID_COOLDOWN_MS, "purpose" to purpose.name
                    )
                }
                throw (cause as? IOException ?: KugouAuthInvalidException("播放凭据已被拒绝"))
            }
            val blocked = cause as? KugouPlayBlockedException
            // 只有"确凿拒播"才进负缓存：这类 hash 短期内必然继续失败（版权/付费拦截），
            // 缓存它才能在跳歌段里快速穿过。**超时/网络/其它瞬时失败绝不缓存**——
            // 缓存它等于把一首本来能播的歌关 30 秒禁闭：真机一次 10s 解析超时后，点同一首
            // 连续"秒失败"并弹"已跳到下一首"（原因里还漏着 Timed out waiting for 10000 ms），
            // 30 秒 TTL 到期才自愈。与上面的取消分支、下面的鉴权分支同一原则：瞬时失败不写证据。
            if (blocked != null) {
                failedCache[key] = FailedResolve(System.currentTimeMillis(), blocked.userReason, recoveryBudget.currentAuthVersion)
                // 确凿拒播（版权/付费拦截）写进可播性表：列表里的行下次可见即置灰。
                // 其余失败（网络/超时/鉴权）不算证据，不写，避免误灰可播歌曲。
                SongPlayabilityStore.markBlocked(hash, blocked.userReason, recoveryBudget.currentAuthVersion)
            }
            QualityTrace.log(
                "RESOLVE", "path" to "failed", "hash" to lower,
                "reason" to (blocked?.userReason ?: cause?.message)
            )
            throw blocked ?: IOException("在线歌曲 URL 解析失败 hash=$hash: ${cause?.message}", cause)
        }
        val resolved = result.getOrThrow()
        failedCache.remove(key)
        putCached(hash, quality, resolved)
        // 成功解析 = 可播：清除历史置灰（会员开通/音源上架后自愈）
        SongPlayabilityStore.markPlayable(hash, recoveryBudget.currentAuthVersion)
        // 实际拿到的是更低档：这条 URL 对该真实档位同样有效，按实际档再存一份，
        // 下次请求该档时零网络且读数正确（以前只存 high 键，于是 high 键里装着 FLAC 流）。
        resolved.quality?.takeIf { it != quality }?.let { putCached(hash, it, resolved) }
        rememberResolvedQuality(hash, quality, intentSource, resolved.quality)
        // cost = 降级链总耗时（含 Rust server 按需启动）：冷启动首曲解析耗时的主要构成，
        // 也是"要不要预热 server / 提前解析"决策的唯一数据来源
        QualityTrace.log(
            "RESOLVE", "path" to "network", "hash" to lower,
            "intent" to quality, "stamped" to resolved.quality,
            "cost" to (System.currentTimeMillis() - resolveStartedAt)
        )
        return ResolvedPlayUrlResult(resolved.url, fromCache = false)
    }

    /** 缓存项是否仍在 TTL 内。 */
    private fun isFreshUrl(cached: CachedUrl): Boolean =
        System.currentTimeMillis() - cached.resolvedAt < URL_CACHE_TTL_MS

    /**
     * 找该 hash 仍在 TTL 内的缓存 URL，按**实际档位**（缓存值里的 stamped）取最高。
     *
     * 历史实现取的是"键档位最高"的那个，于是"high 键装 FLAC 流"的污染项会被当成
     * 高音源复用并上报 Hi-Res。stamped 为 null 的项仍可作为音源兜底，但不会声称任何档位。
     */
    private fun findHighestCachedUrl(hash: String): CachedQualityUrl? {
        val lower = hash.lowercase()
        val now = System.currentTimeMillis()
        var best: CachedQualityUrl? = null
        for (q in KugouQuality.ALL) {
            urlCache["$lower:$q"]
                ?.takeIf { now - it.resolvedAt < URL_CACHE_TTL_MS }
                ?.let { cached ->
                    val bestRank = best?.stamped?.let { KugouQuality.rank(it) } ?: -1
                    val nowRank = cached.stamped?.let { KugouQuality.rank(it) } ?: -1
                    if (best == null || nowRank > bestRank) {
                        best = CachedQualityUrl(cached.url, cached.stamped)
                    }
                }
        }
        return best
    }

    /** [stamped] 为 null 表示"这条 URL 的实际档位不知道"——可当音源兜底，不可当读数。 */
    private data class CachedQualityUrl(val url: String, val stamped: String?)

    // ---------- 音质事实（UI 显示的唯一依据） ----------

    /** 每曲最近一次解析得到的事实（意图 + 声明 + 观测 + 结论）。 */
    private val factByHash = ConcurrentHashMap<String, QualityFact>()

    /** 事实写入版本号：map 非快照状态，UI 用它订阅"解析完成"以触发重组。 */
    @Stable
    val actualQualityVersion = mutableIntStateOf(0)

    /** 正在切换中的目标档（hash → tier）。存在期间旧事实**保留**，UI 据此压暗而非清空。 */
    private val pendingByHash = ConcurrentHashMap<String, String>()

    /**
     * 每曲最近一次解析得到的事实（意图 + 声明 + 观测 + 结论）。UI 显示音质的唯一依据。
     *
     * 历史上这里只存"实际档位"一个字符串，于是"本会话内曾经到的最高档"被另存为
     * bestCachedQualityByHash 一张只升不降、不带 TTL 的表：两套记忆靠人手工同步，
     * 而"粘性表遇不上 urlCache 的 30 分钟"最终导致用户显式降档被静默推翻。
     * 现在只有事实 + urlCache 两处，粘性由 [findHighestCachedUrl] 实时推导。
     */
    fun factOf(hash: String?): QualityFact? = hash?.lowercase()?.let { factByHash[it] }

    /**
     * 记录一次**本地缓存播放**的事实：没有走 `/song/url`，实际播放的是磁盘上那份字节。
     *
     * 与 [rememberResolvedQuality] 的区别是刻意只写事实：这里不产生负缓存、不写可播性表、
     * 不写能力表——它没有任何上游证据（既没证明某档可用，也没证明某档不可用），
     * 拿它去落盘会污染"置灰"与"探测待办"两套长期结论。
     *
     * [playedTier] 是缓存 key 里的档位（缓存字节就是按档位分 key 存的，这是确切事实），
     * 因此 `stampedTier = playedTier` 不违反断言 A1（不拿意图冒充实际）。
     */
    fun recordCachedPlayback(
        hash: String,
        intentTier: String,
        intentSource: IntentSource,
        playedTier: String
    ) {
        val lower = hash.lowercase()
        val previous = factByHash[lower]
        factByHash[lower] = QualityFact.of(
            intentTier = intentTier,
            intentSource = intentSource,
            stampedTier = KugouQuality.parse(playedTier),
            stampedRaw = playedTier,
            observedTier = previous?.observedTier
        )
        if (pendingByHash[lower] == intentTier) pendingByHash.remove(lower)
        actualQualityVersion.intValue++
    }

    /** 当前实际档位（未知返回 null）。兼容旧调用点，语义已收紧为"只报有证据的档位"。 */
    fun actualQualityOf(hash: String): String? = factOf(hash)?.playingTier

    fun pendingTierOf(hash: String?): String? = hash?.lowercase()?.let { pendingByHash[it] }

    fun clearPending(hash: String?) {
        if (hash != null && pendingByHash.remove(hash.lowercase()) != null) actualQualityVersion.intValue++
    }

    /**
     * 用户显式切档前的准备：作废本曲负缓存、丢掉"实际档位高于目标"的缓存项，
     * 并把旧事实标成"切换中"。
     *
     * 与被它取代的 invalidateResolvedCache 的关键差别：**不删事实、不整表清缓存**。
     * 事实被删会让徽标在解析空窗整块消失（闪一下并挤动进度时间）；缓存被全清则把
     * 唯一的兜底弹药也扔了，网络抖动时直接变成跳歌。
     *
     * 但**高于目标档的缓存必须丢**：否则 30 分钟 TTL 内，用户把流量档从无损调到
     * 标准，「已缓存更高音源优先」会一直拿无损——省流量的显式意图被静默推翻（而且烧钱）。
     * 按**实际档位**而非缓存键判删："high 键装 FLAC 流"这种项在目标为无损时应当留下。
     */
    fun prepareForExplicitSwitch(hash: String, targetTier: String) {
        val lower = hash.lowercase()
        val targetRank = KugouQuality.rank(targetTier)
        KugouQuality.ALL.forEach { q ->
            failedCache.remove("$lower:$q")
            val cached = urlCache["$lower:$q"]
            val stampedRank = cached?.stamped?.let { KugouQuality.rank(it) }
            if (cached != null && stampedRank != null && stampedRank > targetRank) {
                urlCache.remove("$lower:$q")
            }
        }
        pendingByHash[lower] = targetTier
        actualQualityVersion.intValue++
        QualityTrace.log("SWITCH_PREPARE", "hash" to lower, "target" to targetTier)
    }

    /** 探测（不动播放现场）：成功返回事实，失败返回 null 并标记 FAILED。 */
    fun probeForSwitch(
        hash: String,
        decision: QualityIntentResolver.Decision
    ): QualityFact? {
        try {
            resolvePlayUrlBlocking(hash, decision.tier, decision.source, PlaybackRequestPurpose.QUALITY_PROBE)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 取消不是"切换失败"：不能拿它把用户刚选的那一档回滚掉
            throw e
        } catch (e: Exception) {
            QualityTrace.log(
                "PROBE_FAIL", "hash" to hash, "target" to decision.tier, "error" to e.message
            )
            markSwitchFailed(hash, decision)
            return null
        }
        return factOf(hash) ?: run {
            markSwitchFailed(hash, decision)
            null
        }
    }

    /** 切换失败：结论记 FAILED，但**保留原实际档位**（现场未动，UI 要能说"仍按 X 播放"）。 */
    fun markSwitchFailed(hash: String, decision: QualityIntentResolver.Decision) {
        val lower = hash.lowercase()
        pendingByHash.remove(lower)
        val previous = factByHash[lower]
        factByHash[lower] = previous?.copy(
            verdict = QualityVerdict.FAILED,
            resolvedAt = System.currentTimeMillis()
        ) ?: QualityFact.of(decision.tier, decision.source, null, null, null)
            .copy(verdict = QualityVerdict.UNKNOWN)
        actualQualityVersion.intValue++
        QualityTrace.log("SWITCH_FAILED", "hash" to lower, "target" to decision.tier)
    }

    /**
     * 仅在尚无任何事实时写入 [QualityVerdict.UNKNOWN]：
     * 用于冷启动未播歌时后台预取失败（离线无缓存/未登录等）收敛为"未知"，
     * 避免胶囊永久卡在 "..."；绝不覆盖已有的真实事实。
     */
    fun markFactUnknownIfAbsent(
        hash: String,
        intentTier: String,
        intentSource: IntentSource
    ) {
        val lower = hash.lowercase()
        val unknown = QualityFact.of(intentTier, intentSource, null, null, null)
        if (factByHash.putIfAbsent(lower, unknown) == null) {
            actualQualityVersion.intValue++
            QualityTrace.log("FACT_UNKNOWN", "hash" to lower, "intent" to intentTier)
        }
    }

    /**
     * 记录解码器观测档位（交叉校验）。
     *
     * 在线流的 bitrate 实测常为 -1（FLAC 头不声明码率），拿它推翻服务端回写会造成大量
     * 假"未知"，所以在线只记指标、不改结论；观测真正用作读数来源的是本地文件。
     */
    fun recordObservedTier(hash: String?, observedTier: String?) {
        if (hash == null || observedTier == null) return
        val fact = factOf(hash) ?: return
        if (fact.stampedTier != null && fact.stampedTier != observedTier) {
            QualityTrace.declaredVsObservedMismatch++
            QualityTrace.log(
                "MISMATCH", "hash" to hash.lowercase(),
                "declared" to fact.stampedTier, "observed" to observedTier
            )
        }
        factByHash[hash.lowercase()] = fact.copy(observedTier = observedTier)
    }

    /**
     * 记录一次解析结果：写入事实（含结论）并通知 UI 重组。
     * [stampedTier] 必须是服务端回写值或缓存项携带值，**不得传请求档位**（断言 A1）。
     */
    private fun rememberResolvedQuality(
        hash: String,
        intentTier: String,
        intentSource: IntentSource,
        stampedTier: String?
    ) {
        val lower = hash.lowercase()
        val previous = factByHash[lower]
        val fact = QualityFact.of(
            intentTier = intentTier,
            intentSource = intentSource,
            stampedTier = KugouQuality.parse(stampedTier),
            stampedRaw = stampedTier,
            observedTier = previous?.observedTier
        )
        factByHash[lower] = fact
        if (pendingByHash[lower] == intentTier) pendingByHash.remove(lower)
        actualQualityVersion.intValue++
        // 能力表回写：只有"服务端确实发了更低档"与"确实拿到请求档"两种结论算证据。
        // 解析失败/未回写档位不记，避免把一次网络抖动写成长期置灰
        when (fact.verdict) {
            QualityVerdict.DOWNGRADED ->
                SongQualityCapabilityStore.recordDowngrade(lower, intentTier, fact.stampedTier)

            QualityVerdict.CONFIRMED ->
                SongQualityCapabilityStore.recordAvailable(lower, fact.stampedTier)

            else -> Unit
        }
    }

    /**
     * 带自动降级的播放链接解析：按 请求档→…→标准音质 逐档请求，每档核对服务端
     * 回写的实际音质——"拿到链接"≠"拿到请求音质"（上游对不可用高档常静默发放
     * 更低档位），档位一致才立即采用；全部不匹配取实际音质最高的一档。
     * 服务端未回写档位时（[KugouResolvedPlayUrl.quality] 为 null）不参与"最高档"竞争，
     * 宁可少拿一档也不编造证据。
     * 全部失败返回最后一次错误（保留 [KugouPlayBlockedException] 语义供跳歌与负缓存）。
     */
    internal suspend fun resolvePlayUrlWithFallback(
        hash: String,
        requested: String,
        recoveryBudget: PlaybackRecoveryBudget = PlaybackRecoveryBudget(),
        resolveTier: suspend (String, String, PlaybackRecoveryBudget) -> Result<KugouResolvedPlayUrl> =
            { h, q, budget -> resolvePlayUrl(h, q, budget) }
    ): Result<KugouResolvedPlayUrl> {
        var best: KugouResolvedPlayUrl? = null
        var bestAuthVersion = recoveryBudget.currentAuthVersion
        var lastFailure: Throwable? = null
        // 链上每一档的"请求 → 实发"全部收集。降级过程本身就是在逐档试探，一趟下来
        // 已经问过哪些档、哪些档给不出货全部知道了；只记最终采用那一档就会把它
        // 丢光，面板因此只能"用户点一档、才知道一档"（现象：Hi-Res 置灰后无损仍可点，
        // 点下去又静默退回 320K）。
        val probes = mutableListOf<Pair<String, String?>>()
        for (q in KugouQuality.downgradeChain(requested)) {
            resolveTier(hash, q, recoveryBudget).fold(
                onSuccess = { resolved ->
                    probes += q to resolved.quality
                    if (resolved.quality == q) {
                        SongQualityCapabilityStore.recordProbeChain(hash, probes)
                        return Result.success(resolved)
                    }
                    val candidateRank = resolved.quality?.let { KugouQuality.rank(it) }
                    val bestRank = best?.quality?.let { KugouQuality.rank(it) }
                    // 无档位证据的链接（candidateRank == null）只在"还没有任何候选"时被采用，
                    // 不挤掉已知档位的候选：宁可少拿一档，也不编造证据
                    if (best == null ||
                        (candidateRank != null && (bestRank == null || candidateRank > bestRank))
                    ) {
                        best = resolved
                        bestAuthVersion = recoveryBudget.currentAuthVersion
                    }
                },
                onFailure = { e ->
                    lastFailure = e
                    // 鉴权是全账号的：降档链再问四档也只是多刷四条 502（不记能力结论：
                    // 失败不等于拿不到这一档，与下面“全程失败”分支同一语义）
                    if (isPlaybackIdentityFailure(e)) {
                        best?.takeIf { bestAuthVersion == recoveryBudget.currentAuthVersion }
                            ?.let { return Result.success(it) }
                        return Result.failure(e)
                    }
                }
            )
        }
        best?.let {
            SongQualityCapabilityStore.recordProbeChain(hash, probes)
            return Result.success(it)
        }
        // 全程失败：不产生任何能力结论（失败 != 拿不到这一档，可能只是网络）
        return Result.failure(lastFailure ?: IOException("所有音质档位均解析失败 hash=$hash"))
    }

    private fun isPlaybackIdentityFailure(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.any {
            it is KugouAuthInvalidException || it is KugouVerificationRequiredException ||
                it is KugouSignatureRejectedException || it is KugouTokenRejectedException
        }

    suspend fun resolvePlayUrlFresh(
        hash: String,
        quality: String,
        purpose: PlaybackRequestPurpose = PlaybackRequestPurpose.MANUAL_RECHECK
    ): Result<KugouResolvedPlayUrl> = withContext(Dispatchers.IO) {
        val budget = PlaybackRecoveryBudget()
        try {
            val result = kotlinx.coroutines.withTimeout(RESOLVE_TOTAL_TIMEOUT_MS) {
                resolvePlayUrlWithFallback(hash, quality, budget)
            }
            if (budget.currentAuthVersion != KugouApiService.authVersion()) {
                throw kotlinx.coroutines.CancellationException("认证状态已变化")
            }
            if (result.exceptionOrNull()?.let { KugouUpstreamError.hasAuthInvalidCause(it) } == true) {
                authCooldown.confirm(purpose, budget.currentAuthVersion,
                    KugouApiService.authVersion(), AUTH_INVALID_COOLDOWN_MS)
            }
            result
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Result.failure(e)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        }
    }

    /** 正在做阶梯探测的 hash：同一首不并发重复问（切歌与打开面板可能同时触发）。 */
    private val ladderProbing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** 正在解析中的 hash（播放 / 预取 / 行探测共用），档位阶梯据此让路。 */
    private val onlineResolving = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * `/song/url` 的全局最小间隔（含会员协议）。
     *
     * 连点切歌会在一秒内发出数条解析请求，这种突发正是上游风控的典型触发面；真机日志里
     * 20028 首次出现紧跟在"2 秒内连切 5 首"之后。串行 + 300ms 间隔把突发摊平，
     * 代价是单曲解析多几十毫秒——比被上游判成异常设备便宜得多。
     */
    private val songUrlGate = Mutex()
    private var lastSongUrlAtMs = 0L
    private const val SONG_URL_MIN_GAP_MS = 300L

    private suspend fun awaitSongUrlSlot() {
        songUrlGate.withLock {
            val wait = SONG_URL_MIN_GAP_MS - (System.currentTimeMillis() - lastSongUrlAtMs)
            if (wait in 1 until SONG_URL_MIN_GAP_MS) kotlinx.coroutines.delay(wait)
            lastSongUrlAtMs = System.currentTimeMillis()
        }
    }

    /** 本会话内"问过但服务端没回写档位"的档：不再重试，也不据此置灰。 */
    private val ladderAskedBlind = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()

    /**
     * 播放即探测：把这首歌的档位阶梯从最高档往下问一轮，结论写进能力表。
     *
     * 为什么值得主动问：能力表只记"解析实际用过的那一档"时，面板只能让用户点一档
     * 才知道一档（现象：封顶 320 的歌里无损仍可点，点下去静默退回 320）。而阶梯是单调
     * 的：一次"请求 high 实得 flac"就同时定了 high 拿不到与其余四档拿得到——成本通常
     * 是一个请求（实测 65~158ms），不是四个。
     *
     * 边界：已有结论的档不重复耗请求；解析失败直接放弃整轮（失败不代表拿不到，不能
     * 拿它置灰）；服务端没回写档位时只记住"这档问过"，本会话不再重试。
     */
    suspend fun probeAllQualities(hash: String) {
        val lower = hash.lowercase()
        if (isAuthInvalidWindow()) return
        // 凭据被拒 / 正在等用户完成安全验证时，任何额外探测都是纯噪声
        if (yos.music.player.data.objects.KugouAccountState.credentialsRejected) return
        if (yos.music.player.data.objects.KugouVipState.pendingCaptcha != null) return
        // 播放侧正在解析这一首时先等它落地（≤1.5s）：同一首同时问两次只会放大上游风控命中率，
        // 而且播放那次解析本身就会把真实档位写进能力表。
        var waited = 0
        while (onlineResolving.contains(lower) && waited < 1500) {
            kotlinx.coroutines.delay(100)
            waited += 100
        }
        if (onlineResolving.contains(lower)) return
        val recoveryBudget = PlaybackRecoveryBudget()
        if (!ladderProbing.add(lower)) return
        try {
            val askedBlind = ladderAskedBlind.getOrPut(lower) { mutableSetOf() }
            // 无论有没有事要做都记一行：没这行就无法证明"切歌挂钩真的 fire 了"——
            // 档位已全部已知时下面一个请求也不会发，日志里什么都不留。
            QualityTrace.log(
                "LADDER", "hash" to lower,
                "need" to SongQualityCapabilityStore.tiersNeedingProbe(lower).toString()
            )
            for (tier in KugouQuality.ALL.reversed()) {
                if (tier !in SongQualityCapabilityStore.tiersNeedingProbe(lower)) continue
                synchronized(askedBlind) { if (tier in askedBlind) continue }
                val before = SongQualityCapabilityStore.provenUnavailableOf(lower)
                // 失败就整轮收尾：网络不可达时继续问只会拿到更多无结论的失败
                val resolved = resolvePlayUrl(lower, tier, recoveryBudget).getOrNull() ?: return
                if (recoveryBudget.currentAuthVersion != KugouApiService.authVersion()) return
                SongQualityCapabilityStore.recordProbeChain(lower, listOf(tier to resolved.quality))
                val stillBlind = SongQualityCapabilityStore.provenUnavailableOf(lower) == before &&
                        tier in SongQualityCapabilityStore.tiersNeedingProbe(lower)
                if (stillBlind) synchronized(askedBlind) { askedBlind.add(tier) }
                QualityTrace.log(
                    "LADDER_ASK", "hash" to lower, "asked" to tier, "stamped" to resolved.quality,
                    "stillNeed" to SongQualityCapabilityStore.tiersNeedingProbe(lower).toString()
                )
            }
        } finally {
            ladderProbing.remove(lower)
        }
    }

    /**
     * 解析真实播放 URL。
     *
     * 会员账号**先走会员协议** `GET /song/url/new`（上游 v6/priv_url：会把 vip_token 作为
     * tracker_param.viptoken 上传、并把 vip 置成会员档），没拿到才回落 `GET /song/url`
     * （v5/url）兜底——与 md3Music Dart 侧同一策略（kugou_api_client.dart:964-977）。
     * 付费/VIP 歌只有会员协议这条路拿得到链接；而 v5/url 自带的 ppage_id 兜底对
     * **已收藏的无版权歌**仍然有效，所以两条都要试。非会员账号不发会员协议请求。
     *
     * 判读全部交给 [interpretSongUrlBody]：只有版权/付费硬拦才抛
     * [KugouPlayBlockedException]；验证、签名和凭据拒绝分别保留原因，
     * 恢复流程确认凭据失效后才使用 [KugouAuthInvalidException]。
     * 未知空响应交给降档链，不产生不可播结论。
     */
    suspend fun resolvePlayUrl(
        hash: String,
        quality: String,
        recoveryBudget: PlaybackRecoveryBudget = PlaybackRecoveryBudget()
    ): Result<KugouResolvedPlayUrl> =
        withContext(Dispatchers.IO) {
            val resolvingKey = hash.lowercase()
            // 同一首的解析可能同时来自播放线程、交叉淡入预取、档位探测、可见行探测。
            // 并发问同一个接口对上游是纯噪声（真机 20028 窗口里正是成串重复请求），
            // 这里只登记"正在解析"，让档位探测让路（见 probeAllQualities）。
            onlineResolving.add(resolvingKey)
            try {
                val primary = if (KugouApiService.hasVipToken()) {
                    attemptSongUrl(hash, quality, useVipPath = true, recoveryBudget)
                } else null
                val primaryOutcome = primary?.getOrNull()
                primary?.exceptionOrNull()?.takeIf(::isPlaybackIdentityFailure)?.let {
                    return@withContext Result.failure(it)
                }
                val needFallback = primaryOutcome !is SongUrlOutcome.Ok &&
                    primaryOutcome !is SongUrlOutcome.VerificationRequired &&
                    primaryOutcome !is SongUrlOutcome.SignatureRejected &&
                    primaryOutcome !is SongUrlOutcome.TokenRejected
                val secondary = if (needFallback) {
                    attemptSongUrl(hash, quality, useVipPath = false, recoveryBudget)
                } else null
                secondary?.exceptionOrNull()?.takeIf(::isPlaybackIdentityFailure)?.let {
                    return@withContext Result.failure(it)
                }
                if (recoveryBudget.currentAuthVersion != KugouApiService.authVersion()) {
                    throw kotlinx.coroutines.CancellationException("认证状态已变化")
                }
                val outcome = secondary?.getOrNull() ?: primaryOutcome
                if (outcome == null) {
                    // 两条都是传输层失败：原样返回（取消保传播、鉴权交上层开冷却窗）
                    return@withContext Result.failure(
                        secondary?.exceptionOrNull() ?: primary?.exceptionOrNull()
                        ?: IOException("在线歌曲 URL 解析失败 hash=$hash quality=$quality")
                    )
                }
                when (outcome) {
                    is SongUrlOutcome.Ok ->
                        Result.success(KugouResolvedPlayUrl(outcome.url, outcome.quality))

                    SongUrlOutcome.VerificationRequired ->
                        Result.failure(KugouVerificationRequiredException("播放请求需要验证"))
                    SongUrlOutcome.SignatureRejected ->
                        Result.failure(KugouSignatureRejectedException("播放签名被拒绝"))
                    SongUrlOutcome.TokenRejected ->
                        Result.failure(KugouTokenRejectedException("播放凭据未被接受"))

                    is SongUrlOutcome.Blocked -> {
                        Log.w(TAG, "播放 URL 解析被拒 hash=$hash quality=$quality ${outcome.detail}")
                        Result.failure(KugouPlayBlockedException(outcome.reason, outcome.detail))
                    }

                    SongUrlOutcome.TierUnavailable -> {
                        QualityTrace.log(
                            "RESOLVE", "path" to "tier_unavailable",
                            "hash" to hash.lowercase(), "quality" to quality
                        )
                        Result.failure(
                            KugouTierUnavailableException("本档无音源 hash=$hash quality=$quality")
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 取消不是解析失败：吞掉它会把"切歌取消"伪装成网络失败，
                // 在 resolvePlayUrlBlocking 里污染 30s 负缓存（快速切回同一首直接跳歌）
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "resolvePlayUrl exception", e)
                Result.failure(e)
            } finally {
                onlineResolving.remove(resolvingKey)
            }
        }

    /**
     * 走一条 song/url 协议并把响应判读成 [SongUrlOutcome]。
     * [useVipPath] 为 true 时走会员协议 /song/url/new（priv_url）。
     * 传输层失败（网络/超时/鉴权）原样包在 Result 里返回，由调用方决定要不要回落另一条路。
     */
    private suspend fun attemptSongUrl(
        hash: String,
        quality: String,
        useVipPath: Boolean,
        recoveryBudget: PlaybackRecoveryBudget
    ): Result<SongUrlOutcome> {
        awaitSongUrlSlot()
        val json = if (useVipPath) {
            KugouApiService.getInstance().getSongUrlNew(hash, quality, recoveryBudget = recoveryBudget)
        } else {
            KugouApiService.getInstance().getSongUrl(hash, quality, recoveryBudget = recoveryBudget)
        }
        val body = json.getOrNull()
            ?: return Result.failure(
                json.exceptionOrNull() ?: IOException("song/url 空响应 hash=$hash quality=$quality")
            )
        val plain = toPlainAny(body) as? Map<*, *>
            ?: return Result.failure(IOException("song/url 响应无法解析 hash=$hash quality=$quality"))
        return Result.success(interpretSongUrlBody(plain, quality))
    }

    /** 搜索结果 → [YosMediaItem]（字段对齐 MusicLibrary.kt 定义；uri 为在线流地址，thumb 为封面 URL）。 */
    fun toMediaItem(song: KugouSearchSong, playUrl: String): YosMediaItem = YosMediaItem(
        uri = Uri.parse(playUrl),
        mediaId = "kugou-online-${song.hash.lowercase()}",
        mimeType = "audio/mpeg",
        title = song.name,
        writer = null,
        compilation = null,
        composer = null,
        artists = song.author,
        album = null,
        albumArtists = null,
        thumb = song.artworkUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = song.author,
        addDate = null,
        duration = song.duration,
        modifiedDate = null,
        cdTrackNumber = null
    )

    // ---------- 第三阶段：在线歌词 ----------

    /**
     * 获取在线歌词。复用 POC 已真机验证的两步链（KugouApiService）：
     *   GET /search/lyric?hash&man=yes → candidates[]（只查一次，供主版本与翻译回退共用）
     *   GET /lyric?id&accesskey&fmt=lrc|krc&decode=true → data.decodeContent
     * LRC 为必备回退；KRC 逐字数据失败/缺失时为 null，不影响 LRC 与播放。
     */
    suspend fun getLyrics(songHash: String): Result<KugouLyrics> = withContext(Dispatchers.IO) {
        try {
            val api = KugouApiService.getInstance()
            val candidates = api.getLyricCandidates(songHash).getOrElse { e ->
                return@withContext Result.failure<KugouLyrics>(e)
            }
            val primary = candidates.firstOrNull()
                ?: return@withContext Result.failure(IllegalStateException("No lyric candidates in /search/lyric response"))
            val lrcResponse = api.getLyricByCandidate(primary.id, primary.accesskey, "lrc").fold(
                onSuccess = { parseKugouLyricResponse(it, krcResponse = false) },
                onFailure = { e -> return@withContext Result.failure<KugouLyrics>(e) }
            )
            val lrc = lrcResponse.lrc.orEmpty()
            if (lrc.isBlank()) {
                return@withContext Result.failure(IllegalStateException("歌词响应无 decodeContent"))
            }
            // KRC 挂一次不算数（瞬时抖动会把翻译一起拖下水），重试一次；
            // 仍失败则带 krcFetchFailed 回去，调用方不上盘，下次播放自然重取。
            val krcParsed = api.getLyricByCandidate(primary.id, primary.accesskey, "krc").getOrNull()
                ?.let { parseKugouLyricResponse(it, krcResponse = true) }
                ?: run {
                    api.getLyricByCandidate(primary.id, primary.accesskey, "krc").getOrNull()
                        ?.let { parseKugouLyricResponse(it, krcResponse = true) }
                }
            val krcFetchFailed = krcParsed == null
            var translation = lrcResponse.translation?.takeIf { it.isNotBlank() }
                ?: krcParsed?.translation?.takeIf { it.isNotBlank() }
            if (translation.isNullOrBlank()) {
                // 主候选 KRC 内嵌翻译合成为 LRC：时间戳取自同一 KRC 原文行，
                // 后续 formatKrcEntries 的 nearestText 按近 0ms 差精确命中。
                translation = krcParsed?.krc?.let { krc ->
                    runCatching { YosLrcFactory().extractTranslationLrcFromKrc(krc) }.getOrNull()
                }
            }
            if (translation.isNullOrBlank()) {
                // 主候选（含 KRC 内嵌）仍无翻译：酷狗中文翻译（TME 翻译版）是独立候选 id，
                // 遍历其余候选找翻译（对齐 md3Music _resolveTranslationFallback）。
                translation = resolveTranslationFallback(songHash, candidates)
            }
            Result.success(
                KugouLyrics(
                    lrc = lrc,
                    krc = krcParsed?.krc,
                    translation = translation,
                    krcFetchFailed = krcFetchFailed
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "getLyrics exception", e)
            Result.failure(e)
        }
    }

    /**
     * 主候选无中文翻译时的翻译回退（对齐 md3Music `_resolveTranslationFallback`）。
     *
     * 酷狗的中文翻译（如 TME 翻译版）是独立于官方主版本的歌词 id：官方推荐版本
     * （score 最高）可能只带罗马音，翻译另存为其他候选。从 candidates[1..] 依次拉 KRC，
     * 提取第一个带整行翻译的候选并合成带时间戳的 LRC，供与主歌词按时间戳合并。
     * 单个候选失败不影响继续扫描；全部无翻译返回 null。
     */
    private suspend fun resolveTranslationFallback(
        songHash: String,
        candidates: List<KugouApiService.LyricCandidate>
    ): String? {
        val api = KugouApiService.getInstance()
        if (candidates.size < 2) return null
        val seen = mutableSetOf<String>()
        val factory = YosLrcFactory()
        for (candidate in candidates.drop(1)) {
            if (!seen.add(candidate.id)) continue
            try {
                val krcJson = api.getLyricByCandidate(candidate.id, candidate.accesskey, "krc").getOrNull() ?: continue
                val parsed = parseKugouLyricResponse(krcJson, krcResponse = true)
                val extracted = parsed.translation?.takeIf { it.isNotBlank() }
                    ?: parsed.krc?.let { factory.extractTranslationLrcFromKrc(it) }
                if (!extracted.isNullOrBlank()) {
                    Log.d(TAG, "翻译回退命中候选 id=${candidate.id} hash=$songHash")
                    return extracted
                }
            } catch (_: Exception) {
                // 单个候选失败不影响继续扫描其他候选
            }
        }
        return null
    }

    // ---------- 第二阶段：我的在线歌单 ----------

    /**
     * 获取当前登录账号的歌单列表。对应 Rust GET /user/playlist（KugouApiService.getMyPlaylists）。
     * 实测返回 data.info[]，字段：name/count/pic/listid/global_collection_id。
     * 封面 imgurl/pic 含 {size} 占位符，替换为 400。
     *
     * 已过滤 source=2 的「收藏的专辑」条目：它们归「资料库›专辑」页
     * （见 [getCollectedAlbumEntries]），否则同一张专辑会在两个页面重复出现。
     */
    suspend fun getMyPlaylists(
        page: Int = 1,
        pageSize: Int = 30
    ): Result<List<KugouPlaylist>> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure<List<KugouPlaylist>>(
                    IllegalStateException("未登录酷狗账号")
                )
            }
            KugouApiService.getInstance().getMyPlaylists(page, pageSize).fold(
                onSuccess = { json ->
                    val playlists = parsePlaylists(json)
                        ?: return@fold Result.failure<List<KugouPlaylist>>(
                            IllegalStateException("歌单响应缺少列表字段")
                        )
                    Result.success(playlists.filterNot { it.source == 2 })
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getMyPlaylists exception", e)
            Result.failure(e)
        }
    }

    /** Complete account entries, including album entries; callers apply their own source filter. */
    suspend fun getAllUserPlaylistEntries(
        auth: yos.music.player.native.AuthSnapshot = KugouApiService.authSnapshot(),
        pageSize: Int = 100
    ): Result<List<KugouPlaylist>> = withContext(Dispatchers.IO) {
        if (!auth.isLoggedIn) return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
        loadAllUserPlaylistPages(pageSize) { page ->
            requirePlaylistAuth(auth)
            KugouApiService.getInstance().getMyPlaylists(page, pageSize, auth).mapCatching { json ->
                requirePlaylistAuth(auth)
                val plain = toPlainAny(json) as? Map<*, *> ?: throw IOException("歌单响应缺少列表字段")
                if (playlistBusinessOutcome(plain) == PlaylistBusinessOutcome.FAILURE) {
                    throw PlaylistBusinessException("获取歌单失败")
                }
                val payload = parseUserPlaylistsResponse(plain) ?: throw IOException("歌单响应缺少列表字段")
                if (payload.rawItemCount != payload.entries.size || payload.entries.any { it.listid == "null" || it.gid == "null" }) {
                    throw IOException("歌单响应包含无效条目，无法保证完整性")
                }
                UserPlaylistPage(payload.entries, payload.total)
            }
        }
    }

    internal fun requirePlaylistAuth(auth: yos.music.player.native.AuthSnapshot) {
        if (!auth.isLoggedIn || KugouApiService.authSnapshot().version != auth.version) {
            throw kotlinx.coroutines.CancellationException("歌单账号已变化")
        }
    }

    private fun requirePlaylistBusiness(json: JSONObject) {
        when (playlistBusinessOutcome(toPlainAny(json) as Map<*, *>)) {
            PlaylistBusinessOutcome.SUCCESS -> Unit
            PlaylistBusinessOutcome.FAILURE -> throw PlaylistBusinessException(
                json.optString("errmsg").ifBlank { json.optString("error").ifBlank { "歌单操作失败" } })
            PlaylistBusinessOutcome.UNKNOWN -> throw PlaylistMutationUnknownException("云端未确认操作结果，请等待对账")
        }
    }

    /** Source identity must come from the gid or an exact detail record, never the current account. */
    private suspend fun resolvePlaylistSource(sourceGid: String): PlaylistSourceIdentity {
        playlistSourceIdentity(sourceGid)?.let { return it }
        val json = KugouApiService.getInstance().getPlaylistDetail(sourceGid).getOrThrow()
        val data = json.opt("data")
        val candidates = when (data) {
            is JSONArray -> (0 until data.length()).mapNotNull { data.optJSONObject(it) }
            is JSONObject -> {
                val array = data.optJSONArray("info") ?: data.optJSONArray("list")
                if (array != null) (0 until array.length()).mapNotNull { array.optJSONObject(it) } else listOf(data)
            }
            else -> emptyList()
        }
        val exact = candidates.firstOrNull { it.optString("global_collection_id") == sourceGid }
            ?: throw IllegalArgumentException("无法确认歌单来源身份")
        val uid = exact.optString("list_create_userid").takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }
            ?: exact.optString("userid").takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }
        val lid = exact.optString("list_create_listid").takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }
            ?: exact.optString("listid").takeIf { it.toLongOrNull()?.let { n -> n > 0 } == true }
        return PlaylistSourceIdentity(sourceGid, uid ?: throw IllegalArgumentException("缺少来源 userid"),
            lid ?: throw IllegalArgumentException("缺少来源 listid"))
    }

    suspend fun collectPlaylist(
        sourceGid: String, name: String,
        auth: yos.music.player.native.AuthSnapshot = KugouApiService.authSnapshot()
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            requirePlaylistAuth(auth)
            require(sourceGid.isNotBlank()) { "缺少来源 gid" }
            val source = resolvePlaylistSource(sourceGid)
            require(source.userid != auth.userid) { "不能收藏自己创建的歌单" }
            requirePlaylistAuth(auth)
            val response = KugouApiService.getInstance().collectPlaylist(name, source.gid, source.userid, source.listid, auth)
            val json = response.getOrElse { throw PlaylistMutationUnknownException("收藏结果未知，请等待云端对账", it) }
            requirePlaylistAuth(auth)
            requirePlaylistBusiness(json)
            // Only listid/id is an account entry id. gid is never a delete target.
            val data = json.optJSONObject("data")
            Result.success(listOfNotNull(data, json).firstNotNullOfOrNull { envelope ->
                listOf("listid", "list_id", "ListId").firstNotNullOfOrNull { key ->
                    envelope.optString(key).takeIf { it.toLongOrNull()?.let { id -> id > 0 } == true }
                }
            }.orEmpty())
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (error is PlaylistMutationUnknownException) {
                val found = getAllUserPlaylistEntries(auth).getOrNull()?.firstOrNull {
                    it.isCollectedPlaylist && it.sourceGid == sourceGid && it.listid.isNotBlank()
                }
                if (found != null) return@withContext Result.success(found.listid)
            }
            Result.failure(error)
        }
    }

    suspend fun uncollectPlaylist(
        entry: KugouPlaylist,
        auth: yos.music.player.native.AuthSnapshot = KugouApiService.authSnapshot()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            requirePlaylistAuth(auth)
            require(entry.isCollectedPlaylist && entry.sourceGid.isNotBlank()) { "不是可取消收藏的歌单条目" }
            val current = getAllUserPlaylistEntries(auth).getOrThrow().firstOrNull {
                it.isCollectedPlaylist && it.sourceGid == entry.sourceGid &&
                    (entry.listid.isBlank() || it.listid == entry.listid)
            } ?: throw IllegalStateException("收藏记录尚未同步，请刷新后重试")
            require(current.listid.isNotBlank() && current.listid != "0") { "收藏条目缺少账号 listid" }
            requirePlaylistAuth(auth)
            val json = KugouApiService.getInstance().uncollectPlaylist(current.listid, auth).getOrElse {
                throw PlaylistMutationUnknownException("取消收藏结果未知，请等待云端对账", it)
            }
            requirePlaylistBusiness(json)
            Result.success(Unit)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Exception) {
            if (error is PlaylistMutationUnknownException) {
                val all = getAllUserPlaylistEntries(auth).getOrNull()
                if (all != null && all.none { it.isCollectedPlaylist && it.sourceGid == entry.sourceGid &&
                        (entry.listid.isBlank() || it.listid == entry.listid) }) return@withContext Result.success(Unit)
            }
            Result.failure(error)
        }
    }

    /**
     * 解析 /user/playlist 响应为领域模型。缺少列表字段返回 null（与「空列表」区分）。
     * 抽成独立函数是为了让「我的歌单」与「收藏的专辑」两条链路共用同一套字段解析，
     * 但各自做不同的过滤——绝不能复用 [getMyPlaylists] 再过滤，那会把专辑条目先滤掉。
     */
    internal fun parsePlaylists(json: JSONObject): List<KugouPlaylist>? {
        val plain = toPlainAny(json) as? Map<*, *> ?: return null
        return parseUserPlaylistsResponse(plain)?.entries
    }

    // ---------- 收藏的专辑（资料库›专辑） ----------

    /**
     * 拉取账号下「收藏的专辑」条目（/user/playlist 中 source=2 的项）。
     *
     * 直接调 API 层再自行解析：不能走 [getMyPlaylists]（那里已经把 source=2 过滤掉）。
     * 分页拉取（每页 100，最多 3 页），避免专辑收藏排在歌单后面时被首页截断。
     */
    suspend fun getCollectedAlbumEntries(): Result<List<KugouPlaylist>> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
            }
            val api = KugouApiService.getInstance()
            val out = mutableListOf<KugouPlaylist>()
            var page = 1
            while (page <= 3) {
                val json = api.getMyPlaylists(page = page, pageSize = 100).getOrElse {
                    return@withContext if (out.isEmpty()) Result.failure(it) else Result.success(out)
                }
                val raw = parsePlaylists(json)
                    ?: return@withContext if (out.isEmpty()) {
                        Result.failure(IllegalStateException("歌单响应缺少列表字段"))
                    } else {
                        Result.success(out)
                    }
                out += raw.filter { it.source == 2 }
                if (raw.size < 100) break
                page++
            }
            Result.success(out)
        } catch (e: Exception) {
            Log.e(TAG, "getCollectedAlbumEntries exception", e)
            Result.failure(e)
        }
    }

    /**
     * 收藏专辑。GET /playlist/add（type=1&source=2）。
     * 返回：响应里能解析到的新条目 id（data.id/listid/gid），解析不到为空串——
     * 酷狗 cloudlist 有 5~8 秒传播延迟，调用方需延迟对账（见 CollectedAlbumsObject）。
     */
    suspend fun collectAlbum(
        name: String,
        artistId: String,
        albumId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
            }
            if (albumId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("缺少专辑 id"))
            }
            KugouApiService.getInstance().collectAlbum(name, artistId, albumId).fold(
                onSuccess = { json ->
                    businessError(json)?.let { reason ->
                        return@fold Result.failure(IOException("收藏专辑失败：$reason"))
                    }
                    val data = json.optJSONObject("data")
                    val newId = data?.optString("id")?.takeIf { it.isNotEmpty() && it != "null" }
                        ?: data?.optString("listid")?.takeIf { it.isNotEmpty() && it != "null" }
                        ?: data?.optString("gid")?.takeIf { it.isNotEmpty() && it != "null" }
                        ?: ""
                    Result.success(newId)
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "collectAlbum exception", e)
            Result.failure(e)
        }
    }

    /**
     * 取消收藏专辑。GET /playlist/del?type=1（与创建时的 type 对应）；
     * 上游对专辑收藏的 type 语义存在 0/1 两种写法，故业务失败时用 type=0 再试一次。
     */
    suspend fun uncollectAlbum(listid: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
            }
            if (listid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("缺少 listid"))
            }
            val api = KugouApiService.getInstance()
            var lastError = "unknown"
            for (type in intArrayOf(1, 0)) {
                val result = api.deletePlaylist(listid, type = type)
                val json = result.getOrNull()
                if (json != null) {
                    val err = businessError(json)
                    if (err == null) return@withContext Result.success(Unit)
                    lastError = err
                    continue
                }
                lastError = result.exceptionOrNull()?.message ?: "unknown"
            }
            Result.failure(IOException("取消收藏失败：$lastError"))
        } catch (e: Exception) {
            Log.e(TAG, "uncollectAlbum exception", e)
            Result.failure(e)
        }
    }

    /** 重新拉列表，按 list_create_listid==albumId 或名称精确匹配，取收藏条目的 listid。 */
    suspend fun resolveCollectedAlbumListId(albumId: String, name: String): Result<String?> =
        getCollectedAlbumEntries().map { entries ->
            entries.firstOrNull { albumId.isNotBlank() && it.listCreateListid == albumId }?.listid
                ?: entries.firstOrNull { name.isNotBlank() && it.name == name }?.listid
        }

    /** 名称 → 数字 albumId 缓存（仅当列表条目给不出数字 id 时才用）。 */
    private val albumIdByName = ConcurrentHashMap<String, String>()

    /**
     * 按专辑名反查数字 albumId（对齐 md3Music `_fetchAlbumGlobalIds`）。
     * /user/playlist 里专辑收藏条目的 specialid/global_collection_id 可能不是
     * /album/detail 能吃的数字 albumid，此时退回搜索按名精确匹配。
     */
    suspend fun searchAlbumIdByName(name: String): Result<String?> = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext Result.success(null)
        albumIdByName[name]?.let { return@withContext Result.success(it) }
        searchAlbums(name).map { albums ->
            val hit = albums.firstOrNull { it.name == name && it.albumId.isNotBlank() }
                ?: albums.firstOrNull { it.name.contains(name) && it.albumId.isNotBlank() }
            hit?.albumId?.also { albumIdByName[name] = it }
        }
    }

    /** 业务成功判定：status==1 且 errcode==0（部分网关用 error_code）。失败返回原因。 */
    private fun businessError(json: JSONObject): String? {
        val status = json.optInt("status", 1)
        val errcode = if (json.has("errcode")) {
            json.optInt("errcode", 0)
        } else {
            json.optInt("error_code", 0)
        }
        if (status == 1 && errcode == 0) return null
        return json.optString("error")
            .ifEmpty { json.optString("errmsg") }
            .ifEmpty { "status=$status errcode=$errcode" }
    }

    /**
     * 新建自建歌单。GET /playlist/add（name/type=0/source=1）。
     * 成功判定：业务包 status==1 且 errcode==0；否则取 error 字段或原样透出。
     * 返回乐观占位行：listid 尽力从响应解析（data.id/listid/gid），解析不到为空串
     * （酷狗 cloudlist 有秒级传播延迟，列表以 MMKV 挂起操作 + 延迟对账收敛）。
     */
    suspend fun createMyPlaylist(name: String, isPrivate: Boolean = false): Result<KugouPlaylist> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
            }
            KugouApiService.getInstance().createPlaylist(name, if (isPrivate) 1 else 0).fold(
                onSuccess = { json ->
                    val status = json.optInt("status", 1)
                    val errcode = json.optInt("errcode", 0)
                    if (status == 1 && errcode == 0) {
                        val data = json.optJSONObject("data")
                        val newId = data?.optString("id")?.takeIf { it.isNotEmpty() && it != "null" }
                            ?: data?.optString("listid")?.takeIf { it.isNotEmpty() && it != "null" }
                            ?: data?.optString("gid")?.takeIf { it.isNotEmpty() && it != "null" }
                            ?: ""
                        Result.success(
                            KugouPlaylist(listid = newId, gid = "", name = name, coverUrl = "", songCount = 0, isDef = 0)
                        )
                    } else {
                        val reason = json.optString("error").ifEmpty { "status=$status errcode=$errcode" }
                        Result.failure(IOException("创建歌单失败：$reason"))
                    }
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "createMyPlaylist exception", e)
            Result.failure(e)
        }
    }

    /**
     * 删除自建歌单。GET /playlist/del?type=0（对齐上游 playlist_page.dart:788）。
     * 守卫：is_def != 0 的系统歌单（1=默认收藏、2=「我喜欢」）拒绝删除。
     */
    suspend fun deleteMyPlaylist(playlist: KugouPlaylist): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!KugouApiService.isLoggedIn()) {
                return@withContext Result.failure(IllegalStateException("未登录酷狗账号"))
            }
            if (playlist.isDef != 0) {
                return@withContext Result.failure(IllegalArgumentException("系统歌单不允许删除"))
            }
            val listid = playlist.listid.ifEmpty { playlist.gid }
            if (listid.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("歌单缺少 listid"))
            }
            KugouApiService.getInstance().deletePlaylist(listid, type = 0).fold(
                onSuccess = { json ->
                    val status = json.optInt("status", 1)
                    val errcode = json.optInt("errcode", 0)
                    if (status == 1 && errcode == 0) {
                        Result.success(Unit)
                    } else {
                        val reason = json.optString("error").ifEmpty { "status=$status errcode=$errcode" }
                        Result.failure(IOException("删除歌单失败：$reason"))
                    }
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "deleteMyPlaylist exception", e)
            Result.failure(e)
        }
    }

    /**
     * 歌单封面兜底（情况 B）：/user/playlist 的 pic/imgurl 为空时，
     * 通过 /playlist/detail?ids=<gid> 取封面（对齐 Dart getPlaylistDetail + KugouPlaylistBrief 取链）。
     * 接口也未返回封面时返回 null（情况 C，UI 用默认占位图，不伪造 URL）。
     *
     * 目前的调用者是 [PlaylistCoverCache] 的调用方之外没有：封面规则已改为
     * 「歌单内最新添加歌曲的封面」，只有取不到曲目封面时才需要服务端封面，
     * 而那种情况直接沿用 `/user/playlist` 已解析的 `coverUrl` 即可。
     * 保留此函数供「已知 gid 但没有任何歌单元数据」的场景使用。
     */
    suspend fun resolvePlaylistCover(playlist: KugouPlaylist): String? = withContext(Dispatchers.IO) {
        try {
            val gid = playlist.gid.ifEmpty { playlist.listid }
            if (gid.isEmpty()) return@withContext null
            KugouApiService.getInstance().getPlaylistDetail(gid).getOrNull()?.let { json ->
                // 实测 data 可能是数组或含 info 数组的对象，双形态兼容
                val dataAny = json.opt("data")
                val item = when (dataAny) {
                    is org.json.JSONArray -> dataAny.optJSONObject(0)
                    is JSONObject -> dataAny.optJSONArray("info")?.optJSONObject(0) ?: dataAny
                    else -> null
                }
                val raw = item?.optString("sizable_cover", "")
                    ?.ifEmpty { item.optString("imgurl", "") }
                    ?.ifEmpty { item.optString("img", "") }
                    ?.ifEmpty { item.optString("pic", "") }
                    ?.ifEmpty { item.optString("cover_url", "") }
                    ?.ifEmpty { item.optString("cover", "") }
                    ?.ifEmpty {
                        item.optJSONObject("trans_param")?.optString("union_cover", "") ?: ""
                    }
                resolveArtworkUrl(raw)
            }
        } catch (e: Exception) {
            Log.e(TAG, "resolvePlaylistCover exception", e)
            null
        }
    }

    /**
     * 获取歌单内全量歌曲（分页拉取）。对应 Rust GET /playlist/track/all/new
     * （KugouApiService.getPlaylistSongsByListid）。接口实测 pagesize 默认 30、
     * 响应带 data.count 总数；单页请求会导致百首歌单只入队前 30 首，
     * 故按页拉全（pagesize=200，对齐 Dart playlist_page.dart 全量策略），
     * 上限 9999 首防异常响应无限翻页。
     * 顺序：以 payload 自带的 `sort` 字段升序为准（0 = 最新/最上，即酷狗客户端从上到下的顺序，
     * 见 [PlaylistTrackOrder]）。服务端数组是按 collecttime 旧→新返回的，两者并不等价——实测
     * 100 首里 48 首位置不同，靠「是否系统歌单」整体反转去猜只能对一半。
     * `sort` 缺失（精选歌单 schema / 旧缓存）才退回旧逻辑：系统歌单（is_def != 0）反转成最新在前。
     * 实测字段：timelen 单位毫秒；歌手在 singerinfo[].name；
     * name 可能为"歌手 - 歌名.mp3"形式，展示前去除扩展名与歌手前缀。
     */
    suspend fun getPlaylistSongs(
        listid: String,
        onProgress: ((loaded: Int, total: Int) -> Unit)? = null
    ): Result<List<KugouPlaylistTrack>> =
        withContext(Dispatchers.IO) {
            try {
                val api = KugouApiService.getInstance()
                val pageSize = 200
                val maxSongs = 9999
                val all = mutableListOf<KugouPlaylistTrack>()
                var page = 1
                while (all.size < maxSongs) {
                    val json = api.getPlaylistSongsByListid(listid, page, pageSize)
                        .getOrElse { return@withContext Result.failure<List<KugouPlaylistTrack>>(it) }
                    val data = json.optJSONObject("data") ?: json
                    val arr = data.optJSONArray("info")
                        ?: data.optJSONArray("songs")
                        ?: data.optJSONArray("list")
                    if (arr == null) {
                        if (page == 1) {
                            // 空歌单：业务成功但响应没有歌曲列表字段（实测新建空歌单即此形态）
                            // → 视为空列表而非解析失败；业务失败（status/errcode 异常）才报错
                            val statusOk = json.optInt("status", 1) == 1 && json.optInt("errcode", 0) == 0
                            if (statusOk) {
                                return@withContext Result.success(emptyList())
                            }
                            return@withContext Result.failure<List<KugouPlaylistTrack>>(
                                IllegalStateException("歌单歌曲响应缺少列表字段")
                            )
                        }
                        break
                    }
                    val batch = parsePlaylistTracks(arr)
                    all.addAll(batch)
                    // 末页判断：返回不足一页，或已达接口声明的总数
                    val total = data.optInt("count", -1)
                    onProgress?.invoke(all.size, total)
                    if (batch.size < pageSize || (total in 0..maxSongs && all.size >= total)) break
                    page++
                }
                // 主路径：payload 的 sort 升序（酷狗客户端顺序）。排序信息来自响应本身，
                // 不再依赖 findSystemPlaylistIds() 那次额外请求——它失败时会静默返回空集，
                // 让整份列表在两个方向之间跳。
                val ordered = PlaylistTrackOrder.byServerSort(all) ?: run {
                    // 兜底：sort 缺失。系统歌单（is_def != 0：「默认收藏」1、「我喜欢」2）服务端
                    // 数组是 collecttime 旧→新，反转成「最新添加在最前」。findSystemPlaylistIds
                    // 失败返回空集，此时保持服务端顺序，不阻断正常加载。
                    val systemIds = runCatching { findSystemPlaylistIds() }.getOrDefault(emptySet())
                    if (listid in systemIds) all.asReversed() else all
                }
                Result.success(ordered.take(maxSongs))
            } catch (e: Exception) {
                Log.e(TAG, "getPlaylistSongs exception", e)
                Result.failure(e)
            }
        }

    /**
     * 歌手搜索（激活 /search/artist 死代码；对齐 Dart searchArtists）。
     * 实测 data 直接为数组（兼容 {info:[...]} 包裹形态），头像字段多变走宽容回退。
     */
    suspend fun searchArtists(keyword: String): Result<List<KugouArtistBrief>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().searchArtists(keyword).fold(
                onSuccess = { json ->
                    val data = json.opt("data")
                    // 上游 /api/v3/search/singer 命中为零时返回 {"status":1,"data":null}（不是空数组），
                    // 且它对“外国歌手的中文译名”不做纠错（库内存的是原名，如 宇多田ヒカル），
                    // 因此中译名搜索会稳定命中零条。这里把 data 为 null/缺失一律当作“无结果”，
                    // 让调用方落到 empty 空态，而不是误报“请求失败”。
                    val arr = when (data) {
                        is JSONArray -> data
                        is JSONObject -> data.optJSONArray("info") ?: data.optJSONArray("artists")
                        else -> null
                    } ?: return@fold Result.success<List<KugouArtistBrief>>(emptyList())
                    val artists = (0 until arr.length()).mapNotNull { i ->
                        runCatching {
                            val a = arr.getJSONObject(i)
                            val id = a.optString("singerid", a.optString("artist_id", ""))
                                .ifEmpty { a.optString("AuthorID", a.optString("author_id", "")) }
                            val name = stripSearchHighlight(
                                a.optString("singername", a.optString("author_name", ""))
                                    .ifEmpty { a.optString("name", "") }
                            )
                            if (id.isEmpty() || name.isEmpty()) return@runCatching null
                            KugouArtistBrief(
                                singerId = id,
                                name = name,
                                avatarUrl = resolveArtworkUrl(
                                    a.optString("sizable_avatar")
                                        .ifEmpty { a.optString("imgurl") }
                                        .ifEmpty { a.optString("avatar") }
                                        .ifEmpty { a.optString("img") }
                                        .ifEmpty { a.optString("pic") }
                                )
                            )
                        }.getOrNull()
                    }
                    Result.success(artists)
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "searchArtists exception", e)
            Result.failure(e)
        }
    }

    /**
     * 按歌手名经「歌曲搜索」反查 singerid：兜底 /search/artist 零命中的场景
     * （该接口不做繁简/译名归一化，且对新歌手/外国艺人稳定返回 data:null，如 SIENNA SPIRO）。
     *
     * 歌曲搜索结果自带歌手 id（`Singers[]`，实测 `song_search_v2` / `complexsearch/v4` 同形态），
     * 由 [parseSearchSong] 解析时登记进侧表，这里按「命中歌曲的 hash → 歌手列表」逐个精确匹配。
     * 依赖上述登记动作，二者须同版本发布。
     */
    suspend fun searchArtistBySongSearch(keyword: String, pageSize: Int = 20): KugouArtistBrief? =
        withContext(Dispatchers.IO) {
            val songs = searchSongs(keyword, 1, pageSize).getOrNull().orEmpty()
            val id = selectArtistIdForName(songs.mapNotNull { performersFor(it.hash) }, keyword)
                ?: return@withContext null
            // name 用原始 keyword（干净显示名）：上游命中项可能带 <em>，且它会进
            // ArtistPresentationCache 的别名表与 Hero 标题回退。
            KugouArtistBrief(singerId = id.toString(), name = keyword, avatarUrl = null)
        }

    /**
     * 歌手详情（对齐 Dart getArtistDetail / KugouArtistDetail.fromJson）。
     * GET /artist/detail?id= → data 数组取第一个；关注态仅登录时有值。
     */
    suspend fun getArtistDetail(artistId: String): Result<KugouArtistDetailData> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getArtistDetail(artistId).fold(
                onSuccess = { json ->
                    val item = json.optJSONArray("data")?.optJSONObject(0)
                        ?: json.optJSONObject("data")?.let { d ->
                            d.optJSONArray("info")?.optJSONObject(0) ?: d
                        }
                        ?: return@fold Result.failure<KugouArtistDetailData>(
                            IllegalStateException("歌手详情响应为空")
                        )
                    val id = item.optString("singerid", item.optString("artist_id", ""))
                        .ifEmpty { item.optString("AuthorID", item.optString("author_id", artistId)) }
                        .ifEmpty { artistId }
                    var name = item.optString("singername").ifEmpty { item.optString("author_name") }
                        .ifEmpty { item.optString("name") }
                    if (name.isEmpty()) {
                        val si = item.optJSONArray("singerinfo")
                        if (si != null && si.length() > 0) {
                            name = si.optJSONObject(0)?.optString("name") ?: ""
                        }
                    }
                    val isFollowed = sequenceOf(
                        item.optInt("is_follow", -1),
                        item.optInt("isfollow", -1),
                        item.optInt("followed", -1)
                    ).firstOrNull { it >= 0 } == 1
                    Result.success(
                        KugouArtistDetailData(
                            artistId = id,
                            name = name,
                            avatarUrl = resolveArtworkUrl(
                                item.optString("sizable_avatar")
                                    .ifEmpty { item.optString("imgurl") }
                                    .ifEmpty { item.optString("img") }
                                    .ifEmpty { item.optString("pic") }
                                    .ifEmpty { item.optString("avatar_url") }
                            ),
                            intro = sequenceOf("intro", "description", "desc")
                                .map { item.optString(it) }
                                .firstOrNull { it.isNotEmpty() },
                            songCount = item.optInt("songcount", item.optInt("song_count", 0)),
                            albumCount = item.optInt("albumcount", item.optInt("album_count", 0)),
                            isFollowed = isFollowed
                        )
                    )
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getArtistDetail exception", e)
            Result.failure(e)
        }
    }

    /**
     * 歌手歌曲单页。rawCount 取解析前数组长度，缺少列表字段返回独立失败。
     * sort="hot" 对齐上游热度排序；默认排序不表示热门。
     */
    suspend fun getArtistAudioPage(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30,
        sort: String = ""
    ): Result<ArtistAudioPage> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getArtistAudios(artistId, page, pageSize, sort).fold(
                onSuccess = { json ->
                    val array = extractSongArray(json)
                        ?: return@fold Result.failure<ArtistAudioPage>(
                            IllegalStateException("艺人歌曲响应缺少列表")
                        )
                    val songs = (0 until array.length()).mapNotNull { index ->
                        runCatching { parseKmrSongItem(array.getJSONObject(index)) }.getOrNull()
                    }
                    Result.success(ArtistAudioPage(songs = songs, rawCount = array.length()))
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getArtistAudioPage exception", e)
            Result.failure(e)
        }
    }

    /** 兼容列表调用；分页结束判断请使用 [getArtistAudioPage] 的 rawCount。 */
    suspend fun getArtistAudios(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30,
        sort: String = ""
    ): Result<List<KugouNewSong>> = getArtistAudioPage(artistId, page, pageSize, sort).map { it.songs }

    /** 关注歌手。需登录（token/userid 经 authHeader() cookie 带入）。 */
    suspend fun followArtist(artistId: String): Result<Unit> = withContext(Dispatchers.IO) {
        KugouApiService.getInstance().followArtist(artistId).map { }
    }

    /** 取关歌手。需登录（token/userid 经 authHeader() cookie 带入）。 */
    suspend fun unfollowArtist(artistId: String): Result<Unit> = withContext(Dispatchers.IO) {
        KugouApiService.getInstance().unfollowArtist(artistId).map { }
    }

    /**
     * 精选歌单推荐（Discovery「精选歌单」横向 Section）。对齐 Dart getPlaylist → /top/playlist。
     * 实测 data.special_list[]：specialid(int)/global_collection_id(string)/specialname/
     * imgurl/flexible_cover（封面，含 {size}）/songcount（部分缺失）。内嵌 songs 仅是预览，不作为全量。
     */
    suspend fun getRecommendPlaylists(page: Int = 1): Result<List<KugouRecommendPlaylist>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getTopPlaylist(page).fold(
                    onSuccess = { json ->
                        Result.success(::parseRecommendPlaylists.invoke(json, ::resolveArtworkUrl))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getRecommendPlaylists exception", e)
                Result.failure(e)
            }
        }

    private val recommendSongCountCache = ConcurrentHashMap<String, Int>()

/** Extract a detail total without using the returned preview song array. */
internal fun parseRecommendPlaylistSongCount(fields: Map<String, Any?>): Int? =
    parseOptionalInt(fields, "count")

private fun parseRecommendPlaylistSongCount(json: JSONObject): Int? {
    val data = json.optJSONObject("data") ?: json
    return parseRecommendPlaylistSongCount(data.toFieldMap())
}

/** 获取精选歌单全量歌曲数量；只读取详情响应中的 data.count。 */
suspend fun getRecommendPlaylistSongCount(globalCollectionId: String): Result<Int> =

        withContext(Dispatchers.IO) {
            if (globalCollectionId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("globalCollectionId is blank"))
            }
            recommendSongCountCache[globalCollectionId]?.let { return@withContext Result.success(it) }
            try {
                KugouApiService.getInstance().getPlaylistSongsByGcid(
                    globalCollectionId = globalCollectionId,
                    page = 1,
                    pageSize = 1
                ).fold(
                    onSuccess = { json ->
                        val count = parseRecommendPlaylistSongCount(json)
                            ?: return@fold Result.failure<Int>(
                                IllegalStateException("精选歌单详情响应缺少歌曲总数")
                            )
                        recommendSongCountCache[globalCollectionId] = count
                        Result.success(count)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getRecommendPlaylistSongCount exception", e)
                Result.failure(e)
            }
        }

    /**
     * 精选歌单全量歌曲（分页拉取，复用 parsePlaylistTracks，不新建 track 模型）。
     * 对应 GET /playlist/track/all?global_collection_id=<gcid>（非 /playlist/track/all/new）。
     * 分页策略对齐 getPlaylistSongs：末页不足 pageSize 或累计 >= data.count 即停，无 200 首上限。
     */
    suspend fun getPlaylistSongsByGcid(
        globalCollectionId: String,
        onProgress: ((loaded: Int, total: Int) -> Unit)? = null
    ): Result<List<KugouPlaylistTrack>> =
        withContext(Dispatchers.IO) {
            try {
                val api = KugouApiService.getInstance()
                val pageSize = 30
                val maxSongs = 9999
                val all = mutableListOf<KugouPlaylistTrack>()
                var page = 1
                while (all.size < maxSongs) {
                    val json = api.getPlaylistSongsByGcid(globalCollectionId, page, pageSize)
                        .getOrElse { return@withContext Result.failure<List<KugouPlaylistTrack>>(it) }
                    val data = json.optJSONObject("data") ?: json
                    val arr = data.optJSONArray("songs")
                        ?: data.optJSONArray("info")
                        ?: data.optJSONArray("list")
                    if (arr == null) {
                        if (page == 1) {
                            return@withContext Result.failure<List<KugouPlaylistTrack>>(
                                IllegalStateException("精选歌单歌曲响应缺少列表字段")
                            )
                        }
                        break
                    }
                    val batch = parsePlaylistTracks(arr)
                    all.addAll(batch)
                    val total = data.optInt("count", -1)
                    onProgress?.invoke(all.size, total)
                    if (batch.size < pageSize || (total in 0..maxSongs && all.size >= total)) break
                    page++
                }
                Log.d(TAG, "getPlaylistSongsByGcid gcid=$globalCollectionId parsed=${all.size}")
                Result.success(all.take(maxSongs))
            } catch (e: Exception) {
                Log.e(TAG, "getPlaylistSongsByGcid exception", e)
                Result.failure(e)
            }
        }

    /** 歌单歌曲数组 → 领域模型列表（单页解析，供分页拉取与封面兜底复用）。 */
    private fun parsePlaylistTracks(arr: JSONArray): List<KugouPlaylistTrack> =
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val s = arr.getJSONObject(i)
                val hash = s.optString("hash", s.optString("Hash", ""))
                if (hash.isEmpty()) return@runCatching null

                // 歌手：实测无 singername 字段，在 singerinfo[].name（对齐 Dart KugouSongDetail）；
                // 顺带取出 singerinfo[].id 登记歌手侧表，供播放页点歌手名精确直达艺人页。
                val performers = parsePerformerArray(
                    s.optJSONArray("singerinfo"),
                    nameKeys = listOf("name"),
                    idKeys = listOf("id")
                )
                var artist = s.optString("singername", s.optString("SingerName", ""))
                if (artist.isEmpty()) {
                    val si = s.optJSONArray("singerinfo")
                    if (si != null && si.length() > 0) {
                        val names = mutableListOf<String>()
                        for (j in 0 until si.length()) {
                            val nm = si.optJSONObject(j)?.optString("name", "") ?: ""
                            if (nm.isNotEmpty()) names.add(nm)
                        }
                        artist = names.joinToString("、")
                    }
                }

                // 歌名：songname 优先；否则从"歌手 - 歌名.mp3"形式提取并去扩展名
                var name = s.optString("songname", s.optString("SongName", ""))
                if (name.isEmpty()) {
                    name = s.optString("name", "")
                    if (artist.isNotEmpty() && name.startsWith("$artist - ")) {
                        name = name.removePrefix("$artist - ")
                    }
                    name = name.substringBeforeLast('.').ifEmpty { name }
                }

                // 专辑：双写兼容，可能缺失
                val albumInfo = s.optJSONObject("albuminfo")
                val album = s.optString("album_name", s.optString("albumname",
                    albumInfo?.optString("name", "") ?: "")).takeIf { it.isNotEmpty() }

                // 收藏协议身份字段（真机实测：fileid 数字、mixsongid 数字、album_id 字符串）
                val fileId = s.optLong("fileid", 0)
                val mixsongId = s.optLong("mixsongid", 0)
                val albumIdNum = s.optString("album_id", "").toLongOrNull()
                    ?: albumInfo?.optLong("id", 0) ?: 0

                KugouPlaylistTrack(
                    hash = hash,
                    name = name,
                    artist = artist,
                    album = album,
                    durationMs = s.optLong("timelen", s.optLong("duration", 0)),
                    // 封面实测字段：trans_param.union_cover（含 {size} 占位符）
                    coverUrl = resolveArtworkUrl(
                        s.optJSONObject("trans_param")?.optString("union_cover", "")
                    ),
                    fileId = fileId,
                    mixsongId = mixsongId,
                    albumId = albumIdNum,
                    // 显示顺序的唯一依据（见 PlaylistTrackOrder）；collecttime 仅并列次键
                    sortOrder = s.optInt("sort", PLAYLIST_SORT_MISSING),
                    collectTime = s.optLong("collecttime", 0)
                ).also {
                    // 顺带登记歌曲身份（收藏增删协议需要）
                    registerSongIdentity(hash, albumIdNum, mixsongId, fileId)
                    registerPerformers(hash, performers)
                }
            }.getOrNull()
        }

    /**
     * 歌单封面取值：取歌单内**最新添加**歌曲的封面（`sort` 最小的那首）。
     *
     * 关键在分页方向：`/playlist/track/all/new` 的数组按 `collecttime` 旧→新返回
     * （实测 100 首歌单 `page=1` 首曲 `sort=99`，即最旧的排在最前），所以「最新添加的
     * 那批歌」在**尾部**。取首屏页会拿到歌单里最早加的那首歌的封面。
     *
     * 先按 `songCount` 一次把全量拉下来（实测 `pagesize` 可超 100 且 `page=1` 就能
     * 拿到全部），只有在返回条数明显不足、且拿不到可用封面时才退化到尾部页——
     * 这样不依赖「page 越大越新」这个未验证的假设。仍无可用封面返回 null，
     * 由调用方保留服务端 `pic`。
     */
    suspend fun resolvePlaylistCoverFromTracks(listid: String, songCount: Int): String? =
        withContext(Dispatchers.IO) {
            try {
                if (listid.isEmpty() || songCount <= 0) return@withContext null
                val api = KugouApiService.getInstance()
                // 一次拉全量：与 getPlaylistSongs 同款分页字段（info/songs/list 三形态）
                val fullJson = api.getPlaylistSongsByListid(listid, 1, songCount.coerceAtMost(MAX_COVER_FETCH))
                    .getOrNull()
                val full = fullJson?.let { parseTrackArray(it) }
                val fromFull = full?.let { PlaylistTrackOrder.newestCover(it) }
                if (!fromFull.isNullOrEmpty()) return@withContext fromFull
                // 退化：全量里没有可用封面（或响应被截断）时，逐页往后翻到最后
                val pages = ((songCount + NEWEST_COVER_PAGE_SIZE - 1) / NEWEST_COVER_PAGE_SIZE)
                    .coerceIn(1, MAX_COVER_PAGES)
                var page = pages
                repeat(TAIL_PAGE_FALLBACKS + 1) {
                    if (page < 1) return@repeat
                    val arr = api.getPlaylistSongsByListid(listid, page, NEWEST_COVER_PAGE_SIZE)
                        .getOrNull()?.let { parseTrackArray(it) }
                    val cover = arr?.let { PlaylistTrackOrder.newestCover(it) }
                    if (!cover.isNullOrEmpty()) return@withContext cover
                    page -= 1
                }
                null
            } catch (e: Exception) {
                Log.e(TAG, "resolvePlaylistCoverFromTracks exception", e)
                null
            }
        }

    /** 曲目数组三形态（info/songs/list），取封面与拉全量共用。 */
    private fun parseTrackArray(json: JSONObject): List<KugouPlaylistTrack>? {
        val data = json.optJSONObject("data") ?: json
        val arr = data.optJSONArray("info")
            ?: data.optJSONArray("songs")
            ?: data.optJSONArray("list")
            ?: return null
        return parsePlaylistTracks(arr)
    }

    // ---------- 编辑精选专区（/ip/zone、/ip/zone/home、/ip、/ip/playlist） ----------

    /** 编辑精选专区列表（GET /ip/zone）。 */
    suspend fun getIpZones(): Result<List<KugouIpZone>> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getIpZone().fold(
                onSuccess = { json ->
                    Result.success(parseIpZones(json.toFieldMap(), ::resolveArtworkUrl))
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getIpZones exception", e)
            Result.failure(e)
        }
    }

    /** 编辑精选专区详情（GET /ip/zone/home?id=）。 */
    suspend fun getIpZoneHome(zoneId: Long): Result<KugouIpZoneHomeData> = withContext(Dispatchers.IO) {
        try {
            KugouApiService.getInstance().getIpZoneHome(zoneId.toString()).fold(
                onSuccess = { json ->
                    val parsed = parseIpZoneHome(
                        fields = json.toFieldMap(),
                        artworkResolver = ::resolveArtworkUrl,
                        onSongIdentity = { hash, albumId, mixsongId ->
                            registerSongIdentity(hash, albumId, mixsongId, 0L)
                        }
                    )
                    Result.success(parsed)
                },
                onFailure = { e -> Result.failure(e) }
            )
        } catch (e: Exception) {
            Log.e(TAG, "getIpZoneHome exception", e)
            Result.failure(e)
        }
    }

    /** 编辑精选歌曲列表（GET /ip?id=&type=audios）。 */
    suspend fun getIpAudios(ipId: Long, page: Int = 1, pageSize: Int = 30): Result<List<KugouSearchSong>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getIpData(ipId.toString(), "audios", page, pageSize).fold(
                    onSuccess = { json ->
                        val songs = parseIpAudios(
                            fields = json.toFieldMap(),
                            artworkResolver = ::resolveArtworkUrl,
                            onIdentity = { hash, albumId, mixsongId, performers ->
                                registerSongIdentity(hash, albumId, mixsongId, 0L)
                                registerPerformers(hash, performers)
                            }
                        )
                        Result.success(songs)
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getIpAudios exception", e)
                Result.failure(e)
            }
        }

    /** 编辑精选歌单列表（GET /ip/playlist?id=）。 */
    suspend fun getIpPlaylists(ipId: Long, page: Int = 1, pageSize: Int = 30): Result<List<KugouPlaylistBrief>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getIpPlaylist(ipId.toString(), page, pageSize).fold(
                    onSuccess = { json ->
                        Result.success(parseIpPlaylists(json.toFieldMap(), ::resolveArtworkUrl))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getIpPlaylists exception", e)
                Result.failure(e)
            }
        }

    /** 编辑精选专辑列表（GET /ip?id=&type=albums）。 */
    suspend fun getIpAlbums(ipId: Long, page: Int = 1, pageSize: Int = 30): Result<List<KugouNewAlbum>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getIpData(ipId.toString(), "albums", page, pageSize).fold(
                    onSuccess = { json ->
                        Result.success(parseIpAlbums(json.toFieldMap(), ::resolveArtworkUrl))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getIpAlbums exception", e)
                Result.failure(e)
            }
        }

    /** 编辑精选歌手列表（GET /ip?id=&type=author_list）。 */
    suspend fun getIpArtists(ipId: Long, page: Int = 1, pageSize: Int = 30): Result<List<KugouArtistBrief>> =
        withContext(Dispatchers.IO) {
            try {
                KugouApiService.getInstance().getIpData(ipId.toString(), "author_list", page, pageSize).fold(
                    onSuccess = { json ->
                        Result.success(parseIpArtists(json.toFieldMap(), ::resolveArtworkUrl))
                    },
                    onFailure = { e -> Result.failure(e) }
                )
            } catch (e: Exception) {
                Log.e(TAG, "getIpArtists exception", e)
                Result.failure(e)
            }
        }

    /** 取封面时单次请求的曲目上限（防止异常大歌单一次拉爆）。 */
    private const val MAX_COVER_FETCH = 1000

    /** 退化到尾部页时的页大小与页数上限。 */
    private const val NEWEST_COVER_PAGE_SIZE = 30
    private const val MAX_COVER_PAGES = 40
    private const val TAIL_PAGE_FALLBACKS = 2

    /** 搜索结果 → 仅展示用 [YosMediaItem]（uri 为空，复用现有 MusicList Item 视觉规范）。 */
    fun toDisplayMediaItem(song: KugouSearchSong): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = "kugou-online-${song.hash.lowercase()}",
        mimeType = "audio/mpeg",
        title = song.name,
        writer = null,
        compilation = null,
        composer = null,
        artists = song.author,
        album = null,
        albumArtists = null,
        thumb = song.artworkUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = song.author,
        addDate = null,
        duration = song.duration,
        modifiedDate = null,
        cdTrackNumber = null
    )

    /** 歌单歌曲 → 仅展示用 [YosMediaItem]（uri 为空，复用现有 MusicList Item 视觉规范）。 */
    fun toDisplayMediaItem(track: KugouPlaylistTrack): YosMediaItem = YosMediaItem(
        uri = null,
        mediaId = "kugou-online-${track.hash.lowercase()}",
        mimeType = "audio/mpeg",
        title = track.name,
        writer = null,
        compilation = null,
        composer = null,
        artists = track.artist,
        album = track.album,
        albumArtists = null,
        thumb = track.coverUrl?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = null,
        albumId = null,
        genreId = null,
        author = track.artist,
        addDate = null,
        duration = track.durationMs,
        modifiedDate = null,
        cdTrackNumber = null
    )
}

internal data class ParsedUserPlaylistsPayload(
    val entries: List<KugouPlaylist>,
    val rawItemCount: Int,
    val total: Int?
)

private val USER_PLAYLIST_ARRAY_KEYS = listOf(
    "info", "list", "special_list", "lists", "playlists",
    "playlist", "specials", "special", "records", "items", "rows"
)

private fun Map<*, *>.toStringKeyMap(): Map<String, Any?> =
    entries.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }.toMap()

private fun extractUserPlaylistArray(container: Map<String, Any?>): Pair<List<*>?, Boolean> {
    var hasEmptyMarker = false
    for (key in USER_PLAYLIST_ARRAY_KEYS) {
        if (!container.containsKey(key)) continue
        when (val value = container[key]) {
            is List<*> -> return value to false
            null -> hasEmptyMarker = true
            is String -> if (value.isBlank() || value.equals("null", ignoreCase = true)) {
                hasEmptyMarker = true
            }
        }
    }
    for (nestedKey in listOf("list", "data")) {
        val nested = (container[nestedKey] as? Map<*, *>)?.toStringKeyMap() ?: continue
        val (arr, nestedEmpty) = extractUserPlaylistArray(nested)
        if (arr != null) return arr to false
        if (nestedEmpty) hasEmptyMarker = true
    }
    return null to hasEmptyMarker
}

private fun Map<String, Any?>.firstNonNullString(vararg keys: String): String? {
    for (key in keys) {
        when (val v = this[key]) {
            is String -> {
                val trimmed = v.trim()
                if (trimmed.isNotEmpty() && !trimmed.equals("null", ignoreCase = true)) return v
            }
            is Number -> return when (v) {
                is Double, is Float -> {
                    val d = v.toDouble()
                    if (d % 1.0 == 0.0) d.toLong().toString() else v.toString()
                }
                else -> v.toLong().toString()
            }
        }
    }
    return null
}

private fun parseFlagOrNull(value: Any?): Boolean? = when (value) {
    is Boolean -> value
    is Number -> when (value.toInt()) {
        1 -> true
        0 -> false
        else -> null
    }
    is String -> when (value.trim().lowercase()) {
        "1", "true" -> true
        "0", "false" -> false
        else -> null
    }
    else -> null
}

/**
 * 解析 `/user/playlist` 响应体（纯 stdlib 结构，便于 JVM 单测直接覆盖）。
 *
 * 兼容：
 * - `data` 为数组（`{"status":1,"data":[...]}`）或对象（`data.info` / `data.list` / `data.special_list` 等）
 * - `data.list.info` / `data.data.info` 二级嵌套
 * - 空列表语义（`info: null` / `info: ""` / `total: 0` / `data: {}` / `status: 1` 且 `data: null`）
 * - 忽略 JSON `null` 引起的 `"null"` 字符串伪值，支持 `listid`/`list_id`/`id`、`global_collection_id`/`gid`、`name`/`specialname`/`title` 等字段回退
 */
internal fun parseUserPlaylistsResponse(
    fields: Map<*, *>,
    artworkResolver: (String?) -> String? = ::normalizeKugouImageUrl
): ParsedUserPlaylistsPayload? {
    val outcome = playlistBusinessOutcome(fields)
    if (outcome == PlaylistBusinessOutcome.FAILURE) return null

    val rootMap = fields.toStringKeyMap()
    val rawData = rootMap["data"]
    val dataMap = (rawData as? Map<*, *>)?.toStringKeyMap()

    val total = dataMap?.let { parseOptionalInt(it, "total", "total_count", "count", "list_count") }
        ?: parseOptionalInt(rootMap, "total", "total_count", "count", "list_count")

    var hasEmptyMarker = false
    val rawArray: List<*>? = when (rawData) {
        is List<*> -> rawData
        else -> {
            val fromData = dataMap?.let { extractUserPlaylistArray(it) }
            if (fromData?.second == true) hasEmptyMarker = true
            fromData?.first ?: run {
                val fromRoot = extractUserPlaylistArray(rootMap)
                if (fromRoot.second) hasEmptyMarker = true
                fromRoot.first
            }
        }
    }

    if (rawArray == null) {
        val validEmpty = hasEmptyMarker ||
            total == 0 ||
            (dataMap != null && dataMap.isEmpty()) ||
            (rootMap.containsKey("data") && rawData == null && outcome == PlaylistBusinessOutcome.SUCCESS)
        return if (validEmpty) ParsedUserPlaylistsPayload(emptyList(), 0, total ?: 0) else null
    }

    val entries = rawArray.mapNotNull { item ->
        val p = (item as? Map<*, *>)?.toStringKeyMap() ?: return@mapNotNull null
        val rawCover = p.firstNonNullString("sizable_cover", "imgurl", "img", "pic", "cover_url", "cover").orEmpty()
        KugouPlaylist(
            listid = p.firstNonNullString("listid", "list_id", "id").orEmpty(),
            gid = p.firstNonNullString("global_collection_id", "gid", "global_collectionid").orEmpty(),
            name = p.firstNonNullString("name", "specialname", "title").orEmpty(),
            coverUrl = if (rawCover.isNotEmpty()) artworkResolver(rawCover).orEmpty() else "",
            songCount = parseOptionalInt(p, "count", "songcount", "song_count") ?: 0,
            isDef = parseOptionalInt(p, "is_def") ?: 0,
            type = parseOptionalInt(p, "type") ?: 0,
            source = parseOptionalInt(p, "source") ?: 0,
            listCreateListid = p.firstNonNullString("list_create_listid").orEmpty(),
            specialId = p.firstNonNullString("specialid", "special_id").orEmpty(),
            listCreateUserid = p.firstNonNullString("list_create_userid").orEmpty(),
            listCreateGid = p.firstNonNullString("list_create_gid").orEmpty(),
            isEdit = parseFlagOrNull(p["is_edit"]),
            isCustomPic = parseFlagOrNull(p["is_custom_pic"]) == true,
            listVer = parseOptionalInt(p, "list_ver") ?: 0
        )
    }.filter { it.listid.isNotEmpty() || it.gid.isNotEmpty() }

    return ParsedUserPlaylistsPayload(entries, rawArray.size, total)
}

internal fun sanitizePlaylistTrackTitle(title: String): String =
    title.replace('|', ' ')
        .replace(',', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()

private fun normalizeTrackComparisonKey(raw: String): String {
    val stripped = raw.lowercase()
        .replace(Regex("[（(][^）)]*[）)]"), "")
        .replace(Regex("[^\\p{L}\\p{N}]"), "")
    return stripped.ifEmpty {
        raw.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
    }
}

internal fun titlesLikelySameTrack(expected: String, candidate: String): Boolean {
    val a = normalizeTrackComparisonKey(expected)
    val b = normalizeTrackComparisonKey(candidate)
    if (a.isEmpty() || b.isEmpty()) return true
    if (a == b) return true
    val shorter = minOf(a.length, b.length)
    return shorter >= 2 && (a.contains(b) || b.contains(a))
}

internal fun artistsLikelySameTrack(expected: String, candidate: String): Boolean {
    val expTokens = expected.lowercase()
        .split(Regex("[、,/&×+]|feat\\.?|ft\\.?"))
        .map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }
        .filter { it.length >= 2 }
    val candTokens = candidate.lowercase()
        .split(Regex("[、,/&×+]|feat\\.?|ft\\.?"))
        .map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }
        .filter { it.length >= 2 }
    if (expTokens.isEmpty() || candTokens.isEmpty()) return true
    return expTokens.any { e ->
        candTokens.any { c -> e == c || e.contains(c) || c.contains(e) }
    }
}

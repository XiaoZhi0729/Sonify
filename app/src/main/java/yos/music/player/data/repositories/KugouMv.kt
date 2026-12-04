package yos.music.player.data.repositories

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * MV 清晰度档位（按清晰度从高到低排列）。
 *
 * 对应酷狗 `/video/detail` 与 `/kmr/audio/mv` 返回的 H.264 清晰度字段：
 * `fhd` (1080P) > `hd` (720P) > `qhd` (540P) > `sd` (432P) > `ld` (270P)。
 */
enum class MvQualityTier(val shortLabel: String, val heightHint: Int) {
    FHD_1080P("1080P", 1080),
    HD_720P("720P", 720),
    QHD_540P("540P", 540),
    SD_432P("432P", 432),
    LD_270P("270P", 270)
}

/** 搜索结果或队列中的单条 MV 元数据。 */
@Immutable
data class KugouMvItem(
    val mvId: Long,
    val mvHash: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val coverUrl: String?,
    val mixSongId: String? = null,
    val remark: String? = null,
    val publishDate: String? = null
)

/** MV 的单个可播放清晰度选项。 */
@Immutable
data class KugouMvQualityOption(
    val tier: MvQualityTier,
    val hash: String,
    val bitrate: Int = 0,
    val fileSize: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)

/** MV 详情解析结果（含可用清晰度阶梯与高清封面）。 */
@Immutable
data class KugouMvDetail(
    val mvId: Long,
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val durationMs: Long,
    val qualities: List<KugouMvQualityOption>
)

/** `/video/url` 返回的播放链接（主链 + 备链）。 */
@Immutable
data class KugouMvPlayUrl(
    val primaryUrl: String,
    val backupUrls: List<String> = emptyList(),
    val fileSize: Long = 0L
) {
    val allUrls: List<String>
        get() = (listOf(primaryUrl) + backupUrls).filter { it.isNotBlank() }.distinct()
}

/** 解析完成后可直接交给 MV 播放器的会话载荷。 */
@Immutable
data class ResolvedMvPlayback(
    val item: KugouMvItem,
    val coverUrl: String?,
    val durationMs: Long,
    val activeQuality: KugouMvQualityOption,
    val availableQualities: List<KugouMvQualityOption>,
    val playUrl: KugouMvPlayUrl
)

// ==================== 纯 JVM 可测解析函数 ====================

/**
 * 格式化 MV 时长（Apple Music 风格 `M:SS`，如 `3:02`、`75:08`）。
 * 负数或 0 返回空串，避免卡片副标题出现无意义的 `0:00`。
 */
internal fun formatMvDuration(seconds: Int): String {
    if (seconds <= 0) return ""
    val mins = seconds / 60
    val secs = seconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

/**
 * 格式化播放器进度/剩余时间（毫秒）。
 * [remaining] 为 true 时带负号前缀（如 `-1:38`），对齐 Apple Music 视频播放器。
 */
internal fun formatMvPlaybackTime(ms: Long, remaining: Boolean = false): String {
    val safeSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val mins = safeSec / 60
    val secs = safeSec % 60
    val body = "$mins:${secs.toString().padStart(2, '0')}"
    return if (remaining && safeSec > 0) "-$body" else body
}

/**
 * 将 `mvsearch.kugou.com` 或 `mobilecdn.kugou.com` 的封面字段规范化为 400px 级高清横版图 URL。
 *
 * 酷狗 MV 封面存在三种形态：
 * 1. 完整模板 URL：`http://imge.kugou.com/mvhdpic/{size}/20231209/20231209042547320527.jpg`
 * 2. 仅日期文件名：`20231209042547320527.jpg`（前 8 位即日期目录 `20231209`）
 * 3. 缺省封面：按 `mvHash` 前 4 位拼 `http://imge.kugou.com/mvpic/<h[0..1]>/<h[2..3]>/<h>.jpg`
 */
internal fun resolveKugouMvCoverUrl(rawPic: String?, mvHash: String?, size: Int = 400): String? {
    val pic = rawPic?.trim().orEmpty()
    if (pic.startsWith("http://") || pic.startsWith("https://")) {
        return pic.replace("{size}", size.toString())
    }
    if (pic.length >= 8 && pic.substring(0, 8).all { it.isDigit() }) {
        val dateFolder = pic.substring(0, 8)
        return "http://imge.kugou.com/mvhdpic/$size/$dateFolder/$pic"
    }
    val hash = mvHash?.trim()?.lowercase().orEmpty()
    if (hash.length >= 4) {
        return "http://imge.kugou.com/mvpic/${hash.substring(0, 2)}/${hash.substring(2, 4)}/$hash.jpg"
    }
    return null
}

/**
 * 解析 `mvsearch.kugou.com/mv_search` 响应的纯字段映射列表（JVM 单测入口）。
 */
internal fun parseMvSearchMaps(items: List<Map<String, Any?>>): List<KugouMvItem> {
    val seen = HashSet<String>()
    val result = ArrayList<KugouMvItem>(items.size)
    for (entry in items) {
        val hash = entry.mvString("MvHash", "mvhash", "hash").uppercase()
        if (hash.isEmpty() || !seen.add(hash)) continue

        val mvId = entry.mvLong("MvID", "mvid", "video_id", "id")
        val rawMvName = stripSearchHighlight(entry.mvString("MvName", "mvname"))
        val rawFileName = stripSearchHighlight(entry.mvString("FileName", "filename"))
        val rawArtist = stripSearchHighlight(entry.mvString("SingerName", "singername", "author_name"))
        val remark = stripSearchHighlight(entry.mvString("Remark", "remark")).ifBlank { null }

        // 优先 MvName；若仅有 FileName（如 "歌手 - 歌名"），剥离重复的 "歌手 - " 前缀
        val title = when {
            rawMvName.isNotBlank() -> {
                if (remark != null && !rawMvName.contains(remark, ignoreCase = true)) {
                    "$rawMvName ($remark)"
                } else {
                    rawMvName
                }
            }
            rawFileName.isNotBlank() -> stripLeadingArtistPrefix(rawFileName, rawArtist)
            else -> continue
        }

        val durationSec = entry.mvInt("Duration", "duration")
        val rawPic = entry.mvString("Pic", "pic", "imgurl", "hdpic")
        val coverUrl = resolveKugouMvCoverUrl(rawPic, hash)
        val mixSongId = entry.mvString("MixSongID", "mixsongid").ifBlank { null }
        val publishDate = entry.mvString("PublishDate", "publishdate").ifBlank { null }

        result += KugouMvItem(
            mvId = mvId,
            mvHash = hash,
            title = title,
            artist = rawArtist,
            durationSec = durationSec,
            coverUrl = coverUrl,
            mixSongId = mixSongId,
            remark = remark,
            publishDate = publishDate
        )
    }
    return result
}

/**
 * 解析 `mobilecdn.kugou.com/api/v3/search/mv` 兜底响应的纯字段映射列表。
 */
internal fun parseMobileCdnMvMaps(items: List<Map<String, Any?>>): List<KugouMvItem> {
    val seen = HashSet<String>()
    val result = ArrayList<KugouMvItem>(items.size)
    for (entry in items) {
        val hash = entry.mvString("hash", "mvhash").uppercase()
        if (hash.isEmpty() || !seen.add(hash)) continue

        val rawArtist = stripSearchHighlight(entry.mvString("singername", "author_name"))
        val rawTitle = stripSearchHighlight(entry.mvString("filename", "videoname"))
        val title = stripLeadingArtistPrefix(rawTitle, rawArtist)
        if (title.isBlank()) continue

        val durationSec = entry.mvInt("duration", "timelength")
        val coverUrl = resolveKugouMvCoverUrl(entry.mvString("imgurl", "hdpic", "pic"), hash)
        val publishDate = entry.mvString("publishdate").ifBlank { null }

        result += KugouMvItem(
            mvId = entry.mvLong("videoid", "video_id", "mvid"),
            mvHash = hash,
            title = title,
            artist = rawArtist,
            durationSec = durationSec,
            coverUrl = coverUrl,
            mixSongId = null,
            remark = null,
            publishDate = publishDate
        )
    }
    return result
}

/**
 * 解析 `/video/detail` 的单条视频详情映射，提取全套 H.264 清晰度阶梯。
 */
internal fun parseVideoDetailMap(entry: Map<String, Any?>, fallbackMvId: Long = 0L): KugouMvDetail? {
    val qualities = buildList {
        extractQuality(entry, MvQualityTier.FHD_1080P, "fhd_hash", "fhd_bitrate", "fhd_filesize", "fhd_width", "fhd_height")?.let(::add)
        extractQuality(entry, MvQualityTier.HD_720P, "hd_hash", "hd_bitrate", "hd_filesize", "hd_width", "hd_height")?.let(::add)
        extractQuality(entry, MvQualityTier.QHD_540P, "qhd_hash", "qhd_bitrate", "qhd_filesize", "qhd_width", "qhd_height")?.let(::add)
        extractQuality(entry, MvQualityTier.SD_432P, "sd_hash", "sd_bitrate", "sd_filesize", "sd_width", "sd_height")?.let(::add)
        extractQuality(entry, MvQualityTier.LD_270P, "ld_hash", "ld_bitrate", "ld_filesize", "ld_width", "ld_height")?.let(::add)
    }.distinctBy { it.hash }

    val mvId = entry.mvLong("video_id", "id").takeIf { it > 0L } ?: fallbackMvId
    val title = stripSearchHighlight(entry.mvString("video_name", "name"))
    val artist = stripSearchHighlight(entry.mvString("author_name", "singer_name"))
    val rawCover = entry.mvString("hdpic", "cover", "pic")
    val coverUrl = resolveKugouMvCoverUrl(rawCover, qualities.firstOrNull()?.hash)
    val durationMs = entry.mvLong("timelength", "audio_timelength").coerceAtLeast(0L)

    if (qualities.isEmpty() && title.isBlank()) return null
    return KugouMvDetail(
        mvId = mvId,
        title = title,
        artist = artist,
        coverUrl = coverUrl,
        durationMs = durationMs,
        qualities = qualities
    )
}

/**
 * 解析 `/kmr/audio/mv` 返回的单条 MV 对象（内嵌 `h264` 子对象）。
 */
internal fun parseAudioMvEntryMap(entry: Map<String, Any?>): KugouMvDetail? {
    @Suppress("UNCHECKED_CAST")
    val h264 = (entry["h264"] as? Map<String, Any?>) ?: emptyMap()
    val qualities = buildList {
        extractQuality(h264, MvQualityTier.FHD_1080P, "fhd_hash", "fhd_bitrate", "fhd_filesize", "fhd_width", "fhd_height")?.let(::add)
        extractQuality(h264, MvQualityTier.HD_720P, "hd_hash", "hd_bitrate", "hd_filesize", "hd_width", "hd_height")?.let(::add)
        extractQuality(h264, MvQualityTier.QHD_540P, "qhd_hash", "qhd_bitrate", "qhd_filesize", "qhd_width", "qhd_height")?.let(::add)
        extractQuality(h264, MvQualityTier.SD_432P, "sd_hash", "sd_bitrate", "sd_filesize", "sd_width", "sd_height")?.let(::add)
        extractQuality(h264, MvQualityTier.LD_270P, "ld_hash", "ld_bitrate", "ld_filesize", "ld_width", "ld_height")?.let(::add)
    }.distinctBy { it.hash }

    if (qualities.isEmpty()) return null
    val mvId = entry.mvLong("video_id", "id")
    val title = stripSearchHighlight(entry.mvString("title", "video_name", "name"))
    val authors = (entry["authors"] as? List<*>)
        ?.mapNotNull { (it as? Map<*, *>)?.get("author_name")?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
        ?.joinToString(" / ")
        .orEmpty()
    val coverUrl = resolveKugouMvCoverUrl(entry.mvString("thumb", "hdpic", "cover"), qualities.firstOrNull()?.hash)
    val durationMs = entry.mvLong("timelength", "duration").let { if (it in 1..10_000) it * 1000L else it }.coerceAtLeast(0L)

    return KugouMvDetail(
        mvId = mvId,
        title = title,
        artist = authors,
        coverUrl = coverUrl,
        durationMs = durationMs,
        qualities = qualities
    )
}

/**
 * 解析 `/video/url` 响应的 `data` 映射，提取主播放链与备用播放链。
 * `data` 下按小写 hash 分桶，每个桶含 `downurl` 与 `backupdownurl`。
 */
internal fun parseVideoUrlDataMap(dataMap: Map<String, Any?>, requestedHash: String): KugouMvPlayUrl? {
    val targetKey = requestedHash.trim().lowercase()
    @Suppress("UNCHECKED_CAST")
    val bucket = (dataMap[targetKey] as? Map<String, Any?>)
        ?: dataMap.values.firstOrNull { it is Map<*, *> } as? Map<String, Any?>
        ?: return null

    val downUrl = bucket.mvString("downurl", "url")
    val backups = (bucket["backupdownurl"] as? List<*>)
        ?.mapNotNull { it?.toString()?.trim()?.takeIf { u -> u.startsWith("http") } }
        .orEmpty()
    val primary = downUrl.takeIf { it.startsWith("http") } ?: backups.firstOrNull() ?: return null
    val remainingBackups = backups.filterNot { it == primary }
    val fileSize = bucket.mvLong("filesize").coerceAtLeast(0L)
    return KugouMvPlayUrl(
        primaryUrl = primary,
        backupUrls = remainingBackups,
        fileSize = fileSize
    )
}

/**
 * 从可用清晰度阶梯中按策略排序尝试顺序：
 * - 若用户指定了 [preferredTier]：优先精确命中，其次就近向下/向上降级；
 * - 默认首次播放：优先 720P（秒开且足够锐利），再 1080P、540P、432P、270P。
 */
internal fun buildQualityAttemptOrder(
    available: List<KugouMvQualityOption>,
    preferredTier: MvQualityTier?
): List<KugouMvQualityOption> {
    if (available.isEmpty()) return emptyList()
    if (preferredTier != null) {
        val exact = available.filter { it.tier == preferredTier }
        val lower = available.filter { it.tier.ordinal > preferredTier.ordinal }.sortedBy { it.tier.ordinal }
        val higher = available.filter { it.tier.ordinal < preferredTier.ordinal }.sortedByDescending { it.tier.ordinal }
        return (exact + lower + higher).distinctBy { it.hash }
    }
    val defaultOrder = listOf(
        MvQualityTier.HD_720P,
        MvQualityTier.FHD_1080P,
        MvQualityTier.QHD_540P,
        MvQualityTier.SD_432P,
        MvQualityTier.LD_270P
    )
    return available.sortedBy { defaultOrder.indexOf(it.tier).let { idx -> if (idx < 0) Int.MAX_VALUE else idx } }
}

// ==================== JSONObject 适配层 ====================

internal fun parseMvSearchResponse(json: JSONObject): List<KugouMvItem> {
    val lists = json.optJSONObject("data")?.optJSONArray("lists") ?: return emptyList()
    return parseMvSearchMaps(lists.toMapList())
}

internal fun parseMobileCdnMvResponse(json: JSONObject): List<KugouMvItem> {
    val info = json.optJSONObject("data")?.optJSONArray("info") ?: return emptyList()
    return parseMobileCdnMvMaps(info.toMapList())
}

internal fun parseVideoDetailResponse(json: JSONObject, fallbackMvId: Long = 0L): KugouMvDetail? {
    val dataArr = json.optJSONArray("data")
    val first = dataArr?.optJSONObject(0) ?: json.optJSONObject("data") ?: return null
    return parseVideoDetailMap(first.toPlainMap(), fallbackMvId)
}

internal fun parseAudioMvResponse(json: JSONObject): KugouMvDetail? {
    val outer = json.optJSONArray("data") ?: return null
    for (i in 0 until outer.length()) {
        val inner = outer.optJSONArray(i)
        if (inner != null) {
            for (j in 0 until inner.length()) {
                val obj = inner.optJSONObject(j) ?: continue
                parseAudioMvEntryMap(obj.toPlainMap())?.let { return it }
            }
        } else {
            val obj = outer.optJSONObject(i) ?: continue
            parseAudioMvEntryMap(obj.toPlainMap())?.let { return it }
        }
    }
    return null
}

internal fun parseVideoUrlResponse(json: JSONObject, requestedHash: String): KugouMvPlayUrl? {
    val dataObj = json.optJSONObject("data") ?: return null
    return parseVideoUrlDataMap(dataObj.toPlainMap(), requestedHash)
}

// ==================== 内部工具 ====================

private fun extractQuality(
    map: Map<String, Any?>,
    tier: MvQualityTier,
    hashKey: String,
    bitrateKey: String,
    sizeKey: String,
    widthKey: String,
    heightKey: String
): KugouMvQualityOption? {
    val hash = map.mvString(hashKey).uppercase()
    if (hash.isEmpty()) return null
    return KugouMvQualityOption(
        tier = tier,
        hash = hash,
        bitrate = map.mvInt(bitrateKey),
        fileSize = map.mvLong(sizeKey).coerceAtLeast(0L),
        width = map.mvInt(widthKey),
        height = map.mvInt(heightKey).takeIf { it > 0 } ?: tier.heightHint
    )
}

private fun stripLeadingArtistPrefix(rawTitle: String, artist: String): String {
    val trimmed = rawTitle.trim()
    if (artist.isBlank()) return trimmed
    val sep = "$artist - "
    return if (trimmed.startsWith(sep, ignoreCase = true) && trimmed.length > sep.length) {
        trimmed.substring(sep.length).trim()
    } else {
        trimmed
    }
}

private fun Map<String, Any?>.mvString(vararg keys: String): String {
    for (k in keys) {
        val v = this[k] ?: continue
        if (v === JSONObject.NULL) continue
        val s = v.toString().trim()
        if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) return s
    }
    return ""
}

private fun Map<String, Any?>.mvInt(vararg keys: String): Int {
    for (k in keys) {
        val v = this[k] ?: continue
        if (v === JSONObject.NULL) continue
        when (v) {
            is Number -> return v.toInt()
            is String -> v.trim().toIntOrNull()?.let { return it }
        }
    }
    return 0
}

private fun Map<String, Any?>.mvLong(vararg keys: String): Long {
    for (k in keys) {
        val v = this[k] ?: continue
        if (v === JSONObject.NULL) continue
        when (v) {
            is Number -> return v.toLong()
            is String -> v.trim().toLongOrNull()?.let { return it }
        }
    }
    return 0L
}

private fun JSONObject.toPlainMap(): Map<String, Any?> {
    val out = LinkedHashMap<String, Any?>(length())
    val iter = keys()
    while (iter.hasNext()) {
        val k = iter.next()
        out[k] = opt(k).toPlainValue()
    }
    return out
}

private fun JSONArray.toMapList(): List<Map<String, Any?>> {
    val out = ArrayList<Map<String, Any?>>(length())
    for (i in 0 until length()) {
        val obj = optJSONObject(i) ?: continue
        out += obj.toPlainMap()
    }
    return out
}

private fun Any?.toPlainValue(): Any? = when (this) {
    null, JSONObject.NULL -> null
    is JSONObject -> toPlainMap()
    is JSONArray -> List(length()) { idx -> opt(idx).toPlainValue() }
    else -> this
}

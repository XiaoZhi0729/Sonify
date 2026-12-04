package yos.music.player.data.repositories

import android.util.Log
import yos.music.player.native.KugouApiService

/**
 * 酷狗 MV 搜索、多清晰度详情解析与播放直链仓库。
 *
 * 与 [KugouRepository] 保持同样职责分离：本文件负责网络编排与清晰度降级，
 * 纯 JSON 映射与策略函数全部落在 [KugouMv.kt]，可直接跑 JVM 单测。
 */
object KugouMvRepository {
    private const val TAG = "KugouMvRepository"
    private val api by lazy { KugouApiService.getInstance() }

    /** 按关键词分页搜索 MV 列表。 */
    suspend fun searchMvs(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 20
    ): Result<List<KugouMvItem>> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())
        return api.searchMvs(trimmed, page, pageSize).map { (json, isMobileCdn) ->
            if (isMobileCdn) parseMobileCdnMvResponse(json) else parseMvSearchResponse(json)
        }
    }

    /**
     * 解析一条 MV 的完整播放会话：
     * 1. 拉取 `/video/detail`（无 mvId 时尝试 `/kmr/audio/mv`）获取全套清晰度阶梯；
     * 2. 详情失败时不阻塞播放，以列表自带的 `item.mvHash` 作为默认单档继续；
     * 3. 按 [preferredTier] 确定尝试顺序，逐档请求 `/video/url` 直到拿到有效 `.mp4` 链接。
     */
    suspend fun resolveMvSession(
        item: KugouMvItem,
        preferredTier: MvQualityTier? = null
    ): Result<ResolvedMvPlayback> {
        val detail = fetchDetailBestEffort(item)
        val available = buildAvailableQualities(item, detail)
        val attemptOrder = buildQualityAttemptOrder(available, preferredTier)

        var lastError: Throwable? = null
        for (option in attemptOrder) {
            val urlResult = api.getVideoUrl(option.hash)
            val playUrl = urlResult.getOrNull()?.let { parseVideoUrlResponse(it, option.hash) }
            if (playUrl != null) {
                val bestCover = detail?.coverUrl ?: item.coverUrl
                val durationMs = when {
                    detail != null && detail.durationMs > 0L -> detail.durationMs
                    item.durationSec > 0 -> item.durationSec * 1000L
                    else -> 0L
                }
                return Result.success(
                    ResolvedMvPlayback(
                        item = item,
                        coverUrl = bestCover,
                        durationMs = durationMs,
                        activeQuality = option,
                        availableQualities = available,
                        playUrl = playUrl
                    )
                )
            }
            lastError = urlResult.exceptionOrNull()
                ?: IllegalStateException("Empty play URL for ${option.tier.shortLabel}")
            Log.w(TAG, "MV ${item.title} tier ${option.tier.shortLabel} unavailable, trying next")
        }

        return Result.failure(lastError ?: IllegalStateException("No playable MV URL found"))
    }

    /** 仅切换清晰度时直接按指定档位解析直链（复用已拉到的清晰度列表）。 */
    suspend fun resolveQualityUrl(option: KugouMvQualityOption): Result<KugouMvPlayUrl> {
        return api.getVideoUrl(option.hash).mapCatching { json ->
            parseVideoUrlResponse(json, option.hash)
                ?: throw IllegalStateException("No play URL for ${option.tier.shortLabel}")
        }
    }

    private suspend fun fetchDetailBestEffort(item: KugouMvItem): KugouMvDetail? {
        if (item.mvId > 0L) {
            val detail = api.getVideoDetail(item.mvId)
                .getOrNull()
                ?.let { parseVideoDetailResponse(it, item.mvId) }
            if (detail != null && detail.qualities.isNotEmpty()) return detail
        }
        val mixId = item.mixSongId?.takeIf { it.isNotBlank() }
        if (mixId != null) {
            val audioMv = api.getSongMv(mixId)
                .getOrNull()
                ?.let { parseAudioMvResponse(it) }
            if (audioMv != null && audioMv.qualities.isNotEmpty()) return audioMv
        }
        return null
    }

    private fun buildAvailableQualities(
        item: KugouMvItem,
        detail: KugouMvDetail?
    ): List<KugouMvQualityOption> {
        val fromDetail = detail?.qualities.orEmpty()
        if (fromDetail.isNotEmpty()) return fromDetail
        if (item.mvHash.isBlank()) return emptyList()
        return listOf(
            KugouMvQualityOption(
                tier = MvQualityTier.QHD_540P,
                hash = item.mvHash.uppercase()
            )
        )
    }
}

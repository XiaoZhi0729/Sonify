package yos.music.player.data.objects

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.MvQualityTier

/**
 * 全局全屏 MV 播放器状态中心（挂载于 MainActivity 顶层模态层）。
 *
 * 与 SearchPage / ArtistDetail / NowPlaying 解耦：任意页面均可调用 [open] 唤起
 * 统一的 Apple 风格全屏 MV 播放器，且完整保留下层页面的滚动位置与缓存状态。
 */
object MvPlayerState {
    /** 当前正在播放的 MV 列表（来自搜索结果或单条入口）。 */
    val queue = mutableStateOf<List<KugouMvItem>>(emptyList())

    /** 当前播放索引；`-1` 表示播放器处于关闭态。 */
    val currentIndex = mutableIntStateOf(-1)

    /** 每次调用 [open] 时单调递增，用于宿主区分外部新开与关闭中残留态。 */
    val openNonce = mutableIntStateOf(0)

    /** 用户在本次会话内手动选择过的清晰度偏好（跨切歌保留）。 */
    val preferredQuality = mutableStateOf<MvQualityTier?>(null)

    /** 当前激活的 MV；为 null 时顶层模态不组合，零常驻开销。 */
    val activeItem: KugouMvItem?
        get() = queue.value.getOrNull(currentIndex.intValue)

    val hasPrevious: Boolean
        get() = currentIndex.intValue > 0

    val hasNext: Boolean
        get() = currentIndex.intValue in 0 until queue.value.lastIndex

    /** 打开全屏 MV 播放器；若 [items] 不包含 [item] 则自动回退为单条队列。 */
    fun open(item: KugouMvItem, items: List<KugouMvItem> = listOf(item)) {
        val normalized = if (items.any { it.mvHash.equals(item.mvHash, ignoreCase = true) }) {
            items
        } else {
            listOf(item)
        }
        val idx = normalized.indexOfFirst { it.mvHash.equals(item.mvHash, ignoreCase = true) }
            .coerceAtLeast(0)
        queue.value = normalized
        currentIndex.intValue = idx
        openNonce.intValue += 1
    }

    fun playNext(): Boolean {
        if (!hasNext) return false
        currentIndex.intValue += 1
        return true
    }

    fun playPrevious(): Boolean {
        if (!hasPrevious) return false
        currentIndex.intValue -= 1
        return true
    }

    fun setPreferredQuality(tier: MvQualityTier?) {
        preferredQuality.value = tier
    }

    fun close() {
        currentIndex.intValue = -1
        queue.value = emptyList()
    }
}

package yos.music.player.code.utils.player

import androidx.media3.common.C
import androidx.media3.common.Player
import yos.music.player.data.libraries.YosMediaItem

internal data class QueueDisplayEntry(
    val key: String,
    val item: YosMediaItem,
    val rawIndex: Int,
)

/**
 * 读取播放器当前真实的播放索引序列（顺序模式下为 `0 until count`，
 * 随机模式下为 `Timeline.getFirstWindowIndex(true)` 串联出的实际随机顺序）。
 */
internal fun Player.playbackOrderIndices(shuffle: Boolean = shuffleModeEnabled): List<Int> {
    val timeline = currentTimeline
    val count = timeline.windowCount
    if (count <= 0) return emptyList()
    val result = ArrayList<Int>(count)
    val visited = BooleanArray(count)
    var index = timeline.getFirstWindowIndex(shuffle)
    while (index != C.INDEX_UNSET && index in 0 until count && !visited[index] && result.size < count) {
        visited[index] = true
        result.add(index)
        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
    }
    if (result.size < count) {
        for (i in 0 until count) {
            if (!visited[i]) result.add(i)
        }
    }
    return result
}

/**
 * 为原始队列每条曲目生成稳定的唯一显示键（允许同一首歌在队列中出现多次而不冲突）。
 */
internal fun buildRawQueueKeys(items: List<YosMediaItem>): List<String> {
    if (items.isEmpty()) return emptyList()
    val occurrences = HashMap<String, Int>(items.size)
    return items.mapIndexed { index, music ->
        val base = music.mediaId?.takeIf { it.isNotBlank() }?.let { "media:$it" }
            ?: music.uri?.toString()?.takeIf { it.isNotBlank() }?.let { "uri:$it" }
            ?: "slot:$index:${System.identityHashCode(music)}"
        val occ = occurrences.merge(base, 1, Int::plus)!! - 1
        "$base#$occ"
    }
}

/**
 * 将原始队列与播放顺序映射为展示条目列表。
 * 若传入顺序长度与列表不一致（如切歌过渡帧），自动安全回退到原始顺序。
 */
internal fun buildQueueDisplayEntries(
    items: List<YosMediaItem>,
    orderIndices: List<Int>,
): List<QueueDisplayEntry> {
    if (items.isEmpty()) return emptyList()
    val rawKeys = buildRawQueueKeys(items)
    val validOrder = if (
        orderIndices.size == items.size &&
        orderIndices.all { it in items.indices } &&
        orderIndices.toSet().size == items.size
    ) {
        orderIndices
    } else {
        items.indices.toList()
    }
    return validOrder.map { rawIndex ->
        QueueDisplayEntry(
            key = rawKeys[rawIndex],
            item = items[rawIndex],
            rawIndex = rawIndex,
        )
    }
}

/**
 * 计算随机模式下把展示序 `fromDisplayIndex` 拖到 `toDisplayIndex` 后的新 ShuffleOrder 数组。
 */
internal fun reorderShuffleOrder(
    currentOrder: List<Int>,
    fromDisplayIndex: Int,
    toDisplayIndex: Int,
): IntArray? {
    if (currentOrder.isEmpty()) return null
    if (fromDisplayIndex !in currentOrder.indices || toDisplayIndex !in currentOrder.indices) return null
    if (fromDisplayIndex == toDisplayIndex) return null
    val mutable = currentOrder.toMutableList()
    val moved = mutable.removeAt(fromDisplayIndex)
    mutable.add(toDisplayIndex, moved)
    return mutable.toIntArray()
}

/**
 * 队列删歌/重排后修复「自动连播」分节起始 key：
 * 若原起始 key 仍在队列中则保留；若被移除，则向后寻找最近仍在队列中的自动连播条目。
 */
internal fun repairAutoplayStartKey(
    startKey: String?,
    previousKeys: List<String>,
    currentKeys: List<String>,
): String? {
    if (startKey == null) return null
    if (startKey in currentKeys) return startKey
    val previousIndex = previousKeys.indexOf(startKey)
    if (previousIndex < 0) return null
    val currentSet = currentKeys.toHashSet()
    for (i in (previousIndex + 1) until previousKeys.size) {
        val candidate = previousKeys[i]
        if (candidate in currentSet) return candidate
    }
    return null
}

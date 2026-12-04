package yos.music.player.code.utils.player

/**
 * 搜索结果「仅播放单曲」模式下的队列决策结果。
 *
 * 抽成纯 Kotlin 决策便于无 Android 依赖直接单测所有边界情况（空队、已在队、队尾、无效游标等）。
 */
internal sealed interface SinglePlayQueueAction {
    /** 当前队列为空：直接以该单曲建单曲队列并起播。 */
    data object PrepareSingle : SinglePlayQueueAction

    /** 目标歌曲已在当前队列的 [index] 处：直接跳转播放，不重复插入、不打乱原队列顺序。 */
    data class SeekExisting(val index: Int) : SinglePlayQueueAction

    /** 目标歌曲不在当前队列：插入到 [insertIndex]（当前播放曲之后）并立即跳转播放。 */
    data class InsertAndSeek(val insertIndex: Int) : SinglePlayQueueAction
}

/**
 * 根据当前队列 mediaId 列表与正在播放的下标，决定「仅加入当前列表并播放」的具体动作。
 */
internal fun resolveSinglePlayQueueAction(
    queueMediaIds: List<String?>,
    currentIndex: Int,
    targetMediaId: String?,
): SinglePlayQueueAction {
    if (queueMediaIds.isEmpty()) return SinglePlayQueueAction.PrepareSingle

    if (targetMediaId != null) {
        val existingIndex = queueMediaIds.indexOfFirst { it == targetMediaId }
        if (existingIndex >= 0) {
            return SinglePlayQueueAction.SeekExisting(existingIndex)
        }
    }

    val insertIndex = if (currentIndex in queueMediaIds.indices) {
        currentIndex + 1
    } else {
        queueMediaIds.size
    }
    return SinglePlayQueueAction.InsertAndSeek(insertIndex)
}

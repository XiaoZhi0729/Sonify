package yos.music.player.code.utils.lrc

/**
 * 本地歌词内存缓存：key = "音频路径@mtime|歌词路径@mtime(或embedded)"。
 *
 * 本地歌词每次切歌都要读同名 .ttml/.lrc 或音频内嵌标签（TagLib），是磁盘 IO + 解析；
 * 缓存完整 [LyricLoadCoordinator.Payload]（含 entries / otherSideForLines / TTML syncedLyrics），
 * 同一文件重复播放零 IO 且保留对唱与和声结构。访问序 LRU，上限 [MAX_ENTRIES]。
 */
internal object LocalLyricCache {
    private const val MAX_ENTRIES = 64

    private val map = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, LyricLoadCoordinator.Payload>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, LyricLoadCoordinator.Payload>
            ): Boolean = size > MAX_ENTRIES
        }
    )

    fun get(key: String): LyricLoadCoordinator.Payload? = map[key]

    fun put(key: String, payload: LyricLoadCoordinator.Payload) {
        map[key] = payload
    }
}

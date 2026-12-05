package yos.music.player.data.objects

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.tencent.mmkv.MMKV
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.repositories.KugouArtistBrief
import yos.music.player.data.repositories.KugouIpZone
import yos.music.player.data.repositories.KugouLyricSearchResult
import yos.music.player.data.repositories.KugouMvItem
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouPlaylistBrief
import yos.music.player.data.repositories.KugouSearchSong

/**
 * 搜索一级 Tab 的页面级状态 holder（进程生命周期）。
 *
 * 四 Tab 导航下切换一级页面会销毁页面 composition，本地 remember 状态随之丢弃
 * （saveState/restoreState 只恢复 NavBackStackEntry 与 rememberSaveable 层，
 * 普通 remember 不在其列）。参照项目既有内存 holder 模式（OnlinePlaylistObject
 * 页间传参 / recommendMusicList 跨 Tab 保存 Home 推荐），将搜索关键状态放 object，
 * 切 Tab 返回后原样恢复——只恢复已取得的数据，绝不重新请求 /search。
 *
 * 搜索历史走 MMKV 持久化（mutableDataSaverListStateOf，范式同 recentlyPlayed）：
 * 去重头插、上限 10 条，对齐上游 md3Music search_page.dart。
 */
/**
 * 搜索页三态视觉模式：
 * - [BROWSE]：大标题「搜索」+ 右上角设置圆钮 + 随列表滚的满宽搜索框 + 编辑精选专区双列大卡
 * - [INPUT]：大标题/设置圆钮淡出；搜索框下沉贴在键盘正上方；最近搜索/热搜/联想词在搜索框上方显示
 * - [RESULTS]：搜索框与 6 个分类胶囊固定吸顶；结果列表在下方滚动
 */
enum class SearchDisplayMode {
    BROWSE,
    INPUT,
    RESULTS
}

object SearchObject {
    /** 搜索类型（结果 Tab）：song / artist / album / special / lyric / mv。 */
    const val TYPE_SONG = "song"
    const val TYPE_ARTIST = "artist"
    const val TYPE_ALBUM = "album"
    const val TYPE_SPECIAL = "special"
    const val TYPE_LYRIC = "lyric"
    const val TYPE_MV = "mv"

    val searchText = mutableStateOf("")
    val results = mutableStateOf<List<KugouSearchSong>>(emptyList())
    // 与 results 同步的队列映射（占位符 URI，入队零网络请求）
    val queue = mutableStateOf<List<YosMediaItem>>(emptyList())
    // "idle" | "loading" | "empty" | "ok" | "error:<msg>"
    val status = mutableStateOf("idle")

    // ---------- 多类型搜索（Tab 切换不重搜：按类型缓存已取得结果） ----------

    /** 当前结果 Tab 类型。 */
    val currentType = mutableStateOf(TYPE_SONG)

    val albumResults = mutableStateOf<List<KugouNewAlbum>>(emptyList())
    val playlistResults = mutableStateOf<List<KugouPlaylistBrief>>(emptyList())
    val lyricResults = mutableStateOf<List<KugouLyricSearchResult>>(emptyList())
    // /search/artist 上游无分页参数，歌手结果一次性全量返回
    val artistResults = mutableStateOf<List<KugouArtistBrief>>(emptyList())
    val mvResults = mutableStateOf<List<KugouMvItem>>(emptyList())

    /** 各类型已搜到的总数（分页判断用；0=未知）。 */
    val songTotal = mutableStateOf(0)

    /** 各分页 Tab 的滚动分页状态（放 object 内与结果列表同生命周期，切二级页回来不丢页码）。 */
    val songNextPage = mutableIntStateOf(2)
    val songEndReached = mutableStateOf(false)
    val albumNextPage = mutableIntStateOf(2)
    val albumEndReached = mutableStateOf(false)
    val playlistNextPage = mutableIntStateOf(2)
    val playlistEndReached = mutableStateOf(false)
    val lyricNextPage = mutableIntStateOf(2)
    val lyricEndReached = mutableStateOf(false)
    val mvNextPage = mutableIntStateOf(2)
    val mvEndReached = mutableStateOf(false)

    // ---------- 空态区：搜索历史（MMKV 持久化）与热搜 ----------

    // gson 必须声明在 history 之前：history 的初始化器调用 loadHistoryFromDisk()
    // 用到它，object 属性按声明顺序初始化，后置声明在该时点还是 null（NPE 被吞成空列表）
    private val gson = Gson()
    private const val HISTORY_LIMIT = 10
    private const val HISTORY_KEY = "search_history_v1"

    /**
     * 搜索历史：去重头插、上限 10 条（写入入口在 [recordHistory]）。
     * 用 MMKV+Gson 手动持久化——data_saver 的 mutableDataSaverListStateOf 不支持
     * List<String> 落盘（convertListToString 对 String 抛 unsupportedType，实测崩溃）。
     */
    val history = mutableStateOf(loadHistoryFromDisk())

    /** 热搜词（进程内缓存，进搜索页时空态拉一次）。 */
    val hotWords = mutableStateOf<List<String>>(emptyList())

    /** 编辑精选专区列表（进程内缓存，搜索浏览态 2 列卡片网格）。 */
    val ipZones = mutableStateOf<List<KugouIpZone>>(emptyList())
    val ipZonesLoading = mutableStateOf(false)
    val ipZonesError = mutableStateOf<String?>(null)

    /** 浏览态列表滚动位置（进程内缓存，进出专区详情页时保持原位，保证缩回落点对齐）。 */
    var browseScrollIndex: Int = 0
    var browseScrollOffset: Int = 0

    /** 搜索联想词（输入防抖后刷新；空关键词清空）。 */
    val suggestions = mutableStateOf<List<String>>(emptyList())

    /** 最近一次实际执行搜索的关键词（判断联想区 vs 结果区的依据）。 */
    val lastSearched = mutableStateOf<String?>(null)

    /**
     * 搜索页当前所处的三态模式（进程内缓存，切 Tab 返回可恢复结果页）。
     */
    val displayMode = mutableStateOf(SearchDisplayMode.BROWSE)

    /** 最近一次测得的真实输入法高度（px），用于点击搜索框首帧预判下沉落点。 */
    var lastKnownImeHeightPx: Int = 0
    private val lastKnownImeHeightsByOrientation = HashMap<Int, Int>()

    fun getLastKnownImeHeightPx(orientation: Int): Int =
        lastKnownImeHeightsByOrientation[orientation] ?: lastKnownImeHeightPx

    fun updateLastKnownImeHeightPx(orientation: Int, heightPx: Int) {
        if (heightPx > 0) {
            lastKnownImeHeightsByOrientation[orientation] = heightPx
            lastKnownImeHeightPx = heightPx
        }
    }

    fun hasCachedResultsForFallback(): Boolean =
        results.value.isNotEmpty() ||
            artistResults.value.isNotEmpty() ||
            albumResults.value.isNotEmpty() ||
            playlistResults.value.isNotEmpty() ||
            lyricResults.value.isNotEmpty() ||
            mvResults.value.isNotEmpty() ||
            status.value == "empty"

    /**
     * 搜索是否处于「激活」态（与 [displayMode] 保持同步：非 [SearchDisplayMode.BROWSE] 即为 true）。
     */
    val searchActive = mutableStateOf(false)

    fun setDisplayMode(mode: SearchDisplayMode) {
        displayMode.value = mode
        searchActive.value = mode != SearchDisplayMode.BROWSE
    }

    private fun historyMmkv() = MMKV.mmkvWithID("yos_search")

    private fun loadHistoryFromDisk(): List<String> = runCatching {
        val raw = historyMmkv().decodeString(HISTORY_KEY) ?: return emptyList()
        gson.fromJson(raw, Array<String>::class.java).toList()
    }.getOrDefault(emptyList())

    /** 记录一次成功搜索：去重头插、上限 [HISTORY_LIMIT]，同步落盘。 */
    fun recordHistory(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return
        val next = listOf(trimmed) + history.value.filterNot { it.equals(trimmed, ignoreCase = true) }
        history.value = next.take(HISTORY_LIMIT)
        runCatching { historyMmkv().encode(HISTORY_KEY, gson.toJson(history.value)) }
    }

    fun clearHistory() {
        history.value = emptyList()
        runCatching { historyMmkv().removeValueForKey(HISTORY_KEY) }
    }

    /**
     * 删除单条历史。必须重新落盘——[clearHistory] 之外的写入口只有
     * [recordHistory]，不在这里 encode 的话删除只在内存生效，重启后复活。
     */
    fun removeHistory(index: Int) {
        if (index !in history.value.indices) return
        history.value = history.value.filterIndexed { i, _ -> i != index }
        runCatching {
            if (history.value.isEmpty()) {
                historyMmkv().removeValueForKey(HISTORY_KEY)
            } else {
                historyMmkv().encode(HISTORY_KEY, gson.toJson(history.value))
            }
        }
    }

    /** 切换结果类型；切回已搜过的类型不重置状态（由页面按缓存判断是否补拉）。 */
    fun switchType(type: String) {
        currentType.value = type
    }

    /** 一次全新搜索：清空全部类型缓存、分页游标与联想。 */
    fun resetForNewSearch() {
        results.value = emptyList()
        queue.value = emptyList()
        albumResults.value = emptyList()
        playlistResults.value = emptyList()
        lyricResults.value = emptyList()
        artistResults.value = emptyList()
        mvResults.value = emptyList()
        songTotal.value = 0
        songNextPage.intValue = 2
        songEndReached.value = false
        albumNextPage.intValue = 2
        albumEndReached.value = false
        playlistNextPage.intValue = 2
        playlistEndReached.value = false
        lyricNextPage.intValue = 2
        lyricEndReached.value = false
        mvNextPage.intValue = 2
        mvEndReached.value = false
        suggestions.value = emptyList()
        currentType.value = TYPE_SONG
    }
}

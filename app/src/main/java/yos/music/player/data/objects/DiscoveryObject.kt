package yos.music.player.data.objects

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import yos.music.player.data.repositories.KugouNewAlbum
import yos.music.player.data.repositories.KugouNewSong
import yos.music.player.data.repositories.KugouRank
import yos.music.player.data.repositories.KugouRecommendPlaylist
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.native.KugouApiService

internal enum class DiscoverySection(val authSensitive: Boolean = false) {
    VipRecommend,
    NicheTreasure,
    Rank,
    NewSongs,
    NewAlbums,
    Playlists,
    Everyday(authSensitive = true)
}

/**
 * 纯逻辑的板块刷新策略（无 Compose / Android 依赖，供 JVM 单测直接验证）：
 * - 每个板块独立记录成功时间，避免「排行榜成功却把失败/空的每日推荐一起锁死 60 秒」；
 * - 失败态（error:*）与未拉取态（idle）永远放行，不进 60 秒冷却；
 * - 个性化板块（每日推荐）同时追踪 authVersion 与自然日 dayKey，登录态切换或跨天后立即失效重拉；
 * - 每日推荐若返回 empty（但未成功拿到歌），只做短冷却（15s），不锁死 60 秒。
 */
internal class DiscoveryRefreshPolicy(
    private val emptyRetryIntervalMs: Long = 15_000L
) {
    private data class Record(
        var lastAttemptAtMillis: Long = 0L,
        var lastSuccessAtMillis: Long = 0L,
        var lastAttemptAuthVersion: Long = -1L,
        var lastSuccessAuthVersion: Long = -1L,
        var lastSuccessDayKey: Int = -1
    )

    private val records = DiscoverySection.entries.associateWith { Record() }
    private var lastObservedAuthVersion: Long = -1L

    @Synchronized
    fun markAttempt(section: DiscoverySection, authVersion: Long, nowMs: Long) {
        val r = records.getValue(section)
        r.lastAttemptAtMillis = nowMs
        r.lastAttemptAuthVersion = authVersion
        if (lastObservedAuthVersion == -1L) {
            lastObservedAuthVersion = authVersion
        }
    }

    @Synchronized
    fun markOutcome(
        section: DiscoverySection,
        hasData: Boolean,
        succeeded: Boolean,
        authVersion: Long,
        nowMs: Long,
        dayKey: Int
    ) {
        val r = records.getValue(section)
        r.lastAttemptAtMillis = nowMs
        r.lastAttemptAuthVersion = authVersion
        if (succeeded && hasData) {
            r.lastSuccessAtMillis = nowMs
            r.lastSuccessAuthVersion = authVersion
            r.lastSuccessDayKey = dayKey
        }
    }

    @Synchronized
    fun shouldRefresh(
        section: DiscoverySection,
        status: String,
        hasData: Boolean,
        authVersion: Long,
        nowMs: Long,
        dayKey: Int,
        minIntervalMs: Long = 60_000L
    ): Boolean {
        if (status == "idle" || status.startsWith("error:")) return true
        val r = records.getValue(section)
        if (section.authSensitive) {
            if (r.lastAttemptAuthVersion != -1L && r.lastAttemptAuthVersion != authVersion) return true
            if (hasData && r.lastSuccessAuthVersion != authVersion) return true
            if (r.lastSuccessDayKey != -1 && r.lastSuccessDayKey != dayKey) return true
        }
        if (!hasData) {
            if (r.lastAttemptAtMillis == 0L) return true
            val cooldown = if (section == DiscoverySection.Everyday) {
                minOf(minIntervalMs, emptyRetryIntervalMs)
            } else {
                minIntervalMs
            }
            return nowMs - r.lastAttemptAtMillis >= cooldown
        }
        if (r.lastSuccessAtMillis == 0L) return true
        return nowMs - r.lastSuccessAtMillis >= minIntervalMs
    }

    /** 返回 true 表示之前已有板块按旧账号拉取过，需要重置个性化板块状态并重拉。 */
    @Synchronized
    fun onAuthChanged(newAuthVersion: Long): Boolean {
        val hadActivity = records.values.any { it.lastAttemptAtMillis > 0L || it.lastSuccessAtMillis > 0L }
        val prev = lastObservedAuthVersion
        lastObservedAuthVersion = newAuthVersion
        if (!hadActivity || prev == newAuthVersion) return false
        records.forEach { (section, r) ->
            if (section.authSensitive) {
                r.lastAttemptAtMillis = 0L
                r.lastSuccessAtMillis = 0L
                r.lastAttemptAuthVersion = -1L
                r.lastSuccessAuthVersion = -1L
                r.lastSuccessDayKey = -1
            }
        }
        return true
    }
}

/**
 * 新发现一级 Tab 的页面级状态 holder（SearchObject 同款模式）。
 *
 * 切换一级 Tab 会销毁页面 composition，本地 remember 状态丢失；
 * 排行榜/新歌/新专辑/精选歌单列表与状态放 object，切 Tab 返回后原样恢复，不重新请求接口。
 *
 * 加载职责也收在这里（不再散落在页面里）：
 *  - **单飞**：每个板块一个 [Job]，重复调用复用同一请求，取代页面里
 *    `if (status == "loading") return` 的竞态写法；
 *  - **不随页面取消**：请求跑在进程级 IO scope，切 Tab 不再把请求掐死
 *    （历史表现：切走再回来状态卡 loading，靠页面里的"自愈"补丁兜）；
 *  - **启动即预加载**：[ensureFresh] 由 Application 在冷启动时调用，页面组合时数据
 *    往往已在路上甚至已到，骨架只闪一下。
 *
 * 刻意**不做**磁盘快照：每次启动都从空态开始，让骨架屏如实反映"这次真的在联网"。
 * 上一次的内容如果直接顶上来，用户会误以为数据是新的，还要手动刷新才知道有没有更新。
 */
@Stable
object DiscoveryObject {
    @Stable
    val rankList = mutableStateOf<List<KugouRank>>(emptyList())

    @Stable
    val newSongs = mutableStateOf<List<KugouNewSong>>(emptyList())

    @Stable
    val newAlbums = mutableStateOf<List<KugouNewAlbum>>(emptyList())

    @Stable
    val recommendPlaylists = mutableStateOf<List<KugouRecommendPlaylist>>(emptyList())

    @Stable
    val everydayRecommendSongs = mutableStateOf<List<KugouNewSong>>(emptyList())

    @Stable
    val vipRecommendSongs = mutableStateOf<List<KugouNewSong>>(emptyList())

    @Stable
    val nicheTreasureSongs = mutableStateOf<List<KugouNewSong>>(emptyList())

    /** Successful detail totals keyed by global collection id; values may legitimately be zero. */
    @Stable
    val recommendPlaylistSongCounts = mutableStateMapOf<String, Int>()

    /** IDs whose detail count request is currently in flight. */
    @Stable
    val recommendPlaylistSongCountRequests = mutableStateMapOf<String, Boolean>()

    // "idle" | "loading" | "empty" | "ok" | "error:<msg>"
    @Stable
    val status = mutableStateOf("idle")

    @Stable
    val newSongsStatus = mutableStateOf("idle")

    @Stable
    val newAlbumsStatus = mutableStateOf("idle")

    @Stable
    val recommendPlaylistsStatus = mutableStateOf("idle")

    @Stable
    val everydayRecommendSongsStatus = mutableStateOf("idle")

    @Stable
    val vipRecommendSongsStatus = mutableStateOf("idle")

    @Stable
    val nicheTreasureSongsStatus = mutableStateOf("idle")

    // ---------- 加载器 ----------

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<DiscoverySection, Job>()
    private val sectionGenerations = LongArray(DiscoverySection.entries.size)
    private val refreshPolicy = DiscoveryRefreshPolicy()

    private fun currentDayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 10_000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    private data class SectionEntry<T>(
        val section: DiscoverySection,
        val state: androidx.compose.runtime.MutableState<List<T>>,
        val statusState: androidx.compose.runtime.MutableState<String>,
        val fetcher: suspend () -> Result<List<T>>
    )

    private val entries: List<SectionEntry<*>> = listOf(
        SectionEntry(DiscoverySection.VipRecommend, vipRecommendSongs, vipRecommendSongsStatus) { KugouRepository.getVipRecommendSongs() },
        SectionEntry(DiscoverySection.NicheTreasure, nicheTreasureSongs, nicheTreasureSongsStatus) { KugouRepository.getNicheTreasureSongs() },
        SectionEntry(DiscoverySection.Rank, rankList, status) { KugouRepository.getRankList() },
        SectionEntry(DiscoverySection.NewSongs, newSongs, newSongsStatus) { KugouRepository.getTopSongs() },
        SectionEntry(DiscoverySection.NewAlbums, newAlbums, newAlbumsStatus) { KugouRepository.getTopAlbums() },
        SectionEntry(DiscoverySection.Playlists, recommendPlaylists, recommendPlaylistsStatus) { KugouRepository.getRecommendPlaylists() },
        SectionEntry(DiscoverySection.Everyday, everydayRecommendSongs, everydayRecommendSongsStatus) { KugouRepository.getEverydayRecommendSongs() }
    )

    /** 冷启动 / 回到主页时的刷新入口：按板块独立判定是否需要拉取，失败/未就绪板块不进 60s 冷却。 */
    fun ensureFresh(minIntervalMs: Long = 60_000L) {
        val nowMs = System.currentTimeMillis()
        val authVersion = KugouApiService.authVersion()
        val dayKey = currentDayKey()
        for (entry in entries) {
            if (refreshPolicy.shouldRefresh(
                    section = entry.section,
                    status = entry.statusState.value,
                    hasData = entry.state.value.isNotEmpty(),
                    authVersion = authVersion,
                    nowMs = nowMs,
                    dayKey = dayKey,
                    minIntervalMs = minIntervalMs
                )
            ) {
                triggerEntry(entry)
            }
        }
    }

    /** 登录/切换账号/退出登录时调用：作废旧账号的每日推荐并立即按新账号重拉。 */
    fun onAuthChanged(newAuthVersion: Long = KugouApiService.authVersion()) {
        if (!refreshPolicy.onAuthChanged(newAuthVersion)) return
        everydayRecommendSongs.value = emptyList()
        everydayRecommendSongsStatus.value = "loading"
        loadEverydayRecommendSongs(forceRestart = true)
    }

    /** 详情页直连拉取成功时回填首页/资料库状态，避免首页仍停在失败/空态。 */
    fun syncEverydayRecommendFromDetail(songs: List<KugouNewSong>) {
        if (songs.isEmpty()) return
        val authVersion = KugouApiService.authVersion()
        everydayRecommendSongs.value = songs
        everydayRecommendSongsStatus.value = "ok"
        refreshPolicy.markOutcome(
            section = DiscoverySection.Everyday,
            hasData = true,
            succeeded = true,
            authVersion = authVersion,
            nowMs = System.currentTimeMillis(),
            dayKey = currentDayKey()
        )
    }

    /** 精选歌单详情页首屏拉取或下拉刷新成功时回填首页第 1 页状态。 */
    fun syncRecommendPlaylistsFromDetail(playlists: List<KugouRecommendPlaylist>) {
        if (playlists.isEmpty()) return
        val authVersion = KugouApiService.authVersion()
        recommendPlaylists.value = playlists
        recommendPlaylistsStatus.value = "ok"
        refreshPolicy.markOutcome(
            section = DiscoverySection.Playlists,
            hasData = true,
            succeeded = true,
            authVersion = authVersion,
            nowMs = System.currentTimeMillis(),
            dayKey = currentDayKey()
        )
    }

    /** 七个在线板块并行拉取；已在跑的板块复用现有请求。 */
    fun refreshAll() {
        entries.forEach { triggerEntry(it) }
    }

    private fun <T> triggerEntry(entry: SectionEntry<T>, forceRestart: Boolean = false) {
        loadSection(entry.section, entry.state, entry.statusState, forceRestart, entry.fetcher)
    }

    private fun <T> loadSection(
        section: DiscoverySection,
        state: androidx.compose.runtime.MutableState<List<T>>,
        statusState: androidx.compose.runtime.MutableState<String>,
        forceRestart: Boolean = false,
        fetcher: suspend () -> Result<List<T>>
    ) {
        statusState.value = "loading"
        launch(section, forceRestart = forceRestart) { gen ->
            val requestAuthVersion = KugouApiService.authVersion()
            fetcher()
                .onSuccess { list ->
                    if (!isCurrentGeneration(section, gen)) return@onSuccess
                    if (section.authSensitive && KugouApiService.authVersion() != requestAuthVersion) return@onSuccess
                    state.value = list
                    statusState.value = if (list.isEmpty()) "empty" else "ok"
                    refreshPolicy.markOutcome(section, list.isNotEmpty(), true, requestAuthVersion, System.currentTimeMillis(), currentDayKey())
                }
                .onFailure { e ->
                    if (!isCurrentGeneration(section, gen)) return@onFailure
                    if (section.authSensitive && KugouApiService.authVersion() != requestAuthVersion) return@onFailure
                    statusState.value = "error:${e.message}"
                    refreshPolicy.markOutcome(section, state.value.isNotEmpty(), false, requestAuthVersion, System.currentTimeMillis(), currentDayKey())
                }
        }
    }

    private fun launch(
        section: DiscoverySection,
        forceRestart: Boolean = false,
        block: suspend (generation: Long) -> Unit
    ) {
        synchronized(jobs) {
            // 单飞：同一个板块的并发调用合并成一次请求（除非鉴权变更强制重启）。
            val existing = jobs[section]
            if (existing?.isActive == true) {
                if (!forceRestart) return
                existing.cancel()
            }
            val gen = ++sectionGenerations[section.ordinal]
            val authVersion = KugouApiService.authVersion()
            refreshPolicy.markAttempt(section, authVersion, System.currentTimeMillis())
            lateinit var started: Job
            started = scope.launch {
                try {
                    block(gen)
                } finally {
                    synchronized(jobs) {
                        if (jobs[section] === started) jobs.remove(section)
                    }
                }
            }
            jobs[section] = started
        }
    }

    private fun isCurrentGeneration(section: DiscoverySection, gen: Long): Boolean =
        synchronized(jobs) { sectionGenerations[section.ordinal] == gen }

    /**
     * 状态必须**在调用线程同步**置为 loading（不能挪进协程）：
     * 下拉刷新在设置 refreshing=true 后立刻用 [allSettled] 判断是否收起，
     * 若 loading 晚一拍才写，指示器会被瞬间判定为"已完成"而不显示。
     */
    fun loadRank() = loadSection(DiscoverySection.Rank, rankList, status) { KugouRepository.getRankList() }

    fun loadNewSongs() = loadSection(DiscoverySection.NewSongs, newSongs, newSongsStatus) { KugouRepository.getTopSongs() }

    fun loadNewAlbums() = loadSection(DiscoverySection.NewAlbums, newAlbums, newAlbumsStatus) { KugouRepository.getTopAlbums() }

    fun loadRecommendPlaylists() = loadSection(DiscoverySection.Playlists, recommendPlaylists, recommendPlaylistsStatus) { KugouRepository.getRecommendPlaylists() }

    fun loadEverydayRecommendSongs(forceRestart: Boolean = false) =
        loadSection(DiscoverySection.Everyday, everydayRecommendSongs, everydayRecommendSongsStatus, forceRestart) {
            KugouRepository.getEverydayRecommendSongs()
        }

    fun loadVipRecommendSongs() = loadSection(DiscoverySection.VipRecommend, vipRecommendSongs, vipRecommendSongsStatus) { KugouRepository.getVipRecommendSongs() }

    fun loadNicheTreasureSongs() = loadSection(DiscoverySection.NicheTreasure, nicheTreasureSongs, nicheTreasureSongsStatus) { KugouRepository.getNicheTreasureSongs() }

    /** 所有板块都不在加载中（下拉刷新收起指示器的判据）。 */
    fun allSettled(): Boolean =
        status.value != "loading" &&
            newSongsStatus.value != "loading" &&
            newAlbumsStatus.value != "loading" &&
            recommendPlaylistsStatus.value != "loading" &&
            everydayRecommendSongsStatus.value != "loading" &&
            vipRecommendSongsStatus.value != "loading" &&
            nicheTreasureSongsStatus.value != "loading"
}

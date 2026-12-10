package yos.music.player.data.listentogether

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.objects.KugouAccountState
import yos.music.player.data.objects.KugouProfileState
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.data.repositories.KugouSearchSong
import yos.music.player.native.KugouApiService
import kotlin.math.abs

private const val TAG = "ListenTogether"

/** 入房前播放器现场快照（退房后自动恢复）。 */
data class PreRoomPlaybackSnapshot(
    val currentSong: YosMediaItem,
    val queue: List<YosMediaItem>,
    val positionMs: Long,
    val playing: Boolean,
    val shuffleModeEnabled: Boolean,
    val repeatMode: Int,
)

/** 听众在房外点播其他曲目时的确认请求。 */
data class GuestPlayPromptRequest(
    val id: Long,
    val title: String,
    val artist: String,
    val orderableSong: RoomSong?,
    val onConfirmLeaveAndPlay: () -> Unit,
)

/** 房间预览结果（点击卡片先校验存活并拉取详情/成员）。 */
sealed class RoomPreviewResult {
    data class Alive(
        val brief: MusicRoomBrief,
        val members: List<RoomMember>,
    ) : RoomPreviewResult()

    data object Dissolved : RoomPreviewResult()
    data class Error(val message: String) : RoomPreviewResult()
}

/** 播放器适配端口：隔离 Media3 细节，统一由 ListenTogetherPlayerAdapter 实现。 */
interface ListenTogetherPlayerPort {
    fun currentMediaItem(): YosMediaItem?
    fun currentQueue(): List<YosMediaItem>
    fun platformIsPlaying(): Boolean
    fun platformPositionMs(): Long
    fun isPlaybackReady(): Boolean
    fun hasPlaybackError(): Boolean
    fun playModeForRoom(): Int
    fun capturePlaybackSnapshot(): PreRoomPlaybackSnapshot?
    suspend fun restorePlaybackSnapshot(snapshot: PreRoomPlaybackSnapshot)
    suspend fun playRoomMediaItem(item: YosMediaItem)
    suspend fun pauseFromRoom()
    suspend fun resumeFromRoom()
    suspend fun seekFromRoom(positionMs: Long)
    fun patchCurrentSongMetadata(song: RoomSong)
    fun patchRecentSongMetadata(song: RoomSong) {}
}

/** 从 YosMediaItem 提取房间曲目身份（仅在线曲目可上报，本地曲目 hash 为空）。 */
fun YosMediaItem.toRoomSong(): RoomSong {
    val id = mediaId.orEmpty()
    if (!id.startsWith("kugou-online-")) {
        return RoomSong(
            hash = "",
            name = title.orEmpty(),
            singer = artists.orEmpty(),
            durationSeconds = (duration / 1000L).toInt().coerceAtLeast(0),
            coverUrl = thumb?.toString().orEmpty(),
        )
    }
    val hash = id.removePrefix("kugou-online-").lowercase()
    val identity = KugouRepository.songIdentityFor(hash)
    val mixId = identity?.mixsongId?.takeIf { it > 0L }?.toString().orEmpty()
    val albumIdStr = identity?.albumId?.takeIf { it > 0L }?.toString()
        ?: albumId?.takeIf { it > 0L }?.toString().orEmpty()
    return RoomSong(
        hash = hash,
        originalHash = "",
        mixSongId = mixId,
        name = title.orEmpty(),
        singer = artists.orEmpty(),
        durationSeconds = (duration / 1000L).toInt().coerceAtLeast(0),
        coverUrl = thumb?.toString().orEmpty(),
        artistId = artistId?.takeIf { it > 0L }?.toString().orEmpty(),
        albumId = albumIdStr,
    )
}

/** 从搜索结果转为 RoomSong（选歌器/点歌用）。 */
fun KugouSearchSong.toRoomSong(): RoomSong = RoomSong(
    hash = hash.lowercase(),
    originalHash = "",
    mixSongId = mid.ifBlank {
        KugouRepository.songIdentityFor(hash)?.mixsongId?.takeIf { it > 0L }?.toString().orEmpty()
    },
    name = name,
    singer = author,
    durationSeconds = (duration / 1000L).toInt().coerceAtLeast(0),
    coverUrl = normalizeListenCoverUrl(artworkUrl),
    albumId = albumId.takeIf { it > 0L }?.toString().orEmpty(),
)

/** 把 RoomSong 转为播放器可播的 YosMediaItem（authorizedUrl 非空时直链，否则回落占位 URI）。 */
fun RoomSong.toPlayableYosMediaItem(authorizedUrl: String = ""): YosMediaItem {
    val normalizedHash = hash.lowercase()
    val mixLong = mixSongId.toLongOrNull() ?: 0L
    val albumLong = albumId.toLongOrNull() ?: 0L
    if (normalizedHash.isNotEmpty() && (mixLong > 0L || albumLong > 0L)) {
        KugouRepository.registerSongIdentity(normalizedHash, albumLong, mixLong, 0L)
    }
    val playUri = if (authorizedUrl.isNotBlank()) {
        Uri.parse(authorizedUrl)
    } else {
        KugouRepository.placeholderUri(normalizedHash)
    }
    val normalizedCover = normalizeListenCoverUrl(coverUrl)
    return YosMediaItem(
        uri = playUri,
        mediaId = "kugou-online-$normalizedHash",
        mimeType = "audio/mpeg",
        title = displayName,
        writer = null,
        compilation = null,
        composer = null,
        artists = displaySinger,
        album = null,
        albumArtists = null,
        thumb = normalizedCover.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
        trackNumber = null,
        discNumber = null,
        genre = null,
        recordingDay = null,
        recordingMonth = null,
        recordingYear = null,
        releaseYear = null,
        artistId = artistId.toLongOrNull(),
        albumId = albumLong.takeIf { it > 0L },
        genreId = null,
        author = displaySinger,
        addDate = null,
        duration = durationSeconds * 1000L,
        modifiedDate = null,
        cdTrackNumber = null,
    )
}

/** 从播放器当前队列挑出可上报给众乐房的在线歌曲（去重、最多 limit 首）。 */
fun roomAudiosFromQueue(queue: List<YosMediaItem>, limit: Int = 30): List<RoomSong> {
    val result = ArrayList<RoomSong>()
    val seen = HashSet<String>()
    for (item in queue) {
        if (result.size >= limit) break
        val rs = item.toRoomSong()
        if (rs.hash.isEmpty()) continue
        if (!seen.add(rs.hash.lowercase())) continue
        result.add(rs)
    }
    return result
}

/** 用播放器当前状态构造 progress_info（建房初始化/房主加歌随请求上报）。 */
fun buildRoomProgressInfo(player: ListenTogetherPlayerPort): Map<String, Any>? {
    val current = player.currentMediaItem() ?: return null
    val rs = current.toRoomSong()
    if (rs.hash.isEmpty()) return null
    return linkedMapOf(
        "hash" to rs.hash,
        "album_audio_id" to rs.mixSongId,
        "progress" to (player.platformPositionMs() / 1000L).coerceAtLeast(0L).toInt(),
        "pause" to if (player.platformIsPlaying()) 1 else 2,
        "play_mode" to player.playModeForRoom().toString(),
    )
}

// ===========================================================================
// 全局一起听状态管理器（对齐 DiscoveryObject / PersonalFmObject 单例范式）
// ===========================================================================

@Stable
object ListenTogetherObject {

    private const val MMKV_ID = "yos_listen_together"
    private const val KEY_DISSOLVED = "dissolved_room_ids_v1"
    private const val DISSOLVED_LIMIT = 200

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var api: ListenTogetherApi = KugouListenTogetherApi()
    private var playerPort: ListenTogetherPlayerPort? = null

    private val mmkv: MMKV? by lazy {
        runCatching { MMKV.mmkvWithID(MMKV_ID) }.getOrNull()
    }

    // ---- 广场状态 ----
    var rawRooms by mutableStateOf<List<MusicRoomBrief>>(emptyList())
        private set
    var loadingSquare by mutableStateOf(false)
        private set
    var refreshingSquare by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var squareError by mutableStateOf<String?>(null)
        private set
    var hasMore by mutableStateOf(true)
        private set
    private var currentPage = 1
    private var squareLoadJob: Job? = null
    private var squareRequestSeq = 0L

    private var dissolvedSet by mutableStateOf(loadDissolvedRooms())

    /** 广场展示列表：剔除已解散房间及 0 人空房（我的房间保留 0 人房以便房主回房）。 */
    val rooms: List<MusicRoomBrief>
        get() = rawRooms.filter { it.roomId !in dissolvedSet && it.memberCount > 0 }

    // ---- 我的房间状态 ----
    var myRooms by mutableStateOf<List<MusicRoomBrief>>(emptyList())
        private set
    var loadingMyRooms by mutableStateOf(false)
        private set
    var refreshingMyRooms by mutableStateOf(false)
        private set
    var myRoomsError by mutableStateOf<String?>(null)
        private set
    private val historyBriefs = LinkedHashMap<String, MusicRoomBrief>()
    private var myRoomsLoadJob: Job? = null
    private var myRoomsRequestSeq = 0L

    // ---- 当前会话 ----
    var activeSession by mutableStateOf<RoomSession?>(null)
        private set
    var sessionTick by mutableLongStateOf(0L)
        private set

    // ---- 听众切歌确认弹窗 ----
    var pendingGuestPlayPrompt by mutableStateOf<GuestPlayPromptRequest?>(null)
        private set

    // ---- 全局轻提示（MainActivity 消费后弹 MochiToast）----
    var toastEvent by mutableStateOf<Pair<Long, String>?>(null)
        private set
    private var toastSeq = 0L

    // ---- 原生播放页接管：展开 NowPlaying / 弹出房间控制中心面板 ----
    var openPlayerEvent by mutableStateOf<Pair<Long, Boolean>?>(null)
        private set
    private var openPlayerSeq = 0L

    var showRoomHubSheet by mutableStateOf(false)
        private set

    var showCreateRoomSheet by mutableStateOf(false)
        private set

    var showJoinRoomSheet by mutableStateOf(false)
        private set

    var pendingPreviewRoom by mutableStateOf<MusicRoomBrief?>(null)
        private set

    fun openCreateRoomSheet() {
        showCreateRoomSheet = true
    }

    fun closeCreateRoomSheet() {
        showCreateRoomSheet = false
    }

    fun openJoinRoomSheet() {
        showJoinRoomSheet = true
    }

    fun closeJoinRoomSheet() {
        showJoinRoomSheet = false
    }

    fun requestRoomPreview(room: MusicRoomBrief) {
        pendingPreviewRoom = room
    }

    fun dismissRoomPreview() {
        pendingPreviewRoom = null
    }

    fun requestOpenPlayer(openHub: Boolean = false) {
        scope.launch {
            openPlayerSeq += 1L
            openPlayerEvent = openPlayerSeq to openHub
        }
    }

    fun openRoomHub() {
        if (inRoom) showRoomHubSheet = true
    }

    fun closeRoomHub() {
        showRoomHubSheet = false
    }

    // ---- 入房前播放快照 & 退房后台恢复任务 ----
    private var playbackBeforeRoom: PreRoomPlaybackSnapshot? = null
    private var pendingRestoreJob: Job? = null
    private var restoredOnLaunch = false

    val inRoom: Boolean
        get() = activeSession?.let { !it.closed } == true

    val isOwner: Boolean
        get() = activeSession?.let { !it.closed && it.isOwner } == true

    val followingAsGuest: Boolean
        get() = activeSession?.let { !it.closed && !it.isOwner && !it.playbackDetached } == true

    fun attachPlayer(port: ListenTogetherPlayerPort) {
        playerPort = port
    }

    fun emitToast(message: String) {
        if (message.isBlank()) return
        scope.launch {
            toastSeq += 1L
            toastEvent = toastSeq to message
        }
    }

    fun consumeGuestPlayPrompt() {
        pendingGuestPlayPrompt = null
    }

    fun showGuestPlayPrompt(
        title: String,
        artist: String,
        orderableSong: RoomSong?,
        onConfirmLeaveAndPlay: () -> Unit,
    ) {
        pendingGuestPlayPrompt = GuestPlayPromptRequest(
            id = System.nanoTime(),
            title = title.ifBlank { UNKNOWN_ROOM_SONG_TITLE },
            artist = artist.ifBlank { UNKNOWN_ROOM_ARTIST_NAME },
            orderableSong = orderableSong?.takeIf { it.hash.isNotEmpty() },
            onConfirmLeaveAndPlay = onConfirmLeaveAndPlay,
        )
    }

    fun isKnownDissolved(roomId: String): Boolean = roomId in dissolvedSet

    fun rememberDissolved(roomId: String) {
        if (roomId.isBlank() || roomId in dissolvedSet) return
        val next = LinkedHashSet(dissolvedSet)
        next.add(roomId)
        while (next.size > DISSOLVED_LIMIT) {
            next.remove(next.first())
        }
        dissolvedSet = next
        myRooms = myRooms.filterNot { it.roomId == roomId }
        historyBriefs.remove(roomId)
        runCatching { mmkv?.encode(KEY_DISSOLVED, next.joinToString(",")) }
    }

    private fun loadDissolvedRooms(): Set<String> = runCatching {
        val raw = mmkv?.decodeString(KEY_DISSOLVED).orEmpty()
        if (raw.isBlank()) emptySet() else raw.split(',').filter { it.isNotBlank() }.toCollection(LinkedHashSet())
    }.getOrDefault(emptySet())

    /** 懒加载广场（资料库大卡与广场页共用，避免重复发请求）。 */
    fun ensureSquareLoaded() {
        if (rooms.isNotEmpty() || loadingSquare) return
        scope.launch { loadSquare(refresh = true, manual = false) }
    }

    /**
     * 加载广场列表（优先概念版广场，无有效活房时回落推荐列表）。
     * - [refresh] = true 时抢占取消旧请求（不再因后台翻页而被吞掉点击）；
     * - 自动过滤 `memberCount <= 0` 的无人空房，同时用上游原始条数判定 `hasMore`。
     */
    suspend fun loadSquare(refresh: Boolean = true, manual: Boolean = false) {
        if (!refresh && (loadingSquare || loadingMore || !hasMore)) return
        if (refresh) {
            squareLoadJob?.cancel()
        }
        val seq = ++squareRequestSeq
        val startedAt = System.currentTimeMillis()
        loadingSquare = true
        refreshingSquare = refresh && manual
        loadingMore = !refresh
        if (refresh) {
            currentPage = 1
            hasMore = true
        }
        squareError = null

        val job = scope.launch {
            try {
                val targetPage = currentPage
                val (rawCount, parsed) = withContext(Dispatchers.IO) {
                    var payload = api.gentingSquare(page = targetPage, pageSize = 20)
                    var list = if (payload == null) emptyList() else extractList(payload)
                    var active = list.map { MusicRoomBrief.fromJson(it) }
                        .filter { it.roomId.isNotEmpty() && !it.closed && it.memberCount > 0 }
                    if (active.isEmpty() && targetPage == 1) {
                        payload = api.recommendRooms(page = targetPage, pageSize = 20)
                        list = if (payload == null) emptyList() else extractList(payload)
                        active = list.map { MusicRoomBrief.fromJson(it) }
                            .filter { it.roomId.isNotEmpty() && !it.closed && it.memberCount > 0 }
                    }
                    list.size to active
                }
                if (manual) {
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 280L) delay(280L - elapsed)
                }
                if (seq != squareRequestSeq) return@launch
                if (refresh) {
                    rawRooms = parsed
                } else {
                    val seen = rawRooms.map { it.roomId }.toHashSet()
                    rawRooms = rawRooms + parsed.filterNot { it.roomId in seen }
                }
                hasMore = rawCount >= 20
                currentPage += 1
                if (rooms.isEmpty()) {
                    squareError = "暂无可用房间，可以自己创建一个新房间"
                }
            } catch (e: ListenTogetherApiError) {
                if (seq != squareRequestSeq) return@launch
                val msg = listenTogetherErrorText(e)
                if (refresh && rawRooms.isNotEmpty()) {
                    emitToast(msg)
                } else {
                    if (refresh) rawRooms = emptyList()
                    squareError = msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seq != squareRequestSeq) return@launch
                Log.w(TAG, "loadSquare failed: ${e.message}")
                if (refresh && rawRooms.isNotEmpty()) {
                    emitToast("刷新失败，请稍后重试")
                } else {
                    if (refresh) rawRooms = emptyList()
                    squareError = "广场加载失败，请稍后重试"
                }
            } finally {
                if (seq == squareRequestSeq) {
                    loadingSquare = false
                    refreshingSquare = false
                    loadingMore = false
                }
            }
        }
        squareLoadJob = job
        job.join()
    }

    /** 加载「我的房间」（created_rooms > roomDetail > history 三源合并 + 活动会话兜底）。 */
    suspend fun loadMyRooms(manual: Boolean = false) {
        val selfUserId = KugouAccountState.userid.orEmpty()
        if (selfUserId.isEmpty()) return
        if (!manual && loadingMyRooms) return
        if (manual) {
            myRoomsLoadJob?.cancel()
        }
        val seq = ++myRoomsRequestSeq
        val startedAt = System.currentTimeMillis()
        loadingMyRooms = true
        refreshingMyRooms = manual
        myRoomsError = null

        val job = scope.launch {
            try {
                val merged = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val createdDef = async { runCatching { api.createdRooms() }.getOrNull() }
                        val historyDef = async { runCatching { api.roomHistory() }.getOrNull() }
                        val statusDef = async { runCatching { api.roomStatus() }.getOrNull() }

                        val createdBriefs = createdDef.await()?.let { extractList(it) }
                            .orEmpty()
                            .map { MusicRoomBrief.fromJson(it) }
                            .filter { it.roomId.isNotEmpty() }

                        val candidates = ArrayList<String>()
                        fun addCandidate(id: String) {
                            if (id.isNotEmpty() && id !in candidates) candidates.add(id)
                        }

                        historyDef.await()?.let { payload ->
                            for (raw in extractList(payload)) {
                                val brief = MusicRoomBrief.fromJson(raw)
                                if (brief.roomId.isEmpty()) continue
                                historyBriefs.putIfAbsent(brief.roomId, brief)
                                addCandidate(brief.roomId)
                            }
                        }
                        for (b in createdBriefs) {
                            historyBriefs.putIfAbsent(b.roomId, b)
                            addCandidate(b.roomId)
                        }
                        statusDef.await()?.let { addCandidate(extractRoomId(it)) }
                        activeSession?.takeIf { !it.closed }?.let { addCandidate(it.roomId) }

                        val details = candidates.take(20).map { id ->
                            async {
                                try {
                                    val detailPayload = api.roomDetail(id)
                                    val list = if (detailPayload == null) emptyList() else extractList(detailPayload)
                                    if (list.isEmpty()) return@async historyBriefs[id]
                                    val brief = mergeRoomBriefPreferRicher(
                                        primary = MusicRoomBrief.fromJson(list.first()),
                                        fallback = historyBriefs[id],
                                    )
                                    if (brief.closed) {
                                        withContext(Dispatchers.Main) { rememberDissolved(id) }
                                        null
                                    } else {
                                        brief
                                    }
                                } catch (e: ListenTogetherApiError) {
                                    if (isDissolvedRoomError(e)) {
                                        withContext(Dispatchers.Main) { rememberDissolved(id) }
                                        null
                                    } else {
                                        historyBriefs[id]
                                    }
                                } catch (_: Exception) {
                                    historyBriefs[id]
                                }
                            }
                        }.awaitAll().filterNotNull()

                        mergeMyRooms(
                            created = createdBriefs,
                            detailed = details,
                            history = historyBriefs.values.toList(),
                            selfUserId = selfUserId,
                        )
                    }
                }
                if (manual) {
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (elapsed < 280L) delay(280L - elapsed)
                }
                if (seq != myRoomsRequestSeq) return@launch
                val resultList = merged.toMutableList()
                val session = activeSession
                if (session != null && !session.closed) {
                    val existingIdx = resultList.indexOfFirst { it.roomId == session.roomId }
                    val fallbackBrief = (if (existingIdx >= 0) resultList.removeAt(existingIdx) else null)
                        ?: rooms.firstOrNull { it.roomId == session.roomId }
                        ?: historyBriefs[session.roomId]
                    resultList.add(0, session.toRoomBrief(fallback = fallbackBrief))
                }
                myRooms = resultList.filterNot { it.roomId in dissolvedSet }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seq != myRoomsRequestSeq) return@launch
                Log.w(TAG, "loadMyRooms failed: ${e.message}")
                if (manual && myRooms.isNotEmpty()) {
                    emitToast("刷新失败，请稍后重试")
                } else {
                    myRoomsError = "加载失败，请稍后重试"
                }
            } finally {
                if (seq == myRoomsRequestSeq) {
                    loadingMyRooms = false
                    refreshingMyRooms = false
                }
            }
        }
        myRoomsLoadJob = job
        job.join()
    }

    /** 进房前预览（校验存活 + 拉取详情与在线成员）。 */
    suspend fun inspectRoom(roomId: String, fallbackBrief: MusicRoomBrief? = null): RoomPreviewResult {
        val cleanId = roomId.trim()
        if (cleanId.isEmpty()) return RoomPreviewResult.Error("请输入有效房间号")
        return try {
            withContext(Dispatchers.IO) {
                val statePayload = runCatching { api.roomState(cleanId) }.getOrNull()
                if (statePayload != null) {
                    val stateVal = readNestedInt(statePayload, "room_state")
                    val hasStateKey = readNestedString(statePayload, "room_state").isNotEmpty()
                    if (hasStateKey && stateVal != 1) {
                        withContext(Dispatchers.Main) { rememberDissolved(cleanId) }
                        return@withContext RoomPreviewResult.Dissolved
                    }
                }
                coroutineScope {
                    val detailDef = async { api.roomDetail(cleanId) }
                    val membersDef = async { runCatching { api.members(cleanId) }.getOrNull() }
                    val detailPayload = detailDef.await()
                    val detailList = if (detailPayload == null) emptyList() else extractList(detailPayload)
                    val rec = detailList.firstOrNull()
                        ?: asRecord(unwrapListenPayload(detailPayload))
                    val rawBrief = if (rec != null && rec.isNotEmpty()) {
                        MusicRoomBrief.fromJson(rec).let { parsed ->
                            if (parsed.roomId.isEmpty()) parsed.copy(roomId = cleanId) else parsed
                        }
                    } else {
                        fallbackBrief ?: MusicRoomBrief.byRoomId(cleanId)
                    }
                    if (rawBrief.closed) {
                        withContext(Dispatchers.Main) { rememberDissolved(cleanId) }
                        return@coroutineScope RoomPreviewResult.Dissolved
                    }
                    val parsedMembers = membersDef.await()?.let { extractList(it) }
                        .orEmpty()
                        .map { RoomMember.fromJson(it) }
                    val brief = mergeRoomBriefPreferRicher(
                        primary = rawBrief,
                        fallback = fallbackBrief,
                        members = parsedMembers,
                    )
                    val ownerAvatar = detailPayload?.let {
                        normalizeListenCoverUrl(readNestedString(it, "user_pic"))
                    }.orEmpty()
                    val membersWithOwner = ensureSelfInMembers(
                        members = parsedMembers,
                        selfUserId = "",
                        ownerUserId = brief.ownerId,
                        ownerName = brief.ownerName,
                        ownerAvatar = ownerAvatar,
                    )
                    RoomPreviewResult.Alive(brief = brief, members = membersWithOwner)
                }
            }
        } catch (e: ListenTogetherApiError) {
            if (isDissolvedRoomError(e)) {
                rememberDissolved(cleanId)
                RoomPreviewResult.Dissolved
            } else {
                RoomPreviewResult.Error(listenTogetherErrorText(e))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            RoomPreviewResult.Error("获取房间信息失败，请稍后重试")
        }
    }

    /** 冷启动恢复进行中的一起听会话（幂等、失败静默）。 */
    fun tryRestoreSessionOnLaunch() {
        if (restoredOnLaunch || activeSession != null || !KugouAccountState.isLoggedIn) return
        restoredOnLaunch = true
        scope.launch {
            delay(1200L)
            restoreCurrentSessionIfAny()
        }
    }

    suspend fun restoreCurrentSessionIfAny(): Boolean {
        if (activeSession != null && activeSession?.closed == false) return true
        val port = playerPort ?: return false
        val selfUserId = KugouAccountState.userid.orEmpty()
        if (selfUserId.isEmpty()) return false
        return try {
            val status = withContext(Dispatchers.IO) { api.roomStatus() } ?: return false
            val currentId = extractRoomId(status)
            if (currentId.isEmpty()) return false
            val statePayload = runCatching { withContext(Dispatchers.IO) { api.roomState(currentId) } }.getOrNull()
            if (isRoomStateDissolved(statePayload)) {
                val stateVal = readNestedInt(statePayload, "room_state")
                Log.w(TAG, "restoreCurrentSessionIfAny skipped dead room=$currentId state=$stateVal")
                YosDiagnostics.log("LT_RESOLVE_SKIP_DEAD", "source" to "restore", "roomId" to currentId, "state" to stateVal)
                rememberDissolved(currentId)
                return false
            }
            var isOwner = readNestedFlag(status, "is_owner")
            var roomName = "一起听房间"
            runCatching {
                val detail = withContext(Dispatchers.IO) { api.roomDetail(currentId) }
                val rec = detail?.let { extractList(it).firstOrNull() ?: asRecord(unwrapListenPayload(it)) }
                if (rec != null && rec.isNotEmpty()) {
                    val brief = MusicRoomBrief.fromJson(rec)
                    if (brief.name.isNotEmpty()) roomName = brief.name
                    val ownerId = brief.ownerId.ifEmpty {
                        readString(rec, listOf("userid", "owner_id", "ownerid", "create_userid"))
                    }
                    if (ownerId.isNotEmpty() && ownerId == selfUserId) isOwner = true
                }
            }
            startSession(
                roomId = currentId,
                isOwner = isOwner,
                roomName = roomName,
                port = port,
                selfUserId = selfUserId,
            )
            YosDiagnostics.log("LT_RESTORE_OK", "roomId" to currentId, "owner" to isOwner)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "restoreCurrentSessionIfAny skipped: ${e.message}")
            false
        }
    }

    /** 加入房间；命中 20006 会话冲突时查当前会话自动恢复。 */
    suspend fun enterRoom(roomId: String, roomName: String = "一起听房间"): Boolean {
        val cleanId = roomId.trim()
        val port = playerPort ?: throw ListenTogetherApiError("播放器尚未就绪")
        val selfUserId = KugouAccountState.userid.orEmpty()
        if (selfUserId.isEmpty()) throw ListenTogetherApiError("请先登录后再使用一起听", 51002)

        val current = activeSession
        if (current != null && !current.closed && current.roomId == cleanId) return true
        if (current != null) exitRoom(dismiss = false)

        return try {
            val resp = withContext(Dispatchers.IO) { api.joinRoom(cleanId) }
            val resolvedId = resp?.let { extractRoomId(it) }.orEmpty().ifEmpty { cleanId }
            startSession(
                roomId = resolvedId,
                isOwner = false,
                roomName = roomName,
                port = port,
                selfUserId = selfUserId,
            )
            true
        } catch (e: ListenTogetherApiError) {
            if (isSessionConflictError(e)) {
                return recoverCurrentSession(cleanId, roomName, port, selfUserId)
            }
            if (isDissolvedRoomError(e)) rememberDissolved(cleanId)
            throw e
        }
    }

    /** 创建并进入众乐房（roomPrivacy: 1=公开房, 2=私密房）。 */
    suspend fun createAndEnterRoom(
        roomName: String,
        backgroundUrl: String = "",
        roomPrivacy: Int = 2,
        capacity: Int = 5,
        initialSongs: List<RoomSong> = emptyList(),
    ): Boolean {
        val port = playerPort ?: throw ListenTogetherApiError("播放器尚未就绪")
        val selfUserId = KugouAccountState.userid.orEmpty()
        if (selfUserId.isEmpty()) throw ListenTogetherApiError("请先登录后再使用一起听", 51002)

        if (tryResolveCurrentSession(roomName, port, selfUserId)) return true

        val created = try {
            withContext(Dispatchers.IO) {
                api.createMusicRoom(
                    roomName = roomName,
                    backgroundUrl = backgroundUrl,
                    roomPrivacy = roomPrivacy,
                    capacity = capacity,
                )
            }
        } catch (e: ListenTogetherApiError) {
            if (isSessionConflictError(e) && tryResolveCurrentSession(roomName, port, selfUserId)) {
                return true
            }
            throw e
        }

        val roomId = created?.let { extractRoomId(it) }.orEmpty()
        if (roomId.isEmpty()) {
            throw ListenTogetherApiError("服务端未返回新房间号", 0)
        }

        val uploadAudios = initialSongs.filter { it.hash.isNotEmpty() }.take(50).map { it.toUploadAudioMap() }
        val initialized = if (uploadAudios.isNotEmpty()) {
            try {
                withContext(Dispatchers.IO) {
                    api.initializeRoom(
                        roomId = roomId,
                        audios = uploadAudios,
                        progressInfo = buildRoomProgressInfo(port),
                    )
                }
                true
            } catch (e: Exception) {
                val code = (e as? ListenTogetherApiError)?.code ?: 0
                Log.w(TAG, "initializeRoom failed on create room=$roomId seedCount=${uploadAudios.size} code=$code msg=${e.message}")
                YosDiagnostics.log(
                    "LT_CREATE_INIT_FAIL",
                    "roomId" to roomId,
                    "seedCount" to uploadAudios.size,
                    "code" to code,
                    "msg" to e.message.orEmpty().take(120),
                )
                runCatching { withContext(Dispatchers.IO) { api.dismissRoom(roomId) } }
                throw e
            }
        } else {
            false
        }

        YosDiagnostics.log(
            "LT_CREATE_OK",
            "roomId" to roomId,
            "privacy" to roomPrivacy,
            "capacity" to capacity,
            "seedCount" to uploadAudios.size,
            "initialized" to initialized,
        )

        startSession(
            roomId = roomId,
            isOwner = true,
            roomName = roomName.trim().ifEmpty { "我的一起听房间" },
            port = port,
            selfUserId = selfUserId,
            capacity = if (roomPrivacy == 2) capacity else 0,
            needsRoomInitialize = !initialized,
        )
        return true
    }

    private suspend fun tryResolveCurrentSession(
        roomName: String,
        port: ListenTogetherPlayerPort,
        selfUserId: String,
    ): Boolean {
        return try {
            val status = withContext(Dispatchers.IO) { api.roomStatus() } ?: return false
            val currentId = extractRoomId(status)
            if (currentId.isEmpty()) return false
            val statePayload = runCatching { withContext(Dispatchers.IO) { api.roomState(currentId) } }.getOrNull()
            if (isRoomStateDissolved(statePayload)) {
                val stateVal = readNestedInt(statePayload, "room_state")
                Log.w(TAG, "tryResolveCurrentSession skipped dead room=$currentId state=$stateVal")
                YosDiagnostics.log("LT_RESOLVE_SKIP_DEAD", "source" to "create", "roomId" to currentId, "state" to stateVal)
                rememberDissolved(currentId)
                return false
            }
            val isOwner = readNestedFlag(status, "is_owner")
            startSession(currentId, isOwner, roomName, port, selfUserId)
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun recoverCurrentSession(
        roomId: String,
        roomName: String,
        port: ListenTogetherPlayerPort,
        selfUserId: String,
    ): Boolean {
        val status = runCatching { withContext(Dispatchers.IO) { api.roomStatus() } }.getOrNull()
        val currentId = status?.let { extractRoomId(it) }.orEmpty()
        if (currentId.isNotEmpty() && (roomId.isEmpty() || currentId == roomId)) {
            val isOwner = readNestedFlag(status, "is_owner")
            startSession(currentId, isOwner, roomName, port, selfUserId)
            return true
        }
        throw ListenTogetherApiError("账号当前已有未结束的一起听会话", 20006)
    }

    private suspend fun startSession(
        roomId: String,
        isOwner: Boolean,
        roomName: String,
        port: ListenTogetherPlayerPort,
        selfUserId: String,
        capacity: Int = 0,
        needsRoomInitialize: Boolean = false,
    ) {
        pendingRestoreJob?.join()
        pendingRestoreJob = null
        if (playbackBeforeRoom == null) {
            playbackBeforeRoom = port.capturePlaybackSnapshot()
        }
        activeSession?.dispose()
        val session = RoomSession(
            api = api,
            initialIsOwner = isOwner,
            roomId = roomId,
            initialRoomName = roomName,
            initialCapacity = capacity,
            initialNeedsRoomInitialize = needsRoomInitialize,
            player = port,
            selfUserId = selfUserId,
            selfNickname = KugouProfileState.nickname.orEmpty(),
            selfAvatar = KugouProfileState.avatarUrl.orEmpty(),
            onSessionChanged = { sessionTick += 1L },
            onDissolved = { dissolvedId -> handleSessionDissolved(dissolvedId) },
        )
        activeSession = session
        sessionTick += 1L
        session.start()
    }

    /** 退出房间（dismiss=true 且为房主时解散房间，restorePreviousPlayback=false 表示退房后即将播新歌）。 */
    suspend fun exitRoom(dismiss: Boolean = false, restorePreviousPlayback: Boolean = true) {
        val session = activeSession ?: return
        session.close(dismiss = dismiss)
        detachSession(session, restorePreviousPlayback = restorePreviousPlayback)
    }

    private fun detachSession(session: RoomSession, restorePreviousPlayback: Boolean) {
        showRoomHubSheet = false
        if (activeSession === session) {
            activeSession = null
        }
        session.dispose()
        sessionTick += 1L

        val snapshot = playbackBeforeRoom
        playbackBeforeRoom = null
        if (restorePreviousPlayback && snapshot != null) {
            val port = playerPort
            if (port != null) {
                pendingRestoreJob = scope.launch {
                    runCatching { port.restorePlaybackSnapshot(snapshot) }
                        .onFailure { Log.w(TAG, "restorePlaybackSnapshot failed: ${it.message}") }
                }
            }
        }
    }

    private fun handleSessionDissolved(roomId: String) {
        rememberDissolved(roomId)
        emitToast("房间已解散，一起听已结束")
        val session = activeSession
        if (session != null && session.roomId == roomId) {
            detachSession(session, restorePreviousPlayback = true)
        }
    }
}

// ===========================================================================
// 单个房间实时会话（三频轮询 + 同步校准 + 元数据富化 + 房主控场 + 点歌）
// ===========================================================================

@Stable
class RoomSession(
    private val api: ListenTogetherApi,
    initialIsOwner: Boolean,
    val roomId: String,
    initialRoomName: String,
    initialCapacity: Int = 0,
    initialNeedsRoomInitialize: Boolean = false,
    private val player: ListenTogetherPlayerPort,
    val selfUserId: String,
    val selfNickname: String,
    val selfAvatar: String,
    private val onSessionChanged: () -> Unit,
    private val onDissolved: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val createdAtMs: Long = System.currentTimeMillis()
    @Volatile
    private var needsRoomInitialize: Boolean = initialIsOwner && initialNeedsRoomInitialize

    var roomName by mutableStateOf(initialRoomName)
        private set
    var roomNotice by mutableStateOf("")
        private set
    var backgroundUrl by mutableStateOf("")
        private set
    var capacity by mutableIntStateOf(initialCapacity)
        private set
    var ownerUserId by mutableStateOf("")
        private set
    var ownerName by mutableStateOf("")
        private set
    var ownerAvatar by mutableStateOf("")
        private set
    var isOwner by mutableStateOf(initialIsOwner)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    var remoteState by mutableStateOf<PlayerSyncState?>(null)
        private set
    var playlist by mutableStateOf<List<RoomSong>>(emptyList())
        private set
    var members by mutableStateOf<List<RoomMember>>(emptyList())
        private set
    var songOrders by mutableStateOf<List<OrderSongEntry>>(emptyList())
        private set
    var listVersion by mutableStateOf("")
        private set
    var loadingRoom by mutableStateOf(true)
        private set
    var guestLocallyPaused by mutableStateOf(false)
        private set
    var playbackDetached by mutableStateOf(false)
        private set
    var closed by mutableStateOf(false)
        private set

    val hasPendingSongOrders: Boolean
        get() = isOwner && songOrders.isNotEmpty()

    /** 把当前活动会话整理为房间摘要（用于「我的房间」置顶展示，无论房主或听众都保留完整信息）。 */
    fun toRoomBrief(fallback: MusicRoomBrief? = null): MusicRoomBrief {
        val cur = player.currentMediaItem()
        val remote = remoteState
        val matchedSong = when {
            remote != null && remote.hash.isNotEmpty() ->
                playlist.firstOrNull { it.matchesRemote(remote) }
            else -> null
        }
        val resolvedOwnerId = ownerUserId.ifEmpty {
            if (isOwner) selfUserId else fallback?.ownerId.orEmpty()
        }
        val resolvedOwnerName = ownerName.ifEmpty {
            members.firstOrNull { resolvedOwnerId.isNotEmpty() && it.userId == resolvedOwnerId }?.nickname
                ?.takeIf { it.isNotBlank() && it != "听众" }
                ?: if (isOwner) selfNickname else ""
        }
        val primary = MusicRoomBrief(
            roomId = roomId,
            name = roomName,
            notice = roomNotice,
            backgroundUrl = backgroundUrl,
            currentSongCover = cur?.thumb?.toString().orEmpty()
                .ifEmpty { matchedSong?.coverUrl.orEmpty() },
            memberCount = members.size.coerceAtLeast(if (closed) 0 else 1),
            capacity = capacity,
            ownerId = resolvedOwnerId,
            ownerName = resolvedOwnerName.ifEmpty { "房主" },
            currentSongName = cur?.title.orEmpty().ifEmpty { matchedSong?.displayName.orEmpty() },
            currentArtistName = cur?.artists.orEmpty().ifEmpty { matchedSong?.displaySinger.orEmpty() },
            closed = closed,
        )
        return mergeRoomBriefPreferRicher(
            primary = primary,
            fallback = fallback,
            members = members,
        )
    }

    /** 房间内正在装载的目标曲目（按身份区分跟随起播与用户点击外歌）。 */
    @Volatile
    private var takeoverTarget: RoomSong? = null

    @Volatile
    var isRoomTakeoverPlaybackActive: Boolean = false
        private set

    private var pendingRemoteSong: RoomSong? = null
    private val metadataAttempts = MetadataAttemptTracker()
    private val playbackRetryAfterMs = HashMap<String, Long>()

    private var heartbeatJob: Job? = null
    private var fastPollJob: Job? = null
    private var slowPollJob: Job? = null

    private var heartbeatFailureCount = 0
    private var memberLoadRevision = 0
    private var songsLoadRevision = 0
    private var ownerControlRevision = 0
    private var ownerGraceUntilMs = 0L

    private var applyingRemoteSinceMs: Long? = null
    private var lastSeekKey: String? = null
    private var lastSeekAtMs: Long = 0L
    private var remoteSeekLatencyMs: Long = 0L
    private var unavailableReloadAfterMs: Long = 0L
    private var followInFlightKey: String? = null
    private var ownerPlayMismatch = false
    private var songsRetryAfterMs: Long = 0L
    private val songsLoadMutex = Mutex()
    private val ownerCommandMutex = Mutex()
    private var enrichInFlight = false
    private var ordering = false

    // 听众个人暂停期间：房间音乐本身仍在继续播放，用锚点推算实时房间进度；
    // 听众点恢复播放时：在播放器完成 seek 的短暂缓冲窗内继续平滑推进，消除进度条回跳闪现。
    @Volatile
    private var guestPauseAnchorPositionMs: Long = -1L
    @Volatile
    private var guestPauseAnchorWallMs: Long = 0L
    @Volatile
    private var guestResumeGuardBaseMs: Long = -1L
    @Volatile
    private var guestResumeGuardWallMs: Long = 0L
    @Volatile
    private var guestResumeGuardUntilMs: Long = 0L

    private fun notifyUpdated() {
        onSessionChanged()
    }

    fun start() {
        startTimers()
        scope.launch { hydrate() }
    }

    private fun startTimers() {
        heartbeatJob?.cancel()
        fastPollJob?.cancel()
        slowPollJob?.cancel()

        heartbeatJob = scope.launch {
            while (isActive && !closed) {
                delay(HEARTBEAT_INTERVAL_MS)
                heartbeat()
            }
        }
        fastPollJob = scope.launch {
            while (isActive && !closed) {
                delay(FAST_POLL_INTERVAL_MS)
                fastPoll()
            }
        }
        slowPollJob = scope.launch {
            while (isActive && !closed) {
                delay(SLOW_POLL_INTERVAL_MS)
                slowPoll()
            }
        }
    }

    private fun cancelTimers() {
        heartbeatJob?.cancel()
        fastPollJob?.cancel()
        slowPollJob?.cancel()
        heartbeatJob = null
        fastPollJob = null
        slowPollJob = null
    }

    private suspend fun hydrate() {
        try {
            coroutineScope {
                val a = async { loadSongs(force = true) }
                val b = async { syncPlayback(force = true) }
                a.await()
                b.await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (handleMusicDissolved(e, source = "hydrate")) return
            if (e is ListenTogetherApiError && !isDissolvedRoomError(e)) {
                lastError = listenTogetherErrorText(e)
            }
        }
        if (closed) return
        loadingRoom = false
        notifyUpdated()
        scope.launch { loadDetail() }
        scope.launch { loadMembers() }
        if (isOwner) scope.launch { loadSongOrders() }
    }

    private fun handleDissolved(
        error: Throwable,
        source: String,
        detailHint: String = "",
    ): Boolean {
        if (!isDissolvedRoomError(error)) return false
        if (closed) return true
        val apiErr = error as? ListenTogetherApiError
        val code = apiErr?.code ?: 0
        val msg = error.message.orEmpty().take(120)
        val ageMs = (System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L)
        Log.w(
            TAG,
            "room dissolved source=$source roomId=$roomId owner=$isOwner needsInit=$needsRoomInitialize ageMs=$ageMs code=$code msg=$msg hint=$detailHint",
        )
        YosDiagnostics.log(
            "LT_DISSOLVED",
            "source" to source,
            "roomId" to roomId,
            "owner" to isOwner,
            "needsInit" to needsRoomInitialize,
            "ageMs" to ageMs,
            "code" to code,
            "msg" to msg,
            "hint" to detailHint,
        )
        cancelTimers()
        closed = true
        scope.launch { runCatching { player.pauseFromRoom() } }
        onDissolved(roomId)
        notifyUpdated()
        return true
    }

    /**
     * 音乐域（/listen/together/music）返回解散类错误或 closed 标记时的二次校验：
     * 空队列建房未初始化音乐域、或刚建房前 15 秒同步延迟时，先向房间域 roomState 核实是否仍存活，
     * 避免把活房间误判为已解散。
     */
    private suspend fun handleMusicDissolved(
        error: Throwable,
        source: String,
        detailHint: String = "",
        alwaysVerifyRoomState: Boolean = false,
    ): Boolean {
        if (!isDissolvedRoomError(error)) return false
        if (closed) return true
        val ageMs = (System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L)
        val shouldVerify = alwaysVerifyRoomState || (isOwner && needsRoomInitialize) || ageMs < 15_000L
        if (shouldVerify) {
            val stateCheck = try {
                val payload = withContext(Dispatchers.IO) { api.roomState(roomId) }
                if (isRoomStateAlive(payload)) {
                    val code = (error as? ListenTogetherApiError)?.code ?: 0
                    val event = if (alwaysVerifyRoomState) "LT_DETAIL_CLOSED_BUT_ALIVE" else "LT_MUSIC_ERR_BUT_ALIVE"
                    Log.w(
                        TAG,
                        "$event source=$source roomId=$roomId owner=$isOwner needsInit=$needsRoomInitialize ageMs=$ageMs code=$code hint=$detailHint",
                    )
                    YosDiagnostics.log(
                        event,
                        "source" to source,
                        "roomId" to roomId,
                        "owner" to isOwner,
                        "needsInit" to needsRoomInitialize,
                        "ageMs" to ageMs,
                        "code" to code,
                        "hint" to detailHint,
                    )
                    return false
                }
                if (isRoomStateDissolved(payload)) {
                    "room_state=${readNestedInt(payload, "room_state")}"
                } else if (isOwner && needsRoomInitialize) {
                    // 未初始化空房且 roomState 未明确报解散：保守留给房间域 heartbeat 裁决
                    Log.w(TAG, "LT_MUSIC_ERR_DEFER_HEARTBEAT source=$source roomId=$roomId hint=$detailHint")
                    YosDiagnostics.log(
                        "LT_MUSIC_ERR_DEFER_HEARTBEAT",
                        "source" to source,
                        "roomId" to roomId,
                        "hint" to detailHint,
                    )
                    return false
                } else {
                    "room_state=missing"
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (stateErr: Exception) {
                if (isDissolvedRoomError(stateErr)) {
                    val sc = (stateErr as? ListenTogetherApiError)?.code ?: 0
                    "room_state_err=$sc"
                } else if (isOwner && needsRoomInitialize) {
                    // 网络抖动无法核实时不误杀空房，由房间域 heartbeat 裁决
                    return false
                } else {
                    "room_state_exc=${stateErr.javaClass.simpleName}"
                }
            }
            val mergedHint = if (detailHint.isEmpty()) stateCheck else "$detailHint,$stateCheck"
            return handleDissolved(error, source = source, detailHint = mergedHint)
        }
        return handleDissolved(error, source = source, detailHint = detailHint)
    }

    private suspend fun heartbeat() {
        if (closed) return
        try {
            withContext(Dispatchers.IO) { api.heartbeat(roomId) }
            heartbeatFailureCount = 0
            if (lastError == "房间连接不稳定，正在继续重试") {
                lastError = null
                notifyUpdated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (handleDissolved(e, source = "heartbeat")) return
            heartbeatFailureCount += 1
            if (heartbeatFailureCount >= 3) {
                lastError = "房间连接不稳定，正在继续重试"
                notifyUpdated()
            }
        }
    }

    private suspend fun fastPoll() {
        if (closed) return
        coroutineScope {
            launch { runCatching { loadMembers() } }
            launch { runCatching { syncPlayback() } }
        }
    }

    private suspend fun slowPoll() {
        if (closed) return
        coroutineScope {
            launch { runCatching { loadDetail() } }
            if (isOwner) launch { runCatching { loadSongOrders() } }
        }
    }

    // =========================================================================
    // 歌单加载与元数据富化
    // =========================================================================

    private suspend fun loadSongs(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now < songsRetryAfterMs) return
        if (songsLoadMutex.isLocked && !force) return
        songsLoadMutex.withLock {
            doLoadSongs()
        }
    }

    private suspend fun doLoadSongs() {
        val revision = ++songsLoadRevision
        fun isCurrent() = !closed && songsLoadRevision == revision
        try {
            val payload: Map<String, Any?>?
            val songs: List<RoomSong>
            if (isOwner) {
                val res = loadOwnerPlaylistWithCursor { partial ->
                    if (!isCurrent() || partial.isEmpty()) return@loadOwnerPlaylistWithCursor
                    playlist = mergeSongList(partial)
                    scope.launch { enrichMetadataInBackground() }
                    notifyUpdated()
                }
                payload = res.first
                songs = res.second
            } else {
                payload = withContext(Dispatchers.IO) { api.recentPlaylist(roomId) }
                songs = if (payload == null) emptyList() else extractList(payload).map { RoomSong.fromJson(it) }
            }
            if (!isCurrent()) return

            val nextVersion = readNestedString(payload, "list_version")
            if (nextVersion.isNotEmpty()) {
                listVersion = nextVersion
                needsRoomInitialize = false
            }
            val snap = payload?.let { PlayerSyncState.fromJson(it) }
            if (snap != null && snap.hash.isNotEmpty() &&
                (remoteState == null || snap.updatedAtMs >= (remoteState?.updatedAtMs ?: 0L))
            ) {
                remoteState = snap
            }
            if (songs.isNotEmpty()) {
                needsRoomInitialize = false
                playlist = mergeSongList(songs)
                val pending = pendingRemoteSong
                if (pending != null && songs.any { it.sameAs(pending) }) {
                    pendingRemoteSong = null
                }
                scope.launch { enrichMetadataInBackground() }
            }
            notifyUpdated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ListenTogetherApiError) {
            if (handleMusicDissolved(e, source = "doLoadSongs")) return
            if (e.code == 30009) {
                songsRetryAfterMs = System.currentTimeMillis() + PLAYLIST_CURSOR_BACKOFF_MS
                return
            }
            songsRetryAfterMs = System.currentTimeMillis() + PLAYLIST_LOAD_RETRY_BACKOFF_MS
        } catch (e: Exception) {
            Log.w(TAG, "doLoadSongs failed: ${e.message}")
            songsRetryAfterMs = System.currentTimeMillis() + PLAYLIST_LOAD_RETRY_BACKOFF_MS
        }
    }

    private suspend fun loadOwnerPlaylistWithCursor(
        onPartial: (List<RoomSong>) -> Unit,
    ): Pair<Map<String, Any?>?, List<RoomSong>> {
        val first = withContext(Dispatchers.IO) { api.playlist(roomId) }
        val songs = if (first == null) mutableListOf() else extractList(first).map { RoomSong.fromJson(it) }.toMutableList()
        onPartial(songs.toList())
        val quantity = readNestedInt(first, "quantity")
        if (songs.isEmpty() || songs.size < PLAYLIST_PAGE_SIZE) {
            return first to songs
        }
        val seen = songs.map { it.hash.lowercase() }.toHashSet()
        val seenCursors = HashSet<String>()
        var cursor = songs.last()
        var page = 1
        while (page < PLAYLIST_MAX_PAGES && (quantity <= 0 || songs.size < quantity)) {
            val cursorHash = cursor.originalHash.ifEmpty { cursor.hash }
            val cursorKey = "$cursorHash:${cursor.mixSongId}"
            if (!seenCursors.add(cursorKey)) break
            val pageSongs = try {
                val pagePayload = withContext(Dispatchers.IO) {
                    api.playlist(
                        roomId = roomId,
                        cursorAudio = linkedMapOf("hash" to cursorHash, "mixsongid" to cursor.mixSongId),
                    )
                }
                if (pagePayload == null) emptyList() else extractList(pagePayload).map { RoomSong.fromJson(it) }
            } catch (e: ListenTogetherApiError) {
                if (e.code == 30009) break
                throw e
            }
            var appended = 0
            for (s in pageSongs) {
                val key = s.hash.lowercase()
                if (seen.add(key)) {
                    songs.add(s)
                    appended += 1
                }
            }
            if (appended > 0) onPartial(songs.toList())
            if (pageSongs.isEmpty() || appended == 0 || pageSongs.size < PLAYLIST_PAGE_SIZE) break
            cursor = pageSongs.last()
            page += 1
        }
        val trimmed = if (quantity > 0 && songs.size > quantity) songs.subList(0, quantity).toList() else songs
        return first to trimmed
    }

    private fun mergeSongList(incoming: List<RoomSong>): List<RoomSong> {
        val merged = ArrayList<RoomSong>()
        val existing = playlist
        for (s in incoming) {
            val cached = existing.firstOrNull { it.sameAs(s) }
            val candidate = if (cached != null) mergeRoomSongPreferRicher(cached, s) else s
            val idx = merged.indexOfFirst { it.sameAs(candidate) }
            if (idx < 0) {
                merged.add(candidate)
            } else {
                merged[idx] = mergeRoomSongPreferRicher(merged[idx], candidate)
            }
        }
        return merged
    }

    private suspend fun enrichMetadataInBackground() {
        if (enrichInFlight || closed) return
        enrichInFlight = true
        try {
            doEnrichMetadata()
        } finally {
            enrichInFlight = false
        }
    }

    private suspend fun doEnrichMetadata() {
        val pendingRemote = pendingRemoteSong
        val orderSongs = if (isOwner) songOrders.map { it.song } else emptyList()
        val seed = ArrayList<RoomSong>()
        if (pendingRemote != null) seed.add(pendingRemote)
        seed.addAll(playlist)
        seed.addAll(orderSongs)

        val needEnrich = seed.filter { s ->
            s.hash.isNotEmpty() &&
                (s.name.isEmpty() || s.singer.isEmpty() || s.coverUrl.isEmpty()) &&
                !metadataAttempts.isExhausted(s.hash)
        }.take(10)
        if (needEnrich.isEmpty()) return

        val currentHash = player.currentMediaItem()?.toRoomSong()?.hash
        val targets = prioritizeCurrentForEnrichment(needEnrich, currentHash)
        targets.forEach { metadataAttempts.bump(it.hash) }

        try {
            val detailJson = withContext(Dispatchers.IO) {
                KugouApiService.getInstance().getSongsDetailsByHashes(targets.map { it.hash }).getOrNull()
            }
            val detailByHash = parseBatchAudioDetails(detailJson)
            val next = seed.toMutableList()
            val searchJobs = ArrayList<Triple<Int, RoomSong, EnrichDraft>>()

            for (s in targets) {
                val idx = next.indexOfFirst { it === s }
                if (idx < 0) continue
                val d = detailByHash[s.hash.lowercase()]
                if (d == null) {
                    metadataAttempts.refund(s.hash)
                    continue
                }
                val resolvedTitle = s.name.ifEmpty { d.title }
                val resolvedArtist = s.singer.ifEmpty { d.artist }
                val resolvedCover = s.coverUrl.ifEmpty { d.coverUrl }
                val draft = EnrichDraft(
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    coverUrl = resolvedCover,
                    durationSeconds = if (s.durationSeconds > 0) s.durationSeconds else d.durationSeconds,
                    mixSongId = s.mixSongId.ifEmpty { d.mixSongId },
                    artistId = s.artistId.ifEmpty { d.artistId },
                    albumId = s.albumId.ifEmpty { d.albumId },
                    matchHashes = d.matchHashes + s.hash.lowercase(),
                )
                searchJobs.add(Triple(idx, s, draft))
            }

            // 仍缺封面时，分块并发搜索补齐封面（并发 4）
            withContext(Dispatchers.IO) {
                for (chunk in searchJobs.chunked(4)) {
                    coroutineScope {
                        chunk.map { (_, _, draft) ->
                            async {
                                if (draft.coverUrl.isEmpty() && draft.title.isNotEmpty()) {
                                    val query = "${enrichSearchArtist(draft.artist)} ${draft.title}".trim()
                                    val found = KugouRepository.searchSongs(query, page = 1, pageSize = 8).getOrNull()
                                    val hit = found?.firstOrNull { cand ->
                                        cand.hash.lowercase() in draft.matchHashes ||
                                            (cand.name.equals(draft.title, ignoreCase = true) &&
                                                (draft.artist.isEmpty() || cand.author.contains(enrichSearchArtist(draft.artist), ignoreCase = true)))
                                    } ?: found?.firstOrNull()
                                    if (hit != null) {
                                        val cover = normalizeListenCoverUrl(hit.artworkUrl)
                                        if (cover.isNotEmpty()) draft.coverUrl = cover
                                        if (draft.mixSongId.isEmpty() && hit.mid.isNotEmpty()) draft.mixSongId = hit.mid
                                        if (draft.albumId.isEmpty() && hit.albumId > 0L) draft.albumId = hit.albumId.toString()
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }
            }

            var changed = false
            for ((idx, s, d) in searchJobs) {
                val updated = s.copy(
                    mixSongId = s.mixSongId.ifEmpty { d.mixSongId },
                    name = s.name.ifEmpty { d.title },
                    singer = s.singer.ifEmpty { d.artist },
                    durationSeconds = if (s.durationSeconds > 0) s.durationSeconds else d.durationSeconds,
                    coverUrl = s.coverUrl.ifEmpty { d.coverUrl },
                    artistId = s.artistId.ifEmpty { d.artistId },
                    albumId = s.albumId.ifEmpty { d.albumId },
                )
                if (updated != s) {
                    next[idx] = updated
                    changed = true
                }
                if (updated.coverUrl.isNotEmpty()) {
                    metadataAttempts.settle(s.hash)
                }
            }

            if (changed && !closed) {
                val split = splitEnriched(
                    enriched = next,
                    hasPending = pendingRemote != null,
                    extraCount = orderSongs.size,
                )
                pendingRemoteSong = split.pending
                playlist = split.playlist
                patchSongOrdersMetadata(split.extra)
                val allEnriched = listOfNotNull(pendingRemoteSong) + split.playlist
                patchCurrentSongMetadata(allEnriched)
                allEnriched.forEach { enrichedSong ->
                    if (enrichedSong.coverUrl.isNotBlank()) {
                        player.patchRecentSongMetadata(enrichedSong)
                    }
                }
                notifyUpdated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "enrichMetadata error: ${e.message}")
            targets.forEach { metadataAttempts.refund(it.hash) }
        }
    }

    private data class EnrichDraft(
        var title: String,
        var artist: String,
        var coverUrl: String,
        var durationSeconds: Int,
        var mixSongId: String,
        var artistId: String,
        var albumId: String,
        val matchHashes: Set<String>,
    )

    private fun parseBatchAudioDetails(json: JSONObject?): Map<String, EnrichDraft> {
        if (json == null) return emptyMap()
        val dataAny = json.opt("data") ?: return emptyMap()
        val items = ArrayList<JSONObject>()
        when (dataAny) {
            is JSONArray -> for (i in 0 until dataAny.length()) dataAny.optJSONObject(i)?.let(items::add)
            is JSONObject -> {
                val arr = dataAny.optJSONArray("list") ?: dataAny.optJSONArray("data")
                if (arr != null) {
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(items::add)
                } else {
                    items.add(dataAny)
                }
            }
        }
        val out = HashMap<String, EnrichDraft>()
        for (item in items) {
            val hash = item.optString("hash").ifEmpty { item.optString("file_hash") }.lowercase()
            if (hash.isEmpty()) continue
            val audioInfo = item.optJSONObject("audio_info")
            val albumInfo = item.optJSONObject("album_info")
            val rawName = item.optString("songname").ifEmpty { item.optString("song_name") }
                .ifEmpty { item.optString("audio_name") }
            val rawArtist = item.optString("author_name").ifEmpty { item.optString("singername") }
            val durRaw = item.optLong("timelength", item.optLong("duration", audioInfo?.optLong("timelength", 0L) ?: 0L))
            val durSec = (if (durRaw > 10000L) durRaw / 1000L else durRaw).toInt().coerceAtLeast(0)
            val cover = normalizeListenCoverUrl(
                albumInfo?.optString("sizable_cover").orEmpty()
                    .ifEmpty { item.optString("img") }
                    .ifEmpty { item.optString("sizable_cover") }
            )
            val mixId = item.optString("album_audio_id").ifEmpty { item.optString("mixsongid") }
                .ifEmpty { audioInfo?.optString("album_audio_id").orEmpty() }
            val albumId = item.optString("album_id").ifEmpty { albumInfo?.optString("album_id").orEmpty() }
            val artistId = item.optString("author_id").ifEmpty { item.optString("singerid") }
            val hashes = buildSet {
                add(hash)
                listOf("hash_128", "hash_320", "hash_flac", "hash_high", "hq_hash", "sq_hash").forEach { k ->
                    val h = item.optString(k).ifEmpty { audioInfo?.optString(k).orEmpty() }.lowercase()
                    if (h.isNotEmpty()) add(h)
                }
            }
            val draft = EnrichDraft(
                title = rawName,
                artist = rawArtist,
                coverUrl = cover,
                durationSeconds = durSec,
                mixSongId = mixId,
                artistId = artistId,
                albumId = albumId,
                matchHashes = hashes,
            )
            hashes.forEach { out[it] = draft }
        }
        return out
    }

    private fun patchSongOrdersMetadata(enriched: List<RoomSong>) {
        if (songOrders.isEmpty() || enriched.isEmpty()) return
        val byHash = enriched.filter { it.hash.isNotEmpty() }.associateBy { it.hash.lowercase() }
        var changed = false
        val next = songOrders.map { entry ->
            val richer = byHash[entry.song.hash.lowercase()]
            if (richer != null && richer != entry.song) {
                changed = true
                entry.copy(song = richer)
            } else {
                entry
            }
        }
        if (changed) songOrders = next
    }

    private fun patchCurrentSongMetadata(songs: List<RoomSong>) {
        val cur = player.currentMediaItem()?.toRoomSong() ?: return
        if (cur.hash.isEmpty()) return
        val matched = songs.firstOrNull { it.sameAs(cur) } ?: return
        player.patchCurrentSongMetadata(matched)
    }

    // =========================================================================
    // 远端同步与跟随引擎
    // =========================================================================

    private suspend fun syncPlayback(force: Boolean = false) {
        if (closed) return
        val now = System.currentTimeMillis()
        if (!force && isOwner && now < ownerGraceUntilMs) return

        val revAtReq = ownerControlRevision
        val payload = try {
            withContext(Dispatchers.IO) { api.syncPlayer(roomId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (handleMusicDissolved(e, source = "syncPlayback")) return
            if (isDissolvedRoomError(e)) return
            throw e
        }
        if (closed || payload == null) return
        if (!force && isOwner && revAtReq != ownerControlRevision) return

        val mapped = PlayerSyncState.fromJson(payload)
        if (mapped.hash.isNotEmpty() &&
            (remoteState == null || mapped.updatedAtMs >= (remoteState?.updatedAtMs ?: 0L))
        ) {
            remoteState = mapped
        }
        if (isOwner) reconcileOwnerPlaybackState(mapped)

        val syncedVersion = readNestedString(payload, "list_version")
        if (syncedVersion.isNotEmpty() && syncedVersion != listVersion) {
            loadSongs(force = true)
            if (closed) return
        }
        if (playlist.isEmpty()) {
            loadSongs()
            if (closed) return
        }

        val syncedSongs = extractList(payload).map { RoomSong.fromJson(it) }
        if (syncedSongs.isNotEmpty() && playlist.isNotEmpty()) {
            fun sig(s: RoomSong) = "${s.name}\u0001${s.singer}\u0001${s.coverUrl}\u0001${s.durationSeconds}\u0001${s.mixSongId}"
            var changed = false
            val merged = playlist.map { s ->
                val hit = syncedSongs.firstOrNull { it.sameAs(s) }
                if (hit != null) {
                    val next = mergeRoomSongPreferRicher(s, hit)
                    if (sig(next) != sig(s)) changed = true
                    next
                } else {
                    s
                }
            }
            if (changed) {
                playlist = merged
                patchCurrentSongMetadata(merged)
                scope.launch { enrichMetadataInBackground() }
            }
        }
        applyRemotePlayback(force = force)
        notifyUpdated()
    }

    private suspend fun applyRemotePlayback(force: Boolean = false) {
        if (playbackDetached) return
        val remote = remoteState
        if (closed || remote == null || remote.hash.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        val heldSince = applyingRemoteSinceMs
        if (heldSince != null) {
            if (nowMs - heldSince < APPLY_REMOTE_STALE_TIMEOUT_MS) return
            applyingRemoteSinceMs = null
        }

        val locallyPaused = guestLocallyPaused && !isOwner
        val currentRoomSong = player.currentMediaItem()?.toRoomSong()
        val ownerLocalHasSong = isOwner && !currentRoomSong?.hash.isNullOrEmpty()
        if (isOwner) {
            if (!force && nowMs < ownerGraceUntilMs) return
            val previewDecision = decideSync(
                localHash = currentRoomSong?.hash,
                localMixSongId = currentRoomSong?.mixSongId,
                localPlaying = player.platformIsPlaying(),
                localPositionMs = player.platformPositionMs(),
                remote = remote,
                nowMs = nowMs,
            )
            if (previewDecision.action == SyncAction.SWITCH_SONG && ownerLocalHasSong) return
        }

        applyingRemoteSinceMs = nowMs
        try {
            val sameLocalSong = currentRoomSong != null &&
                currentRoomSong.hash.isNotEmpty() &&
                currentRoomSong.matchesRemote(remote)
            if (!isOwner && shouldReloadUnavailableRoomSource(
                    remotePlaying = remote.isPlaying,
                    sameSong = sameLocalSong,
                    hasPlaybackError = player.hasPlaybackError(),
                    nowMs = nowMs,
                    retryAfterMs = unavailableReloadAfterMs,
                )
            ) {
                unavailableReloadAfterMs = nowMs + PLAYBACK_RETRY_BACKOFF_MS
                scope.launch { followRemoteSong(remote, startPaused = locallyPaused) }
                return
            }

            var decision = decideSync(
                localHash = currentRoomSong?.hash,
                localMixSongId = currentRoomSong?.mixSongId,
                localPlaying = player.platformIsPlaying(),
                localPositionMs = player.platformPositionMs(),
                remote = remote,
                nowMs = nowMs,
                guestLocallyPaused = if (force) false else locallyPaused,
                force = force,
            )
            if ((decision.action == SyncAction.RESUME || decision.action == SyncAction.PAUSE) &&
                !shouldOwnerFollowRemotePlaying(localHasSong = ownerLocalHasSong)
            ) {
                decision = SyncDecision(SyncAction.NONE)
            }

            when (decision.action) {
                SyncAction.SWITCH_SONG -> {
                    scope.launch { followRemoteSong(remote, startPaused = locallyPaused) }
                }
                SyncAction.SEEK -> {
                    val target = decision.targetPositionMs ?: remote.progressMs
                    seekToRemote(remote, target)
                }
                SyncAction.RESUME -> {
                    if (force) {
                        val projectedMs = projectRemotePosition(remote, System.currentTimeMillis())
                        val localMs = player.platformPositionMs()
                        if (abs(projectedMs - localMs) > FORCE_SYNC_DRIFT_TOLERANCE_MS) {
                            seekToRemote(remote, projectedMs)
                        }
                    }
                    player.resumeFromRoom()
                }
                SyncAction.PAUSE -> {
                    player.pauseFromRoom()
                }
                SyncAction.NONE -> Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "applyRemotePlayback failed: ${e.message}")
        } finally {
            applyingRemoteSinceMs = null
            if (!closed && shouldReapplyAfterApply(remote, remoteState)) {
                scope.launch { applyRemotePlayback() }
            }
        }
    }

    private fun reconcileOwnerPlaybackState(remote: PlayerSyncState) {
        if (closed || !isOwner || remote.hash.isEmpty()) return
        if (System.currentTimeMillis() < ownerGraceUntilMs) {
            ownerPlayMismatch = false
            return
        }
        val cur = player.currentMediaItem()?.toRoomSong()
        val sameSong = cur != null && cur.hash.isNotEmpty() && cur.matchesRemote(remote)
        val localPlaying = player.platformIsPlaying()
        if (!sameSong || localPlaying == remote.isPlaying) {
            ownerPlayMismatch = false
            return
        }
        if (!ownerPlayMismatch) {
            ownerPlayMismatch = true
            return
        }
        ownerPlayMismatch = false
        ownerSetPlaying(localPlaying)
    }

    /** 播放房间曲目：优先房间授权播放链接，私有格式或失败回落常规在线解析。 */
    private suspend fun playRoomSong(target: RoomSong) {
        takeoverTarget = target
        val playbackHash = target.originalHash.ifEmpty { target.hash }
        val retryKey = "$playbackHash:${target.mixSongId}"
        val now = System.currentTimeMillis()
        var authorizedUrl = ""

        if (now >= (playbackRetryAfterMs[retryKey] ?: 0L)) {
            try {
                val resp = withContext(Dispatchers.IO) {
                    api.playbackUrl(roomId = roomId, hash = playbackHash, mixSongId = target.mixSongId)
                }
                val candidates = if (resp == null) emptyList() else collectNestedStringValues(resp, "url")
                authorizedUrl = pickPlayableRoomAudioUrl(candidates)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "playbackUrl failed, falling back: ${e.message}")
            }
            if (authorizedUrl.isEmpty()) {
                playbackRetryAfterMs[retryKey] = now + PLAYBACK_RETRY_BACKOFF_MS
            } else {
                playbackRetryAfterMs.remove(retryKey)
            }
        }

        YosDiagnostics.log("LT_PLAY_SONG", "hash" to target.hash, "authUrl" to authorizedUrl.isNotEmpty())
        isRoomTakeoverPlaybackActive = true
        try {
            player.playRoomMediaItem(target.toPlayableYosMediaItem(authorizedUrl = authorizedUrl))
        } finally {
            isRoomTakeoverPlaybackActive = false
        }
    }

    private suspend fun followRemoteSong(remote: PlayerSyncState, startPaused: Boolean = false) {
        val target = resolveFollowTarget(playlist = playlist, remote = remote)
        val followKey = "${target.song.hash.lowercase()}:${target.song.mixSongId}"
        if (followInFlightKey == followKey) return
        followInFlightKey = followKey
        pendingRemoteSong = if (target.fromPlaylist) null else target.song
        try {
            runFollowRemoteSong(target, startPaused = startPaused)
        } finally {
            if (followInFlightKey == followKey) followInFlightKey = null
        }
    }

    private suspend fun runFollowRemoteSong(target: FollowTarget, startPaused: Boolean) {
        val loadJob = scope.launch {
            runCatching { playRoomSong(target.song) }
                .onFailure { Log.w(TAG, "playRoomSong failed: ${it.message}") }
        }

        fun playingTarget(): Boolean {
            val cur = player.currentMediaItem()?.toRoomSong() ?: return false
            return cur.hash.isNotEmpty() && cur.sameAs(target.song)
        }

        var sawNotReady = false
        val startedAt = System.currentTimeMillis()
        val deadline = startedAt + 15_000L
        while (!closed && System.currentTimeMillis() < deadline) {
            val ready = player.isPlaybackReady()
            if (!ready) sawNotReady = true
            if (ready && playingTarget() && (sawNotReady || System.currentTimeMillis() - startedAt >= 900L)) {
                break
            }
            delay(120L)
        }
        loadJob.join()
        if (closed || !playingTarget()) return

        val latest = remoteState
        if (latest != null && latest.hash.isNotEmpty() && target.song.matchesRemote(latest) && player.isPlaybackReady()) {
            val expectedMs = projectRemotePosition(latest, System.currentTimeMillis())
            val actualMs = player.platformPositionMs()
            if (expectedMs > 1000L && abs(expectedMs - actualMs) > 1000L) {
                seekToRemote(latest, expectedMs)
            }
        }
        if (closed) return

        val latestMatches = latest != null && latest.hash.isNotEmpty() && target.song.matchesRemote(latest)
        when (
            resolveFollowLoadPlayback(
                startPaused = startPaused,
                latestIsPlaying = if (latestMatches) latest.isPlaying else null,
                localPlaying = player.platformIsPlaying(),
            )
        ) {
            FollowLoadAction.PAUSE -> {
                if (startPaused) {
                    guestPauseAnchorPositionMs = -1L
                    guestPauseAnchorWallMs = 0L
                }
                player.pauseFromRoom()
            }
            FollowLoadAction.PLAY -> player.resumeFromRoom()
            FollowLoadAction.NONE -> Unit
        }
        scope.launch { enrichMetadataInBackground() }
    }

    private suspend fun seekToRemote(remote: PlayerSyncState, targetMs: Long) {
        val now = System.currentTimeMillis()
        val key = buildSeekKey(roomId, remote.hash, remote.updatedAtMs, targetMs)
        if (!shouldApplyRemoteSeek(
                targetMs = targetMs,
                playbackReady = player.isPlaybackReady(),
                seekKey = key,
                lastSeekKey = lastSeekKey,
                nowMs = now,
                lastSeekAtMs = lastSeekAtMs,
            )
        ) {
            return
        }
        lastSeekKey = key
        lastSeekAtMs = now
        val effectiveMs = if (remote.isPlaying) {
            targetMs + seekLatencyLeadMs(remoteSeekLatencyMs)
        } else {
            targetMs
        }
        val t0 = System.currentTimeMillis()
        try {
            player.seekFromRoom(effectiveMs)
        } finally {
            val elapsed = System.currentTimeMillis() - t0
            remoteSeekLatencyMs = updateSeekLatencyEwma(remoteSeekLatencyMs, elapsed)
        }
    }

    // =========================================================================
    // 房间详情 / 成员 / 点歌列表
    // =========================================================================

    private suspend fun loadDetail() {
        if (closed) return
        try {
            val payload = withContext(Dispatchers.IO) { api.roomDetail(roomId) } ?: return
            if (closed) return
            val list = extractList(payload)
            val rec = list.firstOrNull() ?: asRecord(unwrapListenPayload(payload)) ?: return
            val brief = MusicRoomBrief.fromJson(rec)
            if (brief.closed) {
                val base = LinkedHashMap<String, Any?>()
                asRecord(parseJsonValue(rec["room_info"]))?.let { base.putAll(it) }
                asRecord(parseJsonValue(rec["base_info"]))?.let { base.putAll(it) }
                base.putAll(rec)
                val isHide = readOptionalInt(base, listOf("is_hide"))
                val roomStatus = readOptionalInt(base, listOf("room_status"))
                val hint = "is_hide=${isHide ?: "null"},room_status=${roomStatus ?: "null"}"
                if (handleMusicDissolved(
                        ListenTogetherApiError("房间已解散", 55006),
                        source = "loadDetail_closed",
                        detailHint = hint,
                        alwaysVerifyRoomState = true,
                    )
                ) {
                    return
                }
            }
            if (brief.name.isNotEmpty()) roomName = brief.name
            if (brief.notice.isNotEmpty()) roomNotice = brief.notice
            if (brief.backgroundUrl.isNotEmpty()) backgroundUrl = brief.backgroundUrl
            if (brief.capacity > 0) capacity = brief.capacity
            val resolvedOwnerId = brief.ownerId.ifEmpty {
                readString(rec, listOf("userid", "owner_id", "ownerid", "create_userid"))
            }
            if (resolvedOwnerId.isNotEmpty()) {
                ownerUserId = resolvedOwnerId
                if (resolvedOwnerId == selfUserId && !isOwner) {
                    isOwner = true
                    scope.launch { loadSongs(force = true) }
                    scope.launch { loadSongOrders() }
                }
            }
            if (brief.ownerName.isNotEmpty()) ownerName = brief.ownerName
            val rawOwnerAvatar = normalizeListenCoverUrl(readNestedString(payload, "user_pic"))
            if (rawOwnerAvatar.isNotEmpty()) {
                ownerAvatar = rawOwnerAvatar
                members = backfillOwnerAvatar(members, ownerUserId, rawOwnerAvatar)
            }
            members = ensureSelfInMembers(
                members = members,
                selfUserId = selfUserId,
                nickname = selfNickname,
                avatar = selfAvatar,
                ownerUserId = ownerUserId,
                ownerName = ownerName,
                ownerAvatar = ownerAvatar,
            )
            notifyUpdated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleMusicDissolved(e, source = "loadDetail")
        }
    }

    private suspend fun loadMembers() {
        if (closed) return
        val rev = ++memberLoadRevision
        try {
            val payload = withContext(Dispatchers.IO) { api.members(roomId) } ?: return
            if (closed || rev != memberLoadRevision) return
            val parsed = extractList(payload).map { RoomMember.fromJson(it) }
            members = ensureSelfInMembers(
                members = parsed,
                selfUserId = selfUserId,
                nickname = selfNickname,
                avatar = selfAvatar,
                ownerUserId = ownerUserId,
                ownerName = ownerName,
                ownerAvatar = ownerAvatar,
            )
            notifyUpdated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleMusicDissolved(e, source = "loadMembers")
        }
    }

    private suspend fun loadSongOrders() {
        if (closed || !isOwner) return
        try {
            val payload = withContext(Dispatchers.IO) { api.songOrderList(roomId) } ?: return
            if (closed) return
            val parsed = extractList(payload).map { OrderSongEntry.fromJson(it) }
                .filter { it.song.hash.isNotEmpty() }
            val existingByHash = songOrders.associateBy { it.song.hash.lowercase() }
            songOrders = parsed.map { entry ->
                val old = existingByHash[entry.song.hash.lowercase()]
                if (old != null) entry.copy(song = mergeRoomSongPreferRicher(old.song, entry.song)) else entry
            }
            if (songOrders.any { it.song.coverUrl.isEmpty() || it.song.name.isEmpty() }) {
                scope.launch { enrichMetadataInBackground() }
            }
            notifyUpdated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleMusicDissolved(e, source = "loadSongOrders")
        }
    }

    // =========================================================================
    // 点歌、加歌与歌单操作
    // =========================================================================

    suspend fun orderSong(song: RoomSong) {
        if (song.hash.isEmpty() || ordering || closed) return
        ordering = true
        try {
            withContext(Dispatchers.IO) {
                api.orderSong(roomId = roomId, hash = song.hash, mixSongId = song.mixSongId)
            }
            ListenTogetherObject.emitToast("已点播「${song.displayName}」，等待房主同意")
        } catch (e: CancellationException) {
            throw e
        } catch (e: ListenTogetherApiError) {
            ListenTogetherObject.emitToast(listenTogetherErrorText(e))
            throw e
        } catch (e: Exception) {
            ListenTogetherObject.emitToast("点歌失败，请稍后重试")
            throw e
        } finally {
            ordering = false
        }
    }

    suspend fun ownerAddSongs(songs: List<RoomSong>, orderUserId: String? = null) {
        if (closed || !isOwner || songs.isEmpty()) return
        val valid = songs.filter { it.hash.isNotEmpty() }
        if (valid.isEmpty()) return
        markOwnerControl()
        val uploadAudios = valid.map { it.toUploadAudioMap() }
        val progressInfo = buildRoomProgressInfo(player)
        withContext(Dispatchers.IO) {
            if (needsRoomInitialize) {
                val initOk = try {
                    api.initializeRoom(
                        roomId = roomId,
                        audios = uploadAudios,
                        progressInfo = progressInfo,
                    )
                    true
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    val code = (e as? ListenTogetherApiError)?.code ?: 0
                    Log.w(TAG, "lazy initializeRoom failed room=$roomId code=$code msg=${e.message}, fallback to musicAdd")
                    YosDiagnostics.log(
                        "LT_LAZY_INIT_FALLBACK",
                        "roomId" to roomId,
                        "count" to uploadAudios.size,
                        "code" to code,
                        "msg" to e.message.orEmpty().take(120),
                    )
                    false
                }
                if (initOk) {
                    needsRoomInitialize = false
                    YosDiagnostics.log("LT_LAZY_INIT_OK", "roomId" to roomId, "count" to uploadAudios.size)
                } else {
                    api.musicAdd(
                        roomId = roomId,
                        audios = uploadAudios,
                        listVersion = listVersion,
                        orderUserId = orderUserId,
                        progressInfo = progressInfo,
                    )
                    needsRoomInitialize = false
                }
            } else {
                api.musicAdd(
                    roomId = roomId,
                    audios = uploadAudios,
                    listVersion = listVersion,
                    orderUserId = orderUserId,
                    progressInfo = progressInfo,
                )
            }
        }
        if (closed) return
        loadSongs(force = true)
        scope.launch { loadSongOrders() }
        if (!orderUserId.isNullOrEmpty()) {
            songOrders = songOrders.filterNot { entry -> valid.any { entry.song.sameAs(it) } }
        }
        ListenTogetherObject.emitToast(
            if (valid.size == 1) "已加入「${valid.first().displayName}」" else "已加入 ${valid.size} 首歌曲"
        )
        notifyUpdated()
    }

    suspend fun ownerRemoveOrder(entry: OrderSongEntry) {
        if (closed || !isOwner) return
        withContext(Dispatchers.IO) {
            api.removeSong(
                roomId = roomId,
                hash = entry.song.hash,
                mixSongId = entry.song.mixSongId,
                orderUserId = entry.orderUserId,
            )
        }
        songOrders = songOrders.filterNot { it === entry }
        ListenTogetherObject.emitToast("已忽略这条点歌请求")
        notifyUpdated()
    }

    suspend fun refreshSongs() {
        if (closed) return
        metadataAttempts.reset()
        songsRetryAfterMs = 0L
        loadSongs(force = true)
        if (isOwner) loadSongOrders()
    }

    // =========================================================================
    // 房主控场 & 听众本地控制
    // =========================================================================

    fun ownerSwitchSong(song: RoomSong, isAuto: Boolean = false) {
        if (closed || !isOwner || song.hash.isEmpty()) return
        val revision = markOwnerControl()
        scope.launch { playRoomSong(song) }
        enqueueOwnerCommand {
            withContext(Dispatchers.IO) {
                api.switchSong(
                    roomId = roomId,
                    hash = song.hash,
                    mixSongId = song.mixSongId,
                    listVersion = listVersion,
                    isAuto = isAuto,
                )
            }
            loadSongs(force = true)
            finishOwnerControl(revision)
        }
    }

    fun ownerPlaySong(item: YosMediaItem): OwnerPlayRejection {
        if (closed || !isOwner) return OwnerPlayRejection.NO_ROOM
        val target = item.toRoomSong()
        if (target.hash.isEmpty()) return OwnerPlayRejection.NOT_IN_ROOM
        val hit = playlist.firstOrNull { it.sameAs(target) }
        if (hit != null) {
            ownerSwitchSong(hit)
            return OwnerPlayRejection.HANDLED_BY_ROOM
        }
        return OwnerPlayRejection.NOT_IN_ROOM
    }

    fun ownerSetPlaying(playing: Boolean) {
        if (closed || !isOwner) return
        val revision = markOwnerControl()
        enqueueOwnerCommand {
            withContext(Dispatchers.IO) {
                api.playerOperation(roomId = roomId, action = 3, playing = playing)
            }
            finishOwnerControl(revision)
        }
    }

    fun ownerSeek(progressMs: Long) {
        if (closed || !isOwner) return
        val revision = markOwnerControl()
        val sec = (progressMs / 1000L).coerceAtLeast(0L).toInt()
        enqueueOwnerCommand {
            withContext(Dispatchers.IO) {
                api.playerOperation(roomId = roomId, action = 2, progressSec = sec)
            }
            finishOwnerControl(revision)
        }
    }

    fun ownerSetPlayMode(playMode: Int) {
        if (closed || !isOwner) return
        val revision = markOwnerControl()
        enqueueOwnerCommand {
            withContext(Dispatchers.IO) {
                api.playerOperation(roomId = roomId, action = 1, playMode = playMode)
            }
            finishOwnerControl(revision)
        }
    }

    fun ownerHandleSongCompleted(completed: YosMediaItem): Boolean {
        if (closed || !isOwner || playlist.isEmpty()) return false
        val target = adjacentRoomSong(completed.toRoomSong(), forward = true) ?: return false
        ownerSwitchSong(target, isAuto = true)
        return true
    }

    fun ownerSkip(forward: Boolean): Boolean {
        if (closed || !isOwner || playlist.isEmpty()) return false
        val current = player.currentMediaItem()?.toRoomSong()
        val target = if (current == null || current.hash.isEmpty()) {
            if (forward) playlist.first() else playlist.last()
        } else {
            adjacentRoomSong(current, forward = forward)
        } ?: return false
        ownerSwitchSong(target)
        return true
    }

    private fun adjacentRoomSong(ref: RoomSong, forward: Boolean): RoomSong? {
        if (playlist.isEmpty()) return null
        var idx = playlist.indexOfFirst { it.sameAs(ref) }
        idx = if (forward) {
            if (idx < 0) 0 else (idx + 1) % playlist.size
        } else {
            if (idx <= 0) playlist.size - 1 else idx - 1
        }
        return playlist[idx]
    }

    fun isRoomTakeoverTarget(item: YosMediaItem): Boolean {
        val t = takeoverTarget ?: return false
        val incoming = item.toRoomSong()
        return incoming.hash.isNotEmpty() && t.sameAs(incoming)
    }

    /** 听众个人暂停但房间本身仍在播放时返回 true，供歌词组件保持 60fps 滚动与扫色。 */
    fun isGuestRoomClockRunning(): Boolean {
        if (closed || isOwner) return false
        val remote = remoteState ?: return false
        if (!remote.isPlaying || remote.hash.isEmpty()) return false
        val current = player.currentMediaItem()?.toRoomSong() ?: return false
        return current.hash.isNotEmpty() && current.matchesRemote(remote)
    }

    /**
     * 计算听众在「个人暂停」或「刚点恢复播放的 seek 过渡窗」内应该展示的房间实时进度：
     * - 听众暂停只是本机静音/停播，房间曲目本身仍在推进，因此进度条应继续随房间时钟移动；
     * - 听众恢复播放后 1.5s 内（直到 ExoPlayer 真实位置追上目标点），继续按目标点平滑推进，避免进度条闪回旧位置。
     * 返回 null 表示交还给底层播放器真实位置。
     */
    fun liveGuestRoomPositionMs(
        nowMs: Long = System.currentTimeMillis(),
        maxDurationMs: Long = Long.MAX_VALUE,
        currentLocalPositionMs: Long = -1L,
    ): Long? {
        if (closed || isOwner || playbackDetached) return null
        val remote = remoteState ?: return null
        if (remote.hash.isEmpty()) return null
        val current = player.currentMediaItem()?.toRoomSong()
        val sameSong = current != null && current.hash.isNotEmpty() && current.matchesRemote(remote)
        if (!sameSong) return null
        val cap = maxDurationMs.coerceAtLeast(0L)

        if (guestLocallyPaused) {
            if (!remote.isPlaying) {
                return remote.progressMs.coerceIn(0L, cap)
            }
            val remoteLiveMs = (remote.progressMs + (nowMs - remote.updatedAtMs).coerceAtLeast(0L))
                .coerceAtLeast(0L)
            val anchorPos = guestPauseAnchorPositionMs
            val anchorWall = guestPauseAnchorWallMs
            val projected = if (anchorPos >= 0L && anchorWall > 0L) {
                val anchoredMs = anchorPos + (nowMs - anchorWall).coerceAtLeast(0L)
                if (abs(anchoredMs - remoteLiveMs) <= 2_500L) {
                    anchoredMs
                } else {
                    guestPauseAnchorPositionMs = remoteLiveMs
                    guestPauseAnchorWallMs = nowMs
                    remoteLiveMs
                }
            } else {
                guestPauseAnchorPositionMs = remoteLiveMs
                guestPauseAnchorWallMs = nowMs
                remoteLiveMs
            }
            return projected.coerceIn(0L, cap)
        }

        val guardUntil = guestResumeGuardUntilMs
        val guardBase = guestResumeGuardBaseMs
        val guardWall = guestResumeGuardWallMs
        if (guardUntil > 0L && nowMs < guardUntil && guardBase >= 0L && guardWall > 0L) {
            val projected = (guardBase + (nowMs - guardWall).coerceAtLeast(0L)).coerceIn(0L, cap)
            if (currentLocalPositionMs >= 0L &&
                nowMs - guardWall >= 150L &&
                abs(currentLocalPositionMs - projected) <= 1_500L
            ) {
                guestResumeGuardUntilMs = 0L
                return null
            }
            return projected
        }
        return null
    }

    /** 听众点击恢复播放前，同步算出房间实时位置以便在起播前先 seek 到位。 */
    fun computeGuestResumeTargetMs(
        maxDurationMs: Long = Long.MAX_VALUE,
        nowMs: Long = System.currentTimeMillis(),
    ): Long? {
        if (closed || isOwner || playbackDetached || !guestLocallyPaused) return null
        return liveGuestRoomPositionMs(nowMs = nowMs, maxDurationMs = maxDurationMs)
    }

    fun guestPause(nowMs: Long = System.currentTimeMillis()) {
        if (closed || isOwner) return
        val localPos = player.platformPositionMs()
        val remote = remoteState
        val anchor = when {
            localPos > 0L -> localPos
            remote != null && remote.hash.isNotEmpty() -> projectRemotePosition(remote, nowMs)
            else -> 0L
        }
        guestPauseAnchorPositionMs = anchor
        guestPauseAnchorWallMs = nowMs
        guestResumeGuardUntilMs = 0L
        guestLocallyPaused = true
        notifyUpdated()
    }

    fun guestResume(
        alreadySeekedToMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (closed || isOwner) return
        val precomputedTarget = alreadySeekedToMs ?: liveGuestRoomPositionMs(nowMs = nowMs)
        guestLocallyPaused = false
        guestPauseAnchorPositionMs = -1L
        guestPauseAnchorWallMs = 0L
        if (precomputedTarget != null) {
            guestResumeGuardBaseMs = precomputedTarget
            guestResumeGuardWallMs = nowMs
            guestResumeGuardUntilMs = nowMs + 1_500L
        } else {
            guestResumeGuardUntilMs = 0L
        }
        notifyUpdated()
        scope.launch {
            if (alreadySeekedToMs == null) {
                val remote = remoteState
                val current = player.currentMediaItem()?.toRoomSong()
                val sameSong = remote != null && remote.hash.isNotEmpty() && current != null && current.matchesRemote(remote)
                if (sameSong) {
                    val projectedMs = precomputedTarget ?: projectRemotePosition(remote, System.currentTimeMillis())
                    val localMs = player.platformPositionMs()
                    if (abs(projectedMs - localMs) > FORCE_SYNC_DRIFT_TOLERANCE_MS) {
                        seekToRemote(remote, projectedMs)
                    }
                }
            }
            runCatching { syncPlayback(force = true) }
        }
    }

    fun detachBySeek() {
        if (closed || isOwner) return
        playbackDetached = true
        guestLocallyPaused = false
        guestPauseAnchorPositionMs = -1L
        guestPauseAnchorWallMs = 0L
        guestResumeGuardUntilMs = 0L
        notifyUpdated()
    }

    fun resumeRoomPlayback() {
        if (closed || isOwner) return
        playbackDetached = false
        guestLocallyPaused = false
        guestPauseAnchorPositionMs = -1L
        guestPauseAnchorWallMs = 0L
        guestResumeGuardUntilMs = 0L
        notifyUpdated()
        scope.launch { runCatching { syncPlayback(force = true) } }
    }

    private fun markOwnerControl(): Int {
        val rev = ++ownerControlRevision
        ownerGraceUntilMs = System.currentTimeMillis() + OWNER_CONTROL_GRACE_MS
        return rev
    }

    private suspend fun finishOwnerControl(revision: Int) {
        if (revision != ownerControlRevision) return
        ownerGraceUntilMs = 0L
        runCatching { syncPlayback() }
    }

    private fun enqueueOwnerCommand(block: suspend () -> Unit) {
        scope.launch {
            ownerCommandMutex.withLock {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "owner command failed: ${e.message}")
                    if (!handleMusicDissolved(e, source = "ownerCommand") && e is ListenTogetherApiError) {
                        lastError = listenTogetherErrorText(e)
                        notifyUpdated()
                    }
                }
            }
        }
    }

    suspend fun close(dismiss: Boolean = false) {
        if (closed) return
        closed = true
        cancelTimers()
        try {
            withContext(Dispatchers.IO) {
                if (dismiss && isOwner) api.dismissRoom(roomId) else api.leaveRoom(roomId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "leave/dismiss room failed: ${e.message}")
            ListenTogetherObject.emitToast("已退出本地会话，但服务端未确认离房")
        }
    }

    fun dispose() {
        cancelTimers()
        scope.cancel()
    }
}

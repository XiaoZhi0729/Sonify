package yos.music.player.code.utils.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yos.music.player.code.MediaController
import yos.music.player.code.utils.others.YosDiagnostics
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.SettingsLibrary
import yos.music.player.data.libraries.YosMediaItem
import yos.music.player.data.listentogether.ListenTogetherObject
import yos.music.player.data.repositories.KugouRepository
import yos.music.player.ui.widgets.basic.kugouHash
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 播放队列「自动连播 (∞)」控制器（对标 MeiloX / Apple Music Autoplay）：
 * - 开启后，立即或当待播剩余曲目少于阈值时，根据当前/队尾曲目通过酷狗相似推荐接口拉取相似歌曲
 *   并静默追加到活动队列末尾（本地曲或离线无网时优雅回退到本地库随机未播曲目）；
 * - 记录首个自动追加条目的队列 key ([autoplayStartKey])，供队列页渲染「∞ 自动连播」分节头；
 * - 与「私人电台 FM 队列」及「一起听房间」保持边界隔离，切换新队列或关闭时自动取消在途请求。
 */
@Stable
object QueueAutoplayController {
    private const val REFILL_THRESHOLD = 3
    private const val LOCAL_BATCH_SIZE = 10

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicLong(0L)
    private val fetching = AtomicBoolean(false)

    val enabled = mutableStateOf(SettingsLibrary.QueueAutoplayEnabled)
    val autoplayStartKey = mutableStateOf<String?>(null)
    val loading = mutableStateOf(false)

    @Volatile
    private var lastKnownKeys: List<String> = emptyList()

    fun isAvailable(inRoom: Boolean = isListenTogetherActive()): Boolean =
        !inRoom && !MediaController.isFmQueue.value

    private fun isListenTogetherActive(): Boolean =
        ListenTogetherObject.activeSession?.takeIf { !it.closed } != null

    /**
     * 切换自动连播开关。开启时立即尝试预拉一批相似推荐，让队列立刻呈现「∞ 自动连播」分区。
     */
    fun setEnabled(enable: Boolean): Boolean {
        if (enable && !isAvailable()) return false
        SettingsLibrary.QueueAutoplayEnabled = enable
        enabled.value = enable
        val gen = generation.incrementAndGet()
        if (!enable) {
            autoplayStartKey.value = null
            loading.value = false
            fetching.set(false)
            return true
        }
        val currentList = MediaController.playingMusicList.value.orEmpty()
        if (currentList.isEmpty()) return true
        val seed = MediaController.musicPlaying.value ?: currentList.lastOrNull()
        if (autoplayStartKey.value == null) {
            triggerFetch(seed = seed, expectedGen = gen)
        }
        return true
    }

    /** 切换全新播放队列时调用：取消旧请求并重置自动连播分节边界，保留用户的开关偏好。 */
    fun onQueueReplaced() {
        generation.incrementAndGet()
        autoplayStartKey.value = null
        lastKnownKeys = emptyList()
        loading.value = false
        fetching.set(false)
    }

    /** 队列发生删歌/重排后修复自动连播分节边界 key。 */
    fun onQueueEntriesChanged(currentKeys: List<String>) {
        val repaired = repairAutoplayStartKey(
            startKey = autoplayStartKey.value,
            previousKeys = lastKnownKeys,
            currentKeys = currentKeys,
        )
        if (repaired != autoplayStartKey.value) {
            autoplayStartKey.value = repaired
        }
        lastKnownKeys = currentKeys
    }

    /** 换曲或接近队尾时检查是否需要续播补货。 */
    fun onTrackPositionChanged(remainingUpcoming: Int, currentTrack: YosMediaItem?) {
        if (!enabled.value || !isAvailable()) return
        if (remainingUpcoming > REFILL_THRESHOLD) return
        val seed = currentTrack ?: MediaController.playingMusicList.value?.lastOrNull() ?: return
        triggerFetch(seed = seed, expectedGen = generation.get())
    }

    private fun triggerFetch(seed: YosMediaItem?, expectedGen: Long) {
        if (seed == null || !enabled.value || !isAvailable()) return
        if (!fetching.compareAndSet(false, true)) return
        loading.value = true
        scope.launch {
            try {
                val existing = withContext(Dispatchers.Main) {
                    MediaController.playingMusicList.value.orEmpty()
                }
                val existingIds = existing.mapNotNull { it.mediaId }.toHashSet()
                val existingHashes = existing.mapNotNull { it.kugouHash()?.lowercase() }.toHashSet()
                val candidates = fetchSimilarCandidates(seed, existingIds, existingHashes)
                if (generation.get() != expectedGen || !enabled.value || !isAvailable()) return@launch
                if (candidates.isEmpty()) return@launch

                withContext(Dispatchers.Main) {
                    if (generation.get() != expectedGen || !enabled.value || !isAvailable()) return@withContext
                    val beforeItems = MediaController.playingMusicList.value.orEmpty()
                    val beforeCount = beforeItems.size
                    MediaController.appendToQueue(candidates)
                    val afterItems = MediaController.playingMusicList.value.orEmpty()
                    val afterKeys = buildRawQueueKeys(afterItems)
                    lastKnownKeys = afterKeys
                    if (autoplayStartKey.value == null && afterKeys.size > beforeCount) {
                        autoplayStartKey.value = afterKeys[beforeCount]
                    }
                    YosDiagnostics.log(
                        "AUTOPLAY_APPEND",
                        "added" to candidates.size,
                        "total" to afterItems.size,
                        "startKey" to autoplayStartKey.value,
                    )
                }
            } catch (e: Exception) {
                YosDiagnostics.log("AUTOPLAY_ERR", "msg" to (e.message ?: e.javaClass.simpleName))
            } finally {
                loading.value = false
                fetching.set(false)
            }
        }
    }

    private suspend fun fetchSimilarCandidates(
        seed: YosMediaItem,
        existingIds: Set<String>,
        existingHashes: Set<String>,
    ): List<YosMediaItem> {
        val seedHash = seed.kugouHash().orEmpty()
        if (seedHash.isNotEmpty()) {
            val online = KugouRepository.getPersonalFmSongs(hash = seedHash)
                .getOrNull()
                .orEmpty()
                .filter { song ->
                    val h = song.hash.lowercase()
                    h.isNotEmpty() && h !in existingHashes &&
                        KugouRepository.onlineMediaId(song.hash) !in existingIds
                }
                .distinctBy { it.hash.lowercase() }
                .map { KugouRepository.toQueueMediaItem(it) }
            if (online.isNotEmpty()) return online
        }
        // 离线或本地曲回退：从本地曲库中随机抽取未在当前队列中的歌曲
        val localPool = MusicLibrary.songs.filter { song ->
            val id = song.mediaId
            id == null || id !in existingIds
        }
        if (localPool.isEmpty()) return emptyList()
        return localPool.shuffled().take(LOCAL_BATCH_SIZE)
    }
}

package yos.music.player.data.objects

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.tencent.mmkv.MMKV
import yos.music.player.data.libraries.FavPlayListLibrary
import yos.music.player.data.libraries.MusicLibrary
import yos.music.player.data.libraries.YosMediaItem
import java.util.Calendar
import kotlin.random.Random

/**
 * 本地曲库「每日推荐」生成器。
 *
 * 设计原则：
 * 1. **按自然日稳定**：同一天内重启或多次打开推荐列表保持一致（按 yyyyMMdd 播种）；
 *    跨日零点自动换新；也支持用户手动点击「换一批」递增当日盐值重新生成。
 * 2. **多维度均衡配比**（最多 30 首）：
 *    - 红心收藏精选（~25%）：取自「我喜欢」，带来熟悉的陪伴感；
 *    - 最近新入曲目（~20%）：按导入时间优先挑近期新歌，避免新歌被遗忘；
 *    - 久未重温宝藏（~35%）：避开最近刚听过的歌，把压箱底的好歌重新推到眼前；
 *    - 全库多元漫游（~20%）：补齐剩余名额。
 * 3. **防扎堆与节奏感**：同一歌手单批尽量不超过 2 首，且最终排布时避免相邻两首同歌手或同专辑。
 */
@Stable
object LocalDailyRecommendObject {
    private const val MMKV_ID = "sonify_local_daily_recommend"
    private const val KEY_DAY_STAMP = "day_stamp"
    private const val KEY_REFRESH_SALT = "refresh_salt"
    private const val DEFAULT_BATCH_SIZE = 30

    private val mmkv by lazy { MMKV.mmkvWithID(MMKV_ID) }

    val dayStamp = mutableIntStateOf(currentDayStamp())
    val refreshSalt = mutableIntStateOf(loadSaltFor(dayStamp.intValue))

    /** 刷新版本号：供 UI 响应式感知「跨日」或「换一批」。 */
    val revision = mutableStateOf(0)

    fun currentDayStamp(): Int {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return year * 10000 + month * 100 + day
    }

    private fun loadSaltFor(today: Int): Int {
        val savedDay = mmkv.decodeInt(KEY_DAY_STAMP, 0)
        return if (savedDay == today) mmkv.decodeInt(KEY_REFRESH_SALT, 0) else 0
    }

    /** 每次进入资料库或详情页时同步日期，跨日自动重置当日推荐。 */
    fun ensureToday() {
        val today = currentDayStamp()
        if (dayStamp.intValue != today) {
            dayStamp.intValue = today
            refreshSalt.intValue = loadSaltFor(today)
            revision.value += 1
        }
    }

    /** 用户手动「换一批」：当日盐值 +1 并持久化，当天再次进入保留新一批结果。 */
    fun shuffleNewBatch() {
        val today = currentDayStamp()
        val nextSalt = if (dayStamp.intValue == today) refreshSalt.intValue + 1 else 1
        dayStamp.intValue = today
        refreshSalt.intValue = nextSalt
        mmkv.encode(KEY_DAY_STAMP, today)
        mmkv.encode(KEY_REFRESH_SALT, nextSalt)
        revision.value += 1
    }

    /**
     * 基于当前本地曲库、收藏与播放历史生成今日推荐列表。
     * 纯确定性算法：相同输入 + 相同 (day, salt) 恒产同序列表。
     */
    fun generate(
        allLocalSongs: List<YosMediaItem> = MusicLibrary.songs,
        favorites: List<YosMediaItem> = FavPlayListLibrary.favPlayList,
        recentlyPlayed: List<YosMediaItem> = MusicLibrary.recentlyPlayed,
        day: Int = dayStamp.intValue,
        salt: Int = refreshSalt.intValue,
        maxCount: Int = DEFAULT_BATCH_SIZE,
    ): List<YosMediaItem> {
        if (allLocalSongs.isEmpty()) return emptyList()
        val targetSize = allLocalSongs.size.coerceAtMost(maxCount)
        val seed = (day.toLong() * 31_337L) xor (salt.toLong() * 1_000_003L) xor 0x5A17_2026L
        val rng = Random(seed)

        if (allLocalSongs.size <= targetSize) {
            return interleaveDiverse(allLocalSongs.shuffled(rng))
        }

        val localByKey = HashMap<String, YosMediaItem>(allLocalSongs.size)
        for (song in allLocalSongs) {
            localByKey[songKey(song)] = song
        }

        val recentKeys = recentlyPlayed
            .asSequence()
            .take(40)
            .map(::songKey)
            .toHashSet()

        val favPool = favorites
            .mapNotNull { localByKey[songKey(it)] }
            .distinctBy(::songKey)
            .shuffled(rng)

        val recentAddedPool = allLocalSongs
            .sortedByDescending { it.addDate ?: it.modifiedDate ?: 0L }
            .take((allLocalSongs.size / 3).coerceIn(targetSize, 80))
            .shuffled(rng)

        val rediscoverPool = allLocalSongs
            .filter { songKey(it) !in recentKeys }
            .shuffled(rng)

        val fallbackPool = allLocalSongs.shuffled(rng)

        val picked = ArrayList<YosMediaItem>(targetSize)
        val pickedKeys = HashSet<String>(targetSize * 2)
        val artistCounts = HashMap<String, Int>()

        fun pickFrom(pool: List<YosMediaItem>, quota: Int, maxPerArtist: Int) {
            var added = 0
            for (song in pool) {
                if (added >= quota || picked.size >= targetSize) break
                val k = songKey(song)
                if (k in pickedKeys) continue
                val artistKey = normalizedArtist(song)
                val count = artistCounts[artistKey] ?: 0
                if (artistKey.isNotEmpty() && count >= maxPerArtist) continue
                pickedKeys.add(k)
                if (artistKey.isNotEmpty()) artistCounts[artistKey] = count + 1
                picked.add(song)
                added++
            }
        }

        val favQuota = (targetSize * 0.25f).toInt().coerceAtLeast(1)
        val newQuota = (targetSize * 0.20f).toInt().coerceAtLeast(1)
        val rediscoverQuota = (targetSize * 0.35f).toInt().coerceAtLeast(1)

        // 第一轮：每艺人限 2 首，追求广度与新鲜感
        pickFrom(favPool, favQuota, maxPerArtist = 2)
        pickFrom(recentAddedPool, newQuota, maxPerArtist = 2)
        pickFrom(rediscoverPool, rediscoverQuota, maxPerArtist = 2)
        pickFrom(fallbackPool, targetSize - picked.size, maxPerArtist = 2)

        // 第二轮：如果曲库歌手高度集中导致未满额，放宽艺人上限补齐
        if (picked.size < targetSize) {
            pickFrom(fallbackPool, targetSize - picked.size, maxPerArtist = Int.MAX_VALUE)
        }

        // 打散来源顺序后再做相邻防扎堆交错，保证听感自然连贯
        return interleaveDiverse(picked.shuffled(rng))
    }

    /** 贪心重排：尽量避免相邻两首来自同一歌手或同一专辑。 */
    private fun interleaveDiverse(source: List<YosMediaItem>): List<YosMediaItem> {
        if (source.size <= 2) return source
        val remaining = source.toMutableList()
        val result = ArrayList<YosMediaItem>(source.size)
        result.add(remaining.removeAt(0))
        while (remaining.isNotEmpty()) {
            val prev = result.last()
            val prevArtist = normalizedArtist(prev)
            val prevAlbum = prev.album.orEmpty().trim()
            val bestIdx = remaining.indexOfFirst { cand ->
                val sameArtist = prevArtist.isNotEmpty() && normalizedArtist(cand) == prevArtist
                val sameAlbum = prevAlbum.isNotEmpty() && cand.album.orEmpty().trim() == prevAlbum
                !sameArtist && !sameAlbum
            }.takeIf { it >= 0 }
                ?: remaining.indexOfFirst { cand ->
                    val sameArtist = prevArtist.isNotEmpty() && normalizedArtist(cand) == prevArtist
                    !sameArtist
                }.takeIf { it >= 0 }
                ?: 0
            result.add(remaining.removeAt(bestIdx))
        }
        return result
    }

    private fun songKey(song: YosMediaItem): String =
        song.uri?.toString()?.takeIf { it.isNotBlank() }
            ?: song.mediaId?.takeIf { it.isNotBlank() }
            ?: "${song.title.orEmpty()}|${song.artists.orEmpty()}|${song.duration}"

    private fun normalizedArtist(song: YosMediaItem): String =
        song.artists?.trim()?.lowercase().orEmpty()
}
